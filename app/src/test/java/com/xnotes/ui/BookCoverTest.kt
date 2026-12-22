package com.xnotes.ui

import androidx.compose.ui.unit.dp
import com.xnotes.settings.TileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The library's one frame: what fills it, what counts as an empty page, and how many stand side by side. */
class BookCoverTest {
    private val w = 120
    private val h = 170
    private fun page(color: Int) = IntArray(w * h) { color }

    @Test fun uprightPagesFillTheFrameAndLyingOnesAreMounted() {
        for (r in listOf(0.617f, 100f / 141f, 0.75f, 8.5f / 11f, 1f)) assertTrue("$r", fillsBook(r))
        for (r in listOf(141f / 100f, 16f / 9f, 0.3f)) assertFalse("$r", fillsBook(r))
    }

    @Test fun anEmptyPageIsPlainWhateverItsColour() {
        for (c in listOf(-1, 0xFFFFFDF5.toInt(), 0xFF1E1E22.toInt())) assertTrue(isPlain(page(c), w, h))
    }

    @Test fun aPageKeepsItsEdgeAndNoiseAndIsStillPlain() {
        val px = page(0xFFFFFFFF.toInt())
        for (x in 0 until w) px[x] = 0xFF999999.toInt()
        for (y in 0 until h) px[y * w] = 0xFF999999.toInt()
        px[60 * w + 60] = 0xFFFCFCFC.toInt()
        assertTrue(isPlain(px, w, h))
    }

    @Test fun oneThinStrokeIsEnoughNotToBePlain() {
        val px = page(0xFFFFFFFF.toInt())
        for (x in 40 until 60) px[80 * w + x] = 0xFF303030.toInt()
        assertFalse(isPlain(px, w, h))
        assertFalse(isPlain(IntArray(4), 2, 2))
    }

    @Test fun theGalleryStandsThreeAcrossOnATabletHeldUpright() {
        assertEquals(3, galleryColumns(607.dp, TileSize.M))
        assertEquals(2, galleryColumns(328.dp, TileSize.M))
        assertEquals(1, galleryColumns(200.dp, TileSize.XL))
        val across = TileSize.entries.map { galleryColumns(1034.dp, it) }
        assertEquals(across.sortedDescending(), across)
        assertEquals(across.distinct(), across)
    }

    @Test
    fun aBookStandsAsThickAsItIsLong() {
        val sizes = listOf(1, 50, 200, 400)
        assertTrue(sizes.map(::bookDepth).zipWithNext().all { (a, b) -> a < b })
        // Even a single sheet has a back board, and nothing outgrows its frame.
        assertTrue(bookDepth(0) > 2f)
        assertEquals(bookDepth(400), bookDepth(5000), 0f)
        assertTrue(bookDepth(5000) <= 10f)
    }

    @Test
    fun theBackBoardTakesTheMeanOfTheCoversEdge() {
        assertEquals(0xFF402060.toInt(), meanColour(intArrayOf(0xFF301050.toInt(), 0xFF503070.toInt())))
        assertEquals(null, meanColour(IntArray(0)))
    }
}
