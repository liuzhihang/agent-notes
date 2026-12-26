package com.liuzhihang.agentnotes

import com.intellij.icons.AllIcons
import com.intellij.util.ui.JBUI
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.KeyboardFocusManager
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.HierarchyBoundsAdapter
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import java.awt.event.KeyEvent
import java.awt.geom.RoundRectangle2D
import javax.swing.JComponent
import javax.swing.JLayeredPane
import javax.swing.JPanel
import javax.swing.KeyStroke
import javax.swing.SwingUtilities
import javax.swing.Timer
import kotlin.math.roundToInt

// The original strip stays inside the expanded surface, on its top or bottom edge.
internal fun drawerBounds(window: Dimension, button: Rectangle, preferred: Dimension, margin: Int): Rectangle {
    val above = button.y + button.height - margin
    val below = window.height - margin - button.y
    val down = below >= preferred.height || below >= above
    val h = minOf(preferred.height, if (down) below else above).coerceAtLeast(button.height)
    val left = minOf(margin, button.x)
    val right = maxOf(window.width - margin, button.x + button.width)
    val w = preferred.width.coerceIn(button.width, right - left)
    val x = (button.x + button.width - w).coerceIn(left, right - w)
    return Rectangle(x, if (down) button.y else button.y + button.height - h, w, h)
}

// On the left side of a narrow Diff, the drawer can grow to the right of its anchor.
internal fun drawerActionX(width: Int, start: Int, end: Int, icon: Int, pad: Int): Int? = when {
    start >= icon + pad -> pad
    width - end >= icon + pad -> width - icon - pad
    else -> null
}

