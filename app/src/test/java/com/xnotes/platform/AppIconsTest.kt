package com.xnotes.platform

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AppIconsTest {
    private val aliases = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        .getElementsByTagName("activity-alias").let { all -> (0 until all.length).map { all.item(it) as Element } }

    private fun name(alias: Element) = "com.xnotes" + alias.getAttribute("android:name").removePrefix("com.xnotes")

    /** An icon without its alias cannot be shown, and an alias no icon knows could be left on beside another. */
    @Test
    fun everyIconHasItsAliasAndEveryAliasAnIcon() {
        assertEquals((AppIcon.entries.map { it.alias } + AppIcons.retired.keys).sorted(), aliases.map(::name).sorted())
    }

    @Test
    fun onlyTheWhiteOneIsOnToBeginWith() {
        assertEquals(listOf(AppIcon.WHITE.alias), aliases.filter { it.getAttribute("android:enabled") != "false" }.map(::name))
    }

    /** One that stays on the launcher looks as the settings say it does. */
    @Test
    fun anIconNoLongerOfferedLooksLikeTheOneItStandsFor() {
        val pictures = aliases.associate { name(it) to it.getAttribute("android:icon").ifEmpty { "@mipmap/ic_launcher" } } // the app's own
        for ((old, icon) in AppIcons.retired) assertEquals(old, pictures[icon.alias], pictures[old])
    }
}
