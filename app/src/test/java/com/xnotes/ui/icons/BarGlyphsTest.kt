package com.xnotes.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BarGlyphsTest {
    private val paths = { v: ImageVector -> v.root.map { it as VectorPath } }

    private val onTheBar = with(XnotesIcons) {
        listOf(
            prev, sidebar, sticker, lock, unlock, stickyNote, image, pan, select, lasso, insertSpace, scissors, magicWand, tape,
            shape, ruler, text, textBox, markup, paperclip, undo, redo, search, sliders, chevronUp, chevronDown, chevronLeft, chevronRight,
        )
    }

    /** At rest a glyph is the set's own drawing in a lighter line: the same size, nothing lost, nothing filled. */
    @Test
    fun restingGlyphsKeepTheirDrawing() {
        for (icon in onTheBar) {
            val bar = BarGlyphs.rest(icon)
            assertEquals(icon.viewportWidth, bar.viewportWidth, 0f)
            assertEquals(paths(icon).map { it.pathData }, paths(bar).map { it.pathData })
            assertTrue(paths(bar).all { it.strokeLineWidth < paths(icon).first().strokeLineWidth && it.fill == null })
            assertSame("redrawn only once", bar, BarGlyphs.rest(icon))
        }
    }

    /** Chosen, a glyph with a body is filled in, and one that has none only takes a heavier line. */
    @Test
    fun chosenGlyphsAreFilledOrHeavier() {
        val filled = with(XnotesIcons) { listOf(sidebar, sticker, stickyNote, select, shape, ruler, tape) }
        for (icon in onTheBar) {
            val mark = BarGlyphs.chosen(icon)
            if (icon in filled) {
                assertTrue(paths(mark.body).all { it.fill != null })
            } else {
                assertNull(mark.cut)
                assertTrue(paths(mark.body).all { it.fill == null && it.strokeLineWidth > paths(icon).first().strokeLineWidth })
            }
        }
        // What is drawn inside a body has to show as gaps in it.
        for (icon in with(XnotesIcons) { listOf(sidebar, sticker, stickyNote, ruler, tape) }) assertNotNull(BarGlyphs.chosen(icon).cut)
    }
}
