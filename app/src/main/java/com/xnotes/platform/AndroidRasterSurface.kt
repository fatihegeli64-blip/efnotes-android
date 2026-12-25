package com.xnotes.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import com.xnotes.core.model.Rgba
import com.xnotes.core.pal.LivePencil
import com.xnotes.core.pal.RasterSurface
import com.xnotes.core.pal.Renderer
import com.xnotes.core.pal.SurfaceFactory
import com.xnotes.core.pencil.PencilGrain
import kotlin.concurrent.thread

/** A [RasterSurface] backed by an ARGB_8888 [Bitmap]. */
class AndroidRasterSurface(
    val bitmap: Bitmap,
    override val devicePixelRatio: Double = 1.0,
) : RasterSurface {

    override val width: Int get() = bitmap.width
    override val height: Int get() = bitmap.height

    override fun fill(color: Rgba) {
        bitmap.eraseColor(color.toArgb())
    }

    override fun renderer(): Renderer = AndroidRenderer(Canvas(bitmap))

    override fun hastyRenderer(): Renderer = AndroidRenderer(Canvas(bitmap)).apply { hasty = true }

    override fun ready() {
        if (!bitmap.isRecycled) bitmap.prepareToDraw()
    }

    override fun colors(x: Int, y: Int, w: Int, h: Int): IntArray? =
        if (bitmap.isRecycled || w <= 0 || h <= 0 || x < 0 || y < 0 || x + w > bitmap.width || y + h > bitmap.height) null
        else IntArray(w * h).also { bitmap.getPixels(it, 0, w, x, y, w, h) }

    override fun recycle() {
        if (!bitmap.isRecycled) bitmap.recycle()
    }

    companion object {
        fun create(widthPx: Int, heightPx: Int, devicePixelRatio: Double = 1.0): AndroidRasterSurface {
            val bmp = Bitmap.createBitmap(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            return AndroidRasterSurface(bmp, devicePixelRatio)
        }
    }
}

/** Allocates [AndroidRasterSurface]s for the page cache, thumbnails and frames. */
class AndroidSurfaceFactory : SurfaceFactory {

    init {
        // Efnotes: a moment's work, once, kept off the frame that would first need it.
        GRAIN.value
    }

    private companion object {
        val GRAIN = lazy { thread(name = "pencil-grain", isDaemon = true, priority = Thread.MIN_PRIORITY) { PencilGrain.levels } }
    }

    override fun create(widthPx: Int, heightPx: Int, devicePixelRatio: Double): RasterSurface =
        AndroidRasterSurface.create(widthPx, heightPx, devicePixelRatio)

    override fun livePencil(): LivePencil = AndroidLivePencil()
}
