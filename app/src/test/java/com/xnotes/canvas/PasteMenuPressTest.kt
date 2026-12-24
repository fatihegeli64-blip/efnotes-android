package com.xnotes.canvas

import android.os.Handler
import com.xnotes.core.FakeSurfaceFactory
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Pt
import com.xnotes.core.history.History
import com.xnotes.core.model.Document
import com.xnotes.core.model.Page
import com.xnotes.core.tools.Tool
import com.xnotes.ui.theme.Palette
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** A press held on empty paper offers to paste; the system's clipboard is asked only then, never by a touch in passing. */
class PasteMenuPressTest {
    private val page = Page(1000.0, 1400.0, mutableListOf())
    private val st = CanvasState(Document(mutableListOf(page)), FakeSurfaceFactory(), Palette.DEFAULT).apply {
        viewportW = 1000
        viewportH = 1200
        devicePxPerDp = 1.0
        relayout()
        zoom = 1.0
        clampScroll()
    }
    private var asked = 0
    private var holds = false
    private var menus = 0
    private val ctrl = InteractionController(
        st, History(), FakeTextMeasurer(), requestRender = {}, onContextMenu = { _, _, _ -> menus++ },
    ).apply { clipboardHasImage = { asked++; holds } }
    private val touch = Touches(ctrl)
    private val later = ArrayList<Runnable>()

    @Before fun keep() { Handler.later = later }
    @After fun drop() { Handler.later = null }

    private fun held() = later.toList().also { later.clear() }.forEach { it.run() }

    @Test fun aTouchInPassingAsksNothing() {
        ctrl.setTool(Tool.PAN)
        touch.press(0, Pt(500.0, 600.0)).lift(0).wait(1_000)
        touch.press(0, Pt(500.0, 600.0)).drag(0 to Pt(500.0, 300.0)).lift(0)
        held()
        assertEquals(0, asked)
        assertEquals(0, menus)
    }

    @Test fun heldWithSomethingToPasteItOffersIt() {
        ctrl.setTool(Tool.PAN)
        holds = true
        touch.press(0, Pt(500.0, 600.0))
        held()
        assertEquals(1, menus)
        touch.lift(0)
    }

    @Test fun heldWithNothingToPasteTheLineGoesOn() {
        ctrl.setTool(Tool.PEN)
        ctrl.fingerDraws = true
        touch.press(0, Pt(300.0, 500.0))
        held()
        assertEquals("nothing to offer", 0, menus)
        touch.drag(0 to Pt(500.0, 560.0)).lift(0)
        assertEquals("the line begun by the held press", 1, page.items.size)
    }
}
