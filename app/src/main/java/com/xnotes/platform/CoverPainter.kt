package com.xnotes.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import com.xnotes.core.model.CoverArt
import com.xnotes.core.model.CoverTag
import com.xnotes.core.model.Motif
import com.xnotes.core.model.PhotoLayout
import com.xnotes.core.pal.FontFace
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Efnotes: draws the covers made in the app, the same whether a cover is being tried in its window or kept with its note.
 * Everything is measured in the cover's own units, 200 to its width; the patterns are shapes, so they are as sharp on a
 * whole page as on a tile. Not for the main thread: a whole cover takes a few hundredths of a second.
 */
object CoverPainter {

    /** What a picture is of: a whole cover, a piece of its cloth, its label alone, or its lettering on nothing, in its colour. */
    enum class Cut { COVER, CLOTH, LABEL, LETTERS }

    private val CREAM = Color.rgb(0xF3, 0xDE, 0xB4)
    private val CARD = Color.rgb(0xF8, 0xF1, 0xE2)
    private val GOLD = Color.rgb(0xE3, 0xC9, 0x8E)
    private val OLD_GOLD = Color.rgb(0xB9, 0x9A, 0x63)

    /** The cloth's picture covers so much of the paper, whose usual width is the second of these. */
    private const val CLOTH_MM = 300f
    private const val PAGE_MM = 210f

    /** A picture [width] by [height] of [art]; of its label alone, [art]'s name is only shown where there is no label. */
    fun picture(art: CoverArt, width: Int, height: Int, cut: Cut = Cut.COVER): Bitmap {
        val out = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val k = when (cut) {
            Cut.COVER -> min(width / 200f, height / 281f)
            Cut.CLOTH -> width / 124f
            Cut.LABEL -> width / 156f
            Cut.LETTERS -> width / 62f
        }
        Sheet(Canvas(out), width / k, height / k, k, art, cut).draw()
        if (cut != Cut.LETTERS) out.setHasAlpha(false)
        return out
    }

