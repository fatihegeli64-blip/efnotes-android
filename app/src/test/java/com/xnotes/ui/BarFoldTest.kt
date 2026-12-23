package com.xnotes.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.xnotes.settings.ToolbarPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where a floating bar's sheet is as it draws in to its arrow. */
class BarFoldTest {
    private val flat = Size(700f, 60f)
    private val tall = Size(60f, 700f)

    private fun at(position: ToolbarPosition, k: Float, lift: Float = 0f) =
        foldedRect(if (position.vertical) tall else flat, position, k, long = 68f, short = 36f, inset = 2f, lift = lift)

    @Test
    fun unfoldedItIsTheWholeBar() {
        for (p in ToolbarPosition.entries) {
            val size = if (p.vertical) tall else flat
            assertEquals(Rect(0f, 0f, size.width, size.height), at(p, 0f))
        }
    }

    @Test
    fun foldedItIsThePillInTheMiddleOfItsEdge() {
        assertEquals(Rect(316f, 2f, 384f, 38f), at(ToolbarPosition.TOP, 1f))
        assertEquals(Rect(316f, 22f, 384f, 58f), at(ToolbarPosition.BOTTOM, 1f))
        assertEquals(Rect(2f, 316f, 38f, 384f), at(ToolbarPosition.LEFT, 1f))
        assertEquals(Rect(22f, 316f, 58f, 384f), at(ToolbarPosition.RIGHT, 1f))
    }

    @Test
    fun overAStripAlongTheBottomItEndsHigher() {
        assertEquals(Rect(316f, -8f, 384f, 28f), at(ToolbarPosition.BOTTOM, 1f, lift = 30f))
    }

    @Test
    fun itOnlyEverDrawsIn() {
        for (p in ToolbarPosition.entries) {
            var last = at(p, 0f)
            for (i in 1..20) {
                val r = at(p, i / 20f)
                assertTrue(r.width <= last.width && r.height <= last.height)
                last = r
            }
        }
    }
}
