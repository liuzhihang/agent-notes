package com.liuzhihang.agentnotes

import java.awt.Dimension
import java.awt.Rectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerTest {
    private val preferred = Dimension(510, 432)

    @Test fun keepsFeedbackInTheScrolledViewportEvenWhenTheCaretIsOffScreen() {
        assertEquals(8010, popupTop(28, -167, 8010, 8460))
        assertEquals(460, popupTop(8040, 7810, 10, 460))
        assertEquals(120, popupTop(120, -70, 10, 460))
        assertEquals(306, popupTop(500, 306, 10, 460))
        assertEquals(460, popupTop(750, -99, 10, 460))
        assertEquals(0, popupTop(28, -167, 10, 0))
    }

    @Test fun attachesToTheButtonWithTheSameRightEdge() {
        val window = Dimension(960, 720)
        assertEquals(Rectangle(420, 20, 510, 432), drawerBounds(window, Rectangle(700, 20, 230, 44), preferred, 6))
        assertEquals(Rectangle(420, 262, 510, 432), drawerBounds(window, Rectangle(700, 650, 230, 44), preferred, 6))
    }

    @Test fun staysInsideSmallWindowsAndCanBorrowWidthFromTheOtherPane() {
        for (width in listOf(220, 390, 640, 1300)) for (height in listOf(240, 310, 800)) {
            for (y in listOf(0, height / 2, height - 44)) {
                val button = Rectangle(3, y, 200, 44)
                val box = drawerBounds(Dimension(width, height), button, preferred, 6)
                assertTrue(Rectangle(0, 0, width, height).contains(box))
                assertTrue(box.contains(button))
                assertTrue(box.y == button.y || box.maxY == button.maxY)
                assertTrue(box.height > button.height + 64)
            }
        }
    }

    @Test fun windowActionAvoidsTheStripOnBothSidesOfADiff() {
        assertEquals(10, drawerActionX(510, 285, 501, 30, 10))
        assertEquals(470, drawerActionX(510, 9, 225, 30, 10))
        assertEquals(null, drawerActionX(230, 9, 221, 30, 10))
        assertEquals(20, drawerActionX(600, 80, 572, 60, 20))
    }

    @Test fun stylesNeverInterpretUserCodeOrFeedbackAsGeneratedMetadata() {
        val note = Note(5, "notes.md", code = "### #3\n```java\n**Feedback**", comment = "### #42\n```")
        for (include in listOf(false, true)) {
            val marked = mutableMapOf<Int, OutputPart>()
            val rendered = formatNotes(listOf(note, note), include, { "Not checked" }) { i, part -> marked[i] = part }
            assertEquals(markdown(listOf(note, note), include) { "Not checked" }, rendered)
            assertEquals(2, marked.values.count { it == OutputPart.HEADING })
            assertEquals(include, marked[rendered.indexOf(note.code)] == OutputPart.CODE)
            assertEquals(OutputPart.FEEDBACK, marked[rendered.lastIndexOf(note.comment)])
        }
    }

    @Test fun deletingFromPreviewUsesAnIdAndTheExactReviewedList() {
        val a = Note(4, "notes.md", code = "### #11", comment = "### #4")
        val b = a.copy(id = 11)
        val c = Note(14, "src", target = NoteTarget.DIRECTORY, comment = "Split package")
        val original = Notebook(18, listOf(a, b, c))
        val reduced = original.copy(includeCode = false).without(11, original.notes)!!
        assertEquals(Notebook(18, listOf(a, c), false).numbered(), reduced)
        assertEquals(listOf(4, 14), reduced.notes.map { it.id })
        assertEquals(listOf(1, 2), reduced.notes.map { it.number })
        assertEquals(null, reduced.without(4, original.notes))
        assertEquals(null, reduced.without(11, reduced.notes))
        assertEquals(null, original.without(4, original.notes.toList()))
        val one = reduced.without(14, reduced.notes)!!
        assertEquals(Notebook(18, emptyList(), false), one.without(4, one.notes))
        assertEquals(listOf(a, b, c), original.notes)
    }
}
