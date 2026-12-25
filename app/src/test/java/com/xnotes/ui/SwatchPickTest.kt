package com.xnotes.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.xnotes.core.model.Rgba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SwatchPickTest {
    private val size = Size(260f, 260f)

    @Test fun theCellUnderTheFingerIsPicked() {
        assertEquals(Rgba(255, 255, 255), swatchAt(Offset(5f, 255f), size, 24f))
        assertEquals(Rgba(0, 0, 0), swatchAt(Offset(255f, 255f), size, 24f))
    }

    @Test fun aFingerJustOffTheMatrixPicksItsEdge() {
        assertEquals(swatchAt(Offset(1f, 130f), size, 24f), swatchAt(Offset(-20f, 130f), size, 24f))
        assertEquals(Rgba(0, 0, 0), swatchAt(Offset(280f, 280f), size, 24f))
    }

    @Test fun aFingerThatSlidWellOffPicksNothing() {
        assertNull(swatchAt(Offset(130f, -30f), size, 24f))
        assertNull(swatchAt(Offset(300f, 130f), size, 24f))
        assertNotNull(swatchAt(Offset(130f, -20f), size, 24f))
        assertNull(swatchAt(Offset.Zero, Size.Zero, 24f))
    }
}
