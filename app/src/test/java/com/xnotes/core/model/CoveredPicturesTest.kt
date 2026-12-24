package com.xnotes.core.model

import com.xnotes.core.FakeRenderer
import com.xnotes.core.geometry.Rect
import com.xnotes.core.pal.Renderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI

/** Of a pile of photos only those something shows of are painted. */
class CoveredPicturesTest {

    private val clear = HashSet<ImageData>()

    private val r = object : Renderer by FakeRenderer() {
        override fun solid(image: ImageData) = image !in clear
    }

    private fun photo(rect: Rect, angle: Double = 0.0) = ImageItem(ImageData(File("p"), 300, 400), rect, angle = angle)

    private val sheet = Rect(0.0, 0.0, 100.0, 100.0)
    private val page = Rect(-50.0, -50.0, 300.0, 300.0)

    private fun hidden(vararg items: ImageItem, region: Rect = page) = CoveredPictures.of(items.toList(), region, r).map { items.indexOf(it) }.sorted()

    @Test
    fun `under a photo as large nothing is painted`() {
        assertEquals(listOf(0, 1), hidden(photo(sheet), photo(sheet), photo(sheet)))
    }

    @Test
    fun `a photo that shows past the one over it stays`() {
        assertEquals(emptyList<Int>(), hidden(photo(sheet), photo(Rect(10.0, 0.0, 100.0, 100.0))))
    }

    @Test
    fun `where only the covered part is asked for it goes`() {
        assertEquals(listOf(0), hidden(photo(sheet), photo(Rect(10.0, 0.0, 100.0, 100.0)), region = Rect(20.0, 20.0, 30.0, 30.0)))
    }

    @Test
    fun `one that can be seen through covers nothing`() {
        val sticker = photo(sheet)
        clear.add(sticker.image)
        assertEquals(emptyList<Int>(), hidden(photo(sheet), sticker))
        // Between two photos it is covered itself, and what is under it with it.
        assertEquals(listOf(0, 1), hidden(photo(sheet), sticker, photo(sheet)))
    }

    @Test
    fun `two that only cover it together do not count`() {
        assertEquals(emptyList<Int>(), hidden(photo(sheet), photo(Rect(0.0, 0.0, 50.0, 100.0)), photo(Rect(50.0, 0.0, 50.0, 100.0))))
    }

    @Test
    fun `turned photos cover what lies in them as they are turned`() {
        assertEquals(listOf(0), hidden(photo(sheet, 0.3), photo(sheet, 0.3)))
        assertEquals("the corners show", emptyList<Int>(), hidden(photo(sheet), photo(sheet, PI / 4)))
        assertEquals(listOf(0), hidden(photo(Rect(30.0, 30.0, 40.0, 40.0)), photo(sheet, PI / 4)))
    }

    @Test
    fun `a painter that does not know paints them all`() {
        val all = listOf(photo(sheet), photo(sheet))
        assertTrue(CoveredPictures.of(all, page, FakeRenderer()).isEmpty())
    }
}
