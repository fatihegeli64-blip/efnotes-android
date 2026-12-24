package com.xnotes.core.model

import com.xnotes.core.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** [ImageItem.boxAt]: the size a picture's file is asked for ahead of the screen must be the one the screen then asks for. */
class ImageBoxTest {

    private fun photo(orientation: Int = 0, part: Rect? = null) =
        ImageItem(ImageData(File("p.jpg"), 4000, 3000), Rect(5.0, 5.0, 300.0, 400.0), orientation, part = part)

    @Test
    fun `a photo lying as it was taken spans its own box`() = assertEquals(600 to 800, photo().boxAt(2.0))

    @Test
    fun `one turned a quarter spans it the other way round`() {
        assertEquals(800 to 600, photo(90).boxAt(2.0))
        assertEquals(800 to 600, photo(270).boxAt(2.0))
        assertEquals(600 to 800, photo(180).boxAt(2.0))
    }

    @Test
    fun `a cut one is read as large as its part needs`() =
        assertEquals(1200 to 1600, photo(part = Rect(0.25, 0.25, 0.5, 0.5)).boxAt(2.0))

    @Test
    fun `nothing is asked for at no size`() = assertEquals(1 to 1, photo().boxAt(0.0001))
}
