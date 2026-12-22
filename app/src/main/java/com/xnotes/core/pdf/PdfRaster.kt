package com.xnotes.core.pdf

import com.xnotes.core.geometry.Rect
import kotlin.math.ceil

/**
 * Efnotes: how a PDF page is fitted to whole pixels. A page rarely ends on one: its raster keeps a
 * last column (and row) the page covers in part, and in an open book the left page's stands right at
 * the spine. Whatever does not reach across that column shows there as a light line, at the zooms
 * that leave it more or less uncovered and at no others, so the page is drawn out to its far side.
 */
object PdfRaster {
    /** Short of this much of a pixel, a page ends on it: the sizes are worked out in floating point. */
    private const val EVEN = 1e-3

    /** Page-space lengths this near are one, worked out along two ways. */
    private const val SAME = 1e-6

    /** The pixels a page [px] long is drawn over: every one it touches. */
    fun whole(px: Double): Int = ceil(px - EVEN).toInt()

    /**
     * What of a page's raster lying [at] to let through: [slice], the part asked for, and past the
     * page's right and bottom edge, where [content] and all its paper ([cover]) end, the rest of the
     * last pixel. Where a margin follows the page it keeps to its edge. All in page space.
     */
    fun clip(slice: Rect, at: Rect, content: Rect, cover: Rect): Rect {
        return Rect.ltrb(
            slice.left, slice.top,
            far(slice.right, at.right, content.right, cover.right),
            far(slice.bottom, at.bottom, content.bottom, cover.bottom),
        )
    }

    private fun far(slice: Double, at: Double, content: Double, cover: Double): Double =
        if (slice > content - SAME && cover < content + SAME) maxOf(slice, at) else slice
}
