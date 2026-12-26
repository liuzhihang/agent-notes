package com.liuzhihang.agentnotes

import com.intellij.icons.AllIcons
import com.intellij.openapi.Disposable
import com.intellij.openapi.components.service
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.content.ContentFactory
import com.intellij.ui.treeStructure.Tree
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Point
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.HierarchyEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTree
import javax.swing.KeyStroke
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.ToolTipManager
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreeCellRenderer
import javax.swing.tree.TreePath
import javax.swing.tree.TreeSelectionModel

class NotesWindowFactory : ToolWindowFactory, DumbAware {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = NotesPanel(project)
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        content.setDisposer(panel)
        toolWindow.contentManager.addContent(content)
    }
}

private class NotesPanel(private val project: Project) : JPanel(BorderLayout()), Disposable {
    private val notes = project.service<ReviewNotes>()
    private val root = DefaultMutableTreeNode()
    private val tree = Tree(root)
    private val treePane = JBScrollPane(tree)
    private var displayed: List<Note>? = null
    private var detailNote: Note? = null
    private val entries = mutableMapOf<Int, DefaultMutableTreeNode>()
    private val groups = mutableMapOf<String, DefaultMutableTreeNode>()
    private val statuses = mutableMapOf<Int, String>()
    private val dirtyPaths = mutableSetOf<String>()
    private val statusTimer = Timer(100) { refreshVisibleStatuses() }.apply { isRepeats = false }
    private var reloading = false
    private val clear = clearAllButton()
    private val preview = NoteButton("Preview", Tool.PREVIEW.title, Tool.PREVIEW.icon)
    private val all = CopyAllButton(::copyAndClear, ::copyOnly)
    private val copy = NoteButton("Copy", "Copy selected notes as Markdown", AllIcons.Actions.Copy)
    private val copyOne = CopyNoteButton()
    private val edit = NoteButton("", "Edit note", AllIcons.Actions.Edit)
    private val delete = NoteButton("", "Delete note", AllIcons.General.Delete)
    private val count = label("", NoteColors.muted)
    private val summary = label("", NoteColors.muted)
    private val fileLabel = label("", bold = true).apply { iconTextGap = gap(7) }
    private val locationLabel = label("", NoteColors.muted)
    private val detailStatus = label("", NoteColors.warning)
    private val original = textView("", "Original selection", code = true).apply {
        border = JBUI.Borders.empty(0, 10)
    }
    private val originalPane = scroll(original).apply {
        border = JBUI.Borders.customLine(NoteColors.accent, 0, 2, 0, 0)
        background = original.background
        viewportBorder = JBUI.Borders.empty(8, 0)
    }
    private val feedback = textView("", "Feedback")
    private val feedbackPane = scroll(feedback).apply {
        viewportBorder = JBUI.Borders.empty(4, 0)
        viewport.isOpaque = false
        isOpaque = false
    }
    private val singleActions = noteActions(edit, copyOne, delete)
    private val deletion = DeleteNoteControl(JPanel(BorderLayout(gap(5), gap(1))).apply {
        add(fileLabel)
        add(singleActions, BorderLayout.EAST)
        add(JPanel(BorderLayout(gap(6), 0)).apply {
            add(locationLabel)
            add(detailStatus, BorderLayout.EAST)
        }, BorderLayout.SOUTH)
    }, delete) { id, snapshot ->
        if (isShowing && tree.selectionCount == 1 && tree.selectionPath?.note()?.id == id) {
            notes.delete(id, snapshot)
            tree.requestFocusInWindow()
        }
    }
    private val details = JPanel(BorderLayout(0, gap(6)))
    private val context = JPanel(BorderLayout(gap(7), 0)).apply {
        isOpaque = false
        add(count, BorderLayout.WEST)
        add(clear)
    }
    private val headerActions = actions(preview, all)
    private val prompt = label("", NoteColors.ink, bold = true)
    private val choices = ConfirmationButtons(clear.preferredSize)
    private val escape = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0)
    private var reviewed: Notebook? = null
    private var triggerHeight = 0
    private val header = JPanel(BorderLayout()).apply {
        border = JBUI.Borders.empty(3, 12, 3, 6)
        add(context, BorderLayout.WEST)
        add(headerActions, BorderLayout.EAST)
    }

    init {
        add(header, BorderLayout.NORTH)
        tree.isRootVisible = false
        tree.showsRootHandles = true
        tree.selectionModel.selectionMode = TreeSelectionModel.DISCONTIGUOUS_TREE_SELECTION
        tree.cellRenderer = NoteRenderer(statuses)
        ToolTipManager.sharedInstance().registerComponent(tree)
        treePane.viewport.addChangeListener { scheduleStatuses() }
        tree.rowHeight = 0
        add(treePane.apply {
            horizontalScrollBarPolicy = JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
            border = JBUI.Borders.customLine(NoteColors.edge, 1, 0, 1, 0)
            viewportBorder = JBUI.Borders.emptyRight(10)
        })
        details.add(deletion, BorderLayout.NORTH)
        deletion.layoutChanged = {
            bindConfirmationEscape()
            if (details.isVisible) resizeDetails()
        }
        details.add(originalPane)
        details.add(JPanel(BorderLayout()).apply {
            add(label("Feedback", NoteColors.muted, bold = true), BorderLayout.NORTH)
            feedback.isOpaque = false
            feedback.border = JBUI.Borders.empty()
            add(feedbackPane)
        }, BorderLayout.SOUTH)
        add(JPanel(BorderLayout(0, gap(4))).apply {
            border = JBUI.Borders.empty(6, 12, 7, 9)
            add(details)
            add(JPanel(BorderLayout()).apply {
                add(summary)
                add(copy, BorderLayout.EAST)
            }, BorderLayout.SOUTH)
        }, BorderLayout.SOUTH)

        tree.addTreeSelectionListener {
            if (!reloading) {
                deletion.cancel()
                updateDetails()
            }
        }
        val mouse = object : MouseAdapter() {
            private fun noteAt(e: MouseEvent): TreePath? {
                val path = tree.getClosestPathForLocation(e.x, e.y) ?: return null
                val bounds = tree.getPathBounds(path) ?: return null
                return path.takeIf { e.y in bounds.y until bounds.y + bounds.height && it.note() != null }
            }

            override fun mouseMoved(e: MouseEvent) {
                tree.cursor = if (noteAt(e) != null) Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) else Cursor.getDefaultCursor()
            }

            override fun mouseClicked(e: MouseEvent) {
                if (!SwingUtilities.isLeftMouseButton(e) || e.clickCount != 1 || e.modifiersEx != 0) return
                val path = noteAt(e) ?: return
                tree.selectionPath = path
                navigate()
            }
        }
        tree.addMouseListener(mouse)
        tree.addMouseMotionListener(mouse)
        tree.registerKeyboardAction({ navigate() }, KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), JComponent.WHEN_FOCUSED)
        preview.addActionListener { notes.showPreview(preview) }
        clear.addActionListener { requestClear() }
        choices.cancel.addActionListener { cancelClear(restoreFocus = true) }
        choices.confirm.addActionListener {
            val snapshot = reviewed ?: return@addActionListener
            if (!choices.isShowing) return@addActionListener
            cancelClear()
            notes.clearAll(snapshot)
            tree.requestFocusInWindow()
        }
        copyOne.addActionListener {
            val note = selected().singleOrNull() ?: return@addActionListener
            copyNotes(notes, listOf(note))
            copyOne.copied()
        }
        copy.addActionListener { copyNotes(notes, selected())?.let { summary.text = it } }
        edit.addActionListener {
            val note = selected().singleOrNull() ?: return@addActionListener
            showNotePopup(null, edit, note) { notes.edit(note.id, it) }
        }
        delete.addActionListener {
            val note = selected().singleOrNull() ?: return@addActionListener
            val group = groups[note.path]?.userObject as? NoteGroup ?: return@addActionListener
            cancelClear()
            deletion.request(note, notes.state.notes, group.shortPath)
        }
        addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) {
                fitHeader()
                if (details.isVisible) resizeDetails()
                tree.treeDidChange()
            }
        })
        notes.onChange = ::reload
        notes.onInspect = { id ->
            deletion.cancel()
            val path = entries[id]?.let { TreePath(it.path) }
            tree.selectionPath = path
            if (path != null) tree.scrollPathToVisible(path)
        }
        addHierarchyListener { event ->
            if (event.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L) {
                if (isShowing) {
                    statuses.clear()
                    updateDetails()
                    scheduleStatuses()
                } else {
                    cancelClear()
                    deletion.cancel()
                    statusTimer.stop()
                }
            }
        }
        notes.onPositionChange = { path ->
            if (isShowing) {
                if (path == null) statuses.clear() else dirtyPaths.add(path)
                scheduleStatuses()
            }
        }
        reload(null)
    }

    private fun bindConfirmationEscape() {
        if (reviewed == null && !deletion.isPending) unregisterKeyboardAction(escape)
        else registerKeyboardAction({
            if (!deletion.cancel(restoreFocus = true)) cancelClear(restoreFocus = true)
        }, escape, JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
    }

    private fun copyOnly() {
        if (all.isShowing && all.isEnabled) notes.copyAll(header)?.let { summary.text = it }
    }

    private fun copyAndClear() {
        if (!all.isShowing || !all.isEnabled) return
        val snapshot = notes.state
        deletion.cancel()
        summary.text = if (snapshot.notes === displayed && notes.copyAndClear(snapshot))
            "Copied and cleared ${noteCount(snapshot.notes.size)}" else COPY_FAILED
    }

    private fun requestClear() {
        val snapshot = notes.state
        if (!isShowing || reviewed != null) return
        if (snapshot.notes !== displayed) return reload(null)
        if (snapshot.notes.isEmpty()) return
        deletion.cancel()
        updateSummary()
        reviewed = snapshot
        triggerHeight = header.height - header.insets.top - header.insets.bottom
        bindConfirmationEscape()
        choices.prepareClear(count.text)
        prompt.toolTipText = "${choices.confirm.toolTipText}?"
        header.removeAll()
        header.add(prompt, BorderLayout.CENTER)
        fitHeader()
        header.revalidate()
        header.repaint()
        choices.cancel.requestFocusInWindow()
    }

    private fun cancelClear(restoreFocus: Boolean = false) {
        if (reviewed == null) return
        reviewed = null
        bindConfirmationEscape()
        header.removeAll()
        header.add(context, BorderLayout.WEST)
        header.add(headerActions, BorderLayout.EAST)
        fitHeader()
        header.revalidate()
        header.repaint()
        if (restoreFocus) clear.requestFocusInWindow()
    }

    private fun fitHeader() {
        val available = width - header.insets.left - header.insets.right
        if (available <= 0) return
        if (reviewed != null) {
            choices.fitWidth(available)
            prompt.preferredSize = null
            prompt.text = prompt.toolTipText
            val room = available - choices.preferredSize.width - gap(8)
            if (room < prompt.preferredSize.width) prompt.text = "Clear ${count.text}?"
            if (available < prompt.preferredSize.width) prompt.text = count.text
            val stacked = room < prompt.preferredSize.width
            // In two rows the previous trigger must end above the whole confirmation row.
            if (stacked) prompt.preferredSize = Dimension(available, maxOf(triggerHeight, prompt.preferredSize.height))
            val side = if (stacked) BorderLayout.SOUTH else BorderLayout.EAST
            if ((header.layout as BorderLayout).getConstraints(choices) != side) {
                header.remove(choices)
                header.add(choices, side)
                header.revalidate()
            }
            return
        }
        if (displayed.isNullOrEmpty()) {
            val hint = "Right-click code, a file or a directory to add a note"
            tree.emptyText.text = if (tree.getFontMetrics(tree.font).stringWidth(hint) <= available) hint else "No notes yet"
        }
        clear.text = "Clear All"
        preview.text = "Preview"
        all.preferredSize = null
        all.text = COPY_AND_CLEAR
        all.icon = null
        val withCount = available - count.preferredSize.width - gap(13)
        fun actionsWidth() = headerActions.preferredSize.width + clear.preferredSize.width
        if (actionsWidth() > withCount) clear.text = ""
        if (actionsWidth() > withCount) preview.text = ""
        if (actionsWidth() > available) {
            all.text = ""
            all.icon = if (all.isEnabled) IconLoader.getDarkIcon(Tool.COPY.icon, true) else Tool.COPY.icon
            all.preferredSize = Dimension(gap(76), all.preferredSize.height)
        }
        val stacked = actionsWidth() > available
        val side = if (stacked) BorderLayout.NORTH else BorderLayout.WEST
        if ((header.layout as BorderLayout).getConstraints(context) != side) {
            header.remove(context)
            header.add(context, side)
            header.revalidate()
        }
        count.isVisible = stacked || actionsWidth() <= withCount
    }

    private fun TreePath.note() = (lastPathComponent as DefaultMutableTreeNode).userObject as? Note

    private fun selected(): List<Note> {
        if (tree.selectionCount == 1) return listOfNotNull(tree.selectionPath?.note())
        val ids = tree.selectionPaths?.mapNotNull { it.note()?.id }?.toSet() ?: return emptyList()
        return notes.state.notes.filter { it.id in ids }
    }

    private fun reload(id: Int?) {
        cancelClear()
        val items = notes.state.notes
        if (items === displayed) {
            statuses.clear()
            scheduleStatuses()
            return
        }
        deletion.cancel()
        val previous = displayed
        displayed = items
        val edited = id?.let(entries::get)
        if (edited != null && previous != null && previous.size == items.size &&
            previous.indices.all { previous[it] === items[it] || previous[it].id == id && items[it].id == id }) {
            val note = items.first { it.id == id }
            edited.userObject = note
            (tree.model as DefaultTreeModel).nodeChanged(edited)
            tree.selectionPath = TreePath(edited.path)
            updateDetails()
            return
        }
        val collapsed = groups.filterValues { !tree.isExpanded(TreePath(it.path)) }.keys
        val top = tree.visibleRect.y
        val topPath = tree.getClosestPathForLocation(0, top)
        val topItem = (topPath?.lastPathComponent as? DefaultMutableTreeNode)?.userObject
        val inset = top - (topPath?.let(tree::getPathBounds)?.y ?: top)
        val selectedIds = if (id != null) listOf(id) else selected().map { it.id }
        val grouped = items.groupBy { it.path }
        val labels = shortestPathLabels(grouped.keys)
        reloading = true
        try {
            entries.clear()
            groups.clear()
            statuses.clear()
            root.removeAllChildren()
            for ((path, group) in grouped) {
                val groupNode = DefaultMutableTreeNode(NoteGroup(path, labels.getValue(path), group.any { it.target == NoteTarget.DIRECTORY }))
                groups[path] = groupNode
                root.add(groupNode)
                for (note in group) {
                    val entry = DefaultMutableTreeNode(note)
                    entries[note.id] = entry
                    groupNode.add(entry)
                }
            }
            (tree.model as DefaultTreeModel).reload()
            for ((path, node) in groups) {
                if (path !in collapsed) tree.expandPath(TreePath(node.path))
            }
            tree.selectionPaths = selectedIds.mapNotNull { entries[it]?.let { node -> TreePath(node.path) } }.toTypedArray()
            if (id != null) tree.selectionPath?.let(tree::scrollPathToVisible)
            else {
                val anchor = when (topItem) {
                    is Note -> entries[topItem.id]
                    is NoteGroup -> groups[topItem.path]
                    else -> null
                }
                val y = anchor?.let { tree.getPathBounds(TreePath(it.path))?.y?.plus(inset) } ?: top
                treePane.viewport.viewPosition = Point(0, y.coerceAtLeast(0))
            }
        } finally {
            reloading = false
        }
        scheduleStatuses()
        val size = notes.state.notes.size
        count.text = noteCount(size)
        clear.isEnabled = size > 0
        // JBOptionButton gives its primary half the Swing action directly.
        all.action.isEnabled = size > 0
        preview.isEnabled = size > 0
        fitHeader()
        updateDetails()
    }

    private fun navigate() {
        selected().singleOrNull()?.let { note ->
            notes.navigate(note) {
                statuses.remove(note.id)
                updateSummary()
                scheduleStatuses()
            }
        }
    }

    private fun updateDetails() {
        val selection = selected()
        val note = selection.singleOrNull()
        copyOne.resetIcon()
        copy.isVisible = selection.size > 1
        if (copy.isVisible) copy.text = "Copy (${selection.size})"
        details.isVisible = note != null
        originalPane.isVisible = note?.isSelection == true
        if (note != null && isShowing) {
            fileLabel.icon = NumberIcon(note.number, 20)
            fileLabel.toolTipText = note.description
            fileLabel.accessibleContext.accessibleName = note.path
            locationLabel.text = if (note.isSelection) "${note.reference}  ·  ${note.language}" else note.reference
            locationLabel.toolTipText = note.description
            if (note.isSelection && (detailNote?.id != note.id || detailNote?.code != note.code)) {
                original.text = note.code
                original.caretPosition = 0
            }
            if (detailNote?.id != note.id || detailNote?.comment != note.comment) {
                feedback.text = note.comment
                feedback.caretPosition = 0
            }
            detailNote = note
            resizeDetails()
        }
        updateSummary()
    }

    private fun resizeDetails() {
        val parent = details.parent ?: return
        val available = (width - parent.insets.left - parent.insets.right - gap(2)).coerceAtLeast(1)
        detailNote?.let { note ->
            val suffix = (groups[note.path]?.userObject as? NoteGroup)?.shortPath ?: note.path.substringAfterLast('/')
            val room = available - singleActions.preferredSize.width - fileLabel.icon.iconWidth - fileLabel.iconTextGap - gap(5)
            fileLabel.fitPath(note.path, room, suffix)
        }
        val originalMetrics = original.getFontMetrics(original.font)
        val feedbackLine = feedback.getFontMetrics(feedback.font).height
        // Padding belongs outside the scrolling area. Otherwise the next row peeks through.
        val feedbackInsets = feedbackPane.viewportBorder.getBorderInsets(feedbackPane).let { it.top + it.bottom }
        val originalInsets = originalPane.viewportBorder.getBorderInsets(originalPane).let { it.top + it.bottom }
        // Reserve the majority of the window for the list. Share the remaining space
        // between the snapshot and feedback, with at least one complete line of each.
        val bodyBudget = height * 2 / 5 - deletion.preferredSize.height - feedbackLine - gap(16)
        val minOriginal = if (originalPane.isVisible) originalMetrics.height + originalInsets else 0
        val feedbackRows = ((bodyBudget - minOriginal - feedbackInsets) / feedbackLine).coerceAtLeast(1)
        val feedbackHeight = feedback.measuredHeight(available, feedbackRows) + feedbackInsets
        feedbackPane.preferredSize = Dimension(1, feedbackHeight)
        if (!originalPane.isVisible) return
        val wrap = available >= originalMetrics.charWidth('m') * 24 + original.insets.left + original.insets.right
        original.lineWrap = wrap
        originalPane.horizontalScrollBarPolicy = if (wrap) JScrollPane.HORIZONTAL_SCROLLBAR_NEVER
            else JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED
        val barHeight = if (!wrap && original.preferredSize.width > available)
            originalPane.horizontalScrollBar.preferredSize.height else 0
        val rows = ((bodyBudget - feedbackHeight - originalInsets - barHeight) / originalMetrics.height).coerceIn(1, 10)
        originalPane.preferredSize = Dimension(1, original.measuredHeight(available, rows) + originalInsets + barHeight)
    }

    private fun scheduleStatuses() {
        if (isShowing && !statusTimer.isRunning) statusTimer.start()
    }

    private fun refreshVisibleStatuses() {
        if (!isShowing) return
        val visible = tree.visibleRect
        val first = tree.getClosestRowForLocation(0, visible.y)
        val last = tree.getClosestRowForLocation(0, visible.y + visible.height)
        val visibleNotes = (first..last).mapNotNull { tree.getPathForRow(it)?.note() }
        val selected = tree.selectionPath?.note()?.takeIf { tree.selectionCount == 1 }
        val needed = if (selected == null) visibleNotes else visibleNotes + selected
        // Render from the cache. Resolve only visible rows (and the selected detail)
        // when scrolling or after coalescing changes to the underlying documents.
        val previousStatus = selected?.let { statuses[it.id] }
        statuses.keys.retainAll(needed.mapTo(mutableSetOf()) { it.id })
        for (note in needed.distinctBy { it.id }) {
            if (note.id !in statuses || note.path in dirtyPaths) statuses[note.id] = notes.status(note)
        }
        dirtyPaths.clear()
        tree.repaint()
        if (selected != null && statuses[selected.id] != previousStatus) updateSummary()
    }

    private fun updateSummary() {
        val selection = selected()
        val note = selection.singleOrNull()
        val status = note?.let { statuses.getOrPut(it.id) { notes.status(it) } }.orEmpty()
        detailStatus.foreground = if (status.isEmpty()) NoteColors.muted else NoteColors.warning
        detailStatus.text = status.ifEmpty { note?.revision?.take(8).orEmpty() }
        detailStatus.toolTipText = note?.revision?.let { "Open the matching diff to locate $it" } ?: status
        detailStatus.isVisible = detailStatus.text.isNotEmpty()
        summary.text = if (selection.size > 1) "${selection.size} selected" else ""
    }

    override fun dispose() {
        statusTimer.stop()
        ToolTipManager.sharedInstance().unregisterComponent(tree)
        notes.onChange = null
        notes.onInspect = null
        notes.onPositionChange = null
    }
}

