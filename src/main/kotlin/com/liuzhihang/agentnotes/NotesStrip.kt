package com.liuzhihang.agentnotes

import com.intellij.icons.AllIcons
import com.intellij.openapi.util.IconLoader
import com.intellij.ui.ColorUtil
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import java.awt.AlphaComposite
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.plaf.basic.BasicButtonUI

private const val DIAMETER = 36
private const val SHADOW = 4

internal enum class Tool(val title: String, asset: String?) {
    EXPAND("Expand Agent Notes", "mark"),
    ADD("Add Agent Note", "add"),
    LIST("Review Notes", "list"),
    PREVIEW("Preview all notes", "eye"),
    COPY(COPY_HINT, "copy"),
    COPY_MENU(COPY_OPTIONS, null),
    CLOSE("Collapse Agent Notes", "close");

    val icon = if (asset == null) AllIcons.General.ChevronDown
        else IconLoader.getIcon("/icons/strip/$asset.svg", Tool::class.java)
}

internal class NotesStrip(expanded: Boolean, perform: (NotesStrip, Tool) -> Unit) : JPanel(BorderLayout()) {
    val controls = JPanel().apply {
        // A count change must never wrap the last control onto an invisible second row.
        layout = BoxLayout(this, BoxLayout.X_AXIS)
        isOpaque = false
    }

    init {
        isOpaque = false
        border = JBUI.Borders.empty(SHADOW, SHADOW + if (expanded) 5 else 0)
        add(controls)
        val buttons = if (expanded) listOf(Tool.ADD, Tool.LIST, Tool.PREVIEW, Tool.COPY, Tool.COPY_MENU, Tool.CLOSE)
            else listOf(Tool.EXPAND)
        for (tool in buttons) {
            controls.add(StripButton(tool).apply { addActionListener { perform(this@NotesStrip, tool) } })
        }
    }

    fun previewing(active: Boolean) {
        val eye = controls.components.filterIsInstance<StripButton>().firstOrNull { it.tool == Tool.PREVIEW } ?: return
        eye.isSelected = active
        eye.accessibleContext.accessibleName = if (active) "Close preview" else "Preview Markdown"
        eye.toolTipText = if (active) "Close preview" else Tool.PREVIEW.title
    }

    val isDocked get() = controls.parent !== this

    fun dock(parent: JPanel) {
        preferredSize = size
        parent.add(controls)
        repaint()
    }

    fun undock() {
        add(controls)
        preferredSize = null
        revalidate()
        repaint()
    }

    fun copyMenuAnchor(): JButton = controls.components.filterIsInstance<StripButton>().first { it.tool == Tool.COPY_MENU }

    fun sync(count: Int, target: NoteTarget?) {
        val add = controls.components.filterIsInstance<StripButton>().firstOrNull { it.tool == Tool.ADD }
        if (add != null) {
            val title = target?.addTitle ?: Tool.ADD.title
            add.isEnabled = target != null
            add.toolTipText = title
            add.accessibleContext.accessibleName = title
        }
        syncCount(count)
    }

    fun syncCount(count: Int) {
        for (button in controls.components) {
            if (button !is StripButton) continue
            when (button.tool) {
                Tool.PREVIEW, Tool.COPY, Tool.COPY_MENU -> button.isEnabled = count > 0
                Tool.LIST -> {
                    button.text = count.toString()
                    button.accessibleContext.accessibleName = "Review Notes ($count)"
                }
                else -> Unit
            }
        }
    }

    override fun paintComponent(g: Graphics) {
        if (controls.parent !== this) return
        val ink = g.create() as Graphics2D
        ink.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val margin = gap(SHADOW)
        val h = height - margin * 2
        val w = width - margin * 2
        for (i in SHADOW - 1 downTo 1) {
            val r = gap(i)
            ink.color = Color(15, 16, 28, 5 * (SHADOW - i))
            ink.fillRoundRect(margin - r, margin - r + gap(1), w + r * 2, h + r * 2, h + r * 2, h + r * 2)
        }
        val top = ColorUtil.mix(NoteColors.popup, NoteColors.ink, if (JBColor.isBright()) 0.0 else 0.055)
        val bottom = ColorUtil.mix(NoteColors.popup, NoteColors.ink, 0.02)
        ink.paint = GradientPaint(0f, margin.toFloat(), top, 0f, (margin + h).toFloat(), bottom)
        ink.fillRoundRect(margin, margin, w, h, h, h)
        ink.color = ColorUtil.mix(bottom, NoteColors.ink, 0.15)
        ink.drawRoundRect(margin, margin, w - 1, h - 1, h, h)
        ink.dispose()
    }
}

private class StripButton(val tool: Tool) : JButton() {
    init {
        isOpaque = false
        isContentAreaFilled = false
        isFocusable = false
        isBorderPainted = false
        isRolloverEnabled = true
        toolTipText = tool.title
        getAccessibleContext().accessibleName = tool.title
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        font = font.deriveFont(Font.BOLD, gap(12).toFloat())
    }

    override fun updateUI() = setUI(BasicButtonUI())

    override fun getMinimumSize() = preferredSize
    override fun getMaximumSize() = preferredSize

    override fun getPreferredSize(): Dimension {
        if (tool == Tool.COPY_MENU) return Dimension(gap(20), gap(DIAMETER))
        val extra = when (tool) {
            Tool.LIST -> gap(4) + getFontMetrics(font).let { maxOf(it.stringWidth("88"), it.stringWidth(text)) }
            Tool.CLOSE -> gap(6)
            else -> 0
        }
        return Dimension(gap(DIAMETER) + extra, gap(DIAMETER))
    }

    override fun paintComponent(g: Graphics) {
        val ink = g.create() as Graphics2D
        ink.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val start = if (tool == Tool.CLOSE) gap(6) else 0
        if (tool == Tool.CLOSE) {
            ink.color = NoteColors.edge
            ink.fillRect(gap(3), gap(10), gap(1), height - gap(20))
        }
        if (isEnabled && (model.isPressed || model.isRollover || isSelected)) {
            ink.color = when {
                model.isPressed -> NoteColors.pressed
                isSelected -> NoteColors.active
                else -> JBUI.CurrentTheme.ActionButton.hoverBackground()
            }
            val pad = if (tool == Tool.EXPAND) 0 else gap(4)
            val h = height - pad * 2
            val inset = if (tool == Tool.COPY_MENU) gap(1) else pad
            ink.fillRoundRect(start + inset, pad, width - start - inset * 2, h, h, h)
        }
        if (!isEnabled) ink.composite = AlphaComposite.SrcOver.derive(0.4f)
        val icon = tool.icon
        val x = start + ((if (tool == Tool.COPY_MENU) width else gap(DIAMETER)) - icon.iconWidth) / 2
        icon.paintIcon(this, ink, x, (height - icon.iconHeight) / 2)
        if (tool == Tool.LIST) {
            ink.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            ink.color = NoteColors.ink
            val metrics = ink.fontMetrics
            ink.drawString(text, x + icon.iconWidth + gap(4), (height + metrics.ascent - metrics.descent) / 2)
        }
        ink.dispose()
    }
}
