package com.xnotes.core.pencil

import com.xnotes.core.geometry.Rect
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Efnotes: the pencil's paper, how it marks it, and the working out of a stroke pixel by pixel. */
class PencilTest {

    private val lead = PencilLead(3.5, 0.5, true)
    private val page = PencilView(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)

    /** A device area of [W] by [H] pixels. */
    private val area = Rect(0.0, 0.0, W.toDouble(), H.toDouble())

    private class Line(val centers: FloatArray, val radii: FloatArray) {
        val count get() = radii.size
    }

    /** Points a hand would leave: close together, wandering, pressed harder and lighter. */
    private fun wander(count: Int = 160): Line {
        val c = FloatArray(2 * count)
        val r = FloatArray(count)
        for (i in 0 until count) {
            val u = i * 0.09
            c[2 * i] = (30 + u * 12 + sin(u * 2.9) * 8).toFloat()
            c[2 * i + 1] = (70 + cos(u * 1.6) * 40).toFloat()
            r[i] = (lead.thinnest + (lead.fullest - lead.thinnest) * (0.5 + 0.5 * sin(u * 3.1))).toFloat()
        }
        return Line(c, r)
    }

    /** From ([x0], [y0]) to ([x1], [y1]) at one [pressure]. */
    private fun straight(x0: Double, y0: Double, x1: Double, y1: Double, pressure: Double): Line {
        val n = 40
        val half = (lead.thinnest + (lead.fullest - lead.thinnest) * pressure).toFloat()
        return Line(
            FloatArray(2 * n) { val t = (it / 2) / (n - 1.0); (if (it % 2 == 0) x0 + (x1 - x0) * t else y0 + (y1 - y0) * t).toFloat() },
            FloatArray(n) { half },
        )
    }

    private fun PencilRaster.pixels(): IntArray {
        val out = IntArray(W * H)
        resolve { x, y, w, h, alpha ->
            for (j in 0 until h) for (i in 0 until w) {
                val px = x + i
                val py = y + j
                if (px in 0 until W && py in 0 until H) out[py * W + px] = alpha[j * PencilRaster.SQUARE + i].toInt() and 0xFF
            }
        }
        return out
    }

    private fun drawn(vararg lines: Line, view: PencilView = page): IntArray {
        val raster = PencilRaster()
        assertTrue(raster.begin(view, lead, area))
        for (l in lines) raster.add(l.centers, l.radii, 0, l.count)
        return raster.pixels()
    }

    // --- the paper ---

    @Test fun everyHeightOfThePaperIsAsCommonAsTheNext() {
        for ((level, heights) in PencilGrain.levels.withIndex()) {
            val side = PencilGrain.SIZE shr level
            assertEquals(side * side, heights.size)
            val quarters = IntArray(4)
            for (h in heights) quarters[(h.toInt() and 0xFF) / 64]++
            for (q in quarters) assertEquals("level $level", heights.size / 4.0, q.toDouble(), heights.size * 0.01)
        }
    }

    /** The tile's far edge meets its near one as any two neighbours meet, or the page would show a grid. */
    @Test fun thePaperMeetsItselfWithoutASeam() {
        val p = PencilGrain.levels[0]
        val n = PencilGrain.SIZE
        fun step(x0: Int, x1: Int) = (0 until n).sumOf { y ->
            Math.abs((p[y * n + x0].toInt() and 0xFF) - (p[y * n + x1].toInt() and 0xFF))
        } / n.toDouble()
        val usual = (0 until n - 1).map { step(it, it + 1) }
        assertTrue(step(n - 1, 0) <= usual.max() * 1.05)
    }

    @Test fun theLevelFollowsTheZoom() {
        assertEquals(0, PencilGrain.levelFor(8.0))
        assertEquals(0, PencilGrain.levelFor(4.0))
        assertEquals(1, PencilGrain.levelFor(2.0))
        assertEquals(PencilGrain.LEVELS - 1, PencilGrain.levelFor(0.01))
    }

