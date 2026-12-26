package com.liuzhihang.agentnotes

import com.intellij.diff.util.Side
import com.intellij.util.xmlb.annotations.Property
import com.intellij.util.xmlb.annotations.Transient
import java.security.MessageDigest
import java.util.HexFormat

enum class NoteTarget { SELECTION, FILE, DIRECTORY }

private fun lineRange(first: Int, last: Int) = if (first == last) "L$first" else "L$first-L$last"

data class Note(
    @field:Property val id: Int = 0,
    @field:Property val path: String = "",
    @field:Property val start: Int = 0,
    @field:Property val firstLine: Int = 1,
    @field:Property val lastLine: Int = 1,
    @field:Property val code: String = "",
    @field:Property val comment: String = "",
    @field:Property val repeatedIn: Int? = null,
    @field:Property val diffSide: Side? = null,
    @field:Property val revision: String? = null,
    @field:Property val revisionDigest: String? = null,
    @field:Property val target: NoteTarget = NoteTarget.SELECTION,
    @field:Property val documentDigest: String? = null,
    @field:Property val contextDigest: String? = null,
    @field:Transient private val ordinal: Int? = null,
) {
    // The workspace ID is a stable key for anchors and actions. Only the visible number closes gaps.
    val number: Int get() = ordinal ?: id

    internal fun atPosition(index: Int) = if (number == index + 1) this else copy(ordinal = index + 1)

    val isSelection: Boolean
        get() = target == NoteTarget.SELECTION

    val lines: String
        get() = lineRange(firstLine, lastLine)

    internal fun movement(first: Int, last: Int): String =
        if (first == firstLine && last == lastLine) "" else "Moved to ${lineRange(first, last)}"

    val location: String
        get() = when (target) {
            NoteTarget.SELECTION -> "$path:$lines"
            NoteTarget.FILE -> path
            NoteTarget.DIRECTORY -> "$path/"
        }

    val scopeLabel: String
        get() = when (target) {
            NoteTarget.SELECTION -> lines
            NoteTarget.FILE -> "Whole file"
            NoteTarget.DIRECTORY -> "Directory"
        }

    val sideLabel: String
        get() = when (diffSide) {
            Side.LEFT -> "Left"
            Side.RIGHT -> "Right"
            null -> ""
        }

    val reference: String
        get() = if (diffSide == null) scopeLabel else "$sideLabel · $scopeLabel"

    val excerpt: String
        get() = code.take(120).trim().substringBefore('\n')

    val description: String
        get() = listOfNotNull(location, scopeLabel.takeUnless { isSelection }, sideLabel.ifBlank { null }, revision)
            .joinToString(" · ")

    // Derive this from the snapshot path so existing notes and missing files work offline.
    val language: String
        get() {
            val name = path.substringAfterLast('/').lowercase()
            if (name == "dockerfile" || name.startsWith("dockerfile.")) return "dockerfile"
            if (name == "makefile") return "makefile"
            return when (val ext = name.substringAfterLast('.', "")) {
                "md", "markdown", "mdown", "mkd" -> "markdown"
                "kt", "kts" -> "kotlin"
                "py", "pyi" -> "python"
                "js", "mjs", "cjs" -> "javascript"
                "ts", "mts", "cts" -> "typescript"
                "rs" -> "rust"
                "rb" -> "ruby"
                "cs" -> "csharp"
                "cc", "cxx", "hpp" -> "cpp"
                "h" -> "c"
                "sh", "zsh" -> "bash"
                "yml" -> "yaml"
                "gradle" -> "groovy"
                "htm" -> "html"
                "java", "scala", "groovy", "c", "cpp", "go", "swift", "dart", "php", "lua", "sql",
                "html", "css", "scss", "less", "jsx", "tsx", "vue", "svelte", "xml", "json", "jsonc",
                "yaml", "toml", "ini", "properties", "bash", "diff", "mdx" -> ext
                else -> "text"
            }
        }
}

internal fun isRelativePath(path: String) =
    path.isNotBlank() && !path.startsWith('/') && !path.startsWith('\\') &&
        !Regex("^[A-Za-z]:").containsMatchIn(path) && ".." !in path.split('/', '\\')

internal fun String.contentDigest(): String =
    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(toByteArray()))

// Include the surrounding block, not just a shared line such as "if (ready) {".
// Bound the work for long lines and keep only the fingerprint in the workspace.
private fun String.contextAt(start: Int, end: Int): String? {
    val from = maxOf(0, start - 1024)
    val prefix = substring(from, start)
    // A long shared body may hide the enclosing method. Do not use a repeated
    // window as proof that the selection moved to another offset.
    if (prefix.length == 1024 && (indexOf(prefix) != from || indexOf(prefix, from + 1) >= 0)) return null
    val before = prefix.lineSequence().filterNot(String::isBlank).joinToString("\n")
    val after = substring(end, end + minOf(1024, length - end)).lineSequence()
        .filterNot(String::isBlank).take(3).joinToString("\n")
    return "${before.length}:$before$after".contentDigest()
}

private fun String.lineAt(offset: Int): Int {
    var line = 1
    var from = 0
    while (from < offset) {
        val next = indexOf('\n', from)
        if (next !in from until offset) break
        line++
        from = next + 1
    }
    return line
}

