package com.xnotes.gl

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A pad that has gone quiet is found out while the pen is still down, and a busy one is not. */
class PadPulseTest {

    @Test
    fun `an idle pad is trusted however long nobody asks it anything`() {
        assertFalse(PadPulse(100).stalled(1_000_000))
    }

    @Test
    fun `a pad that answers in time is trusted`() {
        val pulse = PadPulse(100)
        for (now in 1_000L..2_000L step 10) {
            pulse.asked(now)
            assertFalse(pulse.stalled(now + 100))
            pulse.answered(ok = true)
        }
        assertFalse(pulse.stalled(9_000))
    }

    @Test
    fun `a request nobody comes back from stalls it, timed from the oldest one`() {
        val pulse = PadPulse(100)
        pulse.asked(1_000)
        pulse.asked(1_090)
        assertFalse(pulse.stalled(1_100))
        assertTrue(pulse.stalled(1_101))
    }

    @Test
    fun `a pad that could not draw stays stalled until it is built again`() {
        val pulse = PadPulse(100)
        pulse.asked(1_000)
        pulse.answered(ok = false)
        assertTrue(pulse.stalled(1_001))
        pulse.asked(1_010)
        pulse.answered(ok = true)
        assertTrue("one good answer does not make up for a lost context", pulse.stalled(1_011))
        pulse.reset()
        assertFalse(pulse.stalled(1_012))
    }

    @Test
    fun `one that is only late is not broken, and is trusted again once it answers`() {
        val pulse = PadPulse(100)
        pulse.asked(1_000)
        assertTrue(pulse.stalled(1_500))
        assertFalse(pulse.broken)
        pulse.answered(ok = true)
        assertFalse(pulse.stalled(1_501))
    }
}
