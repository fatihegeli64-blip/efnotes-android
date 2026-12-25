package com.xnotes.canvas

import com.xnotes.core.FakeSurfaceFactory
import com.xnotes.core.geometry.Pt
import com.xnotes.core.model.Document
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the per-document initial view: opening a document never inherits the previous
 *  one's zoom/scroll, and a remembered view is reapplied even under a zoom lock. */
class InitialViewTest {

    private fun state(pages: Int): CanvasState =
        CanvasState(Document.blank(pages), FakeSurfaceFactory(), Palette.DEFAULT).apply {
            viewportW = 1000
            viewportH = 1400
            relayout()
        }

    @Test fun restoreReappliesViewEvenWhenZoomLocked() {
        val st = state(pages = 3)
        st.zoomLocked = true // fitWidth would no-op here — the bug that leaked the last view
        st.pendingInitialView = InitialView.Restore(zoom = 2.5, scrollX = 0.0, scrollY = 4000.0)
        st.establishInitialView()
        assertEquals(2.5, st.zoom, 1e-9)
        assertEquals(4000.0.coerceIn(0.0, st.maxScrollY()), st.scrollY, 1e-6)
        assertTrue(st.didInitialFit)
    }

    @Test fun openingAnotherDocumentDoesNotInheritTheView() {
        val st = state(pages = 5)
        st.pendingInitialView = InitialView.Restore(zoom = 4.0, scrollX = 0.0, scrollY = 9000.0)
        st.establishInitialView()

        // Open a fresh document with no remembered view: must fit width at the top, not keep 4.0×.
        st.document = Document.blank(2)
        st.relayout()
        st.pendingInitialView = InitialView.FitWidth
        st.didInitialFit = false
        st.establishInitialView()

        val fitWidth = (st.viewportW / st.contentW).coerceIn(CanvasState.MIN_ZOOM, CanvasState.MAX_ZOOM)
        assertEquals(fitWidth, st.zoom, 1e-9)
        assertNotEquals(4.0, st.zoom, 1e-6)
    }

    @Test fun setViewIgnoresZoomLock() {
        val st = state(pages = 1)
        st.zoomLocked = true
        st.setView(1.7, 0.0, 50.0)
        assertEquals(1.7, st.zoom, 1e-9)
    }

    /** The page a note of eight was left at, and the pages in view when it opens with a [cover] put on, or taken off, since. */
    private fun openedAfter(cover: Boolean, vertical: Boolean, mode: ViewingMode): Pair<Int, IntRange> {
        fun shown(pages: Int, covered: Boolean) = state(pages).apply {
            if (covered) document.pages[0].cover = true
            viewingMode = mode
            verticalScroll = vertical
            relayout()
        }
        val was = shown(if (cover) 8 else 9, covered = !cover)
        was.goToPage(5)
        val v = was.viewToKeep()
        val now = shown(if (cover) 9 else 8, covered = cover)
        now.pendingInitialView = InitialView.Restore(v.zoom, v.scrollX, v.scrollY, rows = if (cover) 1 else -1)
        now.establishInitialView()
        return was.currentPageIndex() to now.rowRanges().first { now.currentPageIndex() in it }
    }

    @Test fun aCoverChangedInTheLibraryKeepsThePageLeftAt() {
        for (vertical in listOf(false, true)) for (mode in listOf(ViewingMode.SINGLE, ViewingMode.DOUBLE)) {
            val (left, on) = openedAfter(cover = true, vertical, mode)
            assertTrue("put on, $mode vertical $vertical: $left, $on", left + 1 in on)
            val (before, off) = openedAfter(cover = false, vertical, mode)
            assertTrue("taken off, $mode vertical $vertical: $before, $off", before - 1 in off)
        }
    }

    /** A book of spreads behind a cover, just opened where [zoom] times the fit left it. */
    private fun openedBook(zoom: Double): Pair<CanvasState, InitialView.Restore> {
        val st = state(pages = 7)
        st.viewingMode = ViewingMode.COVER
        st.verticalScroll = false
        st.relayout()
        st.goToPage(3)
        st.zoom = st.fitWidthZoom() * zoom
        st.goToPage(3)
        val left = InitialView.Restore(st.zoom, st.scrollX, st.scrollY)
        st.pendingInitialView = left
        st.openWithCover = true
        st.establishInitialView()
        return st to left
    }

    @Test fun leavingFromTheCoverKeepsThePageLeftAt() {
        val (st, left) = openedBook(zoom = 1.0)
        assertEquals(0, st.currentRow)
        assertEquals(left.scrollX, st.viewToKeep().scrollX, 1e-9)
        st.goToPage(5) // gone elsewhere: from here on it is that page
        assertEquals(st.scrollX, st.viewToKeep().scrollX, 1e-9)
    }

    /** A note of facing pages left at row 3, its first page [bound] as a cover, just opened again. */
    private fun openedFacing(bound: Boolean): CanvasState {
        val st = state(pages = 9)
        st.document.pages[0].cover = bound
        st.viewingMode = ViewingMode.DOUBLE
        st.verticalScroll = false
        st.relayout()
        st.goToPage(st.rowRanges()[3].first)
        st.fitWidth()
        st.pendingInitialView = InitialView.Restore(st.zoom, st.scrollX, st.scrollY)
        st.openWithCover = true
        st.establishInitialView()
        return st
    }

