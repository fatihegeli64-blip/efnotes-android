package com.xnotes.gl

import org.junit.Assert.assertEquals
import org.junit.Test

/** A pad that lets strokes down too often is rested, never let go of for good. */
class PadRestTest {

    @Test
    fun `a hiccup now and then never rests it`() {
        val rest = PadRest()
        for (i in 1L..50L) assertEquals(0L, rest.strike(i * (PadRest.FORGIVEN_MS + 1)))
    }

    @Test
    fun `strikes close together rest it`() {
        val rest = PadRest()
        assertEquals(0L, rest.strike(1_000))
        assertEquals(0L, rest.strike(2_000))
        assertEquals(PadRest.FIRST_MS, rest.strike(3_000))
    }

    @Test
    fun `back from a rest it has one chance, and a longer rest after it`() {
        val rest = PadRest()
        var now = 1_000L
        repeat(PadRest.STRIKES - 1) { assertEquals(0L, rest.strike(now++)) }
        var ms = rest.strike(now)
        for (i in 1..8) {
            now += ms
            rest.back(now)
            val longer = rest.strike(now + 5_000)
            assertEquals((ms * 2).coerceAtMost(PadRest.LONGEST_MS), longer)
            ms = longer
            now += 5_000
        }
        assertEquals(PadRest.LONGEST_MS, ms)
    }

    @Test
    fun `a good minute after a rest wipes the slate`() {
        val rest = PadRest()
        repeat(PadRest.STRIKES) { rest.strike(1_000L + it) }
        rest.back(40_000)
        val later = 40_000 + PadRest.FORGIVEN_MS + 1
        assertEquals(0L, rest.strike(later))
        assertEquals(0L, rest.strike(later + 1))
        assertEquals(PadRest.FIRST_MS, rest.strike(later + 2))
    }
}
