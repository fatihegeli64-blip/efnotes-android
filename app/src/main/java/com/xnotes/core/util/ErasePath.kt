package com.xnotes.core.util

import com.xnotes.core.geometry.Pt

/** Efnotes: where along its way a moving eraser is tested, so a fast swipe leaves nothing between two of the points it was reported at. */
object ErasePath {

    /**
     * The points to test on the way from [from], tested already, through every one of [through]: no
     * two further than [step] apart along the way, and always the last. All of [through], on its own,
     * when there is no [from].
     */
    fun points(from: Pt?, through: List<Pt>, step: Double): List<Pt> {
        val last = through.lastOrNull() ?: return emptyList()
        val out = ArrayList<Pt>()
        var at = from ?: through.first().also { out += it }
        var left = step // how much further until the next point
        for (to in through) {
            var gap = at.distanceTo(to)
            while (step > 0.0 && gap >= left) {
                at += (to - at) * (left / gap)
                out += at
                gap = at.distanceTo(to)
                left = step
            }
            left -= gap
            at = to
        }
        if (out.lastOrNull() != last) out += last
        return out
    }
}
