package com.xnotes.canvas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.xnotes.core.model.Rgba

/** Where a book lies: its spine, the top of its pages, and the length of a book unit ([BookDepth]), all in pixels. */
internal class BookPose(val spine: Double, val top: Double, val unit: Double)

/**
 * Efnotes: a book off the canvas that drew it, for its way between the shelf and the desk. It holds the
 * pictures it is made of, so the note under it may close or not have been read yet, and looks as it does
 * on the canvas, shut or open at the leaves before page [first] of [pages].
 *
 * [w] by [h] is its page in book units, [cover] its outside with the board round it, [inner] and [still] the
 * pages it lies open at, left and right. [turned] and [rest] colour the leaves either side.
 */
internal class LooseBook(
    val w: Double,
    val h: Double,
    private val pages: Int,
    private val first: Int,
    cover: Bitmap?,
    private val inner: Bitmap?,
    private val still: Bitmap?,
    private val stillW: Double,
    private val stillH: Double,
    private val turned: PageEdge,
    private val rest: PageEdge,
    private val board: Rgba,
    private val dark: Boolean,
    private val edge: Int = 0x2E000000,
    private val hair: Double = 0.6,
) {
    /** Its outside; it may come while the book is on its way already ([dress]), as long as it lies open. */
    @Volatile
    private var cover: Bitmap? = cover

    private val art = BookArt()
    private val block = BookBlock()
    private val print = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val at = RectF(0f, 0f, stillW.toFloat(), stillH.toFloat())

    /** Whether it can be drawn open, its pages known. */
    val opens: Boolean get() = still != null && inner != null

    /** Print [picture] on its outside, at [px] pixels to a unit. Off the main thread, since it takes a while. */
    fun dress(picture: Bitmap, px: Double) {
        if (cover == null) cover = coverOf(picture, w, h, px)
    }

    /** Draw it at [pose], [p] of the way open (0 shut, 1 open). The leaves keep the lines they have at [px] pixels to a unit, however it is scaled. */
    fun draw(c: Canvas, pose: BookPose, p: Double, px: Double) {
        val open = if (opens) p else 0.0
        block.set(open, w, h, pages, first)
        art.ink(board, dark)
        val stacks = BookDepth.open(pages, first, first + 1)
        val read = art.leaves(turned, stacks.left, h, px)
        val toRead = art.leaves(rest, stacks.right, h, px)
        c.save()
        c.translate(pose.spine.toFloat(), pose.top.toFloat())
        c.scale(pose.unit.toFloat(), pose.unit.toFloat())
        val page: ((Canvas) -> Unit)? = still?.takeIf { open > 0.0 }?.let { b -> { on -> on.drawBitmap(b, null, at, print) } }
        art.turn(c, block, cover, if (block.showsCover) null else inner, read, toRead, page, edge, hair)
        c.restore()
    }

    companion object {
        /** The longest side of a picture made for a book on its way. */
        private const val MOST = 1500.0

        /**
         * A book known only by the picture of its cover and how many [pages] it has: shut, its leaves [paper].
         * [ratio] is its page's width over its height, [width] the pixels it will be wide.
         */
        fun shut(picture: Bitmap, ratio: Double, pages: Int, width: Double, paper: Int, board: Rgba, dark: Boolean): LooseBook? {
            if (ratio <= 0.0 || picture.width < 2 || picture.height < 2) return null
            val w = if (ratio <= 1.0) BookDepth.PAGE else BookDepth.PAGE * ratio
            val h = w / ratio
            val n = pages.coerceAtLeast(2)
            val plain = PageEdge(IntArray(PageEdge.OUTER) { paper }, IntArray(PageEdge.FOOT) { paper }, paper, paper)
            return LooseBook(w, h, n, 1.coerceAtMost(n - 1), coverOf(picture, w, h, width / w), null, null, w, h, plain, plain, board, dark)
        }

        /** The outside of a cover printed with [picture], for a page [w] by [h] units at [px] pixels to a unit. */
        fun coverOf(picture: Bitmap, w: Double, h: Double, px: Double): Bitmap? = runCatching {
            val top = -BookBlock.COVER_TOP
            val wide = w + BookDepth.SQUARE
            val high = h + top + BookDepth.SQUARE - 0.4
            val k = px.coerceIn(0.2, MOST / maxOf(wide, high))
            val b = Bitmap.createBitmap((wide * k).toInt().coerceAtLeast(2), (high * k).toInt().coerceAtLeast(2), Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            // A picture kept by the screen cannot be drawn by hand.
            val print = if (picture.config == Bitmap.Config.HARDWARE) picture.copy(Bitmap.Config.ARGB_8888, false) else picture
            c.drawBitmap(print, null, RectF(0f, (top * k).toFloat(), (w * k).toFloat(), ((top + h) * k).toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            if (print !== picture) print.recycle()
            BookArt().carryOn(b, c, w * k, top * k, (top + h) * k, k)
            b
        }.getOrNull()

        /**
         * Where [st]'s book lies shut on its cover, its first page: null where it does not lie so. Asked of a
         * canvas laid out as a note will be, it tells where that note's cover is going to be before it is read.
         */
        fun shutPose(st: CanvasState): BookPose? {
            val row = st.rowRanges().firstOrNull() ?: return null
            if (!st.opensOnCover()) return null
            val page = st.pageRects.getOrNull(row.first) ?: return null
            val o = st.origin()
            val unit = st.bookUnit(row) * st.zoom
            if (unit <= 0.0) return null
            return BookPose(o.x + page.left * st.zoom, o.y + page.top * st.zoom, unit)
        }
    }
}
