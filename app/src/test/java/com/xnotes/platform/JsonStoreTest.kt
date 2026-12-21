package com.xnotes.platform

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Settings have to come back after a power loss left their file empty or cut short. */
class JsonStoreTest {

    @get:Rule val dir = TemporaryFolder()

    private fun saved(file: File, value: Int) {
        JsonStore(file, backup = true).write(JSONObject().put("pen", value))
        val copy = File(file.parentFile, "${file.name}.bak")
        val until = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < until && !(copy.exists() && copy.readText().contains("$value"))) Thread.sleep(10)
        assertTrue(copy.exists())
    }

    @Test fun anEmptiedFileComesBackFromItsCopy() {
        val file = File(dir.root, "settings.json")
        saved(file, 41)
        saved(file, 42)
        file.writeText("")
        assertEquals(42, JsonStore(file, backup = true).read().getInt("pen"))
        file.writeText("{\"pen\":")
        assertEquals(42, JsonStore(file, backup = true).read().getInt("pen"))
    }

    @Test fun aWholeFileIsReadAsItIs() {
        val file = File(dir.root, "settings.json")
        saved(file, 1)
        file.writeText("{\"pen\":2}")
        assertEquals(2, JsonStore(file, backup = true).read().getInt("pen"))
    }
}
