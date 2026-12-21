package com.xnotes.planner

import android.graphics.RectF
import java.io.File

/**
 * Writes page-to-page links into a PDF Android's [android.graphics.pdf.PdfDocument] made, which
 * has no way to add them itself. The file is kept as it is and an incremental update is appended:
 * each linked page object written again with its /Annots, a link annotation per rect jumping to
 * its target page, and a new cross-reference section pointing back at the old one, as the PDF
 * standard lets any writer amend a file.
 */
object PdfLinkWriter {

    /** [links]: page index → (rect in page points from the top left, target page index). */
    fun addLinks(src: File, dst: File, pageHeight: Float, links: Map<Int, List<Pair<RectF, Int>>>) {
        val bytes = src.readBytes()
        val text = String(bytes, Charsets.ISO_8859_1)
        val startXref = Regex("startxref\\s+(\\d+)").findAll(text).lastOrNull()?.groupValues?.get(1)?.toLong()
        val trailer = text.lastIndexOf("trailer").takeIf { it >= 0 }?.let { text.substring(it) }
        val rootRef = trailer?.let { Regex("/Root\\s+(\\d+)\\s+0\\s+R").find(it)?.groupValues?.get(1)?.toInt() }
        val size = trailer?.let { Regex("/Size\\s+(\\d+)").find(it)?.groupValues?.get(1)?.toInt() }
        val infoRef = trailer?.let { Regex("/Info\\s+(\\d+)\\s+0\\s+R").find(it)?.groupValues?.get(1)?.toInt() }
        if (links.isEmpty() || startXref == null || rootRef == null || size == null) {
            src.copyTo(dst, overwrite = true)
            return
        }
        // Each object's body, by number: the last definition wins, as a reader takes it.
        val bodies = HashMap<Int, String>()
        Regex("(?s)(\\d+)\\s+0\\s+obj(.*?)endobj").findAll(text).forEach { m ->
            bodies[m.groupValues[1].toInt()] = m.groupValues[2]
        }
        fun ref(body: String, key: String): Int? = Regex("/$key\\s+(\\d+)\\s+0\\s+R").find(body)?.groupValues?.get(1)?.toInt()
        val pagesRoot = bodies[rootRef]?.let { ref(it, "Pages") }
        val order = ArrayList<Int>()
        fun walk(n: Int, depth: Int) {
            if (depth > 32) return
            val body = bodies[n] ?: return
            val kids = Regex("/Kids\\s*\\[([^\\]]*)\\]").find(body)?.groupValues?.get(1)
            if (kids != null && Regex("/Type\\s*/Pages\\b").containsMatchIn(body)) {
                Regex("(\\d+)\\s+0\\s+R").findAll(kids).forEach { walk(it.groupValues[1].toInt(), depth + 1) }
            } else {
                order += n
            }
        }
        if (pagesRoot != null) walk(pagesRoot, 0)
        if (order.isEmpty()) {
            src.copyTo(dst, overwrite = true)
            return
        }

        val out = StringBuilder()
        val offsets = ArrayList<Pair<Int, Long>>()
        var next = size
        val base = bytes.size.toLong() + 1 // the newline written first
        out.append('\n')
        fun emit(num: Int, body: String) {
            offsets += num to (base + out.length - 1)
            out.append(num).append(" 0 obj\n").append(body).append("\nendobj\n")
        }
        for ((page, items) in links) {
            val pageObj = order.getOrNull(page) ?: continue
            val body = bodies[pageObj]?.trim() ?: continue
            if (body.contains("/Annots")) continue
            val annots = ArrayList<Int>()
            for ((r, target) in items) {
                val targetObj = order.getOrNull(target) ?: continue
                val num = next++
                annots += num
                val x1 = r.left; val x2 = r.right
                val y1 = pageHeight - r.bottom; val y2 = pageHeight - r.top
                emit(num, "<< /Type /Annot /Subtype /Link /Rect [%.2f %.2f %.2f %.2f] /Border [0 0 0] /Dest [%d 0 R /XYZ null null null] >>"
                    .format(java.util.Locale.ROOT, x1, y1, x2, y2, targetObj))
            }
            if (annots.isEmpty()) continue
            val close = body.lastIndexOf(">>")
            if (close < 0) continue
            val list = annots.joinToString(" ") { "$it 0 R" }
            emit(pageObj, body.substring(0, close) + " /Annots [" + list + "] " + body.substring(close))
        }
        val xrefAt = base + out.length - 1
        out.append("xref\n")
        for ((num, off) in offsets.sortedBy { it.first }) {
            out.append(num).append(" 1\n").append("%010d 00000 n \n".format(off))
        }
        out.append("trailer\n<< /Size ").append(next).append(" /Root ").append(rootRef).append(" 0 R")
        if (infoRef != null) out.append(" /Info ").append(infoRef).append(" 0 R")
        out.append(" /Prev ").append(startXref).append(" >>\nstartxref\n").append(xrefAt).append("\n%%EOF\n")
        dst.outputStream().use {
            it.write(bytes)
            it.write(out.toString().toByteArray(Charsets.ISO_8859_1))
        }
    }
}
