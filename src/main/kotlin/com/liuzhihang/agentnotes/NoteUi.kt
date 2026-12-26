package com.liuzhihang.agentnotes

import com.intellij.icons.AllIcons
import com.intellij.openapi.editor.colors.EditorColorsManager
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.util.IconLoader
import com.intellij.ui.ColorUtil
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBOptionButton
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.ActionEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import javax.swing.AbstractAction
import javax.swing.AbstractButton
import javax.swing.Icon
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.KeyStroke
import javax.swing.Timer
import javax.swing.plaf.basic.BasicButtonUI

internal object NoteColors {
    val accent = JBColor.lazy { JBUI.CurrentTheme.Button.defaultButtonColorStart() }
    val destructive = JBColor.namedColor("Button.destructiveBackground", JBColor(0xBA3038, 0xB53740))
    val onAccent = JBColor.lazy { JBUI.CurrentTheme.Button.defaultButtonForeground() }
    val link = JBUI.CurrentTheme.Link.Foreground.ENABLED
    val warning = JBColor.lazy { JBUI.CurrentTheme.Label.warningForeground() }
    val ink = JBColor.lazy { JBUI.CurrentTheme.Label.foreground() }
    val muted = surface(0.73)
    val inset = surface(0.055)
    val previewOutline = surface(0.08)
    val popup = JBColor.lazy {
        val base = JBUI.CurrentTheme.Popup.BACKGROUND
        if (JBColor.isBright()) ColorUtil.mix(base, ink, 0.035) else base
    }
    val input = JBColor.lazy { if (JBColor.isBright()) UIUtil.getTextFieldBackground() else inset }
    val active = JBColor.lazy { ColorUtil.mix(JBColor.background(), accent, if (JBColor.isBright()) 0.14 else 0.32) }
    val disabledAccent = JBColor.lazy { ColorUtil.mix(JBColor.background(), accent, 0.27) }
    val edge = surface(0.22)
    val hover = surface(0.18)
    val pressed = surface(0.26)

    private fun surface(contrast: Double) = JBColor.lazy {
        ColorUtil.mix(JBColor.background(), ink, contrast)
    }
}

internal fun gap(size: Int) = JBUI.scale(size)

internal fun label(value: String, color: Color? = null, bold: Boolean = false) = JBLabel().apply {
    putClientProperty("html.disable", true)
    text = value
    if (color != null) foreground = color
    if (bold) font = font.deriveFont(Font.BOLD)
}

internal fun actions(vararg buttons: JButton) = JPanel(FlowLayout(FlowLayout.TRAILING, gap(3), 0)).apply {
    isOpaque = false
    buttons.forEach { add(it) }
}

internal fun noteActions(edit: NoteButton, copy: NoteButton, delete: NoteButton) =
    JPanel(FlowLayout(FlowLayout.TRAILING, gap(3), 0)).apply {
        isOpaque = false
        add(edit)
        add(copy)
        add(JPanel().apply {
            background = NoteColors.edge
            preferredSize = Dimension(gap(1), gap(16))
        })
        add(delete)
    }

internal fun clearAllButton() = NoteButton(
    "Clear All", "Clear all notes in this project", IconLoader.getIcon("/icons/clearAll.svg", NoteButton::class.java),
).apply { foreground = NoteColors.muted }

internal const val COPY_AND_CLEAR = "Copy & Clear"
internal const val COPY_ONLY = "Copy Only"
internal const val COPY_OPTIONS = "More copy options"
internal const val COPY_HINT = "Copy and clear all notes in this project"
internal const val COPY_FAILED = "Copy failed. Notes kept."

internal fun noteCount(size: Int) = if (size == 1) "1 note" else "$size notes"

private fun copyAction(title: String, perform: () -> Unit) = object : AbstractAction(title) {
    override fun actionPerformed(e: ActionEvent) = perform()
}

internal class CopyAllButton(copyAndClear: () -> Unit, keep: () -> Unit) :
    JBOptionButton(copyAction(COPY_AND_CLEAR) {
        // Dismissing Clear All can restore this button under the pointer on the second click.
        val mouse = EventQueue.getCurrentEvent() as? MouseEvent
        if (mouse == null || mouse.clickCount <= 1) copyAndClear()
    }, arrayOf(copyAction(COPY_ONLY, keep))) {
    init {
        toolTipText = COPY_HINT
        optionTooltipText = "Copy options: Copy & Clear or Copy Only"
        getAccessibleContext().accessibleName = COPY_AND_CLEAR
    }

    // Use the platform primary style without binding Enter in the surrounding editor.
    override fun isDefaultButton() = isEnabled
}

