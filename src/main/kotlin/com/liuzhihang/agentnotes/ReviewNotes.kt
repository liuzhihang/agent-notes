package com.liuzhihang.agentnotes

import com.intellij.openapi.Disposable
import com.intellij.ide.projectView.ProjectView
import com.intellij.openapi.application.EDT
import com.intellij.openapi.components.SerializablePersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.EditorKind
import com.intellij.openapi.editor.ScrollType
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorOpenRequest
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.StatusBar
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.openapi.wm.ToolWindowId
import com.intellij.util.xmlb.annotations.Property
import javax.swing.JComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun root(project: Project) = project.basePath?.let { LocalFileSystem.getInstance().findFileByPath(it) }

// Selections need a text editor for positioning. Files and the guide use their default editor.
internal suspend fun Project.openNoteFile(file: VirtualFile, focus: Boolean, asText: Boolean = false): Editor? {
    val manager = FileEditorManager.getInstance(this)
    val request = FileEditorOpenRequest.withFocus(focus)
    if (asText) return manager.openTextEditor(OpenFileDescriptor(this, file), request)
    manager.openFile(file, request)
    return null
}

internal fun relativePath(project: Project, file: VirtualFile): String? {
    if (!file.isValid || !file.isInLocalFileSystem) return null
    val base = root(project) ?: return null
    if (base == file) return "."
    if (!VfsUtilCore.isAncestor(base.canonicalFile ?: base, file.canonicalFile ?: return null, true)) return null
    return VfsUtilCore.getRelativePath(file, base, '/')?.takeIf(::isRelativePath)
}

data class Notebook(
    @field:Property val nextId: Int = 1,
    @field:Property val notes: List<Note> = emptyList(),
    @field:Property val includeCode: Boolean = true,
) {
    internal fun numbered() = copy(notes = notes.mapIndexed { i, note -> note.atPosition(i) })

    internal fun without(id: Int, reviewed: List<Note>? = null): Notebook? {
        if (reviewed != null && reviewed !== notes) return null
        val remaining = notes.filterNot { it.id == id }
        return if (remaining.size == notes.size) null else copy(notes = remaining).numbered()
    }
}

@Service(Service.Level.PROJECT)
@State(name = "AgentNotes", storages = [Storage(StoragePathMacros.WORKSPACE_FILE)])
class ReviewNotes(private val project: Project, private val scope: CoroutineScope) : SerializablePersistentStateComponent<Notebook>(Notebook()), Disposable {
    private val documents = mutableMapOf<Document, DocumentNotes>()
    internal val diffs = mutableSetOf<DiffBinding>()
    internal var onChange: ((Int?) -> Unit)? = null
    internal var onInspect: ((Int) -> Unit)? = null
    internal var onPositionChange: ((String?) -> Unit)? = null
    private var drawer: PreviewDrawer? = null
    private var window: PreviewWindow? = null

    override fun loadState(state: Notebook) = super.loadState(state.numbered())

    internal fun setIncludeCode(include: Boolean) {
        if (state.includeCode == include) return
        updateState { it.copy(includeCode = include) }
        onChange?.invoke(null)
    }

    internal fun togglePreview(anchor: NotesStrip, active: (Boolean) -> Unit) {
        window?.let { it.activate(); return }
        if (drawer?.anchor === anchor) {
            drawer?.toggle()
            return
        }
        drawer?.remove()
        if (state.notes.isEmpty() || !anchor.isShowing) return
        active(true)
        drawer = PreviewDrawer(anchor, PreviewContent(this, project, scope), ::showPreview) {
            drawer = null
            active(false)
        }
        drawer?.open()
    }

    internal fun showPreview(origin: JComponent) {
        if (!origin.isShowing || project.isDisposed || state.notes.isEmpty()) return
        window?.let { it.activate(); return }
        val content = drawer?.detach() ?: PreviewContent(this, project, scope)
        val dialog = PreviewWindow(project, content) { window = null }
        window = dialog
        dialog.open()
    }

    internal fun copyAll(anchor: JComponent?): String? =
        drawer?.takeIf { it.anchor === anchor }?.copy() ?: copyNotes(this, state.notes)

    internal fun copyAndClearFrom(anchor: NotesStrip): Boolean =
        drawer?.takeIf { it.anchor === anchor }?.copyAndClear() ?: copyAndClear(state)

    private fun changed(id: Int?, keepDrawer: Boolean = false) {
        val items = state.notes
        project.dismissStaleReviewPopup(items)
        if (keepDrawer && items.isNotEmpty()) drawer?.refresh(items) else drawer?.remove()
        if (items.isEmpty()) window?.dismiss() else window?.refresh(items)
        onChange?.invoke(id)
    }

    private fun positionsChanged(path: String?) {
        onPositionChange?.invoke(path)
        drawer?.schedulePositions()
        window?.schedulePositions()
    }

    private fun append(draft: Note): Note {
        val note = draft.copy(id = state.nextId).atPosition(state.notes.size)
        updateState { it.copy(nextId = it.nextId + 1, notes = it.notes + note) }
        return note
    }

