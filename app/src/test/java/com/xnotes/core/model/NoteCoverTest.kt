package com.xnotes.core.model

import com.xnotes.core.geometry.Rect
import com.xnotes.core.history.Command
import com.xnotes.core.util.PlannerMarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Month

/** A note's cover changed, put on and taken away, for a notebook and for a ready-made planner. */
class NoteCoverTest {

    private val cloth = PageStyle(template = "cloth", colors = mapOf("cloth" to Rgba(1, 2, 3)))

    private fun picture() = ImageItem(ImageData(File("p"), 10, 10), Rect(5.0, 5.0, 10.0, 10.0))

    private fun notebook(cover: Boolean, pages: Int = 3): Document {
        val d = Document(MutableList(pages) { Page(600.0, 800.0, pdfPage = null) })
        if (cover) d.pages.add(0, Page(600.0, 800.0).also { it.cover = true; it.style = PageStyle(template = "old") })
        return d
    }

    /** A year's planner as made: its cover, the year, then the months with their days, each page one of its PDF. */
    private fun planner(cover: Boolean = true): Document {
        val marks = arrayListOf(Bookmark(1, PlannerMarks.year(true)))
        var at = 2
        for (m in Month.entries) {
            marks += Bookmark(at, PlannerMarks.month(m, PlannerMarks.TURKISH))
            at += 1 + m.length(false)
        }
        val pages = MutableList(at) { Page(600.0, 800.0, pdfPage = it) }
        pages[0].cover = true
        val d = Document(pages, bookmarks = marks)
        if (!cover) d.removePage(pages[0])
        return d
    }

    private fun Document.change(to: CoverChange): Command = NoteCover.command(this, to)!!.also { it.redo() }

    @Test
    fun `another design leaves what is written on the cover, and every page, as it was`() {
        val d = notebook(cover = true)
        val cover = d.pages[0]
        cover.items += picture()
        val pages = d.pages.toList()
        val c = d.change(CoverChange.Wear(cloth))
        assertEquals(cloth, NoteCover.of(d)!!.style)
        assertEquals(1, cover.items.size)
        assertTrue(d.pages.zip(pages).all { (a, b) -> a === b })
        assertEquals(listOf(cover), c.reshaped())
        c.undo()
        assertEquals("old", cover.style.template)
    }

    @Test
    fun `a note without a cover gets one of its first page's size, its bookmarks moved along`() {
        val d = notebook(cover = false)
        d.bookmarks += Bookmark(1, "Konu")
        val c = d.change(CoverChange.Wear(cloth))
        assertEquals(4, d.pages.size)
        assertTrue(d.pages[0].cover)
        assertEquals(600.0 to 800.0, d.pages[0].width to d.pages[0].height)
        assertEquals(2, d.bookmarks.single().page)
        c.undo()
        assertEquals(3, d.pages.size)
        assertNull(NoteCover.of(d))
        assertEquals(1, d.bookmarks.single().page)
    }

    @Test
    fun `a cover taken away comes back with what was on it`() {
        val d = notebook(cover = true)
        d.pages[0].items += picture()
        val c = d.change(CoverChange.None)
        assertEquals(3, d.pages.size)
        assertNull(NoteCover.of(d))
        c.undo()
        assertEquals(1, NoteCover.of(d)!!.items.size)
    }

    @Test
    fun `nothing to change makes no step, and the only page stays`() {
        val d = notebook(cover = true)
        d.change(CoverChange.Wear(cloth))
        assertNull(NoteCover.command(d, CoverChange.Wear(cloth.copy())))
        assertNull(NoteCover.command(d, CoverChange.Own))
        assertNull(NoteCover.command(notebook(cover = false), CoverChange.None))
        assertNull(NoteCover.command(notebook(cover = true, pages = 0), CoverChange.None))
    }

    @Test
    fun `a planner wears another cover and goes back to its own`() {
        val d = planner()
        assertTrue(NoteCover.wearsOwn(d))
        assertTrue(NoteCover.hasOwn(d))
        assertNull(NoteCover.command(d, CoverChange.Own))
        val cover = d.pages[0]
        d.change(CoverChange.Wear(cloth))
        assertFalse(NoteCover.wearsOwn(d))
        assertTrue("its own is kept", NoteCover.hasOwn(d))
        assertNull(cover.pdfPage)
        val back = d.change(CoverChange.Own)
        assertSame(cover, NoteCover.of(d))
        assertTrue(NoteCover.wearsOwn(d))
        assertEquals(PageStyle(), cover.style)
        back.undo()
        assertEquals(cloth, cover.style)
    }

    @Test
    fun `a planner left without its cover can have it back`() {
        val d = planner()
        val first = d.bookmarks[0].page
        d.change(CoverChange.None)
        assertEquals(first - 1, d.bookmarks[0].page)
        assertTrue(NoteCover.hasOwn(d))
        d.change(CoverChange.Own)
        assertTrue(NoteCover.wearsOwn(d))
        assertEquals(0, d.pages[0].pdfPage)
        assertEquals(first, d.bookmarks[0].page)
        assertTrue("one made without", NoteCover.hasOwn(planner(cover = false)))
    }

    @Test
    fun `a PDF's first page is no cover of its own`() {
        val d = Document(MutableList(5) { Page(600.0, 800.0, pdfPage = it) })
        assertFalse(NoteCover.hasOwn(d))
        d.pages.removeAt(0)
        assertFalse(NoteCover.hasOwn(d))
        d.change(CoverChange.Wear(cloth))
        assertEquals(5, d.pages.size)
        assertEquals(1, d.pages[1].pdfPage)
    }
}
