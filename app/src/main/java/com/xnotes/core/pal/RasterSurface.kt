package com.xnotes.core.pal

import com.xnotes.core.model.Rgba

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
}
