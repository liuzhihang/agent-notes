package com.liuzhihang.agentnotes

import com.intellij.diff.util.Side
import com.intellij.util.xmlb.XmlSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WorkspaceTest {
    @Test fun visibleNumbersCloseGapsWithoutChangingStoredIdsOrSubsetNumbers() {
        val old = Notebook(24, listOf(12, 14, 15, 21).map { Note(it, "p.kt", comment = "item $it") })
        val book = old.numbered()
        val xml = XmlSerializer.serialize(book)
        val loaded = XmlSerializer.deserialize(xml, Notebook::class.java)
        assertEquals(old, loaded)
        assertEquals(listOf(1, 2, 3, 4), loaded.numbered().notes.map { it.number })
        val reduced = book.without(14, book.notes)!!
        assertEquals(24, reduced.nextId)
        assertEquals(listOf(12, 15, 21), reduced.notes.map { it.id })
        assertEquals(listOf(1, 2, 3), reduced.notes.map { it.number })
        val subset = markdown(reduced.notes.takeLast(2), includeCode = false)
        assertEquals(listOf("### #2 `p.kt:L1`", "### #3 `p.kt:L1`"), subset.lines().filter { it.startsWith("###") })
        assertEquals(1, Note(id = book.nextId).atPosition(0).number)
    }

    @Test fun includeCodeIsLocalAndDefaultsToTrueForOldProjects() {
        val original = Notebook(3, listOf(Note(2, "a.kt")))
        val disabled = original.copy(includeCode = false)
        val xml = XmlSerializer.serialize(disabled)
        assertEquals(disabled, XmlSerializer.deserialize(xml, Notebook::class.java))
        xml.getChildren("option").single { it.getAttributeValue("name") == "includeCode" }.detach()
        assertEquals(original, XmlSerializer.deserialize(xml, Notebook::class.java))
        assertEquals(true, Notebook().includeCode)
    }

    @Test fun workspaceStateSurvivesSerialization() {
        val note = Note(2, "src/文件.kt", 6, 2, 3, "  val x = \"<>&\"\n\t// 示例\n", "请复核\n下一行")
        val original = Notebook(5, listOf(note, note.copy(id = 3, diffSide = Side.RIGHT),
            note.copy(id = 4, repeatedIn = -724, diffSide = Side.LEFT, revision = "524d47e", revisionDigest = "digest")))
        val xml = XmlSerializer.serialize(original)
        assertEquals(original, XmlSerializer.deserialize(xml, Notebook::class.java))
    }

    @Test fun localGuardsSurviveRestartWithoutStoringOrExportingNeighbouringSource() {
        val source = "privateContext()\nselected\notherContext()"
        val old = Note(1, "a.kt", source.indexOf("selected"), 2, 2, "selected", "  check\n")
        val current = old.withRestoreGuard(source)
        val xml = XmlSerializer.serialize(current)
        val loaded = XmlSerializer.deserialize(xml, Note::class.java)
        assertEquals(current, loaded)
        assertEquals(old.start + 1, loaded.restoreStart("\n$source"))
        assertEquals(markdown(listOf(old)), markdown(listOf(loaded)))
        for (option in xml.getChildren("option")) {
            val value = option.getAttributeValue("value").orEmpty()
            assertFalse(value.contains("privateContext"))
            assertFalse(value.contains("otherContext"))
        }
        xml.getChildren("option").filter { it.getAttributeValue("name") in setOf("documentDigest", "contextDigest") }
            .forEach { it.detach() }
        val legacy = XmlSerializer.deserialize(xml, Note::class.java)
        assertEquals(old, legacy)
        assertEquals(old.start, legacy.restoreStart(source))
        assertEquals(null, legacy.restoreStart("\n$source"))
    }
}
