package com.xnotes.platform.sync

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class HelperFilesTest {

    private fun looks(vararg of: Pair<String, String>) = JSONObject().put("version", 1).put("looks", JSONObject(of.toMap())).toString()
    private fun read(text: String?) = JSONObject(text!!).getJSONObject("looks").let { o -> o.keys().asSequence().associateWith { o.getString(it) } }

    @Test fun foldersDressedOnTwoDevicesKeepBothDresses() {
        val merged = HelperFiles.merge("folders.json", looks("A" to "motif=dots"), looks("A" to "motif=dots", "B" to "trim=label"), looks("A" to "motif=waves"), true)
        assertEquals(mapOf("A" to "motif=waves", "B" to "trim=label"), read(merged))
    }

    @Test fun ofTwoDressesForOneFolderTheLaterStands() {
        val base = looks("A" to "motif=dots")
        val (mine, theirs) = looks("A" to "motif=stars") to looks("A" to "motif=linen")
        assertEquals("motif=stars", read(HelperFiles.merge("folders.json", base, mine, theirs, true))["A"])
        assertEquals("motif=linen", read(HelperFiles.merge("folders.json", base, mine, theirs, false))["A"])
    }
}
