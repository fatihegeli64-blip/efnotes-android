package com.xnotes.ui

import com.xnotes.core.template.TemplateKind
import com.xnotes.format.TemplatePackage
import com.xnotes.format.TemplateReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CreateScreenTest {

    private val bundled = File("src/main/assets/templates").walkTopDown().filter { it.name.endsWith(".xtemplate") }
        .map { TemplateReader.read(if (TemplatePackage.isPackage(it)) TemplatePackage.readJson(it) else it.readText()) }.toList()

    private fun tiles(count: Int, on: Int? = null) = List(count) { i -> PageTile("t$i", "t$i", on = i == on, onClick = {}) { _, _ -> } }

    @Test
    fun everyBundledTemplateHasTheAppsOwnName() {
        assertTrue("found ${bundled.size}", bundled.size >= 33)
        for (t in bundled) assertEquals(t.id, t.name, knownTemplateName(t.id))
    }

    @Test
    fun everyBundledSettingHasTheAppsOwnWord() {
        val labels = bundled.flatMap { t -> t.params.map { it.label } }.distinct()
        assertTrue("found ${labels.size}", labels.size >= 32)
        assertEquals(emptyList<String?>(), labels.filter { paramWord(it) == null })
        assertNull(paramWord("My own setting"))
    }

    @Test
    fun everyBundledDescriptionHasTheAppsOwnWords() {
        for (t in bundled) assertEquals(t.id, t.description != null, knownTemplateAbout(t.id) != null)
        assertNull(knownTemplateAbout("mine"))
    }

    @Test
    fun templatesStandInTheAppsOrderAndStrangersLast() {
        val order = bundled.filter { it.kind == TemplateKind.PAGE }.sortedBy { templatePlace(it) }.map { it.name }
        assertEquals(listOf("Lines", "Dots", "Grid", "Checklist", "Cornell notes"), order.take(5))
        assertEquals(bundled.size, bundled.map { templatePlace(it) }.distinct().size)
        val stranger = TemplateReader.read("""{ "xtemplate": 1, "name": "mine", "items": [] }""")
        assertTrue(bundled.all { templatePlace(it) < templatePlace(stranger) })
        assertNull(knownTemplateName(stranger.id))
    }

    /** The colour dots dye this cover, so it has to be there and keep its colour's name. */
    @Test
    fun theClothCoverTakesAColour() {
        val cloth = bundled.first { it.id == CLOTH_COVER }
        assertEquals(TemplateKind.COVER, cloth.kind)
        assertNotNull(cloth.param("cloth")?.defaultColor)
    }

    @Test
    fun thePickedTilesRowCountsTheGroupsBeforeIt() {
        assertEquals(0, tileRowOf(5, listOf(TileGroup(null, tiles(12, on = 4)))))
        assertEquals(1, tileRowOf(5, listOf(TileGroup(null, tiles(12, on = 5)))))
        assertEquals(3, tileRowOf(5, listOf(TileGroup(null, tiles(12)), TileGroup("b", tiles(3, on = 0)))))
        assertEquals(0, tileRowOf(5, listOf(TileGroup(null, emptyList()), TileGroup("b", tiles(3, on = 2)))))
        assertNull(tileRowOf(5, listOf(TileGroup(null, tiles(12)))))
    }
}