    // Whole targets carry a path and feedback. Even an empty file needs no document or anchor.
    internal fun addTarget(draft: Note) {
        if (project.isDisposed || draft.isSelection || draft.comment.isBlank() || !isRelativePath(draft.path)) return
        if (draft.revision == null && file(draft) == null) return
        changed(append(draft).id)
    }

    internal fun add(draft: Note, document: Document, text: CharSequence, stamp: Long) {
        if (project.isDisposed || draft.comment.isBlank()) return
        scope.launch(Dispatchers.EDT) {
            val checked = withContext(Dispatchers.Default) { draft.withRestoreGuard(text) }
            if (draft.revision == null) {
                val file = FileDocumentManager.getInstance().getFile(document) ?: return@launch
                if (relativePath(project, file) != draft.path) return@launch
            }
            val note = append(checked)
            // Unified viewers aren't among the source document's editors.
            val editors = EditorFactory.getInstance().editors(document, project).toList().toMutableSet()
            for (diff in diffs) for (view in diff.views) {
                if (view.source.matches(note)) editors.add(view.editor)
            }
            for (editor in editors) {
                if (editor.isDisposed) continue
                for (view in editor.noteViews()) {
                    if (!view.source.matches(note)) continue
                    val known = view.document === document && stamp == document.modificationStamp
                    attach(view, if (known) note else null)
                }
            }
            changed(note.id)
        }
    }

    internal fun edit(id: Int, comment: String) {
        if (comment.isBlank()) return
        val note = state.notes.firstOrNull { it.id == id }?.copy(comment = comment) ?: return
        updateState { book -> book.copy(notes = book.notes.map { if (it.id == id) note else it }) }
        documents.values.forEach { it.update(note) }
        changed(id)
    }

    internal fun delete(id: Int, reviewed: List<Note>? = null) {
        val updated = state.without(id, reviewed) ?: return
        updateState { updated }
        val remaining = updated.notes.associateBy { it.id }
        for ((document, tracked) in documents.toMap()) {
            tracked.delete(id, remaining)
            if (tracked.isEmpty()) documents.remove(document)?.let(Disposer::dispose)
        }
        changed(null, keepDrawer = reviewed != null)
    }

    internal fun copyAndClear(
        reviewed: Notebook,
        positions: Map<Int, String> = reviewed.notes.associate { it.id to status(it) },
        text: String = markdown(reviewed.notes, reviewed.includeCode) { positions.getValue(it.id) },
    ): Boolean {
        val copied = reviewed.copyBeforeClear(
            text, current = { if (project.isDisposed) null else state },
            positionsMatch = { reviewed.notes.all { status(it) == positions[it.id] } },
        )
        if (!copied) return false
        if (!clearAll(reviewed)) return false
        StatusBar.Info.set("Copied and cleared ${noteCount(reviewed.notes.size)}", project)
        return true
    }

    internal fun clearAll(reviewed: Notebook): Boolean {
        if (project.isDisposed || state !== reviewed || reviewed.notes.isEmpty()) return false
        val cleared = reviewed.copy(notes = emptyList())
        if (updateState { if (it === reviewed) cleared else it } !== cleared) return false
        navigation?.cancel()
        releaseDocuments()
        changed(null)
        return true
    }

    private fun releaseDocuments() {
        documents.values.forEach(Disposer::dispose)
        documents.clear()
    }

    internal fun showList() {
        ToolWindowManager.getInstance(project).getToolWindow("Review Notes")?.show()
    }

    internal fun inspect(editor: Editor, id: Int) {
        val note = state.notes.firstOrNull { it.id == id } ?: return
        if (editor.isDisposed) return
        val view = editor.noteViews().firstOrNull { it.source.matches(note) } ?: return
        navigation?.cancel()
        if (!select(view, note)) return
        drawer?.remove()
        onInspect?.invoke(id)
        showReviewPopup(editor, note, this)
    }

    internal fun attach(editor: Editor) {
        if (editor.isDisposed || editor.project != project || state.notes.isEmpty()) return
        editor.noteViews().forEach { attach(it, null) }
    }

    private fun attach(view: NoteView, known: Note?) {
        val doc = view.document
        val local = state.notes.filter { it.isSelection && view.source.matches(it) }
        if (local.isEmpty()) return
        val path = view.source.path
        val tracked = documents.getOrPut(doc) {
            DocumentNotes(doc, view.source, scope) { positionsChanged(path) }
        }
        if (tracked.source == view.source) tracked.attach(view, local, known)
    }

    internal fun repaintDiff(views: List<NoteView>, clear: Boolean) {
        for (view in views) documents[view.document]?.repaint(view, clear)
    }

    internal fun filesChanged(moved: List<VirtualFile>) {
        if (state.notes.isEmpty() && diffs.isEmpty()) return
        if (moved.isNotEmpty()) filesMoved(moved)
        // Directories and unopened files have no document listener.
        positionsChanged(null)
    }

