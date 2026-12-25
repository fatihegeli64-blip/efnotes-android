package com.xnotes.core.pal

import com.xnotes.core.model.Rgba
import com.xnotes.core.model.Stroke
import com.xnotes.core.stroke.WetRibbon

/**
 * An off-screen ARGB pixel buffer (spec 01 §2): the per-page ink cache,
 * thumbnails and decoded images. A host MUST allow drawing
 * additional content into an existing surface (a finished stroke is *appended*
 * to its page cache rather than re-rendering the whole page).
 */
interface RasterSurface {
    val width: Int
    val height: Int

    /** Density tag so a surface rendered at higher pixel density blits at the
     *  correct logical size. */
    val devicePixelRatio: Double

    /** Clear to a solid colour, including fully transparent. */
    fun fill(color: Rgba)

    /** A [Renderer] that draws **into** this surface. */
    fun renderer(): Renderer

    /** Efnotes: [renderer] for a thread that must not wait on a file: see [Renderer.standsIn]. */
    fun hastyRenderer(): Renderer = renderer()

    /** Hand the pixels to the display ahead of the first frame that draws them, where the host can. Any thread. */
    fun ready() {}

    /** The colours (unpremultiplied ARGB, row by row) of the [w] by [h] pixels at [x], [y], or null where the host cannot tell. */
    fun colors(x: Int, y: Int, w: Int, h: Int): IntArray? = null

    /** Release backing memory. Optional; safe to call more than once. */
    fun recycle() {}
}

/** Allocates [RasterSurface]s — the host-provided factory used by caches/thumbnails. */
interface SurfaceFactory {
    fun create(widthPx: Int, heightPx: Int, devicePixelRatio: Double = 1.0): RasterSurface

    /** Efnotes: what draws a pencil stroke still under the pen, or null where each frame has to draw it whole. */
    fun livePencil(): LivePencil? = null
}

/**
 * Efnotes: a pencil stroke still under the pen. The part that has stopped moving is worked out once and kept, so a
 * frame costs what the moving tail does however long the stroke; the two together look as the finished stroke will.
 */
interface LivePencil {
    /** Draw [stroke] as its live [ribbon] has it into [r], or return false when it has to be painted whole. */
    fun paint(r: Renderer, stroke: Stroke, ribbon: WetRibbon): Boolean

    /** Let everything kept go. */
    fun clear()
}
