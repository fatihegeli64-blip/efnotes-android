package com.xnotes.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveRetryTest {
    private val mb = 1024L * 1024

    /** The seconds, up to [seconds], at which a try is due with [room] giving what is free each second. */
    private fun tries(retry: SaveRetry, seconds: Int, room: (Int) -> Long): List<Int> =
        (1..seconds).filter { retry.due(1_000L, room(it)) }

    @Test fun `tries come further and further apart, and go on`() {
        assertEquals(listOf(3, 9, 21, 45, 75, 105), tries(SaveRetry(500 * mb), 120) { 500 * mb })
    }

    @Test fun `nothing is tried while there is no room`() {
        assertEquals(emptyList<Int>(), tries(SaveRetry(0L), 600) { 0L })
    }

    @Test fun `room made is used at once, however long it took`() {
        assertEquals(listOf(400), tries(SaveRetry(0L), 401) { if (it < 400) 0L else 100 * mb })
    }

    @Test fun `room made after tries that failed starts them over`() {
        val got = tries(SaveRetry(4 * mb), 70) { if (it < 60) 4 * mb else 90 * mb }
        assertEquals(listOf(3, 9, 21, 45, 60, 63, 69), got)
    }

    @Test fun `room counts from the least there has been`() {
        val retry = SaveRetry(3 * mb, firstMs = 60_000L)
        assertFalse(retry.due(1_000L, 0L))
        assertTrue(retry.due(1_000L, 3 * mb))
    }

    @Test fun `a file needs its size twice over, and some to spare`() {
        assertTrue(SaveRetry.roomFor(100 * mb) > 200 * mb)
        assertTrue(SaveRetry.roomFor(-1L) > 0L)
    }
}
