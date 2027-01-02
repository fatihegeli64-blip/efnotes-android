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
import com.xnotes.core.model.Stroke
import com.xnotes.core.stroke.Sample
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolDefaults
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/** Fingers on a selected sticker, from the touches Android sends to where the sticker ends up. */
class StickerTouchTest {

    private val sticker = ImageItem(ImageData(File("yok"), 100, 160), Rect(400.0, 600.0, 100.0, 160.0))
    private val other = ImageItem(ImageData(File("yok"), 100, 100), Rect(515.0, 600.0, 100.0, 100.0))
    private val ink = Stroke(Tool.PEN, ToolDefaults.configFor(Tool.PEN), mutableListOf(Sample(100.0, 100.0, 1.0), Sample(200.0, 160.0, 1.0)))
    private val page = Page(1000.0, 1400.0, mutableListOf(ink, sticker))
    private val st = CanvasState(Document(mutableListOf(page, Page(1000.0, 1400.0, mutableListOf()))), FakeSurfaceFactory(), Palette.DEFAULT).apply {
        viewportW = 1000
        viewportH = 1200
        devicePxPerDp = 1.0
        relayout()
        zoom = 1.0
        scrollY = 200.0
        clampScroll()
    }
    private val history = History()
    private val ctrl = InteractionController(st, history, FakeTextMeasurer(), requestRender = {}).apply {
        setTool(Tool.SELECT)
        selectPlaced(0, listOf(sticker))
    }
    private val touch = Touches(ctrl)
    private val zoom0 = st.zoom
    private val scroll0 = st.scrollY
    private val rect0 = sticker.rect

    /** Where page point ([x], [y]) is on screen now. */
    private fun at(x: Double, y: Double): Pt = st.contentToViewport(st.fromPageSpace(0, Pt(x, y)))

    private fun assertPageStill() {
        assertEquals(zoom0, st.zoom, 1e-9)
        assertEquals(scroll0, st.scrollY, 1e-9)
    }

    private fun assertSelected(yes: Boolean = true) = assertEquals(yes, ctrl.hasSelection)

    /** Turn the two fingers about [mid] from [from] to [to] degrees, [gap] apart. */
    private fun turn(mid: Pt, gap: Double, from: Int, to: Int) {
        val steps = if (to >= from) from..to else from downTo to
        for (deg in steps) {
            val r = Math.toRadians(deg.toDouble())
            val d = Pt(cos(r), sin(r)) * (gap / 2.0)
            touch.drag(0 to mid - d, 1 to mid + d, steps = 1)
        }
    }

    @Test
    fun oneFingerInsideDragsIt() {
        touch.press(0, at(450.0, 680.0)).drag(0 to at(550.0, 630.0)).lift(0)
        assertEquals(500.0, sticker.rect.left, 1e-3)
        assertEquals(550.0, sticker.rect.top, 1e-3)
        assertPageStill()
    }

    @Test
    fun oneFingerJustBesideDragsItToo() {
        for (tool in listOf(Tool.SELECT, Tool.LASSO, Tool.PEN, Tool.HIGHLIGHTER, Tool.ERASER, Tool.PAN)) {
            sticker.rect = rect0
            ctrl.setTool(tool)
            ctrl.selectPlaced(0, listOf(sticker))
            touch.wait(1_000).press(0, at(520.0, 720.0)).drag(0 to at(520.0, 820.0)).lift(0)
            assertEquals("with $tool", rect0.top + 100.0, sticker.rect.top, 1e-3)
            assertPageStill()
            assertSelected()
        }
    }

    /** As a sticker is put on the page the Pan tool is usually the one armed. */
    @Test
    fun withPanArmedAPressOnItIsTheStickers() {
        for (pen in listOf(false, true)) {
            sticker.rect = rect0
            ctrl.setTool(Tool.PAN)
            ctrl.selectPlaced(0, listOf(sticker))
            touch.wait(1_000).press(0, at(450.0, 680.0), pen).drag(0 to at(550.0, 630.0)).lift(0)
            assertEquals(500.0, sticker.rect.left, 1e-3)
            assertPageStill()
            assertSelected()
        }
        touch.wait(1_000).press(0, at(850.0, 1000.0)).drag(0 to at(850.0, 900.0)).lift(0)
        assertEquals("off it the page still scrolls", scroll0 + 100.0, st.scrollY, 1.0)
        assertEquals(500.0, sticker.rect.left, 1e-3)
    }

