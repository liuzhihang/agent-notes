package com.liuzhihang.agentnotes

import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.util.ui.JBUI
import java.awt.AWTEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.JComponent
import javax.swing.border.Border

internal class PreviewWindow(
    project: Project,
    private val content: PreviewContent,
    private val closed: () -> Unit,
) : DialogWrapper(project, false, IdeModalityType.MODELESS) {
    init {
        title = "Markdown Preview — ${project.name}"
        isResizable = true
        content.useWindowLayout()
        content.preferredSize = JBUI.size(720, 530)
        content.minimumSize = JBUI.size(380, 231)
        init()
        // Recheck anchors on return from the editor, without reformatting on every keystroke.
        window?.addWindowListener(object : WindowAdapter() {
            private var returning = false

            override fun windowDeactivated(e: WindowEvent) { returning = true }
            override fun windowActivated(e: WindowEvent) {
                if (returning && !project.isDisposed) content.refreshPositions()
            }
        })
    }

    override fun getDimensionServiceKey() = "AgentNotes.MarkdownPreview"
    override fun createContentPaneBorder(): Border = JBUI.Borders.empty()
    override fun createCenterPanel(): JComponent = content
    override fun createSouthPanel(): JComponent? = null
    override fun getPreferredFocusedComponent(): JComponent = content.preview

    fun open() {
        show()
        content.restoreReadingPosition()
    }

    fun activate() {
        toFront()
        content.preview.requestFocusInWindow()
    }

    fun refresh(notes: List<Note>) = content.refresh(notes)

    fun schedulePositions() = content.schedulePositions()

    override fun doCancelAction(source: AWTEvent?) {
        if (source is WindowEvent && source.id == WindowEvent.WINDOW_CLOSING) dismiss()
        else super.doCancelAction(source)
    }

    override fun doCancelAction() {
        if (!content.cancelConfirmation()) super.doCancelAction()
    }

    fun dismiss() = close(CANCEL_EXIT_CODE)

    override fun dispose() {
        content.stop()
        closed()
        super.dispose()
    }
}
