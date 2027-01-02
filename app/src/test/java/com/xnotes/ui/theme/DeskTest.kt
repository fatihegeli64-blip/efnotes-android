package com.xnotes.ui.theme

import com.xnotes.core.model.Rgba
import com.xnotes.settings.Desk
import com.xnotes.settings.DeskDecor
import com.xnotes.settings.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskTest {
    private fun palette(mode: String, desk: Desk = Desk.PLAIN, accent: Rgba = Rgba(0xe0, 0x45, 0x7b)) =
        Palette.material(mode, MaterialColors.seeded(accent, mode != "light")).copy(deskStyle = desk)

    private fun light(c: Rgba) = 0.299 * c.r + 0.587 * c.g + 0.114 * c.b

    @Test
    fun `every desk is saved and read back`() {
        for (desk in Desk.entries) assertEquals(desk, Preferences.fromJson(Preferences(deskStyle = desk).toJson()).deskStyle)
    }

    @Test
    fun `what lies on the desk is saved and read back, and nothing lies there by default`() {
        for (decor in DeskDecor.entries) assertEquals(decor, Preferences.fromJson(Preferences(deskDecor = decor).toJson()).deskDecor)
        assertFalse(Preferences().toJson().has("desk_decor"))
        assertEquals(DeskDecor.NONE, Preferences.fromJson(Preferences().toJson().put("desk_decor", "nothing")).deskDecor)
    }

    @Test
    fun `each lot of ornaments has a desk of its own`() {
        val decors = DeskDecor.entries - DeskDecor.NONE
        assertEquals(decors.size, decors.map { it.home }.toSet().size)
    }

    @Test
    fun `the washes of an older version are the plain desk now, and its dark desk is night`() {
        fun read(id: String) = Preferences.fromJson(Preferences().toJson().put("desk_style", id)).deskStyle
        for (old in listOf("plain", "glow", "aurora", "", "nothing")) assertEquals(old, Desk.PLAIN, read(old))
        assertEquals(Desk.NIGHT, read("night"))
    }

    @Test
    fun `a picture is seen in its own light by day and dimmed in the dark`() {
        for (desk in Desk.entries.filter { it.ground != null }) {
            assertEquals(1.0, palette("light").deskLight(desk), 0.0)
            assertEquals(desk.ground, palette("light").deskGround(desk))
            for (mode in listOf("dark", "oled")) assertTrue("$desk $mode", light(palette(mode).deskGround(desk)) < 66)
        }
    }

    @Test
    fun `the theme colour tints a painted desk and leaves a pictured one alone`() {
        val rose = palette("light"); val teal = palette("light", accent = Rgba(0x2f, 0x8f, 0x9d))
        for (desk in Desk.entries) assertEquals("$desk", desk.ground != null, rose.deskGround(desk) == teal.deskGround(desk))
    }

    @Test
    fun `the shelf keeps its own wash whatever the books lie on`() {
        for (mode in listOf("light", "dark", "oled")) for (desk in Desk.entries) assertEquals(palette(mode).shelfLayers, palette(mode, desk).shelfLayers)
    }

    @Test
    fun `a picture covers any view without being stretched`() {
        for ((w, h) in listOf(1200 to 1920, 1920 to 1200, 1080 to 2400, 911 to 402, 600 to 1920, 3000 to 40)) {
            val (pw, ph) = deskPart(1200, 1920, w, h)
            assertTrue("$w x $h", pw in 1..1200 && ph in 1..1920)
            assertTrue("$w x $h", pw == 1200 || ph == 1920)
            assertEquals("$w x $h", w.toDouble() / pw, h.toDouble() / ph, 0.02 * w / pw + 1.0 * h / ph / ph)
        }
        assertEquals(1200 to 1920, deskPart(1200, 1920, 1200, 1920))
    }
}