    @Test
    fun aDragBesideItIsOneUndoStep() {
        touch.press(0, at(520.0, 720.0)).drag(0 to at(620.0, 720.0)).lift(0)
        assertEquals(500.0, sticker.rect.left, 1e-3)
        history.undo()
        assertEquals(rect0, sticker.rect)
        assertFalse(history.canUndo)
    }

    @Test
    fun aTapJustBesideItStillPutsItAway() {
        touch.press(0, at(520.0, 720.0)).lift(0)
        assertSelected(false)
        assertEquals(rect0, sticker.rect)
        assertFalse(history.canUndo)
    }

    @Test
    fun aDragFartherOffScrollsThePage() {
        touch.press(0, at(700.0, 900.0)).drag(0 to at(700.0, 800.0)).lift(0)
        assertEquals(rect0, sticker.rect)
        assertEquals(scroll0 + 100.0, st.scrollY, 1.0)
    }

    @Test
    fun anotherPictureUnderTheFingerIsNotReachedPast() {
        page.items.add(other)
        touch.press(0, at(520.0, 640.0)).drag(0 to at(520.0, 540.0)).lift(0) // between two of the dots
        assertEquals(rect0, sticker.rect)
    }

    @Test
    fun handwritingHasNoSuchReach() {
        ctrl.selectPlaced(0, listOf(ink))
        val was = ink.bounds()
        val beside = was.right + 26.0 to was.centerY
        touch.press(0, at(beside.first, beside.second)).drag(0 to at(beside.first, beside.second + 100.0)).lift(0)
        assertEquals(was, ink.bounds())
    }

    @Test
    fun aPenBesideItStillWrites() {
        ctrl.setTool(Tool.PEN)
        ctrl.selectPlaced(0, listOf(sticker))
        touch.press(0, at(530.0, 720.0), pen = true).drag(0 to at(600.0, 760.0)).lift(0)
        assertEquals(rect0, sticker.rect)
    }

    @Test
    fun twoFingersGrowItAndThePageStays() {
        touch.press(0, at(430.0, 640.0)).press(1, at(470.0, 720.0))
        touch.drag(0 to at(390.0, 560.0), 1 to at(510.0, 800.0)).lift(1).lift(0)
        assertPageStill()
        assertTrue("grew to ${sticker.rect.w}", sticker.rect.w in 230.0..300.0)
        assertEquals("keeps its shape", 1.6, sticker.rect.h / sticker.rect.w, 1e-6)
        assertEquals(450.0, sticker.rect.centerX, 1e-3)
        assertEquals(680.0, sticker.rect.centerY, 1e-3)
        assertEquals(0.0, sticker.angle, 1e-9)
        assertSelected()
        history.undo()
        assertEquals(rect0, sticker.rect)
        assertFalse(history.canUndo)
    }

    @Test
    fun theThumbMayRestOutside() {
        // As in the film: a finger on the sticker, the thumb well below it.
        for (thumbFirst in listOf(false, true)) {
            sticker.rect = rect0
            ctrl.setTool(Tool.SELECT)
            ctrl.selectPlaced(0, listOf(sticker))
            val finger = at(460.0, 640.0)
            val thumb = at(480.0, 880.0)
            touch.wait(1_000)
            if (thumbFirst) touch.press(1, thumb).press(0, finger) else touch.press(0, finger).press(1, thumb)
            touch.drag(0 to finger + Pt(-10.0, -60.0), 1 to thumb + Pt(10.0, 60.0)).lift(0).lift(1)
            assertPageStill()
            assertTrue("grew to ${sticker.rect.w}", sticker.rect.w in 130.0..150.0)
            assertSelected()
        }
    }

    @Test
    fun theFirstFingerMayLandBesideItWithFingerDrawOn() {
        // Off the box a finger starts a band there and puts the selection away; the second brings it back.
        ctrl.fingerDraws = true
        touch.press(1, at(480.0, 880.0)).press(0, at(460.0, 640.0))
        touch.drag(0 to at(450.0, 580.0), 1 to at(490.0, 940.0)).lift(0).lift(1)
        assertPageStill()
        assertTrue("grew to ${sticker.rect.w}", sticker.rect.w > 130.0)
        assertSelected()
    }

