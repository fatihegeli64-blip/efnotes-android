package com.xnotes.platform

import com.xnotes.core.model.BookMake
import com.xnotes.core.model.EdgeTint
import com.xnotes.core.model.Rgba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DocMetaStoreTest {
    @get:Rule val dir = TemporaryFolder()

    @Test fun anEntryFromBeforeCoversWereNotedIsReadAgain() {
        val file = dir.newFile("meta.json").apply { writeText("""{"old":{"pages":4,"pdf":true,"modified":7},"new":{"pages":2,"pdf":false,"modified":7,"bare":true,"imported":false}}""") }
        val store = DocMetaStore(JsonStore(file))
        assertNull(store.get("old", 7))
        assertTrue(store.latest("old")!!.pdf)
        assertTrue(store.get("new", 7)!!.bare)
        assertNull(store.get("new", 8))
    }

    @Test fun aNotebookThatLostItsCoverIsTakenUp() {
        val store = DocMetaStore(JsonStore(dir.newFile("meta.json")))
        store.put("n", DocMetaStore.Meta(3, false, 9, bare = false))
        store.put("n", DocMetaStore.Meta(3, false, 9, bare = true))
        assertTrue(store.get("n", 9)!!.bare)
        assertFalse(store.get("n", 9)!!.imported)
        assertEquals(3, store.get("n", 9)!!.pages)
    }

    @Test fun whatANotebookIsMadeUpWithIsKeptForTheShelf() {
        val file = dir.newFile("made.json")
        val make = BookMake(ribbon = Rgba(63, 109, 181), edge = EdgeTint.PINK, spiral = true)
        val store = DocMetaStore(JsonStore(file))
        store.put("n", DocMetaStore.Meta(3, false, 9))
        store.put("n", DocMetaStore.Meta(3, false, 9, make = make))
        assertEquals(make, store.get("n", 9)!!.make)
    }
}