    @Test fun aBookOpensOnItsCoverAndTurningItGoesToThePageLeftAt() {
        val st = openedFacing(bound = true)
        assertEquals(0, st.currentRow)
        assertEquals(3, st.openRow)
        turnCover(st)
        assertEquals(3, st.currentRow)
    }

    @Test fun aNoteWithoutACoverOpensOnThePageLeftAt() {
        val st = openedFacing(bound = false)
        assertEquals(3, st.currentRow)
        assertEquals(null, st.openRow)
    }

    @Test fun aNoteLeftZoomedInOpensOnAWholeCover() {
        val (st, left) = openedBook(zoom = 2.0)
        assertEquals(0, st.currentRow)
        assertEquals(st.fitWidthZoom(), st.zoom, 1e-9)
        assertNotEquals(left.zoom, st.viewToKeep().zoom, 1e-6) // it opens fitted again, so that is what it is left at
    }

    /** Turn the cover of [st], just opened, as a drag to the next page does. */
    private fun turnCover(st: CanvasState) {
        st.flipOffsetX = 380.0
        st.landFlip(st.linkedNeighbourRow()!!)
    }

    @Test fun thePageLeftAtFitsTheWidthHoweverFarInItWasLeft() {
        for (zoom in listOf(0.6, 1.0, 1.3, 2.0, 3.5)) {
            val (st, left) = openedBook(zoom)
            val row = st.openRow!!
            assertEquals("$zoom", st.fitWidthZoom(), st.viewToKeep().zoom, 1e-9)
            turnCover(st)
            assertEquals("$zoom", row, st.currentRow)
            assertEquals("$zoom", st.fitWidthZoom(), st.zoom, 1e-9)
            assertTrue("$zoom", st.fitWidthActive)
            assertEquals("$zoom", 0.0, st.flipOffsetX, 0.0)
            assertEquals("$zoom", left.zoom, st.zoom * zoom, 1e-6)
        }
    }

    @Test fun thePageUnderTheCoverStaysPutAsItLands() {
        val st = state(pages = 7)
        st.viewportH = 500 // too low for the page, so where it was read to matters
        st.viewingMode = ViewingMode.COVER
        st.verticalScroll = false
        st.relayout()
        st.goToPage(3)
        st.fitWidth()
        st.scrollBy(0.0, 90.0)
        val readTo = st.scrollY
        st.pendingInitialView = InitialView.Restore(st.zoom, st.scrollX, st.scrollY)
        st.openWithCover = true
        st.establishInitialView()
        st.flipOffsetX = 380.0
        val row = st.linkedNeighbourRow()!!
        val page = st.rowRanges()[row].first
        val drawn = st.pageRects[page].top * st.zoom + st.origin().y + st.linkedNeighbourOffset(row).y
        st.landFlip(row)
        assertEquals(readTo, st.scrollY, 1e-6)
        assertEquals(drawn, st.contentToViewport(Pt(0.0, st.pageRects[page].top)).y, 1e-6)
    }

    @Test fun aScreenTurnedRoundUnderTheCoverStillFitsThePage() {
        val (st, _) = openedBook(zoom = 2.0)
        st.viewportW = 1400
        st.viewportH = 1000
        st.reflowFitWidthForResize()
        turnCover(st)
        assertEquals(st.fitWidthZoom(), st.zoom, 1e-9)
    }

    @Test fun aSpreadLeftWholeOnALowScreenStaysWhole() {
        val st = state(pages = 7)
        st.viewportW = 1400
        st.viewportH = 700
        st.viewingMode = ViewingMode.COVER
        st.verticalScroll = false
        st.relayout()
        st.goToPage(3)
        st.fitHeight()
        assertTrue(st.zoom < st.fitWidthZoom())
        val whole = st.zoom
        st.pendingInitialView = InitialView.Restore(st.zoom, st.scrollX, st.scrollY)
        st.openWithCover = true
        st.establishInitialView()
        turnCover(st)
        assertEquals(whole, st.zoom, 1e-9)
        assertTrue(st.fitHeightActive)
    }

    @Test fun aNoteScrolledDownFitsTheWidthWhereItWasLeft() {
        val st = state(pages = 9)
        st.setView(st.fitWidthZoom() * 2.0, 0.0, 0.0)
        st.goToPage(5)
        st.pendingInitialView = InitialView.Restore(st.zoom, st.scrollX, st.scrollY)
        st.openWithCover = true
        st.establishInitialView()
        assertEquals(st.fitWidthZoom(), st.zoom, 1e-9)
        assertEquals(5, st.currentPageIndex())
    }

    @Test fun aTabShownAgainKeepsItsZoom() {
        val (st, left) = openedBook(zoom = 2.0)
        st.pendingInitialView = left // shown again, not opened
        st.establishInitialView()
        assertEquals(left.zoom, st.zoom, 1e-9)
        assertEquals(null, st.openRow)
    }
}
