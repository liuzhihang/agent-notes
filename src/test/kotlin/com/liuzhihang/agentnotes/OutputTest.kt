package com.liuzhihang.agentnotes

import com.intellij.diff.util.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputTest {
    private val revision = "abcd1234".repeat(5)
    private val note = Note(
        id = 8, path = "docs/示例.md", start = 19, firstLine = 3, lastLine = 4,
        code = " 私有片段🙂\n```\n", comment = "Keep this\n\nsecond paragraph.",
        diffSide = Side.LEFT, revision = revision, revisionDigest = "private fingerprint",
    )

    @Test fun defaultIncludesTheExactOriginalBeforeFeedback() {
        val output = markdown(listOf(note))
        assertEquals(output, markdown(listOf(note), includeCode = true))
        assertTrue(output.contains("\n````markdown\n${note.code}````\n\n**Feedback**"))
        assertTrue(output.endsWith(note.comment))
        assertFalse(output.contains("private fingerprint"))
    }

    @Test fun disablingCodeOmitsBothFenceAndSnapshotButKeepsTheLocator() {
        val plain = markdown(listOf(note), includeCode = false) { "Moved to L8-L9" }
        assertEquals(
            "### #8 `docs/示例.md:L3-L4` · Diff Left · `abcd1234`\n\n" +
                "**Current status:** Moved to L8-L9\n\n**Feedback**\n\n${note.comment}", plain,
        )
        assertFalse(plain.contains("私有片段"))
        assertTrue(markdown(listOf(note)).contains("私有片段"))
    }

    @Test fun codeSwitchDoesNotStripMarkdownWrittenByTheReviewer() {
        val feedback = "Try this instead\n\n```kotlin\nreturn null\n```"
        val output = markdown(listOf(note.copy(comment = feedback)), includeCode = false)
        assertTrue(output.endsWith(feedback))
        assertFalse(output.contains("私有片段"))
    }

    @Test fun bothFormatsAbbreviateCommitIdsButKeepNamedRevisions() {
        for (include in listOf(false, true)) {
            assertTrue(markdown(listOf(note), include).contains(" · `abcd1234`"))
            for (label in listOf("release-2026.12.26", "1234567890", "2026.12.26", "HEAD~12")) {
                assertTrue(markdown(listOf(note.copy(revision = label)), include).contains(" · `$label`"))
            }
        }
    }

    @Test fun subsetsKeepTheirOrderAndOnlyTheirOwnMetadata() {
        val right = note.copy(id = 13, path = "src/A.kt", diffSide = Side.RIGHT, revision = null)
        for (include in listOf(true, false)) {
            val output = markdown(listOf(right, note), include)
            assertTrue(output.startsWith("### #13 `src/A.kt:L3-L4` · Diff Right\n"))
            assertTrue(output.contains("\n### #8 "))
            assertEquals(include, output.contains(note.code))
            assertEquals("", markdown(emptyList(), include))
        }
    }
}
