package com.xnotes.platform.oldefnotes

import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.Bookmark
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.Document
import com.xnotes.core.model.ImageData
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Page
import com.xnotes.core.model.PageMargins
import com.xnotes.core.model.PageSize
import com.xnotes.core.model.PageStyle
import com.xnotes.core.model.PageTemplates
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.ShapeItem
import com.xnotes.core.model.Stroke
import com.xnotes.core.model.TextItem
import com.xnotes.core.pal.FontFace
import com.xnotes.core.pal.ImageSize
import com.xnotes.core.pal.TextMeasurer
import com.xnotes.core.shapes.ShapeKind
import com.xnotes.core.stroke.Sample
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Efnotes: turns a notebook of the old Efnotes web app (an `ajanda-note` payload, as its Drive
 * backup, its folder on the tablet and its `.ajanda` files hold it) into a note of this app.
 *
 * The old app keeps every position as a fraction of the page box (0..1 across and down), so ink,
 * stickers and text land where they were whatever size the page is here. Pen widths and font sizes
 * it keeps in screen pixels of the page as it was shown; they are scaled from a page [REF_PAGE_HEIGHT]
 * screen pixels tall, the size a page had on the tablet.
 *
 * The old page list (its "page map") is followed: a PDF page, a paper page (blank, lined, squared,
 * dotted, in its paper colour), the cover. Planner pages the old app drew itself come over as plain
 * paper in their colour, with everything written on them.
 *
 * The old eraser painted the ink away pixel by pixel; here the ink under its path is cut out of the
 * strokes drawn before it, so what was erased stays erased.
 */
object OldEfnotesConverter {

    /** The height, in screen pixels, of a page on the tablet the old notes were written on. */
    const val REF_PAGE_HEIGHT = 640.0

    /** The old app's page size when it has no PDF to take one from: A5 in points. */
    private const val BASE_W_PT = 420.0
    private const val BASE_H_PT = 595.0

    /** What a notebook brings besides its payload. */
    class Parts(
        /** The notebook's PDF, a file the new note takes over (it is streamed into the note when written). */
        val pdf: File?,
        /** The PDF's page sizes in points, width and height pairs; null without a PDF. */
        val pdfSizes: FloatArray?,
        /** A picture's file by its old id, or null when it did not come over. */
        val image: (String) -> File?,
    )

    /** How much came over, for the summary the user sees. */
    class Result(val document: Document, val pages: Int, val strokes: Int, val pictures: Int, val texts: Int, val missingPictures: Int, val plannerPages: Int)

    fun isNotebook(p: JSONObject): Boolean = p.optString("format") == "ajanda-note"

