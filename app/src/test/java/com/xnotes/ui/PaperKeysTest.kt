package com.xnotes.ui

import com.xnotes.core.model.PageTemplates
import org.junit.Assert.assertEquals
import org.junit.Test

class PaperKeysTest {
    private val library = listOf("cizgili", "noktali", "kareli")

    @Test fun theNotesOwnPaperComesFirstThenPlainThenTheRest() =
        assertEquals(listOf(null, PageTemplates.NONE, "cizgili", "kareli"), paperKeys(library, "noktali"))

    @Test fun aNoteOnPlainPaperOffersItOnce() {
        val offered = listOf(null, "cizgili", "noktali", "kareli")
        assertEquals(offered, paperKeys(library, null))
        assertEquals(offered, paperKeys(library, PageTemplates.NONE))
        // A template that is nowhere to be found draws nothing either.
        assertEquals(offered, paperKeys(library, "kayip"))
    }
}
