package com.xnotes.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CreationTimeStoreTest {
    @get:Rule val dir = TemporaryFolder()

    private fun waitFor(what: String, met: () -> Boolean) {
        val until = System.nanoTime() + 5_000_000_000L
        while (!met()) {
            assertTrue(what, System.nanoTime() < until)
            Thread.sleep(20)
        }
    }

    @Test fun timesRecordedOneAfterAnotherReachTheDisk() {
        val file = File(dir.root, "created.json")
        val store = CreationTimeStore(JsonStore(file))
        for (i in 0 until 300) store.put("n$i", 1000L + i)
        // Known at once, though the file is written behind them.
        assertEquals(1299L, store.get("n299"))
        waitFor("the last of them is written") { CreationTimeStore(JsonStore(file)).get("n299") == 1299L }
        assertEquals(1000L, CreationTimeStore(JsonStore(file)).get("n0"))
    }

    @Test fun aChangeAfterAWriteIsWrittenToo() {
        val file = File(dir.root, "created.json")
        val store = CreationTimeStore(JsonStore(file))
        store.stampMissing(mapOf("a" to 5L))
        waitFor("the first is written") { CreationTimeStore(JsonStore(file)).get("a") == 5L }
        store.stampMissing(mapOf("a" to 9L, "b" to 6L))
        store.rekeyTree("a", "c")
        waitFor("the second is written") { CreationTimeStore(JsonStore(file)).get("b") == 6L }
        val read = CreationTimeStore(JsonStore(file))
        assertNull(read.get("a"))
        assertEquals(5L, read.get("c"))
        store.clear()
        waitFor("the release is written") { CreationTimeStore(JsonStore(file)).get("b") == null }
    }
}