internal fun Note.restoreStart(text: CharSequence, expected: Int? = null, digest: String? = null): Int? {
    if (!isSelection || code.isEmpty()) return null
    if (expected != null && !text.regionMatches(expected, code, 0, code.length)) return null
    val source = text.toString()
    val original = start.takeIf { (expected == null || it == expected) && source.regionMatches(it, code, 0, code.length) }
    // A revision label such as HEAD can refer to new content after the viewer reopens.
    if (revision != null) {
        return original.takeIf { revisionDigest == (digest ?: source.contentDigest()) }
    }
    // The whole batch shares this digest. Unchanged files need no per-note search.
    if (documentDigest != null && documentDigest == (digest ?: source.contentDigest())) return original
    // An originally repeated snippet can become unique just because one copy was edited.
    if (repeatedIn != null) {
        return original.takeIf { documentDigest == null && source.hashCode() == repeatedIn }
    }
    if (contextDigest == null) {
        // An ambiguous context requires an unchanged document. Legacy notes
        // have no digest and may only be verified at the original offset and line.
        if (documentDigest != null || original == null || source.lineAt(start) != firstLine) return null
    }
    val found = source.indexOf(code)
    if (found < 0 || source.indexOf(code, found + 1) != -1) return null
    if (contextDigest != null && source.contextAt(found, found + code.length) != contextDigest) return null
    return found
}

internal fun snapshot(path: String, text: CharSequence, start: Int, end: Int, lineNumber: (Int) -> Int): Note {
    require(isRelativePath(path))
    require(start >= 0 && end <= text.length && start < end) { "Expected a non-empty selection" }
    val code = text.subSequence(start, end).toString()
    return Note(
        path = path,
        start = start,
        firstLine = lineNumber(start) + 1,
        lastLine = lineNumber(end - 1) + 1,
        code = code,
    )
}

internal fun Note.withRestoreGuard(text: CharSequence): Note {
    val source = text.toString()
    if (revision != null) return copy(revisionDigest = source.contentDigest())
    val repeated = source.indexOf(code) != start || source.indexOf(code, start + 1) != -1
    return copy(
        documentDigest = source.contentDigest(),
        repeatedIn = if (repeated) source.hashCode() else null,
        contextDigest = if (repeated) null else source.contextAt(start, start + code.length),
    )
}

private fun backtickDelimiter(value: String, minimum: Int): String {
    if ('`' !in value) return "`".repeat(minimum)
    val longest = Regex("`+").findAll(value).maxOfOrNull { it.value.length } ?: 0
    return "`".repeat(maxOf(minimum, longest + 1))
}

// Shorten full Git object names only. Preserve other revision labels.
private val fullCommitId = Regex("(?:[a-fA-F0-9]{40}|[a-fA-F0-9]{64})")

fun markdown(notes: List<Note>, includeCode: Boolean = true, status: (Note) -> String = { "" }): String =
    formatNotes(notes, includeCode, status) { _, _ -> }

internal enum class OutputPart { HEADING, LOCATION, METADATA, CODE, STATUS, FEEDBACK_LABEL, FEEDBACK }

// Mark the actual section boundaries while writing. Code and comments can themselves contain Markdown.
internal fun formatNotes(
    notes: List<Note>, includeCode: Boolean, status: (Note) -> String, mark: (Int, OutputPart) -> Unit,
): String = buildString {
    for ((index, note) in notes.withIndex()) {
        if (index > 0) append("\n\n")
        require(isRelativePath(note.path))
        val span = backtickDelimiter(note.location, 1)
        val padding = if (note.location.startsWith('`') || note.location.startsWith(' ') ||
            note.location.endsWith('`') || note.location.endsWith(' ')) " " else ""
        mark(length, OutputPart.HEADING)
        append("### #${note.number} ")
        mark(length, OutputPart.LOCATION)
        append("$span$padding${note.location}$padding$span")
        if (!note.isSelection || note.diffSide != null || note.revision != null) mark(length, OutputPart.METADATA)
        if (!note.isSelection) append(" · ${note.scopeLabel}")
        if (note.diffSide != null) append(" · Diff ${note.sideLabel}")
        note.revision?.let { revision ->
            val label = if (fullCommitId.matches(revision)) revision.take(8) else revision
            val ticks = backtickDelimiter(label, 1)
            val pad = if (label.startsWith('`') || label.endsWith('`')) " " else ""
            append(" · $ticks$pad$label$pad$ticks")
        }
        append("\n\n")
        if (includeCode && note.isSelection) {
            val fence = backtickDelimiter(note.code, 3)
            mark(length, OutputPart.METADATA)
            appendLine(fence + note.language)
            mark(length, OutputPart.CODE)
            append(note.code)
            if (!note.code.endsWith('\n')) appendLine()
            mark(length, OutputPart.METADATA)
            appendLine(fence)
            appendLine()
        }
        val current = status(note)
        if (current.isNotBlank()) {
            mark(length, OutputPart.STATUS)
            appendLine("**Current status:** $current")
            appendLine()
        }
        mark(length, OutputPart.FEEDBACK_LABEL)
        append("**Feedback**\n\n")
        mark(length, OutputPart.FEEDBACK)
        append(note.comment)
    }
}
