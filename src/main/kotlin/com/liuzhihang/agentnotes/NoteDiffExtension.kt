package com.liuzhihang.agentnotes

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffVcsDataKeys
import com.intellij.diff.EditorDiffViewer
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.contents.EmptyContent
import com.intellij.diff.contents.FileContent
import com.intellij.diff.requests.ContentDiffRequest
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.tools.fragmented.UnifiedDiffViewer
import com.intellij.diff.tools.util.base.DiffViewerListener
import com.intellij.diff.util.Side
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.Document
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key

private val diffViews = Key.create<List<NoteView>>("AgentNotes.DiffViews")

internal fun Editor.noteViews(): List<NoteView> =
    getUserData(diffViews) ?: notePath()?.let { listOf(NoteView(this, document, NoteSource(it))) }.orEmpty()

// A unified editor displays a synthetic document. Its offsets never enter persistent state.
internal data class NoteView(
    val editor: Editor,
    val document: Document,
    val source: NoteSource,
    val side: Side? = null,
    private val unified: UnifiedDiffViewer? = null,
) {
    fun sourceStart(start: Int, end: Int): Int? {
        val viewer = unified ?: return start
        if (!viewer.isContentGood || viewer.isStateIsOutOfDate) return null
        // A column selection can include virtual spaces outside the document.
        val code = editor.document.immutableCharSequence.subSequence(start, end).toString()
        return projectRange(editor.document, document, start, code) { viewer.transferLineFromOnesideStrict(side!!, it) }
    }

    fun displayStart(start: Int, code: String): Int? {
        val viewer = unified ?: return start
        if (!viewer.isContentGood || viewer.isStateIsOutOfDate) return null
        return projectRange(document, editor.document, start, code) { viewer.transferLineToOnesideStrict(side!!, it) }
    }

    private inline fun projectRange(from: Document, to: Document, start: Int, code: String, convert: (Int) -> Int): Int? {
        val first = from.getLineNumber(start)
        return mapDiffStart(first, from.getLineNumber(start + code.length - 1), start - from.getLineStartOffset(first),
            code, to.immutableCharSequence, { if (it < to.lineCount) to.getLineStartOffset(it) else null }, convert)
    }
}

private fun DocumentContent.source(project: Project): NoteSource? {
    val info = getUserData(DiffVcsDataKeys.REVISION_INFO)
    if (info != null) {
        if (info.first.isNonLocal) return null
        val path = revisionPath(project.basePath ?: return null, info.first.path) ?: return null
        val revision = info.second.asString().takeIf { it.isNotBlank() && it.none(Char::isISOControl) } ?: return null
        return NoteSource(path, revision)
    }
    val file = (this as? FileContent)?.file ?: return null
    if (FileDocumentManager.getInstance().getFile(document) != file) return null
    return relativePath(project, file)?.let { NoteSource(it) }
}

class NoteDiffExtension : DiffExtension(), DumbAware {
    override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
        if (viewer !is EditorDiffViewer || request !is ContentDiffRequest) return
        val project = context.project ?: return
        val contents = request.contents
        if (project.isDefault || project.isDisposed || contents.size != 2 ||
            contents.any { it !is DocumentContent && it !is EmptyContent }) return
        val unified = viewer as? UnifiedDiffViewer
        // Shared context in unified view belongs to the right side when both projections are exact.
        val views = listOf(Side.RIGHT, Side.LEFT).mapNotNull { side ->
            val content = contents[side.index] as? DocumentContent ?: return@mapNotNull null
            val editor = unified?.editor ?: viewer.editors.singleOrNull { it.document === content.document }
            if (editor == null || editor.project != project) return@mapNotNull null
            val source = content.source(project) ?: return@mapNotNull null
            NoteView(editor, content.document, source, side, unified)
        }
        if (views.isEmpty()) return
        val notes = project.service<ReviewNotes>()
        val binding = DiffBinding(notes, views, unified)
        Disposer.register(viewer, binding)
        notes.diffs.add(binding)
        val byEditor = views.groupBy { it.editor }
        for ((editor, sides) in byEditor) {
            editor.putUserData(diffViews, sides)
            notes.attach(editor)
            installDiffToolbar(editor, byEditor.keys, binding)
        }
        unified?.addListener(binding)
    }
}

internal class DiffBinding(
    private val notes: ReviewNotes,
    private val original: List<NoteView>,
    private val unified: UnifiedDiffViewer?,
) : DiffViewerListener(), Disposable {
    var views = original
        private set

    fun sourceDocuments() = original.filter { it.source.revision == null }.map { it.document }

    fun rebind(project: Project, moved: Set<Document>) {
        if (original.none { it.document in moved }) return
        views = original.mapNotNull { view ->
            if (view.source.revision != null) return@mapNotNull view
            val file = FileDocumentManager.getInstance().getFile(view.document) ?: return@mapNotNull null
            val path = relativePath(project, file) ?: return@mapNotNull null
            view.copy(source = NoteSource(path))
        }
        for (editor in original.map { it.editor }.distinct()) {
            editor.putUserData(diffViews, views.filter { it.editor == editor })
            notes.attach(editor)
        }
    }

    override fun onBeforeRediff() = notes.repaintDiff(views, clear = true)
    override fun onAfterRediff() = notes.repaintDiff(views, clear = false)

    override fun dispose() {
        unified?.removeListener(this)
        notes.diffs.remove(this)
        for (editor in original.map { it.editor }.distinct()) {
            notes.detach(editor)
            editor.putUserData(diffViews, null)
        }
    }
}
