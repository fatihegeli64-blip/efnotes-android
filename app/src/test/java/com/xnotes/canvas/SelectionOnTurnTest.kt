package com.xnotes.canvas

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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A selected sticker, and the menu over it, as its page is pulled, turned and scrolled. */
class SelectionOnTurnTest {

    private val sticker = ImageItem(ImageData(File("yok"), 100, 160), Rect(400.0, 600.0, 100.0, 160.0))
    private val pages = MutableList(4) { Page(1000.0, 1400.0, mutableListOf()) }.also { it[0].items.add(sticker) }
    private val st = CanvasState(Document(pages), FakeSurfaceFactory(), Palette.DEFAULT).apply {
        viewportW = 1000
        viewportH = 1200
        devicePxPerDp = 1.0
        verticalScroll = false
        relayout()
        fitWidth()
    }
    private var menu: Rect? = null
    private val ctrl = InteractionController(st, History(), FakeTextMeasurer(), requestRender = {}, onSelectionMenu = { menu = it }).apply {
        flingEnabled = false // no frame comes to end a glide here
        setTool(Tool.PAN)
        selectPlaced(0, listOf(sticker))
    }
    private val touch = Touches(ctrl)

    private fun at(x: Double, y: Double): Pt = st.contentToViewport(st.fromPageSpace(0, Pt(x, y)))

    @Test
    fun itsMenuGoesWhileThePageIsPulledAndComesBack() {
        val before = menu
        assertNotNull(before)
        val from = at(900.0, 1000.0)
        touch.press(0, from).drag(0 to from - Pt(200.0, 0.0))
        assertNotEquals("the page is pulled", 0.0, st.flipOffsetX, 1e-9)
        assertNull("no menu in the air", menu)
        assertTrue(ctrl.hasSelection)
        // Not quite where it began: that would be a tap, which puts the sticker away.
        touch.drag(0 to from + Pt(0.0, 40.0)).lift(0)
        assertEquals(0.0, st.flipOffsetX, 1e-9)
        assertEquals("back over the sticker", before!!.left, menu!!.left, 1e-6)
        assertEquals(at(450.0, 760.0).y + KNOB_FOOT, menu!!.bottom, 1e-6)
        assertTrue(ctrl.hasSelection)
    }

    @Test
    fun aMenuItsHostPutAwayStaysAway() {
        menu = null
        ctrl.selectionMenuDismissed()
        val from = at(900.0, 1000.0)
        touch.press(0, from).drag(0 to from - Pt(200.0, 0.0)).drag(0 to from + Pt(0.0, 40.0)).lift(0)
        assertNull(menu)
        assertTrue(ctrl.hasSelection)
    }

    @Test
    fun turnedAwayItIsPutBackOnItsPage() {
        assertTrue(ctrl.turnLeaf(1))
        assertNull(menu)
        assertTrue("it turns with its page", ctrl.hasSelection)
        assertNotEquals(0, st.liftedLook(pages[0]))
        assertTrue("the first has landed", ctrl.turnLeaf(1))
        assertEquals(1, st.currentRow)
        assertFalse(ctrl.hasSelection)
        assertNull(menu)
        assertEquals(0, st.liftedLook(pages[0]))
    }

    @Test
    fun aPageGoneToWithoutTurningTakesTheMenuAlongUntilItIsBack() {
        val before = menu
        st.goToPage(2)
        ctrl.followSelectionMenu()
        assertNull(menu)
        st.goToPage(0)
        ctrl.followSelectionMenu()
        assertEquals(before, menu)
    }

    @Test
    fun itsMenuFollowsAZoom() {
        val before = menu!!
        st.setZoomAnchored(at(450.0, 1300.0), st.zoom * 1.5)
        ctrl.followSelectionMenu()
        assertNotEquals(before, menu)
        val box = st.contentToViewport(st.fromPageSpace(0, Pt(400.0, 760.0)))
        assertEquals(box.x, menu!!.left, 1e-6)
        assertEquals(box.y + KNOB_FOOT, menu!!.bottom, 1e-6)
    }

    @Test
    fun aPictureOfThePageTellsWhereItWas() {
        val here = st.liftedLook(pages[0])
        assertNotEquals(0, here)
        assertEquals(0, st.liftedLook(pages[1]))
        val from = at(450.0, 680.0)
        touch.wait(1_000).press(0, from).drag(0 to from + Pt(60.0, 40.0)).lift(0)
        assertNotEquals(400.0, sticker.rect.left, 1.0)
        val moved = st.liftedLook(pages[0])
        assertNotEquals(here, moved)
        ctrl.history.undo()
        assertNotEquals(moved, st.liftedLook(pages[0]))
    }

    /** A finger is never quite still: what it pulled in a tap goes back as after any pull. */
    @Test
    fun aTapOffItLeavesNoPageHalfPulled() {
        val from = at(900.0, 1000.0)
        touch.press(0, from).drag(0 to from - Pt(4.0, 0.0)).lift(0)
        assertFalse(ctrl.hasSelection)
        assertTrue("the page goes back", st.flipOffsetX == 0.0 || st.pageFlipAnimating)
    }

    @Test
    fun aDoubleTapZoomsThoughTheFingerSlippedALittle() {
        ctrl.clearSelection()
        val from = at(900.0, 1000.0)
        touch.wait(2_000).press(0, from).lift(0)
        touch.wait(60).press(0, from).drag(0 to from - Pt(4.0, 0.0), steps = 2).lift(0)
        assertFalse("the zoom does not wait for the page to go back", st.pageFlipAnimating)
        assertEquals(0.0, st.flipOffsetX, 1e-9)
    }

    /** How far under a selection its knob reaches, which its menu keeps clear of. */
    private companion object {
        const val KNOB_FOOT = SelectionChrome.ARM_DP + SelectionChrome.KNOB_DP / 2.0
    }
}
