package com.xnotes.platform

import android.graphics.Bitmap
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.Stroke
import com.xnotes.core.pal.LivePencil
import com.xnotes.core.pal.Renderer
import com.xnotes.core.pencil.PencilRaster
import com.xnotes.core.pencil.PencilView
import com.xnotes.core.stroke.WetRibbon
import java.nio.ByteBuffer

/**
 * Efnotes: the pencil's [LivePencil] on a [android.graphics.Canvas].
 *
 * The screen is cut into sheets, bitmaps kept from frame to frame. The points that have settled are laid into
 * [settled] once; each frame the ones still moving are laid over a copy of only the squares they touch, and only
 * those squares, with the ones the last frame's touched, are written again.
 */
class AndroidLivePencil : LivePencil {

    private class Sheet(val alpha: ByteArray, val bmp: Bitmap) {
        var stale = true
    }

    private val settled = PencilRaster()
    private val moving = PencilRaster()
    private val sheets = HashMap<Int, Sheet>()
    private val spare = ArrayList<Sheet>()

    private var owner: Stroke? = null
    private var view: PencilView? = null
    private var width = 0
    private var height = 0

    /** The last point of the ribbon in [settled], which the moving ones are laid from. */
    private var laid = 0

    /** Squares the last frame's moving points touched. */
    private val touched = HashSet<Int>()
    private val again = HashSet<Int>()

    override fun paint(r: Renderer, stroke: Stroke, ribbon: WetRibbon): Boolean {
        val on = r as? AndroidRenderer ?: return false
        val canvas = on.target
        val v = on.pencilView() ?: return true
        if (canvas.width <= 0 || canvas.height <= 0) return false
        if (owner !== stroke || view?.same(v) != true || width != canvas.width || height != canvas.height) {
            restart()
            owner = stroke
            view = v
            width = canvas.width
            height = canvas.height
            if (!settled.begin(v, stroke.lead, screen())) return false
        }
        val centers = ribbon.centerlineArray()
        val radii = ribbon.halfWidthArray()
        val still = ribbon.settledCount
        if (still - laid > 1) laid = settled.add(centers, radii, laid, still - laid, growing = true)
        if (!moving.begin(v, stroke.lead, screen())) return false
        moving.add(centers, radii, laid, ribbon.pointCount - laid, under = settled)

        again.clear()
        again.addAll(touched)
        settled.takeChanged { again.add(it) }
        touched.clear()
        moving.takeChanged { touched.add(it) }
        again.addAll(touched)
        for (index in again) {
            wipe(index)
            (if (moving.touched(index)) moving else settled).resolve(index, ::write)
        }
        on.onPixels(stroke.renderColor) { paint ->
            for ((key, sheet) in sheets) {
                if (sheet.stale) {
                    sheet.bmp.copyPixelsFromBuffer(ByteBuffer.wrap(sheet.alpha))
                    sheet.stale = false
                }
                canvas.drawBitmap(sheet.bmp, (key % ACROSS * SHEET).toFloat(), (key / ACROSS * SHEET).toFloat(), paint)
            }
        }
        return true
    }

    override fun clear() {
        restart()
        spare.forEach { it.bmp.recycle() }
        spare.clear()
        settled.trim()
        moving.trim()
        owner = null
        view = null
    }

    private fun restart() {
        laid = 0
        touched.clear()
        spare.addAll(sheets.values)
        sheets.clear()
    }

    private fun screen() = Rect(0.0, 0.0, width.toDouble(), height.toDouble())

    /** The squares of both rasters start at the screen's corner, so one's index is the other's. */
    private fun wipe(index: Int) {
        val across = (width + PencilRaster.SQUARE - 1) / PencilRaster.SQUARE
        val x = index % across * PencilRaster.SQUARE
        val y = index / across * PencilRaster.SQUARE
        val sheet = sheetAt(x, y)
        for (row in 0 until PencilRaster.SQUARE) {
            val at = (y % SHEET + row) * SHEET + x % SHEET
            sheet.alpha.fill(0, at, at + PencilRaster.SQUARE)
        }
        sheet.stale = true
    }

    private fun write(x: Int, y: Int, w: Int, h: Int, alpha: ByteArray) {
        val sheet = sheetAt(x, y)
        for (row in 0 until h) alpha.copyInto(sheet.alpha, (y % SHEET + row) * SHEET + x % SHEET, row * PencilRaster.SQUARE, row * PencilRaster.SQUARE + w)
        sheet.stale = true
    }

    private fun sheetAt(x: Int, y: Int): Sheet = sheets.getOrPut(y / SHEET * ACROSS + x / SHEET) {
        spare.removeLastOrNull()?.also { it.alpha.fill(0) }
            ?: Sheet(ByteArray(SHEET * SHEET), Bitmap.createBitmap(SHEET, SHEET, Bitmap.Config.ALPHA_8))
    }

    private companion object {
        /** A sheet's side in device pixels, a whole number of [PencilRaster.SQUARE]s and of what a bitmap's row is padded to. */
        const val SHEET = 256

        /** More sheets than any screen is wide, to number them by. */
        const val ACROSS = 1024
    }
}
