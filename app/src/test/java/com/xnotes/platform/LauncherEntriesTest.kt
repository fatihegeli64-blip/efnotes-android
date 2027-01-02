package com.xnotes.platform

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LauncherEntriesTest {
    private val aliases = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        .getElementsByTagName("activity-alias").let { all -> (0 until all.length).map { all.item(it) as Element } }

    private fun names(of: List<Element>) = of.map { it.getAttribute("android:name") }

    /** A tablet where one of these was picked has only that one on, so an update without it would take the app off its launcher. */
    @Test
    fun everyIconEverOfferedKeepsItsEntry() {
        val picked = listOf(
            "Cream", "Rose", "Lavender", "Sea", "Forest", "Night", "Black",
            "CreamRose", "InkTile", "Graphite", "Sumi", "Pow", "Marbling", "Classic", "Lime", "Aqua", "CreamTile",
        ).map { ".Icon$it" }
        assertEquals((picked + ".MainActivity").sorted(), names(aliases).sorted())
    }

    @Test
    fun aNewInstallHasOneEntry() {
        assertEquals(listOf(".MainActivity"), names(aliases.filter { it.getAttribute("android:enabled") != "false" }))
    }

    @Test
    fun everyEntryWearsTheAppsOwnIcon() {
        assertEquals(emptyList<String>(), names(aliases.filter { it.hasAttribute("android:icon") }))
    }
}
