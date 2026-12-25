package com.xnotes.core.pencil

import com.xnotes.core.geometry.Rect
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Content to device pixels: `X = a*x + c*y + e`, `Y = b*x + d*y + f`. */
class PencilView(val a: Double, val b: Double, val c: Double, val d: Double, val e: Double, val f: Double) {
    /** Device pixels per content pixel. */
    val scale: Double = sqrt(abs(a * d - b * c))

    /** The device box round [r]. */
    fun map(r: Rect): Rect {
        var x0 = Double.MAX_VALUE
        var y0 = Double.MAX_VALUE
        var x1 = -Double.MAX_VALUE
        var y1 = -Double.MAX_VALUE
        for (k in 0 until 4) {
            val x = if (k and 1 == 0) r.left else r.right
            val y = if (k and 2 == 0) r.top else r.bottom
            val dx = a * x + c * y + e
            val dy = b * x + d * y + f
            x0 = min(x0, dx)
            y0 = min(y0, dy)
            x1 = max(x1, dx)
            y1 = max(y1, dy)
        }
        return Rect(x0, y0, x1 - x0, y1 - y0)
    }

    fun same(o: PencilView): Boolean = a == o.a && b == o.b && c == o.c && d == o.d && e == o.e && f == o.f
}

/**
 * Efnotes: a pencil stroke worked out pixel by pixel, in small squares of the device's own pixels so
 * a long line costs what it covers and not the box around it.
 *
 * Every pixel remembers the pass of the stroke that marks it most, so a line crossing itself, or
 * drawn in two runs, is no darker where it meets itself. Separate strokes do darken each other: each
 * is laid over the page on its own.
 *
 * One stroke and one thread at a time: [begin], any number of [add], then [resolve].
 */
class PencilRaster {

    /** Where the finished squares go: the alpha of [w] by [h] device pixels at [x], [y], from the start of an array
     *  [SQUARE] wide whose other pixels are bare. The array is used again for the next square. */
    fun interface Sink {
        fun square(x: Int, y: Int, w: Int, h: Int, alpha: ByteArray)
    }

    private lateinit var view: PencilView
    private lateinit var lead: PencilLead

    /** Samples along a device pixel's side; a thin line is worked out finer than the screen and averaged. */
    var fine = 1
        private set
    private var level = 0

    /** Samples along a square's side. */
    private var side = SQUARE

    // The squares the stroke may touch, in whole squares of the device.
    private var left = 0
    private var top = 0
    private var cols = 0
    private var rows = 0
    private var slotOf = IntArray(0)
    private val squares = ArrayList<IntArray>()
    private var used = 0
    private var indexOf = IntArray(16)
    private var changed = BooleanArray(16)

    /** The touched part of each square, in samples: left, top, right, bottom. */
    private var reach = IntArray(64)

    private val alpha = ByteArray(SQUARE * SQUARE)

    /** Whether the square at [index] has been touched. */
    fun touched(index: Int): Boolean = index in slotOf.indices && slotOf[index] >= 0

    /**
     * What of [bounds] (content) shows in [clip] (device pixels) through [view], cut into bands of so many
     * squares, so a scribble over a whole page never needs all of it in memory at once.
     */
    inline fun bands(view: PencilView, bounds: Rect, clip: Rect, each: (Rect) -> Unit) {
        val all = view.map(bounds).outset(1.0)
        val x0 = max(all.left, clip.left)
        val y0 = max(all.top, clip.top)
        val x1 = min(all.right, clip.right)
        val y1 = min(all.bottom, clip.bottom)
        if (!(x1 > x0) || !(y1 > y0)) return
        val across = ceil((x1 - x0) / SQUARE).toInt() + 1
        val tall = max(BAND_SQUARES / across, 1) * SQUARE
        var top = y0
        while (top < y1) {
            // Cut on the squares' own edges, so no square is worked out twice.
            val end = min((floor(top / SQUARE) * SQUARE) + tall, y1)
            each(Rect(x0, top, x1 - x0, end - top))
            top = end
        }
    }

