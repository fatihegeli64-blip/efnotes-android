package com.xnotes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A held cover's menu stands on the side with the room, never over the cover while either side has it, never off the window. */
class LibraryHoldTest {
    private fun at(left: Float, right: Float, window: Float = 711f) = holdMenuX(left, right, 264f, 22f, 12f, window)

    @Test
    fun aCoverOnTheLeftHasItsMenuOnItsRight() {
        assertEquals(236f, at(30f, 214f), 0f)
    }

    @Test
    fun aCoverOnTheRightHasItsMenuOnItsLeft() {
        assertEquals(487f - 22f - 264f, at(487f, 671f), 0f)
    }

    @Test
    fun withNoRoomOnEitherSideItStaysInTheWindowOverTheFarHalf() {
        // A phone's two columns: neither side of either cover has 264 to give.
        assertEquals(380f - 12f - 264f, at(20f, 180f, 380f), 0f)
        assertEquals(12f, at(200f, 360f, 380f), 0f)
    }

    @Test
    fun itNeverLeavesTheWindow() {
        for (window in 300..1200 step 50) for (left in 0..window - 100 step 20) {
            val x = at(left.toFloat(), left + 100f, window.toFloat())
            assertTrue("$window $left", x >= 12f && x + 264f <= window - 12f)
        }
    }
}
