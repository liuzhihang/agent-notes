package com.liuzhihang.agentnotes

import com.intellij.openapi.application.readAction
import com.intellij.openapi.diagnostic.ControlFlowException
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.HighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.FileTypeRegistry
import com.intellij.openapi.fileTypes.PlainTextFileType
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.CancellationException

internal data class SyntaxSpan(val start: Int, val end: Int, val keys: Array<TextAttributesKey>)

internal data class SyntaxBlock(val start: Int, val fileName: String, val text: String)

private val markdownHint = Regex(
    """(?m)^[ \t]{0,3}(?:#{1,6}\s|>|[-+*]\s|\d{1,9}[.)]\s|~~~|[-=]{3,}$)|`|\*\*|__|~~|\]\(|(?<!\w)[*_](?=\S)"""
)

// Only the optional decoration is bounded. The preview and clipboard retain the full original text.
internal fun syntaxBlocks(output: String, parts: Map<Int, OutputPart>, notes: List<Note>) = sequence {
    var index = -1
    var remaining = 256 * 1024
    for ((start, part) in parts) {
        if (part == OutputPart.HEADING) {
            if (++index >= minOf(notes.size, 512)) break
            continue
        }
        val note = notes.getOrNull(index) ?: continue
        val text = when (part) {
            OutputPart.CODE -> note.code
            OutputPart.FEEDBACK -> note.comment
            else -> continue
        }
        if (text.isEmpty() || text.length > 64 * 1024 || text.length > remaining) continue
        remaining -= text.length
        if (part == OutputPart.FEEDBACK && !markdownHint.containsMatchIn(text)) continue
        if (!output.startsWith(text, start)) continue
        // Normalise Markdown aliases such as .mdown that the bundled file type doesn't register.
        val name = if (part == OutputPart.FEEDBACK || note.language == "markdown") {
            "preview.md"
        } else note.path.substringAfterLast('/')
        yield(SyntaxBlock(start, name, text))
    }
}

private const val MAX_SPANS = 32_768

internal suspend fun previewSyntax(
    project: Project, output: String, parts: Map<Int, OutputPart>, notes: List<Note>,
): List<SyntaxSpan> {
    val spans = ArrayList<SyntaxSpan>()
    for (block in syntaxBlocks(output, parts, notes)) {
        currentCoroutineContext().ensureActive()
        if (project.isDisposed || spans.size >= MAX_SPANS) break
        try {
            // A write action can restart this read. Publish only the completed block.
            spans.addAll(readAction { block.highlight(project, MAX_SPANS - spans.size) })
        } catch (e: RuntimeException) {
            if (e is CancellationException || e is ControlFlowException) throw e
            // A language plugin can reject an incomplete selection. Keep that block plain.
        } catch (_: LinkageError) {
            // An optional language provider is unavailable.
        }
    }
    return spans
}

private fun SyntaxBlock.highlight(project: Project, limit: Int): List<SyntaxSpan> {
    val type = FileTypeRegistry.getInstance().getFileTypeByFileName(fileName)
    if (type.isBinary || type == PlainTextFileType.INSTANCE) return emptyList()
    val highlighter = SyntaxHighlighterFactory.getSyntaxHighlighter(type, project, null) ?: return emptyList()
    val lexer = highlighter.highlightingLexer
    lexer.start(text)
    val result = ArrayList<SyntaxSpan>()
    var previousEnd = 0
    while (result.size < limit) {
        ProgressManager.checkCanceled()
        val token = lexer.tokenType ?: break
        val from = lexer.tokenStart
        val to = lexer.tokenEnd
        if (from < previousEnd || to <= from || to > text.length) break
        val keys = highlighter.getTokenHighlights(token)
        if (keys.any { it != HighlighterColors.TEXT && it != HighlighterColors.NO_HIGHLIGHTING }) {
            result.add(SyntaxSpan(start + from, start + to, keys))
        }
        previousEnd = to
        lexer.advance()
    }
    // IDEA's Markdown lexer leaves heading text and inline emphasis to a later PSI
    // annotator. Supply those accents locally, without opening a file or running inspections.
    if (fileName != "preview.md" || result.none { span -> span.keys.any { it.externalName.startsWith("MARKDOWN_") } }) {
        return result
    }
    return markdownAccents(result, limit)
}

private val emphasis = Regex("""(?m)^ {0,3}#{1,6}[ \t]+[^\r\n]+|(?<!`)`[^`\r\n]+`(?!`)|\*\*[^*\r\n]+\*\*""")

private fun SyntaxBlock.markdownAccents(tokens: List<SyntaxSpan>, limit: Int): List<SyntaxSpan> {
    val result = ArrayList<SyntaxSpan>()
    var index = 0
    for (match in emphasis.findAll(text)) {
        ProgressManager.checkCanceled()
        val from = start + match.range.first
        val to = start + match.range.last + 1
        while (index < tokens.size && tokens[index].end <= from) result.add(tokens[index++])
        if (result.size >= limit) break
        // Leave code fences and embedded markup to the IDE lexer.
        var next = index
        var plain = false
        while (next < tokens.size && tokens[next].start < to) {
            if (tokens[next++].keys.any { it.externalName in markdownTextKeys }) plain = true
        }
        if (!plain) continue
        val color = when (match.value.first()) {
            '`' -> DefaultLanguageHighlighterColors.STRING
            '*' -> DefaultLanguageHighlighterColors.KEYWORD
            else -> DefaultLanguageHighlighterColors.METADATA
        }
        result.add(SyntaxSpan(from, to, arrayOf(color)))
        index = next
    }
    while (index < tokens.size && result.size < limit) result.add(tokens[index++])
    return if (result.size <= limit) result else result.subList(0, limit)
}

private val markdownTextKeys = setOf("MARKDOWN_TEXT", "MARKDOWN_HEADER_MARKER", "MARKDOWN_BOLD_MARKER", "MARKDOWN_CODE_SPAN_MARKER")
