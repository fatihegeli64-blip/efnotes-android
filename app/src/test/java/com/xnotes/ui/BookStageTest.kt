package com.xnotes.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BookStageTest {
    private val shelf = Rect(487f, 86f, 671f, 347f)
    private val desk = Rect(186f, 293f, 529f, 842f)

    @Test fun aBookStartsOnItsShelfAndEndsOnTheDesk() {
        val a = leavingShelf(0f)
        assertEquals(0f, a.go, 0f)
        assertEquals(0f, a.body, 0f)
        assertEquals(1f, a.crop, 0f)
        assertEquals(StageLook.DESK, leavingShelf(FLIGHT_MS))
        assertEquals(StageLook.DESK, leavingShelf(FLIGHT_MS * 3))
    }

    @Test fun itsCoverIsNeverPulledOutOfShape() {
        val ratio = desk.height / desk.width
        for (t in 0..480 step 8) {
            val f = stageFrame(leavingShelf(t.toFloat()), shelf, desk, 14f)
            // The whole cover keeps its page's shape, and no more of it shows than there is.
            assertEquals("$t", ratio, f.whole / f.rect.width, 1e-4f)
            assertTrue("$t", f.rect.height <= f.whole + 0.01f)
        }
        val end = stageFrame(StageLook.DESK, shelf, desk, 14f).rect
        assertEquals(desk.left, end.left, 0.01f)
        assertEquals(desk.top, end.top, 0.01f)
        assertEquals(desk.bottom, end.bottom, 0.01f)
    }

    @Test fun nothingJumpsOnTheWay() {
        fun steps(of: (Float) -> StageLook, from: Int, to: Int) {
            var was = of(from.toFloat())
            for (t in from + 4..to step 4) {
                val now = of(t.toFloat())
                for ((name, d) in listOf("go" to now.go - was.go, "open" to now.open - was.open, "crop" to now.crop - was.crop, "body" to now.body - was.body, "high" to now.high - was.high, "desk" to now.desk - was.desk)) {
                    assertTrue("$name at $t moves $d", abs(d) < 0.09f)
                }
                was = now
            }
        }
        steps(::leavingShelf, 0, 600)
        steps({ leavingDesk(it, StageLook.OPEN) }, 0, 900)
        for (back in listOf(60f, 160f, 300f, 470f)) {
            val from = leavingShelf(back).copy(press = 0f)
            steps({ leavingDesk(it, from) }, 0, 900)
        }
    }

    @Test fun aBookGoesHomeShutFromWhereverItIs() {
        for (from in listOf(StageLook.OPEN, StageLook.DESK, leavingShelf(120f), leavingShelf(300f))) {
            val first = leavingDesk(0f, from)
            assertEquals(from.go, first.go, 1e-4f)
            assertEquals(from.open, first.open, 1e-4f)
            assertEquals(from.body, first.body, 1e-4f)
            val last = leavingDesk(returnMs(from), from)
            assertEquals(0f, last.go, 1e-4f)
            assertEquals(0f, last.open, 1e-4f)
            assertEquals(0f, last.body, 1e-3f)
            assertEquals(1f, last.crop, 1e-3f)
            assertEquals(0f, last.desk, 1e-3f)
        }
        // Shut and home in well under a second.
        assertTrue(returnMs(StageLook.OPEN) <= 660f)
    }
}
