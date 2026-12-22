package com.xnotes.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The spine's shade: deepest at the binding, gone before a planner's writing starts. */
class SpineShadeTest {
    @Test fun theShadeIsDeepestAtTheSpineAndGoneAtItsReach() {
        val depths = (0..100).map { SpineShade.depth(it / 100.0) }
        assertEquals(0.09, depths.first(), 1e-9) // a quarter of the light was a dark band down the book
        // No thin line at the fold itself: right by it the shade is still nearly as deep.
        assertTrue(depths[2] > depths[0] * 0.93)
        assertEquals(0.0, depths.last(), 1e-6)
        depths.zipWithNext { a, b -> assertTrue("$a then $b", b < a) }
        // Where a planner's writing starts, a tenth of the page out, paper is as good as white.
        assertTrue(SpineShade.depth(0.10 / SpineShade.REACH) < 0.025)
    }

    @Test fun theGradientRunsFromTheSpineOutInBlack() {
        assertEquals(0f, SpineShade.STOPS.first(), 0f)
        assertEquals(1f, SpineShade.STOPS.last(), 0f)
        SpineShade.STOPS.toList().zipWithNext { a, b -> assertTrue(a < b) }
        for (dark in listOf(false, true)) {
            val c = SpineShade.colors(dark)
            assertEquals(SpineShade.STOPS.size, c.size)
            c.forEach { assertEquals(0, it and 0xFFFFFF) }
            c.map { it ushr 24 }.zipWithNext { a, b -> assertTrue(b <= a) }
            assertEquals(0, c.last() ushr 24)
        }
        assertTrue(SpineShade.colors(true)[0] ushr 24 > SpineShade.colors(false)[0] ushr 24)
    }

    @Test fun onlyPagesOfAnOpenSpreadMeetTheSpine() {
        assertEquals(1, SpineShade.edge(4..5, 4))
        assertEquals(-1, SpineShade.edge(4..5, 5))
        assertEquals(0, SpineShade.edge(0..0, 0))
        assertEquals(0, SpineShade.edge(4..5, 6))
    }
}