    // --- the lead ---

    @Test fun pressureIsReadBackFromTheWidth() {
        assertEquals(0f, lead.press(lead.thinnest.toFloat()), 1e-4f)
        assertEquals(1f, lead.press(lead.fullest.toFloat()), 1e-4f)
        assertEquals(0.5f, lead.press(((lead.thinnest + lead.fullest) / 2).toFloat()), 1e-4f)
        assertEquals("one weight where pressure is off", PencilLead.EVEN, PencilLead(3.5, 0.5, false).press(1.75f), 0f)
    }

    @Test fun pressingNeverLightensAMarkNorDoesTheMiddle() {
        for (h in 0..10) for (s in 0..10) {
            val height = h / 10f
            var last = -1f
            for (p in 0..10) PencilLead.mark(s / 10f, p / 10f, height).let { assertTrue(it >= last && it in 0f..1f); last = it }
            last = -1f
            for (m in 0..10) PencilLead.mark(m / 10f, s / 10f, height).let { assertTrue(it >= last); last = it }
        }
    }

    // --- a stroke ---

    @Test fun pressingMakesItDarkerAndWider() {
        val light = drawn(straight(20.0, 50.0, 180.0, 50.0, 0.1))
        val firm = drawn(straight(20.0, 50.0, 180.0, 50.0, 0.9))
        assertTrue("${light.sum()} to ${firm.sum()}", firm.sum() > 2 * light.sum())
        assertTrue(firm.count { it > 0 } > light.count { it > 0 })
        assertTrue("a pressed pencil is still a pencil: paper shows through", firm.max() < 255)
    }

    /** What the screen shows under the pen is laid run by run; the page lays the whole at once. */
    @Test fun aStrokeLaidInRunsIsTheStrokeLaidWhole() {
        val line = wander()
        for (view in listOf(page, PencilView(0.686, 0.0, 0.0, 0.686, 3.3, 1.7), PencilView(2.0, 0.0, 0.0, 2.0, -40.0, -30.0))) {
            val whole = drawn(line, view = view)
            assertTrue(whole.any { it > 0 })
            for (run in listOf(9, 17, 50)) assertArrayEquals("scale ${view.scale}, runs of $run", whole, inRuns(line, view, run))
        }
    }

    private fun inRuns(line: Line, view: PencilView, run: Int): IntArray {
        val raster = PencilRaster()
        assertTrue(raster.begin(view, lead, area))
        var from = 0
        var end = run
        while (end < line.count) {
            from = raster.add(line.centers, line.radii, from, end - from, growing = true)
            end += run
        }
        raster.add(line.centers, line.radii, from, line.count - from)
        return raster.pixels()
    }

    /** The moving tail is worked out over a copy of what has settled below it, which stays as it was. */
    @Test fun aTailOverWhatHasSettledIsTheTwoTogether() {
        val line = wander()
        val settled = PencilRaster()
        assertTrue(settled.begin(page, lead, area))
        val at = settled.add(line.centers, line.radii, 0, 120, growing = true)
        val before = settled.pixels()
        val tail = PencilRaster()
        assertTrue(tail.begin(page, lead, area))
        tail.add(line.centers, line.radii, at, line.count - at, under = settled)
        val over = tail.pixels()
        val whole = drawn(line)
        assertArrayEquals(before, settled.pixels())
        // Squares the tail reached come from it, all others from below.
        val both = before.copyOf()
        val s = PencilRaster.SQUARE
        val across = (W + s - 1) / s
        for (y in 0 until H) for (x in 0 until W) if (tail.touched((y / s) * across + x / s)) both[y * W + x] = over[y * W + x]
        assertArrayEquals(whole, both)
    }

