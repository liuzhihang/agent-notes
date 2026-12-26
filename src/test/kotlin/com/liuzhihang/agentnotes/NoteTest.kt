package com.liuzhihang.agentnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NoteTest {
    private val path = "src/样例.kt"

    private fun capture(path: String, text: CharSequence, start: Int, end: Int, lineNumber: (Int) -> Int) =
        snapshot(path, text, start, end, lineNumber).withRestoreGuard(text)

    private fun select(text: String, start: Int, end: Int): Note =
        capture(path, text, start, end) { offset -> text.take(offset).count { it == '\n' } }

    @Test fun snapshotEndsAtStartOfNextLine() {
        val source = "one\n起点🙂\n  内容\n末行"
        val note = select(source, source.indexOf("点"), source.indexOf("末"))
        assertEquals("点🙂\n  内容\n", note.code)
        assertEquals(source.indexOf("点"), note.start)
        assertEquals("src/样例.kt:L2-L3", note.location)
        assertEquals("", note.comment)
    }

    @Test fun changesOnEarlierLinesOnlyReportActualLineMovement() {
        val note = select("old\nexample", 4, 11)
        assertEquals("", note.movement(2, 2))
        assertEquals("Moved to L3", note.movement(3, 3))
        val multi = select("old\nfirst\nsecond", 4, 16)
        assertEquals("", multi.movement(2, 3))
        assertEquals("Moved to L1-L2", multi.movement(1, 2))
    }

    @Test fun newlineAndEndOfFileBelongToTheCorrectLine() {
        assertEquals("L1", select("a\nb", 1, 2).lines)
        val finalLine = select("a\nb", 2, 3)
        assertEquals("L2", finalLine.lines)
        assertEquals("b", finalLine.code)
        assertEquals(" \t", select(" \t", 0, 2).code)
    }

    @Test fun captureFreezesMutableSourceText() {
        val source = StringBuilder(" abc ")
        val note = capture(path, source, 0, source.length) { 0 }
        source.setCharAt(1, 'z')
        assertEquals(" abc ", note.code)
    }

    @Test fun rejectsEmptyAndOutOfBoundsRanges() {
        for ((start, end) in listOf(0 to 0, 1 to 0, -1 to 1, 0 to 2)) {
            expectInvalid { select("a", start, end) }
        }
    }

    @Test fun rejectsAbsoluteAndEscapingPaths() {
        for (invalid in listOf("/tmp/test", "C:\\src\\x", "\\\\host\\x", "../external", "src/../../external")) {
            expectInvalid { capture(invalid, "a", 0, 1) { 0 } }
            expectInvalid { markdown(listOf(Note(path = invalid))) }
        }
    }

    @Test fun markdownPreservesMultilineContentAndProtectsDelimiters() {
        val note = Note(
            id = 4, path = "src/`草稿`.kt", firstLine = 2, lastLine = 4,
            code = "  一🙂\n````\n\t末尾  \n", comment = "检查空白\n再确认结束行",
        )
        val output = markdown(listOf(note)) { "Moved to L5-L7" }
        assertTrue(output.contains("#4 ``src/`草稿`.kt:L2-L4``"))
        assertTrue(output.endsWith("**Feedback**\n\n检查空白\n再确认结束行"))
        assertTrue(output.contains("Current status:** Moved to L5-L7"))
        assertTrue(output.contains("\n`````kotlin\n  一🙂\n````\n\t末尾  \n`````\n"))
    }

    @Test fun originalMarkdownComesBeforeFeedbackEvenForOldNotes() {
        val line = "纯文案、链接和格式修正可以不建立运行时 contract，但不得借文档 change 修改行为"
        val note = Note(1, "docs/contract-design.md", 0, 18, 18, line, "测试")
        assertEquals(
            "### #1 `docs/contract-design.md:L18`\n\n```markdown\n$line\n```\n\n**Feedback**\n\n测试",
            markdown(listOf(note)),
        )
    }

    @Test fun codeInsideMarkdownDoesNotCloseTheOuterFence() {
        val snippet = "```java\nclass Example {}\n```\n"
        val note = Note(path = "docs/README.MD", code = snippet, comment = "Include imports")
        val text = markdown(listOf(note))
        assertTrue(text.contains("\n````markdown\n${snippet}````\n\n**Feedback**"))
    }

    @Test fun languageIsSafeAndBasedOnTheOriginalFile() {
        val cases = mapOf(
            "src/Test.java" to "java", "build.gradle.kts" to "kotlin", "src/api.ts" to "typescript",
            "a.py" to "python", "a.YML" to "yaml", "demo.json" to "json", "Dockerfile" to "dockerfile",
            "a.Markdown" to "markdown", "file.`x`" to "text", "x.weird" to "text", "dir.md/LICENSE" to "text",
        )
        for ((file, language) in cases) {
            val text = markdown(listOf(Note(path = file, code = "block")))
            assertTrue(file, text.contains("\n```$language\nblock\n```"))
        }
    }

    @Test fun markdownUsesOnlyRequestedNotesInInputOrderAndPreservesIds() {
        val all = listOf(
            Note(id = 3, path = "a.kt"), Note(id = 6, path = "b.kt"), Note(id = 9, path = "c.kt"),
        )
        val subset = markdown(listOf(all[2], all[0]))
        assertTrue(subset.startsWith("### #9 "))
        assertTrue(subset.contains("\n\n### #3 "))
        assertFalse(subset.contains("b.kt"))
        assertFalse(subset.contains("Current status"))
        assertEquals(3, Regex("(?m)^### #").findAll(markdown(all)).count())
        assertEquals(1, Regex("(?m)^### #").findAll(markdown(listOf(all[1]))).count())
        assertEquals("", markdown(emptyList()))
    }

    @Test fun oldNotesRequireTheOriginalOffsetAndLine() {
        val note = Note(start = 2, code = "abc")
        assertEquals(2, note.restoreStart("  abc"))
        assertEquals(null, note.restoreStart("intro abc"))
        assertEquals(null, note.restoreStart(" \nabc"))
        assertEquals(null, note.restoreStart("gone"))
        assertEquals(null, note.restoreStart("abc and abc"))
        assertEquals(null, Note(code = "aa", start = 8).restoreStart("aaa"))
    }

    @Test fun aUniqueReturnValueCannotJumpBetweenMethodsWithSimilarBodies() {
        fun policy(guest: Boolean, admin: Boolean) =
            "fun acceptsGuest() {\n  if (ready) {\n    return $guest\n  }\n}\n" +
                "fun acceptsAdmin() {\n  if (ready) {\n    return $admin\n  }\n}"
        val source = policy(false, true)
        val start = source.indexOf("return false")
        val note = select(source, start, start + "return false".length)
        assertEquals(null, note.restoreStart(policy(true, false)))
        assertEquals(null, note.restoreStart(policy(true, true)))
        assertEquals(null, note.restoreStart(policy(false, false)))
        assertEquals(start + 2, note.restoreStart("\n\n$source"))
        assertEquals(start + 1, note.restoreStart(source.replaceFirst("  if", "\n  if")))
        assertEquals(start, note.restoreStart(source))
    }

    @Test fun identicalNestedBodiesCannotMoveANoteBetweenMethods() {
        for (depth in listOf(6, 120)) {
            val shared = "    checkPolicy()\n".repeat(depth)
            fun method(name: String, value: Boolean) =
                "fun $name() {\n${shared}    return $value\n    // end\n    // rule\n}\n\n"
            val source = method("guest", false) + method("admin", true)
            val start = source.indexOf("return false")
            val note = select(source, start, start + "return false".length)
            assertEquals(start, note.restoreStart(source))
            assertEquals(null, note.restoreStart(method("guest", true) + method("admin", false)))
        }
    }

    @Test fun neverReattachesToTheWrongCopyOfRepeatedCode() {
        val note = select("x\nx\n", 0, 1)
        assertEquals(0, note.restoreStart("x\nx\n"))
        assertEquals(null, note.restoreStart("y\nx\n"))
        assertEquals(null, note.restoreStart("x\n"))
        assertEquals(null, note.restoreStart("\nx\nx\n"))
        assertEquals(0, Note(code = "x", repeatedIn = "x\nx\n".hashCode()).restoreStart("x\nx\n"))
        assertEquals(null, select("abc", 0, 3).restoreStart("abc abc"))
    }

    @Test fun undoRechecksOnlyTheOriginalAnchor() {
        val note = select("a\nabc", 2, 5)
        assertEquals(2, note.restoreStart("a\nabc", expected = 2))
        assertEquals(null, note.restoreStart("a\ndef\nabc", expected = 2))
        assertEquals(null, note.restoreStart("a\ndef\nabc"))
        assertEquals(3, note.restoreStart("\na\nabc", expected = 3))
        assertEquals(null, note.restoreStart("\na\nabc", expected = 2))
    }

    private fun expectInvalid(action: () -> Unit) {
        try {
            action()
            fail("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // Expected for invalid paths and selections.
        }
    }
}
