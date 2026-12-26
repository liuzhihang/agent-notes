package com.liuzhihang.agentnotes

import com.intellij.icons.AllIcons
import com.intellij.openapi.Disposable
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.openapi.wm.IdeGlassPane
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.components.TextComponentEmptyText
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.event.ActionEvent
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.AbstractAction
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.KeyStroke
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.event.DocumentEvent

// Mouse scrolling can leave the caret far outside the viewport.
internal fun popupTop(below: Int, above: Int, top: Int, bottom: Int): Int = when {
    below <= bottom -> below.coerceAtLeast(top)
    above >= top -> above
    else -> bottom
}.coerceAtMost(bottom)

private fun JBPopup.selectionPosition(editor: Editor, size: Dimension = content.preferredSize): RelativePoint {
    val selection = editor.selectionModel
    val start = editor.offsetToXY(selection.selectionStart)
    val end = editor.offsetToXY((selection.selectionEnd - 1).coerceAtLeast(selection.selectionStart))
    val view = editor.scrollingModel.visibleArea
    val right = (view.x + view.width - size.width - gap(8)).coerceAtLeast(view.x)
    var x = start.x.coerceIn(view.x, right)
    val below = end.y + editor.lineHeight + gap(6)
    val above = start.y - size.height - gap(6)
    val inset = gap(10)
    val bottom = view.y + (view.height - size.height - inset).coerceAtLeast(0)
    val y = popupTop(below, above, view.y + inset, bottom)
    // In a narrow split the card may borrow space from its neighbour. Keep the
    // selection visible when it won't fit vertically, and stay inside the window.
    val root = editor.contentComponent.rootPane
    if (root != null && editor.editorKind == EditorKind.DIFF) {
        val origin = SwingUtilities.convertPoint(root, 0, 0, editor.contentComponent)
        val minX = origin.x + inset
        val maxX = (origin.x + root.width - size.width - inset).coerceAtLeast(minX)
        if (below > bottom && above < view.y + inset) {
            if (start.x - size.width - inset >= minX) x = start.x - size.width - inset
            else if (view.x + view.width + inset <= maxX) x = view.x + view.width + inset
        }
        x = x.coerceIn(minX, maxX)
    }
    return RelativePoint(editor.contentComponent, Point(x, y))
}

private fun originalBlock(note: Note, width: Int): JComponent {
    val original = textView(note.code, "Original selection", code = true)
    return scroll(original).apply {
        preferredSize = Dimension(width, original.measuredHeight(width - gap(2), 5))
        border = JBUI.Borders.customLine(NoteColors.accent, 0, 2, 0, 0)
    }
}

private class FeedbackField(private val input: JBTextArea) : JPanel(BorderLayout()) {
    init {
        isOpaque = false
        border = JBUI.Borders.empty(9, 11)
        input.isOpaque = false
        input.border = JBUI.Borders.empty()
        add(scroll(input).apply {
            isOpaque = false
            viewport.isOpaque = false
        })
        input.addFocusListener(object : FocusAdapter() {
            override fun focusGained(e: FocusEvent) = repaint()
            override fun focusLost(e: FocusEvent) = repaint()
        })
    }

    override fun paintComponent(g: Graphics) {
        val ink = g.create() as Graphics2D
        ink.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val arc = gap(16)
        ink.color = NoteColors.input
        ink.fillRoundRect(0, 0, width, height, arc, arc)
        ink.color = if (input.hasFocus()) NoteColors.accent else NoteColors.edge
        ink.drawRoundRect(0, 0, width - 1, height - 1, arc, arc)
        ink.dispose()
    }
}

internal fun validFeedback(text: String): String? = text.takeUnless { it.isBlank() }

