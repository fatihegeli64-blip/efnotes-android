package com.xnotes.core.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveLedgerTest {
    private val note = Any()
    private val other = Any()

    @Test fun theSaveAfterAPauseSettlesTheSessionOnce() {
        val ledger = SaveLedger()
        ledger.sessionWritten(note, dirty = true)
        val save = ledger.snapshot()
        assertTrue(ledger.landed(note, save))
        assertFalse(ledger.landed(note, ledger.snapshot()))
    }

    /** Its snapshot was taken before the last edits the session has: dropping the session would lose them. */
    @Test fun aSaveAlreadyOnItsWaySettlesNothing() {
        val ledger = SaveLedger()
        val early = ledger.snapshot()
        ledger.sessionWritten(note, dirty = true)
        assertFalse(ledger.landed(note, early))
        assertTrue(ledger.landed(note, ledger.snapshot()))
    }

    @Test fun anotherNotesSaveSettlesNothing() {
        val ledger = SaveLedger()
        ledger.sessionWritten(note, dirty = true)
        assertFalse(ledger.landed(other, ledger.snapshot()))
        assertTrue(ledger.landed(note, ledger.snapshot()))
    }

    @Test fun aCleanOrClearedSessionHasNothingToSettle() {
        val ledger = SaveLedger()
        ledger.sessionWritten(note, dirty = false)
        assertFalse(ledger.landed(note, ledger.snapshot()))
        ledger.sessionWritten(note, dirty = true)
        ledger.sessionCleared()
        assertFalse(ledger.landed(note, ledger.snapshot()))
    }
}
