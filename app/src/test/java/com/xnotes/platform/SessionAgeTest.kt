package com.xnotes.platform

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionAgeTest {
    private fun session(taken: Long, awaits: Long = 0L) = JSONObject().also { SessionAge.write(it, taken, awaits) }

    @Test fun aSessionBesideASaveThatNeverLandedIsNeeded() {
        assertTrue(SessionAge.saveMissing(session(11L, awaits = 10L), null))
        assertTrue(SessionAge.saveMissing(session(11L, awaits = 10L), 4L))
        assertFalse(SessionAge.saveMissing(session(11L, awaits = 10L), 10L))
        assertFalse("no save was under way", SessionAge.saveMissing(session(11L), null))
    }

    @Test fun aSessionIsOutdatedOnceASaveWithAllItHoldsLanded() {
        assertEquals(true, SessionAge.outdated(session(10L), 10L))
        assertEquals(true, SessionAge.outdated(session(10L), 30L))
        assertEquals("edits came after that save", false, SessionAge.outdated(session(10L), 9L))
        assertNull("nothing tells", SessionAge.outdated(session(10L), null))
        assertNull("a session from before this was kept", SessionAge.outdated(JSONObject(), 10L))
    }

    @Test fun aSessionOfADocumentInUseIsAsOldAsItsWriting() {
        val before = System.currentTimeMillis()
        assertTrue(session(0L).getLong("taken") >= before)
    }
}
