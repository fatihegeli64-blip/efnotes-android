package com.xnotes.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import com.xnotes.R
import com.xnotes.core.pal.FontFace
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the stamps are sorted by. */
enum class StampKind { DATE, WORD, SEAL, MARK }

/**
 * Efnotes: a rubber stamp, a wax seal or a planner's mark. Put on a page it is a picture like any sticker, [share] of the
 * page wide or high at most and [tilt] degrees askew, as a hand would leave it. It is drawn when it is stamped, so a
 * date is that day's.
 */
class Stamp internal constructor(
    val id: String, val kind: StampKind, val says: String, internal val w: Float, internal val h: Float, val tilt: Float, val share: Double,
    internal val draw: StampPainter.Pad.() -> Unit,
) {
    val aspect: Float get() = w / h
}

/** Draws them. Not for the main thread. */
object StampPainter {

    /** What is written on them, in the app's language, and the letter on the last seal. */
    class Words(
        val locale: Locale, val dates: String, val date: String, val done: String, val important: String, val again: String, val read: String, val seal: String,
        val marks: List<String>, val initial: String,
    )

    fun words(context: Context, owner: String): Words {
        val locale = context.resources.configuration.locales[0]
        fun s(id: Int) = context.getString(id)
        val name = owner.trim()
        return Words(
            locale, s(R.string.stamp_dates), s(R.string.stamp_date), s(R.string.stamp_done), s(R.string.stamp_important), s(R.string.stamp_again), s(R.string.stamp_read), s(R.string.stamp_seals),
            listOf(s(R.string.mark_square), s(R.string.mark_circle), s(R.string.mark_heart), s(R.string.mark_star), s(R.string.mark_flower)),
            if (name.isEmpty()) "A" else name.substring(0, name.offsetByCodePoints(0, 1)).uppercase(locale),
        )
    }

    private const val PLAIN = "Roboto"
    private const val TYPED = "Courier Prime"
    private const val ELEGANT = "Dancing Script"
    private const val BOOK = "Playfair Display"

    private const val RED = 0xFFA5283C.toInt()
    private const val GREEN = 0xFF2F5D41.toInt()
    private const val BLUE = 0xFF27477C.toInt()
    private const val PURPLE = 0xFF7C4DD8.toInt()

    /** How many states a mark has: empty, half way, done. */
    const val STATES = 3

    /** All of them, the dates those of [day]. */
    fun all(words: Words, day: LocalDate): List<Stamp> = dates(words, day) + texts(words) + seals(words) + marks(words)

    private fun dates(words: Words, day: LocalDate): List<Stamp> {
        fun say(pattern: String) = day.format(DateTimeFormatter.ofPattern(pattern, words.locale))
        fun loud(pattern: String) = say(pattern).uppercase(words.locale)
        val long = say("d MMMM yyyy")
        val wide = max(190f, measured(long, ELEGANT, 36f) + 16f)
        return listOf(
            Stamp("date-round", StampKind.DATE, words.dates, 144f, 144f, -12f, 0.3) {
                c.translate(-3f, -3f)
                line(RED, 4f); c.drawCircle(75f, 75f, 68f, paint)
                line(RED, 2f); c.drawCircle(75f, 75f, 46f, paint)
                arc("EFNOTES", 54f, over = true, 14f, RED, 0.21f)
                arc(loud("EEEE"), 61f, over = false, 12f, RED, 0.16f)
                say("${say("d")} ${loud("MMM").trimEnd('.')}", 75f, 72f, PLAIN, 26f, RED, room = 82f)
                say(say("yyyy"), 75f, 94f, PLAIN, 18f, RED, room = 74f)
            },
            Stamp("date-leaf", StampKind.DATE, words.dates, 116f, 130f, -4f, 0.22) {
                line(GREEN, 4f); c.drawRoundRect(3f, 14f, 113f, 126f, 14f, 14f, paint)
                line(GREEN, 3f); c.drawLine(3f, 46f, 113f, 46f, paint)
                line(GREEN, 6f, round = true); c.drawLine(32f, 4f, 32f, 24f, paint); c.drawLine(84f, 4f, 84f, 24f, paint)
                say(loud("LLLL"), 58f, 40f, PLAIN, 15f, GREEN, room = 100f, spread = 0.13f)
                say(say("d"), 58f, 104f, PLAIN, 54f, GREEN)
            },
            Stamp("date-box", StampKind.DATE, words.dates, 176f, 84f, 4f, 0.3) {
                line(BLUE, 4f); c.drawRoundRect(3f, 3f, 173f, 81f, 8f, 8f, paint)
                line(BLUE, 2f); c.drawLine(3f, 30f, 173f, 30f, paint)
                say(words.date, 88f, 23f, PLAIN, 15f, BLUE, room = 150f, spread = 0.2f)
                say(say("dd.MM.yy"), 88f, 65f, TYPED, 28f, BLUE, room = 156f)
            },
            Stamp("date-hand", StampKind.DATE, words.dates, wide, 66f, -3f, 0.34) {
                say(long, wide / 2f, 38f, ELEGANT, 36f, PURPLE)
                line(PURPLE, 3f)
                c.drawPath(Path().apply { moveTo(wide * 0.1f, 54f); cubicTo(wide * 0.32f, 46f, wide * 0.68f, 46f, wide * 0.9f, 54f) }, paint)
            },
        )
    }

