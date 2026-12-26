package com.liuzhihang.agentnotes

import java.util.TreeMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewRefreshTest {
    private val notes = listOf(
        Note(1, "a.kt", code = "return false", comment = "### #2\n**Current status:** test"),
        Note(2, "b.kt", code = "fun ok() = true", comment = "  选中意见\n    第二行"),
    )

    @Test fun selectionFollowsItsTextAcrossStatusChangesInThisAndEarlierNotes() {
        for (include in listOf(true, false)) {
            val before = TreeMap<Int, OutputPart>()
            val after = TreeMap<Int, OutputPart>()
            val old = formatNotes(notes, include, { "" }) { offset, kind -> before[offset] = kind }
            val new = formatNotes(notes, include, { if (it.id == 1) "Moved to L41" else "Not checked" }) {
                    offset, kind -> after[offset] = kind
            }
            for (sample in listOf("a.kt", "### #2\n", "status:** test", "b.kt", "选中意见", "第二行")) {
                val i = old.indexOf(sample)
                assertTrue(i >= 0)
                val j = new.indexOf(sample)
                assertEquals(j, remapStatusOffset(i, before, after))
                assertEquals(i, remapStatusOffset(j, after, before))
            }
            assertEquals(new.length, remapStatusOffset(old.length, before, after))
            assertEquals(old.length, remapStatusOffset(new.length, after, before))
        }
    }

    @Test fun removedStatusCannotMoveSelectionIntoTheNextComment() {
        val old = TreeMap<Int, OutputPart>()
        val new = TreeMap<Int, OutputPart>()
        val withStatus = formatNotes(notes, true, { "Changed or ambiguous" }) { i, kind -> old[i] = kind }
        val cleared = formatNotes(notes, true, { "" }) { i, kind -> new[i] = kind }
        val inside = withStatus.indexOf("ambiguous")
        assertEquals(cleared.indexOf("**Feedback**"), remapStatusOffset(inside, old, new))
    }

    @Test fun largeDocumentsUseHorizontalScrollingAndKeepAllText() {
        assertTrue(wrapPreview(markdown(notes)))
        val large = notes.first().copy(code = "val value = 23\n".repeat(15_000))
        val output = markdown(listOf(large))
        assertFalse(wrapPreview(output))
        assertTrue(output.contains(large.code))
        assertTrue(wrapPreview(markdown(listOf(large), false)))
        assertFalse(wrapPreview("x\n".repeat(18_000)))
    }
}
