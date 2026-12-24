package com.xnotes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageLinesTest {

    @Test
    fun pagesLieTwoToALine() {
        assertEquals(listOf(PageLine(0, 1), PageLine(2, 3), PageLine(4, 4)), pageLines(5, coverAlone = false))
        assertEquals(emptyList<PageLine>(), pageLines(0, coverAlone = false))
        assertEquals(emptyList<PageLine>(), pageLines(0, coverAlone = true))
    }

    @Test
    fun aCoverStandsAlone() {
        assertEquals(listOf(PageLine(0, 0, alone = true), PageLine(1, 2), PageLine(3, 4)), pageLines(5, coverAlone = true))
        assertEquals(listOf(PageLine(0, 0, alone = true)), pageLines(1, coverAlone = true))
        // The last page with none beside it keeps its side.
        val last = pageLines(4, coverAlone = true).last()
        assertEquals(PageLine(3, 3), last)
        assertFalse(last.alone)
    }

    @Test
    fun everyPageIsFoundOnItsLine() {
        for (cover in listOf(false, true)) for (count in 1..9) {
            val lines = pageLines(count, cover)
            assertEquals((0 until count).toList(), lines.flatMap { it.pages })
            for (page in 0 until count) assertTrue("$page of $count, cover $cover", page in lines[pageLineOf(page, cover)].pages)
        }
    }

    @Test
    fun aGapIsTheNearestEdge() {
        val pair = PageLine(4, 5)
        assertEquals(listOf(4, 5, 5, 6), listOf(0.1f, 0.3f, 0.7f, 0.9f).map(pair::gapAt))
        val last = PageLine(6, 6)
        assertEquals(listOf(6, 7, 7), listOf(0.1f, 0.4f, 0.9f).map(last::gapAt))
        val cover = PageLine(0, 0, alone = true)
        assertEquals(listOf(0, 1), listOf(0.4f, 0.6f).map(cover::gapAt))
    }
}