    private fun texts(words: Words): List<Stamp> = listOf(
        listOf("word-done", words.done, 0xFF2F7D4F.toInt(), -3f, 10f), listOf("word-important", words.important, 0xFFC62F3A.toInt(), 3f, 10f),
        listOf("word-again", words.again, BLUE, -2f, 27f), listOf("word-read", words.read, 0xFF9A5F34.toInt(), 2f, 10f),
    ).map { (id, text, ink, tilt, corner) ->
        val w = measured(text as String, PLAIN, 24f, 0.083f) + 46f
        Stamp(id as String, StampKind.WORD, text, w, 60f, tilt as Float, 0.3) {
            line(ink as Int, 4.5f)
            c.drawRoundRect(3f, 3f, w - 3f, 57f, corner as Float, corner, paint)
            say(text, w / 2f, 39f, PLAIN, 24f, ink, spread = 0.083f)
        }
    }

    private fun seals(words: Words): List<Stamp> {
        fun seal(id: String, wax: Int, sign: Pad.(Int) -> Unit) = Stamp("seal-$id", StampKind.SEAL, words.seal, 116f, 118f, 0f, 0.2) {
            c.translate(58f, 56f)
            wax(wax)
            sign(shaded(wax, 0.42f))
        }
        fun Pad.cut(p: Path, wax: Int, face: Int) {
            fill(face); c.drawPath(p, paint)
            line(shaded(wax, -0.35f), 0.8f); c.drawPath(p, paint)
        }
        return listOf(
            seal("e", RED) { raised("E", 15f, BOOK, 44f, RED, it) },
            seal("heart", 0xFFC58A2B.toInt()) { cut(heart(1.1f), 0xFFC58A2B.toInt(), it) },
            seal("leaf", 0xFF3C7A55.toInt()) {
                cut(Path().apply { moveTo(0f, 24f); cubicTo(13.4f, 7.7f, 13.4f, -10.6f, 0f, -24f); cubicTo(-13.4f, -10.6f, -13.4f, 7.7f, 0f, 24f); close() }, 0xFF3C7A55.toInt(), it)
            },
            seal("spark", BLUE) {
                cut(Path().apply {
                    moveTo(0f, -22f); cubicTo(2.6f, -6.6f, 6.6f, -2.6f, 22f, 0f); cubicTo(6.6f, 2.6f, 2.6f, 6.6f, 0f, 22f)
                    cubicTo(-2.6f, 6.6f, -6.6f, 2.6f, -22f, 0f); cubicTo(-6.6f, -2.6f, -2.6f, -6.6f, 0f, -22f); close()
                }, BLUE, it)
            },
            seal("flower", PURPLE) { face ->
                for (i in 0 until 5) { c.save(); c.rotate(i * 72f); cut(Path().apply { addOval(-8.5f, -26f, 8.5f, -2f, Path.Direction.CW) }, PURPLE, face); c.restore() }
                cut(Path().apply { addCircle(0f, 0f, 6f, Path.Direction.CW) }, PURPLE, face)
            },
            seal("initial", 0xFFC65C83.toInt()) { raised(words.initial, 14f, ELEGANT, 42f, 0xFFC65C83.toInt(), it) },
        )
    }

