package com.xnotes.format

import com.xnotes.core.FakeImageCodec
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.Bookmark
import com.xnotes.core.model.Document
import com.xnotes.core.model.ImageData
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import com.xnotes.core.stroke.Sample
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolDefaults
import com.xnotes.core.util.SaveJournal
import com.xnotes.core.util.layDown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.Random
import java.util.zip.CRC32
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Efnotes: the save that writes only the pages that changed. What it leaves has to be, to every reader, the very note a
 * whole save would have written; these hold it to that after every sort of edit, in place and whole.
 */
class NoteTailTest {

    private val codec = DocumentCodec(FakeImageCodec(), FakeTextMeasurer())
    private val dir = Files.createTempDirectory("tail").toFile().apply { deleteOnExit() }
    private val r = Random(5)

    private fun stroke(at: Double = r.nextDouble() * 900, n: Int = 24) = Stroke(
        Tool.PEN, ToolDefaults.configFor(Tool.PEN),
        List(n) { i -> Sample(at + i * 2.4, 300 + 9 * Math.sin(i * 0.7 + at), 0.5 + i * 0.01) },
    )

    private fun page(strokes: Int) = Page(1240.0, 1754.0).also { p -> repeat(strokes) { p.items.add(stroke()) } }

    private fun note(pages: Int, strokes: Int) = Document(dpi = 150).also { d -> repeat(pages) { d.pages.add(page(strokes)) } }

    private fun picture(bytes: ByteArray) = File.createTempFile("img", null, dir).apply { writeBytes(bytes) }

    private fun image(file: File) = ImageItem(ImageData(file, 8, 8), Rect(r.nextInt(500).toDouble(), 10.0, 80.0, 80.0))

    private fun manifest(file: File): String = ZipInputStream(FileInputStream(file)).use { z ->
        generateSequence { z.nextEntry }.first { it.name == "manifest.json" }
        String(z.readBytes(), Charsets.UTF_8)
    }

    private fun entries(file: File): Map<String, List<Byte>> = ZipFile(file).use { z ->
        z.entries().asSequence().associate { it.name to z.getInputStream(it).readBytes().toList() }
    }

    private fun plain(doc: Document) = File.createTempFile("plain", null, dir).also { f -> FileOutputStream(f).use { codec.write(doc, it) } }

    /** What any reader makes of [file] is what it would make of [doc] saved whole. */
    private fun assertHolds(what: String, file: File, doc: Document) {
        val whole = plain(doc)
        assertEquals(what, manifest(whole), manifest(file))
        assertEquals(what, entries(whole), entries(file))
        FileInputStream(file).use { assertEquals(what, doc.pages.size, codec.peek(it.channel)?.pages) }
        whole.delete()
    }

    private var laid: NoteTail.Laid? = null
    private var made: NoteTail.Made? = null

    private fun <T> old(file: File, use: (NoteTail.Old?) -> T): T {
        if (!file.exists()) return use(null)
        return FileInputStream(file).use { input -> use(ZipTail.read(input.channel)?.let { NoteTail.Old.of(input.channel, it, laid) }) }
    }

    /** The editor's save into the whole of a new file, copied over the old one. */
    private fun saveWhole(file: File, doc: Document) {
        val tmp = File.createTempFile("save", null, dir)
        laid = old(file) { codec.writeFile(doc, tmp, it) }
        assertNotNull(laid)
        tmp.copyTo(file, overwrite = true)
        tmp.delete()
    }

    /** What the editor's save in place would lay over [file]; null when there is nothing to go by. */
    private fun endOf(file: File, doc: Document, min: Long = 0L): Pair<NoteTail.Made, File>? {
        val assets = codec.imageAssets(doc)
        val audio = codec.audioAssets(doc)
        val expected = codec.storedEntries(doc, assets, audio)
        val ordered = FileInputStream(file).use { ZipTail.read(it.channel) }!!.entries.sortedBy { it.localOffset }
        if (ordered.size <= expected.size || expected.indices.any { ordered[it].name != expected[it].first || ordered[it].size != expected[it].second.length() }) return null
        val end = File.createTempFile("end", null, dir)
        val m = old(file) { o ->
            RandomAccessFile(end, "rw").use {
                NoteTail.write(it.channel, codec, doc, assets, audio, ordered.take(expected.size), ordered[expected.size].localOffset, o, inPlace = true, min = min)
            }
        }
        return m?.let { it to end }
    }

    private fun saveInPlace(file: File, doc: Document): Boolean {
        val (m, end) = endOf(file, doc) ?: return false
        FileInputStream(end).use { bytes -> RandomAccessFile(file, "rw").use { it.channel.layDown(m.at, bytes.channel) } }
        assertEquals(m.length, file.length())
        end.delete()
        laid = m.laid
        made = m
        return true
    }