    fun convert(p: JSONObject, parts: Parts, measurer: TextMeasurer, probe: (File) -> ImageSize?, dpi: Int = PageSize.DEFAULT_DPI): Result {
        val doc = Document(dpi = dpi)
        doc.created = p.optLong("created").takeIf { it > 0 }
        val pdfCount = (parts.pdfSizes?.size ?: 0) / 2
        if (parts.pdf != null && pdfCount > 0) doc.pdfFile = parts.pdf
        val ptToPx = dpi / 72.0
        val baseW: Double
        val baseH: Double
        if (pdfCount > 0) {
            baseW = parts.pdfSizes!![0].toDouble().takeIf { it >= 1 } ?: BASE_W_PT
            baseH = parts.pdfSizes[1].toDouble().takeIf { it >= 1 } ?: BASE_H_PT
        } else {
            baseW = BASE_W_PT
            baseH = BASE_H_PT
        }

        fun pdfPage(i: Int): Page? {
            if (doc.pdfFile == null || i !in 0 until pdfCount) return null
            val w = parts.pdfSizes!![2 * i].toDouble()
            val h = parts.pdfSizes[2 * i + 1].toDouble()
            return if (w >= 1 && h >= 1) Page(w * ptToPx, h * ptToPx, pdfPage = i, style = PageStyle(template = PageTemplates.NONE))
            else Page(baseW * ptToPx, baseH * ptToPx, pdfPage = i, style = PageStyle(template = PageTemplates.NONE))
        }
        fun paper(style: PageStyle) = Page(baseW * ptToPx, baseH * ptToPx, style = style)

        // --- the pages, as the old page map lists them ---
        val map = obj(p.opt("pagemap"))?.takeIf { it.optJSONArray("pages") != null }
        var plannerPages = 0
        var coverEntry: JSONObject? = null
        if (map != null) {
            val list = map.getJSONArray("pages")
            for (i in 0 until list.length()) {
                val e = list.optJSONObject(i) ?: JSONObject()
                when (e.optString("k")) {
                    "p" -> doc.pages.add(pdfPage(e.optInt("n", 1) - 1) ?: paper(PageStyle(template = PageTemplates.NONE)))
                    "c" -> {
                        val cover = map.optJSONObject("cover") ?: JSONObject()
                        val page = Page(baseW * ptToPx, baseH * ptToPx, style = PageStyle(pageColor = color(cover.optString("c1"), Rgba(0x7a, 0x2b, 0x4f)), template = PageTemplates.NONE), margins = PageMargins(0.0, 0.0, 0.0, 0.0))
                        if (doc.pages.isEmpty()) {
                            page.cover = true
                            coverEntry = cover
                        }
                        doc.pages.add(page)
                    }
                    "b" -> doc.pages.add(paper(paperStyle(e.optString("t"), e.optString("bg"), ptToPx)))
                    else -> {
                        plannerPages++
                        doc.pages.add(paper(PageStyle(pageColor = color(e.optString("bg"), null), template = PageTemplates.NONE)))
                    }
                }
            }
        } else if (doc.pdfFile != null) {
            for (i in 0 until pdfCount) doc.pages.add(pdfPage(i)!!)
        }

        val ink = obj(p.opt("ink")) ?: JSONObject()
        val objects = obj(p.opt("objects")) ?: JSONObject()
        // A notebook with neither map nor PDF: as many paper pages as its writing reaches.
        val reach = max(maxKey(ink), maxKey(objects))
        if (doc.pages.isEmpty()) repeat(max(1, max(p.optInt("pages", 0), reach))) { doc.pages.add(paper(PageStyle(template = PageTemplates.NONE))) }
        while (doc.pages.size < reach) doc.pages.add(paper(PageStyle(template = PageTemplates.NONE)))

        val counts = IntArray(4)
        var missing = 0
        coverEntry?.let { cover ->
            val page = doc.pages[0]
            val img = cover.optString("img").takeIf { it.isNotEmpty() && cover.optString("style") == "image" }
            if (img != null) {
                val f = parts.image(img)
                val size = f?.let(probe)
                if (f != null && size != null && size.width > 0 && size.height > 0) {
                    page.items.add(coverPicture(page, f, size))
                    counts[1]++
                } else missing++
            }
            val title = cover.optString("title")
            if (title.isNotBlank()) {
                val c1 = color(cover.optString("c1"), Rgba(0x7a, 0x2b, 0x4f))!!
                val tc = color(cover.optString("tcolor"), null) ?: if (c1.luminance() < 0.55 || img != null) Rgba(255, 255, 255) else Rgba(0x2a, 0x24, 0x30)
                val k = page.width / baseW
                val fs = min(46.0, baseW * 0.13) * k
                val w = page.width * 0.8
                page.items.add(TextItem(Pt((page.width - w) / 2, page.height * 0.42), w, title, tc, fs / com.xnotes.platform.AndroidText.POINTS_TO_PX, FontFace.SANS, measurer))
                counts[3]++
            }
        }

        // --- what was written on each page ---
        for (idx in doc.pages.indices) {
            val page = doc.pages[idx]
            val key = (idx + 1).toString()
            val scale = page.height / REF_PAGE_HEIGHT
            val front = ArrayList<CanvasItem>()
            val objs = objects.optJSONArray(key)
            if (objs != null) for (i in 0 until objs.length()) {
                val it = objs.optJSONObject(i) ?: continue
                when (it.optString("type")) {
                    "image" -> {
                        val item = picture(it, page, parts, probe)
                        if (item == null) missing++ else {
                            page.items.add(item)
                            counts[1]++
                        }
                    }
                    "shape" -> shape(it, page, scale)?.let { s -> front.add(s) }
                    "text" -> text(it, page, scale, measurer)?.let { t ->
                        front.add(t)
                        counts[3]++
                    }
                }
            }
            val strokes = ink.optJSONArray(key)
            if (strokes != null) {
                val made = InkCutter(page.width, page.height, scale).run(strokes)
                page.items.addAll(made)
                counts[0] += made.size
            }
            page.items.addAll(front)
        }

        // --- bookmarks: the old app marks pages by number ---
        val marks = arr(p.opt("bookmarks"))
        if (marks != null) for (i in 0 until marks.length()) {
            val n = marks.optInt(i, 0)
            if (n in 1..doc.pages.size) doc.bookmarks.add(Bookmark(n - 1, "Sayfa $n"))
        }
        return Result(doc, doc.pages.size, counts[0], counts[1], counts[3], missing, plannerPages)
    }

