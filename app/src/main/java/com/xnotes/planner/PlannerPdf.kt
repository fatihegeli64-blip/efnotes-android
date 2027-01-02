package com.xnotes.planner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Efnotes' ready-made planner and journal, the web app's "Yeni Ajanda" / "Yeni Günlük": the pages
 * drawn as a PDF (cover, year, months, a page a day and the extras picked), their tabs and day
 * links written in as real PDF links, so the note made of it jumps the way the web app's does.
 */
object PlannerPdf {

    enum class Kind { PLANNER, DIARY }
    enum class DiaryStyle { QUESTION, FREE, PHOTO }
    enum class Range { YEAR, MONTH, QUARTER }

    data class Spec(
        val kind: Kind,
        val name: String,
        val cover: Int,
        val year: Int,
        val mondayFirst: Boolean = true,
        val cream: Boolean = true,
        // Planner extras
        val habits: Boolean = true,
        val pixels: Boolean = false,
        val budget: Boolean = false,
        val reading: Boolean = false,
        val notes: Boolean = true,
        val tabs: Boolean = true,
        // Journal
        val range: Range = Range.YEAR,
        val style: DiaryStyle = DiaryStyle.QUESTION,
        val question: Boolean = true,
        val mood: Boolean = true,
        val grateful: Boolean = true,
        val photo: Boolean = true,
        val water: Boolean = false,
        val coverPage: Boolean = true,
        val monthStart: Boolean = true,
        val design: PlannerDesign = PlannerDesign.CLASSIC,
    )

    /** What was made: the PDF and the bookmarks for its year, months and notes (page index, label). */
    class Result(val file: File, val pageCount: Int, val bookmarks: List<Pair<Int, String>>, val plain: File)

    private const val W = 595f
    private const val H = 842f
    private const val M = 26f
    private const val TAB_W = 34f
    private const val NOTE_PAGES = 10

    private val tr get() = Locale.getDefault().language == "tr"
    private val loc: Locale get() = Locale.getDefault()

    // ---- the page plan ----

    private sealed class P {
        object Cover : P()
        object Year : P()
        data class Month(val ym: YearMonth) : P()
        data class Habit(val ym: YearMonth) : P()
        data class Budget(val ym: YearMonth) : P()
        data class Day(val d: LocalDate) : P()
        object Pixels : P()
        object Reading : P()
        data class Note(val n: Int) : P()
    }

    private fun months(s: Spec): List<YearMonth> = when {
        s.kind == Kind.PLANNER || s.range == Range.YEAR -> (1..12).map { YearMonth.of(s.year, it) }
        s.range == Range.MONTH -> listOf(YearMonth.now().let { if (it.year == s.year) it else YearMonth.of(s.year, 1) })
        else -> YearMonth.now().let { if (it.year == s.year) it else YearMonth.of(s.year, 1) }.let { f -> (0L..2L).map { f.plusMonths(it) } }
    }

    private fun plan(s: Spec): List<P> {
        val out = ArrayList<P>()
        val ms = months(s)
        if (s.kind == Kind.PLANNER) {
            out += P.Cover
            out += P.Year
            if (s.pixels) out += P.Pixels
            if (s.reading) out += P.Reading
            for (ym in ms) {
                out += P.Month(ym)
                if (s.habits) out += P.Habit(ym)
                if (s.budget) out += P.Budget(ym)
                for (d in 1..ym.lengthOfMonth()) out += P.Day(ym.atDay(d))
            }
            if (s.notes) for (n in 1..NOTE_PAGES) out += P.Note(n)
        } else {
            if (s.coverPage) out += P.Cover
            if (s.pixels) out += P.Pixels
            for (ym in ms) {
                if (s.monthStart) out += P.Month(ym)
                for (d in 1..ym.lengthOfMonth()) out += P.Day(ym.atDay(d))
            }
        }
        return out
    }

    /** How many pages [s] makes, for the Create button. */
    fun pageCount(s: Spec): Int = plan(s).size

    /** The colour of the paper [s] is drawn on. */
    fun paperOf(s: Spec): Int = PlannerLook.of(s.design)?.paper ?: if (s.cream) 0xFFFBF7EE.toInt() else Color.WHITE

    /** How many days [s] covers. */
    fun dayCount(s: Spec): Int = months(s).sumOf { it.lengthOfMonth() }

    // ---- drawing kit ----

    private class Kit(val s: Spec) {
        /** The design's own look, or null for the classic one. */
        val look = PlannerLook.of(s.design)
        val ornaments = PlannerOrnaments(s.design)
        val accent = look?.accent ?: s.cover
        val ink = look?.ink ?: 0xFF2B2B33.toInt()
        val dim = look?.dim ?: 0xFF8A8794.toInt()
        val faint get() = look?.let { ruleOf(it) } ?: 0xFFE3DFE6.toInt()
        val paper = paperOf(s)
        val card = if (s.cream) 0xFFFFFDF8.toInt() else 0xFFFDFDFE.toInt()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val text = look?.text() ?: Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT }
        val bold = look?.bold() ?: Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val head = look?.head() ?: bold

        /** How far in a box's words and rules start; without boxes they start at its edge. */
        val pad = if (look != null && !look.boxed) 0f else 12f

        /** Which of the page's boxes is being filled, for the colours that go round them. */
        var box = -1

        fun ruleOf(look: PlannerLook) = if (look.rules.isNotEmpty() && box >= 0) look.rules[box % look.rules.size] else look.rule

        /** A hairline as the classic pages have it, a little stronger on a design's coloured ground. */
        fun hair(width: Float) = if (look == null) width else 1.1f

        val tab = look?.tab() ?: bold

