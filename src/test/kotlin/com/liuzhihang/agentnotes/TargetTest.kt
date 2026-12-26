package com.liuzhihang.agentnotes

import com.intellij.diff.util.Side
import com.intellij.util.xmlb.XmlSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetTest {
    private val file = Note(id = 3, path = "src/Empty.kt", comment = "Delete this file", target = NoteTarget.FILE)
    private val directory = Note(id = 4, path = "src/旧模块", comment = "Group by feature", target = NoteTarget.DIRECTORY)

    @Test fun noFakeCodeOrLineNumbersEvenWithCodeEnabled() {
        val text = "### #3 `src/Empty.kt` · Whole file\n\n**Feedback**\n\nDelete this file\n\n" +
            "### #4 `src/旧模块/` · Directory\n\n**Feedback**\n\nGroup by feature"
        for (include in listOf(true, false)) {
            assertEquals(text, markdown(listOf(file, directory), include))
            assertEquals("Whole file", file.reference)
            assertEquals("Directory", directory.reference)
            assertTrue(markdown(listOf(directory.copy(path = ".")), include).contains("`./` · Directory"))
        }
    }

    @Test fun sourceAndStatusRemainExplicit() {
        val left = file.copy(diffSide = Side.LEFT, revision = "a1b2c3d4".repeat(5))
        assertEquals("Left · Whole file", left.reference)
        assertTrue(markdown(listOf(left)).contains("`src/Empty.kt` · Whole file · Diff Left · `a1b2c3d4`"))
        assertTrue(markdown(listOf(directory)) { "Directory unavailable" }.contains("**Current status:** Directory unavailable"))
        assertNull(file.restoreStart(""))
        assertFalse(file.isSelection)
        assertTrue(markdown(listOf(file.copy(path = "src/tick`"))).contains("`` src/tick` `` · Whole file"))
    }

    @Test fun mixedNotesKeepOnlyRealCodeAndOldScopes() {
        val selection = Note(5, file.path, code = "val x = 0", comment = "Keep")
        val mixed = Notebook(6, listOf(file, directory, selection))
        val xml = XmlSerializer.serialize(mixed)
        assertEquals(mixed, XmlSerializer.deserialize(xml, Notebook::class.java))
        val old = XmlSerializer.serialize(selection)
        old.getChildren("option").filter { it.getAttributeValue("name") == "target" }.forEach { it.detach() }
        assertEquals(NoteTarget.SELECTION, XmlSerializer.deserialize(old, Note::class.java).target)
        val parts = sortedMapOf<Int, OutputPart>()
        val output = formatNotes(mixed.notes, true, { "" }) { offset, part -> parts[offset] = part }
        val code = syntaxBlocks(output, parts, mixed.notes).single()
        assertEquals(selection.code, code.text)
        assertTrue(output.startsWith(selection.code, code.start))
    }
}
