package com.liuzhihang.agentnotes

import java.awt.Color
import java.awt.Font
import java.awt.Rectangle
import java.awt.image.BufferedImage
import javax.swing.JLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NumberIconTest {
    @Test fun digitsStayCenteredAcrossFontAndScaleChanges() {
        val component = JLabel()
        for (id in listOf(1, 2, 11, 13, 100)) {
            val icon = NumberIcon(id, 20)
            for ((face, scale) in listOf(Font.SANS_SERIF to 2, Font.MONOSPACED to 1, Font.DIALOG to 4)) {
                val w = icon.iconWidth * scale
                val h = icon.iconHeight * scale
                val image = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
                val g = image.createGraphics()
                try {
                    g.scale(scale.toDouble(), scale.toDouble())
                    g.font = Font(face, Font.PLAIN, 12)
                    icon.paintIcon(component, g, 0, 0)
                } finally {
                    g.dispose()
                }
                val digits = Rectangle(-1, -1)
                for (x in 0 until w) for (y in 0 until h) {
                    val pixel = Color(image.getRGB(x, y), true)
                    if (pixel.alpha == 255 && distance(pixel, NoteColors.onAccent) < distance(pixel, NoteColors.accent)) {
                        digits.add(Rectangle(x, y, 1, 1))
                    }
                }
                assertFalse("Missing #$id in $face", digits.isEmpty)
                assertEquals("#$id x in $face", w / 2.0, digits.centerX, 1.0)
                assertEquals("#$id y in $face", h / 2.0, digits.centerY, 1.0)
            }
        }
    }

    private fun distance(a: Color, b: Color) =
        kotlin.math.abs(a.red - b.red) + kotlin.math.abs(a.green - b.green) + kotlin.math.abs(a.blue - b.blue)
}
