package com.xnotes.platform

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.text.TextPaint
import com.xnotes.core.model.FrontDesign
import com.xnotes.core.model.FrontPage
import com.xnotes.core.pal.FontFace
import com.xnotes.platform.CoverPainter.at
import com.xnotes.platform.CoverPainter.flower
import com.xnotes.platform.CoverPainter.leaf
import com.xnotes.platform.CoverPainter.star
import com.xnotes.platform.CoverPainter.twig
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Efnotes: draws the first pages of notes, the same whether one is being tried in its window or kept with its note. A
 * page is measured in its own units, 200 to its width and 284 to its height; on paper of another shape the drawing
 * stands in the middle. Where there is no name, a line is left for writing it. Not for the main thread.
 */
object FrontPainter {

    /** What is printed on them around the name, in the app's language. */
    class Words(val wreath: String, val classic: String, val classicUnder: String, val night: String, val nightUnder: String, val label: String)

    private const val W = 200f
    private const val H = 284f

    private const val BOOK = "Playfair Display"
    private const val ELEGANT = "Dancing Script"
    private const val HAND = "Caveat"
    private const val PLAIN = "Roboto"

    private fun rgb(c: Int) = c or (0xFF shl 24)

    /** A picture [width] by [height] of [front]. */
    fun picture(front: FrontPage, words: Words, width: Int, height: Int): Bitmap {
        val out = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val k = min(width / W, height / H)
        Sheet(Canvas(out), width / k, height / k, k, front, words).draw()
        out.setHasAlpha(false)
        return out
    }

    private class Sheet(val c: Canvas, val w: Float, val h: Float, val k: Float, val front: FrontPage, val words: Words) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val name = front.name.trim()
        val year = front.year.trim()

        fun draw() {
            c.scale(k, k)
            c.drawColor(front.design.paper.toArgb())
            // What is all over the page goes by the page; what stands in its middle, by the drawing's own.
            when (front.design) {
                FrontDesign.LABEL -> gingham()
                FrontDesign.NIGHT -> stars()
                else -> {}
            }
            if (front.design == FrontDesign.BARE) return bare()
            c.translate((w - W) / 2f, (h - H) / 2f)
            when (front.design) {
                FrontDesign.WREATH -> wreath()
                FrontDesign.CLASSIC -> classic()
                FrontDesign.PHOTO -> photo()
                FrontDesign.NIGHT -> night()
                FrontDesign.LABEL -> label()
                FrontDesign.BARE -> {}
            }
        }

        // --- letters and lines ---

