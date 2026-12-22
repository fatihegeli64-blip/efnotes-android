package com.xnotes.canvas

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The shape of a turning leaf: paper wound over a roller that travels from the leaf's free edge to
 * its spine. Short of the roller the leaf still lies flat with its face up, over it the paper bends,
 * and past it the back of the leaf lies face up. The roller leans toward the corner the leaf was
 * taken by, so that corner lifts first, and it thins and straightens as the leaf comes to rest.
 *
 * Only geometry: the view hands [front] and [back] to the canvas as bitmap meshes. Everything is in
 * the units of the leaf's place on screen.
 */
internal class LeafCurl {
    /** Mesh vertices (x, y pairs) and shades of the leaf's face, for its bitmap as it lies at rest. */
    val front = FloatArray((COLS + 1) * (ROWS + 1) * 2)
    val frontShade = IntArray((COLS + 1) * (ROWS + 1))

    /** The same for the leaf's back, for its bitmap as it lies once the leaf is turned. */
    val back = FloatArray((COLS + 1) * (ROWS + 1) * 2)
    val backShade = IntArray((COLS + 1) * (ROWS + 1))

    /** Where the paper turns out of sight: its outermost line, top to bottom, [RIM] + 1 points. */
    val rim = FloatArray((RIM + 1) * 2)

    /** The outline of the back that shows, from the rim along one edge, the free edge and the other edge back to it. */
    val edge = FloatArray(EDGE_POINTS * 2)

    /** How high the back lies over the book. */
    var height = 0f; private set

    /**
     * How far the bend stands off the book, 0 lying flat to 1 clear of it. Its shading and shadows go
     * by this: kept whole to the end, they would close up into a dark line and vanish with the turn.
     */
    var lift = 0f; private set

    private var w = 0.0
    private var h = 0.0
    private var spine = 0.0
    private var top = 0.0
    private var side = 1.0
    private var far = 1.0

    // The roller: its radius, the way it winds (outward and toward the corner taken), and how much
    // paper has gone over it at that corner.
    private var radius = 0.0
    private var nu = 1.0
    private var nv = 0.0
    private var corner = 0.0
    private var wound = 0.0

    private var outX = 0.0
    private var outY = 0.0
    private var outAngle = 0.0

    /**
     * Shape the leaf that rests at [left]..[right] and folds about its left edge ([side] 1) or its
     * right one (-1), [p] (0..1) of the way over, taken [grip] of the way down its free edge.
     */
    fun shape(left: Float, top: Float, right: Float, bottom: Float, side: Int, p: Double, grip: Double) {
        w = (right - left).toDouble()
        h = (bottom - top).toDouble()
        this.side = side.toDouble()
        this.top = top.toDouble()
        spine = (if (side > 0) left else right).toDouble()
        far = max(w, h) * CAMERA
        val t = p.coerceIn(0.0, 1.0)

        // Taken by its middle, a sheet still gives a little more at the corner nearer the finger.
        val pull = ((grip.coerceIn(0.0, 1.0) - 0.5) * 2.0).let { if (it < 0.0) it.coerceAtMost(-0.3) else it.coerceAtLeast(0.3) }
        val lean = LEAN * pull * (1.0 - t).pow(1.3)
        nu = cos(lean)
        nv = sin(lean)
        corner = if (nv >= 0.0) h else 0.0
        // The roller never reaches past the spine, where the leaf is bound.
        val room = max(0.0, (w * nu - t * w / nu) * 2.0 / PI)
        val full = w * RADIUS * sqrt(sin(PI * t.coerceAtMost(0.5)))
        radius = softMin(full, room)
        // Wound this far, the free edge lies at w(1 - 2p) from the spine: it keeps up with the finger.
        wound = t * w / nu + PI * radius / 2.0
        height = (2.0 * radius).toFloat()
        lift = (2.0 * radius / (w * LANDING)).coerceIn(0.0, 1.0).let { it * it * (3.0 - 2.0 * it) }.toFloat()

        for (j in 0..ROWS) {
            val v = h * j / ROWS
            for (i in 0..COLS) {
                val at = j * (COLS + 1) + i
                val a = i.toDouble() / COLS
                val rest = if (side > 0) a else 1.0 - a
                place(min01(rest) * w, v, face = true)
                put(front, at)
                frontShade[at] = grey(faceLight(outAngle))
                // Turned, the leaf lies on the other side, so its back runs the other way.
                place(min01(1.0 - rest) * w, v, face = false)
                put(back, at)
                backShade[at] = grey(backLight(outAngle, t))
            }
        }

        for (k in 0..RIM) {
            val v = h * k / RIM
            place(0.0, v, face = false)
            put(rim, k)
        }
        var n = 0
        for (k in 0..SIDE_POINTS) { place(w * k / SIDE_POINTS, 0.0, face = false); put(edge, n++) }
        for (k in 1..FREE_POINTS) { place(w, h * k / FREE_POINTS, face = false); put(edge, n++) }
        for (k in 1..SIDE_POINTS) { place(w - w * k / SIDE_POINTS, h, face = false); put(edge, n++) }
    }

    /**
     * The shade the bend casts on the page being uncovered: a strip along the [rim], from [under] the
     * paper to [reach] past it, into [out] as a mesh of 1 x [RIM] cells for a bitmap fading rightward.
     */
    fun rimStrip(under: Float, reach: Float, out: FloatArray) = strip(rim, RIM + 1, side.toFloat(), under, reach, out)

