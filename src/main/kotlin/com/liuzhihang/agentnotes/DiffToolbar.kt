package com.liuzhihang.agentnotes

import com.intellij.openapi.Disposable
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.event.SelectionEvent
import com.intellij.openapi.editor.event.SelectionListener
import com.intellij.openapi.editor.toolbar.floating.FloatingToolbar
import com.intellij.openapi.util.Disposer
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.HierarchyBoundsAdapter
import java.awt.event.HierarchyEvent
import java.awt.event.HierarchyListener
import javax.swing.JLayeredPane
import javax.swing.JPanel
import javax.swing.SwingUtilities

// IDEA excludes Diff editors from editorFloatingToolbarProvider. Use the same native toolbar
// and action group, positioned in the active editor's viewport without changing Diff layout.
internal fun installDiffToolbar(editor: Editor, siblings: Set<Editor>, parent: Disposable) {
    val owner = editor.contentComponent
    val provider = NotesToolbarProvider()
    val bar = FloatingToolbar(owner, provider.actionGroup, parent).apply {
        backgroundAlpha = provider.backgroundAlpha
        showingTime = provider.showingTime
        retentionTime = provider.retentionTime
        hidingTime = provider.hidingTime
    }
    val overlay = object : JPanel(null) {
        override fun doLayout() {
            val size = bar.preferredSize
            val x = (width - size.width - gap(8)).coerceAtLeast(0)
            bar.setBounds(x, gap(8), size.width, size.height)
        }

        override fun contains(x: Int, y: Int) = bar.isVisible && bar.bounds.contains(x, y)
    }.apply {
        isOpaque = false
        add(bar)
    }
    fun place() {
        val layer = if (owner.isShowing) owner.rootPane?.layeredPane else null
        if (overlay.parent != layer) {
            overlay.parent?.remove(overlay)
            layer?.add(overlay, JLayeredPane.PALETTE_LAYER, 0)
        }
        if (layer == null || editor.isDisposed) return
        val viewport = owner.visibleRect
        val area = SwingUtilities.convertRectangle(owner, viewport, layer)
        val h = minOf(area.height, gap(64))
        val selection = editor.selectionModel
        val selected = editor.hasNoteSelection()
        val lowSelection = selected &&
            editor.offsetToXY(selection.selectionEnd - 1).y + editor.lineHeight > viewport.y + viewport.height - h
        val highSelection = selected && editor.offsetToXY(selection.selectionStart).y < viewport.y + h
        val bottom = !lowSelection && (area.width < gap(380) || highSelection)
        val y = if (bottom) area.y + area.height - h else area.y
        if (overlay.x == area.x && overlay.y == y && overlay.width == area.width && overlay.height == h) return
        overlay.setBounds(area.x, y, area.width, h)
        overlay.doLayout()
        overlay.repaint()
    }
    val bounds = object : HierarchyBoundsAdapter() {
        override fun ancestorMoved(e: HierarchyEvent) = place()
        override fun ancestorResized(e: HierarchyEvent) = place()
    }
    var disposed = false
    val showing = HierarchyListener {
        if (it.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L) {
            SwingUtilities.invokeLater { if (!disposed) place() }
        }
    }
    val resize = object : ComponentAdapter() {
        override fun componentResized(e: ComponentEvent) = place()
    }
    owner.addComponentListener(resize)
    owner.addHierarchyBoundsListener(bounds)
    owner.addHierarchyListener(showing)
    editor.selectionModel.addSelectionListener(object : SelectionListener {
        override fun selectionChanged(e: SelectionEvent) {
            if (e.oldRange.isEmpty || e.newRange.isEmpty) place()
        }
    }, parent)
    provider.bind(editor, bar, parent, siblings)
    place()
    Disposer.register(parent, Disposable {
        disposed = true
        owner.removeComponentListener(resize)
        owner.removeHierarchyListener(showing)
        owner.removeHierarchyBoundsListener(bounds)
        overlay.parent?.remove(overlay)
    })
}
