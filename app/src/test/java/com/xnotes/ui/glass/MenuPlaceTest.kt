package com.xnotes.ui.glass

import androidx.compose.ui.geometry.Rect
import com.xnotes.settings.ToolbarPosition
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

    /** A menu 300 by 400 that points at a button, in a pane of 711 by 1138. */
    private fun pointed(edge: ToolbarPosition, at: Rect, h: Int = 400) = pointedPlace(edge, at, 300, h, dx = 12, dy = 12, paneW = 711, paneH = 1138, margin = 8, keep = 30)

    @Test
    fun aPointedMenuHangsUnderTheMiddleOfItsButton() {
        val p = pointed(ToolbarPosition.TOP, Rect(340f, 8f, 380f, 72f))
        assertEquals(listOf(210, 84, 150), listOf(p.x, p.y, p.tip))
        assertEquals(ToolbarPosition.TOP, p.edge)
    }

    @Test
    fun nearTheEdgeItStaysInsideAndItsArrowFollowsTheButton() {
        val left = pointed(ToolbarPosition.TOP, Rect(40f, 8f, 80f, 72f))
        assertEquals(listOf(8, 52), listOf(left.x, left.tip))
        val right = pointed(ToolbarPosition.TOP, Rect(680f, 8f, 708f, 72f))
        assertEquals("the arrow keeps off the round corner", listOf(711 - 8 - 300, 300 - 30), listOf(right.x, right.tip))
    }

    @Test
    fun aBarAtTheBottomOpensUpwardsAndOneAtTheSideBesideIt() {
        val up = pointed(ToolbarPosition.BOTTOM, Rect(340f, 1060f, 380f, 1124f))
        assertEquals(listOf(1060 - 12 - 400, ToolbarPosition.BOTTOM), listOf(up.y, up.edge))
        val beside = pointed(ToolbarPosition.LEFT, Rect(8f, 500f, 72f, 540f))
        assertEquals(listOf(20, 320, 200), listOf(beside.x, beside.y, beside.tip))
        val other = pointed(ToolbarPosition.RIGHT, Rect(640f, 500f, 704f, 540f))
        assertEquals(704 - 12 - 300, other.x)
    }

    @Test
    fun withNoRoomOnItsOwnSideItGoesToTheOther() {
        val p = pointed(ToolbarPosition.TOP, Rect(340f, 900f, 380f, 940f))
        assertEquals(listOf(900 - 12 - 400, ToolbarPosition.BOTTOM), listOf(p.y, p.edge))
    }
}
