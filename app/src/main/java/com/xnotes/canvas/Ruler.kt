package com.xnotes.canvas

import com.xnotes.core.geometry.Geometry
import com.xnotes.core.geometry.Pt
import com.xnotes.core.model.PageSize
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Efnotes: where the ruler's bar stands ([bar], viewport px), how the ruler lies, and what holds it. */
data class RulerPose(val bar: Pt, val angleRad: Double, val lockPosition: Boolean, val lockAngle: Boolean) {
    /** How far the ruler leans from the horizontal, 0 to 90 degrees. */
    val lean: Int
        get() = Math.round(Math.toDegrees(abs(Math.IEEEremainder(angleRad, Math.PI)))).toInt()
}

/**
 * The on-screen straightedge: an **infinite band** fixed in screen space. It spans
 * the whole viewport along its length (so it has no ends), has a finite [thicknessPx],
 * and does not scroll or scale with the page; its graduations are scaled by the live
 * zoom at draw time so they always measure true content distance.
 *
 * All geometry is in **viewport pixels / radians**. Because the band is infinite,
 * hit-testing and snapping depend only on the perpendicular offset from the centre
 * line (the "across"), never on a length. Pure Kotlin (no Android, no rendering) so
 * the geometry is unit-tested on the JVM, like [ResizeMath].
 */
class Ruler {
    var visible = false
    var center = Pt(0.0, 0.0)   // a point on the centre line; the graduation origin
    var angleRad = 0.0          // 0 = horizontal, +x along the length
    var thicknessPx = 0.0
    var lockPosition = false
    var lockAngle = false
    var initialized = false     // false until first placed in a viewport

    /** Unit vector along the length. */
    fun direction(): Pt = Pt(cos(angleRad), sin(angleRad))

    /** Unit vector across the thickness (the [direction] normal). */
    fun normal(): Pt = direction().perp()

    /** Signed perpendicular offset of [v] from the centre line (+ on the [normal] side). */
    fun signedAcross(v: Pt): Double = Geometry.dot(v - center, normal())

    /** Signed distance of [v] along the band from [center] (the graduation coordinate). */
    fun along(v: Pt): Double = Geometry.dot(v - center, direction())

    /** True if [v] lies on the band body. The band is infinitely long, so only the across matters. */
    fun bodyContains(v: Pt): Boolean = abs(signedAcross(v)) <= thicknessPx / 2.0

    /**
     * Clamp [v] onto one long edge ([topSide] = the +normal edge), keeping its position
     * along the band — i.e. project perpendicularly onto that edge's infinite line.
     */
    fun projectToEdge(v: Pt, topSide: Boolean): Pt {
        val target = if (topSide) thicknessPx / 2.0 else -thicknessPx / 2.0
        return v - normal() * (signedAcross(v) - target)
    }

    /** The body quad covering the along-range [sMin]..[sMax] (distance from [center] along [direction]). */
    fun bodyQuad(sMin: Double, sMax: Double): List<Pt> {
        val d = direction()
        val n = normal() * (thicknessPx / 2.0)
        val a = center + d * sMin
        val b = center + d * sMax
        return listOf(a + n, b + n, b - n, a - n)
    }

    /**
     * Efnotes: lie along [raw] (radians). A band half turned round is the same band, so the angle stays within
     * a little past upright either way and what is written on the ruler never stands on its head.
     */
    fun turnTo(raw: Double) {
        val near = angleRad + Math.IEEEremainder(raw - angleRad, Math.PI)
        angleRad = if (near > MAX_ANGLE) near - Math.PI else if (near < -MAX_ANGLE) near + Math.PI else near
    }

    /** Efnotes: turn by [degrees], onto a whole degree. */
    fun turnBy(degrees: Int) = turnTo(Math.toRadians((Math.round(Math.toDegrees(angleRad)) + degrees).toDouble()))

    /** Efnotes: the point of the centre line nearest [center] where a bar reaching [half] each way stays inside [l]..[r] x [t]..[b]; [center] when none does. */
    fun barCenter(half: Double, l: Double, t: Double, r: Double, b: Double): Pt {
        val d = direction()
        var lo = Double.NEGATIVE_INFINITY
        var hi = Double.POSITIVE_INFINITY
        fun within(at: Double, along: Double, from: Double, to: Double) {
            if (abs(along) < 0.05) return
            val reach = half * abs(along)
            val x = (from + reach - at) / along
            val y = (to - reach - at) / along
            lo = maxOf(lo, minOf(x, y))
            hi = minOf(hi, maxOf(x, y))
        }
        within(center.x, d.x, l, r)
        within(center.y, d.y, t, b)
        return if (lo > hi) center else center + d * 0.0.coerceIn(lo, hi)
    }

