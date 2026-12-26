package com.liuzhihang.agentnotes

import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.EDT
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.RangeMarker
import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.event.DocumentEvent
import com.intellij.openapi.editor.event.DocumentListener
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.editor.event.EditorFactoryListener
import com.intellij.openapi.editor.ex.EditorGutterComponentEx
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.startup.ProjectActivity
import com.intellij.openapi.util.text.StringUtil
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileCreateEvent
import com.intellij.openapi.vfs.newvfs.events.VFileDeleteEvent
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent
import com.intellij.openapi.vfs.newvfs.events.VFilePropertyChangeEvent
import com.intellij.util.ui.JBUI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Component
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.Shape
import java.awt.event.MouseEvent
import java.awt.font.FontRenderContext
import javax.swing.Icon
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

// Dynamic installation can leave editors open that predate the listener.
class AttachOpenEditors : ProjectActivity {
    override suspend fun execute(project: Project) = withContext(Dispatchers.EDT) {
        EditorFactory.getInstance().editorList.filter { it.project == project }
            .forEach { project.service<ReviewNotes>().attach(it) }
    }
}

class NoteEditors : EditorFactoryListener {
    override fun editorCreated(event: EditorFactoryEvent) {
        val editor = event.editor
        val project = editor.project ?: return
        if (editor.editorKind != EditorKind.MAIN_EDITOR || project.isDefault) return
        SwingUtilities.invokeLater {
            if (!editor.isDisposed && !project.isDisposed) project.service<ReviewNotes>().attach(editor)
        }
    }

    override fun editorReleased(event: EditorFactoryEvent) {
        val editor = event.editor
        val project = editor.project ?: return
        if (!project.isDisposed) project.getServiceIfCreated(ReviewNotes::class.java)?.detach(editor)
    }
}

// An editor can stay open when its file or a parent directory moves.
class NoteFileMoves : BulkFileListener {
    override fun after(events: List<VFileEvent>) {
        val moved = events.mapNotNull {
            when {
                it is VFileMoveEvent -> it.file
                it is VFilePropertyChangeEvent && it.isRename -> it.file
                else -> null
            }
        }
        if (moved.isEmpty() && events.none { it is VFileCreateEvent || it is VFileDeleteEvent }) return
        for (project in ProjectManager.getInstance().openProjects) {
            val notes = project.getServiceIfCreated(ReviewNotes::class.java) ?: continue
            notes.filesChanged(moved)
        }
    }
}

private val selectionKey = TextAttributesKey.createTextAttributesKey(
    "AGENT_NOTES_SELECTION", EditorColors.IDENTIFIER_UNDER_CARET_ATTRIBUTES
)

private val diffKey = TextAttributesKey.createTextAttributesKey(
    "AGENT_NOTES_DIFF", EditorColors.REFERENCE_HYPERLINK_COLOR
)

