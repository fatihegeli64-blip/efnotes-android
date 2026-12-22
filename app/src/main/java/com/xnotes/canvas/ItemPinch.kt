package com.xnotes.canvas

import com.xnotes.core.geometry.Affine
import com.xnotes.core.geometry.Obb
import com.xnotes.core.geometry.Pt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sign

/**
 * Efnotes: two fingers on the selected stickers. The [box] grows, shrinks and turns about its own
 * middle, and that middle goes where the middle of the fingers goes, so a sticker smaller than the
 * gap between the fingers stays between them. It turns as far as the fingers do, past a full circle
 * too, but only once they mean to: a pinch that merely wavers keeps the sticker's tilt. While it
 * turns it catches on upright and each quarter turn. [tilt] is how far the picture leans to begin
 * with, [zoom] the view's and [scales] what the box may be sized by. Fingers are in viewport px,
 * the box and [transform] in content space.
 */
class ItemPinch(private val box: Obb, private val tilt: Double, private val zoom: Double, private val scales: ClosedFloatingPointRange<Double>) {
    /** The fingers have moved enough to mean it; until then nothing changes. */
    var engaged = false
        private set

    /** What to bake into the items, from how they were when the fingers landed. */
    var transform = Affine.IDENTITY
        private set

    /** [box] with [transform] done to it. */
    var result = box
        private set

    /** Caught on upright or on a quarter turn. */
    var caught = false
        private set

    private val gate = PinchGate()
    private var startGap = 1.0
    private var startMid = Pt.ZERO
    private var lastAngle = 0.0
    private var turned = 0.0 // how far the fingers have turned, unwrapped
    private var turnFrom: Double? = null // where in [turned] the box began to turn with them

    /** Two fingers are down at [a] and [b]. */
    fun start(a: Pt, b: Pt) {
        gate.start(a, b)
        measureFrom(a, b)
    }

    private fun measureFrom(a: Pt, b: Pt) {
        startGap = max(a.distanceTo(b), 1.0)
        startMid = (a + b) * 0.5
        lastAngle = atan2(b.y - a.y, b.x - a.x)
        turned = 0.0
    }

    /** The fingers are at [a] and [b] now; true once they move the box. */
    fun move(a: Pt, b: Pt): Boolean {
        val gap = a.distanceTo(b)
        if (gap < 1.0) return engaged
        if (!engaged) {
            if (!gate.passes(a, b) && !gate.twists(a, b)) return false
            // From where the fingers are, so the box does not jump by the still zone.
            engaged = true
            measureFrom(a, b)
        }
        val angle = atan2(b.y - a.y, b.x - a.x)
        turned += wrap(angle - lastAngle)
        lastAngle = angle
        if (turnFrom == null && abs(turned) > TURN_SLOP) turnFrom = TURN_SLOP * sign(turned)

        var turn = turnFrom?.let { turned - it } ?: 0.0
        caught = false
        if (turnFrom != null) {
            val quarter = round((tilt + turn) / QUARTER) * QUARTER
            if (abs(tilt + turn - quarter) <= CATCH) {
                turn = quarter - tilt
                caught = true
            }
        }
        val scale = (gap / startGap).coerceIn(scales)
        val shift = ((a + b) * 0.5 - startMid) * (1.0 / zoom)
        transform = Affine.translateBy(shift.x, shift.y)
            .compose(Affine.rotateAbout(box.center, turn))
            .compose(Affine.scaleAbout(box.center, scale, scale))
        result = Obb(box.center + shift, box.halfW * scale, box.halfH * scale, box.angle + turn)
        return true
    }

    companion object {
        private const val QUARTER = PI / 2.0

        /** How far the fingers turn before the box turns with them. */
        val TURN_SLOP = Math.toRadians(8.0)

        /** How near upright or a quarter turn the box catches on it. */
        val CATCH = Math.toRadians(4.0)

        private fun wrap(r: Double): Double = r - 2.0 * PI * round(r / (2.0 * PI))

        /**
         * Whether fingers at [a] and [b] are on [box] rather than on the page around it: either within
         * [reach] of it, or the two on either side of it. All in content space.
         */
        fun holds(box: Obb, a: Pt, b: Pt, reach: Double): Boolean {
            val near = box.grow(reach)
            return near.contains(a) || near.contains(b) || box.contains((a + b) * 0.5)
        }

        /** What a [box] may be sized by so its short side keeps [least] and its long side stays within [most]; one already past either only comes back. */
        fun scales(box: Obb, least: Double, most: Double): ClosedFloatingPointRange<Double> {
            val short = max(2.0 * min(box.halfW, box.halfH), 1e-6)
            val long = max(2.0 * max(box.halfW, box.halfH), 1e-6)
            return min(1.0, least / short)..max(1.0, most / long)
        }
    }
}