// Live inside the same root pane, including detached Diff windows. Move the real button
// row into the surface and leave its native toolbar in place as the positioning anchor.
internal class PreviewDrawer(
    val anchor: NotesStrip, private val content: PreviewContent,
    popOut: (JComponent) -> Unit, private val closed: () -> Unit,
) {
    private val layer = anchor.rootPane.layeredPane
    private val previousFocus = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
    private val clip = DrawerSurface()
    private val title = label("Markdown preview", bold = true)
    private val expand = NoteButton("", "Open preview in window", AllIcons.Actions.MoveToWindow).apply {
        addActionListener { popOut(this) }
    }
    private val viewport = JPanel(null).apply { isOpaque = false }
    private val motion = Timer(15) { tick() }
    private var full = Rectangle()
    private var button = Rectangle()
    private var actionX: Int? = null
    private var down = true
    private var opening = true
    private var start = 0L
    private var progress = 0.0
    private var from = 0.0
    private val bounds = object : HierarchyBoundsAdapter() {
        override fun ancestorMoved(e: HierarchyEvent) = place()
        override fun ancestorResized(e: HierarchyEvent) = place()
    }
    private val resize = object : ComponentAdapter() {
        override fun componentMoved(e: ComponentEvent) = place()
        override fun componentResized(e: ComponentEvent) = place()
    }
    private val visibility = HierarchyListener { e ->
        // AWT is still iterating the layer's children while a Diff window is being hidden.
        if (e.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L && !anchor.isShowing) {
            SwingUtilities.invokeLater { if (!anchor.isShowing || anchor.rootPane?.layeredPane !== layer) remove() }
        }
    }

    fun open() {
        viewport.add(content)
        clip.add(viewport)
        clip.add(title)
        anchor.dock(clip)
        layer.add(clip, JLayeredPane.PALETTE_LAYER, 0)
        anchor.addHierarchyBoundsListener(bounds)
        anchor.addHierarchyListener(visibility)
        anchor.addComponentListener(resize)
        val esc = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0)
        for (condition in listOf(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, JComponent.WHEN_IN_FOCUSED_WINDOW)) {
            clip.registerKeyboardAction({
                if (!content.cancelConfirmation() && opening) animate(false)
            }, esc, condition)
        }
        place()
        animate(true)
        content.preview.requestFocusInWindow()
    }

    private fun place() {
        if (clip.parent == null || !anchor.isShowing) return
        val next = SwingUtilities.convertRectangle(anchor.parent, anchor.bounds, layer)
        val target = drawerBounds(layer.size, next, JBUI.size(510, 432), gap(7))
        if (full == target && button == next) return
        button = next
        full = target
        down = full.y >= button.y
        content.setSize(full.width, full.height - button.height)
        val x = button.x - full.x
        actionX = drawerActionX(full.width, x + anchor.insets.left, x + button.width - anchor.insets.right,
            expand.preferredSize.width, gap(10))
        if (actionX != null && expand.parent !== clip) clip.add(expand)
        if (actionX == null) {
            clip.remove(expand)
            expand.isVisible = true
        }
        content.adapt(down, expand.takeIf { actionX == null })
        content.validate()
        position()
    }

    // Clip the already laid out document. Animating its width would reflow every selected line.
    private fun position() {
        val rowHeight = button.height
        val shown = (content.height * progress).roundToInt()
        val y = if (down) full.y else full.y + content.height - shown
        val dx = ((button.x - full.x) * (1 - progress)).roundToInt()
        val width = button.width + ((full.width - button.width) * progress).roundToInt()
        clip.setBounds(full.x + dx, y, width, rowHeight + shown)
        viewport.setBounds(-dx, if (down) rowHeight else 0, full.width, shown)
        content.setLocation(0, if (down) shown - content.height else 0)
        val inset = anchor.insets
        val x = button.x - clip.x
        val top = if (down) 0 else shown
        anchor.controls.setBounds(x + inset.left, top + inset.top, button.width - inset.left - inset.right,
            rowHeight - inset.top - inset.bottom)
        anchor.controls.validate()
        val icon = expand.preferredSize
        val labelWidth = title.preferredSize.width
        title.isVisible = x >= gap(22) + labelWidth + icon.width
        title.setBounds(gap(18), top, labelWidth, rowHeight)
        actionX?.let { left ->
            val at = if (title.isVisible) gap(22) + labelWidth else left
            expand.isVisible = at + icon.width <= x + inset.left ||
                (at >= x + button.width - inset.right && at + icon.width <= width - gap(10))
            expand.setBounds(at, top + (rowHeight - icon.height) / 2, icon.width, icon.height)
        }
        clip.repaint()
    }

    fun toggle() = animate(!opening)

    private fun animate(show: Boolean) {
        opening = show
        content.cancelConfirmation()
        from = progress
        start = System.nanoTime()
        motion.restart()
    }

    private fun tick() {
        val t = ((System.nanoTime() - start) / (if (opening) 185e6 else 140e6)).coerceAtMost(1.0)
        val remaining = (1 - t) * (1 - t) * (1 - t)
        progress = if (opening) 1 - (1 - from) * remaining else from * remaining
        position()
        if (t == 1.0) {
            motion.stop()
            if (!opening) remove()
        }
    }

    fun copy() = content.copy()

    fun copyAndClear() = content.copyAndClear()

    fun schedulePositions() = content.schedulePositions()

    fun refresh(notes: List<Note>) {
        content.refresh(notes)
        anchor.syncCount(notes.size)
    }

    fun detach(): PreviewContent {
        content.prepareWindow()
        remove(transferring = true)
        return content
    }

    fun remove(transferring: Boolean = false) {
        if (clip.parent == null) return
        motion.stop()
        if (transferring) viewport.remove(content) else content.stop()
        anchor.removeComponentListener(resize)
        anchor.removeHierarchyListener(visibility)
        anchor.removeHierarchyBoundsListener(bounds)
        val focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
        val restore = focus != null && SwingUtilities.isDescendingFrom(focus, clip)
        anchor.undock()
        layer.remove(clip)
        layer.repaint(full)
        closed()
        if (!transferring && restore && anchor.isShowing) previousFocus?.requestFocusInWindow()
    }
}

private class DrawerSurface : JPanel(null) {
    init {
        isOpaque = false
        getAccessibleContext().accessibleName = "Markdown preview drawer"
    }

    override fun paintComponent(g: Graphics) {
        val ink = g.create() as Graphics2D
        ink.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val arc = gap(30)
        val pad = gap(4)
        for (i in 1..4) {
            val r = gap(i)
            ink.color = Color(10, 13, 25, 4 * i)
            ink.fillRoundRect(r, r + gap(1), width - r * 2, height - r * 2, arc, arc)
        }
        ink.color = NoteColors.popup
        ink.fillRoundRect(pad, pad, width - pad * 2, height - pad * 2, arc, arc)
        ink.color = NoteColors.edge
        ink.drawRoundRect(pad, pad, width - pad * 2 - 1, height - pad * 2 - 1, arc, arc)
        ink.dispose()
    }

    override fun paintChildren(g: Graphics) {
        val ink = g.create() as Graphics2D
        val pad = gap(5).toDouble()
        val arc = gap(28).toDouble()
        ink.clip(RoundRectangle2D.Double(pad, pad, width - pad * 2, height - pad * 2, arc, arc))
        super.paintChildren(ink)
        ink.dispose()
    }
}