    @Test fun sumsOfTwoStretchesMakeTheSumOfBoth() {
        repeat(200) {
            val a = ByteArray(r.nextInt(5000)).also { b -> r.nextBytes(b) }
            val b = ByteArray(if (it % 5 == 0) 0 else r.nextInt(70000)).also { x -> r.nextBytes(x) }
            fun of(vararg x: ByteArray) = CRC32().also { c -> for (y in x) c.update(y, 0, y.size) }.value
            assertEquals(of(a, b), Crc.combine(of(a), of(b), b.size.toLong()))
        }
    }

    @Test fun aNoteWrittenPageByPageIsTheNoteWrittenWhole() {
        for (doc in listOf(note(1, 0), note(1, 40), note(30, 25), Document.blank(count = 3))) {
            val file = File(dir, "a.efnotes").apply { delete() }
            laid = codec.writeFile(doc, file, null)
            assertEquals(doc.pages.size + 2, laid!!.parts.size)
            assertHolds("${doc.pages.size}", file, doc)
        }
    }

    @Test fun onlyANoteWithMuchInkIsLaidOutForTheNextSave() {
        val file = File(dir, "l.efnotes")
        val doc = note(10, 100) // 24.000 samples
        assertTrue(codec.isLight(doc))
        assertNull(codec.save(doc, file, null))
        assertHolds("light", file, doc)
        assertTrue(plain(doc).length() == file.length())

        repeat(10) { doc.pages.add(page(100)) }
        assertFalse(codec.isLight(doc))
        laid = codec.save(doc, file, null)
        assertNotNull(laid)
        assertHolds("heavy", file, doc)

        // What is known of a note is gone by however little is left in it.
        doc.pages.subList(1, 20).clear()
        assertTrue(codec.isLight(doc))
        val tmp = File.createTempFile("save", null, dir)
        assertNotNull(old(file) { codec.save(doc, tmp, it) })
        assertHolds("light again", tmp, doc)
        assertTrue(codec.isLight(Document.blank(count = 3)))
    }

    @Test fun aStrokeOnTheLastWrittenPageWritesThatPageAlone() {
        val doc = note(60, 120)
        repeat(20) { doc.pages.add(page(0)) }
        val file = File(dir, "b.efnotes")
        saveWhole(file, doc)
        val size = file.length()
        doc.pages[59].items.add(stroke())
        assertTrue(saveInPlace(file, doc))
        assertEquals("the pages ahead stay", 60, made!!.kept) // what leads the pages, and 59 of them
        assertEquals("the blank ones behind move", 20, made!!.moved)
        assertEquals("the page and the end", 2, made!!.fresh)
        assertTrue("${made!!.length - made!!.at} of $size", made!!.length - made!!.at < size / 20)
        assertHolds("stroke", file, doc)
    }

    @Test fun aNoteSavedAgainUnchangedStaysTheNoteItWas() {
        val doc = note(9, 10)
        val file = File(dir, "c.efnotes")
        saveWhole(file, doc)
        repeat(3) {
            assertTrue(saveInPlace(file, doc))
            assertEquals(1, made!!.fresh)
            assertHolds("again $it", file, doc)
        }
    }

    @Test fun afterEverySortOfEditTheFileHoldsTheNote() {
        val doc = note(12, 15)
        val file = File(dir, "d.efnotes")
        saveWhole(file, doc)
        val sticker = ByteArray(3000).also { r.nextBytes(it) }
        val other = ByteArray(2000).also { r.nextBytes(it) }
        var inPlace = 0
        repeat(260) { step ->
            repeat(1 + r.nextInt(3)) {
                val p = doc.pages[r.nextInt(doc.pages.size)]
                when (r.nextInt(12)) {
                    0, 1, 2 -> p.items.add(stroke(n = 1 + r.nextInt(60)))
                    3 -> if (p.items.isNotEmpty()) p.items.removeAt(r.nextInt(p.items.size))
                    4 -> doc.insertPage(page(r.nextInt(4)), r.nextInt(doc.pages.size + 1))
                    5 -> if (doc.pages.size > 2) doc.removePage(p)
                    6 -> doc.pages.add(r.nextInt(doc.pages.size), doc.pages.removeAt(r.nextInt(doc.pages.size)))
                    7 -> doc.bookmarks.add(Bookmark(r.nextInt(doc.pages.size), "Ay \"${r.nextInt()}\" ğüşİ", 0))
                    8 -> p.items.add(image(picture(if (r.nextBoolean()) sticker else other)))
                    9 -> p.items.filterIsInstance<Stroke>().firstOrNull()?.translate(1.25, -3.5)
                    10 -> p.items.firstOrNull()?.let { it.locked = !it.locked }
                    11 -> doc.pages[0].cover = !doc.pages[0].cover
                }
            }
            if (r.nextInt(4) != 0 && saveInPlace(file, doc)) inPlace++ else saveWhole(file, doc)
            assertHolds("step $step", file, doc)
        }
        assertTrue("$inPlace", inPlace > 80)
    }