    /** Keep [center] inside the clear area [l]..[r] x [t]..[b], half a band in from its edges. */
    fun clampCenter(l: Double, t: Double, r: Double, b: Double) {
        val m = thicknessPx / 2.0
        fun fit(v: Double, lo: Double, hi: Double) = if (lo > hi) (lo + hi) / 2.0 else v.coerceIn(lo, hi)
        center = Pt(fit(center.x, l + m, r - m), fit(center.y, t + m, b - m))
    }

    /** Place a sensible default ruler the first time it is shown. */
    fun placeDefault(viewportW: Double, viewportH: Double, density: Double) {
        center = Pt(viewportW / 2.0, viewportH * 0.45)
        thicknessPx = 104.0 * density
        angleRad = 0.0
        initialized = true
    }

    companion object {
        /** Magnetic pull of the horizontal/vertical orientations, in degrees. */
        const val AXIS_SNAP_DEG = 4.0

        /** Efnotes: the furthest the ruler leans before it reads the other way up, a little past upright so it does not flicker there. */
        private val MAX_ANGLE = Math.toRadians(100.0)

        /**
         * Snap [raw] (radians, any winding) to the nearest horizontal/vertical orientation
         * (0/90/180/270) when within [AXIS_SNAP_DEG]; otherwise return it unchanged.
         */
        fun snapToAxes(raw: Double): Double {
            val quarter = Math.PI / 2.0
            val nearest = Math.round(raw / quarter) * quarter
            return if (abs(raw - nearest) <= Math.toRadians(AXIS_SNAP_DEG)) nearest else raw
        }
    }
}

/**
 * The ruler's pull to horizontal and vertical, felt only by a quick turn: turned fast into the band
 * it lands on the axis and holds while inside it, turned slowly it stops at any angle (89 degrees, say).
 */
class AxisSnap {
    private var lastRaw = Double.NaN
    private var lastMs = 0L
    private var velocity = 0.0
    private var held = false

    /** A turn starts from rest. */
    fun begin() {
        lastRaw = Double.NaN
        velocity = 0.0
        held = false
    }

    /** The angle to show for the finger's [raw] angle (radians) at [timeMs]. */
    fun angle(raw: Double, timeMs: Long): Double {
        if (!lastRaw.isNaN()) {
            val dt = (timeMs - lastMs).coerceAtLeast(1L) / 1000.0
            val turned = Math.IEEEremainder(raw - lastRaw, 2.0 * Math.PI)
            velocity += (1.0 - exp(-dt / SMOOTH_S)) * (turned / dt - velocity)
        }
        lastRaw = raw
        lastMs = timeMs
        val snapped = Ruler.snapToAxes(raw)
        held = snapped != raw && (held || abs(velocity) >= Math.toRadians(QUICK_DEG_PER_S))
        return if (held) snapped else raw
    }

    private companion object {
        /** Turning at least this fast (degrees a second) into the band snaps. */
        const val QUICK_DEG_PER_S = 30.0

        /** How long (seconds) the turning speed is averaged over, so a finger's tremor never reads as quick. */
        const val SMOOTH_S = 0.08
    }
}

/** Pure unit conversions for the ruler's graduations and length readout. */
object RulerMath {
    /** Content-space pixels per centimetre at [dpi]. */
    fun contentPxPerCm(dpi: Int): Double = PageSize.mmToPx(10.0, dpi)

    /** Content-space pixel length to centimetres at [dpi]. */
    fun contentPxToCm(px: Double, dpi: Int): Double = PageSize.pxToMm(px, dpi) / 10.0

    /**
     * Centimetres spanned by a screen-fixed [viewportPx] length at [zoom]: the ruler
     * stays a constant size on screen, so the same screen span covers fewer page
     * centimetres the further you zoom in.
     */
    fun viewportLenToCm(viewportPx: Double, zoom: Double, dpi: Int): Double =
        contentPxToCm(viewportPx / zoom, dpi)

    /** Efnotes: how many millimetres apart the lines stand when a millimetre is [mmDp] on screen. */
    fun lineStep(mmDp: Double): Int = STEPS.first { it * mmDp >= MIN_LINE_GAP_DP }

    /** Efnotes: how many centimetres apart the numbers stand when a millimetre is [mmDp] on screen. */
    fun numberStep(mmDp: Double): Int = NUMBERS.first { it * 10 * mmDp >= MIN_NUMBER_GAP_DP }

    private const val MIN_LINE_GAP_DP = 2.7
    private const val MIN_NUMBER_GAP_DP = 22.0
    private val STEPS = generateSequence(listOf(1, 5, 10)) { l -> l.map { it * 10 } }.flatten()
    private val NUMBERS = generateSequence(listOf(1, 2, 5)) { l -> l.map { it * 10 } }.flatten()
}
