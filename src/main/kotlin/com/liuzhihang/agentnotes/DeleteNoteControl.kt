package com.liuzhihang.agentnotes

import com.intellij.icons.AllIcons
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.EventQueue
import java.awt.GridLayout
import java.awt.Point
import java.awt.Toolkit
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.KeyStroke

/** Replaces the same action row. The destructive choice is on the side opposite the trash icon. */
internal class DeleteNoteControl(
    private val normal: JComponent,
    private val trigger: NoteButton,
    private val delete: (Int, List<Note>) -> Unit,
) : JPanel(BorderLayout(gap(6), 0)) {
    private val message = label("", bold = true)
    private val cancel = NoteButton("Cancel", "Cancel deleting note")
    private val confirm = NoteButton("Delete", "Confirm deleting note", accent = NoteColors.destructive).apply {
        border = JBUI.Borders.empty(5, 8)
    }
    private val buttons = JPanel(GridLayout(1, 2, gap(4), 0)).apply {
        isOpaque = false
        add(confirm)
        add(cancel)
    }
    private var pending: Note? = null
    private var prompt = ""
    val isPending: Boolean get() = pending != null
    private var reviewed: List<Note>? = null
    private var firstPress: MouseEvent? = null
    var layoutChanged: () -> Unit = {}

    init {
        isOpaque = false
        add(normal)
        cancel.addActionListener { cancel(restoreFocus = true) }
        val enter = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0)
        cancel.registerKeyboardAction({ cancel.doClick(0) }, enter, JComponent.WHEN_FOCUSED)
        confirm.registerKeyboardAction({ confirm.doClick(0) }, enter, JComponent.WHEN_FOCUSED)
        confirm.addActionListener {
            val note = pending ?: return@addActionListener
            val snapshot = reviewed ?: return@addActionListener
            if (!confirm.isShowing || isRepeatClick()) return@addActionListener
            cancel()
            delete(note.id, snapshot)
        }
    }

    fun request(note: Note, snapshot: List<Note>, shortPath: String) {
        if (pending != null || !trigger.isShowing || snapshot.none { it === note }) return
        pending = note
        reviewed = snapshot
        firstPress = EventQueue.getCurrentEvent() as? MouseEvent
        prompt = "Delete #${note.number} · $shortPath?"
        message.text = prompt
        message.toolTipText = "Delete #${note.number} · ${note.description}?"
        message.accessibleContext.accessibleName = message.toolTipText
        confirm.toolTipText = "Confirm deleting note #${note.number}"
        confirm.accessibleContext.accessibleName = confirm.toolTipText
        remove(normal)
        add(message)
        add(buttons, BorderLayout.EAST)
        changed()
        cancel.requestFocusInWindow()
    }

    fun cancel(restoreFocus: Boolean = false): Boolean {
        if (pending == null) return false
        pending = null
        reviewed = null
        firstPress = null
        remove(message)
        remove(buttons)
        add(normal)
        changed()
        if (restoreFocus) trigger.requestFocusInWindow()
        return true
    }

    private fun changed() {
        revalidate()
        repaint()
        layoutChanged()
    }

    // A resize or popup reposition can put another button under the second press.
    private fun isRepeatClick(): Boolean {
        val first = firstPress ?: return false
        val next = EventQueue.getCurrentEvent() as? MouseEvent ?: return false
        val delay = Toolkit.getDefaultToolkit().getDesktopProperty("awt.multiClickInterval") as? Int ?: 500
        return next.`when` - first.`when` in 0L..delay.toLong() &&
            Point.distance(first.xOnScreen.toDouble(), first.yOnScreen.toDouble(),
                next.xOnScreen.toDouble(), next.yOnScreen.toDouble()) <= gap(5)
    }

    override fun doLayout() {
        pending?.let { note ->
            val compact = width < gap(216)
            cancel.text = if (compact) "" else "Cancel"
            cancel.icon = if (compact) AllIcons.Actions.Close else null
            confirm.text = if (compact) "" else "Delete"
            confirm.icon = if (compact) AllIcons.General.Delete else null
            val available = width - buttons.preferredSize.width - gap(6)
            message.text = if (message.getFontMetrics(message.font).stringWidth(prompt) <= available)
                prompt else "Delete #${note.number}?"
        }
        super.doLayout()
    }
}
