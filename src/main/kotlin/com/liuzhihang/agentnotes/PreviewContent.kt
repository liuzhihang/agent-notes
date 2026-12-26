package com.liuzhihang.agentnotes

import com.intellij.icons.AllIcons
import com.intellij.openapi.project.Project
import com.intellij.ui.RoundedLineBorder
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import kotlinx.coroutines.CoroutineScope
import java.awt.BorderLayout
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.geom.RoundRectangle2D
import java.util.TreeMap
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.JViewport

// A position-only refresh may insert or remove status blocks anywhere in the output.
// Use the formatter's boundaries so Markdown inside a comment cannot shift the selection.
internal fun remapStatusOffset(
    offset: Int, before: Map<Int, OutputPart>, after: Map<Int, OutputPart>,
): Int {
    val updated = after.entries.iterator()
    var shift = 0
    for ((start, part) in before) {
        if (part == OutputPart.STATUS) continue
        var next = updated.next()
        if (next.value == OutputPart.STATUS) next = updated.next()
        if (start > offset) return minOf(offset + shift, next.key)
        shift = next.key - start
    }
    return offset + shift
}

internal class PreviewContent(
    private val notes: ReviewNotes, project: Project, scope: CoroutineScope,
) : JPanel(BorderLayout(0, gap(6))) {
    val preview = MarkdownArea(project, scope)
    private val pane = object : JBScrollPane(preview) {
        init {
            border = JBUI.Borders.customLine(NoteColors.inset, 1, 0, 1, 0)
        }

        // Clip both the viewport and the overlay scrollbar to the inside of the window border.
        override fun paintChildren(g: Graphics) {
            if (!windowed) return super.paintChildren(g)
            val box = SwingUtilities.calculateInnerArea(this, null)
            val arc = gap(14).toDouble()
            val ink = g.create() as Graphics2D
            ink.clip(RoundRectangle2D.Double(box.x.toDouble(), box.y.toDouble(), box.getWidth(), box.getHeight(), arc, arc))
            super.paintChildren(ink)
            ink.dispose()
        }
    }
    private var items = notes.state.notes
    private var statuses = positions()
    private val headings = TreeMap<Int, Note>()
    private val buttons = mutableMapOf<Int, NoteButton>()
    private var layoutPending = false
    private val include = JBCheckBox("Include code", notes.state.includeCode).apply {
        isOpaque = false
        accessibleContext.accessibleName = "Include code"
        isEnabled = items.any { it.isSelection }
        toolTipText = "Include original selections in all copies from this project"
    }
    private val clear = clearAllButton()
    private val count get() = noteCount(items.size)
    private val prompt = label("")
    private val clearSize = clear.preferredSize
    private val choices = ConfirmationButtons(clearSize)
    private var pathCount = pathSummary()
    private val status = label(pathCount, NoteColors.muted).apply { horizontalAlignment = SwingConstants.CENTER }
    private var footerAction: NoteButton? = null
    private val options = JPanel(BorderLayout(gap(4), 0)).apply { isOpaque = false }
    private var windowed = false
    private var readingPosition: Pair<Int, Int>? = null
    private val copyAll by lazy {
        CopyAllButton({
            if (isShowing && !confirming && !copyAndClear()) showNotice(COPY_FAILED)
        }) { if (isShowing && !confirming) copy() }
    }
    private val windowActions by lazy {
        JPanel(BorderLayout(gap(10), 0)).apply {
            isOpaque = false
            add(include)
            add(copyAll, BorderLayout.EAST)
        }
    }
    private val reset = Timer(1400) { resetStatus() }.apply { isRepeats = false }
    private val positionTimer = Timer(180) { refreshPositions() }.apply { isRepeats = false }
    private var reviewed: Notebook? = null
    private val confirming get() = reviewed != null
    private var notice: String? = null
    private var pending: Note? = null
    private var pendingPath = ""
    private var output = ""

    private fun pathSummary(): String {
        val size = items.distinctBy { it.path }.size
        val unit = if (items.any { it.target == NoteTarget.DIRECTORY }) "path" else "file"
        return if (size == 1) "1 $unit" else "$size ${unit}s"
    }

    private fun resetStatus() {
        notice = null
        if (!confirming && options.parent != null) fitOptions()
    }

    private fun showNotice(message: String) {
        notice = message
        fitOptions()
        reset.initialDelay = if (message == COPY_FAILED) 3500 else 1400
        reset.restart()
    }

    init {
        isOpaque = false
        add(pane)
        pane.viewport.addChangeListener { scheduleButtons() }
        clear.addActionListener { confirmation(true) }
        choices.cancel.addActionListener { cancelConfirmation() }
        choices.confirm.addActionListener {
            val snapshot = reviewed ?: return@addActionListener
            if (!choices.isShowing || snapshot.notes !== items) return@addActionListener
            val note = pending
            if (note == null) notes.clearAll(snapshot) else notes.delete(note.id, items)
        }
        include.addActionListener {
            cancelConfirmation()
            notes.setIncludeCode(include.isSelected)
            render()
        }
        confirmation(false)
        render()
    }

    fun adapt(down: Boolean, overflow: NoteButton?) {
        border = JBUI.Borders.empty(if (down) 2 else 11, 15, if (down) 11 else 2, 15)
        if (overflow !== footerAction) {
            footerAction?.let(options::remove)
            footerAction = overflow
        }
        if (options.parent === this) remove(options)
        add(options, if (down) BorderLayout.SOUTH else BorderLayout.NORTH)
        fitOptions()
    }

    // Capture the top visible character, not a scroll percentage. Wrapped lines reflow in the window.
    fun prepareWindow() {
        val y = pane.viewport.viewPosition.y
        val offset = preview.viewToModel2D(Point(preview.insets.left, maxOf(y, preview.insets.top)))
        if (offset >= 0) preview.modelToView2D(offset)?.let { readingPosition = offset to (y - it.y.toInt()) }
    }

    fun useWindowLayout() {
        windowed = true
        footerAction = null
        remove(options)
        border = JBUI.Borders.empty()
        (layout as BorderLayout).vgap = 0
        pane.isOpaque = false
        pane.border = JBUI.Borders.compound(
            JBUI.Borders.empty(0, 6),
            RoundedLineBorder(NoteColors.previewOutline, gap(16), gap(1)),
        )
        options.border = JBUI.Borders.empty(3, 6, 3, 10)
        prompt.border = JBUI.Borders.emptyLeft(7)
        include.text = "Include code"
        add(options, BorderLayout.SOUTH)
        confirmation(false)
        addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) = fitOptions()
        })
    }

    fun restoreReadingPosition() {
        val (offset, delta) = readingPosition ?: return
        readingPosition = null
        val before = preview.parts
        SwingUtilities.invokeLater {
            if (!preview.isShowing || preview.parts !== before) return@invokeLater
            val y = preview.modelToView2D(offset)?.y?.toInt() ?: return@invokeLater
            pane.viewport.viewPosition = Point(0, (y + delta).coerceIn(0, (preview.height - pane.viewport.height).coerceAtLeast(0)))
            scheduleButtons()
        }
    }

    private fun fitOptions() {
        val available = width - insets.left - insets.right - options.insets.left - options.insets.right
        if (confirming) {
            val note = pending
            choices.fitWidth(available)
            val room = available - choices.preferredSize.width - gap(6)
            if (note == null) {
                prompt.text = "${choices.confirm.toolTipText}?"
                prompt.toolTipText = prompt.text
                if (room < prompt.preferredSize.width) prompt.text = "Clear $count?"
            } else {
                prompt.text = "Delete #${note.number} · $pendingPath?"
                prompt.toolTipText = "Delete #${note.number} · ${note.description}?"
                if (room < prompt.preferredSize.width) prompt.text = "Delete #${note.number}?"
            }
            val side = if (room < prompt.preferredSize.width) BorderLayout.SOUTH else BorderLayout.EAST
            if ((options.layout as BorderLayout).getConstraints(choices) != side) {
                options.remove(choices)
                options.add(choices, side)
                options.revalidate()
            }
            return
        }
        include.isVisible = true
        if (windowed) {
            val full = "$count  ·  $pathCount"
            val metrics = status.getFontMetrics(status.font)
            include.text = "Include code"
            val minimum = notice?.let(metrics::stringWidth) ?: 0
            if (available < windowActions.preferredSize.width + minimum + gap(48)) include.text = "Code"
            val room = available - windowActions.preferredSize.width - gap(12)
            clear.text = if (room >= clearSize.width + metrics.stringWidth(notice ?: count)) "Clear All" else ""
            val remaining = room - clear.preferredSize.width
            status.text = notice ?: if (remaining >= metrics.stringWidth(full)) full else count
            status.toolTipText = notice ?: full
            status.isVisible = notice != null || remaining >= metrics.stringWidth(count)
            include.isVisible = notice == null || remaining >= metrics.stringWidth(status.text)
            return
        }
        val middle = if (notice != null) status else footerAction ?: status
        if (middle.parent !== options) {
            (options.layout as BorderLayout).getLayoutComponent(BorderLayout.CENTER)?.let(options::remove)
            options.add(middle)
            options.revalidate()
            options.repaint()
        }
        status.text = notice ?: pathCount
        val remaining = available - if (notice != null) status.preferredSize.width else footerAction?.preferredSize?.width ?: 0
        include.text = if (remaining < gap(154)) "Code" else "Include code"
        clear.text = if (remaining >= include.preferredSize.width + gap(104)) "Clear All" else ""
        if (notice != null) include.isVisible = remaining >= include.preferredSize.width + clear.preferredSize.width + gap(12)
        status.isVisible = notice != null || available >= include.preferredSize.width + clear.preferredSize.width +
            status.preferredSize.width + gap(18)
    }

    fun copyAndClear(): Boolean {
        val snapshot = notes.state
        if (!isShowing || items !== snapshot.notes || include.isSelected != snapshot.includeCode) return false
        cancelConfirmation()
        refreshPositions()
        return notes.copyAndClear(snapshot, statuses, output)
    }

    private fun confirmation(show: Boolean, note: Note? = null, focus: Boolean = true) {
        pending = note
        pendingPath = if (note == null) "" else shortestPathLabels(items.map { it.path }).getValue(note.path)
        reviewed = if (show) notes.state else null
        buttons.forEach { (id, button) -> button.isSelected = id == note?.id }
        reset.stop()
        notice = null
        options.removeAll()
        if (show) {
            if (note == null) choices.prepareClear(count) else choices.prepareDelete(note.number)
            options.add(prompt)
        } else {
            options.add(clear, BorderLayout.WEST)
            options.add(footerAction ?: status)
            options.add(if (windowed) windowActions else include, BorderLayout.EAST)
        }
        fitOptions()
        options.revalidate()
        options.repaint()
        if (focus && isShowing) (if (show) choices.cancel else preview).requestFocusInWindow()
    }

    fun cancelConfirmation(): Boolean {
        if (!confirming) return false
        confirmation(false)
        return true
    }

    private fun positions() = items.associate { it.id to notes.status(it) }

    fun schedulePositions() = positionTimer.restart()

    fun refreshPositions() {
        positionTimer.stop()
        val updated = positions()
        if (updated == statuses) return
        statuses = updated
        render(keepPosition = true, positionsOnly = true)
    }

    fun refresh(remaining: List<Note>) {
        positionTimer.stop()
        buttons.values.forEach { preview.remove(it) }
        buttons.clear()
        items = remaining
        statuses = positions()
        pathCount = pathSummary()
        include.isEnabled = items.any { it.isSelection }
        confirmation(false, focus = !windowed || SwingUtilities.getWindowAncestor(this)?.isActive == true)
        render(keepPosition = true)
    }

    private fun render(keepPosition: Boolean = false, positionsOnly: Boolean = false) {
        reset.stop()
        resetStatus()
        // Account for the inset above the first glyph. Sampling the viewport edge
        // repeatedly would walk backwards to the preceding note on each toggle.
        val point = pane.viewport.viewPosition
        point.translate(preview.insets.left, preview.insets.top)
        val visibleOffset = preview.viewToModel2D(point).coerceAtLeast(0)
        val first = headings.floorEntry(visibleOffset)
        val target = if (first == null) items.first() else items.firstOrNull { it.id >= first.value.id } ?: items.last()
        val delta = if (keepPosition && first != null && target.id == first.value.id) {
            val anchor = if (positionsOnly) visibleOffset else first.key
            point.y - (preview.modelToView2D(anchor)?.y?.toInt() ?: point.y)
        } else 0
        val boundaries = TreeMap<Int, OutputPart>()
        headings.clear()
        output = formatNotes(items, include.isSelected, { statuses.getValue(it.id) }) { offset, part ->
            boundaries[offset] = part
            if (part == OutputPart.HEADING) headings[offset] = items[headings.size]
        }
        val old = preview.parts
        fun moved(index: Int) = remapStatusOffset(index, old, boundaries).coerceIn(0, output.length)
        val offset = if (positionsOnly) moved(visibleOffset) else headings.entries.first { it.value.id == target.id }.key
        val mark = if (positionsOnly) moved(preview.caret.mark) else offset
        val dot = if (positionsOnly) moved(preview.caret.dot) else offset
        val left = if (positionsOnly) pane.viewport.viewPosition.x else 0
        preview.fill(output, boundaries, items)
        pane.horizontalScrollBarPolicy = if (preview.lineWrap) JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
            else JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED
        pane.viewport.scrollMode = if (preview.lineWrap) JViewport.BLIT_SCROLL_MODE else JViewport.SIMPLE_SCROLL_MODE
        preview.caretPosition = mark
        if (mark != dot) preview.moveCaretPosition(dot)
        SwingUtilities.invokeLater {
            if (preview.isShowing && preview.parts === boundaries) {
                val y = preview.modelToView2D(offset)?.y?.toInt() ?: 0
                val bottom = (preview.height - pane.viewport.height).coerceAtLeast(0)
                pane.viewport.viewPosition = Point(left, (y + delta - preview.insets.top).coerceIn(0, bottom))
                scheduleButtons()
            }
        }
    }

    // Only the visible, generated headings get Swing controls. A line that looks like
    // a heading inside the original code or feedback is just text.
    private fun scheduleButtons() {
        if (layoutPending) return
        layoutPending = true
        SwingUtilities.invokeLater {
            layoutPending = false
            if (!preview.isShowing || headings.isEmpty()) return@invokeLater
            val view = pane.viewport.viewRect
            val start = preview.viewToModel2D(Point(preview.insets.left, view.y))
            val size = gap(24)
            val visible = mutableSetOf<Int>()
            val dividers = mutableListOf<Int>()
            for ((offset, note) in headings.tailMap(headings.floorKey(start) ?: 0)) {
                val line = preview.modelToView2D(offset) ?: continue
                val top = line.centerY.toInt() - size / 2
                // Use the existing blank line before a heading. Do not add text or extra rows.
                val divider = (line.centerY - line.height).toInt()
                if (offset > 0 && divider >= view.y) dividers.add(divider)
                if (top >= view.y + view.height) break
                if (top + size <= view.y) continue
                visible.add(note.id)
                val button = buttons.getOrPut(note.id) {
                    NoteButton("", "Delete note #${note.number} from preview", AllIcons.General.Delete).apply {
                        border = JBUI.Borders.empty(3)
                        addActionListener { if (pending?.id == note.id) cancelConfirmation() else confirmation(true, note) }
                        preview.add(this)
                    }
                }
                button.isSelected = note.id == pending?.id
                button.setBounds(view.x + view.width - size - gap(20), top, size, size)
            }
            preview.showDividers(dividers)
            buttons.entries.removeIf { (id, button) ->
                if (id in visible) false else {
                    preview.remove(button)
                    true
                }
            }
        }
    }

    fun copy(): String {
        cancelConfirmation()
        refreshPositions()
        copyMarkdown(output)
        showNotice("Copied")
        return if (items.size == 1) "Copied note #${items.first().number}" else "Copied $count"
    }

    fun stop() {
        positionTimer.stop()
        reset.stop()
        preview.stop()
    }
}
