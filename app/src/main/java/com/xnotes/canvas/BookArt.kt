package com.xnotes.canvas

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import com.xnotes.core.model.EdgeTint
import com.xnotes.core.model.Rgba
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The colours a page shows at its edges, for the leaves under it to carry on: down its [outer] edge,
 * and along its foot from the spine out ([foot], [FOOT_REACH] units of it). [paper] is what shows of its paper.
 * [tint]: the notebook's leaves are coloured at their edges, and carry little of the page on.
 */
internal class PageEdge(val outer: IntArray, val foot: IntArray, val paper: Int, val footColor: Int, val tint: EdgeTint = EdgeTint.PLAIN) {
    companion object {
        const val OUTER = 256
        const val FOOT = 48
        const val FOOT_REACH = 40.0
    }
}

/**
 * Draws a book's body: its boards on the desk, the leaves under the pages, the pages going down into
 * the binding, and a cover turning ([BookBlock]). The canvas handed in stands in book units
 * ([BookDepth]) with the spine at x 0 and the pages' top at y 0; what is printed is not its business.
 */
internal class BookArt {
    private var board = Rgba(0x3a, 0x3e, 0x46)
    private var dark = false

    /** Wire-bound: the pages lie flat to the spine, and there is no cloth at the back. */
    var wired = false

    /** How much of the binding stands out past the pages. */
    private val spine: Double get() = if (wired) 0.0 else BookDepth.SPINE

