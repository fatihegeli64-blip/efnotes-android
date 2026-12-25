package com.xnotes.canvas

import com.xnotes.core.FakeSurfaceFactory
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Pt
import com.xnotes.core.history.History
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.Document
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import com.xnotes.core.model.TapeItem
import com.xnotes.core.model.TapeMode
import com.xnotes.core.stroke.Sample
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolDefaults
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A gesture drawn faster than the app draws frames: Android brings its whole way as one event, and none of it may be lost. */
class BusyFrameTest {

    private val word = line(300.0, 400.0)
    private val beside = line(700.0, 400.0)
    private val page = Page(1000.0, 1400.0, mutableListOf<CanvasItem>(word, beside))
    private val st = CanvasState(Document(mutableListOf(page)), FakeSurfaceFactory(), Palette.DEFAULT).apply {
        viewportW = 1000
        viewportH = 1200
        devicePxPerDp = 1.0
        relayout()
        zoom = 1.0
        scrollY = 100.0
        clampScroll()
    }
    private val ctrl = InteractionController(st, History(), FakeTextMeasurer(), requestRender = {}, onSelectionMenu = {})
    private val touch = Touches(ctrl)

    private fun line(x: Double, y: Double) = Stroke(Tool.PEN, ToolDefaults.configFor(Tool.PEN), MutableList(11) { Sample(x + 6.0 * it, y, 1.0) })

    private fun at(x: Double, y: Double): Pt = st.contentToViewport(st.fromPageSpace(0, Pt(x, y)))

    /** Round the word, a point every few px. */
    private val loop = buildList {
        for (i in 1..20) add(at(260.0 + 8.0 * i, 350.0))
        for (i in 1..10) add(at(420.0, 350.0 + 10.0 * i))
        for (i in 1..20) add(at(420.0 - 8.0 * i, 450.0))
        for (i in 1..9) add(at(260.0, 450.0 - 10.0 * i))
    }

    @Test
    fun aQuickLassoTakesWhatItWentRound() {
        ctrl.setTool(Tool.LASSO)
        touch.press(0, at(260.0, 350.0), pen = true).dragWhileBusy(loop.map { mapOf(0 to it) }).lift(0)
        assertEquals(listOf<CanvasItem>(word), ctrl.selectedItems())
    }

    @Test
    fun aLassoOverManyFramesTakesTheSame() {
        ctrl.setTool(Tool.LASSO)
        touch.press(0, at(260.0, 350.0), pen = true)
        for (p in loop) touch.drag(0 to p, steps = 1)
        touch.lift(0)
        assertEquals(listOf<CanvasItem>(word), ctrl.selectedItems())
    }

    @Test
    fun aTapWithTheLassoTakesNothing() {
        ctrl.setTool(Tool.LASSO)
        touch.press(0, at(330.0, 400.0), pen = true).drag(0 to at(331.0, 400.0), steps = 4).lift(0)
        assertEquals(emptyList<CanvasItem>(), ctrl.selectedItems())
    }

    @Test
    fun aQuickFreehandTapeKeepsItsCurve() {
        ctrl.setTool(Tool.TAPE)
        ctrl.setToolConfig(Tool.TAPE, ctrl.configFor(Tool.TAPE).copy(tapeMode = TapeMode.FREEHAND))
        val arch = (1..40).map { at(200.0 + 10.0 * it, 900.0 - 200.0 * Math.sin(Math.PI * it / 40)) }
        touch.press(0, at(200.0, 900.0), pen = true).dragWhileBusy(arch.map { mapOf(0 to it) }).lift(0)
        val tape = page.items.last() as TapeItem
        assertTrue("reaches the top of the arch, ${tape.bounds()}", tape.bounds().top < 710.0)
    }
}
