package com.xnotes.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/** The book's thickness: what shows of its leaves, and the cover turning with those read. */
class BookDepthTest {
    private val pages = 438
    private val spreads = (1 until pages - 1 step 2)

    @Test fun theLeavesReadGoFromTheRightToTheLeft() {
        val at = spreads.map { BookDepth.open(pages, it, it + 1) }
        at.zipWithNext { a, b -> assertTrue(b.left > a.left && b.right < a.right) }
        val middle = BookDepth.open(pages, 217, 218)
        assertEquals(middle.left, middle.right, 0.1)
    }

    @Test fun theBoardsStayTheSizeTheyAre() {
        for (n in listOf(2, 3, 12, 50, pages, 2000)) for (i in 1 until n - 1 step 2) {
            val s = BookDepth.open(n, i, i + 1)
            assertEquals("$i of $n", BookDepth.whole(n), s.left + s.right, 1e-9)
            assertTrue(maxOf(s.left, s.right) + BookDepth.SQUARE <= BookDepth.side(n) + 0.4)
        }
        assertEquals(BookDepth.whole(2) / 2, BookDepth.open(2, 0, 1).let { it.left * 0.5 + it.right * 0.5 }, 1e-9)
    }

    @Test fun aThinNotebookTakesHardlyAnyRoom() {
        assertTrue(BookDepth.side(1) < 4.5)
        assertTrue(BookDepth.side(50) < 8.0)
        assertTrue(BookDepth.side(5000) < 18.0)
        listOf(1, 10, 50, 200, pages).map(BookDepth::side).zipWithNext { a, b -> assertTrue(a < b) }
    }

    @Test fun theBoardsSlopeOnlyAtTheSpine() {
        for ((l, r) in listOf(2.0 to 11.0, 11.0 to 2.0)) {
            for (x in listOf(-300.0, -60.0, -BookDepth.SLOPE)) assertEquals(l * BookDepth.FALL, BookDepth.fall(x, l, r), 1e-9)
            for (x in listOf(300.0, 60.0, BookDepth.SLOPE)) assertEquals(r * BookDepth.FALL, BookDepth.fall(x, l, r), 1e-9)
        }
    }

    @Test fun aPageNeverSinksPastTheBoardUnderIt() {
        for (i in spreads) {
            val s = BookDepth.open(pages, i, i + 1)
            val dip = BookDepth.dip(s.left, s.right)
            for (x in -80..80) assertTrue("$i at $x", BookDepth.sink(x.toDouble(), dip) <= BookDepth.fall(x.toDouble(), s.left, s.right) + 1e-9)
            assertTrue(BookDepth.sink(60.0, dip) < 0.1)
        }
        assertEquals(0.0, BookDepth.sink(0.0, 0.0), 0.0)
    }

    @Test fun theMiddleIsNeverDarkerThanItWas() {
        for (t in 0..130) assertTrue(BookDepth.shade(t / 10.0) in 0.4..1.0)
    }

    private fun block(p: Double, first: Int, n: Int = pages) = BookBlock().apply { set(p, BookDepth.PAGE, 541.0, n, first) }

    @Test fun shutTheCoverLiesOnItsPage() {
        for (first in listOf(1, 43, 215, 435)) with(block(0.0, first)) {
            at(0.0, deep, 0.0); assertEquals(0.0, x, 1e-6); assertEquals(0.0, y, 1e-6)
            at(w, deep, h); assertEquals(w, x, 1e-6); assertEquals(h, y, 1e-6)
            // All its leaves show beside it, however many of them are to turn.
            assertEquals(BookDepth.whole(pages), shows + rest, 1e-9)
            assertTrue(showsCover)
        }
    }

    @Test fun openThePageLiesWhereItIsRead() {
        for (first in listOf(1, 43, 215, 435)) with(block(1.0, first)) {
            at(0.0, 0.0, 0.0); assertEquals(0.0, x, 1e-6); assertEquals(0.0, y, 1e-6)
            at(w, 0.0, h); assertEquals(-w, x, 1e-6); assertEquals(h, y, 1e-6)
            val s = BookDepth.open(pages, first, first + 1)
            at(w + past(deep), deep, h)
            assertEquals(-w - s.left, x, 1e-6)
            assertEquals(h + s.left * BookDepth.FALL, y - bend(w + past(deep)), 0.3)
            assertEquals(s.right, rest, 1e-9)
            assertEquals(0.0, below, 1e-6)
            assertEquals(1.0, wider, 1e-9)
        }
    }

    @Test fun theCoverNeverJumps() {
        for (first in listOf(1, 43, 215, 435)) {
            var last: DoubleArray? = null
            for (k in 0..1000) with(block(k / 1000.0, first)) {
                val now = ArrayList<Double>()
                for (u in listOf(0.0, w / 2, w)) for (v in listOf(0.0, h)) { at(u, deep, v); now += x; now += y + (if (v > 0) bend(u) else 0.0) }
                for (v in now) assertTrue(v.isFinite())
                val before = last
                // The first and last frames start and land a swing at once, as a hand does.
                if (before != null && k in 10..990) for (i in now.indices) assertTrue("$first at $k moved ${now[i] - before[i]}", abs(now[i] - before[i]) < 5.0)
                last = now.toDoubleArray()
            }
        }
    }

    @Test fun shuttingIsOpeningPlayedBack() {
        for (k in 0..100) assertEquals(PI, BookBlock.turn(k / 100.0) + BookBlock.turn(1 - k / 100.0), 1e-9)
    }

    @Test fun theLightComesFromTheUpperLeft() {
        assertEquals(1.0, BookDepth.outside(0.0), 1e-9)
        // Lifted a little, the outside turns to the light; the inside, facing right, stays in shade until it lies.
        assertTrue(BookDepth.outside(PI / 2) < 0.75)
        assertTrue(BookDepth.inside(PI / 2) < BookDepth.inside(PI))
        assertEquals(1.0, BookDepth.inside(PI), 1e-9)
    }
}
