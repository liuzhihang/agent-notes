package com.liuzhihang.agentnotes

import java.awt.HeadlessException
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.IOException

// A copy-history entry alone does not prove the system clipboard accepted this write.
// Keep clipboard access outside the state update, which may retry its lambda.
internal fun Notebook.copyBeforeClear(
    text: String, current: () -> Notebook?,
    positionsMatch: () -> Boolean = { true },
    clipboard: () -> Clipboard = { Toolkit.getDefaultToolkit().systemClipboard },
): Boolean {
    if (notes.isEmpty() || text.isEmpty() || current() !== this) return false
    return try {
        val target = clipboard()
        if (!positionsMatch() || current() !== this) return false
        target.setContents(StringSelection(text), null)
        target.getData(DataFlavor.stringFlavor) == text && positionsMatch() && current() === this
    } catch (_: IllegalStateException) {
        false
    } catch (_: UnsupportedFlavorException) {
        false
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    } catch (_: HeadlessException) {
        false
    }
}