    /** Start on a stroke seen through [view], of which only what falls in [area] (device pixels) is wanted. False when that is nothing. */
    fun begin(view: PencilView, lead: PencilLead, area: Rect): Boolean {
        used = 0
        cols = 0
        rows = 0
        if (!(area.w > 0.0) || !(area.h > 0.0)) return false
        if (abs(area.left) > FAR || abs(area.top) > FAR || abs(area.right) > FAR || abs(area.bottom) > FAR) return false
        this.view = view
        this.lead = lead
        fine = fineness(view.scale, lead.thinnest)
        side = SQUARE * fine
        level = PencilGrain.levelFor(view.scale * fine)
        left = floor(area.left / SQUARE).toInt()
        top = floor(area.top / SQUARE).toInt()
        cols = ceil(area.right / SQUARE).toInt() - left
        rows = ceil(area.bottom / SQUARE).toInt() - top
        val n = cols.toLong() * rows
        if (n <= 0L || n > MAX_SQUARES) {
            cols = 0
            return false
        }
        if (slotOf.size < n) slotOf = IntArray(n.toInt())
        slotOf.fill(-1, 0, n.toInt())
        return true
    }

    /** Let go of what only a big stroke needed. */
    fun trim() {
        val keep = KEPT / (side * side)
        while (squares.size > keep) squares.removeAt(squares.size - 1)
        used = 0
        cols = 0
    }

    /** The device pixels the stroke touched, or null when there are none. */
    fun reached(): Rect? {
        var x0 = Int.MAX_VALUE
        var y0 = Int.MAX_VALUE
        var x1 = Int.MIN_VALUE
        var y1 = Int.MIN_VALUE
        for (slot in 0 until used) resolved(slot) { _, x, y, w, h ->
            x0 = min(x0, x)
            y0 = min(y0, y)
            x1 = max(x1, x + w)
            y1 = max(y1, y + h)
        }
        return if (x1 <= x0) null else Rect(x0.toDouble(), y0.toDouble(), (x1 - x0).toDouble(), (y1 - y0).toDouble())
    }

    /**
     * Lay the [count] points of a ribbon starting at [from]; runs of one stroke may share a point. A square
     * [under] has already is carried on from as it left it, so what comes out is the two together.
     *
     * Returns the last point laid. That is the ribbon's last, unless it is still [growing] and the last few are too
     * close to say anything yet; what comes next starts from the one returned, just as if they had come together.
     */
    fun add(
        centers: FloatArray, radii: FloatArray, from: Int, count: Int, under: PencilRaster? = null, growing: Boolean = false,
    ): Int {
        if (count <= 0 || cols == 0) return from
        var laid = from
        val s = view.scale * fine
        var ax = sampleX(centers, from)
        var ay = sampleY(centers, from)
        var ar = (radii[from] * s).toFloat()
        var ap = lead.press(radii[from])
        val last = from + count - 1
        if (count == 1) {
            if (!growing) segment(ax, ay, ar, ap, ax, ay, ar, ap, under)
            return laid
        }
        for (i in from + 1..last) {
            val bx = sampleX(centers, i)
            val by = sampleY(centers, i)
            val br = (radii[i] * s).toFloat()
            // Points closer than the lead is wide say nothing new, and each would be worked out over the same pixels.
            if (i < last || growing) {
                val dx = bx - ax
                val dy = by - ay
                val step = max(MIN_STEP, STEP_SHARE * br)
                if (dx * dx + dy * dy < step * step) continue
            }
            val bp = lead.press(radii[i])
            segment(ax, ay, ar, ap, bx, by, br, bp, under)
            ax = bx
            ay = by
            ar = br
            ap = bp
            laid = i
        }
        return laid
    }

    private fun sampleX(c: FloatArray, i: Int) = ((view.a * c[2 * i] + view.c * c[2 * i + 1] + view.e) * fine).toFloat()

    private fun sampleY(c: FloatArray, i: Int) = ((view.b * c[2 * i] + view.d * c[2 * i + 1] + view.f) * fine).toFloat()