    /** The same round the [edge] of the lifted back, which casts on what still lies under it. */
    fun edgeStrip(under: Float, reach: Float, out: FloatArray) = strip(edge, EDGE_POINTS, -side.toFloat(), under, reach, out)

    private fun strip(line: FloatArray, count: Int, turn: Float, under: Float, reach: Float, out: FloatArray) {
        for (k in 0 until count) {
            // The line's way here, over points that stand apart; where it is all one point it casts nothing.
            var a = k
            var b = k
            while (a > 0 && together(line, a, k)) a--
            while (b < count - 1 && together(line, b, k)) b++
            val dx = line[b * 2] - line[a * 2]
            val dy = line[b * 2 + 1] - line[a * 2 + 1]
            val len = hypot(dx, dy)
            val nx = if (len < 1e-3f) 0f else dy / len * turn
            val ny = if (len < 1e-3f) 0f else -dx / len * turn
            val x = line[k * 2]
            val y = line[k * 2 + 1]
            out[k * 4] = x - nx * under
            out[k * 4 + 1] = y - ny * under
            out[k * 4 + 2] = x + nx * reach
            out[k * 4 + 3] = y + ny * reach
        }
    }

    private fun together(p: FloatArray, a: Int, b: Int): Boolean =
        abs(p[a * 2] - p[b * 2]) + abs(p[a * 2 + 1] - p[b * 2 + 1]) < 0.5f

    /** How much of the paper at ([u], [v]) has gone past the line the roller stands on. */
    private fun past(u: Double, v: Double): Double = (u - w) * nu + (v - corner) * nv + wound

    /**
     * Where the paper at [u] from the spine and [v] down it is now. Its [face] ends and its back
     * begins at the rim; a point on the wrong side of it is drawn back to the rim, along its row,
     * or to where the rim meets the free edge.
     */
    private fun place(u: Double, v: Double, face: Boolean) {
        val quarter = PI * radius / 2.0
        var pu = u
        var pv = v
        val d = past(u, v)
        if (face && d > quarter) {
            pu = max(0.0, u - (d - quarter) / nu)
        } else if (!face && d < quarter) {
            pu = u + (quarter - d) / nu
            if (pu > w) {
                pu = w
                if (abs(nv) > 1e-6) pv = (corner + (quarter - wound) / nv).coerceIn(0.0, h)
            }
        }
        val s = past(pu, pv)
        var along = s
        var z = 0.0
        outAngle = 0.0
        if (s > 0.0) {
            if (radius < 1e-6) {
                along = -s
                outAngle = PI
            } else {
                val angle = s / radius
                if (angle < PI) {
                    along = radius * sin(angle)
                    z = radius * (1.0 - cos(angle))
                    outAngle = angle
                } else {
                    along = -(s - PI * radius)
                    z = 2.0 * radius
                    outAngle = PI
                }
            }
        }
        val x = pu + (along - s) * nu
        val y = pv + (along - s) * nv
        // Seen from above the middle of the open book, what is nearer looks larger.
        val near = far / (far - z)
        outX = spine + side * x * near
        outY = top + h / 2.0 + (y - h / 2.0) * near
    }

    private fun put(into: FloatArray, at: Int) {
        into[at * 2] = outX.toFloat()
        into[at * 2 + 1] = outY.toFloat()
    }

    /** The face darkens as it rises into the bend. */
    private fun faceLight(angle: Double): Double = 1.0 - 0.34 * lift * sin(angle.coerceAtMost(PI / 2)).pow(2.0)

    /** The back comes out of the bend dark, catches the light over its crest and lies a touch dimmer until it lands. */
    private fun backLight(angle: Double, t: Double): Double {
        val k = ((angle - PI / 2) / (PI / 2)).coerceIn(0.0, 1.0)
        val rise = sin(k * PI / 2).pow(0.8)
        val settled = 1.0 - 0.05 * (1.0 - t) * k * k
        return (1.0 - 0.38 * lift * (1.0 - rise)) * settled
    }

    private fun grey(light: Double): Int {
        val c = (light * 255).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (c shl 16) or (c shl 8) or c
    }

    private fun min01(x: Double) = x.coerceIn(0.0, 1.0)

    /** The lesser of two lengths, rounded where they cross so the roller's size never kinks. */
    private fun softMin(a: Double, b: Double): Double =
        if (a <= 0.0 || b <= 0.0) 0.0 else (a.pow(-4.0) + b.pow(-4.0)).pow(-0.25)

    companion object {
        const val COLS = 48
        const val ROWS = 16
        const val RIM = 12
        private const val SIDE_POINTS = 16
        private const val FREE_POINTS = 12
        const val EDGE_POINTS = SIDE_POINTS * 2 + FREE_POINTS + 1

        /** The roller's radius at its widest, as a share of the leaf's width. */
        const val RADIUS = 0.15

        /** A bend lower than this share of the leaf's width is coming to lie, or has only begun to rise. */
        const val LANDING = 0.05

        /** How far the roller leans (radians) when a leaf is taken by its very corner. */
        const val LEAN = 0.3

        /** The eye's distance from the book, in leaf heights. */
        private const val CAMERA = 3.0
    }
}
