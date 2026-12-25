package com.xnotes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The list the Licences page shows: every work named has its words in the app, and every font is named. */
class LicencesTest {

    private val assets = File("src/main/assets")
    private val rows = File(assets, "licenses/index.tsv").readLines().filter { it.isNotEmpty() }.map { it.split('\t') }

    @Test fun everyWorkNamedHasItsWords() {
        assertTrue(rows.size > 30)
        for (r in rows) {
            assertEquals(r.toString(), 3, r.size)
            assertTrue(r.toString(), r.none { it.isBlank() } && File(assets, r[2]).length() > 400)
        }
        assertEquals("a name opens one licence", rows.size, rows.map { it[0] }.toSet().size)
    }

    @Test fun everyFontIsNamed() {
        val fonts = File(assets, "fonts").listFiles { f -> f.isDirectory }!!.map { "fonts/${it.name}/LICENSE.txt" }
        assertEquals(fonts.sorted(), rows.map { it[2] }.filter { it.startsWith("fonts/") }.sorted())
    }

    @Test fun everyLicenceKeptIsShown() {
        val kept = File(assets, "licenses").listFiles()!!.map { "licenses/${it.name}" } - "licenses/index.tsv"
        assertEquals(kept.sorted(), rows.map { it[2] }.filter { it.startsWith("licenses/") }.distinct().sorted())
    }
}