    // --- pages ---

    /** The old paper kinds as this app's rulings; spacings are in the old page's points. */
    internal fun paperStyle(t: String?, bg: String?, ptToPx: Double): PageStyle {
        val c = color(bg, null)
        val (template, spacing) = when (t) {
            null, "", "blank", "c2plain", "c3plain" -> PageTemplates.NONE to null
            "lined", "margin", "c2lined", "c3lined", "cornell", "cornell4", "cornell5", "todo", "weekly", "month", "music", "calli", "story" -> "lines" to 24.0
            "lined2" -> "lines" to 32.0
            "lined3" -> "lines" to 17.0
            "grid", "c2grid", "c3grid", "cornell2", "iso" -> "grid" to 20.0
            "grid2" -> "grid" to 12.0
            "dots", "c2dots", "c3dots", "cornell3" -> "dots" to 20.0
            else -> "lines" to 24.0
        }
        // On dark paper the ruling is drawn light, as the old app did.
        val dark = c != null && c.luminance() < 0.45
        return PageStyle(
            pageColor = c,
            template = template,
            spacing = spacing?.let { it * ptToPx },
            patternColor = if (dark && template != PageTemplates.NONE) Rgba(255, 255, 255, 41) else null,
        )
    }

    // --- objects ---

    private fun picture(it: JSONObject, page: Page, parts: Parts, probe: (File) -> ImageSize?): ImageItem? {
        val id = it.optString("imgId")
        val file = (if (id.isNotEmpty()) parts.image(id) else null) ?: return null
        val size = probe(file) ?: return null
        if (size.width <= 0 || size.height <= 0) return null
        val w = it.optDouble("w", 0.2) * page.width
        val h = it.optDouble("h", 0.2) * page.height
        val x = it.optDouble("x", 0.0) * page.width
        val y = it.optDouble("y", 0.0) * page.height
        // The old app fit the picture inside its box, centred.
        val k = min(w / size.width, h / size.height)
        val dw = size.width * k
        val dh = size.height * k
        val item = ImageItem(ImageData(file, size.width, size.height), Rect(x + (w - dw) / 2, y + (h - dh) / 2, dw, dh), angle = Math.toRadians(it.optDouble("rotation", 0.0)))
        item.locked = it.optBoolean("locked", false)
        return item
    }

    /** The cover picture fills the cover, cut to its shape as the old cover did. */
    private fun coverPicture(page: Page, file: File, size: ImageSize): ImageItem {
        val s = max(page.width / size.width, page.height / size.height)
        val dw = size.width * s
        val dh = size.height * s
        val l = ((dw - page.width) / 2) / dw
        val t = ((dh - page.height) / 2) / dh
        val part = if (l > 1e-4 || t > 1e-4) Rect.ltrb(l, t, 1 - l, 1 - t) else null
        return ImageItem(ImageData(file, size.width, size.height), Rect(0.0, 0.0, page.width, page.height), part = part).also { it.locked = true }
    }

