package com.xnotes.canvas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.xnotes.core.model.Rgba
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Efnotes: what a notebook is made up with ([com.xnotes.core.model.BookMake]) where it is written in: its ribbon,
 * the band round it when shut, and its wire binding. The canvas stands in book units as for [BookArt], the spine at
 * x 0 and the pages' top at y 0; [size] is how much larger than an open book's a page is taken, in the same units.
 *
 * Nothing here is worked out while the book is on screen: a ribbon is two filled strips and a small picture of its
 * end, a wire one picture laid down ring by ring, each made once.
 */
internal class BookTrim {
    private val strip = Paint()
    private val face = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val to = RectF()

    // ---- ribbon and band ----

    /** Across a strip of [colour]: its edges turned away from the light, and a sheen left of the middle. */
    private class Cloth(val colour: Rgba) {
        val shader = LinearGradient(
            0f, 0f, 1f, 0f,
            intArrayOf(tone(0.76), tone(0.98), tone(1.16), tone(1.0), tone(0.78)), floatArrayOf(0f, 0.16f, 0.36f, 0.66f, 1f), Shader.TileMode.CLAMP,
        )
        val end: Bitmap by lazy { swallowTail(this) }

        fun tone(f: Double): Int {
            // Lighter goes toward white, or a black ribbon would have no sheen at all.
            fun c(v: Int) = (if (f <= 1.0) v * f else v + (255 - v) * (f - 1.0) * 1.3).roundToInt().coerceIn(0, 255)
            return (0xFF shl 24) or (c(colour.r) shl 16) or (c(colour.g) shl 8) or c(colour.b)
        }
    }

