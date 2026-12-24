package com.xnotes.core.model

import com.xnotes.core.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI

/** A picture that is a page of its own: how it lies on the paper, and how it is told from one only locked there. */
class PicturePageTest {

    /** A4 at 150 dpi. */
    private val paper = Rect(0.0, 0.0, 1240.0, 1754.0)

    private fun photo(w: Int, h: Int, turn: Int = 0) =
        ImageItem(ImageData(File("p"), w, h), Rect(0.0, 0.0, 1.0, 1.0), orientation = turn).also { it.locked = true }

    private fun fills(p: ImageItem, on: Rect = paper) = PicturePage.fills(p.standingW, p.standingH, on)

    private fun assertRect(want: Rect, got: Rect?) {
        assertEquals(want.x, got!!.x, 1e-6)
        assertEquals(want.y, got.y, 1e-6)
        assertEquals(want.w, got.w, 1e-6)
        assertEquals(want.h, got.h, 1e-6)
    }

    @Test
    fun `a photo of nearly the page's shape fills it, others are shown whole`() {
        assertTrue("an A4 scan", fills(photo(2480, 3508)))
        assertTrue("a camera's 3 to 4", fills(photo(3024, 4032)))
        assertTrue("the same photo stored on its side", fills(photo(4032, 3024, turn = 90)))
        assertFalse("a phone's screen", fills(photo(1080, 2400)))
        assertFalse("a photo on its side", fills(photo(4032, 3024)))
    }

    @Test
    fun `filling covers the whole paper and nothing past it, the picture unstretched`() {
        val p = photo(3000, 4000)
        PicturePage.lay(p, paper, fill = true)
        assertRect(paper, p.rect)
        val part = p.part!!
        assertEquals("cut alike on both sides", part.x, 1.0 - part.right, 1e-9)
        assertEquals(1.0, part.h, 1e-9)
        assertEquals("as wide as it is high", paper.w / (3000 * part.w), paper.h / (4000 * part.h), 1e-9)
    }

    @Test
    fun `a photo stored on its side is cut in its own frame`() {
        val p = photo(4000, 3000, turn = 90)
        PicturePage.lay(p, paper, fill = true)
        assertRect(paper, p.rect)
        val part = p.part!!
        assertEquals(1.0, part.w, 1e-9)
        assertEquals(paper.w / (3000 * part.h), paper.h / (4000 * part.w), 1e-9)
    }

    @Test
    fun `whole it reaches two edges and stands in the middle`() {
        val tall = photo(1080, 2400)
        PicturePage.lay(tall, paper, fill = false)
        assertNull(tall.part)
        assertRect(Rect((1240.0 - 1754.0 * 1080 / 2400) / 2.0, 0.0, 1754.0 * 1080 / 2400, 1754.0), tall.rect)
        val wide = photo(4000, 3000)
        PicturePage.lay(wide, paper, fill = false)
        assertRect(Rect(0.0, (1754.0 - 930.0) / 2.0, 1240.0, 930.0), wide.rect)
    }

    @Test
    fun `filling and back leaves it as it was`() {
        val p = photo(1080, 2400)
        PicturePage.lay(p, paper, fill = false)
        val was = p.rect
        PicturePage.lay(p, paper, fill = true)
        assertRect(paper, p.rect)
        PicturePage.lay(p, paper, fill = false)
        assertRect(was, p.rect)
        assertNull(p.part)
    }

    @Test
    fun `it runs over the margins too`() {
        val wider = Rect(-100.0, -50.0, 1440.0, 1854.0)
        val p = photo(1440, 1854)
        PicturePage.lay(p, wider, fill = true)
        assertRect(wider, p.rect)
        assertNull("nothing to leave out", p.part)
    }

    @Test
    fun `it is told from what was only locked on the page`() {
        for (fill in listOf(true, false)) {
            val p = photo(1080, 2400)
            PicturePage.lay(p, paper, fill)
            assertSame(p, PicturePage.of(listOf(p, photo(10, 10)), paper))
            assertNull("a sticker lies under it", PicturePage.of(listOf(photo(10, 10), p), paper))
            p.locked = false
            assertNull("let go", PicturePage.of(listOf(p), paper))
            p.locked = true
            p.rect = p.rect.translate(3.0, 0.0)
            assertNull("moved", PicturePage.of(listOf(p), paper))
        }
        val turned = photo(1240, 1754)
        PicturePage.lay(turned, paper, fill = true)
        turned.angle = PI / 6
        assertNull(PicturePage.of(listOf(turned), paper))
        assertNull(PicturePage.of(listOf(photo(300, 300).also { it.rect = Rect(200.0, 200.0, 300.0, 300.0) }), paper))
        assertNull(PicturePage.of(emptyList(), paper))
    }
}