    @Test
    fun twoFingersTurnItRoundAndRound() {
        val mid = at(450.0, 680.0)
        touch.press(0, mid - Pt(150.0, 0.0)).press(1, mid + Pt(150.0, 0.0))
        turn(mid, 300.0, 0, 400)
        touch.lift(0).lift(1)
        assertPageStill()
        val turned = Math.toDegrees(sticker.angle)
        assertTrue("turned $turned", turned in 375.0..395.0 || turned in 15.0..35.0)
        assertEquals(100.0, sticker.rect.w, 1.0)
        history.undo()
        assertEquals(0.0, sticker.angle, 1e-9)
        assertFalse(history.canUndo)
    }

    @Test
    fun lettingGoOfOneFingerAndTakingHoldAgainGoesOn() {
        val mid = at(450.0, 680.0)
        touch.press(0, mid - Pt(150.0, 0.0)).press(1, mid + Pt(150.0, 0.0))
        turn(mid, 300.0, 0, 60)
        val first = sticker.angle
        touch.lift(1)
        val at0 = sticker.rect.center
        touch.drag(0 to mid - Pt(150.0, 0.0)) // the finger left alone moves nothing
        assertEquals(at0.x, sticker.rect.centerX, 1e-9)
        assertEquals(first, sticker.angle, 1e-9)
        touch.wait(500).press(1, mid + Pt(150.0, 0.0))
        turn(mid, 300.0, 0, 60)
        touch.lift(1).lift(0)
        assertTrue(sticker.angle > first * 1.7)
        assertPageStill()
        history.undo()
        assertEquals(first, sticker.angle, 1e-9)
        history.undo()
        assertEquals(0.0, sticker.angle, 1e-9)
    }

    @Test
    fun aSecondFingerJoiningALongDragKeepsWhatWasDragged() {
        touch.press(0, at(450.0, 680.0)).drag(0 to at(550.0, 680.0)).wait(400)
        touch.press(1, at(600.0, 800.0)).drag(0 to at(550.0, 640.0), 1 to at(600.0, 840.0)).lift(1).lift(0)
        assertEquals(550.0, sticker.rect.centerX, 1.0)
        assertTrue(sticker.rect.w > 120.0)
        assertPageStill()
        history.undo()
        assertEquals(rect0, sticker.rect)
        assertFalse(history.canUndo)
    }

    @Test
    fun aHandleCaughtByTheFirstOfTwoFingersLetsGo() {
        // The first finger lands on the corner dot and slides a little before the second is down.
        touch.press(0, at(400.0, 600.0)).drag(0 to at(394.0, 594.0), steps = 2).press(1, at(500.0, 760.0))
        assertEquals(rect0, sticker.rect)
        touch.drag(0 to at(350.0, 520.0), 1 to at(550.0, 840.0)).lift(0).lift(1)
        assertEquals(1.6, sticker.rect.h / sticker.rect.w, 1e-6)
        assertEquals(450.0, sticker.rect.centerX, 4.0)
        assertPageStill()
    }

    @Test
    fun twoFingersAwayFromItZoomThePage() {
        touch.press(0, at(700.0, 1000.0)).press(1, at(800.0, 1100.0))
        touch.drag(0 to at(650.0, 950.0), 1 to at(850.0, 1150.0)).lift(0).lift(1)
        assertEquals(rect0, sticker.rect)
        assertTrue(st.zoom > zoom0 * 1.3)
        assertFalse(history.canUndo)
    }

    @Test
    fun withNothingSelectedTwoFingersZoomThePage() {
        ctrl.escape()
        touch.press(0, at(430.0, 640.0)).press(1, at(470.0, 720.0))
        touch.drag(0 to at(390.0, 560.0), 1 to at(510.0, 800.0)).lift(0).lift(1)
        assertEquals(rect0, sticker.rect)
        assertTrue(st.zoom > zoom0 * 1.3)
    }

    @Test
    fun handwritingKeepsThePageZoom() {
        ctrl.selectPlaced(0, listOf(ink))
        val was = ink.bounds()
        // The first finger's tremble before the second lands is no move of the ink.
        st.scrollY = st.minScrollY()
        touch.press(0, at(140.0, 130.0)).drag(0 to at(143.0, 130.0), steps = 1).press(1, at(170.0, 140.0))
        touch.drag(0 to at(80.0, 130.0), 1 to at(260.0, 140.0)).lift(0).lift(1)
        assertEquals(was, ink.bounds())
        assertTrue(st.zoom > zoom0 * 1.3)
        assertFalse(history.canUndo)
    }

