package com.xnotes.core.model

import com.xnotes.core.geometry.Rect
import kotlin.math.abs
import kotlin.math.min

/**
 * Efnotes: a picture that is a page of its own. It lies on the paper as its lowest item, locked, so what
 * the pen writes and the stickers put there go over it, and a tap on it does nothing. Nothing marks it in
 * the file but where it lies: middle on the paper's middle, from one edge to the other.
 */
object PicturePage {

    /** The share of a picture that may be left out for it to run to all four edges without being asked. */
    private const val LEAST_LEFT_OUT = 0.08

    /** How close to the edge still is the edge, in page px. */
    private const val SLACK = 0.05

    /** The share of a picture [w] by [h], as it stands, that filling [paper] leaves out. */
    fun leftOut(w: Double, h: Double, paper: Rect): Double {
        if (w <= 0.0 || h <= 0.0 || paper.w <= 0.0 || paper.h <= 0.0) return 0.0
        val picture = w / h
        val sheet = paper.w / paper.h
        return 1.0 - min(picture / sheet, sheet / picture)
    }

    /** Whether a picture [w] by [h] fills [paper] when nobody says: only where next to nothing of it is lost. */
    fun fills(w: Double, h: Double, paper: Rect): Boolean = leftOut(w, h, paper) <= LEAST_LEFT_OUT

    /** [item], turned as it stands, laid on [paper]: over all of it with [fill], its overhang left out, or else whole and as large as it goes. */
    fun lay(item: ImageItem, paper: Rect, fill: Boolean) {
        val turned = item.orientation % 180 != 0
        val w = item.standingW
        val h = item.standingH
        if (w <= 0.0 || h <= 0.0) return
        if (fill) {
            val scale = maxOf(paper.w / w, paper.h / h)
            val across = min(1.0, paper.w / (w * scale))
            val down = min(1.0, paper.h / (h * scale))
            item.rect = paper
            // The part is told in the picture as stored, before it is turned.
            val (pw, ph) = if (turned) down to across else across to down
            item.part = if (pw == 1.0 && ph == 1.0) null else Rect((1.0 - pw) / 2.0, (1.0 - ph) / 2.0, pw, ph)
        } else {
            val scale = min(paper.w / w, paper.h / h)
            item.rect = Rect(paper.centerX - w * scale / 2.0, paper.centerY - h * scale / 2.0, w * scale, h * scale)
            item.part = null
        }
    }

    /** The picture [items] lie on when it is the page itself, on [paper]; null when the page has none. */
    fun of(items: List<CanvasItem>, paper: Rect): ImageItem? {
        val p = items.firstOrNull() as? ImageItem ?: return null
        if (!p.locked || p.angle != 0.0) return null
        val r = p.rect
        val middle = abs(r.centerX - paper.centerX) <= SLACK && abs(r.centerY - paper.centerY) <= SLACK
        val wide = abs(r.w - paper.w) <= SLACK && r.h <= paper.h + SLACK
        val tall = abs(r.h - paper.h) <= SLACK && r.w <= paper.w + SLACK
        return p.takeIf { middle && (wide || tall) }
    }
}
