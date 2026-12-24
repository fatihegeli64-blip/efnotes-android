package com.xnotes.canvas

import com.xnotes.core.FakeRenderer
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Flip
import com.xnotes.core.geometry.Rect
import com.xnotes.core.history.History
import com.xnotes.core.model.Document
import com.xnotes.core.model.ImageData
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Page
import com.xnotes.core.model.Rgba
import com.xnotes.core.pal.RasterSurface
import com.xnotes.core.pal.Renderer
import com.xnotes.core.pal.SurfaceFactory
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Photos laid over one another froze the app: a tap on one repainted all of them on the thread the
 * tap came in on, reading every file again for each band and layer. Now what a tap waits for never
 * reads a file: it draws what is at hand, and the band is built again off that thread.
 */
class PictureAtHandTest {

    /** What was drawn into a surface by a caller that waits for files, and by one that cannot. */
    private class Painter(private val shelf: Shelf, private val hasty: Boolean) : Renderer by FakeRenderer() {
        override var standsIn = false
        override fun drawImage(image: ImageData, dest: Rect, orientation: Int, angle: Double, flip: Flip, part: Rect?) {
            if (hasty) { shelf.hasty++; if (!shelf.atHand) standsIn = true } else shelf.read++
        }
        override fun solid(image: ImageData) = shelf.solid
    }

    private class Shelf { var atHand = true; var solid = false; var hasty = 0; var read = 0 }

    private class Surface(override val width: Int, override val height: Int, private val shelf: Shelf) : RasterSurface {
        override val devicePixelRatio = 1.0
        override fun fill(color: Rgba) {}
        override fun renderer(): Renderer = Painter(shelf, hasty = false)
        override fun hastyRenderer(): Renderer = Painter(shelf, hasty = true)
    }

    private val shelf = Shelf()
    private val queued = ArrayDeque<() -> Unit>()

    private fun photo(x: Double, y: Double) = ImageItem(ImageData(File("p$x.jpg"), 3000, 4000), Rect(x, y, 60.0, 80.0))

    private val page = Page(200.0, 200.0, mutableListOf(photo(10.0, 10.0), photo(20.0, 20.0), photo(30.0, 30.0)))

    private fun state(vw: Int = 800): CanvasState = CanvasState(
        Document(mutableListOf(page)),
        object : SurfaceFactory { override fun create(widthPx: Int, heightPx: Int, devicePixelRatio: Double) = Surface(widthPx, heightPx, shelf) },
        Palette.DEFAULT,
    ).apply {
        viewportW = vw
        viewportH = 1000
        relayout()
        runAsync = { queued.addLast(it) }
        cacheFor(page)
    }

    private fun settle() { while (queued.isNotEmpty()) queued.removeFirst()() }

    private fun band(st: CanvasState) = st.inkLayer(page)!!.bands[0]!!

    @Test
    fun `a tap never waits for the photos under it`() {
        val st = state()
        shelf.atHand = false
        shelf.read = 0
        InteractionController(st, History(), FakeTextMeasurer(), requestRender = {}).selectAll()
        st.repairRegion(page, Rect(0.0, 0.0, 200.0, 200.0))
        assertEquals("read on the thread of the tap", 0, shelf.read)
    }

    @Test
    fun `what was drawn of photos not at hand is built again off the thread of the tap`() {
        val st = state()
        shelf.atHand = false
        shelf.read = 0
        st.repairRegion(page, page.items[1].paintBounds())
        val held = band(st)
        assertTrue(shelf.hasty > 0)
        assertTrue("to be built again", held.stale)

        st.cacheForOrSchedule(page)
        assertEquals("not before the cache thread gets to it", 0, shelf.read)
        assertSame("shown until then", held, band(st))
        settle()
        assertEquals("each photo once", 3, shelf.read)
        assertFalse(band(st).stale)

        st.cacheForOrSchedule(page)
        assertTrue("and that is the end of it", queued.isEmpty())
    }

    @Test
    fun `photos at hand are drawn once and nothing is built again`() {
        val st = state()
        st.repairRegion(page, page.items[1].paintBounds())
        assertFalse(band(st).stale)
        st.cacheForOrSchedule(page)
        assertTrue(queued.isEmpty())
    }

