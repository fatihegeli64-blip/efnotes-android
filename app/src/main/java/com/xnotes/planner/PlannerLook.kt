package com.xnotes.planner

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.xnotes.core.pal.FontFace
import com.xnotes.platform.FontCatalog
import kotlin.random.Random

/** How the pages of a planner or journal look. [CLASSIC] takes its colours from the cover. */
enum class PlannerDesign { CLASSIC, PASTEL, FLOWERS, PLAIN, KRAFT, NIGHT }

internal enum class TickShape { SQUARE, CIRCLE, HEART }

/** The colours, letters and ornaments of one [PlannerDesign] other than the classic. */
internal class PlannerLook(
    val paper: Int,
    val ink: Int,
    val dim: Int,
    val rule: Int,
    /** The boxes' grounds, a page's boxes taking them in turn; none leaves the boxes out. */
    val boxes: IntArray = IntArray(0),
    /** The rules on each of [boxes], where they aren't [rule]. */
    val rules: IntArray = IntArray(0),
    val edge: Int? = null,
    val round: Float,
    val accent: Int,
    val tick: TickShape = TickShape.SQUARE,
    val tickInk: Int = dim,
    val dashed: Boolean = false,
    val tabs: IntArray,
    val tabInk: Int,
    /** The tab of the page's own month, and its letters; null leaves it like the others. */
    val tabOn: Pair<Int, Int>? = null,
    headFont: String = "Roboto",
    textFont: String = "Roboto",
    /** The day and its name are written as one, in the head's letters. */
    val script: Boolean = false,
) {
    val boxed get() = boxes.isNotEmpty()

    private val headFace = FontCatalog.resolve(FontFace(headFont), bold = !script, italic = false)
    private val boldFace = FontCatalog.resolve(FontFace(textFont), bold = true, italic = false)
    private val textFace = FontCatalog.resolve(FontFace(textFont), bold = false, italic = false)

    private fun paint(face: FontCatalog.Resolved) = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face.typeface; isFakeBoldText = face.fakeBold }

    fun head() = paint(headFace)
    fun bold() = paint(boldFace)
    fun text() = paint(textFace)

    /** The months' short names stay in plain letters in every design. */
    fun tab() = paint(FontCatalog.resolve(FontFace("Roboto"), bold = true, italic = false))

    companion object {
        private fun c(hex: Long) = (0xFF000000 or hex).toInt()
        private fun cs(vararg hex: Long) = IntArray(hex.size) { c(hex[it]) }

        fun of(design: PlannerDesign): PlannerLook? = when (design) {
            PlannerDesign.CLASSIC -> null
            PlannerDesign.PASTEL -> PlannerLook(
                paper = c(0xFFFEFD), ink = c(0x4D4860), dim = c(0x8B84A0), rule = c(0xE3DEEF),
                boxes = cs(0xFDEAF0, 0xE6F2FB, 0xFDF6E0), rules = cs(0xF3C6D4, 0xBCD9EF, 0xEEDD9F), round = 30f, accent = c(0xA88BE0),
                tick = TickShape.CIRCLE, tickInk = c(0xEC9FB6),
                tabs = cs(0xF6BCCB, 0xF7CDA8, 0xF6E29A, 0xCFE3A4, 0xA9D9B8, 0xA5D8DC, 0xA9CBEC, 0xB9BDF0, 0xCDB6EE, 0xE3B5E0, 0xF3B6CF, 0xF5BDB4),
                tabInk = c(0x5D566E), headFont = "Comfortaa", textFont = "Comfortaa",
            )
            PlannerDesign.FLOWERS -> PlannerLook(
                paper = c(0xFFFDF8), ink = c(0x7A3E55), dim = c(0xA67A89), rule = c(0xE8CFD4),
                boxes = cs(0xFFF8F8), edge = c(0xECCBD2), round = 24f, accent = c(0xC65C83),
                tick = TickShape.HEART, tickInk = c(0xDC8FA6),
                tabs = cs(0xF3C9D3, 0xECB3C3, 0xDFC3E6, 0xF6D3BD, 0xCFE0C4, 0xF3C9D3), tabInk = c(0x8D4A63),
                headFont = "Dancing Script", textFont = "Playfair Display", script = true,
            )
            PlannerDesign.PLAIN -> PlannerLook(
                paper = Color.WHITE, ink = c(0x111114), dim = c(0x85858B), rule = c(0xE3E3E8), round = 0f, accent = c(0x111114),
                tabs = cs(0xF0F0F3), tabInk = c(0x85858B), tabOn = c(0x111114) to Color.WHITE,
            )
            PlannerDesign.KRAFT -> PlannerLook(
                paper = c(0xD6B78B), ink = c(0x4A3420), dim = c(0x735838), rule = c(0xB6976A),
                boxes = cs(0xF0E1C6), edge = c(0xA9875A), round = 6f, accent = c(0x7A3B22), dashed = true,
                tabs = cs(0x8A6A44, 0xA07C50, 0xB58F60), tabInk = c(0xFFF6E2), headFont = "Courier Prime", textFont = "Courier Prime",
            )
            PlannerDesign.NIGHT -> PlannerLook(
                paper = c(0x1B1E33), ink = c(0xECEAF6), dim = c(0x9A9CC0), rule = c(0x3F4568),
                boxes = cs(0x232743), edge = c(0x3A3F62), round = 21f, accent = c(0xF0CF8A),
                tabs = cs(0x2F3459, 0x383D68, 0x444A78), tabInk = c(0xC3C5E4), tabOn = c(0xF0CF8A) to c(0x1B1E33), headFont = "Playfair Display",
            )
        }
    }
}

