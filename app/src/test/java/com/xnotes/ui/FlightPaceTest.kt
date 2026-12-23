package com.xnotes.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a device is spared books that fly. */
class FlightPaceTest {
    private fun FlightPace.fly(frames: Int, late: Int) {
        // The first few put up the note or the library, and may take their time.
        repeat(3) { frame(200f) }
        repeat(frames) { frame(if (it < late) 60f else 16f) }
        landed()
    }

    @Test
    fun aSmoothDeviceKeepsThem() {
        val pace = FlightPace()
        repeat(20) { pace.fly(frames = 27, late = 2) }
        assertTrue(pace.keeps)
    }

    @Test
    fun oneBadFlightIsForgivenAndTwoRunningAreNot() {
        val pace = FlightPace()
        pace.fly(frames = 27, late = 9)
        assertTrue(pace.keeps)
        pace.fly(frames = 27, late = 0)
        pace.fly(frames = 27, late = 9)
        assertTrue(pace.keeps)
        pace.fly(frames = 27, late = 9)
        assertFalse(pace.keeps)
    }

    @Test
    fun aFlightCutShortTellsNothing() {
        val pace = FlightPace()
        repeat(5) { pace.fly(frames = 4, late = 4) }
        assertTrue(pace.keeps)
    }
}
