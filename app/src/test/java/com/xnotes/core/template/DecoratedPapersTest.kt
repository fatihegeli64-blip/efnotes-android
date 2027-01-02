package com.xnotes.core.template

import com.xnotes.core.model.Rgba
import com.xnotes.format.TemplatePackage
import com.xnotes.format.TemplateReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The papers with pictures on them: each fits every page it can be put on, and leaves most of it to write on. */
class DecoratedPapersTest {

    private val files = File("src/main/assets/templates/examples").listFiles { f -> f.name.startsWith("paper-") }!!.sortedBy { it.name }

    private fun read(f: File): Template {
        val packed = TemplatePackage.isPackage(f.inputStream().use { it.readNBytes(2) })
        return TemplateReader.read(if (packed) TemplatePackage.readJson(f) else f.readText())
    }

    private val ink = Rgba(1, 2, 3, 255)
    private val pages = listOf(210.0 to 297.0, 148.0 to 210.0, 105.0 to 148.0, 297.0 to 210.0, 216.0 to 279.0, 200.0 to 200.0, 297.0 to 420.0)

    private fun drawn(t: Template, w: Double, h: Double) = TemplateEval().evaluate(t, TemplatePage(w, h, ink = ink, accent = Rgba(200, 0, 0, 255)))

    @Test
    fun thereAreEight() {
        assertEquals(8, files.size)
        for (f in files) {
            val t = read(f)
            assertEquals("com.efnotes." + f.nameWithoutExtension, t.id)
            assertEquals(TemplateKind.PAGE, t.kind)
            assertTrue(f.name, "decorated" in t.tags && t.spacingParam != null && t.usesInk)
        }
    }

    @Test
    fun theirPicturesLieWithinThePageAndAreFewToDraw() {
        for (f in files) for ((w, h) in pages) {
            val out = drawn(read(f), w, h)
            val on = "${f.name} on $w x $h"
            assertTrue("$on: ${out.layers.size} colours, ${out.primCount} marks", out.layers.size <= 16 && out.primCount in 8..420)
            // A stem that runs off the page ends on its edge, half its width over.
            for (p in out.layers.flatMap { it.prims }) {
                val over = if (p is TPrim.Stroke) p.width / 2 + 0.01 else 0.01
                assertTrue("$on: ${p.bounds}", p.bounds.left >= -over && p.bounds.top >= -over && p.bounds.right <= w + over && p.bounds.bottom <= h + over)
            }
            // Every colour is laid opaque, so none of them needs a layer of its own as the page is drawn.
            assertTrue(on, out.layers.all { it.image != null || it.color.a == 255 })
        }
    }

    @Test
    fun theLinesKeepClearOfThePictures() {
        for (f in files) for ((w, h) in pages) {
            val lines = drawn(read(f), w, h).layers.filter { it.image == null && it.color == ink }.flatMap { it.prims }
            val on = "${f.name} on $w x $h"
            assertTrue("$on: ${lines.size} lines", lines.size >= 6)
            for (l in lines) assertTrue(on, l.bounds.h < 0.5 && l.bounds.w > w / 3)
            val top = lines.minOf { it.bounds.top }
            val bottom = lines.maxOf { it.bounds.bottom }
            assertTrue("$on: lines over ${(bottom - top) / h} of it", (bottom - top) / h > 0.4)
        }
    }
}