/** The ornaments the designs carry, all lines and shapes, so they stay sharp however near they are looked at. */
internal class PlannerOrnaments(private val design: PlannerDesign) {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    /** What lies on the paper itself, under everything else. */
    fun ground(c: Canvas, w: Float, h: Float) {
        if (design != PlannerDesign.KRAFT) return
        line.strokeWidth = 0.6f
        line.color = 0xFFC7A678.toInt()
        c.drawPath(fibres(1, w, h), line)
        line.color = 0xFFE3CBA3.toInt()
        c.drawPath(fibres(2, w, h), line)
    }

    private var laid: Array<Path?> = arrayOfNulls(3)

    private fun fibres(seed: Int, w: Float, h: Float): Path = laid[seed] ?: Path().apply {
        val r = Random(seed)
        repeat(110) {
            val x = r.nextFloat() * w
            val y = r.nextFloat() * h
            moveTo(x, y)
            rLineTo((r.nextFloat() - 0.5f) * 7f, (r.nextFloat() - 0.5f) * 5f)
        }
    }.also { laid[seed] = it }

    /** The ornament at the head of a page whose right edge is [right], [size] high. */
    fun head(c: Canvas, right: Float, top: Float, size: Float) {
        when (design) {
            PlannerDesign.FLOWERS -> spray(c, right - size * 0.06f, top, size / 84f, 90f, ORANGE to LILAC)
            PlannerDesign.NIGHT -> {
                val k = size / 30f
                fill.color = 0xFFF0CF8A.toInt()
                c.save()
                c.translate(right - 26f * k, top + 3f * k)
                c.scale(0.72f * k, 0.72f * k)
                c.drawPath(MOON, fill)
                c.restore()
                fill.color = 0xFFC9CBF0.toInt()
                for (s in STARS) {
                    c.save()
                    c.translate(right - s[0] * k, top + s[1] * k)
                    c.scale(s[2] * k / 10f, s[2] * k / 10f)
                    c.drawPath(STAR, fill)
                    c.restore()
                }
            }
            else -> Unit
        }
    }

    /** The ornament in the corner a page's last box ends in. */
    fun foot(c: Canvas, right: Float, bottom: Float, size: Float) {
        if (design == PlannerDesign.FLOWERS) spray(c, right, bottom, size / 84f, 180f, LILAC to ORANGE)
    }

