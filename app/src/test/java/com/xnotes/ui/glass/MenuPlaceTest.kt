package com.xnotes.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Test

class MenuPlaceTest {
    private fun x(left: Int, right: Int, dx: Int, width: Int = 280, rtl: Boolean = false) = menuX(left, right, width, dx, pane = 711, edge = 8, rtl = rtl)

    @Test
    fun aRailsMenuOpensBesideIt() {
        // A rail 62 wide, 8 in from the edge, whose buttons are 56 wide and whose menus are moved 66.
        assertEquals("right of a rail on the left", 77, x(11, 67, 66))
        val onTheRight = x(644, 700, 66)
        assertEquals("left of a rail on the right", 700 - 66 - 280, onTheRight)
        assertEquals("clear of that rail", true, onTheRight + 280 <= 711 - 8 - 62)
    }

    @Test
    fun aMenuUnderItsAnchorIsOnlyPushedBackInside() {
        assertEquals(100, x(100, 142, 0))
        assertEquals("against the right edge", 711 - 8 - 280, x(600, 642, 0))
        assertEquals("a small nudge is not a side", 711 - 8 - 280, x(600, 642, 6))
        assertEquals("against the left edge", 8, x(0, 42, 0))
    }

    @Test
    fun rightToLeftIsTheMirrorOfLeftToRight() {
        for ((l, r, dx) in listOf(Triple(11, 67, 66), Triple(644, 700, 66), Triple(100, 142, 0), Triple(600, 642, 6)))
            assertEquals(711 - x(711 - r, 711 - l, dx) - 280, x(l, r, dx, rtl = true))
    }

    @Test
    fun aMenuWiderThanThePaneStartsAtItsEdge() = assertEquals(8, x(300, 342, 66, width = 900))
}
