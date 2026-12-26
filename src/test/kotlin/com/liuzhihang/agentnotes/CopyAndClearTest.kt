package com.liuzhihang.agentnotes

import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.ClipboardOwner
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CopyAndClearTest {
    private val book = Notebook(7, listOf(
        Note(4, "src/费用.kt", code = "val fee = 8", comment = "从配置读取。\n"),
        Note(6, "docs", target = NoteTarget.DIRECTORY, comment = "Check the examples.\n"),
    )).numbered()
    private val text = markdown(book.notes)

    @Test fun onlyTheCurrentSnapshotCanBeCopied() {
        val clipboard = Clipboard("test")
        clipboard.setContents(StringSelection("prior"), null)
        for (current in listOf(null, book.copy(), book.copy(includeCode = false), book.without(4))) {
            assertFalse(book.copyBeforeClear(text, { current }) { clipboard })
        }
        val empty = Notebook()
        assertFalse(empty.copyBeforeClear(text, { empty }) { clipboard })
        assertFalse(book.copyBeforeClear("", { book }) { clipboard })
        assertEquals("prior", clipboard.getData(DataFlavor.stringFlavor))
    }

    @Test fun changingExportModeWhileOpeningTheClipboardPreventsTheWrite() {
        val clipboard = Clipboard("test")
        clipboard.setContents(StringSelection("prior"), null)
        var current = book
        assertFalse(book.copyBeforeClear(text, { current }) {
            current = book.copy(includeCode = false)
            clipboard
        })
        assertEquals("prior", clipboard.getData(DataFlavor.stringFlavor))
    }

    @Test fun aFailedWriteCannotBeMistakenForAnEarlierIdenticalCopy() {
        val clipboard = object : Clipboard("test") {
            override fun setContents(contents: Transferable, owner: ClipboardOwner?) {
                super.setContents(contents, owner)
                throw IllegalStateException("clipboard busy after local cache changed")
            }
        }
        assertFalse(book.copyBeforeClear(text, { book }) { clipboard })
        assertEquals(text, clipboard.getData(DataFlavor.stringFlavor))
        assertFalse(book.copyBeforeClear(text, { book }) { throw SecurityException() })
    }

    @Test fun aReadErrorOrDifferentTextKeepsTheNotes() {
        for (failure in listOf(IOException(), UnsupportedFlavorException(DataFlavor.stringFlavor), null)) {
            val clipboard = object : Clipboard("test") {
                override fun getData(flavor: DataFlavor): Any = if (failure != null) throw failure else "other"
            }
            assertFalse(book.copyBeforeClear(text, { book }) { clipboard })
        }
    }

    @Test fun editsDuringClipboardAccessKeepTheNewNotebookEvenWhenTheTextMatches() {
        var current = book
        val clipboard = object : Clipboard("test") {
            override fun setContents(contents: Transferable, owner: ClipboardOwner?) {
                super.setContents(contents, owner)
                current = current.copy(notes = current.notes + Note(7, "new.kt", comment = "new"))
            }
        }
        assertFalse(book.copyBeforeClear(text, { current }) { clipboard })
        assertEquals(3, current.notes.size)
        assertEquals(text, clipboard.getData(DataFlavor.stringFlavor))
    }

    @Test fun aPositionChangeBeforeWritingPreservesTheExistingClipboard() {
        val clipboard = Clipboard("test")
        clipboard.setContents(StringSelection("prior"), null)
        assertFalse(book.copyBeforeClear(text, { book }, positionsMatch = { false }) { clipboard })
        assertEquals("prior", clipboard.getData(DataFlavor.stringFlavor))
    }

    @Test fun changingTheExportDuringPositionChecksPreventsWriting() {
        val clipboard = Clipboard("test")
        clipboard.setContents(StringSelection("prior"), null)
        var current = book
        assertFalse(book.copyBeforeClear(text, { current }, positionsMatch = {
            current = book.copy(includeCode = false)
            true
        }) { clipboard })
        assertEquals("prior", clipboard.getData(DataFlavor.stringFlavor))
    }

    @Test fun aPositionChangeDuringReadbackPreventsClearingTheSameNotebook() {
        var moved = false
        val clipboard = object : Clipboard("test") {
            override fun getData(flavor: DataFlavor): Any {
                moved = true
                return super.getData(flavor)
            }
        }
        assertFalse(book.copyBeforeClear(text, { book }, positionsMatch = { !moved }) { clipboard })
        assertEquals(text, clipboard.getData(DataFlavor.stringFlavor))
    }

    @Test fun matchingMarkdownPermitsClearingInBothModes() {
        for (includeCode in listOf(true, false)) {
            val current = book.copy(includeCode = includeCode)
            val output = markdown(current.notes, current.includeCode)
            val clipboard = Clipboard("test")
            assertTrue(current.copyBeforeClear(output, { current }) { clipboard })
            assertEquals(output, clipboard.getData(DataFlavor.stringFlavor))
        }
    }
}
