package com.liuzhihang.agentnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SidebarTest {
    @Test fun shortestLabelsKeepOnlyTheDirectoriesNeededForEachFile() {
        val paths = listOf(
            "module/app/mobile/api/Policy.kt", "module/app/server/api/Policy.kt",
            "test/api/Policy.kt", "Policy.kt", "other/Rules.kt", "other/Rules.kt",
        )
        assertEquals(
            listOf("mobile/api/Policy.kt", "server/api/Policy.kt", "test/api/Policy.kt",
                "Policy.kt", "Rules.kt", "Rules.kt"),
            paths.map(shortestPathLabels(paths)::get),
        )
    }

    @Test fun addAndEditKeepBlankLinesAndIndentationInExportedFeedback() {
        val original = "\n    fun old()\n\tmore  \n\n"
        val edited = "\n\n    fun new()\n"
        for (value in listOf(original, edited)) {
            val saved = requireNotNull(validFeedback(value))
            assertEquals(value, saved)
            val note = Note(id = 1, path = "File.kt", target = NoteTarget.FILE, comment = saved)
            assertEquals(value, markdown(listOf(note)).substringAfter("**Feedback**\n\n"))
        }
        assertNull(validFeedback("\n\t  \n"))
    }
}
