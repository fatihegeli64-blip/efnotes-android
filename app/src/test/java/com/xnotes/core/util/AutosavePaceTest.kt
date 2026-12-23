package com.xnotes.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutosavePaceTest {
    @Test fun aLoneEditWaitsForThePause() {
        assertEquals(1200L, AutosavePace().waitFrom(50_000L))
    }

    /** A stroke every 0.4 s, none leaving the 1.2 s the save waits for: it still goes out every ten seconds or so. */
    @Test fun writingWithoutAPauseIsStillSaved() {
        val pace = AutosavePace()
        val saves = mutableListOf<Long>()
        for (now in 0L..60_000L step 400L) if (pace.waitFrom(now) == 0L) { saves += now; pace.saved() }
        assertEquals(5, saves.size)
        assertTrue(saves.zipWithNext().all { (a, b) -> b - a in 10_000L..10_800L })
    }

    @Test fun aSaveStartsTheCountAgain() {
        val pace = AutosavePace()
        pace.waitFrom(0L)
        pace.saved()
        assertEquals(1200L, pace.waitFrom(10_500L))
    }
}