    @Test
    fun `a photo put on the page before its size is at hand lands all the same`() {
        val st = state()
        shelf.atHand = false
        val added = photo(40.0, 40.0)
        page.items.add(added)
        st.appendToCache(page, added)
        assertTrue(band(st).stale)
        st.cacheForOrSchedule(page)
        settle()
        assertFalse(band(st).stale)
    }

    @Test
    fun `the sharp view too is rendered again, once`() {
        val st = state(vw = 100) // the page is past its cap at this width
        st.requestSharpViewport()
        settle()
        assertFalse(st.sharpViewportBlit()!!.standsIn)
        shelf.atHand = false
        st.repairRegion(page, page.items[1].paintBounds())
        assertTrue(st.sharpViewportBlit()!!.standsIn)
        st.requestSharpViewport()
        settle()
        assertFalse(st.sharpViewportBlit()!!.standsIn)
    }

    @Test
    fun `under the sharp view the page's own picture is built again off the thread of the tap`() {
        val st = state(vw = 100)
        st.requestSharpViewport()
        settle()
        val held = band(st)
        shelf.hasty = 0
        st.repairRegion(page, page.items[1].paintBounds())
        assertTrue("the sharp view is painted there and then", shelf.hasty in 1..3 * 2)
        assertSame(held, band(st))
        assertTrue(held.stale)
        assertFalse(st.sharpViewportBlit()!!.standsIn)
        st.askFor(page, Rect(0.0, 0.0, 200.0, 200.0))
        settle()
        assertFalse(band(st).stale)
    }

    @Test
    fun `an edit made while that is built is in it too`() {
        val st = state(vw = 100)
        st.requestSharpViewport()
        settle()
        st.repairRegion(page, page.items[1].paintBounds())
        st.askFor(page, Rect(0.0, 0.0, 200.0, 200.0))
        val late = page.items.removeAt(1)
        st.repairRegion(page, late.paintBounds())
        shelf.hasty = 0
        settle()
        assertTrue("the edit is painted onto the band as it lands", shelf.hasty > 0)
        assertFalse(band(st).stale)
    }

    @Test
    fun `off the sharp view it is painted at once`() {
        val st = state(vw = 100)
        st.requestSharpViewport()
        settle()
        st.scrollX += 5.0
        st.repairRegion(page, page.items[1].paintBounds())
        assertFalse(band(st).stale)
    }

    @Test
    fun `what a zoom left behind is let go of, not painted`() {
        val st = state()
        st.zoom /= 2
        st.invalidateCachesForZoom()
        st.cacheForOrSchedule(page)
        settle()
        assertEquals(2, st.layersOf(page).count { it.built() > 0 })
        st.repairRegion(page, page.items[1].paintBounds())
        assertEquals(1, st.layersOf(page).count { it.built() > 0 })
        assertFalse(band(st).stale)
    }

    @Test
    fun `it is painted while it still shows`() {
        val st = state()
        st.zoom /= 2
        st.invalidateCachesForZoom()
        st.cacheForOrSchedule(page) // the new size is only asked for
        st.repairRegion(page, page.items[1].paintBounds())
        assertEquals(1, st.layersOf(page).count { it.built() > 0 })
        settle()
        assertFalse(band(st).stale)
    }

    @Test
    fun `of photos piled up only the top one is painted, whoever paints them`() {
        page.items.clear()
        repeat(7) { page.items.add(photo(10.0, 10.0)) }
        shelf.solid = true
        shelf.read = 0
        val st = state(vw = 100)
        assertEquals("the page's own picture", 1, shelf.read)
        shelf.read = 0
        st.requestSharpViewport()
        settle()
        assertTrue("the sharp view, band by band", shelf.read in 1..st.document.pages.size * 8)
        shelf.hasty = 0
        st.repairRegion(page, page.items[0].paintBounds())
        val painted = shelf.hasty
        shelf.solid = false
        shelf.hasty = 0
        st.repairRegion(page, page.items[0].paintBounds())
        assertEquals("a tap", painted * 7, shelf.hasty)
    }

    @Test
    fun `a photo lifted off the pile covers nothing there`() {
        page.items.clear()
        repeat(2) { page.items.add(photo(10.0, 10.0)) }
        shelf.solid = true
        val st = state()
        st.isLiftedItem = { it === page.items[1] }
        shelf.hasty = 0
        st.repairRegion(page, page.items[1].paintBounds())
        assertEquals("the one under it shows now", 1, shelf.hasty)
    }
}
