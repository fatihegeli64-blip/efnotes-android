package com.xnotes.canvas

import com.xnotes.core.geometry.Obb
import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TextItem
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Efnotes: what a selection wears on either canvas, a thin frame with its corners rounded, a round
 * handle on each, and under it the knob that turns it. The measures are in dp; a [dp] handed to a
 * function here is how long one is in the space it draws in.
 */
object SelectionChrome {
    /** The frame's line, and how round its corners are. */
    const val FRAME_DP = 1.2
    const val CORNER_DP = 5.0

    /** A handle from side to side, and the ring of colour round its white. */
    const val HANDLE_DP = 15.0
    const val RING_DP = 1.8

    /** The knob from side to side, how far its middle lies below the frame, and how near to that a press takes it. */
    const val KNOB_DP = 28.0
    const val ARM_DP = 31.0
    const val KNOB_HIT_DP = 18.0

    /** The line from the frame to the knob, and the one its turning arrow is drawn in. */
    const val STEM_DP = 1.8
    const val MARK_DP = 1.6

    /** The white of handles and knob, and the soft edge that lifts the knob off a white page. */
    val FILL = Rgba(255, 255, 255, 255)
    val SHADE = Rgba(0, 0, 0, 40)
    const val SHADE_DP = 0.9

    /** The frame round [box]. */
    fun frame(box: Obb, dp: Double): List<Pt> {
        val radius = (CORNER_DP * dp).coerceAtMost(minOf(box.halfW, box.halfH))
        return if (radius <= 0.0) box.corners() else TextItem.roundedRect(Rect(-box.halfW, -box.halfH, 2.0 * box.halfW, 2.0 * box.halfH), radius).map(box::localToWorld)
    }

    /** Those of [handles] that are drawn: of all eight the four corners, the sides between them being grabbed as they are. */
    fun drawn(handles: List<ResizeHandle>): List<ResizeHandle> = if (handles.size == 8) handles.filter { it.id in CORNERS } else handles

    private val CORNERS = setOf(HandleId.TL, HandleId.TR, HandleId.BL, HandleId.BR)

    /** The turning arrow on a knob at [c]: most of a ring, and its head. */
    fun turnMark(c: Pt, dp: Double): List<List<Pt>> {
        val r = 5.2 * dp
        fun at(degrees: Double) = (degrees * PI / 180.0).let { Pt(c.x + r * cos(it), c.y + r * sin(it)) }
        val tip = at(-38.0)
        return listOf(
            (0..28).map { at(-38.0 - 290.0 * it / 28.0) },
            listOf(Pt(tip.x, tip.y - 0.66 * r), tip, Pt(tip.x - 0.66 * r, tip.y)),
        )
    }

    /** What a menu beside a selection keeps clear of: its [bounds] on screen with the handles on them, and the [knob] wherever a turn has brought it. */
    fun cover(bounds: Rect, knob: Pt?, dp: Double): Rect {
        val out = HANDLE_DP / 2.0 * dp
        var top = bounds.top - out
        var bottom = bounds.bottom + out
        if (knob != null) {
            top = minOf(top, knob.y - KNOB_DP / 2.0 * dp)
            bottom = maxOf(bottom, knob.y + KNOB_DP / 2.0 * dp)
        }
        return Rect(bounds.left, top, bounds.w, bottom - top)
    }
}