    @Test fun aStrokeCrossingItselfIsNoDarkerWhereItCrosses() {
        // Seen where a pixel is worked out as one: averaged from several, each of them keeps its own darkest pass.
        val near = PencilView(2.0, 0.0, 0.0, 2.0, 0.0, 0.0)
        assertEquals(1, PencilRaster.fineness(near.scale, lead.thinnest))
        val across = straight(10.0, 30.0, 90.0, 30.0, 0.6)
        val down = straight(50.0, 5.0, 50.0, 55.0, 0.6)
        val one = drawn(across, view = near)
        val other = drawn(down, view = near)
        val together = drawn(across, down, view = near)
        assertTrue(together.any { it > 0 })
        for (i in together.indices) assertEquals(maxOf(one[i], other[i]), together[i])
    }

    @Test fun zoomedOutItIsNeitherDarkerNorPaler() {
        val line = straight(20.0, 60.0, 180.0, 60.0, 0.5)
        // On the whole: where a line falls between the pixels, the paper's bumps come out a little sharper or softer.
        fun ink(z: Double) = (0 until 8).sumOf { k -> drawn(line, view = PencilView(z, 0.0, 0.0, z, k * 0.37, k * 0.61)).sum() } / (8 * z * z)
        val at1 = ink(1.0)
        for (z in listOf(0.4, 0.5, 0.686, 0.8)) assertEquals("zoom $z", at1, ink(z), at1 * 0.03)
    }

    @Test fun aPageFarFromTheOriginHasTheSameGrain() {
        // A whole number of tiles along, everything is the same.
        val far = 40 * PencilGrain.SPAN
        val line = straight(20.0, 60.0, 180.0, 60.0, 0.5)
        val moved = Line(FloatArray(line.centers.size) { line.centers[it] + if (it % 2 == 0) far else 0 }, line.radii)
        val near = drawn(line)
        val there = drawn(moved, view = PencilView(1.0, 0.0, 0.0, 1.0, -far.toDouble(), 0.0))
        assertTrue(near.indices.all { Math.abs(near[it] - there[it]) <= 2 })
    }

    @Test fun nothingOutsideTheAreaIsWorkedOut() {
        val raster = PencilRaster()
        assertFalse(raster.begin(page, lead, Rect(0.0, 0.0, 0.0, 10.0)))
        assertFalse(raster.begin(page, lead, Rect(1e9, 0.0, 10.0, 10.0)))
        assertTrue(raster.begin(page, lead, area))
        val away = straight(500.0, 500.0, 700.0, 500.0, 0.5)
        raster.add(away.centers, away.radii, 0, away.count)
        assertEquals(null, raster.reached())
    }

    @Test fun theBandsCoverWhatShowsOnceEach() {
        val raster = PencilRaster()
        val clip = Rect(13.0, 7.0, 3000.0, 4000.0)
        val bands = ArrayList<Rect>()
        raster.bands(page, Rect(-50.0, -50.0, 5000.0, 5000.0), clip) { bands += it }
        assertTrue(bands.size > 1)
        assertEquals(clip.top, bands.first().top, 1e-9)
        assertEquals(clip.bottom, bands.last().bottom, 1e-9)
        for (i in 1 until bands.size) {
            assertEquals(bands[i - 1].bottom, bands[i].top, 1e-9)
            assertEquals("cut on a square's edge", 0.0, bands[i].top % PencilRaster.SQUARE, 1e-9)
        }
    }

    @Test fun aDotLeavesAMark() {
        val raster = PencilRaster()
        assertTrue(raster.begin(page, lead, area))
        raster.add(floatArrayOf(50f, 50f), floatArrayOf(1.4f), 0, 1)
        val out = raster.pixels()
        assertTrue(out.any { it > 0 })
        for (y in 0 until H) for (x in 0 until W) {
            if (out[y * W + x] > 0) assertTrue(hypot(x + 0.5 - 50, y + 0.5 - 50) < 1.4 + 1.5)
        }
    }

    private companion object {
        const val W = 224
        const val H = 128
    }
}
