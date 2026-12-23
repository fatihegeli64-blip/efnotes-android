package com.xnotes.core.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import kotlin.random.Random

class SaveJournalTest {
    @get:Rule val dir = TemporaryFolder()

    private lateinit var note: File
    private lateinit var kept: File
    private val old = Random(1).nextBytes(150_000)
    private val new = Random(2).nextBytes(180_000)

    @Before fun aNoteThatWasSavedBefore() {
        note = File(dir.root, "note").apply { writeBytes(old) }
        kept = File(dir.root, "journal")
    }

    private fun temp(bytes: ByteArray): File = File.createTempFile("save", ".tmp", dir.root).apply { writeBytes(bytes) }

    private class AppEnds : Error()

    /** A save of [bytes] from [at] on that the app does not live to see the end of: only [reached] of them go in. */
    private fun cutSave(bytes: ByteArray, reached: Int, at: Long = 0L, empties: Boolean = at == 0L, asOf: Long = 5L) {
        try {
            SaveJournal(kept).put("content://note", temp(bytes), asOf, at, note.length()) {
                RandomAccessFile(note, "rw").use { f ->
                    if (empties) f.setLength(0L)
                    f.seek(at)
                    f.write(bytes, 0, reached)
                }
                throw AppEnds()
            }
        } catch (_: AppEnds) {
        }
    }

    /** The next launch, a journal of its own; whether it says the save is in the file now. */
    private fun nextLaunch(): List<Boolean> {
        val journal = SaveJournal(kept)
        return journal.cuts().map { cut -> RandomAccessFile(note, "rw").use { journal.finish(cut, it.channel, it.channel) } }
    }

    @Test fun aSaveThatLandsLeavesNothingBehindAndSaysSo() {
        val journal = SaveJournal(kept)
        val bytes = temp(new)
        assertTrue(journal.put("content://note", bytes, 7L) { it.copyTo(note, overwrite = true); true })
        assertArrayEquals(new, note.readBytes())
        assertTrue("the bytes are handed back", bytes.exists())
        assertTrue(SaveJournal(kept).cuts().isEmpty())
        assertEquals(7L, SaveJournal(kept).landed("content://note"))
        assertNull(SaveJournal(kept).landed("content://another"))
        SaveJournal(kept).forgetLanded()
        assertNull(SaveJournal(kept).landed("content://note"))
    }

    @Test fun aFileLeftEmptyIsFilledAtTheNextLaunch() {
        cutSave(new, reached = 0)
        assertEquals(0L, note.length())
        assertEquals(listOf(true), nextLaunch())
        assertArrayEquals(new, note.readBytes())
        assertEquals(5L, SaveJournal(kept).landed("content://note"))
        assertTrue("once only", nextLaunch().isEmpty())
    }

    @Test fun aFileLeftHalfFullIsFilled() {
        cutSave(new, reached = 100_000)
        assertEquals(listOf(true), nextLaunch())
        assertArrayEquals(new, note.readBytes())
    }

    @Test fun aFileThatGotAllOfItIsLeftAlone() {
        cutSave(new, reached = new.size)
        val at = note.lastModified()
        assertEquals(listOf(true), nextLaunch())
        assertArrayEquals(new, note.readBytes())
        assertEquals(at, note.lastModified())
    }

    @Test fun aFileTheSaveNeverReachedStays() {
        cutSave(new, reached = 0, empties = false)
        assertEquals(listOf(false), nextLaunch())
        assertArrayEquals(old, note.readBytes())
        assertNull(SaveJournal(kept).landed("content://note"))
    }

    @Test fun aFileWrittenBySomethingElseSinceStays() {
        cutSave(new, reached = 100_000)
        val theirs = Random(3).nextBytes(90_000)
        note.writeBytes(theirs)
        assertEquals(listOf(false), nextLaunch())
        assertArrayEquals(theirs, note.readBytes())
    }

    @Test fun anEndWrittenOverHalfWayIsWrittenWhole() {
        // Both ends begin alike, as two manifests do.
        val head = old.copyOf(100_000)
        for (length in intArrayOf(20_000, 50_000, 70_000)) for (reached in intArrayOf(0, 10, 15_000, length)) {
            note.writeBytes(old)
            val end = old.copyOfRange(100_000, 100_040) + Random(length).nextBytes(length - 40)
            cutSave(end, reached, at = 100_000L)
            assertEquals("$length $reached", listOf(true), nextLaunch())
            assertArrayEquals("$length $reached", head + end, note.readBytes())
        }
    }

    @Test fun anEndForAFileOfAnotherLengthIsLetGo() {
        cutSave(new.copyOf(20_000), reached = 5_000, at = 100_000L)
        val theirs = Random(4).nextBytes(130_000)
        note.writeBytes(theirs)
        assertEquals(listOf(false), nextLaunch())
        assertArrayEquals(theirs, note.readBytes())
    }

    @Test fun theLastSaveOfAFileIsTheOneFinished() {
        cutSave(old, reached = 10)
        cutSave(new, reached = 10)
        assertEquals(listOf(true), nextLaunch())
        assertArrayEquals(new, note.readBytes())
    }

    @Test fun aSaveThatFailsIsKeptAndTheNextOneTakesItsPlace() {
        val journal = SaveJournal(kept)
        assertFalse(journal.put("content://note", temp(old), 1L) { false })
        assertEquals(1, SaveJournal(kept).cuts().size)
        assertTrue(journal.put("content://note", temp(new), 2L) { it.copyTo(note, overwrite = true); true })
        assertTrue(SaveJournal(kept).cuts().isEmpty())
    }

    @Test fun aSaveUnderWayIsNotCut() {
        val journal = SaveJournal(kept)
        journal.put("content://note", temp(new), 1L) { assertTrue(journal.cuts().isEmpty()); true }
        assertArrayEquals("the bytes are not thrown away meanwhile", old, note.readBytes())
    }

    @Test fun bytesThatDoNotAddUpAreThrownAway() {
        cutSave(new, reached = 10)
        kept.listFiles()!!.first { it.name.endsWith(".bytes") }.writeBytes(ByteArray(3))
        assertTrue(SaveJournal(kept).cuts().isEmpty())
        assertEquals(0, kept.listFiles()!!.size)
    }

    @Test fun aSaveNobodyKnowsTheAgeOfTellsNothing() {
        val journal = SaveJournal(kept)
        journal.put("content://note", temp(new), 9L) { true }
        journal.put("content://note", temp(new), 0L) { true }
        assertNull(journal.landed("content://note"))
    }
}
