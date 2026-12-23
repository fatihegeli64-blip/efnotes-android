package com.xnotes.canvas

import com.xnotes.core.FakeSurfaceFactory
import com.xnotes.core.model.Document
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import com.xnotes.core.stroke.Sample
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolDefaults
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Highlighter bitmaps are rendered off the main thread ahead of the frame that shows them, and never shown out of date. */
class HighlighterAheadTest {

    private fun highlight(y: Double): Stroke =
        Stroke(Tool.HIGHLIGHTER, ToolDefaults.configFor(Tool.HIGHLIGHTER), mutableListOf(Sample(20.0, y, 1.0), Sample(120.0, y, 1.0)))

    private val jobs = ArrayDeque<() -> Unit>()

    private fun state(vararg pages: Page): CanvasState =
        CanvasState(Document(pages.toMutableList()), FakeSurfaceFactory(), Palette.DEFAULT).apply {
            viewportW = 400
            viewportH = 600
            verticalScroll = false
            relayout()
            runAsync = { jobs.addLast(it) }
        }

    /** Frames until there is nothing left to do off the main thread. */
    private fun CanvasState.settle() {
        prefetchAndPrune()
        var n = 0
        while (jobs.isNotEmpty()) {
            jobs.removeFirst().invoke()
            prefetchAndPrune()
            assertTrue("a page at rest must come to rest", n++ < 200)
        }
    }

    private fun page(vararg y: Double) = Page(200.0, 260.0, y.map { highlight(it) }.toMutableList())

    @Test fun theNextPagesHighlightsAreReadyBeforeItIsTurnedTo() {
        val here = page(40.0)
        val next = page(60.0, 90.0)
        val st = state(here, next)
        assertFalse(st.highlightersBuilt(next))
        st.settle()
        assertTrue(st.highlightersBuilt(here))
        assertTrue(st.highlightersBuilt(next))
        val s = next.items[0] as Stroke
        val ready = st.highlighterCacheFor(s, next, wait = false)
        assertNotNull(ready)
        assertSame("the frame that shows it renders nothing", ready, st.highlighterCacheFor(s, next, wait = true))
    }

    @Test fun manyAreRenderedInTheEndHoweverManyThereAre() {
        val here = Page(200.0, 260.0, MutableList(130) { highlight(5.0 + it) })
        val st = state(here)
        st.settle()
        assertTrue(st.highlightersBuilt(here))
    }

    @Test fun anotherSizeIsShownUntilTheNewOneLands() {
        val here = page(40.0)
        val st = state(here)
        st.settle()
        val s = here.items[0] as Stroke
        val old = st.highlighterCacheFor(s, here, wait = false)!!
        st.zoom *= 0.5
        assertSame("the frame goes on with the one there is", old, st.highlighterCacheFor(s, here, wait = false))
        st.settle()
        val new = st.highlighterCacheFor(s, here, wait = false)!!
        assertNotSame(old, new)
        assertEquals(old.res * 0.5, new.res, old.res * 0.02)
    }

    @Test fun oneMovedWhileItWasRenderedIsNotShownWhereItWas() {
        val here = page(40.0)
        val st = state(here)
        val s = here.items[0] as Stroke
        st.prefetchAndPrune()
        val work = jobs.toList()
        jobs.clear()
        s.translate(0.0, 100.0)
        work.forEach { it() }
        val shown = st.highlighterCacheFor(s, here, wait = true)!!
        assertTrue("it covers the stroke where it now is", shown.cover.contains(s.bounds().center))
    }
}
