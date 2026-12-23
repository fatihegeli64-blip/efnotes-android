package com.xnotes.canvas

import com.xnotes.core.FakeSurfaceFactory
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Pt
import com.xnotes.core.history.History
import com.xnotes.core.model.Document
import com.xnotes.core.model.Page
import com.xnotes.core.tools.Tool
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The touch that closes a menu over the page goes on to the page (see PenPasses): it writes, but a tap leaves nothing. */
class MenuPressTest {
    private val page = Page(1000.0, 1400.0, mutableListOf())
    private val st = CanvasState(Document(mutableListOf(page)), FakeSurfaceFactory(), Palette.DEFAULT).apply {
        viewportW = 1000
        viewportH = 1200
        devicePxPerDp = 1.0
        relayout()
        zoom = 1.0
        clampScroll()
    }
    private val history = History()
    private val ctrl = InteractionController(st, history, FakeTextMeasurer(), requestRender = {}).apply { setTool(Tool.PEN) }
    private val touch = Touches(ctrl)

    /** When the first press of [touch] goes down. */
    private val first = 1_010L

    @Test
    fun theLineAfterAMenuIsDrawn() {
        ctrl.menuPutAway(first)
        touch.press(0, Pt(300.0, 500.0), pen = true).drag(0 to Pt(500.0, 560.0)).lift(0)
        assertEquals(1, page.items.size)
        assertTrue(history.canUndo)
    }

    @Test
    fun aTapThatOnlyClosedTheMenuLeavesNoDot() {
        ctrl.menuPutAway(first)
        touch.press(0, Pt(300.0, 500.0), pen = true).lift(0)
        assertEquals(0, page.items.size)
        assertFalse(history.canUndo)
        touch.wait(1_000).press(0, Pt(300.0, 500.0), pen = true).lift(0)
        assertEquals("the next one is a dot as ever", 1, page.items.size)
    }

    @Test
    fun onlyWhatWritesIsLetBy() {
        assertTrue(ctrl.pressWrites(pen = true))
        assertFalse(ctrl.pressWrites(pen = false))
        ctrl.fingerDraws = true
        assertTrue(ctrl.pressWrites(pen = false))
        for (tool in listOf(Tool.PAN, Tool.SELECT, Tool.ERASER, Tool.TEXT)) {
            ctrl.setTool(tool)
            assertFalse(tool.id, ctrl.pressWrites(pen = true))
        }
        ctrl.setTool(Tool.PEN)
        ctrl.readOnly = true
        assertFalse(ctrl.pressWrites(pen = true))
    }
}