    @Test
    fun lockedStickersKeepThePageZoom() {
        sticker.locked = true
        ctrl.selectPlaced(0, listOf(sticker))
        touch.press(0, at(430.0, 640.0)).press(1, at(470.0, 720.0))
        touch.drag(0 to at(390.0, 560.0), 1 to at(510.0, 800.0)).lift(0).lift(1)
        assertEquals(rect0, sticker.rect)
    }

    @Test
    fun aPictureThatFillsTheScreenLeavesThePageItsZoom() {
        sticker.rect = Rect(-2000.0, -2000.0, 6000.0, 6000.0)
        ctrl.selectPlaced(0, listOf(sticker))
        val was = sticker.rect
        touch.press(0, Pt(400.0, 500.0)).press(1, Pt(600.0, 700.0)).drag(0 to Pt(480.0, 580.0), 1 to Pt(520.0, 620.0)).lift(0).lift(1)
        assertEquals(was, sticker.rect)
    }

    @Test
    fun aTouchAndroidTakesBackPutsItBack() {
        touch.press(0, at(430.0, 640.0)).press(1, at(470.0, 720.0)).drag(0 to at(390.0, 560.0), 1 to at(510.0, 800.0))
        assertTrue(sticker.rect.w > 150.0)
        touch.cancel()
        assertEquals(rect0, sticker.rect)
        assertFalse(history.canUndo)
        // And the next touch works as ever.
        touch.wait(1_000).press(0, at(450.0, 680.0)).drag(0 to at(550.0, 680.0)).lift(0)
        assertEquals(500.0, sticker.rect.left, 1e-3)
    }

    @Test
    fun aThirdFingerChangesNothing() {
        touch.press(0, at(430.0, 640.0)).press(1, at(470.0, 720.0)).drag(0 to at(390.0, 560.0), 1 to at(510.0, 800.0))
        val w = sticker.rect.w
        touch.press(2, at(700.0, 900.0)).drag(2 to at(760.0, 1000.0)).lift(2)
        assertEquals(w, sticker.rect.w, 1e-9)
        touch.drag(0 to at(430.0, 640.0), 1 to at(470.0, 720.0)).lift(0).lift(1)
        assertTrue(sticker.rect.w < w)
        assertPageStill()
    }

    @Test
    fun aTurnedStickerTurnsOnFromItsTilt() {
        sticker.angle = Math.toRadians(30.0)
        ctrl.selectPlaced(0, listOf(sticker))
        val mid = at(450.0, 680.0)
        touch.press(0, mid - Pt(150.0, 0.0)).press(1, mid + Pt(150.0, 0.0))
        turn(mid, 300.0, 0, -45)
        assertEquals("caught upright", 0.0, sticker.angle, 0.2)
        touch.lift(0).lift(1)
        assertEquals(100.0, sticker.rect.w, 1.0)
    }

    /** A frame that comes late, as the fingers set off, takes nothing off the turn: every place they were counts. */
    @Test
    fun aTurnBegunWhileTheAppIsBusyIsNotCutShort() {
        val mid = at(450.0, 680.0)
        fun two(deg: Int): Map<Int, Pt> {
            val r = Math.toRadians(deg.toDouble())
            val d = Pt(cos(r), sin(r)) * 150.0
            return mapOf(0 to mid - d, 1 to mid + d)
        }
        fun angleAfter(busy: Boolean): Double {
            sticker.angle = 0.0
            ctrl.selectPlaced(0, listOf(sticker))
            touch.press(0, two(0).getValue(0)).press(1, two(0).getValue(1))
            if (busy) touch.dragWhileBusy((1..200).map { two(it) }) else turn(mid, 300.0, 1, 200)
            turn(mid, 300.0, 201, 240)
            touch.lift(1).lift(0)
            return Math.toDegrees(sticker.angle)
        }
        val smooth = angleAfter(busy = false)
        assertTrue("$smooth", smooth > 210.0 || smooth in -150.0..-110.0)
        assertEquals(smooth, angleAfter(busy = true), 1e-6)
    }

