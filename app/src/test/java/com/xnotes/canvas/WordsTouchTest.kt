package com.xnotes.canvas

import com.xnotes.core.FakeSurfaceFactory
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.history.History
import com.xnotes.core.model.BoxDefaults
import com.xnotes.core.model.Document
import com.xnotes.core.model.ImageData
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Page
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TextItem
import com.xnotes.core.pal.FontFace
import com.xnotes.core.tools.Tool
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/** Words the text menu puts on the page: held, moved, sized and turned by fingers as a sticker is. */
class WordsTouchTest {

    private val page = Page(1000.0, 1400.0, mutableListOf())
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
    private var menu: Rect? = null
    private val ctrl = InteractionController(st, history, FakeTextMeasurer(), requestRender = {}, onSelectionMenu = { menu = it }).apply { setTool(Tool.PAN) }
    private val touch = Touches(ctrl)
    private val look = BoxDefaults(FontFace("Caveat"), 22.0, Rgba(200, 30, 90))

    private fun put(words: String = "Günaydın"): TextItem {
        ctrl.placeWords(0, words, look)
        return page.items.last() as TextItem
    }

    private fun on(t: TextItem): Pt = st.contentToViewport(st.fromPageSpace(0, t.frame().center))

    private fun fingers(mid: Pt, gap: Double, deg: Double): Pair<Pt, Pt> {
        val r = Math.toRadians(deg)
        val d = Pt(cos(r), sin(r)) * (gap / 2.0)
        return mid - d to mid + d
    }

    @Test
    fun theyLandInTheMiddleOfWhatIsSeenPickedWithTheirMenuUp() {
        val t = put()
        val seen = st.visibleContentRect()
        val c = st.fromPageSpace(0, t.frame().center)
        assertEquals((maxOf(seen.left, st.pageRects[0].left) + minOf(seen.right, st.pageRects[0].right)) / 2.0, c.x, 1e-6)
        assertEquals((maxOf(seen.top, st.pageRects[0].top) + minOf(seen.bottom, st.pageRects[0].bottom)) / 2.0, c.y, 1e-6)
        assertEquals(FontFace("Caveat"), t.face)
        assertEquals(Rgba(200, 30, 90), t.rgba)
        assertTrue(t.autoWidth)
        assertEquals(listOf(t), ctrl.selectedItems())
        assertNotNull(menu)
        history.undo()
        assertTrue(page.items.isEmpty())
    }

    /** 22 dp on the screen, wherever the page is zoomed to: at 150 dpi a point is 150/72 px. */
    @Test
    fun theyAreAsLargeAsTheyWereWritten() {
        assertEquals(11.0, put().pointSize, 0.0)
        st.zoom = 0.5
        assertEquals(21.0, put().pointSize, 0.0)
        st.zoom = 2.0
        assertEquals(5.0, put().pointSize, 0.0)
        st.zoom = 8.0
        assertEquals("never too small to be found again", 4.0, put().pointSize, 0.0)
    }

    @Test
    fun aLongLineWrapsWithinThePage() {
        val t = put("uzun bir yazı ".repeat(30).trim())
        assertFalse(t.autoWidth)
        assertTrue(t.frame().w <= 800.0 + 1e-6)
        assertTrue(t.bounds().left >= 0.0 && t.bounds().right <= 1000.0)
    }

    @Test
    fun oneFingerMovesThem() {
        val t = put()
        val from = t.frame()
        touch.press(0, on(t)).drag(0 to on(t) + Pt(120.0, -60.0)).lift(0)
        assertEquals(from.left + 120.0, t.frame().left, 1e-3)
        assertEquals(from.top - 60.0, t.frame().top, 1e-3)
        assertEquals(200.0, st.scrollY, 1e-9)
        assertNotNull("the menu comes back over them", menu)
        // Beside them too, as beside a sticker; over them, clear of the knob that hangs below.
        val at = st.contentToViewport(st.fromPageSpace(0, Pt(t.frame().left + t.frame().w * 0.25, t.frame().top - 18.0)))
        touch.wait(1_000).press(0, at).drag(0 to at + Pt(0.0, 90.0)).lift(0)
        assertEquals(from.top + 30.0, t.frame().top, 1e-3)
        assertEquals(200.0, st.scrollY, 1e-9)
    }

