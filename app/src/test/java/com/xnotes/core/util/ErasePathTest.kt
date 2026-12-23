package com.xnotes.core.util

import com.xnotes.core.geometry.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ErasePathTest {
    @Test fun aPressIsItsOwnPoint() {
        assertEquals(listOf(Pt(3.0, 4.0)), ErasePath.points(null, listOf(Pt(3.0, 4.0)), 5.0))
        assertEquals(emptyList<Pt>(), ErasePath.points(null, emptyList(), 5.0))
    }

    @Test fun aLongWayIsFilledIn() {
        val got = ErasePath.points(Pt(0.0, 0.0), listOf(Pt(100.0, 0.0)), 7.0)
        assertEquals(Pt(100.0, 0.0), got.last())
        assertEquals(15, got.size)
        assertTrue((listOf(Pt(0.0, 0.0)) + got).zipWithNext().all { (a, b) -> a.distanceTo(b) <= 7.0 + 1e-9 })
    }

    @Test fun closePointsAreNotAllTested() {
        val got = ErasePath.points(Pt(0.0, 0.0), List(40) { Pt((it + 1) * 0.5, 0.0) }, 5.0)
        assertEquals(4, got.size)
        assertEquals(Pt(20.0, 0.0), got.last())
    }

    @Test fun standingStillIsOnePoint() {
        assertEquals(listOf(Pt(1.0, 1.0)), ErasePath.points(Pt(1.0, 1.0), listOf(Pt(1.0, 1.0), Pt(1.0, 1.0)), 5.0))
    }
}
