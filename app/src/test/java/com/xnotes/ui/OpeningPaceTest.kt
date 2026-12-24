package com.xnotes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningPaceTest {
    private fun stays(shown: Long, read: Long, up: Boolean, atOnce: Boolean = true) = OpeningPace.stays(shown, read, up, atOnce)

    @Test fun `a book tapped on the shelf is said to be made ready however fast it is read`() {
        assertTrue(stays(shown = 40, read = 0, up = true))
        assertTrue(stays(shown = 499, read = 400, up = true))
        assertFalse(stays(shown = 500, read = 400, up = true))
    }

    @Test fun `it stands until the cover is on screen`() {
        assertTrue(stays(shown = 2000, read = 0, up = false))
        assertTrue(stays(shown = 2000, read = 700, up = false))
        assertFalse(stays(shown = 2000, read = 700, up = true))
    }

    @Test fun `it never stands for good, should the book not show`() {
        assertFalse(stays(shown = 1300, read = 1200, up = false))
        assertFalse(stays(shown = 60_000, read = 60_000, up = false))
        assertFalse(stays(shown = 60_000, read = 60_000, up = false, atOnce = false))
    }

    @Test fun `one that only came because the read was long goes with the read`() {
        assertFalse(stays(shown = 10, read = 0, up = true, atOnce = false))
    }

    @Test fun `the note is put up once the answer to the tap has had its moment`() {
        assertEquals(120L, OpeningPace.ahead(0))
        assertEquals(20L, OpeningPace.ahead(100))
        assertEquals(0L, OpeningPace.ahead(5_000))
    }
}
