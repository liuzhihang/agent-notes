package com.liuzhihang.agentnotes

import com.intellij.codeInsight.hint.HintManager
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.ActionToolbar
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.Presentation
import com.intellij.openapi.actionSystem.ex.CustomComponentAction
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.event.EditorMouseEvent
import com.intellij.openapi.editor.event.EditorMouseListener
import com.intellij.openapi.editor.event.SelectionEvent
import com.intellij.openapi.editor.event.SelectionListener
import com.intellij.openapi.editor.toolbar.floating.FloatingToolbarComponent
import com.intellij.openapi.editor.toolbar.floating.FloatingToolbarProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.ui.popup.JBPopupListener
import com.intellij.openapi.ui.popup.LightweightWindowEvent
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.openapi.wm.StatusBar
import java.awt.Component
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import javax.swing.JComponent

private val toolbarKey = Key.create<NotesToolbar>("AgentNotes.Toolbar")

// IDEA handles positioning and fade. The strip paints a single surface, including on hover.
class NotesToolbarProvider : FloatingToolbarProvider {
    override val backgroundAlpha = 0f
    override val showingTime = 160
    override val retentionTime = 3000
    override val hidingTime = 350
    override val actionGroup: ActionGroup = NotesGroup()

    override suspend fun isApplicableAsync(dataContext: DataContext): Boolean {
        val editor = CommonDataKeys.EDITOR.getData(dataContext) ?: return false
        return editor.project != null && editor.editorKind == EditorKind.MAIN_EDITOR
    }

    override fun register(dataContext: DataContext, component: FloatingToolbarComponent, parentDisposable: Disposable) {
        val editor = CommonDataKeys.EDITOR.getData(dataContext) ?: return
        bind(editor, component, parentDisposable)
    }

    internal fun bind(editor: Editor, component: FloatingToolbarComponent, parentDisposable: Disposable,
                      siblings: Set<Editor> = emptySet()) {
        val toolbar = NotesToolbar(component, siblings)
        editor.putUserData(toolbarKey, toolbar)
        editor.selectionModel.addSelectionListener(toolbar, parentDisposable)
        editor.addEditorMouseListener(toolbar, parentDisposable)
        (component as? Component)?.addHierarchyListener(toolbar)
        Disposer.register(parentDisposable, Disposable {
            (component as? Component)?.removeHierarchyListener(toolbar)
            editor.putUserData(toolbarKey, null)
        })
        if (editor.editorKind == EditorKind.MAIN_EDITOR && editor.hasNoteSelection() && editor.hasNoteContext()) {
            component.scheduleShow()
        }
    }
}

private class NotesToolbar(private val component: FloatingToolbarComponent, private val siblings: Set<Editor>) :
    SelectionListener, EditorMouseListener, HierarchyListener {
    @Volatile var expanded = false
        private set
    @Volatile private var pinned = false

    fun expand(open: Boolean) {
        if (expanded == open) return
        expanded = open
        (component as? ActionToolbar)?.updateActionsAsync()
        component.scheduleShow()
    }

    fun pin(active: Boolean) {
        pinned = active
        component.autoHideable = !active
        if ((component as? Component)?.isShowing == true) component.scheduleShow()
    }

    override fun mousePressed(event: EditorMouseEvent) {
        activate(event.editor)
        expand(false)
        if (event.mouseEvent.button == java.awt.event.MouseEvent.BUTTON1 && event.editor.hasNoteContext()) {
            component.scheduleShow()
        }
    }

    fun siblingPinned(editor: Editor) = siblings.any { it !== editor && it.getUserData(toolbarKey)?.pinned == true }

    private fun activate(editor: Editor) {
        for (other in siblings) {
            if (other != editor) other.getUserData(toolbarKey)?.component?.hideImmediately()
        }
    }

    override fun mouseEntered(event: EditorMouseEvent) {
        if (siblingPinned(event.editor) || !event.editor.hasNoteContext()) return
        activate(event.editor)
        component.scheduleShow()
    }

    override fun hierarchyChanged(event: HierarchyEvent) {
        if (event.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L && !event.component.isShowing) {
            expanded = false
        }
    }

    override fun selectionChanged(e: SelectionEvent) {
        if (!e.editor.hasNoteSelection()) {
            component.scheduleHide()
            return
        }
        activate(e.editor)
        // Motion can start a show cycle while the group is empty. Refresh once on the first drag.
        if (e.oldRange.isEmpty) component.hideImmediately()
        component.scheduleShow()
    }
}

