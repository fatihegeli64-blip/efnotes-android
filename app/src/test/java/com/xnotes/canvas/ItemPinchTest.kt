package com.xnotes.canvas

import com.xnotes.core.geometry.Obb
import com.xnotes.core.geometry.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/** The arithmetic of two fingers on a sticker. */
class ItemPinchTest {

    private val box = Obb(Pt(300.0, 400.0), 50.0, 80.0, 0.0)
    private val anyScale = 0.01..100.0

    private fun pinch(tilt: Double = 0.0, zoom: Double = 1.0, scales: ClosedFloatingPointRange<Double> = anyScale) =
        ItemPinch(box.copy(angle = tilt), tilt, zoom, scales)

    /** Two fingers [gap] apart about [mid], [deg] round from level. */
    private fun fingers(gap: Double, deg: Double, mid: Pt = Pt(300.0, 400.0)): Pair<Pt, Pt> {
        val r = Math.toRadians(deg)
        val d = Pt(cos(r), sin(r)) * (gap / 2.0)
        return (mid - d) to (mid + d)
    }

    private fun ItemPinch.start(f: Pair<Pt, Pt>) = start(f.first, f.second)
    private fun ItemPinch.move(f: Pair<Pt, Pt>) = move(f.first, f.second)

    private fun ItemPinch.turnTo(deg: Double, from: Double = 0.0, gap: Double = 400.0) {
        val way = if (deg >= from) 1.0 else -1.0
        var at = from
        while (kotlin.math.abs(at - from) < kotlin.math.abs(deg - from) - 1e-9) {
            at += way
            move(fingers(gap, at))
        }
    }

    @Test
    fun fingersThatOnlyRestChangeNothing() {
        val p = pinch().apply { start(fingers(200.0, 0.0)) }
        assertFalse(p.move(fingers(206.0, 1.0)))
        assertFalse(p.engaged)
        assertEquals(box, p.result)
    }

    @Test
    fun leavingTheStillZoneDoesNotJump() {
        val p = pinch().apply { start(fingers(200.0, 0.0)) }
        assertTrue(p.move(fingers(214.0, 0.0)))
        assertEquals(50.0, p.result.halfW, 1e-9)
        p.move(fingers(214.5, 0.0))
        assertEquals(50.0 * 214.5 / 214.0, p.result.halfW, 1e-9)
    }

    @Test
    fun spreadingGrowsItAboutItsMiddle() {
        val p = pinch().apply { start(fingers(200.0, 0.0)); move(fingers(220.0, 0.0)) }
        p.move(fingers(440.0, 0.0))
        assertEquals(100.0, p.result.halfW, 1e-9)
        assertEquals(160.0, p.result.halfH, 1e-9)
        assertEquals(300.0, p.result.center.x, 1e-9)
        assertEquals(400.0, p.result.center.y, 1e-9)
        assertEquals(0.0, p.result.angle, 1e-9)
    }

    @Test
    fun aWaveringPinchKeepsItsTilt() {
        val p = pinch(tilt = 0.4).apply { start(fingers(200.0, 0.0)); move(fingers(220.0, 0.0)) }
        p.move(fingers(330.0, 6.0))
        p.move(fingers(400.0, -5.0))
        assertEquals(0.4, p.result.angle, 1e-9)
    }

    @Test
    fun itTurnsWithTheFingersPastAFullCircle() {
        val p = pinch().apply { start(fingers(400.0, 0.0)) }
        p.turnTo(480.0)
        // What it took to engage and to begin turning is left out, and nothing more.
        val turned = Math.toDegrees(p.result.angle)
        assertTrue("turned $turned", turned in 455.0..475.0)
        p.turnTo(0.0, from = 480.0)
        val back = Math.toDegrees(p.result.angle)
        assertTrue("came back to $back", back in -25.0..5.0)
    }

    @Test
    fun beginningToTurnDoesNotJump() {
        val p = pinch(tilt = 0.6).apply { start(fingers(400.0, 0.0)) }
        var last = 0.6
        for (deg in 1..40) {
            p.move(fingers(400.0, deg.toDouble()))
            assertTrue("jumped at $deg", kotlin.math.abs(p.result.angle - last) <= Math.toRadians(1.0) + 1e-9)
            last = p.result.angle
        }
    }

    @Test
    fun itCatchesOnUpright() {
        val tilt = Math.toRadians(30.0)
        val p = pinch(tilt = tilt).apply { start(fingers(400.0, 0.0)) }
        var caught = 0
        for (deg in 1..60) {
            p.move(fingers(400.0, -deg.toDouble()))
            if (p.caught) {
                caught++
                assertEquals(0.0, p.result.angle, 1e-9)
            }
        }
        assertTrue("caught over $caught degrees", caught in 7..9)
        assertTrue(p.result.angle < 0.0) // and lets go again
    }

    @Test
    fun itGoesWhereTheFingersGo() {
        val p = pinch(zoom = 2.0).apply { start(fingers(200.0, 0.0)); move(fingers(200.0, 0.0, Pt(320.0, 400.0))) }
        p.move(fingers(200.0, 0.0, Pt(420.0, 340.0)))
        assertEquals(350.0, p.result.center.x, 1e-9)
        assertEquals(370.0, p.result.center.y, 1e-9)
        assertEquals(50.0, p.result.halfW, 1e-9)
    }

    @Test
    fun theTransformIsWhatTheBoxShows() {
        val p = pinch().apply { start(fingers(300.0, 0.0)) }
        for (s in 1..50) p.move(fingers(300.0 + s * 3, s * 1.5, Pt(300.0 + s, 400.0 - s)))
        val sent = box.corners().map { p.transform.apply(it) }
        sent.zip(p.result.corners()).forEach { (a, b) ->
            assertEquals(b.x, a.x, 1e-6)
            assertEquals(b.y, a.y, 1e-6)
        }
    }

    @Test
    fun itStopsAtItsSmallestAndLargest() {
        val scales = ItemPinch.scales(box, least = 25.0, most = 800.0)
        assertEquals(0.25, scales.start, 1e-9)
        assertEquals(5.0, scales.endInclusive, 1e-9)
        val p = pinch(scales = scales).apply { start(fingers(400.0, 0.0)); move(fingers(380.0, 0.0)) }
        p.move(fingers(5.0, 0.0))
        assertEquals(12.5, p.result.halfW, 1e-9)
        p.move(fingers(9000.0, 0.0))
        assertEquals(400.0, p.result.halfH, 1e-9)
    }

    @Test
    fun oneAlreadyTooSmallOrTooLargeOnlyComesBack() {
        assertEquals(1.0, ItemPinch.scales(box, least = 300.0, most = 800.0).start, 1e-9)
        assertEquals(1.0, ItemPinch.scales(box, least = 25.0, most = 100.0).endInclusive, 1e-9)
    }

    @Test
    fun fingersNearItOrAroundItHoldIt() {
        assertTrue(ItemPinch.holds(box, Pt(300.0, 400.0), Pt(900.0, 900.0), 30.0))
        assertTrue(ItemPinch.holds(box, Pt(900.0, 900.0), Pt(375.0, 400.0), 30.0))
        assertTrue(ItemPinch.holds(box, Pt(100.0, 400.0), Pt(500.0, 400.0), 30.0))
        assertFalse(ItemPinch.holds(box, Pt(400.0, 400.0), Pt(700.0, 400.0), 30.0))
    }
}
