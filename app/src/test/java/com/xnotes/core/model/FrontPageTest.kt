package com.xnotes.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FrontPageTest {

    private val ids = mapOf("lining" to FrontPages.LINING, "page" to FrontPages.PAGE, "lining2" to FrontPages.LINING, "page2" to FrontPages.PAGE, "cloth" to "x.cover", "lines" to null)
    private val idOf = { key: String -> ids[key] }
    private val dress = FrontPages.Dress(PageStyle(template = "lining"), PageStyle(template = "page"))

    private fun note(cover: Boolean, pages: Int = 3): Document {
        val doc = Document.blankPixels(pages, 1000.0, 1400.0, 150)
        if (cover) doc.pages.add(0, Page(1000.0, 1400.0, style = PageStyle(template = "cloth")).also { it.cover = true })
        return doc
    }

    @Test
    fun `what is written is read back`() {
        val all = FrontDesign.entries.map { FrontPage(it, "Ad; %Soyad=1", "2026–2027", "Gezi; notları", null, Motif.STARS, Rgba(1, 2, 3)) } + FrontPage(FrontDesign.BARE)
        for (front in all) assertEquals(front, FrontPage.read(front.write()))
        assertNull(FrontPage.read(null))
        assertNull(FrontPage.read("motif=dots"))
        assertEquals(FrontPage(FrontDesign.NIGHT, "A"), FrontPage.read("design=night;name=A;later=1"))
    }

    @Test
    fun `both pages come right behind the cover and go in one step`() {
        for (cover in listOf(true, false)) {
            val doc = note(cover)
            val before = doc.pages.toList()
            doc.bookmarks.add(Bookmark(before.lastIndex, "son"))
            val at = if (cover) 1 else 0
            val step = FrontPages.command(doc, dress, idOf)!!
            step.redo()
            assertEquals(before.size + 2, doc.pages.size)
            assertEquals("lining", doc.pages[at].style.template)
            assertEquals("page", doc.pages[at + 1].style.template)
            assertEquals(1000.0, doc.pages[at].width, 0.0)
            assertEquals(PageMargins(0.0, 0.0, 0.0, 0.0), doc.pages[at + 1].margins)
            assertEquals(before.size + 1, doc.bookmarks.single().page)
            assertEquals(at + 2, FrontPages.before(doc, idOf))
            step.undo()
            assertEquals(before, doc.pages)
            assertEquals(before.lastIndex, doc.bookmarks.single().page)
            assertEquals(at, FrontPages.before(doc, idOf))
        }
    }

    @Test
    fun `changing them keeps what is written on them`() {
        val doc = note(cover = true)
        FrontPages.command(doc, dress, idOf)!!.redo()
        val (lining, page) = doc.pages[1] to doc.pages[2]
        assertNull(FrontPages.command(doc, dress, idOf))
        val step = FrontPages.command(doc, FrontPages.Dress(PageStyle(template = "lining2"), PageStyle(template = "page2")), idOf)!!
        step.redo()
        assertEquals(6, doc.pages.size)
        assertSame(lining, doc.pages[1])
        assertSame(page, doc.pages[2])
        assertEquals("page2", page.style.template)
        step.undo()
        assertEquals("page", page.style.template)
    }

    @Test
    fun `one that was deleted comes back in its place`() {
        for (gone in listOf(1, 2)) {
            val doc = note(cover = true)
            FrontPages.command(doc, dress, idOf)!!.redo()
            doc.pages.removeAt(gone)
            FrontPages.command(doc, dress, idOf)!!.redo()
            assertEquals(listOf("cloth", "lining", "page", null), doc.pages.take(4).map { it.style.template })
        }
    }

    @Test
    fun `taking them away leaves the rest`() {
        val doc = note(cover = true)
        val before = doc.pages.toList()
        assertNull(FrontPages.removal(doc, idOf))
        FrontPages.command(doc, dress, idOf)!!.redo()
        val with = doc.pages.toList()
        val step = FrontPages.removal(doc, idOf)!!
        step.redo()
        assertEquals(before, doc.pages)
        step.undo()
        assertEquals(with, doc.pages)
        // A note of these two alone keeps them.
        val alone = Document.blankPixels(1, 1000.0, 1400.0, 150)
        FrontPages.command(alone, dress, idOf)!!.redo()
        alone.pages.removeAt(2)
        assertNull(FrontPages.removal(alone, idOf))
        assertNotNull(FrontPages.of(alone, idOf).page)
        assertTrue(FrontPages.before(alone, idOf) < alone.pages.size)
    }

    @Test
    fun `typed text starts behind them, and as ever without them`() {
        assertEquals(1, FrontPages.before(note(cover = true), idOf))
        assertEquals(0, FrontPages.before(note(cover = false), idOf))
        assertEquals(0, FrontPages.before(note(cover = true, pages = 1).also { it.pages.removeAt(1) }, idOf))
    }
}