    @Test
    fun twoFingersGrowAndTurnThem() {
        val t = put()
        val c = t.frame().center
        val mid = on(t)
        fun to(gap: Double, deg: Double) = fingers(mid, gap, deg).let { (a, b) -> touch.drag(0 to a, 1 to b, steps = 4) }
        fingers(mid, 200.0, 0.0).let { (a, b) -> touch.press(0, a).press(1, b) }
        to(215.0, 0.0)
        for (deg in 5..60 step 5) to(215.0, deg.toDouble())
        to(430.0, 60.0)
        touch.lift(1).lift(0)
        // The turn begins past the still zone, the growing once the fingers mean it.
        assertTrue("turned ${Math.toDegrees(t.angle)}", Math.toDegrees(t.angle) in 45.0..60.0)
        assertTrue("grown to ${t.pointSize}", t.pointSize in 20.0..23.0)
        assertEquals(c.x, t.frame().center.x, 1.0)
        assertEquals(c.y, t.frame().center.y, 1.0)
        assertEquals("the page kept still", 1.0, st.zoom, 1e-9)
        val lean = t.angle
        history.undo()
        assertEquals(0.0, t.angle, 0.0)
        assertEquals(11.0, t.pointSize, 0.0)
        history.redo()
        assertEquals(lean, t.angle, 0.0)
    }

    @Test
    fun turnedAllTheWayRound() {
        val t = put()
        val mid = on(t)
        fingers(mid, 200.0, 0.0).let { (a, b) -> touch.press(0, a).press(1, b) }
        var most = 0.0
        for (deg in 1..375) {
            fingers(mid, 200.0, deg.toDouble()).let { (a, b) -> touch.drag(0 to a, 1 to b, steps = 1) }
            most = maxOf(most, kotlin.math.abs(t.angle))
        }
        touch.lift(1).lift(0)
        assertTrue("it went through upside down", most > 3.0)
        assertEquals("and is caught on upright", 0.0, t.angle, 1e-6)
        assertEquals(11.0, t.pointSize, 0.05)
    }

    @Test
    fun aTurnedOneIsHeldByWhereItStands() {
        val t = put("uzunca bir satır yazı")
        t.angle = Math.PI / 2.0
        ctrl.clearSelection()
        ctrl.selectPlaced(0, listOf(t))
        val f = t.frame()
        val end = st.contentToViewport(st.fromPageSpace(0, Pt(f.center.x, f.center.y + f.w / 2.0 - 40.0)))
        touch.press(0, end).drag(0 to end + Pt(50.0, 0.0)).lift(0)
        assertEquals(f.left + 50.0, t.frame().left, 1e-3)
        // Where its line ran before the turn there is only page.
        val gone = st.contentToViewport(st.fromPageSpace(0, Pt(t.frame().left - 60.0, t.frame().center.y)))
        touch.wait(1_000).press(0, gone).drag(0 to gone + Pt(0.0, -80.0)).lift(0)
        assertEquals(f.left + 50.0, t.frame().left, 1e-3)
    }

    @Test
    fun wordsAndAStickerTurnTogether() {
        val t = put()
        val sticker = ImageItem(ImageData(File("yok"), 100, 100), Rect(t.frame().left, t.frame().top - 140.0, 100.0, 100.0))
        page.items.add(sticker)
        ctrl.selectPlaced(0, listOf(sticker, t))
        val mid = st.contentToViewport(st.fromPageSpace(0, sticker.rect.union(t.frame()).center))
        fingers(mid, 160.0, 0.0).let { (a, b) -> touch.press(0, a).press(1, b) }
        for (deg in 2..50 step 2) fingers(mid, 160.0, deg.toDouble()).let { (a, b) -> touch.drag(0 to a, 1 to b, steps = 1) }
        touch.lift(1).lift(0)
        assertTrue(t.angle > 0.5)
        assertEquals(sticker.angle, t.angle, 1e-6)
        history.undo()
        assertEquals(0.0, sticker.angle, 0.0)
        assertEquals(0.0, t.angle, 0.0)
    }

    @Test
    fun lockedOrWithARecordingTheFingersKeepToThePage() {
        val t = put()
        t.locked = true
        val at = on(t)
        val from = t.frame()
        touch.press(0, at + Pt(-60.0, 0.0)).press(1, at + Pt(60.0, 0.0))
        touch.drag(0 to at + Pt(-160.0, 0.0), 1 to at + Pt(160.0, 0.0)).lift(1).lift(0)
        assertEquals(from, t.frame())
        assertTrue(st.zoom > 1.2)
    }

    @Test
    fun withTheTextToolArmedOnePutDownEarlierIsPickedUp() {
        for (tool in listOf(Tool.TEXT, Tool.TEXT_BOX)) {
            val t = put()
            ctrl.setTool(tool)
            assertFalse(ctrl.hasSelection)
            val from = t.frame()
            touch.wait(1_000).press(0, on(t)).drag(0 to on(t) + Pt(0.0, 70.0)).lift(0)
            assertEquals("$tool", listOf(t), ctrl.selectedItems())
            assertEquals("$tool", from.top + 70.0, t.frame().top, 1e-3)
            ctrl.setTool(Tool.PAN)
        }
    }
}
