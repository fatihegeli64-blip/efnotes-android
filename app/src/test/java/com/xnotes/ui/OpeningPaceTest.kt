package com.xnotes.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningPaceTest {
    @Test fun `it goes the moment the book is up, however short it stood`() {
        assertFalse(OpeningPace.stays(read = 0, up = true))
        assertFalse(OpeningPace.stays(read = 700, up = true))
    }

    @Test fun `it stands until the cover is on screen`() {
        assertTrue(OpeningPace.stays(read = 0, up = false))
        assertTrue(OpeningPace.stays(read = 700, up = false))
    }

    @Test fun `it never stands for good, should the book not show`() {
        assertFalse(OpeningPace.stays(read = 1200, up = false))
        assertFalse(OpeningPace.stays(read = 60_000, up = false))
    }
}