    private fun shape(it: JSONObject, page: Page, scale: Double): ShapeItem? {
        val w = it.optDouble("w", 0.18) * page.width
        val h = it.optDouble("h", 0.18) * page.height
        val cx = it.optDouble("x", 0.0) * page.width + w / 2
        val cy = it.optDouble("y", 0.0) * page.height + h / 2
        val side = min(w, h)
        val u = side / 100.0 // the old shapes were drawn in a 100-unit square
        val kindId = when (it.optString("shape")) {
            "circle" -> "ellipse"
            "line" -> "line"
            "triangle" -> "triangle"
            "diamond" -> "diamond"
            "star" -> "star"
            "heart" -> "heart"
            "arrow" -> "arrow_right"
            else -> "rounded_rect"
        }
        val kind = ShapeKind.fromIdOrNull(kindId) ?: ShapeKind.RECTANGLE
        val stroke = color(it.optString("stroke"), Rgba(0xa6, 0x6e, 0x87))!!
        val fillName = it.optString("fill")
        val fill = if (kindId == "line" || fillName == "none") null else color(fillName, Rgba(0xf3, 0xd8, 0xdf))
        val width = it.optDouble("sw", 4.0) * u
        val rot = Math.toRadians(it.optDouble("rotation", 0.0))
        return if (kindId == "line") {
            val (ax, ay) = turn(-38 * u, 38 * u, rot)
            val (bx, by) = turn(38 * u, -38 * u, rot)
            ShapeItem(kind, Pt(cx + ax, cy + ay), Pt(cx + bx, cy + by), stroke, width)
        } else {
            val r = 43 * u
            ShapeItem(kind, Pt(cx - r, cy - r), Pt(cx + r, cy + r), stroke, width, fill, rotation = rot)
        }
    }

    private fun turn(x: Double, y: Double, a: Double): Pair<Double, Double> =
        if (a == 0.0) x to y else (x * kotlin.math.cos(a) - y * kotlin.math.sin(a)) to (x * kotlin.math.sin(a) + y * kotlin.math.cos(a))

    private fun text(it: JSONObject, page: Page, scale: Double, measurer: TextMeasurer): TextItem? {
        val s = it.optString("text")
        if (s.isBlank()) return null
        val x = it.optDouble("x", 0.0) * page.width
        val y = it.optDouble("y", 0.0) * page.height
        val w = max(40.0, it.optDouble("w", 0.4) * page.width * 1.06)
        val px = it.optDouble("fontSize", 36.0) * scale
        val rgba = color(it.optString("color"), Rgba(0x48, 0x36, 0x41))
        return TextItem(Pt(x, y), w, s, rgba, px / com.xnotes.platform.AndroidText.POINTS_TO_PX, FontFace.SANS, measurer)
    }

    // --- JSON odds and ends: the old payload holds some parts as JSON text, some as JSON ---

    internal fun obj(v: Any?): JSONObject? = when (v) {
        is JSONObject -> v
        is String -> if (v.isBlank() || v == "null") null else runCatching { JSONObject(v) }.getOrNull()
        else -> null
    }

    internal fun arr(v: Any?): JSONArray? = when (v) {
        is JSONArray -> v
        is String -> if (v.isBlank() || v == "null") null else runCatching { JSONArray(v) }.getOrNull()
        else -> null
    }