    // --- a sticker so small that its handles' reach used to cover all of it ---

    private fun small(turn: Double = 0.0): ImageItem {
        val item = ImageItem(ImageData(File("yok"), 60, 40), Rect(300.0, 400.0, 60.0, 40.0), angle = turn)
        page.items.add(item)
        ctrl.selectPlaced(0, listOf(item))
        return item
    }

    @Test
    fun aSmallStickerMovesFromItsMiddleInsteadOfBeingSquashed() {
        for (tool in listOf(Tool.SELECT, Tool.PAN, Tool.PEN)) {
            ctrl.setTool(tool)
            for (off in listOf(Pt(0.0, 0.0), Pt(0.0, -8.0), Pt(0.0, 8.0), Pt(-12.0, 0.0), Pt(12.0, 6.0))) {
                val item = small()
                val from = at(330.0, 420.0) + off
                touch.press(0, from).drag(0 to from + Pt(0.0, 150.0)).lift(0)
                assertEquals("$tool $off", 60.0, item.rect.w, 1e-6)
                assertEquals("$tool $off", 40.0, item.rect.h, 1e-6)
                assertEquals("$tool $off", 550.0, item.rect.top, 1.0)
                page.items.remove(item)
            }
        }
    }

    @Test
    fun aSmallTurnedStickerMovesFromItsMiddle() {
        val item = small(Math.toRadians(60.0))
        val from = at(330.0, 420.0)
        touch.press(0, from).drag(0 to from + Pt(100.0, 0.0)).lift(0)
        assertEquals(60.0, item.rect.w, 1e-6)
        assertEquals(40.0, item.rect.h, 1e-6)
        assertEquals(400.0, item.rect.left, 1.0)
    }

    @Test
    fun aSmallStickerStillGrowsByItsCorner() {
        for ((at, by) in listOf(Pt(360.0, 440.0) to Pt(60.0, 40.0), Pt(368.0, 447.0) to Pt(60.0, 40.0))) {
            val item = small()
            val from = at(at.x, at.y)
            touch.press(0, from).drag(0 to from + by).lift(0)
            assertTrue("$at", item.rect.w > 90.0)
            assertEquals("$at", 1.5, item.rect.w / item.rect.h, 1e-6)
            assertEquals("$at", 300.0, item.rect.left, 1e-6)
            assertEquals("$at", 400.0, item.rect.top, 1e-6)
            page.items.remove(item)
        }
    }

    /** Nothing shows on a picture's sides, so a drag from one is the sticker's own: it used to come out squashed. */
    @Test
    fun aStickerHeldByItsSideMovesAndKeepsItsShape() {
        for (pen in listOf(false, true)) for (tool in listOf(Tool.SELECT, Tool.LASSO, Tool.PAN, Tool.PEN)) {
            for (side in listOf(Pt(302.0, 420.0), Pt(358.0, 420.0), Pt(330.0, 402.0), Pt(330.0, 438.0))) for (by in listOf(Pt(120.0, 0.0), Pt(0.0, 90.0))) {
                ctrl.setTool(tool)
                val item = small()
                val from = at(side.x, side.y)
                touch.wait(1_000).press(0, from, pen).drag(0 to from + by).lift(0)
                assertEquals("$tool $side", Rect(300.0 + by.x, 400.0 + by.y, 60.0, 40.0), item.rect)
                page.items.remove(item)
            }
        }
    }

    /** One picture among the selected is enough, or taking hold of a side would squash it with the rest. */
    @Test
    fun aPictureAmongWritingIsNotStretchedEither() {
        ctrl.selectPlaced(0, listOf(ink, sticker))
        val from = at(498.0, 430.0)
        touch.press(0, from).drag(0 to from + Pt(80.0, 0.0)).lift(0)
        assertEquals(Rect(480.0, 600.0, 100.0, 160.0), sticker.rect)
    }

    @Test
    fun handwritingIsStillStretchedByItsSide() {
        ctrl.selectPlaced(0, listOf(ink))
        val was = ink.bounds()
        val from = at(was.right, was.centerY)
        touch.press(0, from).drag(0 to from + Pt(100.0, 0.0)).lift(0)
        assertTrue(ink.bounds().w > was.w + 60.0)
        assertEquals(was.h, ink.bounds().h, 2.0)
    }
}
