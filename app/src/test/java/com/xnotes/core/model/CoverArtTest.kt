package com.xnotes.core.model

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverArtTest {

    private val photos = listOf(File("a.jpg"), File("b.jpg"))

    @Test
    fun everyPatternedCoverComesBackAsItWas() {
        for (m in Motif.entries) for (t in CoverTag.entries) for (l in Lettering.entries) {
            val art = CoverArt(Rgba(0xC6, 0x5C, 0x83), "Günlük", l, m, t, sticker = File("s"))
            assertEquals(art, CoverArt.read(art.write(), sticker = File("s")))
        }
    }

    @Test
    fun everyPhotoCoverComesBackAsItWas() {
        for (p in PhotoLayout.entries) {
            val art = CoverArt(Rgba(1, 2, 3), "Deniz", layout = p, photos = photos, year = if (p == PhotoLayout.STRIP) 2027 else 0)
            assertEquals(art, CoverArt.read(art.write(), photos))
        }
    }

    @Test
    fun aNameMayHoldAnyLetter() {
        for (name in listOf("", "a;b=c", "%3B 100%", "50%25;", "Şiirler; ığüşöç = İ")) {
            val art = CoverArt(Rgba(0, 0, 0), name)
            assertEquals(name, CoverArt.read(art.write())?.title)
        }
        assertEquals("iki satır", CoverArt.read(CoverArt(Rgba(0, 0, 0), "iki\nsatır").write())?.title)
    }

    @Test
    fun whatIsNoCoverIsNone() {
        assertNull(CoverArt.read(null))
        assertNull(CoverArt.read(""))
        assertNull(CoverArt.read("title=Deniz"))
        assertNull(CoverArt.read("color=mavi"))
    }

    @Test
    fun whatALaterVersionWroteIsLeftOut() {
        val read = CoverArt.read("color=102030;motif=lace;tag=star;letters=gothic;glow=3;;x")
        assertEquals(CoverArt(Rgba(0x10, 0x20, 0x30), tag = CoverTag.NONE), read)
    }

    @Test
    fun aPhotoCoverWithoutItsPhotosIsPlainCloth() {
        val art = CoverArt(Rgba(1, 2, 3), "Deniz", layout = PhotoLayout.OVAL, photos = photos)
        assertEquals(art.copy(layout = null, photos = emptyList()), CoverArt.read(art.write()))
    }
}