private fun Editor.hasNoteContext() = !isDisposed && noteViews().isNotEmpty()

private class NotesGroup : ActionGroup(), DumbAware {
    private val compact = arrayOf<AnAction>(StripAction(false))
    private val full = arrayOf<AnAction>(StripAction(true))

    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun getChildren(e: AnActionEvent?): Array<AnAction> {
        val editor = e?.getData(CommonDataKeys.EDITOR) ?: return EMPTY_ARRAY
        val toolbar = editor.getUserData(toolbarKey)
        if (editor.project != e.project || toolbar?.siblingPinned(editor) == true || !editor.hasNoteContext()) return EMPTY_ARRAY
        return if (toolbar?.expanded == true) full else compact
    }
}

private val countKey = Key.create<Int>("AgentNotes.Count")
private val targetKey = Key.create<NoteTarget>("AgentNotes.AddTarget")

private class StripAction(private val expanded: Boolean) : DumbAwareAction("Agent Notes"), CustomComponentAction {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val editor = e.getData(CommonDataKeys.EDITOR) ?: return
        val notes = e.project?.service<ReviewNotes>() ?: return
        e.presentation.putClientProperty(countKey, notes.state.notes.size)
        e.presentation.putClientProperty(targetKey, editor.addTarget())
    }

    override fun createCustomComponent(presentation: Presentation, place: String): JComponent =
        NotesStrip(expanded) { component, tool ->
            val editor = CommonDataKeys.EDITOR.getData(ActionToolbar.getDataContextFor(component))
            if (editor != null) perform(editor, tool, component)
        }.also { updateCustomComponent(it, presentation) }

    override fun updateCustomComponent(component: JComponent, presentation: Presentation) {
        (component as NotesStrip).sync(presentation.getClientProperty(countKey) ?: 0,
            presentation.getClientProperty(targetKey))
    }

    override fun actionPerformed(e: AnActionEvent) {
        val editor = e.getData(CommonDataKeys.EDITOR) ?: return
        perform(editor, if (expanded) Tool.CLOSE else Tool.EXPAND)
    }

    private fun perform(editor: Editor, tool: Tool, strip: NotesStrip? = null) {
        val project = editor.project ?: return
        if (editor.isDisposed || project.isDisposed || !editor.hasNoteContext()) return
        val toolbar = editor.getUserData(toolbarKey)
        if (tool != Tool.PREVIEW && tool != Tool.COPY && tool != Tool.COPY_MENU) toolbar?.expand(tool == Tool.EXPAND)
        val notes = project.service<ReviewNotes>()
        when (tool) {
            Tool.EXPAND, Tool.CLOSE -> Unit
            Tool.ADD -> addNote(editor)
            Tool.LIST -> notes.showList()
            Tool.PREVIEW -> if (strip != null) notes.togglePreview(strip) { active ->
                toolbar?.pin(active)
                strip.previewing(active)
            }
            Tool.COPY -> if (strip != null && notes.state.notes.isNotEmpty()) {
                if (notes.copyAndClearFrom(strip)) strip.syncCount(notes.state.notes.size)
                else if (!editor.isDisposed) HintManager.getInstance().showInformationHint(editor, COPY_FAILED)
            }
            Tool.COPY_MENU -> if (strip != null) {
                val arrow = strip.copyMenuAnchor()
                toolbar?.pin(true)
                JBPopupFactory.getInstance().createPopupChooserBuilder(listOf(COPY_ONLY))
                    .setItemChosenCallback {
                        if (!project.isDisposed && arrow.isShowing) {
                            notes.copyAll(strip)?.let { StatusBar.Info.set(it, project) }
                        }
                    }
                    .addListener(object : JBPopupListener {
                        override fun onClosed(event: LightweightWindowEvent) {
                            if (!editor.isDisposed) toolbar?.pin(strip.isDocked)
                        }
                    }).createPopup().showUnderneathOf(arrow)
            }
        }
    }
}