    /** Flowers and leaves running both ways from a corner, which [turn] says: 90 the right top one, 180 the right bottom one. */
    private fun spray(c: Canvas, x: Float, y: Float, k: Float, turn: Float, second: Pair<Int, Int>) {
        c.save()
        c.translate(x, y)
        c.rotate(turn)
        c.scale(k, k)
        fill.color = GREEN
        c.drawPath(LEAVES, fill)
        line.color = GREEN
        line.strokeWidth = 1.3f
        c.drawPath(STEMS, line)
        val flowers = listOf(floatArrayOf(13f, 13f, 13f, 12f) to PINK, floatArrayOf(33f, 10f, 8f, 40f) to second.first, floatArrayOf(10f, 34f, 8f, 20f) to second.second, floatArrayOf(50f, 15f, 5f, 0f) to PINK)
        for ((f, colour) in flowers) {
            c.save()
            c.translate(f[0], f[1])
            c.rotate(f[3])
            c.scale(f[2], f[2])
            fill.color = colour
            c.drawPath(PETALS, fill)
            fill.color = if (colour == ORANGE) 0xFFE8A07A.toInt() else 0xFFF6DC8E.toInt()
            c.drawCircle(0f, 0f, 0.28f, fill)
            c.restore()
        }
        c.restore()
    }

    private companion object {
        const val GREEN = 0xFFA9C4A4.toInt()
        const val PINK = 0xFFF0A9BD.toInt()
        const val ORANGE = 0xFFF6CBB0.toInt()
        const val LILAC = 0xFFD8C4EE.toInt()

        /** Left of the page's right edge, below its top, and how large. */
        val STARS = arrayOf(floatArrayOf(69f, 11f, 4.4f), floatArrayOf(54f, 26f, 2.6f), floatArrayOf(40f, 7f, 2.6f), floatArrayOf(86f, 24f, 2.2f))

        val PETALS = Path().apply {
            for (i in 0 until 5) addPath(Path().apply { addOval(RectF(-0.42f, -1.22f, 0.42f, -0.02f), Path.Direction.CW) }, Matrix().apply { setRotate(i * 72f) })
        }

        val STAR = Path().apply {
            moveTo(0f, -10f)
            cubicTo(1.2f, -3f, 3f, -1.2f, 10f, 0f); cubicTo(3f, 1.2f, 1.2f, 3f, 0f, 10f)
            cubicTo(-1.2f, 3f, -3f, 1.2f, -10f, 0f); cubicTo(-3f, -1.2f, -1.2f, -3f, 0f, -10f)
            close()
        }

        val MOON = Path().apply {
            addCircle(15f, 15f, 15f, Path.Direction.CW)
            op(Path().apply { addCircle(23f, 10f, 12.5f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
        }

        val STEMS = Path()
        val LEAVES = Path().apply {
            branch(6f, 8f, 52f, 98f)
            branch(8f, 6f, 50f, 172f)
        }

        private fun leaf(l: Float) = Path().apply {
            cubicTo(l * .28f, -l * .34f, l * .28f, -l * .72f, 0f, -l)
            cubicTo(-l * .28f, -l * .72f, -l * .28f, -l * .34f, 0f, 0f)
            close()
        }

        private fun Path.branch(x: Float, y: Float, l: Float, turn: Float) {
            val at = Matrix().apply { setRotate(turn); postTranslate(x, y) }
            STEMS.addPath(Path().apply { cubicTo(l * .06f, -l * .35f, -l * .05f, -l * .7f, 0f, -l) }, at)
            fun put(up: Float, size: Float, lean: Float) = addPath(leaf(size), Matrix(at).apply { preTranslate(0f, up); preRotate(lean) })
            for (i in 0 until 5) {
                val up = -l * (.16f + .78f * i / 5)
                val size = l * .26f * (1f - i / 5f * .45f)
                put(up, size, 52f)
                put(up - l * .05f, size, -52f)
            }
            put(-l * .96f, l * .2f, 0f)
        }
    }
}
