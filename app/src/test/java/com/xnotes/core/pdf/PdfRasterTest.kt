package com.xnotes.core.pdf

import com.xnotes.canvas.BandGrid
import com.xnotes.core.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

/** A PDF page reaches its far side whatever the zoom, so an open book shows no light line down its spine. */
class PdfRasterTest {

    /** The old Efnotes planner and paper sizes a PDF comes in, in points. */
    private val widths = listOf(800f, 595.28f, 595.2756f, 612f, 841.89f, 419.53f, 1000.5f)
    private val dpi = 150

    /** Columns of a page's cached raster, and how many of them the page is drawn into, as the background painter does it. */
    private fun columns(wPts: Float, res: Double): Pair<Int, Int> {
        val w = wPts / 72.0 * dpi
        val page = Rect(0.0, 0.0, w, w * 1.6)
        val grid = BandGrid(page, res, sideways = false, bandPx = 512, gutter = 4)
        val drawn = PdfRaster.whole(wPts * (res * dpi / 72.0))
        val at = Rect(0.0, 0.0, ceil(w * res) / res, 512 / res)
        val clip = PdfRaster.clip(Rect(0.0, 0.0, w, 512 / res), at, page, page)
        return grid.across to minOf(drawn, Math.round(clip.right * res).toInt())
    }

    @Test
    fun theLastColumnIsAlwaysThePages() {
        for (wPts in widths) for (step in 0..4000) {
            val res = 0.2 + step * 0.00037
            val (all, drawn) = columns(wPts, res)
            val past = wPts / 72.0 * dpi * res - drawn // what of the page lies beyond the drawn columns
            assertTrue("$wPts pt at $res: $drawn of $all, $past over", past <= 1e-3 + 1e-9)
        }
    }

    @Test
    fun thePlannerFittedToTheTabletsWidth() {
        // Two pages and the margins across 1600 px: each page takes 792.39 px and used to stop at 792.
        val res = 1600.0 / (2 * 800 / 72.0 * dpi + 2 * 16.0)
        assertEquals(793 to 793, columns(800f, res))
    }

    @Test
    fun aPageEndingOnAPixelTakesNoMore() {
        assertEquals(800, PdfRaster.whole(800.0))
        assertEquals(800, PdfRaster.whole(800.0000000001))
        assertEquals(800, PdfRaster.whole(799.9999999999))
        assertEquals(801, PdfRaster.whole(800.2))
    }

    @Test
    fun aMarginBesideThePageKeepsItsEdge() {
        val page = Rect(0.0, 0.0, 100.3, 200.3)
        val at = Rect(0.0, 0.0, 101.0, 201.0)
        val clip = PdfRaster.clip(page, at, page, Rect(-20.0, 0.0, 160.0, 200.3))
        assertEquals(100.3, clip.right, 1e-9)
        assertEquals(201.0, clip.bottom, 1e-9)
    }

    @Test
    fun aSliceFromTheMiddleOfThePageIsNotWidened() {
        val page = Rect(0.0, 0.0, 100.3, 200.3)
        val slice = Rect(10.5, 20.5, 40.0, 50.0)
        assertEquals(slice, PdfRaster.clip(slice, Rect(10.0, 20.0, 41.0, 51.0), page, page))
    }
}
