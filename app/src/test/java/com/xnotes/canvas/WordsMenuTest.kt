package com.xnotes.canvas

import com.xnotes.core.FakeSurfaceFactory
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Pt
import com.xnotes.core.history.History
import com.xnotes.core.model.BoxDefaults
import com.xnotes.core.model.Document
import com.xnotes.core.model.Page
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TextItem
import com.xnotes.core.pal.FontFace
import com.xnotes.core.tools.Tool
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Metin tool on the page: words already there are corrected in its menu, and nothing opens anywhere else. */
class WordsMenuTest {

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
    private val edited = ArrayList<TextItem>()
    private val ctrl = InteractionController(st, history, FakeTextMeasurer(), requestRender = {}).apply {
        onWordsEdit = { item, _ -> edited += item; true }
        setTool(Tool.TEXT)
    }
    private val touch = Touches(ctrl)
    private val look = BoxDefaults(FontFace("Caveat"), 22.0, Rgba(200, 30, 90))

    /** As the menu puts them: picked, with the tool back to the one before it. */
    private fun put(words: String = "Günaydın"): TextItem {
        ctrl.setTool(Tool.PAN)
        ctrl.placeWords(0, words, look)
        return page.items.last() as TextItem
    }

    private fun on(t: TextItem): Pt = st.contentToViewport(st.fromPageSpace(0, t.frame().center))
    private fun at(p: Pt): Pt = st.contentToViewport(st.fromPageSpace(0, p))

    @Test
    fun aTapOnTheEmptyPageDoesNothing() {
        for (pen in listOf(false, true)) touch.wait(1_000).press(0, at(Pt(310.0, 620.0)), pen = pen).lift(0)
        assertTrue(page.items.isEmpty())
        assertTrue(edited.isEmpty())
        assertFalse(history.canUndo)
        assertNull(ctrl.editingItem)
        assertEquals(Tool.TEXT, ctrl.tool)
        assertEquals(200.0, st.scrollY, 1e-9)
    }

    @Test
    fun aDragStillScrollsThePage() {
        val from = at(Pt(310.0, 720.0))
        touch.press(0, from).drag(0 to from + Pt(0.0, -150.0)).lift(0)
        assertEquals(350.0, st.scrollY, 2.0)
    }

    @Test
    fun twoFingersStillZoom() {
        val a = at(Pt(400.0, 620.0))
        touch.press(0, a).press(1, a + Pt(120.0, 0.0)).drag(0 to a - Pt(120.0, 0.0), 1 to a + Pt(240.0, 0.0)).lift(1).lift(0)
        assertTrue(st.zoom > 1.5)
    }

    @Test
    fun aTapOffPickedWordsPutsThemAway() {
        val t = put()
        ctrl.setTool(Tool.TEXT)
        touch.press(0, on(t)).drag(0 to on(t) + Pt(0.0, 70.0)).lift(0)
        assertEquals(listOf(t), ctrl.selectedItems())
        assertTrue("a drag moves them, as a sticker", edited.isEmpty())
        touch.wait(1_000).press(0, at(Pt(80.0, 300.0))).lift(0)
        assertFalse(ctrl.hasSelection)
        assertTrue(edited.isEmpty())
    }

    @Test
    fun wordsAlreadyThereAreCorrectedInTheMenu() {
        val t = put()
        val next = history.nextUndo
        ctrl.setTool(Tool.TEXT)
        touch.press(0, on(t)).lift(0)
        assertEquals("the first tap picks them up, as a sticker", listOf(t), ctrl.selectedItems())
        assertTrue(edited.isEmpty())
        touch.wait(1_000).press(0, on(t)).lift(0)
        assertSame(t, edited.single())
        assertNull("no caret on the page", ctrl.editingItem)
        assertEquals("the tool stays", Tool.TEXT, ctrl.tool)
        assertEquals(listOf(t), ctrl.selectedItems())
        assertSame("nothing moved", next, history.nextUndo)
    }

    @Test
    fun theSelectionMenusPencilOpensItToo() {
        val t = put()
        ctrl.setTool(Tool.PAN)
        ctrl.selectPlaced(0, listOf(t))
        ctrl.editSelectedText()
        assertSame(t, edited.single())
        assertEquals(Tool.PAN, ctrl.tool)
        assertNull(ctrl.editingItem)
    }

    @Test
    fun correctedWordsAreOneStepBack() {
        val t = put()
        val at = t.frame().topLeft
        assertTrue(ctrl.reword(t, 0, "Günaydın Ayşe", FontFace("Pacifico"), Rgba(20, 90, 200)))
        assertEquals("Günaydın Ayşe", t.text)
        assertEquals(FontFace("Pacifico"), t.face)
        assertEquals(Rgba(20, 90, 200), t.rgba)
        assertEquals("they stay where they are", at, t.frame().topLeft)
        assertEquals(11.0, t.pointSize, 0.0)
        assertTrue(st.document.dirty)
        history.undo()
        assertEquals("Günaydın", t.text)
        assertEquals(look.face, t.face)
        assertEquals(look.color, t.rgba)
        assertEquals(at, t.frame().topLeft)
        history.redo()
        assertEquals("Günaydın Ayşe", t.text)
        assertEquals(FontFace("Pacifico"), t.face)
        history.undo()
        history.undo()
        assertTrue(page.items.isEmpty())
    }

    @Test
    fun nothingChangedIsNoStep() {
        val t = put()
        val next = history.nextUndo
        assertFalse(ctrl.reword(t, 0, t.text, t.face, t.rgba))
        assertSame(next, history.nextUndo)
    }

    @Test
    fun grownPastTheEdgeTheyComeBackOntoThePage() {
        val t = put()
        t.translate(850.0 - t.pos.x, 0.0)
        val was = t.snapshotGeometry()
        ctrl.reword(t, 0, "uzun bir yazı ".repeat(30).trim(), t.face, t.rgba)
        assertFalse(t.autoWidth)
        assertTrue("${t.bounds()}", t.bounds().left >= 0.0 && t.bounds().right <= 1000.0 + 1e-6)
        history.undo()
        assertTrue(t.autoWidth)
        assertEquals(was, t.snapshotGeometry())
        history.redo()
        assertFalse(t.autoWidth)
        assertTrue(t.bounds().right <= 1000.0 + 1e-6)
    }

    @Test
    fun aTurnedOneKeepsItsLean() {
        val t = put()
        t.angle = 0.6
        ctrl.reword(t, 0, "Günaydın yine", t.face, t.rgba)
        assertEquals(0.6, t.angle, 0.0)
        assertNotNull(ctrl.selectedItems().singleOrNull())
    }

    @Test
    fun wordsTakenOffThePageMeanwhileAreLeftAlone() {
        val t = put()
        history.undo()
        assertFalse(ctrl.reword(t, 0, "başka", t.face, t.rgba))
        assertEquals("Günaydın", t.text)
    }
}
