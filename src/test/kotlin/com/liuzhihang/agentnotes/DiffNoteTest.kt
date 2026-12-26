package com.liuzhihang.agentnotes

import com.intellij.diff.util.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiffNoteTest {
    private val target = "a\n旧的🙂\nnext\nend"
    private val starts = listOf(0, 2, 7, 12)

    private fun mapped(text: String, column: Int, vararg lines: Int) =
        mapDiffStart(10, 10 + lines.lastIndex, column, text, target, starts::getOrNull) { lines[it - 10] }

    @Test fun mapsPartialColumnsMultilineAndNextLineStart() {
        assertEquals(3, mapped("的🙂\nnext\n", 1, 1, 2))
        assertEquals(4, mapped("🙂", 2, 1))
        assertEquals(6, mapped("\n", 4, 1))
        assertEquals(12, mapped("end", 0, 3))
    }

    @Test fun rejectsMixedSidesGapsAndStaleText() {
        assertNull(mapped("旧的🙂\nnext", 0, 1, -1))
        assertNull(mapped("旧的🙂\nnext", 0, 1, 3))
        assertNull(mapped("旧的🙂\nnext", 0, 1, 1))
        assertNull(mapped("next", 0, -1))
        assertNull(mapped("next", 0, 7))
        assertNull(mapped("NEXT", 0, 2))
        assertNull(mapped("next", 5, 1))
        assertNull(mapped("end\n", 0, 3))
    }

    @Test fun revisionPathsMayReferToDeletedFilesButNeverLeaveTheProject() {
        val base = "/repo"
        assertEquals("old/原名.java", revisionPath(base, "/repo/old/原名.java"))
        for (path in listOf("/repo-new/file", "/repo/../other", "/repo", "docs/name", "/tmp/file", "bad\u0000")) {
            assertNull(path, revisionPath(base, path))
        }
    }

    @Test fun neverAttachesARevisionToLocalContentOrAnotherRevision() {
        val old = Note(path = "review.md", diffSide = Side.LEFT, revision = "old")
        val current = old.copy(diffSide = Side.RIGHT, revision = null)
        val main = current.copy(diffSide = null)
        val left = NoteSource("review.md", "old")
        val working = NoteSource("review.md")
        assertTrue(left.matches(old))
        assertFalse(left.matches(current))
        assertFalse(working.matches(old))
        assertFalse(left.matches(old.copy(revision = "older")))
        assertFalse(left.matches(old.copy(path = "another.md")))
        assertTrue(working.matches(current))
        assertTrue(working.matches(main))
    }

    @Test fun sharedContextPrefersRightButNeverCombinesSides() {
        val both = listOf(Side.RIGHT, Side.LEFT)
        val left = intArrayOf(0, 1, -1, 2)
        val right = intArrayOf(0, -1, 1, 2)
        fun side(first: Int, last: Int) = both.firstOrNull { side ->
            mapDiffStart(first, last, 0, "x\n".repeat(last - first + 1), "x\nx\nx\n", { it * 2 }) {
                (if (side == Side.RIGHT) right else left)[it]
            } != null
        }
        assertEquals(Side.RIGHT, side(0, 0))
        assertEquals(Side.LEFT, side(0, 1))
        assertEquals(Side.RIGHT, side(2, 3))
        assertNull(side(1, 2))
    }

    @Test fun exportDistinguishesSidesAndKeepsTheSnapshotAheadOfFeedback() {
        val left = Note(1, "old.md", 2, 3, 4, "old\ncode", "why", diffSide = Side.LEFT, revision = "ab`cd")
        val right = left.copy(id = 2, path = "new.kt", diffSide = Side.RIGHT, revision = null)
        val text = markdown(listOf(left, right))
        assertTrue(text.startsWith("### #1 `old.md:L3-L4` · Diff Left · ``ab`cd``\n\n```markdown\nold\ncode\n```"))
        assertTrue(text.contains("### #2 `new.kt:L3-L4` · Diff Right\n\n```kotlin"))
        assertTrue(text.endsWith("**Feedback**\n\nwhy"))
    }

    @Test fun aMovingRevisionNameDoesNotIdentifyAnotherSnapshot() {
        val old = Note(path = "a.kt", code = "b", start = 2, diffSide = Side.LEFT, revision = "HEAD")
            .withRestoreGuard("a b")
        assertEquals(2, old.restoreStart("a b"))
        assertNull(old.restoreStart("a\nb"))
        assertNull(old.restoreStart("a b\nx"))
    }

    @Test fun workingDiffUsesLocalContextButRevisionDiffRequiresTheExactFile() {
        val source = "fun guest() {\n  return false\n}\nfun admin() {\n  return true\n}"
        val swapped = "fun guest() {\n  return true\n}\nfun admin() {\n  return false\n}"
        val selection = Note(path = "a.kt", start = source.indexOf("return false"), code = "return false",
            firstLine = 2, lastLine = 2, diffSide = Side.RIGHT)
        val working = selection.withRestoreGuard(source)
        assertNull(working.restoreStart(swapped))
        assertEquals(selection.start + 1, working.restoreStart("\n$source"))
        val history = selection.copy(diffSide = Side.LEFT, revision = "HEAD").withRestoreGuard(source)
        assertNull(history.restoreStart("\n$source"))
        assertNull(history.restoreStart("$source\n"))
        assertEquals(selection.start, history.restoreStart(source))
    }
}
