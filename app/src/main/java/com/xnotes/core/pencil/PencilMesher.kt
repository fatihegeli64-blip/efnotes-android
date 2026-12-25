package com.xnotes.core.pencil

import com.xnotes.core.infinite.MeshBuilder
import com.xnotes.core.infinite.MeshData
import com.xnotes.core.infinite.StrokeTessellator
import com.xnotes.core.model.Rgba
import com.xnotes.core.stroke.RibbonPoints
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sin

/**
 * Efnotes: a pencil stroke as triangles, for the front buffer and the infinite canvas.
 *
 * Unlike flat ink, whose pieces may lie over each other freely, pencil marks darken where they do, so the
 * pieces here only meet: a quad to a segment, a wedge on the outer side of a turn, half a disc at each end.
 * Every vertex lies on the ribbon's rim, its offset from the middle as long as the ribbon is wide there, so
 * how far out a pixel lies is the length of the offset over that width. Its colour's alpha is the pressure.
 */
object PencilMesher {

    /** Turns up to this, in radians, are shared by the two quads that meet there instead of filled. */
    private const val SHARED_TURN = 0.18

    private const val SAME = 1e-6

    /**
     * The [count] points of [g] starting at [from], in [color]. A run that starts past the stroke's first point
     * takes up from the run before it; only one that is [last] closes the stroke's end.
     */
    fun mesh(g: RibbonPoints, from: Int, count: Int, last: Boolean, lead: PencilLead, color: Rgba, tolerance: Double): MeshData {
        if (count <= 0) return MeshData.EMPTY
        return Mesh(g, lead, color.toArgb() and 0xFFFFFF, tolerance).run(from, count, last)
    }

    private class Mesh(val g: RibbonPoints, val lead: PencilLead, val rgb: Int, val tolerance: Double) {
        private val b = MeshBuilder()
        private var colors = IntArray(64)

        fun run(from: Int, count: Int, last: Boolean): MeshData {
            val end = from + count - 1
            var i = from
            // The direction the stroke came in by, for a run that takes up from another.
            var hasBefore = false
            var bx = 0.0
            var by = 0.0
            if (from > 0) {
                var k = from - 1
                while (k >= 0 && !hasBefore) {
                    val dx = g.cx(from) - g.cx(k)
                    val dy = g.cy(from) - g.cy(k)
                    val l = hypot(dx, dy)
                    if (l > SAME) {
                        bx = dx / l
                        by = dy / l
                        hasBefore = true
                    }
                    k--
                }
            }
            var left = -1
            var right = -1
            while (i < end) {
                val n = next(i, end)
                if (n < 0) break
                val dx = g.cx(n) - g.cx(i)
                val dy = g.cy(n) - g.cy(i)
                val l = hypot(dx, dy)
                val ux = dx / l
                val uy = dy / l
                if (left < 0) {
                    // The run's first quad: an end of the stroke, or the outer side of the turn the last run left open.
                    if (hasBefore) wedge(i, bx, by, ux, uy) else arc(i, -uy, ux, PI)
                    left = rim(i, -uy, ux)
                    right = rim(i, uy, -ux)
                }
                val after = next(n, end)
                val turn = if (after < 0) 0.0 else {
                    val vx = g.cx(after) - g.cx(n)
                    val vy = g.cy(after) - g.cy(n)
                    atan2(ux * vy - uy * vx, ux * vx + uy * vy)
                }
                if (after >= 0 && abs(turn) <= SHARED_TURN) {
                    val (nx, ny) = turned(-uy, ux, turn / 2)
                    val l2 = rim(n, nx, ny)
                    val r2 = rim(n, -nx, -ny)
                    quad(left, right, l2, r2)
                    left = l2
                    right = r2
                } else {
                    val l2 = rim(n, -uy, ux)
                    val r2 = rim(n, uy, -ux)
                    quad(left, right, l2, r2)
                    if (after >= 0) {
                        val (vx, vy) = turned(ux, uy, turn)
                        wedge(n, ux, uy, vx, vy)
                        left = rim(n, -vy, vx)
                        right = rim(n, vy, -vx)
                    } else if (last) arc(n, uy, -ux, PI)
                }
                i = n
            }
            // A tap, or a pen held still: one dot.
            if (left < 0 && last && !hasBefore) arc(from, 1.0, 0.0, 2 * PI)
            val m = b.build()
            return if (m.isEmpty) MeshData.EMPTY else MeshData(m.positions, m.offsets, m.indices, colors.copyOf(m.vertexCount))
        }

        /** The first point after [i], up to [end], that is not where [i] is; -1 without one. */
        private fun next(i: Int, end: Int): Int {
            for (k in i + 1..end) if (hypot(g.cx(k) - g.cx(i), g.cy(k) - g.cy(i)) > SAME) return k
            return -1
        }

        private fun rim(i: Int, nx: Double, ny: Double): Int {
            val r = g.hw(i)
            val v = b.vertex(g.cx(i) + r * nx, g.cy(i) + r * ny, r * nx, r * ny)
            if (v >= colors.size) colors = colors.copyOf(colors.size * 2)
            colors[v] = ((lead.press(r.toFloat()) * 255f + 0.5f).toInt() shl 24) or rgb
            return v
        }

        private fun quad(l0: Int, r0: Int, l1: Int, r1: Int) {
            b.triangle(l0, r0, r1)
            b.triangle(l0, r1, l1)
        }

        /** The rim of point [i]'s disc from [nx], [ny] round by [sweep], filled across. */
        private fun arc(i: Int, nx: Double, ny: Double, sweep: Double) {
            val steps = steps(i, sweep)
            val first = rim(i, nx, ny)
            var prev = first
            for (k in 1..steps) {
                val (x, y) = turned(nx, ny, sweep * k / steps)
                val v = rim(i, x, y)
                if (k > 1) b.triangle(first, prev, v)
                prev = v
            }
        }

        /** The outer side of the turn at point [i], from the direction [ax], [ay] to [cx], [cy], filled from the rim across it. */
        private fun wedge(i: Int, ax: Double, ay: Double, cx: Double, cy: Double) {
            val turn = atan2(ax * cy - ay * cx, ax * cx + ay * cy)
            if (abs(turn) < 1e-4) return
            // The rim lies to the left of the way the line goes when it turns right, and the other way about.
            val side = -sign(turn)
            val nx = -ay * side
            val ny = ax * side
            val steps = steps(i, turn)
            val (mx, my) = turned(nx, ny, turn / 2)
            val across = rim(i, -mx, -my)
            var prev = rim(i, nx, ny)
            for (k in 1..steps) {
                val (x, y) = turned(nx, ny, turn * k / steps)
                val v = rim(i, x, y)
                b.triangle(across, prev, v)
                prev = v
            }
        }

        private fun steps(i: Int, sweep: Double): Int =
            ceil(StrokeTessellator.circleSegments(g.hw(i), tolerance) * abs(sweep) / (2 * PI)).toInt().coerceAtLeast(1)

        private fun turned(x: Double, y: Double, by: Double): Pair<Double, Double> {
            val c = cos(by)
            val s = sin(by)
            return x * c - y * s to x * s + y * c
        }
    }
}