    private fun segment(
        ax: Float, ay: Float, ar: Float, ap: Float,
        bx: Float, by: Float, br: Float, bp: Float,
        under: PencilRaster?,
    ) {
        // Thinner than a sample, a line is drawn a sample wide and that much fainter.
        val r0 = max(ar, THINNEST)
        val r1 = max(br, THINNEST)
        val r = max(r0, r1)
        val x0 = floor(min(ax, bx) - r).toInt()
        val x1 = ceil(max(ax, bx) + r).toInt()
        val y0 = floor(min(ay, by) - r).toInt()
        val y1 = ceil(max(ay, by) + r).toInt()
        val c0 = max(Math.floorDiv(x0, side), left)
        val c1 = min(Math.floorDiv(x1, side), left + cols - 1)
        val q0 = max(Math.floorDiv(y0, side), top)
        val q1 = min(Math.floorDiv(y1, side), top + rows - 1)
        for (row in q0..q1) for (col in c0..c1) {
            val slot = slotAt(row - top, col - left, under)
            fill(
                squares[slot], slot, col * side, row * side, x0, y0, x1, y1,
                ax, ay, r0, ap, ar / r0, bx - ax, by - ay, r1 - r0, bp - ap, br / r1 - ar / r0,
            )
        }
    }

    private fun slotAt(row: Int, col: Int, under: PencilRaster?): Int {
        val index = row * cols + col
        val has = slotOf[index]
        if (has >= 0) return has
        val slot = used++
        if (slot == squares.size) squares.add(IntArray(side * side))
        if (squares[slot].size < side * side) squares[slot] = IntArray(side * side)
        if (indexOf.size <= slot) {
            indexOf = indexOf.copyOf(indexOf.size * 2)
            changed = changed.copyOf(changed.size * 2)
        }
        if (reach.size < 4 * slot + 4) reach = reach.copyOf(reach.size * 2)
        slotOf[index] = slot
        indexOf[slot] = index
        changed[slot] = false
        val below = if (under != null && under.touched(index)) under.slotOf[index] else -1
        if (below >= 0) {
            under!!.squares[below].copyInto(squares[slot], 0, 0, side * side)
            under.reach.copyInto(reach, 4 * slot, 4 * below, 4 * below + 4)
        } else {
            squares[slot].fill(BARE, 0, side * side)
            reach[4 * slot] = side
            reach[4 * slot + 1] = side
            reach[4 * slot + 2] = 0
            reach[4 * slot + 3] = 0
        }
        return slot
    }

    /**
     * One stretch of the lead over one square. A sample is how dark such a mark comes out on the whole, in
     * the top bits, and below it how near the middle it lies, the pressure and the faintness, so keeping the
     * darkest pass is keeping the greater number.
     */
    private fun fill(
        out: IntArray, slot: Int, ox: Int, oy: Int, bx0: Int, by0: Int, bx1: Int, by1: Int,
        ax: Float, ay: Float, r0: Float, p0: Float, f0: Float,
        dx: Float, dy: Float, dr: Float, dp: Float, df: Float,
    ) {
        val x0 = max(bx0 - ox, 0)
        val x1 = min(bx1 - ox, side - 1)
        val y0 = max(by0 - oy, 0)
        val y1 = min(by1 - oy, side - 1)
        if (x1 < x0 || y1 < y0) return
        val l2 = dx * dx + dy * dy
        val inv = if (l2 > 1e-9f) 1f / l2 else 0f
        val even = abs(dr) < 1e-4f
        val invR2 = 1f / (r0 * r0)
        var hit = false
        for (y in y0..y1) {
            val py = oy + y + 0.5f - ay
            val base = y * side
            val along = py * dy
            for (x in x0..x1) {
                val px = ox + x + 0.5f - ax
                var t = (px * dx + along) * inv
                if (t < 0f) t = 0f else if (t > 1f) t = 1f
                val ex = px - t * dx
                val ey = py - t * dy
                val u2 = if (even) (ex * ex + ey * ey) * invR2 else {
                    val r = r0 + dr * t
                    (ex * ex + ey * ey) / (r * r)
                }
                if (u2 >= 1f) continue
                val near = 255 - (u2 * 256f).toInt()
                val p = ((p0 + dp * t) * 255f + 0.5f).toInt()
                val key = ((DARK[((p shr 2) shl 8) or near].toInt() and 0xFF) shl 23) or
                    (near shl 15) or (p shl 7) or ((f0 + df * t) * FAINT + 0.5f).toInt()
                if (key <= out[base + x]) continue
                out[base + x] = key
                hit = true
            }
        }
        if (!hit) return
        changed[slot] = true
        val at = 4 * slot
        if (x0 < reach[at]) reach[at] = x0
        if (y0 < reach[at + 1]) reach[at + 1] = y0
        if (x1 + 1 > reach[at + 2]) reach[at + 2] = x1 + 1
        if (y1 + 1 > reach[at + 3]) reach[at + 3] = y1 + 1
    }

