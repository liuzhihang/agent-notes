package com.liuzhihang.agentnotes

import com.intellij.openapi.application.EDT
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorColorsScheme
import com.intellij.openapi.project.Project
import com.intellij.ui.ColorUtil
import com.intellij.util.ui.JBUI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Color
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.util.TreeMap
import javax.swing.JTextArea
import javax.swing.plaf.basic.BasicTextAreaUI
import javax.swing.text.Element
import javax.swing.text.PlainView
import javax.swing.text.Segment
import javax.swing.text.TabExpander
import javax.swing.text.Utilities
import javax.swing.text.View
import javax.swing.text.WrappedPlainView

// A wrapped Swing view remeasures every line whenever the window changes width.
internal fun wrapPreview(output: String): Boolean {
    if (output.length > 128 * 1024) return false
    if (output.length < 4096) return true
    var offset = 0
    repeat(4096) {
        val next = output.indexOf('\n', offset)
        if (next < 0) return true
        offset = next + 1
    }
    return false
}

internal class MarkdownArea(private val project: Project, private val scope: CoroutineScope) : JTextArea() {
    var parts = TreeMap<Int, OutputPart>()
        private set
    var spans = TreeMap<Int, SyntaxSpan>()
        private set
    private var coloring: Job? = null
    private var dividers: List<Int> = emptyList()

    init {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        tabSize = 4
        getAccessibleContext().accessibleName = "Markdown preview"
    }

    override fun updateUI() {
        setUI(PreviewTextUI(this))
        val scheme = EditorColorsManager.getInstance().globalScheme
        font = codeFont()
        background = scheme.defaultBackground
        foreground = scheme.defaultForeground
        caretColor = Color(0, 0, 0, 0)
        // Leave the per-note controls outside the copied text and the scrollbar's hit area.
        border = JBUI.Borders.empty(8, 12, 8, 48)
    }

    fun showDividers(rows: List<Int>) {
        if (dividers == rows) return
        dividers = rows
        repaint(visibleRect)
    }

    override fun paintComponent(g: Graphics) {
        paintText(g)
        val view = visibleRect
        g.color = ColorUtil.mix(background, foreground, 0.14)
        for (y in dividers) g.drawLine(view.x + insets.left, y, view.x + view.width - gap(20), y)
    }

    private fun paintText(g: Graphics) {
        if (lineWrap || width <= visibleRect.width) return super.paintComponent(g)
        // The action column stays at the visible right edge during horizontal scrolling.
        val view = visibleRect
        val copy = g.create()
        try {
            copy.color = background
            copy.fillRect(view.x, view.y, view.width, view.height)
            copy.clipRect(view.x, view.y, (view.width - insets.right).coerceAtLeast(0), view.height)
            super.paintComponent(copy)
        } finally {
            copy.dispose()
        }
    }

    override fun scrollRectToVisible(rect: Rectangle) {
        if (lineWrap) super.scrollRectToVisible(rect)
        else super.scrollRectToVisible(Rectangle(rect.x, rect.y, rect.width + insets.right, rect.height))
    }

    fun fill(output: String, boundaries: TreeMap<Int, OutputPart>, notes: List<Note>) {
        stop()
        dividers = emptyList()
        parts = boundaries
        spans = TreeMap()
        val wrap = wrapPreview(output)
        // Never install the wrapped view while the large document is still attached.
        if (!wrap) lineWrap = false
        text = output
        if (wrap) lineWrap = true
        // A fill owns its immutable boundaries. Fast checkbox changes cancel the previous parse.
        coloring = scope.launch(Dispatchers.EDT) {
            val result = withContext(Dispatchers.Default) {
                previewSyntax(project, output, boundaries, notes).associateByTo(TreeMap()) { it.start }
            }
            if (boundaries === parts) {
                spans = result
                repaint()
            }
        }
    }

    fun stop() {
        coloring?.cancel()
    }
}

private fun SyntaxSpan.color(scheme: EditorColorsScheme): Color? {
    for (index in keys.indices.reversed()) {
        val attributes = scheme.getAttributes(keys[index]) ?: continue
        attributes.foregroundColor?.let { return it }
        // Markdown themes often set just weight or emphasis. Keep the plain view's glyph widths.
        if (attributes.fontType != Font.PLAIN) {
            return scheme.getAttributes(DefaultLanguageHighlighterColors.KEYWORD)?.foregroundColor ?: NoteColors.link
        }
    }
    return null
}

// Only paint the visible token runs. Selection, wrapping, tab stops and text copying stay native.
private class PreviewTextUI(private val area: MarkdownArea) : BasicTextAreaUI() {
    override fun create(elem: Element): View = if (area.lineWrap) {
        object : WrappedPlainView(elem, true) {
            override fun drawUnselectedText(g: Graphics2D, x: Float, y: Float, p0: Int, p1: Int) =
                paintRuns(g, x, y, p0, p1, lineBuffer, this)
        }
    } else {
        object : PlainView(elem) {
            override fun drawUnselectedText(g: Graphics2D, x: Float, y: Float, p0: Int, p1: Int) =
                paintRuns(g, x, y, p0, p1, lineBuffer, this)
        }
    }

    private fun paintRuns(
        g: Graphics2D, x: Float, y: Float, p0: Int, p1: Int, buffer: Segment, tabs: TabExpander,
    ): Float {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        val scheme = EditorColorsManager.getInstance().globalScheme
        val normal = scheme.defaultForeground
        var at = p0
        var left = x
        while (at < p1) {
            val token = area.spans.floorEntry(at)?.value?.takeIf { at < it.end }
            val end = minOf(token?.end ?: area.spans.higherKey(at) ?: p1, area.parts.higherKey(at) ?: p1, p1)
            g.color = token?.color(scheme) ?: when (area.parts.floorEntry(at)?.value) {
                OutputPart.HEADING, OutputPart.METADATA -> ColorUtil.mix(scheme.defaultBackground, normal, 0.74)
                OutputPart.LOCATION -> NoteColors.link
                OutputPart.FEEDBACK_LABEL -> ColorUtil.mix(normal, NoteColors.link, 0.18)
                OutputPart.STATUS -> NoteColors.warning
                else -> normal
            }
            area.document.getText(at, end - at, buffer)
            left = Utilities.drawTabbedText(buffer, left, y, g, tabs, at)
            at = end
        }
        return left
    }
}
