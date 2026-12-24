package com.xnotes.canvas

import com.xnotes.core.geometry.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class RulerTest {

    private fun ruler(angle: Double = 0.0) = Ruler().apply {
        center = Pt(100.0, 100.0)
        angleRad = angle
        thicknessPx = 20.0   // ±10 across
        visible = true
    }

    @Test fun signedAcrossAndAlong() {
        val r = ruler()
        // Horizontal: normal is (0,1), direction (1,0).
        assertEquals(8.0, r.signedAcross(Pt(140.0, 108.0)), 1e-9)   // 8 below the centre line
        assertEquals(-5.0, r.signedAcross(Pt(140.0, 95.0)), 1e-9)
        assertEquals(40.0, r.along(Pt(140.0, 108.0)), 1e-9)         // 40 along from centre
    }

    @Test fun bodyContainsIgnoresLength() {
        val r = ruler()
        assertTrue(r.bodyContains(Pt(100.0, 100.0)))      // centre
        assertTrue(r.bodyContains(Pt(99999.0, 109.0)))    // far along but within thickness -> still on body
        assertFalse(r.bodyContains(Pt(100.0, 115.0)))     // beyond thickness
    }

    @Test fun projectToEdgeKeepsAlongClampsAcross() {
        val r = ruler()
        // Top edge is across = +10 (y = 110); project keeps x, sets y to 110.
        val top = r.projectToEdge(Pt(140.0, 130.0), topSide = true)
        assertEquals(140.0, top.x, 1e-9)
        assertEquals(110.0, top.y, 1e-9)
        val bot = r.projectToEdge(Pt(70.0, 50.0), topSide = false)
        assertEquals(70.0, bot.x, 1e-9)
        assertEquals(90.0, bot.y, 1e-9)
    }

    @Test fun projectToEdgeRotated90() {
        // direction (0,1), normal (-1,0): the +normal edge is at x = 90.
        val r = ruler(PI / 2)
        val top = r.projectToEdge(Pt(40.0, 160.0), topSide = true)
        assertEquals(90.0, top.x, 1e-9)
        assertEquals(160.0, top.y, 1e-9)   // along (y) preserved
    }

    @Test fun bodyQuadSpan() {
        val q = ruler().bodyQuad(-30.0, 50.0)
        assertEquals(Pt(70.0, 110.0), q[0])
        assertEquals(Pt(150.0, 110.0), q[1])
        assertEquals(Pt(150.0, 90.0), q[2])
        assertEquals(Pt(70.0, 90.0), q[3])
    }

    @Test fun halfTurnedRoundItIsTheSameRuler() {
        val r = ruler()
        r.turnTo(Math.toRadians(80.0))
        r.turnTo(Math.toRadians(95.0))
        assertEquals("a little past upright it holds", 95.0, Math.toDegrees(r.angleRad), 1e-9)
        r.turnTo(Math.toRadians(103.0))
        assertEquals("then it reads the other way up", -77.0, Math.toDegrees(r.angleRad), 1e-9)
        r.turnTo(Math.toRadians(-85.0))
        assertEquals("and does not flicker back", -85.0, Math.toDegrees(r.angleRad), 1e-9)
        r.turnTo(Math.toRadians(180.0 + 30.0))
        assertEquals(30.0, Math.toDegrees(r.angleRad), 1e-9)
    }

    @Test fun turnsByWholeDegrees() {
        val r = ruler(Math.toRadians(12.4))
        r.turnBy(1)
        assertEquals(13.0, Math.toDegrees(r.angleRad), 1e-9)
        repeat(20) { r.turnBy(-1) }
        assertEquals(-7.0, Math.toDegrees(r.angleRad), 1e-9)
        assertEquals(7, RulerPose(r.center, r.angleRad, false, false).lean)
        assertEquals(85, RulerPose(r.center, Math.toRadians(95.0), false, false).lean)
    }

    @Test fun itsBarSlidesAlongItToStayOnTheScreen() {
        val r = ruler() // centre (100, 100)
        assertEquals(Pt(100.0, 100.0), r.barCenter(40.0, 0.0, 0.0, 400.0, 300.0))
        r.center = Pt(20.0, 100.0)
        assertEquals(Pt(40.0, 100.0), r.barCenter(40.0, 0.0, 0.0, 400.0, 300.0))
        r.center = Pt(395.0, 100.0)
        assertEquals(Pt(360.0, 100.0), r.barCenter(40.0, 0.0, 0.0, 400.0, 300.0))
        r.turnTo(PI / 2)
        r.center = Pt(395.0, 290.0)
        val up = r.barCenter(40.0, 0.0, 0.0, 400.0, 300.0)
        assertEquals(395.0, up.x, 1e-9)
        assertEquals(260.0, up.y, 1e-9)
        assertEquals("no room for it anywhere", r.center, r.barCenter(400.0, 0.0, 0.0, 400.0, 300.0))
    }

    @Test fun linesAndNumbersKeepApartAtAnyZoom() {
        assertEquals(1, RulerMath.lineStep(5.8))
        assertEquals(1, RulerMath.numberStep(5.8))
        assertEquals(5, RulerMath.lineStep(1.7))
        assertEquals(2, RulerMath.numberStep(1.7))
        assertEquals(10, RulerMath.lineStep(0.4))
        assertEquals(10, RulerMath.numberStep(0.4))
        var mm = 0.02
        while (mm < 60.0) {
            assertTrue(RulerMath.lineStep(mm) * mm >= 2.7)
            assertTrue(RulerMath.numberStep(mm) * 10 * mm >= 22.0)
            mm *= 1.1
        }
    }

    @Test fun snapToAxesPullsNearbyAngles() {
        val snap = Math.toRadians(Ruler.AXIS_SNAP_DEG)
        assertEquals(0.0, Ruler.snapToAxes(snap * 0.9), 1e-9)
        assertEquals(0.0, Ruler.snapToAxes(-snap * 0.9), 1e-9)
        assertEquals(PI / 2, Ruler.snapToAxes(PI / 2 - snap * 0.5), 1e-9)
        assertEquals(PI, Ruler.snapToAxes(PI + snap * 0.9), 1e-9)
        assertEquals(-PI / 2, Ruler.snapToAxes(-PI / 2 + snap * 0.9), 1e-9)
    }

    @Test fun snapToAxesLeavesFarAnglesAlone() {
        val off = Math.toRadians(10.0)
        assertEquals(off, Ruler.snapToAxes(off), 1e-9)
        assertEquals(PI / 4, Ruler.snapToAxes(PI / 4), 1e-9)          // 45 never snaps
        assertEquals(PI / 2 + off, Ruler.snapToAxes(PI / 2 + off), 1e-9)
    }

    @Test fun snapToAxesHandlesUnwoundAngles() {
        // Multi-turn angles from the two-finger rotate accumulate past 2*PI.
        val snap = Math.toRadians(Ruler.AXIS_SNAP_DEG)
        assertEquals(5 * PI / 2, Ruler.snapToAxes(5 * PI / 2 + snap * 0.5), 1e-9)
        assertEquals(-3 * PI, Ruler.snapToAxes(-3 * PI - snap * 0.5), 1e-9)
    }

    @Test fun pxToCm() {
        // 150 px at 150 dpi = 1 inch = 2.54 cm.
        assertEquals(2.54, RulerMath.contentPxToCm(150.0, 150), 1e-9)
    }

    @Test fun viewportLenToCmScalesWithZoom() {
        assertEquals(2.54, RulerMath.viewportLenToCm(150.0, 1.0, 150), 1e-9)
        assertEquals(1.27, RulerMath.viewportLenToCm(150.0, 2.0, 150), 1e-9)
    }

    /** Turns [snap] from [fromDeg] to [toDeg] in 1 degree steps, [msPerDeg] apart; the last shown angle in degrees. */
    private fun turn(snap: AxisSnap, fromDeg: Int, toDeg: Int, msPerDeg: Long, startMs: Long = 0L): Double {
        var shown = 0.0
        var t = startMs
        val step = if (toDeg >= fromDeg) 1 else -1
        var d = fromDeg
        while (true) {
            shown = Math.toDegrees(snap.angle(Math.toRadians(d.toDouble()), t))
            if (d == toDeg) break
            d += step
            t += msPerDeg
        }
        return shown
    }

    @Test
    fun aSlowTurnStopsShortOfTheAxis() {
        val snap = AxisSnap().apply { begin() }
        assertEquals(89.0, turn(snap, 75, 89, msPerDeg = 100), 1e-9)
    }

    @Test
    fun aQuickTurnLandsOnTheAxisAndHoldsThere() {
        val snap = AxisSnap().apply { begin() }
        assertEquals(90.0, turn(snap, 60, 88, msPerDeg = 8), 1e-9)
        // Then easing off inside the band keeps it on the axis.
        assertEquals(90.0, turn(snap, 88, 87, msPerDeg = 300, startMs = 1000), 1e-9)
    }

    @Test
    fun leavingTheBandLetsGo() {
        val snap = AxisSnap().apply { begin() }
        turn(snap, 60, 88, msPerDeg = 8)
        assertEquals(84.0, turn(snap, 88, 84, msPerDeg = 300, startMs = 1000), 1e-9)
    }

    @Test
    fun theCentreStaysClearOfTheChrome() {
        val r = Ruler().apply { thicknessPx = 100.0; center = Pt(500.0, 20.0) }
        r.clampCenter(0.0, 80.0, 1000.0, 800.0)
        assertEquals(Pt(500.0, 130.0), r.center)
        r.center = Pt(-40.0, 900.0)
        r.clampCenter(0.0, 80.0, 1000.0, 800.0)
        assertEquals(Pt(50.0, 750.0), r.center)
    }
}
