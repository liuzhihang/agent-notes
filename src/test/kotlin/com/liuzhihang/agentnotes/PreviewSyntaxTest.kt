package com.liuzhihang.agentnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewSyntaxTest {
    private val kotlin = Note(1, "src/示例.kt", code = "val s = \"🙂`\"", comment = "Check user_id")
    private val java = Note(2, "src/App.java", code = "\treturn null;\n", comment = "Handle `null` here")
    private val docs = Note(3, "notes.mdown", code = "### #4\n```\n**Feedback**", comment = "1. Update docs")

    private fun blocks(notes: List<Note>, include: Boolean): List<SyntaxBlock> {
        val parts = sortedMapOf<Int, OutputPart>()
        val output = formatNotes(notes, include, { "Moved to L10" }) { offset, part -> parts[offset] = part }
        val blocks = syntaxBlocks(output, parts, notes).toList()
        for (block in blocks) assertEquals(block.text, output.substring(block.start, block.start + block.text.length))
        assertTrue(blocks.zipWithNext().all { (left, right) -> left.start + left.text.length <= right.start })
        return blocks
    }

    @Test fun resolvesEachOriginalAndMarkdownCommentIndependently() {
        val blocks = blocks(listOf(kotlin, java, docs, kotlin), true)
        assertEquals(
            listOf("示例.kt", "App.java", "preview.md", "preview.md", "preview.md", "示例.kt"),
            blocks.map { it.fileName },
        )
        assertEquals(listOf(kotlin.code, java.code, java.comment, docs.code, docs.comment, kotlin.code),
            blocks.map { it.text })
    }

    @Test fun disablingCodeKeepsOnlyReviewerMarkdown() {
        val blocks = blocks(listOf(kotlin, java, docs), false)
        assertEquals(listOf(java.comment, docs.comment), blocks.map { it.text })
    }

    @Test fun hugeSelectionStaysInTheOutputWithoutBlockingLaterBlocks() {
        val huge = kotlin.copy(code = "x".repeat(100_000))
        assertTrue(markdown(listOf(huge)).contains(huge.code))
        assertEquals(listOf(kotlin.code), blocks(listOf(huge, kotlin), true).map { it.text })
    }
}