    @Test fun thePagesOfAWholeSaveComeFromTheFileThatIsThere() {
        val doc = note(20, 30)
        val file = File(dir, "e.efnotes")
        saveWhole(file, doc)
        doc.pages[3].items.add(image(picture(ByteArray(500) { it.toByte() })))
        val assets = codec.imageAssets(doc)
        val tmp = File.createTempFile("save", null, dir)
        val m = old(file) { o ->
            assertNotNull(o)
            RandomAccessFile(tmp, "rw").use { NoteTail.write(it.channel, codec, doc, assets, emptyList(), emptyList(), 0L, o, inPlace = false) }
        }!!
        assertEquals("the page with the picture and the end", 2, m.fresh)
        assertEquals(20, m.moved)
        saveWhole(file, doc)
        assertHolds("picture", file, doc)
    }

    @Test fun aPageTheDiskSpoiltIsWrittenAnew() {
        val doc = note(10, 40)
        val file = File(dir, "f.efnotes")
        saveWhole(file, doc)
        val p = laid!!.parts[7]
        RandomAccessFile(file, "rw").use { it.seek(laid!!.dataAt + p.at + p.size / 2); it.write(byteArrayOf(1, 2, 3, 4)) }
        doc.pages[1].items.add(stroke())
        assertTrue(saveInPlace(file, doc))
        assertEquals("page 2, the spoilt one and the end", 3, made!!.fresh)
        assertHolds("healed", file, doc)
    }

    @Test fun aFileSomethingElseWroteIsNotGoneBy() {
        val doc = note(4, 5)
        val file = File(dir, "g.efnotes")
        saveWhole(file, doc)
        FileOutputStream(file).use { codec.write(note(4, 5), it) }
        old(file) { assertNull(it) }
        assertTrue(saveInPlace(file, doc))
        assertEquals(0, made!!.kept)
        assertEquals(0, made!!.moved)
        assertHolds("ours again", file, doc)
    }

    @Test fun aChangeTooNearTheFrontIsLeftToAWholeSave() {
        val doc = note(10, 60)
        val file = File(dir, "h.efnotes")
        saveWhole(file, doc)
        doc.pages[0].items.add(stroke())
        assertNull(endOf(file, doc, min = 20_000L))
        doc.pages[0].items.removeAt(60)
        doc.pages[9].items.add(stroke())
        assertNotNull(endOf(file, doc, min = 20_000L))
    }

    @Test fun aSaveInPlaceCutShortIsFinishedFromTheJournal() {
        val journalDir = File(dir, "journal")
        val doc = note(30, 60)
        val file = File(dir, "i.efnotes")
        for (part in listOf(0.0, 0.01, 0.4, 0.98)) {
            saveWhole(file, doc)
            doc.pages[14].items.add(stroke())
            val (m, end) = endOf(file, doc)!!
            assertTrue(m.kept > 10)
            val was = file.length()
            val done = SaveJournal(journalDir).put("content://i", end, 5L, at = m.at, was = was) { bytes ->
                val some = bytes.readBytes().let { it.copyOf((it.size * part).toInt()) }
                RandomAccessFile(file, "rw").use { it.seek(m.at); it.write(some); if (part > 0) it.setLength(m.at + some.size) }
                false
            }
            assertFalse(done)
            val next = SaveJournal(journalDir)
            val cut = next.cuts().single()
            FileInputStream(file).use { read -> RandomAccessFile(file, "rw").use { assertTrue(next.finish(cut, read.channel, it.channel)) } }
            assertHolds("cut at $part", file, doc)
        }
    }

    @Test fun theSamePictureAgainTakesNoMoreRoom() {
        val doc = note(6, 2)
        val sticker = ByteArray(40_000).also { r.nextBytes(it) }
        for (p in doc.pages) repeat(5) { p.items.add(image(picture(sticker))) }
        doc.pages[2].items.add(image(picture(sticker.copyOf().also { it[39_999]++ })))
        val file = File(dir, "j.efnotes")
        saveWhole(file, doc)
        assertEquals(listOf("assets/image-000.png", "assets/image-001.png"), entries(file).keys.filter { it.startsWith("assets/") }.sorted())
        val back = FileInputStream(file).use { codec.read(it, dir, dir) }
        assertEquals(31, back.pages.sumOf { p -> p.items.count { it is ImageItem } })
        for ((was, now) in doc.pages.zip(back.pages)) for ((a, b) in was.items.zip(now.items)) {
            if (a is ImageItem) assertTrue(a.image.file.readBytes().contentEquals((b as ImageItem).image.file.readBytes()))
        }
        // One more of it is no new entry, so the save is one page's.
        doc.pages[5].items.add(image(picture(sticker)))
        assertTrue(saveInPlace(file, doc))
        assertEquals(2, made!!.fresh)
        assertHolds("one more", file, doc)
    }

    @Test fun aNoteTellsWhichVersionWroteIt() {
        val doc = note(1, 1)
        val back = FileInputStream(plain(doc)).use { codec.read(it) }
        assertEquals(DocumentCodec.WRITER, back.writer)
        assertEquals(0, doc.writer)
    }
}