private data class NoteGroup(val path: String, val shortPath: String, val directory: Boolean)

private class NoteRenderer(private val statuses: Map<Int, String>) : TreeCellRenderer {
    private val pathLabel = label("", bold = true).apply {
        border = JBUI.Borders.empty(7, 2, 5, 0)
        iconTextGap = gap(6)
    }
    private val badge = JBLabel()
    private val reference = label("", NoteColors.link, bold = true)
    private val pending = label("●", NoteColors.warning)
    private val snippet = label("", NoteColors.muted)
    private val comment = label("")
    private val entry = JPanel(BorderLayout(gap(8), 0)).apply {
        isOpaque = false
        border = JBUI.Borders.empty(6, 2, 6, 14)
        add(badge, BorderLayout.WEST)
        add(JPanel(BorderLayout(0, gap(3))).apply {
            isOpaque = false
            add(JPanel(BorderLayout(gap(8), 0)).apply {
                isOpaque = false
                add(reference, BorderLayout.WEST)
                add(snippet)
                add(pending, BorderLayout.EAST)
            }, BorderLayout.NORTH)
            add(comment)
        })
    }

    override fun getTreeCellRendererComponent(tree: JTree, value: Any, selected: Boolean, expanded: Boolean,
                                             leaf: Boolean, row: Int, hasFocus: Boolean): Component {
        val item = (value as DefaultMutableTreeNode).userObject
        if (item is NoteGroup) {
            pathLabel.fitPath(item.path, tree.visibleRect.width - gap(62), item.shortPath)
            pathLabel.toolTipText = item.path
            pathLabel.icon = if (item.directory) AllIcons.Nodes.Folder
                else FileTypeManager.getInstance().getFileTypeByFileName(item.path.substringAfterLast('/')).icon
            return pathLabel
        }
        if (item !is Note) return pathLabel
        badge.icon = NumberIcon(item.number, 20)
        val status = statuses[item.id].orEmpty()
        val unchecked = status == "Not checked"
        pending.isVisible = unchecked
        reference.text = item.reference
        reference.foreground = if (status.isEmpty() || unchecked) NoteColors.link else NoteColors.warning
        snippet.isVisible = item.isSelection || status.isNotEmpty()
        snippet.text = if (unchecked) item.excerpt else listOf(status, item.excerpt).filter(String::isNotEmpty).joinToString(" · ")
        entry.toolTipText = listOf(item.description, status).filter(String::isNotEmpty).joinToString(" · ")
        val start = item.comment.take(120).trimStart()
        val line = start.substringBefore('\n')
        comment.text = if (line.length < start.length || item.comment.length > 120) "$line…" else line
        entry.preferredSize = null
        val width = (tree.visibleRect.width - gap(60)).coerceAtLeast(gap(84))
        entry.preferredSize = Dimension(width, entry.preferredSize.height)
        entry.accessibleContext.accessibleName = "Note #${item.number}, ${entry.toolTipText}, ${item.comment}"
        return entry
    }
}