    private fun filesMoved(moved: List<VirtualFile>) {
        val files = FileDocumentManager.getInstance()
        val affected = mutableSetOf<Document>()
        val main = EditorFactory.getInstance().editorList.filter {
            it.project == project && !it.isDisposed && it.editorKind == EditorKind.MAIN_EDITOR
        }
        for (doc in main.map { it.document } + diffs.flatMap { it.sourceDocuments() }) {
            val file = files.getFile(doc) ?: continue
            if (moved.any { VfsUtilCore.isAncestor(it, file, false) }) affected.add(doc)
        }
        if (affected.isEmpty()) return
        for (doc in affected) documents.remove(doc)?.let(Disposer::dispose)
        for (diff in diffs) diff.rebind(project, affected)
        main.filter { it.document in affected }.forEach(::attach)
    }

    internal fun detach(editor: Editor) {
        val docs = if (editor.editorKind == EditorKind.DIFF) editor.noteViews().map { it.document }
            else listOf(editor.document)
        for (doc in docs) {
            val tracked = documents[doc] ?: continue
            tracked.detach(editor)
            if (tracked.isEmpty()) {
                documents.remove(doc)?.let(Disposer::dispose)
                positionsChanged(tracked.source.path)
            }
        }
    }

    private fun file(note: Note): VirtualFile? {
        if (note.revision != null || !isRelativePath(note.path)) return null
        val base = root(project) ?: return null
        val target = if (note.path == ".") base else base.findFileByRelativePath(note.path) ?: return null
        return target.takeIf { it.isDirectory == (note.target == NoteTarget.DIRECTORY) && relativePath(project, it) == note.path }
    }

    internal fun status(note: Note): String {
        if (note.revision != null) return ""
        val file = file(note) ?: return if (note.target == NoteTarget.DIRECTORY) "Directory unavailable" else "File unavailable"
        if (!note.isSelection) return ""
        val doc = FileDocumentManager.getInstance().getCachedDocument(file) ?: return "Not checked"
        val tracked = documents[doc] ?: return "Not checked"
        val start = tracked.currentStart(note) ?: return if (tracked.checking(note)) "Not checked" else "Changed or ambiguous"
        val first = doc.getLineNumber(start) + 1
        val last = doc.getLineNumber(start + note.code.length - 1) + 1
        return note.movement(first, last)
    }

    private var navigation: Job? = null

    internal fun navigate(note: Note, finished: () -> Unit) {
        navigation?.cancel()
        navigation = scope.launch(Dispatchers.EDT) {
            open(note)
            finished()
        }
    }

    private suspend fun open(note: Note) {
        if (note.diffSide != null) {
            val visible = diffs.flatMap { it.views }.filter { it.source.matches(note) && it.editor.component.isShowing }
            for (view in visible.sortedByDescending { it.side == note.diffSide }) {
                if (!note.isSelection) {
                    view.editor.contentComponent.requestFocusInWindow()
                    return
                }
                val tracked = documents[view.document] ?: continue
                tracked.awaitLocation(note)
                if (view.editor.isDisposed || documents[view.document] !== tracked) return
                if (view.editor.component.isShowing && select(view, note)) return
            }
        }
        val file = file(note) ?: return
        if (file.isDirectory) {
            ToolWindowManager.getInstance(project).getToolWindow(ToolWindowId.PROJECT_VIEW)?.show {
                if (!project.isDisposed && file.isValid && state.notes.any { it.id == note.id }) {
                    ProjectView.getInstance(project).select(null, file, false)
                }
            }
            return
        }
        val editor = project.openNoteFile(file, focus = false, asText = note.isSelection) ?: return
        if (editor.isDisposed || state.notes.none { it.id == note.id }) return
        val view = editor.noteViews().singleOrNull { it.source.matches(note) } ?: return
        attach(view, null)
        val tracked = documents[view.document] ?: return
        tracked.awaitLocation(note)
        if (!editor.isDisposed && documents[view.document] === tracked) select(view, note)
    }

    private fun select(view: NoteView, note: Note): Boolean {
        if (state.notes.none { it.id == note.id }) return false
        val editor = view.editor
        val start = documents[view.document]?.currentStart(note)?.let { view.displayStart(it, note.code) }
        if (start == null && view.side != null) return false
        val doc = editor.document
        editor.caretModel.removeSecondaryCarets()
        editor.caretModel.moveToOffset(start ?: doc.getLineStartOffset((note.firstLine - 1).coerceIn(0, doc.lineCount - 1)))
        if (start == null) editor.selectionModel.removeSelection()
        else editor.selectionModel.setSelection(start, start + note.code.length)
        editor.scrollingModel.scrollToCaret(ScrollType.MAKE_VISIBLE)
        return true
    }

    override fun dispose() {
        project.dismissReviewPopup()
        navigation?.cancel()
        drawer?.remove()
        window?.dismiss()
        diffs.toList().forEach(Disposer::dispose)
        releaseDocuments()
        onChange = null
        onInspect = null
        onPositionChange = null
    }
}