// Put Cancel on the trigger side so a second click cannot approve a destructive action.
internal class ConfirmationButtons(clearSize: Dimension) : JPanel(BorderLayout(gap(5), 0)) {
    val cancel = NoteButton("Cancel")
    private val cancelWidth = cancel.preferredSize.width
    val confirm = NoteButton("Clear", accent = NoteColors.destructive).apply {
        border = JBUI.Borders.empty(5, 8)
    }

    init {
        isOpaque = false
        cancel.preferredSize = clearSize
        add(cancel)
        add(confirm, BorderLayout.EAST)
        for (button in listOf(cancel, confirm)) {
            button.registerKeyboardAction({ button.doClick(0) }, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0),
                JComponent.WHEN_FOCUSED)
        }
    }

    fun prepareClear(count: String) = prepare("Clear", "Clear $count in this project", "Cancel clearing notes")

    fun prepareDelete(number: Int) = prepare("Delete", "Delete note #$number", "Cancel deleting note #$number")

    fun fitWidth(available: Int) {
        val side = if (available < confirm.preferredSize.width + cancelWidth + gap(5)) BorderLayout.SOUTH else BorderLayout.EAST
        if ((layout as BorderLayout).getConstraints(confirm) != side) {
            remove(confirm)
            add(confirm, side)
            revalidate()
        }
    }

    private fun prepare(title: String, hint: String, cancelHint: String) {
        confirm.text = title
        confirm.toolTipText = hint
        confirm.accessibleContext.accessibleName = hint
        cancel.toolTipText = cancelHint
        cancel.accessibleContext.accessibleName = cancelHint
    }
}

internal class CopyNoteButton : NoteButton("", "Copy this note as Markdown", AllIcons.Actions.Copy) {
    private val reset = Timer(1300) { resetIcon() }.apply { isRepeats = false }

    fun copied() {
        icon = AllIcons.Actions.Checked
        reset.restart()
    }

    fun resetIcon() {
        reset.stop()
        icon = AllIcons.Actions.Copy
    }

    override fun removeNotify() {
        resetIcon()
        super.removeNotify()
    }
}

internal open class NoteButton(
    title: String,
    hint: String = title,
    icon: Icon? = null,
    private val accent: Color? = null,
) : JButton(icon) {
    private val primary get() = accent != null

    init {
        putClientProperty("html.disable", true)
        text = title
        toolTipText = hint
        getAccessibleContext().accessibleName = hint
        isOpaque = false
        isContentAreaFilled = false
        isFocusPainted = false
        isRolloverEnabled = true
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        iconTextGap = gap(5)
        border = JBUI.Borders.empty(5, if (title.isEmpty()) 6 else if (primary) 14 else 8)
        if (primary) {
            font = font.deriveFont(Font.BOLD)
            foreground = if (accent === NoteColors.destructive) Color.WHITE else NoteColors.onAccent
        } else foreground = NoteColors.ink
    }

    override fun updateUI() = setUI(object : BasicButtonUI() {
        override fun paintText(g: Graphics, button: AbstractButton, rect: Rectangle, text: String) {
            if (button.isEnabled) return super.paintText(g, button, rect, text)
            (g as? Graphics2D)?.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.color = NoteColors.muted
            g.drawString(text, rect.x, rect.y + g.fontMetrics.ascent)
        }
    })

    override fun getPreferredSize(): Dimension = super.getPreferredSize().apply {
        if (!isPreferredSizeSet) {
            height = maxOf(height, gap(30))
            width = maxOf(width, gap(30))
        }
    }

    override fun paintComponent(g: Graphics) {
        val ink = g.create() as Graphics2D
        ink.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val fill = when {
            !isEnabled -> if (primary) NoteColors.disabledAccent else null
            accent != null && model.isPressed -> accent.darker()
            accent != null && model.isRollover -> ColorUtil.mix(accent, foreground, 0.09)
            accent != null -> accent
            model.isPressed -> NoteColors.pressed
            isSelected -> NoteColors.active
            model.isRollover -> NoteColors.hover
            else -> null
        }
        val arc = gap(14)
        if (fill != null) {
            ink.color = fill
            ink.fillRoundRect(0, 0, width, height, arc, arc)
        }
        if (hasFocus()) {
            ink.color = if (primary) foreground else NoteColors.link
            ink.drawRoundRect(2, 2, width - 5, height - 5, arc, arc)
        }
        ink.dispose()
        super.paintComponent(g)
    }
}