        /** [text] with its foot at [y], in the middle or from [x], smaller where it would be wider than [room]. */
        fun say(
            text: String, y: Float, font: String, size: Float, ink: Int, x: Float = W / 2f, room: Float = 150f,
            bold: Boolean = false, italic: Boolean = false, spread: Float = 0f, left: Boolean = false,
        ) {
            if (text.isEmpty()) return
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
                val face = FontCatalog.resolve(FontFace(font), bold = bold, italic = italic)
                typeface = face.typeface
                isFakeBoldText = face.fakeBold
                if (face.fakeItalic) textSkewX = -0.22f
                textSize = size
                letterSpacing = spread
                color = rgb(ink)
                textAlign = if (left) Paint.Align.LEFT else Paint.Align.CENTER
            }
            val wide = p.measureText(text)
            if (wide > room) p.textSize = size * room / wide
            c.drawText(text, x, y, p)
        }

        fun line(x0: Float, x1: Float, y: Float, thick: Float, ink: Int) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = thick
            paint.color = rgb(ink)
            c.drawLine(x0, y, x1, y, paint)
            paint.style = Paint.Style.FILL
        }

        /** The name, or a line to write it on. */
        fun name(y: Float, font: String, size: Float, ink: Int, room: Float, rule: Int, bold: Boolean = false, italic: Boolean = false) {
            if (name.isEmpty()) line(W / 2f - min(room, 100f) / 2f, W / 2f + min(room, 100f) / 2f, y + 1.5f, 0.7f, rule)
            else say(name, y, font, size, ink, room = room, bold = bold, italic = italic)
        }

        fun fill(ink: Int) = paint.apply { style = Paint.Style.FILL; color = rgb(ink); alpha = 255 }

        // --- the pages ---

        private fun wreath() {
            c.at(100f, 130f) {
                for (i in 0 until 22) at(0f, 0f, i * 360f / 22f) {
                    at(0f, -66f, if (i % 2 == 1) 62f else 118f) { drawPath(leaf(17f), fill(if (i % 3 != 0) 0xA9C4A4 else 0x8FB08C)) }
                    at(0f, -66f, if (i % 2 == 1) -8f else 10f) { drawPath(leaf(14f), fill(0xBCD0B4)) }
                }
                for ((turn, r, ink) in FLOWERS) at(0f, 0f, turn) { flower(0f, -66f, r, turn, fill(ink), rgb(0xF6DC8E)) }
            }
            say(words.wreath, 116f, BOOK, 8f, 0x8A8078, room = 104f)
            name(136f, ELEGANT, 17f, 0x8D4A63, 106f, 0xCFC4BC)
            say(year, 152f, BOOK, 8f, 0x8A8078, room = 90f)
        }

        private fun classic() {
            val ink = 0x7A2A4D
            fill(ink).style = Paint.Style.STROKE
            paint.strokeWidth = 1.6f
            c.drawRoundRect(26f, 52f, 174f, 228f, 2f, 2f, paint)
            paint.strokeWidth = 0.7f
            c.drawRoundRect(31f, 57f, 169f, 223f, 1f, 1f, paint)
            fill(ink)
            c.twig(78f, 128f, -52f, paint, 44f, 5)
            c.twig(122f, 128f, 52f, paint, 44f, 5)
            c.at(100f, 96f) { drawPath(star(9f), paint) }
            say(words.classic, 150f, BOOK, 8.5f, ink, room = 122f, spread = 0.235f)
            if (name.isNotEmpty()) say(name, 174f, BOOK, 16f, 0x3A2A2E, room = 118f, italic = true)
            line(50f, 150f, 182f, 0.8f, ink)
            say(words.classicUnder, 200f, BOOK, 7f, ink, room = 124f, spread = 0.2f)
        }

        private fun photo() {
            val photo = front.photo?.let { ImageDecoder.decodeSampledFile(it.path, (110 * k).roundToInt().coerceAtLeast(64), (110 * k).roundToInt().coerceAtLeast(64)) }
            fill(0xE7EEF5)
            if (photo != null) {
                val s = 100f / min(photo.width, photo.height)
                paint.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate(100f - photo.width * s / 2f, 104f - photo.height * s / 2f) })
                }
            }
            c.drawCircle(100f, 104f, 50f, paint)
            paint.shader = null
            fill(0xA9CBE8).style = Paint.Style.STROKE
            paint.strokeWidth = 1.4f
            c.drawCircle(100f, 104f, 54f, paint)
            name(186f, PLAIN, 14f, 0x1F2A3A, 156f, 0xC6D3DE, bold = true)
            say(front.title.trim(), 202f, PLAIN, 8.5f, 0x8E8E93)
            line(86f, 114f, 214f, 0.8f, 0xA9CBE8)
            say(year, 230f, PLAIN, 8.5f, 0x8E8E93)
        }

        private fun stars() {
            fill(0xC9CBF0)
            for ((x, y, r) in STARS) c.at(x / W * w, y / H * h) { drawPath(star(r), paint) }
        }

        private fun night() {
            // The moon is a disc with a bite of a smaller one out of it.
            val disc = Path().apply { addCircle(104f, 86f, 25f, Path.Direction.CW) }
            val bite = Path().apply { addCircle(115f, 78f, 21f, Path.Direction.CW) }
            disc.op(bite, Path.Op.DIFFERENCE)
            c.drawPath(disc, fill(0xF0CF8A))
            say(words.night, 150f, BOOK, 9f, 0x9A9CC0)
            name(174f, ELEGANT, 20f, 0xF6ECD2, 150f, 0x5D6088)
            say(words.nightUnder, 192f, BOOK, 9f, 0x9A9CC0)
        }

        /** A word over a word, standing on the page's foot at its left. */
        private fun bare() {
            val up = h - H
            val room = w - 48f
            if (name.isEmpty()) {
                line(24f, 124f, 222f + up, 0.8f, 0xC4C4CA)
            } else {
                // The last name stands alone under the others; a single name has the lower line to itself.
                val cut = name.lastIndexOf(' ')
                if (cut > 0) say(name.substring(0, cut).trim(), 196f + up, PLAIN, 25f, 0x111111, x = 24f, room = room, bold = true, left = true)
                say(name.substring(cut + 1), 222f + up, PLAIN, 25f, 0x111111, x = 24f, room = room, bold = true, left = true)
            }
            line(24f, 52f, 236f + up, 3f, 0xCD366D)
            say(year, 254f + up, PLAIN, 9f, 0x8E8E93, x = 24f, room = room, left = true)
        }

        private fun gingham() {
            paint.color = Color.argb(77, 0xF0, 0xA9, 0xBD)
            // Stripes both ways, one wash where they cross.
            val cloth = Path()
            val across = Path()
            var x = 0f
            while (x < w) { cloth.addRect(x, 0f, x + 10f, h, Path.Direction.CW); x += 20f }
            var y = 0f
            while (y < h) { across.addRect(0f, y, w, y + 10f, Path.Direction.CW); y += 20f }
            cloth.op(across, Path.Op.UNION)
            c.drawPath(cloth, paint)
        }

        /** A plate with its corners bitten off, [r] deep. */
        private fun notched(x0: Float, y0: Float, x1: Float, y1: Float, r: Float) = Path().apply {
            moveTo(x0 + r, y0)
            lineTo(x1 - r, y0)
            arcTo(x1 - r, y0 - r, x1 + r, y0 + r, 180f, -90f, false)
            lineTo(x1, y1 - r)
            arcTo(x1 - r, y1 - r, x1 + r, y1 + r, 270f, -90f, false)
            lineTo(x0 + r, y1)
            arcTo(x0 - r, y1 - r, x0 + r, y1 + r, 0f, -90f, false)
            lineTo(x0, y0 + r)
            arcTo(x0 - r, y0 - r, x0 + r, y0 + r, 90f, -90f, false)
            close()
        }

        private fun label() {
            val plate = notched(28f, 96f, 172f, 180f, 8f)
            c.drawPath(plate, fill(0xFFFDF8))
            fill(0xDC8FA6).style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            c.drawPath(plate, paint)
            paint.strokeWidth = 0.7f
            c.drawPath(notched(33f, 101f, 167f, 175f, 8f), paint)
            say(words.label, 120f, PLAIN, 7.5f, 0xB08795)
            if (name.isNotEmpty()) say(name, 139f, HAND, 19f, 0x7A3E55, room = 118f)
            line(50f, 150f, 144f, 0.8f, 0xECCBD2)
            say(year, 164f, HAND, 15f, 0x7A3E55, room = 110f)
        }
    }

    private val FLOWERS = listOf(
        Triple(0f, 13f, 0xF0A9BD), Triple(42f, 9f, 0xF6CBB0), Triple(-40f, 9f, 0xD8C4EE),
        Triple(150f, 9f, 0xF6CBB0), Triple(180f, 12f, 0xD8C4EE), Triple(212f, 9f, 0xF0A9BD),
    )
    private val STARS = listOf(
        Triple(40f, 50f, 5f), Triple(156f, 46f, 4f), Triple(166f, 108f, 5f), Triple(34f, 120f, 4f), Triple(60f, 90f, 2.5f), Triple(146f, 78f, 2.5f),
        Triple(50f, 216f, 4f), Triple(152f, 224f, 5f), Triple(100f, 246f, 3f), Triple(28f, 178f, 2.5f), Triple(174f, 170f, 2.5f),
    )
}
