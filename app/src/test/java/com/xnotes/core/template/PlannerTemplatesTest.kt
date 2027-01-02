package com.xnotes.core.template

import com.xnotes.core.model.Rgba
import com.xnotes.format.TemplatePackage
import com.xnotes.format.TemplateReader
import com.xnotes.platform.TemplateLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The planners among the built-in templates: each lies within every page it can be put on, and says its words in Turkish. */
class PlannerTemplatesTest {

    private val dir = File("src/main/assets/templates")
    private val planners = listOf(
        "habit-tracker", "reading-log", "year-planner", "meal-planner", "budget", "mood-tracker",
        "weekly-planner", "daily-planner", "cornell", "todo",
    )

    private fun text(name: String) = File(dir, "examples/$name.xtemplate").readText()

    private fun drawn(name: String, w: Double, h: Double) =
        TemplateEval().evaluate(TemplateReader.read(text(name)), TemplatePage(w, h, ink = Rgba(1, 2, 3, 255), accent = Rgba(200, 0, 0, 255))).layers.flatMap { it.prims }

    @Test
    fun theyLieWithinThePageWhateverItsShape() {
        val pages = listOf(210.0 to 297.0, 148.0 to 210.0, 105.0 to 148.0, 297.0 to 210.0, 210.0 to 148.0, 216.0 to 279.0, 200.0 to 200.0, 297.0 to 420.0)
        for (name in planners) for ((w, h) in pages) {
            val prims = drawn(name, w, h)
            val on = "$name on $w x $h"
            assertTrue("$on: ${prims.size} marks", prims.size in 10..2_500)
            for (p in prims) {
                val pts = when (p) {
                    is TPrim.Stroke -> p.pts
                    is TPrim.Fill -> p.pts
                    is TPrim.FillRect -> doubleArrayOf(p.rect.left, p.rect.top, p.rect.right, p.rect.bottom)
                    is TPrim.Ellipse -> doubleArrayOf(p.cx - p.rx, p.cy - p.ry, p.cx + p.rx, p.cy + p.ry)
                    else -> doubleArrayOf()
                }
                for (i in pts.indices) {
                    val end = if (i % 2 == 0) w else h
                    assertTrue("$on: ${pts[i]} of $end", pts[i] >= -0.01 && pts[i] <= end + 0.01)
                }
            }
        }
    }

    @Test
    fun theirWordsAreTurkish() {
        val english = Regex("\\b(Mon|Tues|Wednes|Thurs|Fri|Satur|Sun)day\\b|\\b(Notes|Cues|Summary|To do|Date|Month|Week|Year|Total)\\b")
        for (name in planners) for (m in Regex("\"text\"\\s*:\\s*\"([^\"]*)\"").findAll(text(name)))
            assertTrue("$name: ${m.groupValues[1]}", english.find(m.groupValues[1]) == null)
    }

    @Test
    fun aPaperKeptUnderItsEarlierKeyIsFound() {
        val files = dir.walkTopDown().filter { it.name.endsWith(".xtemplate") }.toList()
        // The covers and the paper with a sky are packages, pictures and all.
        val (packages, all) = files.partition { f -> TemplatePackage.isPackage(f.inputStream().use { it.readNBytes(2) }) }
        val ids = files.map { TemplateReader.read(if (it in packages) TemplatePackage.readJson(it) else it.readText()).id }
        assertEquals("every id is one template's", ids.size, ids.toSet().size)
        val now = all.map { TemplateLibrary.keyOf(it.readText()) }.toSet()
        assertEquals(4, TemplateLibrary.FORMER_KEYS.size)
        for ((key, id) in TemplateLibrary.FORMER_KEYS) {
            assertTrue(id, id in ids)
            assertTrue("$key is no template's any more", key !in now && key.length == 16)
        }
    }
}