    /** Hand over every square touched. */
    fun resolve(sink: Sink) {
        for (slot in 0 until used) resolveSlot(slot, sink)
    }

    /** Hand over the square at [index], if it was touched. */
    fun resolve(index: Int, sink: Sink) {
        if (touched(index)) resolveSlot(slotOf[index], sink)
    }

    /** The index of each square touched since the last call. */
    fun takeChanged(each: (Int) -> Unit) {
        for (slot in 0 until used) if (changed[slot]) {
            changed[slot] = false
            each(indexOf[slot])
        }
    }

    private fun resolveSlot(slot: Int, sink: Sink) = resolved(slot) { index, x, y, w, h ->
        val ox = (left + index % cols) * SQUARE
        val oy = (top + index / cols) * SQUARE
        alpha.fill(0)
        shade(squares[slot], ox, oy, x - ox, y - oy, x - ox + w, y - oy + h)
        sink.square(x, y, w, h, alpha)
    }

    /** The touched part of the square in [slot], in device pixels. */
    private inline fun resolved(slot: Int, then: (index: Int, x: Int, y: Int, w: Int, h: Int) -> Unit) {
        val at = 4 * slot
        if (reach[at] >= reach[at + 2]) return
        val index = indexOf[slot]
        val x0 = reach[at] / fine
        val y0 = reach[at + 1] / fine
        val x1 = (reach[at + 2] + fine - 1) / fine
        val y1 = (reach[at + 3] + fine - 1) / fine
        then(index, (left + index % cols) * SQUARE + x0, (top + index / cols) * SQUARE + y0, x1 - x0, y1 - y0)
    }

