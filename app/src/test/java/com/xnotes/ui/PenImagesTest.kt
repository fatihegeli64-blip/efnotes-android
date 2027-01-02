package com.xnotes.ui

import com.xnotes.settings.PenLook
import org.junit.Assert.assertEquals
import org.junit.Test

class PenImagesTest {

    /** A tool a look has no picture of would stand there in its first colours, among the others. */
    @Test fun everyLookHasAPictureOfItsOwnForEveryTool() {
        val seen = PenLook.entries.flatMap { look -> PEN_IMAGES.keys.map { penImage(it, look)!!.res } }
        assertEquals(PenLook.entries.size * PEN_IMAGES.size, seen.distinct().size)
    }

    @Test fun aPenStandsTheSameInEveryLook() {
        for (look in PenLook.entries) for ((tool, pen) in PEN_IMAGES) assertEquals(pen.w to pen.h, penImage(tool, look)!!.let { it.w to it.h })
    }
}