    private val cloths = object : LinkedHashMap<Rgba, Cloth>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Rgba, Cloth>) = size > 6
    }
    private val lay = Matrix()
    private val shadow = LinearGradient(0f, 0f, 1f, 0f, intArrayOf(0, 0x24160A10, 0x40160A10, 0x24160A10, 0), floatArrayOf(0f, 0.2f, 0.5f, 0.8f, 1f), Shader.TileMode.CLAMP)

    /** A strip [wide] across with its middle at [x], from [top] to [foot], painted with [shader] laid over its width. */
    private fun strip(c: Canvas, shader: Shader, x: Float, wide: Float, top: Float, foot: Float, alpha: Int) {
        lay.setScale(wide, 1f)
        lay.postTranslate(x - wide / 2, 0f)
        shader.setLocalMatrix(lay)
        strip.shader = shader
        strip.alpha = alpha
        c.drawRect(x - wide / 2, top, x + wide / 2, foot, strip)
        strip.shader = null
    }

    /** The ribbon down the middle of an open book, [foot] where the book ends, hanging out below it. */
    fun ribbon(c: Canvas, colour: Rgba, foot: Double, size: Double, seen: Double) {
        val alpha = (255 * seen).toInt()
        if (alpha <= 0) return
        val k = size.toFloat()
        ribbon(c, colour, 0f, 9f * k, 0.5f * k, foot.toFloat(), 34f * k, alpha)
    }

    /** The end of a shut book's ribbon, out from between its leaves [x] from the spine: from [top] down past the book's [foot]. */
    fun tail(c: Canvas, colour: Rgba, x: Double, top: Double, foot: Double, size: Double, seen: Double) {
        val alpha = (255 * seen).toInt()
        if (alpha <= 0) return
        val k = size.toFloat()
        ribbon(c, colour, x.toFloat(), 14f * k, top.toFloat(), foot.toFloat(), 34f * k, alpha)
    }

    private fun ribbon(c: Canvas, colour: Rgba, x: Float, wide: Float, top: Float, foot: Float, hang: Float, alpha: Int) {
        val cloth = cloths.getOrPut(colour) { Cloth(colour) }
        strip(c, shadow, x + wide * 0.08f, wide * 1.5f, top, foot, alpha)
        strip(c, cloth.shader, x, wide, top, foot, alpha)
        // Its end, with the shade it casts on the desk, is a picture [END_W] by [END_H] the ribbon's width.
        face.alpha = alpha
        to.set(x - wide * END_W / 2, foot, x + wide * END_W / 2, foot + hang * END_H)
        c.drawBitmap(cloth.end, null, to, face)
        face.alpha = 255
    }

    /** The band round a shut book, its middle [x] from the spine, from [top] to [foot]. */
    fun band(c: Canvas, colour: Rgba, x: Double, top: Double, foot: Double, size: Double, seen: Double) {
        val alpha = (255 * seen).toInt()
        if (alpha <= 0) return
        val wide = (12.5 * size).toFloat()
        val at = x.toFloat()
        strip(c, shadow, at + wide * 0.16f, wide * 1.6f, top.toFloat(), foot.toFloat(), alpha)
        strip(c, cloths.getOrPut(colour) { Cloth(colour) }.shader, at, wide, top.toFloat(), foot.toFloat(), alpha)
    }

    // ---- wire ----

    /** The wire of a book [h] high: across the spine from page to page when [open], else round the edge of its cover. */
    fun wire(c: Canvas, h: Double, size: Double, open: Boolean, seen: Double) {
        val alpha = (255 * seen).toInt()
        if (alpha <= 0) return
        val k = size.toFloat()
        val n = max(3, (h / (RING_STEP * size)).roundToInt())
        val step = h.toFloat() / n
        val ring = if (open) openRing else shutRing
        val left = (if (open) -RING_OPEN / 2 else -RING_OUT) * k
        val right = left + (if (open) RING_OPEN else RING_SHUT) * k
        val high = RING_HIGH * k
        face.alpha = alpha
        for (i in 0 until n) {
            val y = (i + 0.5f) * step
            to.set(left, y - high / 2, right, y + high / 2)
            c.drawBitmap(ring, null, to, face)
        }
        face.alpha = 255
    }

    companion object {
        /** A picture's pixels to a unit, enough for a page that fills a tablet's screen twice over. */
        private const val FINE = 8f

        /** A ribbon's end: how much wider than the ribbon its picture is, and how much longer than what hangs. */
        private const val END_W = 2f
        private const val END_H = 1.2f

        const val RING_STEP = 23.0
        private const val RING_OPEN = 29f
        const val RING_SHUT = 23f
        const val RING_OUT = 8f
        const val RING_HIGH = 13f

        private val openRing by lazy { ring(open = true) }

        /** A ring of a shut book's wire, [RING_SHUT] by [RING_HIGH], of which [RING_OUT] stands out past the cover's edge. */
        val shutRing: Bitmap by lazy { ring(open = false) }

        private fun swallowTail(cloth: Cloth): Bitmap {
            val w = 72f
            val long = 150f
            val b = Bitmap.createBitmap((w * END_W).toInt(), (long * END_H).toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val l = w * (END_W - 1) / 2
            val p = Path().apply {
                moveTo(l, 0f); lineTo(l + w, 0f); lineTo(l + w, long); lineTo(l + w / 2, long - w * 0.42f); lineTo(l, long); close()
            }
            val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x4D160A10
                maskFilter = android.graphics.BlurMaskFilter(9f, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            c.save()
            c.translate(5f, 7f)
            c.drawPath(p, shade)
            c.restore()
            val across = Matrix().apply { setScale(w, 1f); postTranslate(l, 0f) }
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(
                0f, 0f, 1f, 0f,
                intArrayOf(cloth.tone(0.76), cloth.tone(0.98), cloth.tone(1.16), cloth.tone(1.0), cloth.tone(0.78)), floatArrayOf(0f, 0.16f, 0.36f, 0.66f, 1f), Shader.TileMode.CLAMP,
            ).apply { setLocalMatrix(across) } }
            c.drawPath(p, fill)
            b.setHasMipMap(true)
            return b
        }

        /** One ring seen from above: a loop of wire, through a hole in each page when [open], else through the cover and round its edge. */
        private fun ring(open: Boolean): Bitmap {
            val w = if (open) RING_OPEN else RING_SHUT
            val b = Bitmap.createBitmap((w * FINE).toInt(), (RING_HIGH * FINE).toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.scale(FINE, FINE)
            val mid = RING_HIGH / 2
            val from = 3.2f
            val to = w - 3.2f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            // The holes the wire goes through, lit at their lower edge.
            for (x in if (open) floatArrayOf(from + 0.6f, to - 0.6f) else floatArrayOf(to - 0.6f)) {
                paint.color = 0x80FFFFFF.toInt()
                c.drawCircle(x, mid + 0.6f, 2.5f, paint)
                paint.color = 0xFF2C262C.toInt()
                c.drawCircle(x, mid, 2.5f, paint)
            }
            val loop = RectF(from, mid - 3.1f, to, mid + 3.1f)
            val wire = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.9f }
            wire.color = 0x59000000
            wire.maskFilter = android.graphics.BlurMaskFilter(0.9f, android.graphics.BlurMaskFilter.Blur.NORMAL)
            c.save()
            c.translate(0.5f, 1.5f)
            c.drawOval(loop, wire)
            c.restore()
            wire.maskFilter = null
            wire.color = 0xFF56535A.toInt()
            c.drawOval(loop, wire)
            wire.strokeWidth = 1.35f
            wire.shader = LinearGradient(
                0f, mid - 4.1f, 0f, mid + 4.1f,
                intArrayOf(0xFFF6F5F8.toInt(), 0xFFC9C7CD.toInt(), 0xFF85828A.toInt(), 0xFFD9D7DD.toInt(), 0xFF9A979F.toInt()), floatArrayOf(0f, 0.3f, 0.5f, 0.78f, 1f), Shader.TileMode.CLAMP,
            )
            c.drawOval(loop, wire)
            // Drawn a good deal smaller than it is made.
            b.setHasMipMap(true)
            return b
        }
    }
}