    /** Turn a square's samples into the alpha of its device pixels [x0], [y0] to [x1], [y1], from the array's start. */
    private fun shade(from: IntArray, ox: Int, oy: Int, x0: Int, y0: Int, x1: Int, y1: Int) {
        val paper = PencilGrain.levels[level]
        val size = PencilGrain.SIZE shr level
        val mask = size - 1
        // Samples back to the page, in the grain's texels, kept inside one tile so a far page is as exact as a near one.
        val det = view.a * view.d - view.b * view.c
        val texels = PencilGrain.PER_PX.toDouble() / (1 shl level)
        val k = texels / det / fine
        val ux = (view.d * k * FIX).toLong().toInt()
        val uy = (-view.b * k * FIX).toLong().toInt()
        val vx = (-view.c * k * FIX).toLong().toInt()
        val vy = (view.a * k * FIX).toLong().toInt()
        val sx = ox * fine + 0.5 - view.e * fine
        val sy = oy * fine + 0.5 - view.f * fine
        val u0 = (view.d * sx - view.c * sy) * k - 0.5
        val v0 = (-view.b * sx + view.a * sy) * k - 0.5
        val u00 = ((u0 - floor(u0 / size) * size) * FIX).toInt()
        val v00 = ((v0 - floor(v0 / size) * size) * FIX).toInt()
        val share = 255f / (FAINT * fine * fine)
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                var sum = 0f
                for (j in 0 until fine) {
                    val yy = y * fine + j
                    var at = yy * side + x * fine
                    var u = u00 + yy * vx + x * fine * ux
                    var v = v00 + yy * vy + x * fine * uy
                    for (i in 0 until fine) {
                        val key = from[at++]
                        if (key != BARE) {
                            val iu = u shr 16
                            val iv = v shr 16
                            val fu = (u shr 8) and 0xFF
                            val fv = (v shr 8) and 0xFF
                            val r0 = (iv and mask) * size
                            val r1 = ((iv + 1) and mask) * size
                            val c0 = iu and mask
                            val c1 = (iu + 1) and mask
                            val h0 = (paper[r0 + c0].toInt() and 0xFF) * (256 - fu) + (paper[r0 + c1].toInt() and 0xFF) * fu
                            val h1 = (paper[r1 + c0].toInt() and 0xFF) * (256 - fu) + (paper[r1 + c1].toInt() and 0xFF) * fu
                            val height = h0 * (256 - fv) + h1 * fv
                            val p = (key shr 7) and 0xFF
                            val side = SIDES[(key shr 15) and 0xFF]
                            val reach = REACHES[p] * (PencilLead.SIDE_REACH + (1 - PencilLead.SIDE_REACH) * side)
                            val d = ((reach + PencilLead.SOFTNESS / 2) * HEIGHTS - height) * TO_COVER
                            if (d > 0f) {
                                val cover = if (d >= 1f) 1f else d * d * (3 - 2 * d)
                                val fade = side * PencilLead.SIDE_FADE
                                sum += cover * WEIGHTS[p] * (if (fade < 1f) fade else 1f) * (key and 0x7F)
                            }
                        }
                        u += ux
                        v += uy
                    }
                }
                alpha[(y - y0) * SQUARE + x - x0] = (sum * share + 0.5f).toInt().toByte()
            }
        }
    }

    companion object {
        /** Device pixels along a square's side. */
        const val SQUARE = 32

        /** Squares a stroke is worked out in at a time, and samples kept for the next one. */
        const val BAND_SQUARES = 512
        private const val KEPT = 1 shl 20

        private const val MAX_FINE = 4

        /** Samples a content pixel is worked out in at least, and samples the thinnest line's half-width gets. */
        private const val FINE_RES = 2.0
        private const val FINE_HALF_WIDTH = 1.5

        /** Samples along a device pixel's side at [scale] device pixels per content pixel, for a line [thinnest] content pixels to a side. */
        fun fineness(scale: Double, thinnest: Double): Int {
            val byGrain = ceil(FINE_RES / scale - 1e-6)
            val byLine = if (thinnest > 0.0) ceil(FINE_HALF_WIDTH / (thinnest * scale) - 1e-6) else 1.0
            return max(byGrain, byLine).coerceIn(1.0, MAX_FINE.toDouble()).toInt()
        }

        private const val BARE = 0
        private const val THINNEST = 0.6f
        private const val MIN_STEP = 0.5f
        private const val STEP_SHARE = 0.25f

        /** Past this many device pixels, or this many squares, a stroke is not one a screen shows. */
        private const val FAR = 1e6
        private const val MAX_SQUARES = 1L shl 20

        /** Faintness at full strength, as a sample keeps it. */
        private const val FAINT = 127f

        private const val FIX = 65536.0

        /** A bilinear height: 0..255 weighed by 256 twice. */
        private const val HEIGHTS = 255f * 65536f
        private const val TO_COVER = 1f / (HEIGHTS * PencilLead.SOFTNESS)

        /** The lead's fall towards its sides, by how near the middle a sample lies. */
        private val SIDES = FloatArray(256) { PencilLead.side((255.5f - it) / 256f) }
        private val REACHES = FloatArray(256) { PencilLead.REACH + PencilLead.REACH_PRESSED * it / 255f }
        private val WEIGHTS = FloatArray(256) { (PencilLead.LIGHT_SHARE + (1 - PencilLead.LIGHT_SHARE) * it / 255f) * PencilLead.DARKEST }

        /** How dark a mark comes out over paper of every height, by its pressure in 64 steps and how near the middle it lies. */
        private val DARK = ByteArray(64 * 256) {
            val press = (it shr 8) / 63f
            var sum = 0f
            for (k in 0 until HEIGHT_STEPS) sum += PencilLead.mark(SIDES[it and 0xFF], press, (k + 0.5f) / HEIGHT_STEPS)
            (sum / HEIGHT_STEPS * 255f + 0.5f).toInt().toByte()
        }
        private const val HEIGHT_STEPS = 6
    }
}
