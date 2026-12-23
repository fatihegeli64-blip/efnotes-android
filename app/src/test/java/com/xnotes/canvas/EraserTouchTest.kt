package com.xnotes.canvas

import com.xnotes.core.FakeSurfaceFactory
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Pt
import com.xnotes.core.history.History
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.Document
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import com.xnotes.core.stroke.Sample
import com.xnotes.core.tools.EraseMode
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolDefaults
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The eraser swept over a page faster than the screen reports it. */
class EraserTouchTest {

    /** Upright lines 40 apart, from x = 100. */
    private val lines = List(20) { n -> line(100.0 + 40.0 * n) }
    private val page = Page(1000.0, 1400.0, lines.toMutableList<CanvasItem>())
    private val st = CanvasState(Document(mutableListOf(page, Page(1000.0, 1400.0, mutableListOf()))), FakeSurfaceFactory(), Palette.DEFAULT).apply {
        viewportW = 1000
        viewportH = 1200
        devicePxPerDp = 1.0
        relayout()
        zoom = 1.0
        scrollY = 100.0
        clampScroll()
    }
    private val history = History()
    private val ctrl = InteractionController(st, history, FakeTextMeasurer(), requestRender = {}).apply { setTool(Tool.ERASER) }
    private val touch = Touches(ctrl)

    private fun line(x: Double) = Stroke(Tool.PEN, ToolDefaults.configFor(Tool.PEN), MutableList(41) { Sample(x, 400.0 + 5.0 * it, 1.0) })

    private fun at(x: Double, y: Double): Pt = st.contentToViewport(st.fromPageSpace(0, Pt(x, y)))

    private fun eraseBy(mode: EraseMode) = ctrl.setToolConfig(Tool.ERASER, ctrl.configFor(Tool.ERASER).copy(eraseMode = mode))

    /** The whole width in two frames, some 400 px apart: nearly every line lies between two points. */
    private fun swipe() = touch.press(0, at(60.0, 500.0), pen = true).drag(0 to at(900.0, 500.0), steps = 2).lift(0)

    @Test
    fun aFastSwipeTakesEveryLineItCrossed() {
        eraseBy(EraseMode.STROKE)
        swipe()
        assertEquals(emptyList<CanvasItem>(), page.items.toList())
        history.undo()
        assertEquals(lines, page.items.toList())
    }

    @Test
    fun aFastSwipeCutsEveryLineItCrossed() {
        eraseBy(EraseMode.AREA)
        swipe()
        assertEquals("each in two", lines.size * 2, page.items.size)
        assertTrue(page.items.none { (it as Stroke).intersectsCircle(it.bounds().centerX, 500.0, 6.0) })
        history.undo()
        assertEquals(lines, page.items.toList())
    }

    @Test
    fun whatItPassedBesideStays() {
        eraseBy(EraseMode.STROKE)
        touch.press(0, at(60.0, 300.0), pen = true).drag(0 to at(900.0, 300.0), steps = 2).lift(0)
        assertEquals(lines, page.items.toList())
        // Two taps far apart are two erases: the way between them was never swept.
        touch.press(0, at(100.0, 500.0), pen = true).lift(0)
        touch.wait(1_000).press(0, at(860.0, 500.0), pen = true).lift(0)
        assertEquals(lines.subList(1, 19), page.items.toList())
    }

    @Test
    fun undoPutsAnErasedLineBackInItsLayer() {
        eraseBy(EraseMode.STROKE)
        touch.press(0, at(300.0, 500.0), pen = true).drag(0 to at(380.0, 500.0), steps = 4).lift(0)
        assertEquals(lines.size - 3, page.items.size)
        history.undo()
        assertEquals(lines, page.items.toList())
        history.redo()
        history.undo()
        assertEquals(lines, page.items.toList())
    }

    @Test
    fun undoPutsADeletedSelectionBackInItsLayer() {
        ctrl.setTool(Tool.SELECT)
        ctrl.selectPlaced(0, listOf(lines[7], lines[3]))
        ctrl.deleteSelection()
        assertEquals(lines.size - 2, page.items.size)
        history.undo()
        assertEquals(lines, page.items.toList())
    }
}