internal fun showNotePopup(
    editor: Editor?, owner: JComponent, note: Note, position: RelativePoint? = null, save: (String) -> Unit,
) {
    val input = JBTextArea(note.comment, 3, 1).apply {
        lineWrap = true
        wrapStyleWord = true
        font = label("").font
        emptyText.text = when (note.target) {
            NoteTarget.SELECTION -> "Feedback for this selection…"
            NoteTarget.FILE -> "Feedback for this file…"
            NoteTarget.DIRECTORY -> "Feedback for this directory…"
        }
        TextComponentEmptyText.setupPlaceholderVisibility(this)
        accessibleContext.accessibleName = "Write a note"
        accessibleContext.accessibleDescription = emptyText.text
    }
    val submit = NoteButton(if (note.id == 0) "Add" else "Save", accent = NoteColors.accent)
    val cancel = NoteButton("Cancel").apply { foreground = NoteColors.muted }
    val width = editor?.scrollingModel?.visibleArea?.width?.minus(gap(44))?.coerceIn(gap(278), gap(346)) ?: gap(346)
    val collapsed = note.excerpt.take(90).ifBlank { "Original selection" }
    val toggle = if (note.isSelection) NoteButton(collapsed, "Show original selection", AllIcons.General.ChevronRight).apply {
        horizontalAlignment = SwingConstants.LEADING
        border = JBUI.Borders.empty(1, 0, 1, 4)
        foreground = NoteColors.ink
        font = input.font
        iconTextGap = gap(3)
        minimumSize = Dimension(0, gap(22))
        preferredSize = Dimension(0, gap(22))
    } else null
    val quote = JPanel(BorderLayout(0, gap(4))).apply {
        add(locationHeader(note, width), BorderLayout.NORTH)
        if (toggle != null) add(toggle)
    }
    val shortcut = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, Toolkit.getDefaultToolkit().menuShortcutKeyMaskEx)
    val footer = JPanel(BorderLayout(gap(6), 0)).apply {
        val hint = KeymapUtil.getKeystrokeText(shortcut) + " to " + submit.text.lowercase()
        add(label(note.revision?.take(8) ?: hint, NoteColors.muted).apply {
            toolTipText = note.revision ?: hint
        })
        submit.toolTipText = hint
        add(actions(cancel, submit), BorderLayout.EAST)
    }
    val panel = object : JPanel(BorderLayout(0, gap(7))) {
        override fun getPreferredSize() = super.getPreferredSize().apply { this.width = width + gap(28) }

        // The platform handles the drag. Keep its corner discoverable without adding a control.
        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val ink = g.create() as Graphics2D
            ink.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            ink.color = NoteColors.edge
            val x = this.width - gap(3)
            val y = height - gap(3)
            ink.drawLine(x - gap(3), y, x, y - gap(3))
            ink.drawLine(x - gap(6), y, x, y - gap(6))
            ink.dispose()
        }
    }.apply {
        border = JBUI.Borders.empty(10, 14, 11, 14)
        add(quote, BorderLayout.NORTH)
        add(FeedbackField(input))
        add(footer, BorderLayout.SOUTH)
    }
    val popup = JBPopupFactory.getInstance().createComponentPopupBuilder(panel, input)
        .setRequestFocus(true)
        .setFocusable(true)
        .setResizable(true)
        .setMinSize(Dimension(gap(306), panel.preferredSize.height))
        .setCancelKeyEnabled(true)
        .createPopup()

    if (toggle != null) {
        val original by lazy {
            originalBlock(note, width).also {
                it.isVisible = false
                quote.add(it, BorderLayout.SOUTH)
            }
        }
        toggle.addActionListener {
            val expand = !original.isVisible
            val previous = popup.size
            val quoteHeight = quote.preferredSize.height
            original.isVisible = expand
            toggle.text = if (expand) "Original selection" else collapsed
            toggle.icon = if (expand) AllIcons.General.ChevronDown else AllIcons.General.ChevronRight
            toggle.toolTipText = if (expand) "Hide original selection" else "Show original selection"
            toggle.accessibleContext.accessibleName = toggle.toolTipText
            // Only add or remove the quote. Packing would discard a manually enlarged input.
            val size = Dimension(previous.width, previous.height + quote.preferredSize.height - quoteHeight)
            popup.setMinimumSize(Dimension(gap(306), panel.preferredSize.height))
            popup.size = size
            if (editor != null && !editor.isDisposed && editor.contentComponent.isShowing) {
                popup.setLocation(popup.selectionPosition(editor, size).screenPoint)
            }
            popup.moveToFitScreen()
            input.requestFocusInWindow()
        }
    }
    fun commit() {
        if (popup.isDisposed) return
        val comment = validFeedback(input.text) ?: return
        popup.closeOk(null)
        save(comment)
    }
    submit.isEnabled = input.text.isNotBlank()
    input.document.addDocumentListener(object : DocumentAdapter() {
        override fun textChanged(e: DocumentEvent) {
            submit.isEnabled = input.text.isNotBlank()
        }
    })
    submit.addActionListener { commit() }
    cancel.addActionListener { popup.cancel() }
    panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(shortcut, "saveNote")
    panel.actionMap.put("saveNote", object : AbstractAction() {
        override fun actionPerformed(e: ActionEvent) = commit()
    })
    when {
        editor != null -> popup.show(popup.selectionPosition(editor))
        position != null -> popup.show(position)
        else -> popup.showUnderneathOf(owner)
    }
}

private data class OpenReview(val editor: Editor, val noteId: Int, val snapshot: List<Note>, val popup: JBPopup)
private val openReviewKey = Key.create<OpenReview>("agentnotes.openReview")

internal fun Project.dismissReviewPopup() {
    getUserData(openReviewKey)?.popup?.cancel()
}

internal fun Project.dismissStaleReviewPopup(current: List<Note>) {
    getUserData(openReviewKey)?.let { if (it.snapshot !== current) it.popup.cancel() }
}