internal fun codeFont() = EditorColorsManager.getInstance().globalScheme.getFont(EditorFontType.PLAIN)

internal fun textView(value: String, name: String, code: Boolean = false) = JBTextArea(value).apply {
    isEditable = false
    caretColor = Color(0, 0, 0, 0)
    accessibleContext.accessibleName = name
    lineWrap = true
    wrapStyleWord = true
    font = if (code) codeFont() else JLabel().font.deriveFont(Font.PLAIN)
    background = NoteColors.inset
    border = JBUI.Borders.empty(8, 10)
    caretPosition = 0
}

internal fun scroll(area: JTextArea) = JBScrollPane(area).apply {
    border = JBUI.Borders.empty()
    horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
}

internal fun JBTextArea.measuredHeight(available: Int, maxRows: Int): Int {
    setSize(available.coerceAtLeast(gap(90)), Short.MAX_VALUE.toInt())
    val limit = getFontMetrics(font).height * maxRows + insets.top + insets.bottom
    return minOf(preferredSize.height, limit)
}

// Refine only colliding suffixes. Each distinct path is split once per notebook change.
internal fun shortestPathLabels(paths: Collection<String>): Map<String, String> {
    val parts = paths.distinct().associateWith { it.split('/') }
    val labels = mutableMapOf<String, String>()
    fun distinguish(group: Collection<String>, depth: Int) {
        for (siblings in group.groupBy { parts.getValue(it).getOrNull(parts.getValue(it).size - depth) }.values) {
            val path = siblings.first()
            if (siblings.size == 1) labels[path] = parts.getValue(path).takeLast(depth).joinToString("/")
            else distinguish(siblings, depth + 1)
        }
    }
    distinguish(parts.keys, 1)
    return labels
}

internal fun JBLabel.fitPath(path: String, available: Int, suffix: String = path.substringAfterLast('/')) {
    val metrics = getFontMetrics(font)
    fun shorten(value: String, width: Int): String {
        if (metrics.stringWidth(value) <= width) return value
        var left = 0
        var right = value.length
        fun clipped(n: Int) = value.take((n + 1) / 2) + "…" + value.takeLast(n / 2)
        while (left < right) {
            val mid = (left + right + 1) / 2
            if (metrics.stringWidth(clipped(mid)) <= width) left = mid else right = mid - 1
        }
        return clipped(left)
    }
    text = when {
        metrics.stringWidth(path) <= available -> path
        metrics.stringWidth(suffix) <= available -> suffix
        '/' !in suffix -> shorten(suffix, available)
        else -> {
            // The first directory of the shortest suffix distinguishes this group.
            val directory = suffix.substringBefore('/')
            val name = suffix.substringAfterLast('/')
            val separator = if (suffix.count { it == '/' } == 1) "/" else "/…/"
            val budget = available - metrics.stringWidth(separator)
            val directoryWidth = maxOf(budget - metrics.stringWidth(name), budget / 2)
            val directoryPart = shorten(directory, directoryWidth)
            directoryPart + separator + shorten(name, budget - metrics.stringWidth(directoryPart))
        }
    }
}

internal fun locationHeader(note: Note, width: Int) = JPanel(BorderLayout(gap(8), 0)).apply {
    isOpaque = false
    val badge = if (note.id == 0) null else JBLabel(NumberIcon(note.number, 20))
    val source = if (note.isSelection) "${note.reference}  ·  ${note.language}" else note.reference
    val reference = label(source, NoteColors.muted).apply { toolTipText = note.description }
    if (badge != null) add(badge, BorderLayout.WEST)
    val space = width - if (badge == null) 0 else badge.preferredSize.width + gap(8)
    val inline = space - reference.preferredSize.width - gap(8)
    val stacked = inline < gap(88)
    add(JPanel(BorderLayout(gap(8), gap(1))).apply {
        isOpaque = false
        add(label("", bold = true).apply {
            fitPath(note.path, if (stacked) space else inline)
            toolTipText = note.description
            accessibleContext.accessibleName = note.path
            minimumSize = Dimension(0, preferredSize.height)
        })
        add(reference, if (stacked) BorderLayout.SOUTH else BorderLayout.EAST)
    })
}