    /** The boards' colour and the theme, before anything is drawn. */
    fun ink(board: Rgba, dark: Boolean) {
        this.board = board
        this.dark = dark
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val soft = Paint(Paint.ANTI_ALIAS_FLAG)
    private val face = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val outline = Path()
    private val lower = Path()
    private val matrix = Matrix()
    private val values = FloatArray(9)
    private val box = RectF()

    /** The board's colour at [f] of its light. */
    private fun tone(f: Double, alpha: Int = 255): Int {
        fun c(v: Int) = (v * f).toInt().coerceIn(0, 255)
        return (alpha.coerceIn(0, 255) shl 24) or (c(board.r) shl 16) or (c(board.g) shl 8) or c(board.b)
    }

    private fun shade(alpha: Double): Int = ((if (dark) alpha * 1.7 else alpha).coerceIn(0.0, 0.8) * 255).toInt() shl 24 or 0x0C060A

    private val blurs = HashMap<Int, BlurMaskFilter>()

    /** A soft edge [sigma] units wide; none on a screen canvas too old to draw one. */
    private fun blur(c: Canvas, sigma: Double): BlurMaskFilter? {
        if (c.isHardwareAccelerated && Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val key = (sigma * 8).toInt().coerceAtLeast(5)
        return blurs.getOrPut(key) { BlurMaskFilter(((key / 8.0 - 0.5) / 0.57735).coerceAtLeast(0.05).toFloat(), BlurMaskFilter.Blur.NORMAL) }
    }

    private fun cast(c: Canvas, l: Double, t: Double, r: Double, b: Double, sigma: Double, alpha: Double, round: Float = 6f) {
        if (r <= l || alpha <= 0.0) return
        val f = blur(c, sigma) ?: return
        soft.maskFilter = f
        soft.color = shade(alpha)
        box.set(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
        c.drawRoundRect(box, round, round, soft)
    }

    // ---- the boards ----

    /**
     * The outline of the boards, [inset] units in from their edge and [dy] down: straight but for the
     * slope at the spine, where they come from one side's height to the other's.
     */
    private fun boardPath(out: Path, l: Double, r: Double, h: Double, left: Double, right: Double, bound: Boolean, corner: Double, inset: Double, dy: Double) {
        val x0 = (l + inset).toFloat()
        val x1 = (r - inset).toFloat()
        val top = (BookBlock.COVER_TOP + inset + dy).toFloat()
        val yl = (h + left + BookDepth.SQUARE - inset + dy).toFloat()
        val yr = (h + right + BookDepth.SQUARE - inset + dy).toFloat()
        val round = (ROUND - inset).toFloat()
        val rl = max(0.3, corner - inset).toFloat()
        val s = BookDepth.SLOPE.toFloat()
        out.rewind()
        out.moveTo(x0 + rl, top)
        out.lineTo(x1 - round, top)
        out.quadTo(x1, top, x1, top + round)
        out.lineTo(x1, yr - round)
        out.quadTo(x1, yr, x1 - round, yr)
        val foot: Float
        if (abs(left - right) < 0.01) {
            foot = yr
        } else if (!bound) {
            // An ease in and out is a cubic with its handles a third of the way in.
            out.lineTo(s, yr)
            out.cubicTo(s / 3f, yr, -s / 3f, yl, -s, yl)
            foot = yl
        } else {
            // Only its half this side of the spine.
            foot = (yl + yr) / 2f
            out.lineTo(s, yr)
            out.cubicTo(s * 2f / 3f, yr, s / 3f, (3f * yr + yl) / 4f, 0f, foot)
        }
        out.lineTo(x0 + rl, foot)
        out.quadTo(x0, foot, x0, foot - rl)
        out.lineTo(x0, top + rl)
        out.quadTo(x0, top, x0 + rl, top)
        out.close()
    }

    /**
     * The boards from [l] to [r] with their shadow on the desk, [left] and [right] units under the
     * pages on either side. [bound]: they end at the spine, with [corner] rounding there. The leaves
     * they hold reach from [from] to [to].
     */
    fun boards(c: Canvas, l: Double, r: Double, h: Double, left: Double, right: Double, bound: Boolean, corner: Double, from: Double, to: Double) {
        // The desk is as low as the lower side; the other stands off it, its shadow softer and fainter.
        val desk = h + max(left, right) + BookDepth.SQUARE
        val top = BookBlock.COVER_TOP
        cast(c, l + 4, top + 14 + BookDepth.BOARD, r - 4, desk + 6 + BookDepth.BOARD, 16.0, 0.22, 10f)
        val up = doubleArrayOf(((max(left, right) - left) / 6.0).coerceIn(0.0, 1.0), ((max(left, right) - right) / 6.0).coerceIn(0.0, 1.0))
        val dy = 2.2 + BookDepth.BOARD
        for ((sigma, near) in arrayOf(2.6 to true, 6.5 to false)) {
            val a = up.map { u -> 0.34 * (if (near) 1.0 - u else 0.62 * u) }
            if (a.all { it <= 0.002 }) continue
            soft.shader = LinearGradient(-BookDepth.SLOPE.toFloat(), 0f, BookDepth.SLOPE.toFloat(), 0f, shade(if (bound) a[1] else a[0]), shade(a[1]), Shader.TileMode.CLAMP)
            val f = blur(c, sigma)
            if (f != null) {
                soft.maskFilter = f
                soft.color = 0xFF000000.toInt()
                box.set((l + 0.8).toFloat(), (top + dy).toFloat(), (r + 0.8).toFloat(), (desk + dy).toFloat())
                c.drawRoundRect(box, ROUND.toFloat(), ROUND.toFloat(), soft)
            }
            soft.shader = null
        }

        boardPath(lower, l, r, h, left, right, bound, corner, 0.0, BookDepth.BOARD)
        fill.color = tone(0.60)
        c.drawPath(lower, fill)
        boardPath(outline, l, r, h, left, right, bound, corner, 0.0, 0.0)
        val foot = (desk).toFloat()
        fill.shader = LinearGradient(0f, top.toFloat(), 0f, foot, tone(1.34), tone(1.08), Shader.TileMode.CLAMP)
        c.drawPath(outline, fill)
        boardPath(path, l, r, h, left, right, bound, corner, 0.9, 0.0)
        fill.shader = LinearGradient(0f, top.toFloat(), 0f, foot, tone(1.08), tone(1.02), Shader.TileMode.CLAMP)
        c.drawPath(path, fill)
        fill.shader = null

        // The leaves lie on the boards and shade them, right beside them and below.
        if (blur(c, 1.0) == null || to - from < 1.0) return
        c.save()
        c.clipPath(path)
        val x0 = if (from < 0.0) from - left / BookDepth.FALL else from
        val x1 = if (to > 0.0) to + right / BookDepth.FALL else to
        val slope = BookDepth.SLOPE
        if (bound || from >= 0.0 || to <= 0.0 || abs(left - right) < 0.3) {
            onBoard(c, x0, x1, x0, x1, h + max(left, right))
        } else {
            // The leaves come down the slope at the spine with their boards: a step of it at a time.
            val steps = 12
            var at = -slope
            onBoard(c, x0, x1, l, at, h + left)
            for (k in 0 until steps) {
                val next = -slope + 2 * slope * (k + 1) / steps
                val mid = (at + next) / 2
                onBoard(c, x0, x1, at, next, h + BookDepth.fall(mid, left / BookDepth.FALL, right / BookDepth.FALL))
                at = next
            }
            onBoard(c, x0, x1, at, r, h + right)
        }
        c.restore()
    }

    /** The shadows on the board of leaves from [x0] to [x1] with their foot at [foot], between [from] and [to]. */
    private fun onBoard(c: Canvas, x0: Double, x1: Double, from: Double, to: Double, foot: Double) {
        c.save()
        if (from > x0 || to < x1) c.clipRect(from.toFloat(), -1e4f, to.toFloat(), 1e4f)
        for ((at, sigma, alpha) in ON_BOARD) cast(c, x0 + at.first, at.second.toDouble(), x1 + at.first, foot + at.second, sigma, alpha, 0.8f)
        c.restore()
    }

    // ---- the leaves under a page ----

    /** The leaves of one stack as they were last drawn, their lines and the colours they take from the page on top. */
    class Leaves internal constructor(internal val side: Bitmap, internal val foot: Bitmap, internal val strip: Bitmap) {
        /** The colour of the lowest leaf at the foot. */
        internal val low: Int = foot.getPixel(foot.width / 2, foot.height - 1)
    }

    private class LeavesKey(val edge: PageEdge, val depth: Int, val rows: Int)

    private val made = object : LinkedHashMap<LeavesKey, Leaves>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LeavesKey, Leaves>) = size > 20
    }

    /** The leaves showing [stack] units past the page whose edge is [edge], for a screen of [px] pixels to a unit. */
    fun leaves(edge: PageEdge, stack: Double, h: Double, px: Double): Leaves {
        val depth = ceil(stack * px).toInt().coerceIn(2, 64)
        val rows = 256
        made.entries.firstOrNull { it.key.edge === edge && it.key.depth == depth && it.key.rows == rows }?.let { return made[it.key]!! }
        val n = PageEdge.OUTER
        val warm = Tint(edge.paper, edge.tint)
        // Worked out once for each depth: a turn asks for new ones as its leaves go from side to side.
        val deep = DoubleArray(depth) { stack * it / (depth - 1.0) }
        val sway = DoubleArray(depth) { 0.2 * sin(PI * it / (depth - 1.0)) }
        val light = DoubleArray(depth) { edgeLight(it / (depth - 1.0), stack) }
        val sides = IntArray(depth * rows)
        for (j in 0 until rows) {
            val wave = wave(h * j / rows)
            val under = edge.outer[(j * n / rows).coerceIn(0, n - 1)]
            for (i in 0 until depth) sides[j * depth + i] = warm.leaf(under, 0.5, lineAt(deep[i] + wave * sway[i]) * light[i])
        }
        val cols = 128
        val feet = IntArray(cols * depth)
        for (i in 0 until cols) {
            val wave = wave(BookDepth.PAGE * i / cols + 90)
            for (j in 0 until depth) {
                val l = 1.0 - (1.0 - lineAt(deep[j] + wave * sway[j])) * 0.85
                feet[j * cols + i] = warm.leaf(edge.footColor, 0.3, l * 0.885 * light[j])
            }
        }
        return Leaves(
            Bitmap.createBitmap(sides, depth, rows, Bitmap.Config.ARGB_8888),
            Bitmap.createBitmap(feet, cols, depth, Bitmap.Config.ARGB_8888),
            Bitmap.createBitmap(IntArray(PageEdge.FOOT * 2) { edge.foot[it % PageEdge.FOOT] }, PageEdge.FOOT, 2, Bitmap.Config.ARGB_8888),
        ).also { made[LeavesKey(edge, depth, rows)] = it }
    }

    /** Darker right under the page, and dimmer the deeper a leaf lies. */
    private fun edgeLight(q: Double, stack: Double): Double =
        (1.0 - 0.17 * q.pow(1.8)) * (1.0 - 0.26 * exp(-(q * stack / 0.42).pow(2.0)))

    /** The colour of a page's own leaves: cream in the light the page is in, or a dark page's own, lifted so its lines show. */
    private class Tint(paper: Int, tint: EdgeTint) {
        private val base: DoubleArray

        /** How much of what the page shows its leaves carry on. */
        private val carried = if (tint.light == null) 1.0 else 0.12

        init {
            val p = doubleArrayOf((paper shr 16 and 0xFF) / 255.0, (paper shr 8 and 0xFF) / 255.0, (paper and 0xFF) / 255.0)
            val light = p[0] * 0.3 + p[1] * 0.59 + p[2] * 0.11
            base = if (tint.light != null) tint.light.let { c -> doubleArrayOf(c.r / 255.0, c.g / 255.0, c.b / 255.0) }.also { if (light < 0.4) for (k in 0..2) it[k] *= 0.62 }
            else if (light < 0.4) DoubleArray(3) { p[it] + (1.0 - p[it]) * 0.24 }
            else DoubleArray(3) { CREAM[it] * min(1.0, p[it] / 0.98) }
        }

        fun leaf(page: Int, share: Double, light: Double): Int {
            var out = 0xFF
            val at = (light * WARM_STEPS).toInt().coerceIn(0, WARM_STEPS)
            for (k in 0..2) {
                val own = (page shr (16 - 8 * k) and 0xFF) / 255.0
                val of = share * carried
                val v = (base[k] * (1 - of) + own * of) * light * WARMER[k][at]
                out = (out shl 8) or (v * 255).toInt().coerceIn(0, 255)
            }
            return out
        }
    }

    private val feetAt = FloatArray((FEET + 1) * 2 * 2)

    /**
     * The [leaves] of a stack [stack] units deep beside and below the page on [side] (1 right, -1 left)
     * of the spine, [w] by [h], between boards [left] and [right] under the pages; the page sinks [dip].
     */
    fun stack(c: Canvas, leaves: Leaves, side: Int, w: Double, h: Double, stack: Double, left: Double, right: Double, dip: Double) {
        if (stack < 0.05) return
        val own = if (side > 0) right else left
        for (k in 0..FEET) {
            val s = (k.toDouble() / FEET).pow(1.6)
            val x = s * w
            val out = x + stack * s
            feetAt[k * 2] = (side * x).toFloat()
            feetAt[k * 2 + 1] = (h - 0.6 + BookDepth.sink(x, dip)).toFloat()
            feetAt[(FEET + 1 + k) * 2] = (side * out).toFloat()
            feetAt[(FEET + 1 + k) * 2 + 1] = (h + BookDepth.fall(side * out, left / BookDepth.FALL, right / BookDepth.FALL)).toFloat()
        }
        // The mesh has no soft edge: its own colour goes under it, a hair further out.
        val low = (FEET + 1) * 2
        if (abs(left - right) > 0.3) {
            path.rewind()
            path.moveTo(feetAt[0], feetAt[1])
            for (k in 0..FEET) path.lineTo(feetAt[low + k * 2], feetAt[low + k * 2 + 1])
            path.lineTo(feetAt[low - 2], feetAt[low - 1])
            path.close()
            fill.color = leaves.low
            c.drawPath(path, fill)
            for (k in 0..FEET) feetAt[low + k * 2 + 1] = max(feetAt[k * 2 + 1], feetAt[low + k * 2 + 1] - 0.4f)
        }
        c.drawBitmapMesh(leaves.foot, FEET, 1, feetAt, 0, null, 0, face)
        if (abs(left - right) > 0.3) for (k in 0..FEET) feetAt[low + k * 2 + 1] = (h + BookDepth.fall(feetAt[low + k * 2].toDouble(), left / BookDepth.FALL, right / BookDepth.FALL)).toFloat()
        // From just under the page's edge, so nothing shows between them.
        val b = leaves.side
        values[Matrix.MSCALE_X] = (side * (stack + TUCK) / b.width).toFloat()
        values[Matrix.MSKEW_X] = 0f
        values[Matrix.MTRANS_X] = (side * (w - TUCK)).toFloat()
        values[Matrix.MSKEW_Y] = (own / b.width).toFloat()
        values[Matrix.MSCALE_Y] = (h / b.height).toFloat()
        values[Matrix.MTRANS_Y] = 0f
        values[Matrix.MPERSP_0] = 0f; values[Matrix.MPERSP_1] = 0f; values[Matrix.MPERSP_2] = 1f
        matrix.setValues(values)
        c.drawBitmap(b, matrix, face)
        // Where they end on the board.
        path.rewind()
        for (k in 0..FEET) {
            val at = low + k * 2
            if (k == 0) path.moveTo(feetAt[at], feetAt[at + 1]) else path.lineTo(feetAt[at], feetAt[at + 1])
        }
        path.lineTo((side * (w + stack)).toFloat(), own.toFloat())
        path.lineTo((side * w).toFloat(), 0f)
        line.strokeWidth = 0.5f
        line.color = 0x4D1A0E14
        c.drawPath(path, line)
    }

    // ---- the pages at the spine ----

    private val gutter = FloatArray((GUTTER + 1) * 2 * 2)
    private val gutterShade = IntArray((GUTTER + 1) * 2)

    /**
     * How the page on [side] goes down into the binding: its foot carried on in its own colours
     * ([leaves]) where it sinks [dip], [middle] the strength of the shade in the middle, and the board
     * coming to show over its top. Its edge is drawn in [edge], [hair] units wide.
     */
    fun sink(c: Canvas, leaves: Leaves?, side: Int, h: Double, w: Double, dip: Double, middle: Double, edge: Int = 0x2E000000, hair: Double = 0.6) {
        if (dip < 0.15) return
        val reach = PageEdge.FOOT_REACH
        if (leaves != null) {
            for (k in 0..GUTTER) {
                val s = (k.toDouble() / GUTTER)
                val x = s * reach
                gutter[k * 2] = (side * x).toFloat()
                gutter[k * 2 + 1] = (h - 0.7 * (1.0 - s * s)).toFloat()
                gutter[(GUTTER + 1 + k) * 2] = (side * x).toFloat()
                gutter[(GUTTER + 1 + k) * 2 + 1] = (h + BookDepth.sink(x, dip)).toFloat()
                val light = (255 * (1.0 - middle * SpineShade.depth(x / (w * SpineShade.REACH)))).toInt()
                val low = (light * 0.96).toInt()
                gutterShade[k] = grey(light)
                gutterShade[GUTTER + 1 + k] = grey(low)
            }
            c.drawBitmapMesh(leaves.strip, GUTTER, 1, gutter, 0, gutterShade, 0, face)
        }
        curve(side, h, dip)
        line.strokeWidth = hair.toFloat()
        line.color = edge
        c.drawPath(path, line)
        // Its top edge goes down as far, and the board behind shows over it.
        over(side, dip)
        fill.color = tone(0.90)
        c.drawPath(path, fill)
    }

    /** What a page on [side] sinking [dip] leaves of its place at the top, taken off the picture of it on [c]. */
    fun cutTop(c: Canvas, side: Int, dip: Double) {
        if (dip < 0.15) return
        over(side, dip)
        c.drawPath(path, wipe)
    }

    private fun over(side: Int, dip: Double) {
        curve(side, 0.0, dip)
        path.lineTo(0f, -0.7f)
        path.close()
    }

    private val wipe = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    /** The edge of a sunk page, from [reach] out to the spine. */
    private fun curve(side: Int, y: Double, dip: Double) {
        path.rewind()
        for (k in 0..GUTTER * 2) {
            val x = PageEdge.FOOT_REACH * (1.0 - k / (GUTTER * 2.0)).let { it * it }
            val at = (y + BookDepth.sink(x, dip)).toFloat()
            if (k == 0) path.moveTo((side * x).toFloat(), at) else path.lineTo((side * x).toFloat(), at)
        }
    }

    // ---- a cover ----

    /**
     * Carry the print of a cover on round the edge of its board: [on] holds the page to [right] and from
     * [top] to [foot] of it (pixels, [px] to a unit), and what is round it is filled with what lies next
     * to it, turned over. Then its fold, the light on its edges, and its corners.
     */
    fun carryOn(on: Bitmap, c: Canvas, right: Double, top: Double, foot: Double, px: Double) {
        // From a little inside: a page's outermost pixels are soft.
        val x = (right.toInt() - SOFT).coerceIn(1, on.width)
        val y0 = (ceil(top).toInt() + SOFT).coerceIn(0, on.height - 1)
        val y1 = (foot.toInt() - SOFT).coerceIn(y0 + 1, on.height)
        fun turned(l: Int, t: Int, w: Int, h: Int, across: Boolean, toX: Int, toY: Int) {
            if (w < 1 || h < 1 || l < 0 || t < 0 || l + w > on.width || t + h > on.height) return
            val m = Matrix().apply { setScale(if (across) -1f else 1f, if (across) 1f else -1f) }
            val piece = Bitmap.createBitmap(on, l, t, w, h, m, false)
            c.drawBitmap(piece, toX.toFloat(), toY.toFloat(), null)
            if (piece !== on) piece.recycle()
        }
        val side = on.width - x
        turned(x - 1 - side, y0, side + 1, y1 - y0, true, x - 1, y0)
        turned(0, y0 + 1, on.width, y0, false, 0, 0)
        val low = on.height - y1
        turned(0, y1 - 1 - low, on.width, low + 1, false, 0, y1 - 1)
        c.save()
        c.scale(px.toFloat(), px.toFloat())
        val w = (on.width / px).toFloat()
        val h = (on.height / px).toFloat()
        joint(c, 0.0, h.toDouble())
        fill.shader = null
        // Its top and its free side catch the light, its foot lies in its own shade.
        fill.color = 0x1FFFFFFF
        c.drawRect(0f, 0f, w, 0.7f, fill)
        c.drawRect(w - 0.7f, 0f, w, h, fill)
        fill.color = 0x24000000
        c.drawRect(0f, h - 0.9f, w, h, fill)
        path.rewind()
        path.fillType = Path.FillType.EVEN_ODD
        path.addRect(0f, -1f, w + 1f, h + 1f, Path.Direction.CW)
        val r = CORNER.toFloat()
        path.addRoundRect(RectF(0f, 0f, w, h), floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f), Path.Direction.CW)
        c.drawPath(path, wipe)
        path.fillType = Path.FillType.WINDING
        c.restore()
    }