internal fun showReviewPopup(editor: Editor, note: Note, notes: ReviewNotes) {
    val project = editor.project ?: return
    val snapshot = notes.state.notes
    if (snapshot.none { it === note }) return
    project.getUserData(openReviewKey)?.let { previous ->
        if (!previous.popup.isDisposed) {
            previous.popup.cancel()
            if (previous.editor === editor && previous.noteId == note.id) return
        }
    }
    val cardWidth = (editor.scrollingModel.visibleArea.width - gap(44)).coerceIn(gap(278), gap(388))
    val copy = CopyNoteButton()
    val edit = NoteButton("", "Edit note", AllIcons.Actions.Edit)
    val delete = NoteButton("", "Delete note", AllIcons.General.Delete)
    val feedback = textView(note.comment, "Feedback").apply {
        isOpaque = false
        border = JBUI.Borders.empty(3, 0)
        setSize(cardWidth, Short.MAX_VALUE.toInt())
    }
    val tools = noteActions(edit, copy, delete)
    val header = JPanel(BorderLayout(gap(6), 0)).apply {
        add(locationHeader(note, cardWidth - tools.preferredSize.width - gap(6)))
        add(tools, BorderLayout.EAST)
    }
    lateinit var popup: JBPopup
    val deletion = DeleteNoteControl(header, delete) { id, reviewed ->
        if (!popup.isDisposed && reviewed === notes.state.notes) {
            popup.closeOk(null)
            notes.delete(id, reviewed)
        }
    }
    val panel = object : JPanel(BorderLayout(0, gap(10))) {
        override fun getPreferredSize() = super.getPreferredSize().apply { this.width = cardWidth + gap(28) }
    }.apply {
        border = JBUI.Borders.empty(8, 14, 11, 14)
        add(JPanel(BorderLayout(0, gap(8))).apply {
            add(deletion, BorderLayout.NORTH)
            if (note.isSelection) add(originalBlock(note, cardWidth))
            val status = notes.status(note)
            if (status.isNotEmpty()) add(label(status, NoteColors.warning), BorderLayout.SOUTH)
        }, BorderLayout.NORTH)
        add(JPanel(BorderLayout()).apply {
            add(JPanel(BorderLayout()).apply {
                add(label("Feedback", NoteColors.muted, bold = true))
                note.revision?.let { add(label(it.take(8), NoteColors.muted), BorderLayout.EAST) }
            }, BorderLayout.NORTH)
            add(scroll(feedback).apply {
                viewport.isOpaque = false
                isOpaque = false
                preferredSize = Dimension(cardWidth, feedback.preferredSize.height.coerceAtMost(gap(110)))
            })
        })
    }
    val glass = editor.component.rootPane?.glassPane as? IdeGlassPane
    popup = JBPopupFactory.getInstance().createComponentPopupBuilder(panel, feedback)
        .setCancelKeyEnabled(false)
        .setCancelOnClickOutside(glass == null)
        .setCancelOnWindowDeactivation(true)
        .setRequestFocus(true)
        .createPopup()
    glass?.addMousePreprocessor(object : MouseAdapter() {
        override fun mousePressed(e: MouseEvent) {
            if (!popup.isVisible || editor.pressingNoteBadge(e)) return
            if (!panel.contains(SwingUtilities.convertPoint(e.component, e.point, panel))) popup.cancel()
        }
    }, popup)
    panel.registerKeyboardAction({
        if (!deletion.cancel(restoreFocus = true)) popup.cancel()
    }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
    deletion.layoutChanged = {
        if (popup.isVisible && !editor.isDisposed) {
            popup.pack(false, true)
            popup.setLocation(popup.selectionPosition(editor).screenPoint)
        }
    }
    val review = OpenReview(editor, note.id, snapshot, popup)
    project.putUserData(openReviewKey, review)
    Disposer.register(popup, Disposable {
        if (project.getUserData(openReviewKey) === review) project.putUserData(openReviewKey, null)
    })
    edit.addActionListener {
        if (popup.isDisposed || snapshot !== notes.state.notes) return@addActionListener
        popup.closeOk(null)
        showNotePopup(editor, editor.contentComponent, note) { notes.edit(note.id, it) }
    }
    delete.addActionListener {
        if (popup.isDisposed || snapshot !== notes.state.notes) return@addActionListener
        val labels = shortestPathLabels(snapshot.map { it.path })
        deletion.request(note, snapshot, labels.getValue(note.path))
    }
    copy.addActionListener {
        if (popup.isDisposed || snapshot !== notes.state.notes) return@addActionListener
        copyNotes(notes, listOf(note))
        copy.copied()
    }
    popup.show(popup.selectionPosition(editor))
}

internal fun copyMarkdown(text: String) {
    CopyPasteManager.getInstance().setContents(StringSelection(text))
}

internal fun copyNotes(notes: ReviewNotes, selection: List<Note>): String? {
    if (selection.isEmpty()) return null
    copyMarkdown(markdown(selection, notes.state.includeCode, notes::status))
    return if (selection.size == 1) "Copied note #${selection.first().number}" else "Copied ${selection.size} notes"
}
