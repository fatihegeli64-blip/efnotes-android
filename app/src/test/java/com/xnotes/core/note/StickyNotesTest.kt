package com.xnotes.core.note

import com.xnotes.core.blankPng
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.ImageData
import com.xnotes.core.model.ImageItem
import com.xnotes.core.stroke.Sample
import com.xnotes.core.model.Stroke
import com.xnotes.core.tools.ToolConfig
import com.xnotes.core.tools.Tool
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.util.zip.CRC32

/** Sticky notes: the look kept in the picture, and what lies on a note. */
class StickyNotesTest {

    private val png = blankPng(40, 30)

    /** [now] is [was] with a chunk more: every chunk whole, and the picture's own as they were. */
    private fun assertStaysAPicture(was: ByteArray, now: ByteArray) {
        fun chunks(b: ByteArray): List<Pair<String, List<Byte>>> {
            val d = DataInputStream(ByteArrayInputStream(b)).apply { skipBytes(8) }
            return buildList {
                do {
                    val named = ByteArray(d.readInt() + 4).also(d::readFully)
                    assertEquals(CRC32().also { it.update(named, 0, named.size) }.value.toInt(), d.readInt())
                    add(String(named, 0, 4, Charsets.US_ASCII) to named.drop(4))
                } while (last().first != "IEND")
                assertEquals("nothing after the end", 0, d.available())
            }
        }
        assertArrayEquals(was.copyOf(8), now.copyOf(8))
        val before = chunks(was)
        val after = chunks(now)
        assertEquals("IHDR", after.first().first)
        assertEquals(before.size + 1, after.size)
        assertEquals(before, after.filter { it in before })
    }

    private fun file(bytes: ByteArray) = File.createTempFile("not", ".png").apply { deleteOnExit(); writeBytes(bytes) }

    private fun note(r: Rect, look: NoteLook = NoteLook()) = ImageItem(ImageData(file(NotePng.marked(png, look)), 40, 30), r)
    private fun picture(r: Rect) = ImageItem(ImageData(file(png), 40, 30), r)
    private fun ink(x0: Double, y0: Double, x1: Double, y1: Double) = Stroke(Tool.PEN, ToolConfig(baseWidth = 2.0)).apply {
        addSample(Sample(x0, y0, 1.0, 0.0)); addSample(Sample(x1, y1, 1.0, 10.0)); finished = true
    }

    @Test
    fun everyLookReadsBackFromItsWord() {
        for (s in NoteShape.entries) for (p in NoteSheet.entries) for (c in NoteLook.COLOURS + 0x000000 + 0x00000A) {
            val look = NoteLook(s, p, c)
            assertEquals(look, NoteLook.of(look.text))
        }
        for (bad in listOf(null, "", "1", "2;classic;plain;FFFFFF", "1;kare;plain;FFFFFF", "1;classic;plain;renk")) assertNull(bad, NoteLook.of(bad))
    }

    @Test
    fun aNotesPictureSaysItIsOneAndStaysAPicture() {
        val look = NoteLook(NoteShape.CLIPPED, NoteSheet.CHECKLIST, 0xB9DBF5)
        val f = file(NotePng.marked(png, look))
        assertEquals(look, NotePng.read(f))
        assertStaysAPicture(png, f.readBytes())
        assertEquals(look, ImageData(f, 40, 30).note)
        assertNull("any other picture", NotePng.read(file(png)))
        assertNull("a photo", NotePng.read(file(ByteArray(400) { it.toByte() })))
        assertNull("a cut off file", NotePng.read(file(png.copyOf(20))))
        assertNull("a file gone", NotePng.read(File("/yok/olan.png")))
        val photo = ByteArray(400) { it.toByte() }
        assertArrayEquals(photo, NotePng.marked(photo, look))
    }

    @Test
    fun whatIsWrittenOnANoteLiesOnIt() {
        val under = ink(120.0, 120.0, 180.0, 130.0)
        val n = note(Rect(100.0, 100.0, 200.0, 200.0))
        val on = ink(120.0, 150.0, 200.0, 160.0)
        val over = ink(250.0, 200.0, 320.0, 215.0) // runs over the edge, most of it on the note
        val beside = ink(320.0, 150.0, 380.0, 160.0)
        val across = ink(20.0, 200.0, 600.0, 200.0) // a line across the whole page, only its middle on the note
        val sticker = picture(Rect(220.0, 220.0, 50.0, 50.0))
        val items: List<CanvasItem> = listOf(under, n, on, over, beside, across, sticker)
        assertEquals(listOf(on, over, sticker), StickyNotes.on(n, items))
        assertSame(n, StickyNotes.under(on, items))
        assertNull(StickyNotes.under(under, items))
        assertNull(StickyNotes.under(beside, items))
        assertTrue(StickyNotes.isNote(n) && !StickyNotes.isNote(sticker))
        assertEquals("nothing lies on an ordinary picture", emptyList<CanvasItem>(), StickyNotes.on(sticker, items).filter { it !== sticker })
    }

    @Test
    fun ofTwoNotesTheUpperOneHoldsTheInkAndNeitherTheOther() {
        val a = note(Rect(100.0, 100.0, 200.0, 200.0))
        val b = note(Rect(150.0, 150.0, 200.0, 200.0), NoteLook(NoteShape.CURL))
        val both = ink(200.0, 200.0, 240.0, 210.0)
        val first = ink(110.0, 110.0, 140.0, 120.0)
        val items = listOf(a, b, both, first)
        assertEquals(listOf<CanvasItem>(first), StickyNotes.on(a, items))
        assertEquals(listOf<CanvasItem>(both), StickyNotes.on(b, items))
        assertNull(StickyNotes.under(b, items))
    }

    @Test
    fun aTurnedNoteIsFeltAsItLies() {
        val n = note(Rect(100.0, 100.0, 200.0, 60.0)).apply { angle = Math.PI / 2 }
        val on = ink(195.0, 60.0, 205.0, 100.0)
        val off = ink(110.0, 120.0, 140.0, 130.0) // where it lay before it was turned
        assertEquals(listOf<CanvasItem>(on), StickyNotes.on(n, listOf(n, on, off)))
    }
}