// One source document can have main, split-diff and unified projections at the same time.
internal class DocumentNotes(
    private val document: Document,
    val source: NoteSource,
    private val scope: CoroutineScope,
    private val positionChanged: () -> Unit,
) : Disposable {
    private val views = mutableMapOf<Editor, NoteView>()
    private val anchors = mutableMapOf<Int, Anchor>()
    // Null means an initial search. Undo must restore the last confirmed offset.
    private val pending = mutableMapOf<Int, Int?>()
    private var priority: Int? = null
    private var restoration: Job? = null

    init {
        document.addDocumentListener(object : DocumentListener {
            override fun documentChanged(event: DocumentEvent) {
                var changed = false
                for (anchor in anchors.values) if (anchor.changed(event)) changed = true
                if (pending.isNotEmpty()) restore(debounce = true)
                if (changed) positionChanged()
            }
        }, this)
    }

    fun attach(view: NoteView, notes: List<Note>, known: Note?) {
        val added = views.putIfAbsent(view.editor, view) == null
        val previous = pending.size
        for (note in notes) {
            val anchor = anchors[note.id]
            if (anchor == null) {
                val created = Anchor(note)
                anchors[note.id] = created
                if (known?.id == note.id) created.locate(note.start) else pending[note.id] = null
            } else if (added) anchor.paint(view)
        }
        if (pending.size != previous) restore()
    }

    // Search one immutable version off the EDT. A newer edit invalidates the entire result.
    private fun restore(debounce: Boolean = false) {
        restoration?.cancel()
        restoration = scope.launch(Dispatchers.EDT) {
            if (debounce) delay(120)
            val first = priority?.takeIf { it in pending }
            val ids = if (first == null) pending.keys else listOf(first)
            val batch = ids.mapNotNull { id -> anchors[id]?.note?.let { it to pending[id] } }
            val stamp = document.modificationStamp
            val text = document.immutableCharSequence
            val starts = withContext(Dispatchers.Default) {
                val source = text.toString()
                val needsDigest = batch.any { (note, _) -> note.revision != null || note.documentDigest != null }
                val digest = if (needsDigest) source.contentDigest() else null
                batch.associate { (note, expected) ->
                    ensureActive()
                    note.id to note.restoreStart(source, expected, digest)
                }
            }
            if (document.modificationStamp != stamp) {
                restore(debounce = true)
                return@launch
            }
            for ((id, offset) in starts) {
                pending.remove(id)
                anchors[id]?.locate(offset)
            }
            priority = null
            restoration = null
            if (pending.isNotEmpty()) restore()
            positionChanged()
        }
    }

    // A click preempts bulk work. Only retry a failed match after the document has changed.
    suspend fun awaitLocation(note: Note) {
        val anchor = anchors[note.id] ?: return
        if (anchor.start != null || anchor.failedAt == document.modificationStamp) return
        if (note.id !in pending) {
            pending[note.id] = null
            positionChanged()
        }
        priority = note.id
        restore()
        while (note.id in pending) {
            val job = restoration ?: return
            job.join()
            if (job === restoration) return
        }
    }

    fun checking(note: Note) = note.id in pending

    fun currentStart(note: Note) = anchors[note.id]?.start

    fun repaint(view: NoteView, clear: Boolean) {
        for (anchor in anchors.values) {
            anchor.highlights.remove(view.editor)?.dispose()
            if (!clear) anchor.paint(view)
        }
    }

    fun update(note: Note) {
        val anchor = anchors[note.id] ?: return
        anchor.note = note
        views.values.forEach(anchor::paint)
    }

    fun delete(id: Int, remaining: Map<Int, Note>) {
        pending.remove(id)
        anchors.remove(id)?.invalidate()
        // Renumber icons in place. Keep the original range marker and the mapped Diff offsets.
        for ((key, anchor) in anchors) {
            val note = remaining[key] ?: continue
            if (note.number == anchor.note.number) continue
            anchor.note = note
            for ((editor, highlight) in anchor.highlights) {
                if (!editor.isDisposed && highlight.isValid) highlight.gutterIconRenderer = NoteBadge(editor, note)
            }
        }
    }

    fun detach(editor: Editor) {
        val view = views.remove(editor) ?: return
        repaint(view, clear = true)
    }

    fun isEmpty() = views.isEmpty() || anchors.isEmpty()

    override fun dispose() {
        restoration?.cancel()
        pending.clear()
        anchors.values.forEach { it.invalidate() }
        anchors.clear()
        views.clear()
    }

    private inner class Anchor(var note: Note) {
        val highlights = mutableMapOf<Editor, RangeHighlighter>()
        var start: Int? = null
            private set
        var failedAt: Long? = null
            private set
        private var lastConfirmed: Int? = null
        private var range: RangeMarker? = null

        fun locate(offset: Int?) {
            range?.dispose()
            range = offset?.let { document.createRangeMarker(it, it + note.code.length) }
            start = offset
            failedAt = if (offset == null) document.modificationStamp else null
            if (offset != null) {
                lastConfirmed = offset
                views.values.forEach(::paint)
            }
        }

        fun changed(event: DocumentEvent): Boolean {
            val previous = start
            if (note.revision != null || (event.isWholeTextReplaced && previous != null)) {
                invalidate()
                pending[note.id] = null
                return previous != null
            }
            if (previous != null && event.offset > previous + note.code.length) return false
            val current = range?.takeIf { it.isValid && it.endOffset - it.startOffset == note.code.length }
            val before = previous != null && event.offset + event.oldLength <= previous
            start = current?.startOffset?.takeIf {
                before || (previous != null && event.offset == previous + note.code.length) ||
                    document.charsSequence.regionMatches(it, note.code, 0, note.code.length)
            }

            // A deletion can collapse the marker. Verify uniqueness before restoring on Undo.
            val old = lastConfirmed
            if (start == null && previous != null) invalidate()
            if (start == null && old != null && event.offset < old + note.code.length &&
                (event.offset >= old || event.offset + event.newLength > old) &&
                document.charsSequence.regionMatches(old, note.code, 0, note.code.length)) {
                pending[note.id] = old
                return true
            }
            start?.let { lastConfirmed = it }
            return previous != start || before
        }

        fun paint(view: NoteView) {
            val editor = view.editor
            if (editor.isDisposed) return
            val offset = view.displayStart(start ?: return, note.code) ?: return
            val highlight = highlights.getOrPut(editor) {
                editor.markupModel.addRangeHighlighter(
                    if (view.side == null) selectionKey else diffKey, offset, offset + note.code.length,
                    HighlighterLayer.ADDITIONAL_SYNTAX, HighlighterTargetArea.EXACT_RANGE,
                )
            }
            val badge = NoteBadge(editor, note)
            if (highlight.gutterIconRenderer != badge) highlight.gutterIconRenderer = badge
        }

        fun invalidate() {
            highlights.values.forEach { it.dispose() }
            highlights.clear()
            range?.dispose()
            range = null
            start = null
        }
    }
}

