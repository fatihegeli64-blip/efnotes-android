package com.xnotes.ui

import com.xnotes.core.model.BoxDefaults
import com.xnotes.core.model.Rgba
import com.xnotes.core.pal.FontFace
import org.junit.Assert.assertEquals
import org.junit.Test

class TextDraftTest {
    /** The menu once had a size: one kept from then is let go, and the hand and the ink stay. */
    @Test fun wordsComeAtTheMenusOwnSizeWhateverWasKept() {
        val pink = Rgba(233, 30, 99, 255)
        val draft = TextDraft.of(BoxDefaults(FontFace("Caveat"), 63.0, pink))
        assertEquals(BoxDefaults(FontFace("Caveat"), 28.0, pink), draft.look)
        assertEquals(28.0, TextDraft.of(null).look.sizePt, 0.0)
    }
}