    /** The fold a cover opens at, down its bound edge from [top] to [foot]. */
    fun joint(c: Canvas, top: Double, foot: Double) {
        soft.maskFilter = null
        soft.color = 0xFF000000.toInt()
        soft.shader = LinearGradient(
            0f, 0f, 5f, 0f,
            intArrayOf(0x1F000000, 0x2B000000, 0x12000000, 0x16FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.3f, 0.55f, 0.72f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, top.toFloat(), 5f, foot.toFloat(), soft)
        soft.shader = null
    }

    /** The back of a binding [wide] units across, up to [x] and from [top] to [foot], rounded to the light. */
    private fun binding(c: Canvas, x: Double, wide: Double, top: Double, foot: Double) {
        fill.shader = LinearGradient(
            (x - wide).toFloat(), 0f, x.toFloat(), 0f,
            intArrayOf(tone(0.70), tone(1.14), tone(1.20), tone(0.74), tone(0.52)), floatArrayOf(0f, 0.3f, 0.45f, 0.78f, 1f), Shader.TileMode.CLAMP,
        )
        path.rewind()
        val r = min(3.0, wide / 2).toFloat()
        val l = (x - wide).toFloat()
        val e = (x + 0.4).toFloat()
        path.moveTo(e, top.toFloat())
        path.lineTo(l + r, top.toFloat())
        path.quadTo(l, top.toFloat(), l, top.toFloat() + r)
        path.lineTo(l, foot.toFloat() - r)
        path.quadTo(l, foot.toFloat(), l + r, foot.toFloat())
        path.lineTo(e, foot.toFloat())
        path.close()
        c.drawPath(path, fill)
        fill.shader = null
    }

    private val ring = ArrayList<Double>()

    /** The cover's edge as [b] holds it: its top from the spine, round both corners and back along its foot. */
    private fun trace(b: BookBlock) {
        ring.clear()
        fun add(u: Double, v: Double, bent: Double = 0.0) { b.at(u, b.deep, v); ring += b.x; ring += b.y + bent }
        val e = b.coverEdge
        val top = b.coverTop
        val foot = b.coverFoot
        val open = b.cos < 0.0
        add(0.0, top)
        for (k in 0..ARC) { val a = PI / 2 * k / ARC; add(e - CORNER + CORNER * sin(a), top + CORNER - CORNER * cos(a)) }
        for (k in 0..ARC) {
            val a = PI / 2 * k / ARC
            val u = e - CORNER + CORNER * cos(a)
            add(u, foot - CORNER + CORNER * sin(a), b.bend(u))
        }
        if (open) for (k in 1..FOOT) { val s = 1.0 - k.toDouble() / FOOT; val u = (e - CORNER) * s * s; add(u, foot, b.bend(u)) } else add(0.0, foot)
    }

    private fun ringPath(dx: Double, dy: Double): Path = path.apply {
        rewind()
        for (k in ring.indices step 2) {
            val x = (ring[k] + dx).toFloat()
            val y = (ring[k + 1] + dy).toFloat()
            if (k == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private val mesh = FloatArray((MESH + 1) * (MESH + 1) * 2)
    private val meshShade = IntArray((MESH + 1) * (MESH + 1))

    /** [bmp] laid on the block through [place] (0..1 across it and down it), in [light]. */
    private inline fun lay(c: Canvas, bmp: Bitmap, light: Double, b: BookBlock, bent: (Double, Double) -> Double = { _, _ -> 0.0 }, place: (Double, Double) -> Unit) {
        val g = grey((light * 255).toInt())
        for (j in 0..MESH) for (i in 0..MESH) {
            val at = j * (MESH + 1) + i
            val s = i.toDouble() / MESH
            val t = j.toDouble() / MESH
            place(s, t)
            mesh[at * 2] = b.x.toFloat()
            mesh[at * 2 + 1] = (b.y + bent(s, t)).toFloat()
            meshShade[at] = g
        }
        c.drawBitmapMesh(bmp, MESH, MESH, mesh, 0, meshShade, 0, face)
    }

    /** The cut edges of the block's leaves, at its foot and its free side. */
    private fun cut(c: Canvas, b: BookBlock, leaves: Leaves) {
        val reach = b.w + b.past(b.deep)
        // The foot, filled in its own colour first: the mesh has no soft edge.
        path.rewind()
        for (k in 0..20) { b.at((b.w + b.past(0.0)) * k / 20, 0.0, b.h); if (k == 0) path.moveTo(b.x.toFloat(), b.y.toFloat()) else path.lineTo(b.x.toFloat(), b.y.toFloat()) }
        for (k in 0..40) { val s = 1.0 - k / 40.0; val u = reach * s * s; b.at(u, b.deep, b.h); path.lineTo(b.x.toFloat(), (b.y + b.bend(u)).toFloat()) }
        path.close()
        fill.color = leaves.foot.getPixel(leaves.foot.width / 2, leaves.foot.height / 2)
        c.drawPath(path, fill)
        lay(c, leaves.foot, 1.0, b, bent = { s, t -> val d = t * b.deep; b.bend(s * s * (b.w + b.past(d))) * t }) { s, t ->
            val d = t * b.deep
            b.at(s * s * (b.w + b.past(d)), d, b.h)
        }
        if (b.cos < 0.0) {
            // Where the leaves meet the board under them.
            path.rewind()
            for (k in 0..40) { val s = 1.0 - k / 40.0; val u = (reach - 1) * s * s; b.at(u, b.deep, b.h + 0.25); val y = (b.y + b.bend(u)).toFloat(); if (k == 0) path.moveTo(b.x.toFloat(), y) else path.lineTo(b.x.toFloat(), y) }
            line.strokeWidth = 0.7f
            line.color = tone(0.62)
            c.drawPath(path, line)
        }
        lay(c, leaves.side, 0.93 + 0.07 * b.sin, b) { s, t ->
            val d = s * b.deep
            b.at(b.w + b.past(d), d, b.h * t)
        }
    }

    /**
     * The cover of a book turning as [b] stands, with the leaves read so far. [cover] is its outside with
     * the board round it, [inner] the page the book opens at, both as they are read; [block] and [rest]
     * the leaves that turn and those that stay. [still] draws the page that comes to light on the right,
     * in the same units; none while the cover hides it.
     */
    fun turn(c: Canvas, b: BookBlock, cover: Bitmap?, inner: Bitmap?, block: Leaves, rest: Leaves, still: ((Canvas) -> Unit)?, edge: Int = 0x2E000000, hair: Double = 0.6) {
        val w = b.w
        val h = b.h
        val free = 1.0 - b.settled
        val left = BookDepth.FALL * (b.rest + (b.openLeft - b.rest) * b.settled)
        val right = BookDepth.FALL * b.rest
        val dip = if (wired) 0.0 else BookDepth.dip(b.openLeft * b.settled, b.rest)

        // The leaves still to read, risen or not yet to where they are read.
        c.save()
        c.translate(0f, b.below.toFloat())
        // Widened by hand: under a canvas stretched one way a soft edge costs far more to draw.
        boards(c, -spine * free - 0.8 * b.settled, (w + b.rest + BookDepth.SQUARE) * b.wider, h, left, right, true, 3.4 * free, 0.0, w * b.wider)
        c.scale(b.wider.toFloat(), 1f)
        stack(c, rest, 1, w, h, b.rest, left, right, dip)
        if (still != null) {
            still(c)
            sink(c, rest, 1, h, w, dip, BookDepth.shade(b.rest), edge, hair)
        }
        c.restore()
        lower.offset(0f, b.below.toFloat())
        outline.offset(0f, b.below.toFloat())

        val across = -b.cos
        if (across > 0.0) {
            // The shadow the cover throws on the desk as it comes down.
            c.save()
            c.clipOutPath(outline)
            c.clipOutPath(lower)
            val own = b.shows * BookDepth.FALL * b.over
            val desk = max(own, b.below + right)
            val up = ((desk - own) / 6.0).coerceIn(0.0, 1.0)
            val foot = h + desk + BookDepth.SQUARE + BookDepth.BOARD
            val x = -(w + b.shows + BookDepth.SQUARE) * across - b.thick * b.sin
            cast(c, x + 5 * across, BookBlock.COVER_TOP + 10, 3.0, foot + 10, 16.0, 0.22 * (0.35 + 0.65 * across))
            cast(c, x, BookBlock.COVER_TOP + 5.2, 3.0, foot + 2.2, 2.6 + 3.9 * up + 16 * b.sin, 0.34 * (1 - 0.38 * up) * (0.35 + 0.65 * across))
            c.restore()
        }
        hinge(c, b)

        if (b.cos > 0.0) {
            c.save()
            c.clipRect(-1f, b.below.toFloat(), (w * b.wider + b.rest + 0.2).toFloat(), (h + b.below + right).toFloat())
            b.at(w + b.past(0.0), 0.0, h)
            cast(c, -20.0, -6.0, b.x + 2 + 30 * b.sin, h + b.below + 1.5 + 7 * b.sin, 1.2 + 22 * b.sin, 0.46 * (1 - 0.45 * b.sin))
            c.restore()
        } else {
            c.save()
            c.clipRect(0f, b.below.toFloat(), w.toFloat(), (h + b.below).toFloat())
            cast(c, -30.0, -6.0, 16 * b.sin, h + 8, 14 * b.sin + 1, 0.26 * b.sin)
            c.restore()
        }

        trace(b)
        if (b.showsCover) {
            cut(c, b, block)
            for (k in 6 downTo 0) {
                val f = k / 6.0
                fill.color = tone(0.74 + 0.30 * b.sin + (if (f < 0.2) 0.16 else 0.0))
                c.drawPath(ringPath((1.6 * b.cos + BookDepth.BOARD * b.sin) * f, 2.3 * b.cos * f), fill)
            }
            val edge = b.coverEdge
            val top = b.coverTop
            val foot = b.coverFoot
            if (cover != null) lay(c, cover, BookDepth.outside(b.angle), b) { s, t -> b.at(s * edge, b.deep, top + (foot - top) * t) }
            if (b.cos > 0.03 && !wired) {
                b.at(0.0, b.deep, top)
                val x = b.x
                val y = b.y
                b.at(0.0, b.deep, foot)
                binding(c, x, spine * b.cos, y, b.y)
            }
            return
        }
        val open = max(across, 0.0)
        val down = max(open, BookDepth.ease((b.angle / PI - 0.5) / 0.035))
        c.save()
        if (open > 0.0) c.clipRect(-1e4f, -1e4f, 0f, 1e4f)
        fill.color = tone(0.60)
        for (k in 8 downTo 1) c.drawPath(ringPath(-BookDepth.BOARD * b.sin * k / 8.0, BookDepth.BOARD * down * k / 8.0), fill)
        // The board's own edge, seen as it stands up.
        path.rewind()
        val rim = 2 + 2 * (ARC + 1) * 2
        for (k in 2 until rim step 2) if (k == 2) path.moveTo(ring[k].toFloat(), ring[k + 1].toFloat()) else path.lineTo(ring[k].toFloat(), ring[k + 1].toFloat())
        for (k in rim - 2 downTo 2 step 2) path.lineTo((ring[k] - BookDepth.BOARD * b.sin).toFloat(), ring[k + 1].toFloat())
        path.close()
        fill.color = tone(0.95 * (0.72 + 0.28 * b.sin))
        c.drawPath(path, fill)
        fill.color = tone(0.97)
        c.drawPath(ringPath(0.0, 0.0), fill)
        c.restore()
        cut(c, b, block)
        if (b.cos >= 0.0) return
        if (inner != null) {
            val light = BookDepth.inside(b.angle)
            innerSink(c, b, block, if (wired) 0.0 else BookDepth.dip(b.openLeft, b.rest), light)
            val reach = w + b.past(0.0)
            lay(c, inner, light, b) { s, t -> b.at((1.0 - s) * (reach + 0.6) - 0.6, 0.0, h * t) }
        }
    }

    /** The foot of the page the book opens at, going down into the binding as the block lies down. */
    private fun innerSink(c: Canvas, b: BookBlock, leaves: Leaves, dip: Double, light: Double) {
        if (dip < 0.15) return
        val middle = BookDepth.shade(b.openLeft)
        for (k in 0..GUTTER) {
            val u = PageEdge.FOOT_REACH * k / GUTTER
            b.at(u, 0.0, b.h - 0.7)
            gutter[k * 2] = b.x.toFloat()
            gutter[k * 2 + 1] = b.y.toFloat()
            b.at(u, 0.0, b.h + BookDepth.sink(u, dip))
            gutter[(GUTTER + 1 + k) * 2] = b.x.toFloat()
            gutter[(GUTTER + 1 + k) * 2 + 1] = b.y.toFloat()
            val g = 255 * light * (1.0 - middle * SpineShade.depth(u / (b.w * SpineShade.REACH)))
            gutterShade[k] = grey(g.toInt())
            gutterShade[GUTTER + 1 + k] = grey((g * 0.96).toInt())
        }
        c.drawBitmapMesh(leaves.strip, GUTTER, 1, gutter, 0, gutterShade, 0, face)
    }

    /** The binding between the board that stays and the one that turns. */
    private fun hinge(c: Canvas, b: BookBlock) {
        val shut = b.cos > 0.0
        b.at(0.0, b.deep, 0.0)
        val x0 = b.x - spine * max(b.cos, 0.0)
        b.at(0.0, b.deep, b.coverFoot)
        val y0 = b.y
        b.at(0.0, b.deep, b.coverTop)
        val top = b.y
        val low = b.spineFoot
        val end = if (shut) 4.0 else 0.2
        val step = b.boardFall(end) - b.boardFall(0.0)
        val foot = y0 + b.bend(0.0)
        for (k in 3 downTo 0) {
            val f = BookDepth.BOARD * k / 3.0
            val x = x0 - (if (shut) 0.0 else b.sin * f + 0.3)
            val color = tone(if (k > 0) 0.60 else 0.97)
            fill.color = color
            if (shut) fill.shader = LinearGradient(-2.5f, 0f, 3.5f, 0f, color, color and 0xFFFFFF, Shader.TileMode.CLAMP)
            path.rewind()
            path.moveTo(x.toFloat(), (if (shut) top else y0 - 6).toFloat())
            path.lineTo(x.toFloat(), (foot + f).toFloat())
            for (i in 0..16) {
                val t = i / 16.0
                val e = if (shut) 1.0 - (1.0 - t).pow(3.0) else BookDepth.ease(t)
                path.lineTo((x0 + (-spine * (1.0 - b.settled) + 0.4 - x0) * t).toFloat(), (foot + (low - foot) * e + f).toFloat())
            }
            path.lineTo(end.toFloat(), (low + f + step).toFloat())
            path.lineTo(end.toFloat(), (low - BookDepth.SQUARE + 0.4 + step).toFloat())
            path.lineTo(-0.4f, (low - BookDepth.SQUARE + 0.4).toFloat())
            if (shut) path.lineTo(-0.4f, b.below.toFloat()) else path.lineTo(x.toFloat(), (y0 - 6).toFloat())
            path.close()
            c.drawPath(path, fill)
            fill.shader = null
        }
    }

    // ---- the boards of an open book, drawn once ----

    /** How a book lies, for its boards to be drawn once and laid under the pages while it lies so. */
    class Lying(
        val l: Double, val r: Double, val h: Double,
        val left: Double, val right: Double, val from: Double, val to: Double,
    )

    internal class Strip(val bmp: Bitmap, val x: Double, val y: Double)

    /** The boards of a book at rest as they were drawn: a picture of all that shows round its pages, [scale] pixels to a unit. */
    class Boards internal constructor(internal val key: String, internal val lying: Lying, internal val look: Long, internal val scale: Double, private val strips: List<Strip>) {
        fun recycle() = strips.forEach { it.bmp.recycle() }

        /** Give them to the display ahead of the frame that shows them. */
        fun ready() = strips.forEach { it.bmp.prepareToDraw() }

        internal fun lay(c: Canvas, box: RectF, paint: Paint) {
            val s = 1.0 / scale
            for (strip in strips) {
                box.set(strip.x.toFloat(), strip.y.toFloat(), (strip.x + strip.bmp.width * s).toFloat(), (strip.y + strip.bmp.height * s).toFloat())
                c.drawBitmap(strip.bmp, null, box, paint)
            }
        }
    }

    private val look: Long get() = (board.hashCode().toLong() shl 1) or (if (dark) 1L else 0L)

    /** Tells the boards of a book lying as [b], drawn [px] pixels to a unit, from others. */
    fun boardsKey(b: Lying, px: Double): String {
        // Half a pixel is as fine as a change shows: a turned leaf seldom makes one.
        val fine = px * 2
        fun q(v: Double) = Math.round(v * fine)
        return "${q(b.l)},${q(b.r)},${q(b.h)},${q(b.left)},${q(b.right)},${b.from < 0},${b.to > 0},$look@${(px * 1000).toInt()}"
    }

    /** Whether [made], drawn for a book lying otherwise or at another size, serves for one lying as [b] a moment longer. */
    fun nearly(made: Boards, b: Lying): Boolean {
        val a = made.lying
        fun near(x: Double, y: Double) = abs(x - y) < 2.5
        return made.look == look && (a.from < 0) == (b.from < 0) && (a.to > 0) == (b.to > 0) &&
            near(a.l, b.l) && near(a.r, b.r) && near(a.h, b.h) && near(a.left, b.left) && near(a.right, b.right)
    }

    /** Draw the boards of a book lying as [b] once, [px] pixels to a unit. Their soft shadows take long: not for the main thread. */
    fun makeBoards(b: Lying, px: Double): Boards {
        val whole = max(b.r - b.l, b.h) + 2 * MARGIN
        val scale = min(px, STRIP_MAX / whole)
        val x0 = b.l - MARGIN
        val x1 = b.r + MARGIN
        val y0 = BookBlock.COVER_TOP - MARGIN
        val y1 = b.h + max(b.left, b.right) + BookDepth.SQUARE + BookDepth.BOARD + MARGIN
        val inL = b.from + 1.0
        val inR = b.to - 1.0
        val inT = 6.0
        val inB = b.h - 1.0
        val strips = listOf(
            doubleArrayOf(x0, y0, x1, inT), doubleArrayOf(x0, inB, x1, y1),
            doubleArrayOf(x0, inT, inL, inB), doubleArrayOf(inR, inT, x1, inB),
        ).mapNotNull { (l, t, r, f) ->
            val wide = ceil((r - l) * scale).toInt()
            val high = ceil((f - t) * scale).toInt()
            if (wide < 1 || high < 1) return@mapNotNull null
            val bmp = runCatching { Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return@mapNotNull null
            val into = Canvas(bmp)
            into.scale(scale.toFloat(), scale.toFloat())
            into.translate(-l.toFloat(), -t.toFloat())
            boards(into, b)
            Strip(bmp, l, t)
        }
        return Boards(boardsKey(b, px), b, look, scale, strips)
    }

    /** The boards of a book lying as [b], drawn as they stand rather than from a picture. */
    fun boards(c: Canvas, b: Lying) = boards(c, b.l, b.r, b.h, b.left, b.right, b.from >= 0.0, ROUND, b.from, b.to)

    /** Lay [made] under the pages. */
    fun layBoards(c: Canvas, made: Boards) = made.lay(c, box, flat)

    private val flat = Paint(Paint.FILTER_BITMAP_FLAG)

    companion object {
        /** The rounding of the boards' corners, and of a cover standing up. */
        const val ROUND = 10.0
        private const val CORNER = 7.0

        /** The pixels at a page's edge that are partly the paper under its print. */
        const val SOFT = 2

        private const val FEET = 20
        private const val GUTTER = 16
        private const val MESH = 12
        private const val ARC = 6
        private const val FOOT = 40
        private const val TUCK = 0.4

        /** The room round the boards their shadow fades in, and the longest side of what is kept of them. */
        private const val MARGIN = 44.0
        private const val STRIP_MAX = 2400.0

        private val CREAM = doubleArrayOf(1.0, 250 / 255.0, 240 / 255.0)
        private val WARMTH = doubleArrayOf(1.0, 0.985, 0.945)

        /** What the shade takes of each channel, by how much light is left: [WARMTH] raised to four times what is gone. */
        private const val WARM_STEPS = 1024
        private val WARMER = Array(3) { k -> DoubleArray(WARM_STEPS + 1) { WARMTH[k].pow(4 * (1.0 - it.toDouble() / WARM_STEPS)) } }

        /** The leaves' two shadows on the board: how far they fall, how soft and how dark. */
        private val ON_BOARD = listOf(Triple(0.6f to 1.2f, 1.0, 0.42), Triple(1.4f to 3.2f, 3.4, 0.34))

        private fun grey(v: Int): Int { val g = v.coerceIn(0, 255); return (0xFF shl 24) or (g shl 16) or (g shl 8) or g }

        /** How unevenly leaves lie along their length. */
        private fun wave(t: Double): Double = 0.5 * sin(t / 41 + 1.3) + 0.3 * sin(t / 17 + 0.4) + 0.2 * sin(t / 7.3)

        /** The light down through a stack, a hundredth of a unit a step: gaps between gatherings of leaves, never evenly spaced. */
        private val LINES: DoubleArray by lazy {
            val rng = Random(21)
            DoubleArray(2000) { 1.0 }.also { t ->
                var p = 0.95
                while (p < 20.0) {
                    val wide = 0.16 + 0.18 * rng.nextDouble()
                    val deep = 0.05 + 0.14 * rng.nextDouble()
                    for (i in t.indices) t[i] -= deep * exp(-((i * 0.01 - p) / wide).pow(2.0))
                    p += 0.75 + 1.15 * rng.nextDouble()
                }
            }
        }

        private fun lineAt(depth: Double): Double = LINES[(depth * 100).toInt().coerceIn(0, LINES.size - 1)]
    }
}

/**
 * A shadow with a soft edge that changes every frame: drawn small, where softening it costs little, and
 * laid over the page at its full size.
 */
internal class SoftShadow {
    private var bmp: Bitmap? = null
    private var canvas: Canvas? = null
    private val area = RectF()
    private val shape = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lay = Paint(Paint.FILTER_BITMAP_FLAG)
    private var small = 1f

    /** Start over, for what falls within [on]. False when there is no room to draw it. */
    fun begin(on: RectF): Boolean {
        if (on.width() < 1f || on.height() < 1f) return false
        area.set(on)
        small = max(4f, on.width() / LONGEST)
        val w = ceil(on.width() / small).toInt() + 1
        val h = ceil(on.height() / small).toInt() + 1
        var b = bmp
        if (b == null || b.isRecycled || b.width != w || b.height != h) {
            b?.recycle()
            b = runCatching { Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8) }.getOrNull()
            bmp = b
            canvas = b?.let { Canvas(it) }
        }
        (b ?: return false).eraseColor(0)
        return true
    }

    /** Add the shadow of [outline] (x, y pairs) moved by ([dx], [dy]), its edge [sigma] soft, [alpha] dark. */
    fun add(outline: FloatArray, count: Int, dx: Float, dy: Float, sigma: Float, alpha: Float) {
        val c = canvas ?: return
        if (alpha <= 0.002f || count < 3) return
        shape.rewind()
        for (k in 0 until count) {
            val x = (outline[k * 2] + dx - area.left) / small
            val y = (outline[k * 2 + 1] + dy - area.top) / small
            if (k == 0) shape.moveTo(x, y) else shape.lineTo(x, y)
        }
        shape.close()
        val soft = max(0.3f, sigma / small)
        fill.maskFilter = BlurMaskFilter(max(0.05f, (soft - 0.5f) / 0.57735f), BlurMaskFilter.Blur.NORMAL)
        fill.color = (alpha.coerceIn(0f, 1f) * 255).toInt() shl 24
        c.drawPath(shape, fill)
    }

    /** Lay it on [on], [dy] further down and at [strength]. */
    fun draw(on: Canvas, strength: Float, dy: Float = 0f) {
        val b = bmp ?: return
        lay.color = (strength.coerceIn(0f, 1f) * 255).toInt() shl 24 or 0x0C060A
        on.save()
        on.translate(area.left, area.top + dy)
        on.scale(small, small)
        on.drawBitmap(b, 0f, 0f, lay)
        on.restore()
    }

    private companion object {
        const val LONGEST = 150f
    }
}
