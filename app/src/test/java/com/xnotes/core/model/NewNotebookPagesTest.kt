package com.xnotes.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Efnotes: how many pages a new notebook starts with, from the number typed for it. */
class NewNotebookPagesTest {

    @Test
    fun `a number in reach is taken as typed`() {
        assertEquals(1, Document.newPages("1"))
        assertEquals(48, Document.newPages("48"))
        assertEquals(48, Document.newPages(" 048 "))
        assertEquals(Document.MAX_NEW_PAGES, Document.newPages(Document.MAX_NEW_PAGES.toString()))
    }

    @Test
    fun `a number out of reach is held to the nearest end`() {
        assertEquals(1, Document.newPages("0"))
        assertEquals(1, Document.newPages("-3"))
        assertEquals(Document.MAX_NEW_PAGES, Document.newPages("9999"))
        assertEquals(Document.MAX_NEW_PAGES, Document.newPages("99999999999"))
    }

    @Test
    fun `nothing typed is the usual number`() {
        assertEquals(50, Document.newPages(""))
        assertEquals(50, Document.newPages("  "))
        assertEquals(50, Document.newPages("kırk"))
    }

    @Test
    fun `a note made without asking still has one page`() {
        assertEquals(1, Document.blankPixels(width = 800.0, height = 1100.0).pages.size)
    }

    @Test
    fun `the notebook holds that many pages of the size chosen`() {
        val doc = Document.blankPixels(Document.newPages("120"), 800.0, 1100.0)
        assertEquals(120, doc.pages.size)
        assertEquals(setOf(800.0 to 1100.0), doc.pages.map { it.width to it.height }.toSet())
    }
}