        /** The fourteen tab colours: tones around the cover colour, as the web app's pinks are around plum. */
        val tabTones: IntArray = IntArray(14) { i ->
            val hsv = FloatArray(3)
            Color.colorToHSV(accent, hsv)
            val shift = floatArrayOf(0f, 6f, 14f, 8f, 22f, -6f, 12f, -2f, 16f, 10f, 24f, -8f, 4f, 20f)[i]
            hsv[0] = (hsv[0] + shift + 360f) % 360f
            hsv[1] = (hsv[1] * floatArrayOf(1f, .9f, .7f, .85f, .75f, .6f, .8f, .95f, .65f, .85f, .7f, .55f, .9f, .75f)[i]).coerceIn(0f, 1f)
            hsv[2] = (hsv[2] + floatArrayOf(-.05f, .05f, .25f, .12f, .3f, .2f, .22f, .02f, .28f, .15f, .3f, .18f, .1f, .3f)[i]).coerceIn(0f, 1f)
            Color.HSVToColor(hsv)
        }
    }

    private class Link(val page: Int, val rect: RectF, val target: Int)

    // ---- generate ----

    fun generate(s: Spec, out: File, progress: (Float) -> Unit = {}): Result {
        val pages = plan(s)
        val index = HashMap<P, Int>().apply { pages.forEachIndexed { i, p -> put(p, i) } }
        val links = ArrayList<Link>()
        val k = Kit(s)
        val doc = PdfDocument()
        try {
            pages.forEachIndexed { i, p ->
                val page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), i + 1).create())
                val c = page.canvas
                val add: (RectF, P?) -> Unit = { r, t -> t?.let { index[it] }?.let { links += Link(i, RectF(r), it) } }
                drawPage(c, k, s, p, pages, index, add)
                doc.finishPage(page)
                if (i % 20 == 0) progress(i.toFloat() / pages.size * 0.9f)
            }
            val raw = File(out.parentFile, out.name + ".raw")
            FileOutputStream(raw).use { doc.writeTo(it) }
            doc.close()
            // The same pages without links stay beside it, for when the linked file doesn't open.
            runCatching { PdfLinkWriter.addLinks(raw, out, H, links.groupBy { it.page }.mapValues { (_, ls) -> ls.map { it.rect to it.target } }) }
                .onFailure { raw.copyTo(out, overwrite = true) }
        } catch (e: Throwable) {
            runCatching { doc.close() }
            throw e
        }
        progress(1f)
        val marks = ArrayList<Pair<Int, String>>()
        index[P.Year]?.let { marks += it to com.xnotes.core.util.PlannerMarks.year(tr) }
        for (ym in months(s)) index[P.Month(ym)]?.let { marks += it to monthName(ym) }
        index[P.Note(1)]?.let { marks += it to (if (tr) "Notlar" else "Notes") }
        return Result(out, pages.size, marks, File(out.parentFile, out.name + ".raw"))
    }

    /** The pages a planner or journal is chosen by. */
    enum class Sample { COVER, DAY, MONTH, HABITS, PIXELS, BUDGET, READING, NOTES }

    /** One page of [s], the very one [generate] draws, as a picture [width] px wide. */
    fun sample(s: Spec, which: Sample, width: Int): Bitmap {
        val w = width.coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(w, (w * H / W).roundToInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(w / W, w / W)
        val ym = months(s).first()
        val page = when (which) {
            Sample.COVER -> P.Cover
            Sample.DAY -> P.Day(ym.atDay(1))
            Sample.MONTH -> P.Month(ym)
            Sample.HABITS -> P.Habit(ym)
            Sample.PIXELS -> P.Pixels
            Sample.BUDGET -> P.Budget(ym)
            Sample.READING -> P.Reading
            Sample.NOTES -> P.Note(1)
        }
        drawPage(c, Kit(s), s, page, emptyList(), emptyMap()) { _, _ -> }
        return bmp
    }

    private fun monthName(ym: YearMonth) = com.xnotes.core.util.PlannerMarks.month(ym.month, loc)
    private fun monthShort(m: Int) = java.time.Month.of(m).getDisplayName(TextStyle.SHORT_STANDALONE, loc).uppercase(loc).replace(".", "").take(3)
    private fun dayName(d: LocalDate) = d.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, loc).replaceFirstChar { it.titlecase(loc) }

    private fun drawPage(c: Canvas, k: Kit, s: Spec, p: P, pages: List<P>, index: Map<P, Int>, link: (RectF, P?) -> Unit) {
        c.drawColor(k.paper)
        k.box = -1
        if (p != P.Cover) {
            if (k.look == null) drawGrid(c, k) else k.ornaments.ground(c, W, H)
            if (s.tabs) drawTabs(c, k, s, p, link)
        }
        val right = if (s.tabs && p != P.Cover) W - M - TAB_W else W - M
        when (p) {
            P.Cover -> drawCover(c, k, s)
            P.Year -> drawYear(c, k, s, right, link)
            is P.Month -> if (s.kind == Kind.PLANNER) drawMonth(c, k, s, p.ym, right, link) else drawMonthStart(c, k, s, p.ym, right, link)
            is P.Habit -> drawHabit(c, k, s, p.ym, right, link)
            is P.Budget -> drawBudget(c, k, p.ym, right, link)
            is P.Day -> if (s.kind == Kind.PLANNER) (if (k.look == null) drawDay(c, k, s, p.d, right, link) else drawLookDay(c, k, k.look, s, p.d, right, link)) else drawDiaryDay(c, k, s, p.d, right, link)
            P.Pixels -> drawPixels(c, k, s, right)
            P.Reading -> drawReading(c, k, right)
            is P.Note -> drawNotes(c, k, right)
        }
        if (p != P.Cover) {
            k.bold.color = k.dim; k.bold.textSize = 7f; k.bold.textAlign = Paint.Align.RIGHT
            c.drawText((if (s.kind == Kind.PLANNER) (if (tr) "AJANDA " else "PLANNER ") else (if (tr) "GÜNLÜK " else "JOURNAL ")) + s.year, right, H - 14f, k.bold)
            k.bold.textAlign = Paint.Align.LEFT
        }
    }

    private fun drawGrid(c: Canvas, k: Kit) {
        k.stroke.color = 0x0F000000; k.stroke.strokeWidth = 0.4f
        var x = 0f
        while (x < W) { c.drawLine(x, 0f, x, H, k.stroke); x += 14f }
        var y = 0f
        while (y < H) { c.drawLine(0f, y, W, y, k.stroke); y += 14f }
    }

    private fun drawTabs(c: Canvas, k: Kit, s: Spec, p: P, link: (RectF, P?) -> Unit) {
        val labels = listOf(if (tr) "YIL" else "YEAR") + (1..12).map { monthShort(it) } + listOf(if (tr) "NOT" else "NOTE")
        val targets: List<P?> = listOf<P?>(if (s.kind == Kind.PLANNER) P.Year else P.Cover) +
            (1..12).map { m -> P.Month(YearMonth.of(s.year, m)).takeIf { s.kind == Kind.PLANNER || s.monthStart } ?: P.Day(LocalDate.of(s.year, m, 1)) } +
            listOf<P?>(if (s.kind == Kind.PLANNER && s.notes) P.Note(1) else null)
        val top = 34f
        val gap = 3f
        val h = (H - top * 2 - gap * (labels.size - 1)) / labels.size
        val x0 = W - TAB_W
        val own = when (p) {
            P.Year -> 0
            is P.Month -> p.ym.monthValue
            is P.Habit -> p.ym.monthValue
            is P.Budget -> p.ym.monthValue
            is P.Day -> p.d.monthValue
            is P.Note -> 13
            else -> -1
        }
        labels.forEachIndexed { i, lab ->
            if (k.look != null) {
                val r = RectF(x0, top + i * (h + gap), W, top + i * (h + gap) + h)
                lookTab(c, k, k.look, r, lab, i, i == own)
                link(r, targets[i])
                return@forEachIndexed
            }
            val r = RectF(x0, top + i * (h + gap), W - 2f, top + i * (h + gap) + h)
            k.fill.color = k.tabTones[i]
            c.drawRoundRect(r, 6f, 6f, k.fill)
            k.bold.color = Color.WHITE; k.bold.textSize = 8f; k.bold.textAlign = Paint.Align.CENTER
            c.drawText(lab, r.centerX(), r.centerY() + 3f, k.bold)
            k.bold.textAlign = Paint.Align.LEFT
            link(r, targets[i])
        }
    }

    private fun lookTab(c: Canvas, k: Kit, look: PlannerLook, r: RectF, label: String, i: Int, own: Boolean) {
        val (ground, ink) = look.tabOn?.takeIf { own } ?: (look.tabs[(i - 1 + look.tabs.size) % look.tabs.size] to look.tabInk)
        k.fill.color = ground
        c.drawPath(Path().apply { addRoundRect(r, floatArrayOf(0f, 0f, 10f, 10f, 10f, 10f, 0f, 0f), Path.Direction.CW) }, k.fill)
        k.tab.color = ink; k.tab.textSize = 12f; k.tab.textAlign = Paint.Align.CENTER
        c.save()
        c.rotate(90f, r.centerX(), r.centerY())
        c.drawText(label, r.centerX(), r.centerY() + 4.3f, k.tab)
        c.restore()
    }

    /** A box of the design's: its ground and edge, or a line under its title where it has no boxes. */
    private fun lookCard(c: Canvas, k: Kit, look: PlannerLook, r: RectF, title: String?, size: Float) {
        k.box++
        if (look.boxed) {
            val round = look.round * if (r.height() < 120f) 0.6f else 1f
            k.fill.color = look.boxes[k.box % look.boxes.size]
            c.drawRoundRect(r, round, round, k.fill)
            look.edge?.let { k.stroke.color = it; k.stroke.strokeWidth = 1.4f; c.drawRoundRect(r, round, round, k.stroke) }
        }
        if (title == null) return
        k.bold.color = look.dim; k.bold.textSize = size
        val y = r.top + 6f + size
        c.drawText(titled(title), r.left + k.pad + (if (look.boxed) 2f else 0f), y, k.bold)
        if (!look.boxed) {
            k.stroke.color = look.ink; k.stroke.strokeWidth = 1.6f
            c.drawLine(r.left, y + 6f, r.right, y + 6f, k.stroke)
        }
    }

    /** The designs write a box's title in small letters, each word with its capital. */
    private fun titled(title: String) = title.lowercase(loc).split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(loc) } }

    private fun card(c: Canvas, k: Kit, r: RectF, title: String? = null) {
        if (k.look != null) return lookCard(c, k, k.look, r, title, 10f)
        k.fill.color = k.card
        c.drawRoundRect(r, 10f, 10f, k.fill)
        k.stroke.color = k.faint; k.stroke.strokeWidth = 0.8f
        c.drawRoundRect(r, 10f, 10f, k.stroke)
        if (title != null) {
            k.bold.color = k.ink; k.bold.textSize = 7.5f
            c.drawText(title, r.left + 12f, r.top + 16f, k.bold)
        }
    }

    /** A heading that is not a box's own. */
    private fun heading(c: Canvas, k: Kit, title: String, x: Float, y: Float) {
        k.bold.color = k.look?.dim ?: k.ink; k.bold.textSize = if (k.look == null) 7.5f else 10f
        c.drawText(if (k.look == null) title else titled(title), if (k.look?.boxed == true) x + 2f else x, y, k.bold)
    }

    private fun lines(c: Canvas, k: Kit, l: Float, t: Float, r: Float, b: Float, step: Float = 19f) {
        if (k.look != null) return lookLines(c, k, k.look, l, t + step, r, b, maxOf(step, 25f))
        k.stroke.color = k.faint; k.stroke.strokeWidth = 0.7f
        var y = t + step
        while (y < b - 4f) { c.drawLine(l, y, r, y, k.stroke); y += step }
    }

    /** The design's rules from [y] on, all in one go. */
    private fun lookLines(c: Canvas, k: Kit, look: PlannerLook, l: Float, y: Float, r: Float, b: Float, step: Float) {
        k.stroke.color = k.ruleOf(look); k.stroke.strokeWidth = 1.4f
        if (look.dashed) k.stroke.pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
        var at = y
        while (at < b - 8f) { c.drawLine(l, at, r, at, k.stroke); at += step }
        k.stroke.pathEffect = null
    }

    private fun pill(c: Canvas, k: Kit, r: RectF, label: String, bg: Int, fg: Int = Color.WHITE) {
        k.fill.color = k.look?.let { it.tabs[0] } ?: bg
        c.drawRoundRect(r, r.height() / 2, r.height() / 2, k.fill)
        k.bold.color = k.look?.tabInk ?: fg; k.bold.textSize = if (k.look == null) 7f else 8.5f; k.bold.textAlign = Paint.Align.CENTER
        c.drawText(label, r.centerX(), r.centerY() + 2.5f, k.bold)
        k.bold.textAlign = Paint.Align.LEFT
    }

    private fun heart(c: Canvas, k: Kit, cx: Float, cy: Float, size: Float) {
        val p = Path()
        p.moveTo(cx, cy + size * 0.35f)
        p.cubicTo(cx - size * 0.9f, cy - size * 0.25f, cx - size * 0.45f, cy - size * 0.85f, cx, cy - size * 0.35f)
        p.cubicTo(cx + size * 0.45f, cy - size * 0.85f, cx + size * 0.9f, cy - size * 0.25f, cx, cy + size * 0.35f)
        k.stroke.color = k.accent; k.stroke.strokeWidth = 0.9f
        c.drawPath(p, k.stroke)
    }

    /** A design's head, without a box: the big [big], the [title] and [sub] beside it, its ornament at the right. */
    private fun lookHeader(c: Canvas, k: Kit, look: PlannerLook, right: Float, big: String, title: String, sub: String, tall: Boolean): RectF {
        val r = RectF(M, M, right, M + if (tall) 92f else 54f)
        val x = r.left + if (look.boxed) 4f else 0f
        k.ornaments.head(c, right, if (tall) 18f else 20f, if (tall) 88f else 58f)
        val number = big.takeIf { it != "≡" }
        if (look.script) {
            k.head.color = look.ink; k.head.textSize = if (tall) 64f else 38f
            c.drawText(listOfNotNull(number, title).joinToString(" "), x, r.top + if (tall) 58f else 32f, k.head)
            k.text.color = look.dim; k.text.textSize = if (tall) 15f else 11f
            c.drawText(sub, x + 2f, r.top + if (tall) 84f else 50f, k.text)
            return r
        }
        val large = !look.boxed
        val base = r.top + if (tall) 68f else 40f
        k.head.color = look.accent; k.head.textSize = (if (tall) 56f else 40f) * if (large) 1.35f else 1f
        number?.let { c.drawText(it, x, base, k.head) }
        val at = x + if (number == null) 0f else k.head.measureText(number) + if (tall) 12f else 9f
        k.head.color = look.ink; k.head.textSize = if (tall) 24f else 16f
        c.drawText(title, at, base - if (tall) 25f else 16f, k.head)
        k.text.color = look.dim; k.text.textSize = if (tall) 17f else 11f
        c.drawText(sub, at, base, k.text)
        return r
    }

    /** The way to other pages, along the foot of a design's page. */
    private fun lookWays(c: Canvas, k: Kit, link: (RectF, P?) -> Unit, vararg ways: Pair<String, P?>) {
        var x = M
        for ((label, target) in ways) {
            k.bold.textSize = 8.5f
            val r = RectF(x, H - 32f, x + maxOf(58f, k.bold.measureText(label) + 18f), H - 14f)
            pill(c, k, r, label, 0)
            link(r, target)
            x = r.right + 7f
        }
    }

    private fun header(c: Canvas, k: Kit, right: Float, big: String, title: String, sub: String): RectF {
        if (k.look != null) return lookHeader(c, k, k.look, right, big, title, sub, tall = false)
        val r = RectF(M, M, right, M + 54f)
        card(c, k, r)
        k.bold.color = k.accent; k.bold.textSize = 30f
        c.drawText(big, r.left + 14f, r.top + 38f, k.bold)
        val bw = k.bold.measureText(big)
        k.bold.color = k.ink; k.bold.textSize = 13f
        c.drawText(title, r.left + 24f + bw, r.top + 25f, k.bold)
        k.text.color = k.dim; k.text.textSize = 8f
        c.drawText(sub, r.left + 24f + bw, r.top + 38f, k.text)
        return r
    }

    // ---- pages ----

    private fun drawCover(c: Canvas, k: Kit, s: Spec) {
        c.drawColor(s.cover)
        k.bold.color = Color.WHITE; k.bold.textSize = 11f; k.bold.letterSpacing = 0.3f
        c.drawText(if (s.kind == Kind.PLANNER) (if (tr) "AJANDA" else "PLANNER") else (if (tr) "GÜNLÜK" else "JOURNAL"), 46f, 70f, k.bold)
        k.bold.letterSpacing = 0f
        k.fill.color = Color.WHITE
        c.drawRect(46f, 82f, 76f, 84f, k.fill)
        if (s.name.isNotBlank()) {
            k.text.color = 0xDDFFFFFF.toInt(); k.text.textSize = 15f
            c.drawText(s.name, 46f, 110f, k.text)
        }
        val y = s.year.toString()
        k.bold.color = Color.WHITE; k.bold.textSize = 150f
        c.drawText(y.take(2), 40f, H - 210f, k.bold)
        c.drawText(y.drop(2), 40f, H - 70f, k.bold)
    }

    private fun miniMonth(c: Canvas, k: Kit, s: Spec, ym: YearMonth, r: RectF, link: (RectF, P?) -> Unit, dayLinks: Boolean) {
        k.bold.color = k.accent; k.bold.textSize = 10f
        c.drawText(monthName(ym), r.left, r.top + 11f, k.bold)
        link(RectF(r.left, r.top, r.right, r.top + 14f), P.Month(ym))
        val cw = r.width() / 7f
        val ch = (r.height() - 30f) / 6f
        val firstDow = if (s.mondayFirst) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
        k.text.color = k.dim; k.text.textSize = 6f; k.text.textAlign = Paint.Align.CENTER
        for (i in 0 until 7) {
            val dow = firstDow.plus(i.toLong())
            c.drawText(dow.getDisplayName(TextStyle.NARROW_STANDALONE, loc), r.left + cw * i + cw / 2, r.top + 24f, k.text)
        }
        val offset = (ym.atDay(1).dayOfWeek.value - firstDow.value + 7) % 7
        k.text.color = k.ink; k.text.textSize = 7f
        for (d in 1..ym.lengthOfMonth()) {
            val slot = offset + d - 1
            val cx = r.left + cw * (slot % 7) + cw / 2
            val cy = r.top + 30f + ch * (slot / 7) + ch / 2
            c.drawText(d.toString(), cx, cy + 2.5f, k.text)
            if (dayLinks) link(RectF(cx - cw / 2, cy - ch / 2, cx + cw / 2, cy + ch / 2), P.Day(ym.atDay(d)))
        }
        k.text.textAlign = Paint.Align.LEFT
    }

    private fun drawYear(c: Canvas, k: Kit, s: Spec, right: Float, link: (RectF, P?) -> Unit) {
        header(c, k, right, s.year.toString(), if (tr) "Yıllık bakış" else "Year at a glance", if (s.name.isNotBlank()) s.name else "")
        val top = M + 70f
        val cols = 3
        val rows = 4
        val gw = (right - M) / cols
        val gh = (H - 40f - top) / rows
        for (m in 1..12) {
            val col = (m - 1) % cols
            val row = (m - 1) / cols
            val r = RectF(M + col * gw + 6f, top + row * gh + 6f, M + (col + 1) * gw - 6f, top + (row + 1) * gh - 6f)
            card(c, k, r)
            miniMonth(c, k, s, YearMonth.of(s.year, m), RectF(r.left + 10f, r.top + 8f, r.right - 10f, r.bottom - 6f), link, dayLinks = true)
        }
    }

    private fun drawMonth(c: Canvas, k: Kit, s: Spec, ym: YearMonth, right: Float, link: (RectF, P?) -> Unit) {
        header(c, k, right, "%02d".format(ym.monthValue), monthName(ym), ym.year.toString())
        val top = M + 70f
        val grid = RectF(M, top, right, top + 430f)
        card(c, k, grid)
        val firstDow = if (s.mondayFirst) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
        val cw = (grid.width() - 16f) / 7f
        val ch = (grid.height() - 40f) / 6f
        k.bold.color = k.dim; k.bold.textSize = 7f; k.bold.textAlign = Paint.Align.CENTER
        for (i in 0 until 7) {
            val dow = firstDow.plus(i.toLong())
            c.drawText(dow.getDisplayName(TextStyle.SHORT_STANDALONE, loc).uppercase(loc), grid.left + 8f + cw * i + cw / 2, grid.top + 20f, k.bold)
        }
        k.bold.textAlign = Paint.Align.LEFT
        val offset = (ym.atDay(1).dayOfWeek.value - firstDow.value + 7) % 7
        k.stroke.color = k.faint; k.stroke.strokeWidth = k.hair(0.7f)
        for (slot in 0 until 42) {
            val r = RectF(grid.left + 8f + cw * (slot % 7), grid.top + 30f + ch * (slot / 7), grid.left + 8f + cw * (slot % 7 + 1), grid.top + 30f + ch * (slot / 7 + 1))
            c.drawRect(r, k.stroke)
            val d = slot - offset + 1
            if (d in 1..ym.lengthOfMonth()) {
                k.bold.color = k.ink; k.bold.textSize = 9f
                c.drawText(d.toString(), r.left + 5f, r.top + 12f, k.bold)
                link(r, P.Day(ym.atDay(d)))
            }
        }
        val goals = RectF(M, grid.bottom + 12f, (M + right) / 2 - 6f, H - 34f)
        card(c, k, goals, if (tr) "AYLIK HEDEFLER" else "GOALS")
        lines(c, k, goals.left + k.pad, goals.top + 20f, goals.right - k.pad, goals.bottom)
        val notes = RectF((M + right) / 2 + 6f, grid.bottom + 12f, right, H - 34f)
        card(c, k, notes, if (tr) "NOTLAR" else "NOTES")
        lines(c, k, notes.left + k.pad, notes.top + 20f, notes.right - k.pad, notes.bottom)
        if (s.habits && k.look != null) {
            lookWays(c, k, link, (if (tr) "Alışkanlık" else "Habits") to P.Habit(ym))
        } else if (s.habits) {
            val r = RectF(right - 78f, M + 18f, right - 12f, M + 34f)
            pill(c, k, r, if (tr) "Alışkanlık" else "Habits", 0xFFE5484D.toInt())
            link(r, P.Habit(ym))
        }
    }

    private fun drawMonthStart(c: Canvas, k: Kit, s: Spec, ym: YearMonth, right: Float, link: (RectF, P?) -> Unit) {
        k.ornaments.head(c, right, 20f, 96f)
        k.head.color = k.accent; k.head.textSize = 54f
        c.drawText(monthName(ym), M + 6f, M + 80f, k.head)
        k.text.color = k.dim; k.text.textSize = 14f
        c.drawText(ym.year.toString(), M + 10f, M + 104f, k.text)
        val cal = RectF(M, M + 130f, right, M + 380f)
        card(c, k, cal)
        miniMonth(c, k, s, ym, RectF(cal.left + 16f, cal.top + 12f, cal.right - 16f, cal.bottom - 10f), link, dayLinks = true)
        val g = RectF(M, cal.bottom + 14f, right, H - 34f)
        card(c, k, g, if (tr) "BU AYIN HEDEFLERİ" else "THIS MONTH")
        lines(c, k, g.left + k.pad, g.top + 22f, g.right - k.pad, g.bottom, 22f)
    }

    private fun drawDay(c: Canvas, k: Kit, s: Spec, d: LocalDate, right: Float, link: (RectF, P?) -> Unit) {
        val h = header(c, k, right, d.dayOfMonth.toString(), dayName(d), monthName(YearMonth.from(d)) + " " + d.year)
        // ‹ Dün · Yarın › · Aylık
        var x = h.right - 12f
        val y = h.top + 19f
        fun button(label: String, bg: Int, target: P?) {
            val w = 44f
            val r = RectF(x - w, y, x, y + 16f)
            pill(c, k, r, label, bg)
            link(r, target)
            x -= w + 5f
        }
        val ym = YearMonth.from(d)
        if (s.habits) button(if (tr) "Alışkanlık" else "Habits", 0xFFE5484D.toInt(), P.Habit(ym))
        button(if (tr) "Aylık" else "Month", k.ink, P.Month(ym))
        val next = d.plusDays(1)
        button(if (tr) "Yarın ›" else "Next ›", 0xFF8E8A99.toInt(), P.Day(next).takeIf { next.year == s.year })
        val prev = d.minusDays(1)
        button(if (tr) "‹ Dün" else "‹ Prev", 0xFF8E8A99.toInt(), P.Day(prev).takeIf { prev.year == s.year })

        val top = h.bottom + 10f
        val mid = (M + right) / 2
        val todo = RectF(M, top, mid - 5f, top + 170f)
        card(c, k, todo, if (tr) "YAPILACAKLAR" else "TO DO")
        for (i in 0 until 5) {
            val cy = todo.top + 36f + i * 26f
            k.stroke.color = k.dim; k.stroke.strokeWidth = 0.9f
            c.drawRoundRect(RectF(todo.left + k.pad, cy - 6f, todo.left + 22f, cy + 4f), 2f, 2f, k.stroke)
            k.stroke.color = k.faint; k.stroke.strokeWidth = 0.7f
            c.drawLine(todo.left + 30f, cy + 4f, todo.right - k.pad, cy + 4f, k.stroke)
        }
        val plan = RectF(mid + 5f, top, right, top + 170f)
        card(c, k, plan, if (tr) "GÜNÜN PLANI" else "PLAN")
        k.bold.color = k.accent
        lines(c, k, plan.left + k.pad, plan.top + 18f, plan.right - k.pad, plan.bottom)
        val notes = RectF(M, todo.bottom + 10f, right, H - 30f)
        card(c, k, notes, if (tr) "NOTLAR" else "NOTES")
        k.bold.color = k.dim; k.bold.textSize = 6f; k.bold.textAlign = Paint.Align.RIGHT
        c.drawText(if (tr) "GÜNÜN PUANI" else "RATING", notes.right - 70f, notes.top + 17f, k.bold)
        k.bold.textAlign = Paint.Align.LEFT
        for (i in 0 until 5) heart(c, k, notes.right - 58f + i * 11f, notes.top + 14f, 7f)
        lines(c, k, notes.left + k.pad, notes.top + 24f, notes.right - k.pad, notes.bottom)
    }

    /** A planner's day in a design other than the classic: what to do and the hours side by side, the notes under them. */
    private fun drawLookDay(c: Canvas, k: Kit, look: PlannerLook, s: Spec, d: LocalDate, right: Float, link: (RectF, P?) -> Unit) {
        lookHeader(c, k, look, right, d.dayOfMonth.toString(), dayName(d), monthName(YearMonth.from(d)) + " " + d.year, tall = true)
        val step = 35.5f
        val first = 64f
        val mid = (M + right) / 2
        val todo = RectF(M, 130f, mid - 7f, 130f + 230f)
        lookCard(c, k, look, todo, if (tr) "YAPILACAKLAR" else "TO DO", 17f)
        for (i in 0 until 5) {
            val y = todo.top + first + i * step
            val x = todo.left + k.pad + if (look.boxed) 3f else 0f
            k.stroke.color = look.tickInk; k.stroke.strokeWidth = 1.5f
            when (look.tick) {
                TickShape.SQUARE -> c.drawRoundRect(RectF(x, y - 14f, x + 14f, y), 3f, 3f, k.stroke)
                TickShape.CIRCLE -> {
                    k.fill.color = Color.WHITE
                    c.drawCircle(x + 7.5f, y - 7f, 8f, k.fill)
                    c.drawCircle(x + 7.5f, y - 7f, 8f, k.stroke)
                }
                TickShape.HEART -> c.drawPath(heartPath(x + 7.5f, y - 7f, 16f), k.stroke)
            }
        }
        lookLines(c, k, look, todo.left + k.pad + 26f, todo.top + first, todo.right - k.pad, todo.top + first + step * 4 + 9f, step)
        val hours = RectF(mid + 7f, todo.top, right, todo.bottom)
        lookCard(c, k, look, hours, if (tr) "SAATLER" else "HOURS", 17f)
        lookLines(c, k, look, hours.left + k.pad, hours.top + first, hours.right - k.pad, hours.top + first + step * 4 + 9f, step)
        val notes = RectF(M, todo.bottom + 16f, right, H - 42f)
        lookCard(c, k, look, notes, if (tr) "NOTLAR" else "NOTES", 17f)
        k.bold.color = look.dim; k.bold.textSize = 9f; k.bold.textAlign = Paint.Align.RIGHT
        val hearts = notes.right - k.pad - 82f
        c.drawText(if (tr) "Günün Puanı" else "Rating", hearts - 4f, notes.top + 21f, k.bold)
        k.bold.textAlign = Paint.Align.LEFT
        k.stroke.color = look.tickInk; k.stroke.strokeWidth = 1.2f
        for (i in 0 until 5) c.drawPath(heartPath(hearts + 10f + i * 17f, notes.top + 18f, 12f), k.stroke)
        lookLines(c, k, look, notes.left + k.pad, notes.top + first, notes.right - k.pad, notes.bottom, step)
        k.ornaments.foot(c, notes.right - 4f, notes.bottom - 4f, 112f)
        val ym = YearMonth.from(d)
        val prev = d.minusDays(1)
        val next = d.plusDays(1)
        lookWays(
            c, k, link,
            *listOfNotNull(
                (if (tr) "‹ Dün" else "‹ Prev") to P.Day(prev).takeIf { prev.year == s.year },
                (if (tr) "Yarın ›" else "Next ›") to P.Day(next).takeIf { next.year == s.year },
                (if (tr) "Aylık" else "Month") to P.Month(ym),
                ((if (tr) "Alışkanlık" else "Habits") to P.Habit(ym)).takeIf { s.habits },
            ).toTypedArray(),
        )
    }

    private fun heartPath(cx: Float, cy: Float, w: Float) = Path().apply {
        moveTo(cx, cy + w * .44f)
        cubicTo(cx - w * .78f, cy - w * .02f, cx - w * .46f, cy - w * .62f, cx, cy - w * .22f)
        cubicTo(cx + w * .46f, cy - w * .62f, cx + w * .78f, cy - w * .02f, cx, cy + w * .44f)
        close()
    }

    private val QUESTIONS_TR = listOf(
        "Bugün seni en çok ne gülümsetti?", "Bugün kendin için ne yaptın?", "Bugün neyi farklı yapardın?",
        "Bugün kime teşekkür etmek istersin?", "Bugün öğrendiğin bir şey neydi?", "Bugünün en güzel anı neydi?",
        "Yarın için en çok neyi bekliyorsun?", "Bugün seni ne zorladı?", "Bugün hangi küçük şey iyi geldi?",
        "Bugün kendine ne söylemek istersin?", "Bugün neyle gurur duydun?", "Bugün nereye gitmek isterdin?",
        "Bugünü üç kelimeyle anlat.", "Bugün kimi özledin?", "Bugün dinlediğin en güzel şarkı neydi?",
    )
    private val QUESTIONS_EN = listOf(
        "What made you smile today?", "What did you do for yourself today?", "What would you do differently?",
        "Who would you like to thank today?", "What did you learn today?", "What was the best moment today?",
        "What are you looking forward to tomorrow?", "What challenged you today?", "What small thing felt good today?",
        "What would you tell yourself today?", "What are you proud of today?", "Where would you have liked to go?",
        "Describe today in three words.", "Who did you miss today?", "What was the best song you heard today?",
    )

    private fun drawDiaryDay(c: Canvas, k: Kit, s: Spec, d: LocalDate, right: Float, link: (RectF, P?) -> Unit) {
        val sub = monthName(YearMonth.from(d)) + " " + d.year
        val h = k.look?.let { lookHeader(c, k, it, right, d.dayOfMonth.toString(), dayName(d), sub, tall = true) } ?: header(c, k, right, d.dayOfMonth.toString(), dayName(d), sub)
        var y = h.bottom + 10f
        if (s.style == DiaryStyle.QUESTION && s.question) {
            val r = RectF(M, y, right, y + 52f)
            card(c, k, r, if (tr) "GÜNÜN SORUSU" else "TODAY'S QUESTION")
            val q = (if (tr) QUESTIONS_TR else QUESTIONS_EN).let { it[(d.dayOfYear - 1) % it.size] }
            k.text.color = k.ink; k.text.textSize = 11f
            c.drawText(q, r.left + k.pad, r.top + 36f, k.text)
            y = r.bottom + 8f
        }
        val half = (M + right) / 2
        if (s.mood || s.water) {
            val r = RectF(M, y, right, y + 48f)
            card(c, k, r)
            var x = r.left + k.pad
            if (s.mood) {
                heading(c, k, if (tr) "RUH HALİ" else "MOOD", x, r.top + 16f)
                for (i in 0 until 5) {
                    val cx = x + 12f + i * 24f
                    val cy = r.top + 32f
                    k.stroke.color = k.dim; k.stroke.strokeWidth = 0.9f
                    c.drawCircle(cx, cy, 8f, k.stroke)
                    c.drawCircle(cx - 3f, cy - 2f, 0.7f, k.stroke)
                    c.drawCircle(cx + 3f, cy - 2f, 0.7f, k.stroke)
                    val curve = (i - 2) * 1.6f
                    val mouth = Path().apply { moveTo(cx - 3.5f, cy + 3f); quadTo(cx, cy + 3f + curve, cx + 3.5f, cy + 3f) }
                    c.drawPath(mouth, k.stroke)
                }
                x = half
            }
            if (s.water) {
                heading(c, k, if (tr) "SU TAKİBİ" else "WATER", x, r.top + 16f)
                for (i in 0 until 8) {
                    val l = x + i * 18f
                    val cup = Path().apply { moveTo(l, r.top + 24f); lineTo(l + 12f, r.top + 24f); lineTo(l + 10f, r.top + 40f); lineTo(l + 2f, r.top + 40f); close() }
                    k.stroke.color = 0xFF5BA3D9.toInt(); k.stroke.strokeWidth = 0.9f
                    c.drawPath(cup, k.stroke)
                }
            }
            y = r.bottom + 8f
        }
        if (s.grateful) {
            val r = RectF(M, y, right, y + 82f)
            card(c, k, r, if (tr) "MİNNETTARIM…" else "GRATEFUL FOR…")
            for (i in 0 until 3) {
                val ly = r.top + 38f + i * 18f
                k.text.color = k.dim; k.text.textSize = 8f
                c.drawText("${i + 1}.", r.left + k.pad, ly, k.text)
                k.stroke.color = k.faint; k.stroke.strokeWidth = k.hair(0.7f)
                c.drawLine(r.left + 24f, ly + 2f, r.right - k.pad, ly + 2f, k.stroke)
            }
            y = r.bottom + 8f
        }
        if (s.photo || s.style == DiaryStyle.PHOTO) {
            val ph = if (s.style == DiaryStyle.PHOTO) 260f else 150f
            val r = RectF(M, y, right, y + ph)
            card(c, k, r)
            val inner = if (k.pad == 0f) RectF(r) else RectF(r.left + 14f, r.top + 14f, r.right - 14f, r.bottom - 14f)
            k.stroke.color = k.dim; k.stroke.strokeWidth = 0.8f
            k.stroke.pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
            c.drawRoundRect(inner, 8f, 8f, k.stroke)
            k.stroke.pathEffect = null
            k.text.color = k.dim; k.text.textSize = 9f; k.text.textAlign = Paint.Align.CENTER
            c.drawText(if (tr) "fotoğraf / çizim" else "photo / sketch", inner.centerX(), inner.centerY() + 3f, k.text)
            k.text.textAlign = Paint.Align.LEFT
            y = r.bottom + 8f
        }
        val r = RectF(M, y, right, H - 30f)
        if (r.height() > 40f) {
            card(c, k, r, if (tr) "BUGÜN" else "TODAY")
            lines(c, k, r.left + k.pad, r.top + 22f, r.right - k.pad, r.bottom, 20f)
            k.ornaments.foot(c, r.right - 4f, r.bottom - 4f, 78f)
        }
    }

    private fun drawHabit(c: Canvas, k: Kit, s: Spec, ym: YearMonth, right: Float, link: (RectF, P?) -> Unit) {
        header(c, k, right, "%02d".format(ym.monthValue), if (tr) "Alışkanlık takibi" else "Habit tracker", monthName(ym) + " " + ym.year)
        val r = RectF(M, M + 70f, right, H - 34f)
        card(c, k, r)
        val days = ym.lengthOfMonth()
        val nameW = 110f
        val cw = (r.width() - nameW - 24f) / days
        val rowsN = 18
        val rh = (r.height() - 40f) / rowsN
        k.text.color = k.dim; k.text.textSize = 5.5f; k.text.textAlign = Paint.Align.CENTER
        for (d in 1..days) c.drawText(d.toString(), r.left + k.pad + nameW + cw * (d - 1) + cw / 2, r.top + 22f, k.text)
        k.text.textAlign = Paint.Align.LEFT
        k.stroke.color = k.faint; k.stroke.strokeWidth = k.hair(0.6f)
        for (i in 0 until rowsN) {
            val t = r.top + 30f + i * rh
            c.drawLine(r.left + k.pad, t + rh, r.left + k.pad + nameW - 6f, t + rh, k.stroke)
            for (d in 0 until days) {
                val l = r.left + k.pad + nameW + cw * d
                c.drawRoundRect(RectF(l + 1f, t + 3f, l + cw - 1f, t + rh - 3f), 2f, 2f, k.stroke)
            }
        }
        if (k.look != null) return lookWays(c, k, link, (if (tr) "Aylık" else "Month") to P.Month(ym))
        val back = RectF(right - 70f, M + 18f, right - 12f, M + 34f)
        pill(c, k, back, if (tr) "Aylık" else "Month", k.ink)
        link(back, P.Month(ym))
    }

    private fun drawBudget(c: Canvas, k: Kit, ym: YearMonth, right: Float, link: (RectF, P?) -> Unit) {
        header(c, k, right, "%02d".format(ym.monthValue), if (tr) "Bütçe" else "Budget", monthName(ym) + " " + ym.year)
        val mid = (M + right) / 2
        val a = RectF(M, M + 70f, mid - 5f, M + 300f)
        card(c, k, a, if (tr) "GELİR" else "INCOME"); lines(c, k, a.left + k.pad, a.top + 22f, a.right - k.pad, a.bottom)
        val b = RectF(mid + 5f, M + 70f, right, M + 300f)
        card(c, k, b, if (tr) "SABİT GİDER" else "BILLS"); lines(c, k, b.left + k.pad, b.top + 22f, b.right - k.pad, b.bottom)
        val e = RectF(M, a.bottom + 10f, right, H - 34f)
        card(c, k, e, if (tr) "HARCAMALAR" else "SPENDING"); lines(c, k, e.left + k.pad, e.top + 22f, e.right - k.pad, e.bottom)
        if (k.look != null) return lookWays(c, k, link, (if (tr) "Aylık" else "Month") to P.Month(ym))
        val back = RectF(right - 70f, M + 18f, right - 12f, M + 34f)
        pill(c, k, back, if (tr) "Aylık" else "Month", k.ink)
        link(back, P.Month(ym))
    }

    private fun drawPixels(c: Canvas, k: Kit, s: Spec, right: Float) {
        header(c, k, right, s.year.toString(), if (tr) "Yılın pikselleri" else "Year in pixels", if (tr) "Her güne bir renk" else "A colour a day")
        val r = RectF(M, M + 70f, right, H - 90f)
        card(c, k, r)
        val cw = (r.width() - 40f) / 12f
        val ch = (r.height() - 34f) / 31f
        k.text.color = k.dim; k.text.textSize = 6f; k.text.textAlign = Paint.Align.CENTER
        for (m in 1..12) c.drawText(monthShort(m), r.left + 30f + cw * (m - 1) + cw / 2, r.top + 20f, k.text)
        for (d in 1..31) c.drawText(d.toString(), r.left + 16f, r.top + 28f + ch * (d - 1) + ch / 2 + 2f, k.text)
        k.text.textAlign = Paint.Align.LEFT
        k.stroke.color = k.faint; k.stroke.strokeWidth = k.hair(0.6f)
        for (m in 1..12) for (d in 1..YearMonth.of(s.year, m).lengthOfMonth()) {
            val l = r.left + 30f + cw * (m - 1)
            val t = r.top + 28f + ch * (d - 1)
            c.drawRoundRect(RectF(l + 1.5f, t + 1f, l + cw - 1.5f, t + ch - 1f), 2f, 2f, k.stroke)
        }
        val legend = listOf(0xFFF6C344.toInt(), 0xFF7BC47F.toInt(), 0xFF6FA8DC.toInt(), 0xFFB48EE0.toInt(), 0xFFE57373.toInt())
        val names = if (tr) listOf("Harika", "İyi", "Sakin", "Yorgun", "Kötü") else listOf("Great", "Good", "Calm", "Tired", "Bad")
        legend.forEachIndexed { i, col ->
            val x = M + 10f + i * ((right - M) / 5f)
            k.fill.color = col
            c.drawRoundRect(RectF(x, H - 70f, x + 14f, H - 56f), 3f, 3f, k.fill)
            k.text.color = k.ink; k.text.textSize = 8f
            c.drawText(names[i], x + 20f, H - 59f, k.text)
        }
    }

    private fun drawReading(c: Canvas, k: Kit, right: Float) {
        header(c, k, right, "≡", if (tr) "Okuma listesi" else "Reading list", "")
        val r = RectF(M, M + 70f, right, H - 34f)
        card(c, k, r)
        val cols = floatArrayOf(0.5f, 0.32f, 0.18f)
        val heads = if (tr) listOf("KİTAP", "YAZAR", "PUAN") else listOf("BOOK", "AUTHOR", "RATING")
        var x = r.left + k.pad
        val w = r.width() - 24f
        heads.forEachIndexed { i, hd ->
            k.bold.color = k.dim; k.bold.textSize = 7f
            c.drawText(hd, x, r.top + 20f, k.bold)
            x += w * cols[i]
        }
        lines(c, k, r.left + k.pad, r.top + 26f, r.right - k.pad, r.bottom, 24f)
    }

    private fun drawNotes(c: Canvas, k: Kit, right: Float) {
        val r = RectF(M, M, right, H - 30f)
        card(c, k, r, if (tr) "NOTLAR" else "NOTES")
        lines(c, k, r.left + k.pad, r.top + 24f, r.right - k.pad, r.bottom, 20f)
        k.ornaments.foot(c, r.right - 4f, r.bottom - 4f, 92f)
    }
}
