package com.xnotes.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The turning sheet: at rest at both ends, bound at the spine, its free edge under the finger. */
class LeafCurlTest {
    private val left = 600f
    private val top = 80f
    private val w = 520f
    private val h = 735f
    private val curl = LeafCurl()

    private fun at(p: Double, grip: Double = 0.9, side: Int = 1): LeafCurl = curl.apply {
        if (side > 0) shape(left, top, left + w, top + h, 1, p, grip) else shape(left - w, top, left, top + h, -1, p, grip)
    }

    private fun x(mesh: FloatArray, col: Int, row: Int) = mesh[(row * (LeafCurl.COLS + 1) + col) * 2]
    private fun y(mesh: FloatArray, col: Int, row: Int) = mesh[(row * (LeafCurl.COLS + 1) + col) * 2 + 1]

    private fun assertFlat(mesh: FloatArray, fromX: Float) {
        for (row in 0..LeafCurl.ROWS) for (col in 0..LeafCurl.COLS) {
            assertEquals(fromX + w * col / LeafCurl.COLS, x(mesh, col, row), 0.05f)
            assertEquals(top + h * row / LeafCurl.ROWS, y(mesh, col, row), 0.05f)
        }
    }

    @Test fun beforeTheTurnTheFaceLiesFlat() {
        assertFlat(at(0.0).front, left)
        assertFlat(at(0.0, side = -1).front, left - w)
    }

    @Test fun afterTheTurnTheBackLiesFlatAcrossTheSpine() {
        assertFlat(at(1.0).back, left - w)
        assertFlat(at(1.0, side = -1).back, left)
    }

    @Test fun theSheetStaysBoundAtTheSpine() {
        for (side in intArrayOf(1, -1)) for (grip in listOf(0.0, 0.3, 0.5, 0.85, 1.0)) for (k in 0..100) {
            val c = at(k / 100.0, grip, side)
            val bound = if (side > 0) 0 else LeafCurl.COLS
            for (row in 0..LeafCurl.ROWS) {
                assertEquals("p=$k grip=$grip", left, x(c.front, bound, row), 0.6f)
                assertEquals("p=$k grip=$grip", top + h * row / LeafCurl.ROWS, y(c.front, bound, row), 0.6f)
            }
        }
    }

    @Test fun theCornerTakenFollowsTheFinger() {
        // Halfway up the bend it lags; once over, it lies where the finger is, a little larger for being nearer.
        for (k in 35..100) {
            val p = k / 100.0
            val corner = x(at(p, grip = 1.0).back, 0, LeafCurl.ROWS)
            assertEquals("p=$p", left + w * (1 - 2 * p).toFloat(), corner, w * 0.12f)
        }
    }

    @Test fun theTurnNeverJumps() {
        for (grip in listOf(0.0, 0.5, 1.0)) {
            // Across the page: up the free edge the bend rightly runs faster than the finger.
            var before = at(0.0, grip).back.copyOf()
            for (k in 1..200) {
                val now = at(k / 200.0, grip).back
                val step = (now.indices step 2).maxOf { kotlin.math.abs(now[it] - before[it]) }
                assertTrue("p=${k / 200.0} grip=$grip moved $step", step < w * 0.03f)
                before = now.copyOf()
            }
        }
    }

    @Test fun nothingIsEverLost() {
        for (k in 0..100) for (grip in listOf(0.0, 0.5, 1.0)) {
            val c = at(k / 100.0, grip)
            for (line in listOf(c.front, c.back, c.rim, c.edge)) for (v in line) assertTrue(v.isFinite())
        }
    }

    @Test fun theBendShadesTheLeafInTheAirAndNotAtRest() {
        for (side in listOf(1, -1)) {
            for (p in listOf(0.0, 1.0)) assertEquals("at $p", 0f, at(p, side = side).lift, 0f)
            for (p in listOf(0.1, 0.25, 0.5, 0.75, 0.9)) assertEquals("at $p", 1f, at(p, side = side).lift, 0f)
        }
        val darkest = { p: Double -> at(p).let { c -> (c.frontShade + c.backShade).minOf { it and 0xFF } } }
        assertTrue(darkest(0.5) < 175)
        // The last frames before it lies: no line left down the spine to vanish.
        assertTrue(darkest(0.995) > 245)
        assertEquals(255, darkest(1.0))
    }

    @Test fun aLandingLeafsShadeGoesGradually() {
        val left = (0..50).map { at(0.95 + it / 1000.0).lift }
        left.zipWithNext { a, b -> assertTrue("$a then $b", b <= a && a - b < 0.08f) }
        assertTrue(left[45] < 0.05f)
    }
}