    /** The paper a cover is lined with: [motif] in [color] on a pale ground of it, [width] by [height]. */
    fun lining(motif: Motif, color: Int, width: Int, height: Int): Bitmap {
        val out = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val k = min(width, height) / 200f
        val pale = light(color) > PALE
        Canvas(out).apply {
            scale(k, k)
            drawColor(liningGround(color))
            shader(motif, color, k, if (pale) tone(color, -0.12f) else color, Color.rgb(0xF6, 0xE7, 0xB8))?.let { s -> drawPaint(Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = s }) }
        }
        out.setHasAlpha(false)
        return out
    }

    /** What a [lining] of [color] has between its figures. */
    fun liningGround(color: Int): Int = tone(color, if (light(color) > PALE) 0.62f else 0.74f)

    /** [c] lighter by [by], or darker when that is below nought. */
    private fun tone(c: Int, by: Float): Int {
        fun f(v: Int) = (if (by < 0) v * (1 + by) else v + (255 - v) * by).roundToInt().coerceIn(0, 255)
        return Color.rgb(f(Color.red(c)), f(Color.green(c)), f(Color.blue(c)))
    }

    private fun light(c: Int): Float = (Color.red(c) * 0.299f + Color.green(c) * 0.587f + Color.blue(c) * 0.114f) / 255f

    /** What figures of [motif] on cloth of [base] are dyed, and the eyes of its flowers. */
    private fun figure(motif: Motif, base: Int): Int = when {
        // On near white they can only be darker.
        light(base) > 0.87f -> tone(base, -0.13f)
        light(base) > PALE -> tone(base, 0.66f)
        motif == Motif.STARS -> CREAM
        else -> tone(base, when (motif) { Motif.FLOWERS -> 0.7f; Motif.STRIPES -> 0.34f; Motif.DOTS, Motif.WAVES -> 0.46f; else -> 0.52f })
    }

    private fun eye(base: Int): Int = if (light(base) > 0.5f) Color.rgb(0xE8, 0xB8, 0x4A) else tone(base, -0.16f)

    private const val PALE = 0.68f

    // --- the patterns ---

    private class Tile(val w: Float, val h: Float, val wraps: Boolean, val draw: Canvas.(Paint, Int) -> Unit)

    internal fun Canvas.at(x: Float, y: Float, turn: Float = 0f, draw: Canvas.() -> Unit) {
        val n = save()
        translate(x, y)
        rotate(turn)
        draw()
        restoreToCount(n)
    }

    internal fun leaf(l: Float) = Path().apply {
        cubicTo(l * 0.28f, -l * 0.34f, l * 0.28f, -l * 0.72f, 0f, -l)
        cubicTo(-l * 0.28f, -l * 0.72f, -l * 0.28f, -l * 0.34f, 0f, 0f)
    }

    internal fun Canvas.flower(x: Float, y: Float, r: Float, turn: Float, p: Paint, eye: Int) = at(x, y, turn) {
        for (i in 0 until 5) at(0f, 0f, i * 72f) { drawOval(-r * 0.42f, -r * 1.22f, r * 0.42f, -r * 0.02f, p) }
        val petals = p.color
        p.color = eye
        drawCircle(0f, 0f, r * 0.28f, p)
        p.color = petals
    }

    internal fun Canvas.twig(x: Float, y: Float, turn: Float, p: Paint, l: Float = 34f, pairs: Int = 4) = at(x, y, turn) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.3f
        p.strokeCap = Paint.Cap.ROUND
        drawPath(Path().apply { cubicTo(l * 0.06f, -l * 0.35f, -l * 0.05f, -l * 0.7f, 0f, -l) }, p)
        p.style = Paint.Style.FILL
        for (i in 0 until pairs) {
            val up = -l * (0.16f + 0.78f * i / pairs)
            val size = l * 0.26f * (1f - i.toFloat() / pairs * 0.45f)
            at(0f, up, 52f) { drawPath(leaf(size), p) }
            at(0f, up - l * 0.05f, -52f) { drawPath(leaf(size), p) }
        }
        at(0f, -l * 0.96f) { drawPath(leaf(l * 0.2f), p) }
    }

    internal fun star(r: Float) = Path().apply {
        val k = r / 10f
        moveTo(0f, -10f * k)
        cubicTo(1.2f * k, -3f * k, 3f * k, -1.2f * k, 10f * k, 0f)
        cubicTo(3f * k, 1.2f * k, 1.2f * k, 3f * k, 0f, 10f * k)
        cubicTo(-1.2f * k, 3f * k, -3f * k, 1.2f * k, -10f * k, 0f)
        cubicTo(-3f * k, -1.2f * k, -1.2f * k, -3f * k, 0f, -10f * k)
        close()
    }

    private fun tileOf(motif: Motif): Tile? = when (motif) {
        Motif.STRIPES -> Tile(20f, 20f, false) { p, _ -> drawRect(0f, 0f, 8f, 20f, p) }
        Motif.DOTS -> Tile(28f, 28f, false) { p, _ -> drawCircle(7f, 7f, 3.3f, p); drawCircle(21f, 21f, 3.3f, p) }
        Motif.CHECKS -> Tile(24f, 24f, false) { p, _ ->
            p.alpha = 140
            drawRect(0f, 0f, 12f, 24f, p)
            drawRect(12f, 0f, 24f, 12f, p)
            p.alpha = 178
            drawRect(0f, 0f, 12f, 12f, p)
            p.alpha = 255
        }
        Motif.FLOWERS -> Tile(72f, 72f, true) { p, eye ->
            flower(18f, 20f, 11f, 10f, p, eye)
            flower(54f, 54f, 11f, 40f, p, eye)
            flower(56f, 14f, 5.5f, 0f, p, eye)
            flower(18f, 58f, 5.5f, 20f, p, eye)
            for ((x, y, l, turn) in listOf(listOf(30f, 30f, 11f, 120f), listOf(7f, 33f, 10f, 210f), listOf(66f, 64f, 11f, 130f), listOf(43f, 66f, 10f, 215f))) at(x, y, turn) { drawPath(leaf(l), p) }
            for ((x, y) in listOf(37f to 8f, 36f to 44f, 68f to 34f, 4f to 46f)) drawCircle(x, y, 1.7f, p)
        }
        Motif.LEAVES -> Tile(64f, 76f, true) { p, _ -> twig(17f, 38f, 18f, p); twig(49f, 76f, -18f, p) }
        Motif.WAVES -> Tile(44f, 22f, false) { p, _ ->
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            for (r in listOf(18f, 12.5f, 7f)) drawCircle(22f, 22f, r, p)
            p.style = Paint.Style.FILL
        }
        Motif.STARS -> Tile(66f, 66f, true) { p, _ ->
            at(16f, 16f) { drawPath(star(8f), p) }
            at(50f, 46f) { drawPath(star(6f), p) }
            drawCircle(46f, 14f, 1.8f, p)
            drawCircle(18f, 48f, 1.8f, p)
            drawCircle(34f, 32f, 1.3f, p)
            drawCircle(60f, 26f, 1.3f, p)
        }
        // Cloth is what every cover is made of; brown paper is for folders.
        Motif.PLAIN, Motif.LINEN, Motif.KRAFT -> null
    }

    /** One tile of [motif] repeated over everything, [k] pixels to a unit. */
    private fun shader(motif: Motif, base: Int, k: Float, figures: Int = figure(motif, base), eyes: Int = eye(base)): Shader? {
        val t = tileOf(motif) ?: return null
        val (w, h) = (t.w * k).roundToInt().coerceAtLeast(4) to (t.h * k).roundToInt().coerceAtLeast(4)
        val one = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(one)
        c.scale(w / t.w, h / t.h)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = figures }
        // What hangs over an edge goes on in the next tile.
        for (x in if (t.wraps) -1..1 else 0..0) for (y in if (t.wraps) -1..1 else 0..0) c.at(x * t.w, y * t.h) { t.draw(this, p, eyes) }
        return BitmapShader(one, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(t.w / w, t.h / h) })
        }
    }

    // --- the cloth ---

    private var cloth: Bitmap? = null

    /** The app's book cloth, light and shade alone; its picture is read once. */
    @Synchronized
    private fun cloth(): Bitmap? = cloth ?: TemplateLibrary.bundledPicture("xtemplate.examples.cover-book-cloth", "images/cloth.webp")
        ?.let { BitmapFactory.decodeFile(it.path) }?.also { cloth = it }

    // --- the cover ---

    /** A name as it is to be set: in one line or two, no wider than it may be. */
    private class Words(val lines: List<String>, val paint: TextPaint) {
        val line = paint.textSize * 1.02f
        val width = lines.maxOfOrNull { paint.measureText(it) } ?: 0f
        val height get() = line * lines.size

        fun draw(c: Canvas, x: Float, y: Float) {
            val m = paint.fontMetrics
            lines.forEachIndexed { i, s -> c.drawText(s, x, y + (i - (lines.size - 1) / 2f) * line - (m.ascent + m.descent) / 2f, paint) }
        }
    }

    private class Sheet(val c: Canvas, val w: Float, val h: Float, val k: Float, val art: CoverArt, val cut: Cut) {
        val base = art.color.toArgb() or (0xFF shl 24)
        val pale = light(base) > PALE

        /** The cover's middle, its spine left out. */
        val middle = w * if (cut == Cut.COVER) 0.5225f else 0.5f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        fun draw() {
            c.scale(k, k)
            if (cut == Cut.LETTERS) return words(1f, w, base).draw(c, middle, h / 2f)
            c.drawColor(base)
            if (art.layout != PhotoLayout.FULL) ground()
            when {
                cut == Cut.CLOTH -> {}
                cut == Cut.LABEL -> label(h / 2f)
                art.layout != null -> photos(art.layout)
                // A label with no name on it is there to be written on by hand.
                art.title.isNotBlank() || art.tag != CoverTag.NONE -> label(h * if (art.tag == CoverTag.NONE) 0.46f else 0.3f)
            }
            if (cut == Cut.COVER) sticker()
        }

        private fun ground() {
            val whole = RectF(0f, 0f, w, h)
            if (art.layout == null) shader(art.motif, base, k)?.let { paint.shader = it; c.drawRect(whole, paint) }
            cloth()?.let { weave ->
                val s = 200f * CLOTH_MM / PAGE_MM / weave.width
                paint.shader = BitmapShader(weave, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply { setLocalMatrix(Matrix().apply { setScale(s, s) }) }
                c.drawRect(whole, paint)
            }
            paint.shader = null
        }

        private fun words(size: Float, room: Float, ink: Int, title: String = art.title.trim()): Words {
            val l = art.lettering
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
                typeface = FontCatalog.resolve(FontFace(l.font), bold = l.bold, italic = false).typeface
                textSize = l.size * size
                color = ink
                textAlign = Paint.Align.CENTER
            }
            val full = p.textSize
            val wide = p.measureText(title)
            if (wide <= room) return Words(listOf(title), p)
            // A long name goes on two lines where it can, and is written smaller before any of it is left out.
            val gaps = title.indices.filter { title[it] == ' ' }
            val split = if (wide > room * 1.25f) gaps.minByOrNull { max(p.measureText(title, 0, it), p.measureText(title, it + 1, title.length)) } else null
            val lines = if (split == null) listOf(title) else listOf(title.substring(0, split), title.substring(split + 1))
            p.textSize = (full * room / lines.maxOf { p.measureText(it) }).coerceIn(full * 0.5f, full * if (split == null) 1f else 0.86f)
            return Words(lines.map { TextUtils.ellipsize(it, p, room, TextUtils.TruncateAt.END).toString() }, p)
        }

        /** What is written on the cloth itself. */
        private fun clothInk() = if (pale) tone(base, -0.66f) else CREAM

        private fun onCloth(size: Float, y: Float) {
            if (art.title.isBlank()) return
            val name = words(size, w * 0.8f, clothInk())
            if (!pale) name.paint.setShadowLayer(0.9f, 0f, 0.8f, 0x50000000)
            name.draw(c, middle, y)
        }

        private fun shadow(y: Float, blur: Float, draw: (Paint) -> Unit) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x48000000; maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
            c.at(0f, y) { draw(p) }
        }

        // --- its label ---

        private fun label(y: Float) {
            val bare = cut == Cut.LABEL
            if (art.tag == CoverTag.NONE) {
                if (!bare) return onCloth(1.28f, y)
                return words(1.1f, 120f, clothInk(), art.title).draw(c, middle, y)
            }
            val edge = tone(base, -0.25f)
            val name = if (bare || art.title.isBlank()) null else words(1f, if (art.tag == CoverTag.OVAL) 112f else 124f, tone(base, if (pale) -0.62f else -0.46f))
            val tall = ((name?.lines?.size ?: 1) - 1) * (name?.line ?: 0f)
            val need = name?.width ?: 0f
            fun box(w: Float, h: Float, pad: Float) = max(w, need + pad).let { bw -> RectF(middle - bw / 2f, y - (h + tall) / 2f, middle + bw / 2f, y + (h + tall) / 2f) }
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            fun line(draw: (Paint) -> Unit) = draw(Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.1f; color = edge })
            when (art.tag) {
                CoverTag.CLASSIC -> {
                    val r = box(116f, 44f, 28f)
                    val card = notched(r, 6f)
                    shadow(1f, 1.6f) { c.drawPath(card, it) }
                    c.drawPath(card, p.apply { color = Color.rgb(0xF4, 0xEC, 0xD8) })
                    line { c.drawPath(notched(RectF(r).apply { inset(3.4f, 3.4f) }, 6.6f), it) }
                }
                CoverTag.OVAL -> {
                    val r = box(116f, 60f, 40f)
                    shadow(1f, 1.6f) { c.drawOval(r, it) }
                    c.drawOval(r, p.apply { color = CARD })
                    line { c.drawOval(RectF(r).apply { inset(4f, 4f) }, it) }
                }
                CoverTag.PLAIN -> {
                    val r = box(120f, 42f, 24f)
                    shadow(1f, 1.6f) { c.drawRoundRect(r, 7f, 7f, it) }
                    c.drawRoundRect(r, 7f, 7f, p.apply { color = Color.rgb(0xFF, 0xFA, 0xF0) })
                }
                CoverTag.RIBBON -> {
                    val r = box(110f, 34f, 20f)
                    val ends = Path().apply {
                        for (s in listOf(-1f, 1f)) {
                            val x = if (s < 0) r.left else r.right
                            moveTo(x - s * 8f, r.top + 10f)
                            lineTo(x + s * 14f, r.top + 10f)
                            lineTo(x + s * 6.5f, (r.top + 10f + r.bottom + 8f) / 2f)
                            lineTo(x + s * 14f, r.bottom + 8f)
                            lineTo(x - s * 8f, r.bottom + 8f)
                            close()
                        }
                    }
                    shadow(1f, 1.6f) { c.drawPath(ends, it); c.drawRect(r, it) }
                    c.drawPath(ends, p.apply { color = Color.rgb(0xE6, 0xD8, 0xBB) })
                    c.drawPath(
                        Path().apply {
                            for (s in listOf(-1f, 1f)) {
                                val x = if (s < 0) r.left else r.right
                                moveTo(x, r.bottom); lineTo(x - s * 8f, r.bottom + 8f); lineTo(x - s * 8f, r.bottom); close()
                            }
                        },
                        p.apply { color = Color.rgb(0xC9, 0xB8, 0x8F) },
                    )
                    c.drawRect(r, p.apply { color = CARD })
                }
                CoverTag.NONE -> {}
            }
            name?.draw(c, middle, y)
        }

        /** [r] with its corners cut in round, [n] deep. */
        private fun notched(r: RectF, n: Float) = Path().apply {
            moveTo(r.left + n, r.top)
            lineTo(r.right - n, r.top)
            arcTo(RectF(r.right - n, r.top - n, r.right + n, r.top + n), 180f, -90f)
            lineTo(r.right, r.bottom - n)
            arcTo(RectF(r.right - n, r.bottom - n, r.right + n, r.bottom + n), 270f, -90f)
            lineTo(r.left + n, r.bottom)
            arcTo(RectF(r.left - n, r.bottom - n, r.left + n, r.bottom + n), 0f, -90f)
            lineTo(r.left, r.top + n)
            arcTo(RectF(r.left - n, r.top - n, r.left + n, r.top + n), 90f, -90f)
            close()
        }

        // --- its photos ---

        /** Photo [i] of the cover, its turn coming round again when there are fewer, filling [r]. */
        private fun photo(i: Int, r: RectF, draw: (Paint) -> Unit = { c.drawRect(r, it) }): Bitmap? {
            val file = art.photos.getOrNull(i % art.photos.size.coerceAtLeast(1)) ?: return null
            val (pw, ph) = (r.width() * k).roundToInt().coerceAtLeast(1) to (r.height() * k).roundToInt().coerceAtLeast(1)
            // Large enough to fill it whichever way the photo lies.
            val size = ImageDecoder.probeFile(file.path) ?: return null
            val fill = max(pw / size.width.toFloat(), ph / size.height.toFloat())
            val bmp = ImageDecoder.cachedSampledFile(file.path, (size.width * fill).roundToInt(), (size.height * fill).roundToInt()) ?: return null
            val s = max(r.width() / bmp.width, r.height() / bmp.height)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            p.shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate(r.centerX() - bmp.width * s / 2f, r.centerY() - bmp.height * s / 2f) })
            }
            draw(p)
            return bmp
        }

        private fun part(x: Float, y: Float, pw: Float, ph: Float) = RectF(w * x, h * y, w * (x + pw), h * (y + ph))

        private fun photos(layout: PhotoLayout) {
            val gold = if (pale) OLD_GOLD else GOLD
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            val big = 1.28f
            when (layout) {
                PhotoLayout.FULL -> {
                    photo(0, RectF(0f, 0f, w, h))
                    if (art.title.isNotBlank()) {
                        paint.shader = LinearGradient(0f, h, 0f, h * 0.52f, 0x96000000.toInt(), 0, Shader.TileMode.CLAMP)
                        c.drawRect(0f, h * 0.5f, w, h, paint)
                        paint.shader = null
                        words(big, w * 0.82f, Color.WHITE).apply { paint.setShadowLayer(2f, 0f, 1f, 0x80000000.toInt()) }.draw(c, middle, h * 0.855f)
                    }
                }
                PhotoLayout.WINDOW -> {
                    val r = part(0.2f, 0.17f, 0.66f, 0.44f)
                    photo(0, r) { c.drawRoundRect(r, 4f, 4f, it) }
                    sunk(r)
                    onCloth(big, h * 0.765f)
                }
                PhotoLayout.OVAL -> {
                    val r = part(0.21f, 0.14f, 0.64f, 0.52f)
                    photo(0, r) { c.drawOval(r, it) }
                    line.color = gold
                    line.strokeWidth = 3f
                    c.drawOval(RectF(r).apply { inset(-1.4f, -1.4f) }, line)
                    line.strokeWidth = 1.2f
                    c.drawOval(RectF(r).apply { inset(-5.6f, -5.6f) }, line)
                    onCloth(big, h * 0.81f)
                }
                PhotoLayout.POLAROID -> {
                    val side = min(w * 0.64f, h * 0.5f)
                    val left = middle - side / 2f + w * 0.0175f
                    val card = RectF(left, h * 0.2f, left + side, h * 0.2f + side * 1.19f)
                    c.at(card.centerX(), card.centerY(), -4f) {
                        translate(-card.centerX(), -card.centerY())
                        shadow(2.2f, 4f) { drawRect(card, it) }
                        drawRect(card, paint.apply { color = Color.rgb(0xFD, 0xFC, 0xF8) })
                        val m = side * 0.06f
                        photo(0, RectF(card.left + m, card.top + m, card.right - m, card.top + m + side * 0.88f))
                        if (art.title.isNotBlank()) words(0.86f, side * 0.84f, Color.rgb(0x4A, 0x44, 0x50)).draw(this, card.centerX(), card.bottom - side * 0.125f)
                    }
                }
                PhotoLayout.HALF -> {
                    photo(0, RectF(0f, 0f, w, h * 0.56f))
                    c.drawRect(0f, h * 0.56f, w, h * 0.56f + 3f, paint.apply { color = gold })
                    onCloth(big * 1.06f, h * 0.75f)
                }
                PhotoLayout.COLLAGE -> {
                    val (pw, ph) = w * 0.36f to h * 0.29f
                    val gap = w * 0.03f
                    for (i in 0 until 4) {
                        val x = middle - pw - gap / 2f + (i % 2) * (pw + gap)
                        val y = h * 0.1f + (i / 2) * (ph + gap)
                        val r = RectF(x, y, x + pw, y + ph)
                        shadow(0.8f, 1.4f) { c.drawRect(r, it) }
                        photo(i, r)
                    }
                    onCloth(big, h * 0.845f)
                }
                PhotoLayout.STRIP -> {
                    val r = RectF(0f, h * 0.3f, w, h * 0.64f)
                    photo(0, r)
                    paint.color = if (pale) tone(base, -0.3f) else tone(base, 0.8f)
                    c.drawRect(r.left, r.top, r.right, r.top + 2f, paint)
                    c.drawRect(r.left, r.bottom - 2f, r.right, r.bottom, paint)
                    onCloth(big, h * 0.175f)
                    if (art.year > 0) {
                        val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                            typeface = FontCatalog.resolve(FontFace("Roboto"), bold = false, italic = false).typeface
                            textSize = 16f
                            letterSpacing = 0.24f
                            color = clothInk()
                            textAlign = Paint.Align.CENTER
                        }
                        Words(listOf(art.year.toString()), p).draw(c, middle + 1.9f, h * 0.775f)
                    }
                }
                PhotoLayout.FRAME -> {
                    val r = part(0.14f, 0.09f, 0.76f, 0.82f)
                    val bmp = photo(0, r)
                    line.color = gold
                    line.strokeWidth = 1.5f
                    c.drawRect(RectF(r).apply { inset(-0.75f, -0.75f) }, line)
                    if (art.title.isNotBlank()) {
                        val bright = bmp == null || lightUpThere(bmp) > 0.55f
                        words(big, r.width() * 0.88f, if (bright) Color.rgb(0x27, 0x3A, 0x5E) else Color.WHITE)
                            .apply { if (!bright) paint.setShadowLayer(2.4f, 0f, 0.8f, 0x90000000.toInt()) }.draw(c, r.centerX(), h * 0.225f)
                    }
                }
            }
        }

        /** How light the upper part of a photo is, where its name stands. */
        private fun lightUpThere(photo: Bitmap): Float {
            val few = Bitmap.createScaledBitmap(photo, 8, 12, true)
            var sum = 0f
            for (y in 1..3) for (x in 1..6) sum += light(few.getPixel(x, y))
            return sum / 18f
        }

        /** The shade a window cut in the cloth has round its inside. */
        private fun sunk(r: RectF) {
            val n = c.save()
            c.clipPath(Path().apply { addRoundRect(r, 4f, 4f, Path.Direction.CW) })
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x66000000; strokeWidth = 3f; maskFilter = BlurMaskFilter(2.4f, BlurMaskFilter.Blur.NORMAL) }
            c.drawRoundRect(RectF(r).apply { offset(0f, 1f) }, 4f, 4f, p)
            p.maskFilter = null
            p.strokeWidth = 0.9f
            p.color = 0x40000000
            c.drawRoundRect(r, 4f, 4f, p)
            c.restoreToCount(n)
        }

        // --- what is stuck on it ---

        private fun sticker() {
            val file = art.sticker ?: return
            val room = w * 0.3f
            val bmp = ImageDecoder.cachedSampledFile(file.path, (room * k).roundToInt(), (room * k).roundToInt()) ?: return
            val s = min(room / bmp.width, room / bmp.height)
            val r = RectF(-bmp.width * s / 2f, -bmp.height * s / 2f, bmp.width * s / 2f, bmp.height * s / 2f)
            c.at(w * 0.79f, h * 0.74f + room / 2f, 8f) {
                val shade = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = 0x40000000; maskFilter = BlurMaskFilter(1.6f, BlurMaskFilter.Blur.NORMAL) }
                val cutOut = bmp.extractAlpha()
                at(0f, 1.4f) { drawBitmap(cutOut, null, r, shade) }
                drawBitmap(bmp, null, r, paint.apply { color = Color.BLACK })
            }
        }
    }
}