    private fun marks(words: Words): List<Stamp> = listOf(
        Triple("square", 0xFF7A2A4D.toInt(), Path().apply { addRect(-11f, -11f, 11f, 11f, Path.Direction.CW) }),
        Triple("circle", 0xFF3F6DB5.toInt(), Path().apply { addCircle(0f, 0f, 12.5f, Path.Direction.CW) }),
        Triple("heart", 0xFFCD366D.toInt(), Path().apply { moveTo(0f, 12f); cubicTo(-22f, 0f, -13f, -15f, 0f, -6f); cubicTo(13f, -15f, 22f, 0f, 0f, 12f); close() }),
        Triple("star", 0xFFD99A2B.toInt(), Path().apply {
            for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val r = if (i % 2 == 1) 6.4 else 14.0; (cos(a) * r).toFloat().let { x -> val y = (sin(a) * r).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) } }
            close()
        }),
        Triple("flower", 0xFF3C7A55.toInt(), Path().apply {
            // Five petals that meet, drawn as one line round them.
            for (i in 0 until 5) addPath(Path().apply { val a = (i * 72 - 90) * PI / 180; addCircle((cos(a) * 7.1).toFloat(), (sin(a) * 7.1).toFloat(), 5.0f, Path.Direction.CW) })
            val whole = Path().apply { addCircle(0f, 0f, 6.2f, Path.Direction.CW) }
            whole.op(this, Path.Op.UNION)
            set(whole)
        }),
    ).flatMapIndexed { i, (id, ink, shape) ->
        (0 until STATES).map { state ->
            Stamp("mark-$id-$state", StampKind.MARK, words.marks[i], 32f, 32f, 0f, 0.06) {
                c.translate(16f, 16f)
                if (state > 0) { fill(if (state == 2) ink else shaded(ink, 0.72f)); c.drawPath(shape, paint) }
                line(ink, 2.2f, round = true); c.drawPath(shape, paint)
                if (state == 2) { line(Color.WHITE, 2.6f, round = true); c.drawPath(Path().apply { moveTo(-5.5f, 0.5f); lineTo(-1.5f, 4.5f); lineTo(6f, -4f) }, paint) }
            }
        }
    }

    private fun heart(k: Float) = Path().apply {
        moveTo(0f, 20f * k); cubicTo(-30f * k, 2f * k, -18f * k, -20f * k, 0f, -6f * k); cubicTo(18f * k, -20f * k, 30f * k, 2f * k, 0f, 20f * k); close()
    }

    /** [stamp], its longer side [long] px. */
    fun picture(stamp: Stamp, long: Int): Bitmap {
        val k = long / max(stamp.w, stamp.h)
        val out = Bitmap.createBitmap((stamp.w * k).roundToInt().coerceAtLeast(1), (stamp.h * k).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.scale(k, k)
        val inked = stamp.kind == StampKind.DATE || stamp.kind == StampKind.WORD
        val all = RectF(0f, 0f, stamp.w, stamp.h)
        if (inked) c.saveLayer(all, null)
        c.save()
        stamp.draw(Pad(c))
        c.restore()
        if (inked) {
            // Rubber leaves ink where it presses.
            val grain = BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply { setLocalMatrix(Matrix().apply { setScale(CELL / TEXELS, CELL / TEXELS) }) }
            c.drawRect(all, Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = grain; xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
            c.restore()
        }
        return out
    }

    /** [stamp] as the file a page keeps. */
    fun png(stamp: Stamp): ByteArray {
        val b = picture(stamp, if (stamp.kind == StampKind.MARK) 256 else 720)
        return java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it); b.recycle() }.toByteArray()
    }

    // --- the ink's grain ---

    /** How large the coarsest grains are, in a stamp's units, and how many px of the tile go to one. */
    private const val CELL = 1.82f
    private const val TEXELS = 4
    private const val TILE = 512

    /** A tile of ink as rubber leaves it, which runs on without a seam: noise of three sizes, cut off where it is high. */
    private val grain: Bitmap by lazy {
        val random = java.util.Random(4)
        val sum = FloatArray(TILE * TILE)
        var weight = 1f
        var step = TEXELS
        while (step >= 1) {
            val n = TILE / step
            val at = FloatArray(n * n) { random.nextFloat() }
            for (y in 0 until TILE) {
                val r0 = y / step
                val fy = (y % step) / step.toFloat()
                val r1 = (r0 + 1) % n
                for (x in 0 until TILE) {
                    val c0 = x / step
                    val fx = (x % step) / step.toFloat()
                    val c1 = (c0 + 1) % n
                    val top = at[r0 * n + c0] + (at[r0 * n + c1] - at[r0 * n + c0]) * fx
                    val low = at[r1 * n + c0] + (at[r1 * n + c1] - at[r1 * n + c0]) * fx
                    sum[y * TILE + x] += (top + (low - top) * fy) * weight
                }
            }
            weight /= 2f
            step /= 2
        }
        val px = IntArray(TILE * TILE) { i -> ((3.95f - 5.5f * sum[i] / 1.75f).coerceIn(0.1f, 1f) * 255f).roundToInt() shl 24 }
        Bitmap.createBitmap(px, TILE, TILE, Bitmap.Config.ARGB_8888)
    }

    // --- the drawing's own hand ---

    private fun lettered(font: String, size: Float, spread: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        val face = FontCatalog.resolve(FontFace(font), bold = true, italic = false)
        typeface = face.typeface
        isFakeBoldText = face.fakeBold
        textSize = size
        letterSpacing = spread
        textAlign = Paint.Align.CENTER
    }

    private fun measured(text: String, font: String, size: Float, spread: Float = 0f): Float = lettered(font, size, spread).measureText(text)

    /** [c] lighter by [by] of the way to white, or darker by that much to black where it is under nought. */
    private fun shaded(c: Int, by: Float): Int {
        fun f(v: Int) = (if (by < 0) v * (1 + by) else v + (255 - v) * by).roundToInt().coerceIn(0, 255)
        return Color.rgb(f(Color.red(c)), f(Color.green(c)), f(Color.blue(c)))
    }

    internal class Pad(val c: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun fill(ink: Int) { paint.style = Paint.Style.FILL; paint.color = ink }

        fun line(ink: Int, wide: Float, round: Boolean = false) {
            paint.style = Paint.Style.STROKE
            paint.color = ink
            paint.strokeWidth = wide
            paint.strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
            paint.strokeJoin = if (round) Paint.Join.ROUND else Paint.Join.MITER
        }

        /** [text] with its foot at [y] and its middle at [x], smaller where it would be wider than [room]. */
        fun say(text: String, x: Float, y: Float, font: String, size: Float, ink: Int, room: Float = Float.MAX_VALUE, spread: Float = 0f) {
            val p = lettered(font, size, spread).apply { color = ink }
            val wide = p.measureText(text)
            if (wide > room) p.textSize = size * room / wide
            c.drawText(text, x, y, p)
        }

        /** [text] round the middle of a round stamp, [r] from it, [over] it or under. */
        fun arc(text: String, r: Float, over: Boolean, size: Float, ink: Int, spread: Float) {
            val path = Path().apply { addArc(RectF(75f - r, 75f - r, 75f + r, 75f + r), 180f, if (over) 180f else -180f) }
            val p = lettered(PLAIN, size, spread).apply { color = ink }
            // Under it there is no more room than half the ring.
            val room = PI.toFloat() * r * 0.8f
            val wide = p.measureText(text)
            if (wide > room) p.textSize = size * room / wide
            c.drawTextOnPath(text, path, 0f, 0f, p)
        }

        /** A pool of [ink] wax about the middle, pressed flat in it. */
        fun wax(ink: Int) {
            val pool = Path().apply {
                moveTo(0f, -52f); cubicTo(14f, -56f, 24f, -46f, 34f, -42f); cubicTo(48f, -36f, 48f, -22f, 52f, -10f); cubicTo(57f, 4f, 48f, 14f, 46f, 26f)
                cubicTo(42f, 40f, 28f, 42f, 18f, 48f); cubicTo(6f, 56f, -8f, 50f, -20f, 48f); cubicTo(-34f, 46f, -40f, 34f, -46f, 24f); cubicTo(-54f, 12f, -50f, 0f, -50f, -12f)
                cubicTo(-50f, -26f, -40f, -34f, -30f, -42f); cubicTo(-20f, -48f, -10f, -49f, 0f, -52f); close()
            }
            // Its shadow apart: one cast by a shaded paint takes the shade's colours.
            c.drawPath(pool, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; setShadowLayer(4.5f, 0f, 3.5f, 0x59281414) })
            c.drawPath(pool, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(-14f, -20f, 62f, intArrayOf(shaded(ink, 0.32f), ink, shaded(ink, -0.28f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            })
            fill(shaded(ink, -0.08f)); c.drawCircle(0f, 0f, 36f, paint)
            line(shaded(ink, -0.34f), 2.5f); c.drawCircle(0f, 0f, 36f, paint)
            line(shaded(ink, 0.35f), 2f); c.drawArc(-36f, -36f, 36f, 36f, 0f, 180f, false, paint)
        }

        /** A letter that stands out of the [wax], its [face] lit. */
        fun raised(text: String, y: Float, font: String, size: Float, wax: Int, face: Int) {
            val p = lettered(font, size, 0f)
            val wide = p.measureText(text)
            if (wide > 50f) p.textSize = size * 50f / wide
            p.color = face
            c.drawText(text, 0f, y, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 0.8f
            p.color = shaded(wax, -0.35f)
            c.drawText(text, 0f, y, p)
        }
    }
}
