package com.xnotes.core.util

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LastPicturesTest {
    @get:Rule val folder = TemporaryFolder()
    private fun LastPictures.text(key: String) = load(key) { it.readText() }

    @Test fun theLastPictureOutlivesTheThumbnailCacheChangingTheme() {
        val thumbs = ThumbnailCacheFiles(folder.newFolder("thumbs"), 4)
        val last = LastPictures(folder.newFolder("covers"))
        val light = thumbs.useTheme("light")
        thumbs.store("note", light) { it.writeText("cover") }
        last.store("note") { it.writeText("cover") }
        val dark = thumbs.useTheme("dark")
        assertNull(thumbs.load("note", dark) { it.readText() })
        assertEquals("cover", last.text("note"))
    }

    @Test fun aNewDrawingReplacesTheLastPicture() {
        val last = LastPictures(folder.root)
        assertFalse(last.has("note"))
        last.store("note") { it.writeText("old") }
        last.store("note") { it.writeText("new") }
        assertTrue(last.has("note"))
        assertEquals("new", last.text("note"))
    }

    @Test fun aRenamedDocumentKeepsItsPictureAndLeavesNoneBehind() {
        val last = LastPictures(folder.root)
        last.store("old name") { it.writeText("cover") }
        last.move("old name", "new name")
        assertEquals("cover", last.text("new name"))
        assertNull(last.text("old name"))
        last.move("new name", "new name")
        assertEquals("cover", last.text("new name"))
    }

    @Test fun aDocumentMovedOverAnotherNeverStandsAsThatOne() {
        val last = LastPictures(folder.root)
        last.store("there") { it.writeText("someone else's cover") }
        last.move("never drawn", "there")
        assertNull(last.text("there"))
    }

    @Test fun aDeletedDocumentsPictureIsGoneAndClearingDropsTheRest() {
        val last = LastPictures(folder.root)
        last.store("a") { it.writeText("a") }
        last.store("b") { it.writeText("b") }
        last.remove("a")
        assertNull(last.text("a"))
        assertEquals("b", last.text("b"))
        last.clear()
        assertNull(last.text("b"))
        last.store("b") { it.writeText("b again") }
        assertEquals("b again", last.text("b"))
    }

    @Test fun theNextLaunchReadsWhatThisOneDrew() {
        LastPictures(folder.root).store("note") { it.writeText("cover") }
        val restarted = folder.newFolder("restarted")
        folder.root.listFiles()!!.filter { it.isFile }.forEach { it.copyTo(File(restarted, it.name)) }
        assertEquals("cover", LastPictures(restarted).text("note"))
    }

    @Test fun aFailedDrawingIsTriedAgain() = runBlocking {
        var tries = 0
        assertEquals("cover", drawnWithin(longArrayOf(1L, 1L, 1L)) { if (++tries < 3) null else "cover" })
        assertEquals(3, tries)
    }

    @Test fun aDrawingThatNeverComesIsGivenUp() = runBlocking {
        var tries = 0
        assertNull(drawnWithin<String>(longArrayOf(1L, 1L)) { tries++; null })
        assertEquals(3, tries)
    }
}