// Let the gutter's own action toggle or replace the card. The default outside-click
// handler would otherwise dismiss the popup and swallow a click on the next badge.
internal fun Editor.pressingNoteBadge(event: MouseEvent): Boolean {
    if (!SwingUtilities.isLeftMouseButton(event) || isDisposed) return false
    val icons = gutter as? EditorGutterComponentEx ?: return false
    val component = icons as? Component ?: return false
    if (!component.isShowing) return false
    val point = SwingUtilities.convertPoint(event.component, event.point, component)
    return component.contains(point) && icons.getGutterRenderer(point) is NoteBadge
}

private data class NoteBadge(val editor: Editor, val note: Note) : GutterIconRenderer(), DumbAware {
    override fun getAccessibleName() = "Review note #${note.number}, ${note.reference}"
    override fun getTooltipText() = "<html><b>Note #${note.number} · ${note.reference}</b><br>" +
        StringUtil.escapeXmlEntities(note.code.take(100).trim()) + "<br>" +
        StringUtil.escapeXmlEntities(note.comment.take(160)) + "</html>"
    override fun isNavigateAction() = true
    override fun getClickAction() = object : DumbAwareAction() {
        override fun actionPerformed(e: AnActionEvent) {
            editor.project?.service<ReviewNotes>()?.inspect(editor, note.id)
        }
    }

    private val badgeIcon = NumberIcon(note.number, gutterEditor = editor)
    override fun getIcon() = badgeIcon
}

internal class NumberIcon(id: Int, private val size: Int = 18, private val gutterEditor: Editor? = null) : Icon {
    private val label = id.toString()
    private var digits: Pair<Font, Shape>? = null
    // The gutter already separates its columns. Keep the extra gap symmetric for mirrored Diff editors.
    private val sidePadding = if (gutterEditor == null) 0 else 2

    // IDEA scales the entire gutter icon on editor zoom. Adjust its base size for line spacing only.
    private val bodyHeight: Int
        get() = gutterEditor?.let { (12 * it.colorsScheme.lineSpacing).roundToInt().coerceIn(11, 15) } ?: size

    private fun fontSize(height: Int) = if (gutterEditor == null) 11 else (height * 0.73f).roundToInt()

    // Use visible ink, excluding the font's side bearings and space for descenders.
    private fun centeredDigits(font: Font): Shape {
        digits?.let { (cachedFont, shape) -> if (font == cachedFont) return shape }
        val glyphs = font.createGlyphVector(FontRenderContext(null, true, true), label)
        val bounds = glyphs.visualBounds
        val shape = glyphs.getOutline(-bounds.centerX.toFloat(), -bounds.centerY.toFloat())
        digits = font to shape
        return shape
    }

    override fun getIconHeight() = JBUI.scale(bodyHeight)
    override fun getIconWidth(): Int {
        val height = bodyHeight
        val textWidth = if (gutterEditor == null) 7 + 7 * label.length
            else 4 + (fontSize(height) * 0.65f * label.length).roundToInt()
        return JBUI.scale(maxOf(height, textWidth)) + 2 * JBUI.scale(sidePadding)
    }

    override fun paintIcon(c: Component, g: Graphics, x: Int, y: Int) {
        val ink = g.create() as Graphics2D
        try {
            ink.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            ink.color = NoteColors.accent
            val pad = JBUI.scale(sidePadding)
            ink.fillRoundRect(x + pad, y, iconWidth - 2 * pad, iconHeight, iconHeight, iconHeight)
            ink.color = NoteColors.onAccent
            val style = if (gutterEditor == null) Font.BOLD else Font.PLAIN
            val font = ink.font.deriveFont(style, JBUI.scale(fontSize(bodyHeight)).toFloat())
            ink.translate(x + iconWidth / 2.0, y + iconHeight / 2.0)
            ink.fill(centeredDigits(font))
        } finally {
            ink.dispose()
        }
    }
}
