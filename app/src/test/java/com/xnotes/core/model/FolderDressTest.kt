package com.xnotes.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderDressTest {

    @Test
    fun everyDressComesBackAsItWas() {
        for (m in Motif.entries) for (t in FolderTrim.entries) {
            val d = FolderDress(m, t, if (t == FolderTrim.STICKER) "UklGRg==" else null)
            assertEquals(d, FolderDress.read(d.write()))
        }
    }

    @Test
    fun aPlainFolderHasNothingToWrite() {
        assertEquals("", FolderDress().write())
        assertTrue(FolderDress.read("").plain)
        assertTrue(FolderDress.read(null).plain)
        assertTrue(ItemLook().plain)
        assertFalse(ItemLook(Rgba(1, 2, 3)).plain)
        assertFalse(ItemLook(dress = FolderDress(Motif.DOTS)).plain)
    }

    @Test
    fun whatALaterVersionWroteIsLeftOut() {
        assertEquals(FolderDress(Motif.WAVES), FolderDress.read("motif=waves;trim=lace;glow=3;;x"))
        assertEquals(FolderDress(trim = FolderTrim.RIBBON), FolderDress.read("motif=zigzag;trim=ribbon"))
    }

    @Test
    fun aStickerThatLostItsPictureIsNone() {
        assertEquals(FolderDress(Motif.DOTS), FolderDress.read("motif=dots;trim=sticker"))
        assertEquals(FolderDress(Motif.DOTS), FolderDress.read("motif=dots;trim=sticker;sticker="))
        // A picture beside another trim is not kept.
        assertEquals("trim=label", FolderDress(trim = FolderTrim.LABEL, sticker = "AAAA").write())
    }
}
