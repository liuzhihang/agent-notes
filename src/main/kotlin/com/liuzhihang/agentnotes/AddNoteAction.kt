package com.liuzhihang.agentnotes

import com.intellij.codeInsight.hint.HintManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.PlatformCoreDataKeys
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.popup.JBPopupFactory
import javax.swing.JComponent

internal fun Editor.notePath(): String? {
    val project = project ?: return null
    if (isDisposed || project.isDisposed || project.isDefault || editorKind != EditorKind.MAIN_EDITOR) return null
    val file = FileDocumentManager.getInstance().getFile(document) ?: return null
    return relativePath(project, file)
}

internal fun Editor.hasNoteSelection() =
    caretModel.caretCount == 1 && selectionModel.selectionStart < selectionModel.selectionEnd

internal fun Editor.addTarget(): NoteTarget? = when {
    caretModel.caretCount != 1 -> null
    hasNoteSelection() -> NoteTarget.SELECTION
    else -> NoteTarget.FILE
}

internal val NoteTarget.addTitle: String
    get() = when (this) {
        NoteTarget.SELECTION -> "Add Agent Note"
        NoteTarget.FILE -> "Add File Note"
        NoteTarget.DIRECTORY -> "Add Directory Note"
    }

internal fun addNote(editor: Editor) {
    if (editor.isDisposed) return
    val project = editor.project ?: return
    if (project.isDisposed) return
    val target = editor.addTarget() ?: return
    val views = editor.noteViews()
    if (target == NoteTarget.FILE) {
        val view = views.firstOrNull() ?: return
        val note = Note(path = view.source.path, target = target, diffSide = view.side, revision = view.source.revision)
        showNotePopup(editor, editor.contentComponent, note) { comment ->
            if (!project.isDisposed) project.service<ReviewNotes>().addTarget(note.copy(comment = comment))
        }
        return
    }
    val selection = editor.selectionModel
    val from = selection.selectionStart
    val to = selection.selectionEnd
    for (view in views) {
        val start = view.sourceStart(from, to) ?: continue
        val document = view.document
        val text = document.immutableCharSequence
        val stamp = document.modificationStamp
        val note = snapshot(view.source.path, text, start, start + (to - from), document::getLineNumber)
            .copy(diffSide = view.side, revision = view.source.revision)
        showNotePopup(editor, editor.contentComponent, note) { comment ->
            if (!project.isDisposed) project.service<ReviewNotes>().add(note.copy(comment = comment), document, text, stamp)
        }
        return
    }
    if (editor.editorKind == EditorKind.DIFF) {
        HintManager.getInstance().showInformationHint(editor, "Select a continuous range on one side of the diff")
    }
}

class AddNoteAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val editor = e.getData(CommonDataKeys.EDITOR)
        val target = editor?.takeIf { !it.isDisposed && it.project == e.project }?.addTarget()
        e.presentation.isEnabledAndVisible = editor != null && target != null && editor.noteViews().isNotEmpty()
        if (target != null) e.presentation.text = target.addTitle
    }

    override fun actionPerformed(e: AnActionEvent) {
        val editor = e.getData(CommonDataKeys.EDITOR)?.takeIf { it.project == e.project } ?: return
        if (e.isFromActionToolbar && editor.editorKind == EditorKind.MAIN_EDITOR && editor.hasNoteSelection()) {
            // Dismiss only the top dismissible hint before opening the note at the same selection.
            HintManager.getInstance().hideHints(HintManager.HIDE_BY_ESCAPE, true, false)
        }
        addNote(editor)
    }
}

class AddProjectNoteAction : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    private fun note(e: AnActionEvent): Note? {
        val project = e.project ?: return null
        if (project.isDisposed || project.isDefault) return null
        if ((e.getData(PlatformCoreDataKeys.SELECTED_ITEMS)?.size ?: 0) > 1) return null
        val file = e.getData(CommonDataKeys.VIRTUAL_FILE_ARRAY)?.singleOrNull() ?: return null
        val path = relativePath(project, file) ?: return null
        return Note(path = path, target = if (file.isDirectory) NoteTarget.DIRECTORY else NoteTarget.FILE)
    }

    override fun update(e: AnActionEvent) {
        val note = note(e)
        e.presentation.isEnabledAndVisible = note != null
        if (note != null) e.presentation.text = note.target.addTitle
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val note = note(e) ?: return
        val owner = e.getData(PlatformCoreDataKeys.CONTEXT_COMPONENT) as? JComponent ?: return
        val position = JBPopupFactory.getInstance().guessBestPopupLocation(owner)
        showNotePopup(null, owner, note, position) { comment ->
            if (!project.isDisposed) project.service<ReviewNotes>().addTarget(note.copy(comment = comment))
        }
    }
}
