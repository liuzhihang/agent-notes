package com.liuzhihang.agentnotes

import java.nio.file.InvalidPathException
import java.nio.file.Path

internal data class NoteSource(val path: String, val revision: String? = null) {
    fun matches(note: Note) = note.path == path && note.revision == revision
}

// Historical paths can refer to deleted files. Never substitute a viewer’s syntax-highlight file.
internal fun revisionPath(root: String, absolute: String): String? = try {
    val base = Path.of(root).normalize()
    val file = Path.of(absolute).normalize()
    if (!file.isAbsolute || !file.startsWith(base)) null
    else base.relativize(file).joinToString("/").takeIf(::isRelativePath)
} catch (_: InvalidPathException) {
    null
}

// Both directions use zero-based source lines and UTF-16 columns. End is exclusive,
// so the caller supplies the line containing the last selected character.
internal inline fun mapDiffStart(
    firstLine: Int, lastLine: Int, column: Int, code: String, target: CharSequence,
    lineStart: (Int) -> Int?, convert: (Int) -> Int,
): Int? {
    val first = convert(firstLine)
    if (first < 0) return null
    val start = (lineStart(first) ?: return null) + column
    if (start >= (lineStart(first + 1) ?: target.length)) return null
    for (line in firstLine + 1..lastLine) {
        if (convert(line) != first + (line - firstLine)) return null
    }
    return start.takeIf { target.regionMatches(it, code, 0, code.length) }
}
