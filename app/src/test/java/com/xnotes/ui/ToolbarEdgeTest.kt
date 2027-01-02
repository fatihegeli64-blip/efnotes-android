package com.xnotes.ui

import androidx.compose.ui.unit.dp
import com.xnotes.settings.ToolbarPosition
import com.xnotes.settings.ToolbarSize
import com.xnotes.ui.icons.XnotesIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class ToolbarEdgeTest {
    /** Where a pen drawn tip up points once turned, x to the right and y down. */
    private fun tip(edge: ToolbarPosition): Pair<Int, Int> {
        val turn = Math.toRadians(penTurn(edge).toDouble())
        return sin(turn).roundToInt() to -cos(turn).roundToInt()
    }

    @Test
    fun pensPointAtThePageFromEveryEdge() {
        assertEquals("from the top, down", 0 to 1, tip(ToolbarPosition.TOP))
        assertEquals("from the bottom, up", 0 to -1, tip(ToolbarPosition.BOTTOM))
        assertEquals("from the left, right", 1 to 0, tip(ToolbarPosition.LEFT))
        assertEquals("from the right, left", -1 to 0, tip(ToolbarPosition.RIGHT))
    }

    @Test
    fun aBarFoldsTowardItsOwnEdgeAndUnfoldsAwayFromIt() {
        assertSame(XnotesIcons.chevronUp, chevronTo(ToolbarPosition.TOP))
        assertSame(XnotesIcons.chevronDown, chevronTo(ToolbarPosition.BOTTOM))
        assertSame(XnotesIcons.chevronLeft, chevronTo(ToolbarPosition.LEFT))
        assertSame(XnotesIcons.chevronRight, chevronTo(ToolbarPosition.RIGHT))
        for (edge in ToolbarPosition.entries) assertEquals(edge, edge.opposite.opposite)
        assertSame(XnotesIcons.chevronRight, chevronTo(ToolbarPosition.LEFT.opposite))
    }

    /** The pages are kept clear of a bar by its size alone, so a rail has to be as thick as a bar is. */
    @Test
    fun aBarIsAsThickOnEveryEdge() {
        for (size in ToolbarSize.entries) {
            val bar = barMetrics(size)
            for (edge in ToolbarPosition.entries) assertEquals(bar.thickness, bar.copy(edge = edge).thickness)
        }
    }

    /** A pen's back end never shows, and its tip never leaves the bar: the armed one only comes further out on it. */
    @Test
    fun aPenReachesPastBothSidesItShould() {
        for (size in ToolbarSize.entries) {
            val bar = barMetrics(size)
            // Pressed, a pen comes 3 dp further still.
            assertTrue("the armed tip stays on the bar", bar.penBack(true) > 3.dp)
            assertTrue("and stands well out from the rest", bar.penBack(false) - bar.penBack(true) >= 10.dp)
            for (armed in listOf(true, false)) assertTrue("$size $armed", bar.pen - (bar.thickness - bar.penBack(armed)) > 3.dp)
        }
    }
}
