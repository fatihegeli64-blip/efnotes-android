package com.xnotes.settings

import com.xnotes.core.model.Rgba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    private val fresh = Preferences()
    private val ground = Rgba(12, 120, 90, 255)
    private val mine = fresh.copy(materialAccent = ground, materialSurface = null, deskStyle = Desk.LEATHER, inks = Inks().withOwn(2, Rgba(1, 2, 3)))

    @Test
    fun aFreshAppAndOneInThePlainLooksOwnColourAreBothPlain() {
        assertEquals(Look.PLAIN, fresh.look)
        assertNull(fresh.own)
        assertEquals(Look.PLAIN, fresh.copy(materialAccent = Look.PLAIN.accent, materialSurface = null).look)
        assertNull(fresh.copy(materialAccent = ground, materialSurface = null).look)
    }

    @Test
    fun everyLookIsTheOneWornOnceItIsPicked() {
        for (look in Look.entries) {
            val p = fresh.pick(look)
            assertEquals(look, p.look)
            assertEquals(look, Preferences.fromJson(p.toJson()).look)
            assertNull("nothing of one's own was worn", p.own)
        }
    }

    @Test
    fun aLookLeavesTheRestAsItIs() {
        val p = fresh.copy(deskDecor = DeskDecor.LEAVES, libraryGround = LibraryGround.GRID, uiFont = UiFont.BOOK, cornerStyle = CornerStyle.SOFT)
        assertEquals(p, p.pick(Look.FOREST).pick(Look.NIGHT).pick(Look.PLAIN).copy(materialAccent = p.materialAccent, materialSurface = p.materialSurface))
    }

    @Test
    fun onesOwnLookIsKeptWhileAnotherIsTried() {
        val tried = mine.pick(Look.SEA).pick(Look.NIGHT)
        assertEquals(mine.worn, tried.own)
        assertEquals(mine.worn, Preferences.fromJson(tried.toJson()).own)
        val back = tried.pickOwn()
        assertNull(back.look)
        assertEquals(mine.worn, back.worn)
        assertEquals(mine.inks, back.inks)
    }

    /** With nothing of one's own there is a plus, which starts one out as the look that is worn. */
    @Test
    fun onesOwnStartsOutAsTheLookWorn() {
        val p = fresh.pick(Look.ROSE).pickOwn()
        assertNull(p.look)
        assertEquals(Desk.LINEN, p.own?.desk)
        val changed = p.copy(deskStyle = Desk.OAK)
        assertEquals(Desk.OAK, changed.own?.desk)
        assertEquals(Look.ROSE, changed.pick(Look.ROSE).look)
        assertEquals(Desk.OAK, changed.pick(Look.ROSE).own?.desk)
    }

    @Test
    fun onlyTheNightLookIsDarkAndItsPagesStayWhite() {
        val system = fresh.copy(uiAppearance = "system")
        assertEquals("system", system.pick(Look.SEA).uiAppearance)
        val night = system.pick(Look.NIGHT)
        assertEquals("dark", night.uiAppearance)
        assertTrue(night.lightPages)
        assertEquals("oled", fresh.copy(uiAppearance = "oled").pick(Look.NIGHT).uiAppearance)
        val day = night.pick(Look.COFFEE)
        assertEquals("light", day.uiAppearance)
        assertFalse(day.lightPages)
        // Dark by hand is the app's own dark, with dark pages: not the night look.
        assertNull(night.copy(lightPages = false).look)
    }

    @Test
    fun nothingOfALookIsWrittenUntilThereIsOne() {
        val o = fresh.toJson()
        for (key in listOf("book_board", "light_pages", "own_look", "own_look_on")) assertFalse(key, o.has(key))
        assertNull(Worn.read(org.json.JSONObject("""{"desk":"oak"}""")))
    }
}