    private fun maxKey(o: JSONObject): Int {
        var m = 0
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val n = k.toIntOrNull() ?: continue
            val list = o.optJSONArray(k)
            if (list != null && list.length() > 0) m = max(m, n)
        }
        return m
    }

    /** A CSS colour as the old app wrote them: `#rgb`, `#rrggbb`, `#rrggbbaa`, `rgb()` or `rgba()`; [fallback] otherwise. */
    internal fun color(s: String?, fallback: Rgba?): Rgba? {
        val v = s?.trim()?.lowercase() ?: return fallback
        if (v.startsWith("#")) {
            val h = v.substring(1)
            fun hx(a: Int, b: Int) = h.substring(a, b).toIntOrNull(16)
            return when (h.length) {
                3 -> {
                    val r = hx(0, 1) ?: return fallback
                    val g = hx(1, 2) ?: return fallback
                    val b = hx(2, 3) ?: return fallback
                    Rgba(r * 17, g * 17, b * 17)
                }
                6, 8 -> Rgba(hx(0, 2) ?: return fallback, hx(2, 4) ?: return fallback, hx(4, 6) ?: return fallback, if (h.length == 8) hx(6, 8) ?: 255 else 255)
                else -> fallback
            }
        }
        if (v.startsWith("rgb")) {
            val nums = v.substringAfter('(').substringBefore(')').split(',', ' ', '/').mapNotNull { it.trim().ifEmpty { null } }
            if (nums.size < 3) return fallback
            val r = nums[0].toDoubleOrNull() ?: return fallback
            val g = nums[1].toDoubleOrNull() ?: return fallback
            val b = nums[2].toDoubleOrNull() ?: return fallback
            val a = nums.getOrNull(3)?.toDoubleOrNull() ?: 1.0
            return Rgba(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255), (a * 255).toInt().coerceIn(0, 255))
        }
        return when (v) {
            "white" -> Rgba(255, 255, 255)
            "black" -> Rgba(0, 0, 0)
            else -> fallback
        }
    }

    // --- ink ---

    /** A run of points in page pixels, with their pressure (NaN where the old app kept none), and its bounds. */
    private class Run(val xs: DoubleArray, val ys: DoubleArray, val ps: DoubleArray) {
        val n get() = xs.size
        var l = Double.MAX_VALUE
        var t = Double.MAX_VALUE
        var r = -Double.MAX_VALUE
        var b = -Double.MAX_VALUE

        init {
            for (i in 0 until n) {
                l = min(l, xs[i]); r = max(r, xs[i]); t = min(t, ys[i]); b = max(b, ys[i])
            }
        }
    }

    /**
     * The old strokes of one page, in the order they were drawn, as this app's strokes. An eraser
     * stroke cuts away the ink under its path from every stroke before it.
     */
    private class InkCutter(val pageW: Double, val pageH: Double, val scale: Double) {

        /** One drawn stroke's look, and the runs of it still standing. */
        private class Line(val st: JSONObject, var runs: MutableList<Run>)

        fun run(list: JSONArray): List<Stroke> {
            val lines = ArrayList<Line>()
            for (i in 0 until list.length()) {
                val st = list.optJSONObject(i) ?: continue
                val run = unpack(st) ?: continue
                if (st.optBoolean("erase", false)) erase(lines, run, max(0.5, st.optDouble("width", 3.0)) * 4.0 / 2.0 * scale)
                else lines.add(Line(st, mutableListOf(run)))
            }
            val out = ArrayList<Stroke>()
            for (line in lines) for (run in line.runs) build(line.st, run, line.runs.size > 1)?.let(out::add)
            return out
        }

        /** The stroke's points in page pixels: packed (`pts`, base-36 deltas of 1e-5 of the page) or plain (`points`). */
        private fun unpack(st: JSONObject): Run? {
            val xs = ArrayList<Double>()
            val ys = ArrayList<Double>()
            val ps = ArrayList<Double>()
            val packed = st.opt("pts")
            if (packed is String) {
                val v = if (packed.isEmpty()) emptyList() else packed.split(',')
                val pr = (st.opt("prs") as? String)?.split(',')
                var x = 0L
                var y = 0L
                var i = 0
                while (i + 1 < v.size) {
                    val dx = v[i].toLongOrNull(36)
                    val dy = v[i + 1].toLongOrNull(36)
                    if (dx != null && dy != null) {
                        x += dx
                        y += dy
                        xs.add(x / 1e5 * pageW)
                        ys.add(y / 1e5 * pageH)
                        val q = pr?.getOrNull(i shr 1)?.takeIf { it.isNotEmpty() }?.toLongOrNull(36)
                        ps.add(if (q != null) q / 100.0 else Double.NaN)
                    }
                    i += 2
                }
            } else {
                val pts = st.optJSONArray("points") ?: return null
                for (k in 0 until pts.length()) {
                    val q = pts.optJSONObject(k) ?: continue
                    val x = q.optDouble("x", Double.NaN)
                    val y = q.optDouble("y", Double.NaN)
                    if (x.isNaN() || y.isNaN()) continue
                    xs.add(x * pageW)
                    ys.add(y * pageH)
                    ps.add(q.optDouble("pr", Double.NaN))
                }
            }
            if (xs.isEmpty()) return null
            return Run(xs.toDoubleArray(), ys.toDoubleArray(), ps.toDoubleArray())
        }

        /** Cuts the ink within [radius] of the eraser path [e] out of [lines]. */
        private fun erase(lines: List<Line>, e: Run, radius: Double) {
            val grid = SegmentGrid(e, radius)
            val el = e.l - radius; val et = e.t - radius; val er = e.r + radius; val eb = e.b + radius
            val step = max(0.5, radius * 0.5)
            for (line in lines) {
                var changed = false
                val next = ArrayList<Run>(line.runs.size)
                for (run in line.runs) {
                    if (run.r < el || run.l > er || run.b < et || run.t > eb) {
                        next.add(run)
                        continue
                    }
                    val d = densify(run, step)
                    val gone = BooleanArray(d.n) { grid.near(d.xs[it], d.ys[it]) }
                    if (gone.none { it }) {
                        next.add(run)
                        continue
                    }
                    changed = true
                    var i = 0
                    while (i < d.n) {
                        if (gone[i]) { i++; continue }
                        var j = i
                        while (j < d.n && !gone[j]) j++
                        // A lone point left at a cut's edge is a speck, not writing.
                        if (j - i > 1 || d.n == 1) next.add(Run(d.xs.copyOfRange(i, j), d.ys.copyOfRange(i, j), d.ps.copyOfRange(i, j)))
                        i = j
                    }
                }
                if (changed) line.runs = next
            }
        }

        /** [run] with points added along any gap longer than [step], so a cut falls where the eraser went. */
        private fun densify(run: Run, step: Double): Run {
            if (run.n < 2) return run
            val xs = ArrayList<Double>(run.n * 2)
            val ys = ArrayList<Double>(run.n * 2)
            val ps = ArrayList<Double>(run.n * 2)
            for (i in 0 until run.n) {
                if (i > 0) {
                    val ax = run.xs[i - 1]; val ay = run.ys[i - 1]
                    val len = hypot(run.xs[i] - ax, run.ys[i] - ay)
                    val k = floor(len / step).toInt()
                    for (s in 1 until k.coerceAtMost(2000)) {
                        val f = s.toDouble() / k
                        xs.add(ax + (run.xs[i] - ax) * f)
                        ys.add(ay + (run.ys[i] - ay) * f)
                        val pa = run.ps[i - 1]; val pb = run.ps[i]
                        ps.add(if (pa.isNaN() || pb.isNaN()) pb else pa + (pb - pa) * f)
                    }
                }
                xs.add(run.xs[i]); ys.add(run.ys[i]); ps.add(run.ps[i])
            }
            return Run(xs.toDoubleArray(), ys.toDoubleArray(), ps.toDoubleArray())
        }

        /** One standing run as a stroke of this app, with the old pen's look. */
        private fun build(st: JSONObject, run: Run, cut: Boolean): Stroke? {
            if (run.n == 0) return null
            val profile = st.optString("profile")
            val highlighter = profile == "highlighter"
            val dash = st.optString("dash").takeIf { it == "dash" || it == "dot" }
            val base = max(0.5, st.optDouble("width", 3.0)) * scale
            val opacity = st.optDouble("opacity", 1.0).coerceIn(0.05, 1.0)
            val ink = color(st.optString("color"), Rgba(0x29, 0x20, 0x2a))!!
            val ps = st.optDouble("ps", 0.0).coerceIn(0.0, 1.0)
            val hasPressure = run.ps.any { !it.isNaN() }
            // The old width under pressure was base·((1−ps) + ps·(0.3 + 1.4·pr)); this app's is
            // base'·(m + (1−m)·p). The two agree for base' = base·(1 + 0.7·ps), m = (1 − 0.7·ps)/(1 + 0.7·ps).
            val pressure = !highlighter && dash == null && ps > 0.01 && hasPressure && (variable(run) || !(st.has("pv") || st.has("cp")))
            val width: Double
            val m: Double
            if (pressure) {
                width = base * (1 + 0.7 * ps)
                m = (1 - 0.7 * ps) / (1 + 0.7 * ps)
            } else {
                // A steady line kept the width its average pressure gave it, where the old app recorded that.
                var f = 1.0
                if (ps > 0 && hasPressure && (st.has("pv") || st.has("cp"))) {
                    val avg = run.ps.filter { !it.isNaN() }.average()
                    f = (1 - ps) + ps * (0.3 + 1.4 * avg).coerceIn(0.25, 1.9)
                }
                width = base * f
                m = 0.35
            }
            val tool = when {
                highlighter -> Tool.HIGHLIGHTER
                dash != null -> Tool.DASHED
                else -> Tool.PEN
            }
            val config = ToolConfig(
                baseWidth = width,
                pressureEnabled = pressure,
                pressureMinFactor = m,
                rgba = if (highlighter) ink.withAlpha(255) else ink.withAlpha((ink.a * opacity).toInt()),
                dashLength = if (dash == "dot") max(0.5, base * 0.1) else base * 3.0,
                dashGap = if (dash == "dot") base * 2.2 else base * 2.6,
                highlighterAlpha = opacity.coerceIn(0.10, 1.0),
            )
            val samples = ArrayList<Sample>(run.n)
            for (i in 0 until run.n) {
                val p = run.ps[i]
                samples.add(Sample(run.xs[i], run.ys[i], if (p.isNaN()) 0.5 else p.coerceIn(0.0, 1.0), t = i * 8.0))
            }
            val straight = st.optBoolean("straight", false) && !cut
            return Stroke(tool, config, samples, straight = straight)
        }

        private fun variable(run: Run): Boolean {
            var lo = 2.0; var hi = -1.0
            for (p in run.ps) if (!p.isNaN()) { lo = min(lo, p); hi = max(hi, p) }
            return hi - lo > 0.03
        }
    }

    /** The eraser path's segments bucketed by cell, so asking whether a point is under it is quick. */
    private class SegmentGrid(private val e: Run, private val radius: Double) {

        private val cell = max(4.0, radius * 2)
        private val cells = HashMap<Long, MutableList<Int>>()

        init {
            val n = e.xs.size
            if (n == 1) add(0, e.xs[0], e.ys[0], e.xs[0], e.ys[0])
            for (i in 1 until n) add(i - 1, e.xs[i - 1], e.ys[i - 1], e.xs[i], e.ys[i])
        }

        private fun key(cx: Int, cy: Int) = (cx.toLong() shl 32) xor (cy.toLong() and 0xffffffffL)

        private fun add(seg: Int, ax: Double, ay: Double, bx: Double, by: Double) {
            val x0 = floor((min(ax, bx) - radius) / cell).toInt()
            val x1 = floor((max(ax, bx) + radius) / cell).toInt()
            val y0 = floor((min(ay, by) - radius) / cell).toInt()
            val y1 = floor((max(ay, by) + radius) / cell).toInt()
            // A wildly long segment (a stray jump) is skipped rather than filling thousands of cells.
            if ((x1 - x0 + 1).toLong() * (y1 - y0 + 1) > 4000) return
            for (x in x0..x1) for (y in y0..y1) cells.getOrPut(key(x, y)) { ArrayList(2) }.add(seg)
        }

        fun near(px: Double, py: Double): Boolean {
            val list = cells[key(floor(px / cell).toInt(), floor(py / cell).toInt())] ?: return false
            val r2 = radius * radius
            for (s in list) {
                val single = e.xs.size == 1
                val ax = e.xs[s]; val ay = e.ys[s]
                val bx = if (single) ax else e.xs[s + 1]
                val by = if (single) ay else e.ys[s + 1]
                if (dist2(px, py, ax, ay, bx, by) <= r2) return true
            }
            return false
        }

        private fun dist2(px: Double, py: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 < 1e-12) 0.0 else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0.0, 1.0)
            val qx = ax + dx * t - px
            val qy = ay + dy * t - py
            return qx * qx + qy * qy
        }
    }
}
