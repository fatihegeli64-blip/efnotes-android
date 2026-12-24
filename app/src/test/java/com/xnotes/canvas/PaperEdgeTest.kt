package com.xnotes.canvas

import com.xnotes.core.FakeRenderer
import com.xnotes.core.FakeSurfaceFactory
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.history.History
import com.xnotes.core.model.Document
import com.xnotes.core.model.ImageData
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Page
import com.xnotes.core.tools.Tool
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A held picture ends where the paper does, and one put down lands where the page is being looked at. */
class PaperEdgeTest {

    private val left = Page(1000.0, 1400.0, mutableListOf())
    private val right = Page(1000.0, 1400.0, mutableListOf())
    private val more = Page(1000.0, 1400.0, mutableListOf())
    private val st = CanvasState(Document(mutableListOf(left, right, more)), FakeSurfaceFactory(), Palette.DEFAULT).apply {
        viewportW = 1100
        viewportH = 1200
        devicePxPerDp = 1.0
        verticalScroll = false
        viewingMode = ViewingMode.DOUBLE
        relayout()
        zoom = 0.5
        scrollX = 0.0
        scrollY = 0.0
        clampScroll()
    }
    private val ctrl = InteractionController(st, History(), FakeTextMeasurer(), requestRender = {}, onSelectionMenu = {}).apply { setTool(Tool.PAN) }
    private val touch = Touches(ctrl)

    private fun photo(rect: Rect): ImageItem {
        val p = ImageItem(ImageData(File("p"), 300, 400), rect)
        left.items.add(p)
        ctrl.selectPlaced(0, listOf(p), baked = false)
        return p
    }

    private fun clips(): List<Rect> = FakeRenderer().also { ctrl.drawOverlay(it) }.clips

    private fun at(x: Double, y: Double) = st.contentToViewport(st.fromPageSpace(0, Pt(x, y)))

    @Test
    fun aHeldPhotoLargerThanThePageIsCutAtItsEdge() {
        photo(Rect(-200.0, -100.0, 1500.0, 2000.0))
        assertEquals(listOf(st.pageRects[0]), clips())
    }

    @Test
    fun draggedItStaysOnItsPageUntilMostOfItIsOverTheOther() {
        photo(Rect(100.0, 200.0, 800.0, 900.0))
        val from = at(500.0, 600.0)
        touch.press(1, from).drag(1 to from + Pt(120.0, 0.0))
        assertEquals("a quarter over the spine", listOf(st.pageRects[0]), clips())
        touch.drag(1 to from + Pt(300.0, 0.0))
        assertEquals("most of it over", listOf(st.pageRects[0], st.pageRects[1]), clips())
        touch.lift(1)
        assertEquals("let go it belongs there", listOf(st.pageRects[1]), clips())
        assertTrue(left.items.isEmpty())
    }

    @Test
    fun aStickerCarriedOverTheSpineShowsOnBothPages() {
        photo(Rect(600.0, 200.0, 200.0, 260.0))
        val from = at(700.0, 330.0)
        touch.press(1, from).drag(1 to from + Pt(110.0, 0.0))
        assertEquals(listOf(st.pageRects[0], st.pageRects[1]), clips())
    }

    @Test
    fun aPairInViewKeepsTogether() {
        assertEquals(1, st.pageToFollow())
        assertEquals("both seen alike", st.currentPageIndex(), st.pageMostSeen())
    }

    @Test
    fun ofAnOpenPairTheOneGoneToIsCurrent() {
        assertEquals("lying even, the later one", 1, st.currentPageIndex())
        st.goToPage(0)
        assertEquals(0, st.currentPageIndex())
        st.goToPage(1)
        assertEquals(1, st.currentPageIndex())
        st.goToPage(0)
        assertEquals(0, st.currentPageIndex())
        st.holdPageAt(st.pageRects[1].center)
        assertEquals("worked on, it is the one meant", 1, st.currentPageIndex())
        st.zoom = 1.5
        st.scrollX = 0.0
        st.scrollY = 300.0
        st.clampScroll()
        assertEquals("but not once another is looked at", 0, st.currentPageIndex())
    }

    @Test
    fun zoomedInThePageLookedAtIsTheOneMeant() {
        st.zoom = 1.5
        st.scrollX = st.pageRects[1].left * 1.5 + 200.0
        st.scrollY = 300.0
        st.clampScroll()
        assertEquals(1, st.pageMostSeen())
        val seen = st.paperSeen(right)
        val visible = st.visibleContentRect()
        assertEquals(visible.w, seen.w, 1e-6)
        assertEquals(visible.h, seen.h, 1e-6)
        assertTrue(seen.left > 0.0 && seen.right < 1000.0 && seen.top > 0.0 && seen.bottom < 1400.0)
        assertEquals("none of this one is on screen", st.footprint(more), st.paperSeen(more))
    }
}
