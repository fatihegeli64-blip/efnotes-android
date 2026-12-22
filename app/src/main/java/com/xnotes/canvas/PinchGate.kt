package com.xnotes.canvas

import com.xnotes.core.geometry.Pt
import kotlin.math.abs

/**
 * When two fingers have moved enough to be a pinch. Until then the view holds still and the
 * gesture may still be a tap; once past, it moves the view and is never a tap. Both canvases and
 * [MultiFingerTap] ask it, so a gesture can never both zoom and fire a tap action.
 */
class PinchGate {
    var engaged = false
        private set
    private var startGap = 0.0
    private var startMid = Pt.ZERO
    private var startSpan = Pt.ZERO

    /** Two fingers are down at [a] and [b]: measure from here. */
    fun start(a: Pt, b: Pt) {
        engaged = false
        startGap = a.distanceTo(b)
        startMid = (a + b) * 0.5
        startSpan = b - a
    }

    /** Whether the fingers at [a] and [b] have left the still zone; once they have, it stays so. */
    fun passes(a: Pt, b: Pt): Boolean {
        if (!engaged) {
            engaged = abs(a.distanceTo(b) - startGap) > SLOP || ((a + b) * 0.5).distanceTo(startMid) > SLOP
        }
        return engaged
    }

    /**
     * Efnotes: whether the fingers at [a] and [b] have turned about each other. That moves no page,
     * so [passes] lets it by, but it turns a sticker ([ItemPinch]) and is no tap either.
     */
    fun twists(a: Pt, b: Pt): Boolean = (b - a).distanceTo(startSpan) > TWIST_SLOP

    companion object {
        /** How far (viewport px) one finger goes round the other before it counts as a turn. */
        const val TWIST_SLOP = 24.0

        /** How far (viewport px) the gap between the fingers, or their midpoint, moves before the view follows. */
        const val SLOP = 12.0
    }
}
