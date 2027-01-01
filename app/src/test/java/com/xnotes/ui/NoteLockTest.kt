package com.xnotes.ui

import com.xnotes.platform.JsonStore
import com.xnotes.platform.LockStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NoteLockTest {
    @get:Rule val dir = TemporaryFolder()

    private val lock by lazy {
        NoteLock(LockStore(JsonStore(java.io.File(dir.root, "locks.json")))).apply {
            make("1234")
            setLocked("d/Botanik.efnotes", true)
            setLocked("d/Ders/Fizik.efnotes", true)
        }
    }

    private fun NoteLock.give() = answer(asking!!, true)

    @Test fun whatIsNotLockedPassesAtOnce() {
        var done = 0
        lock.pass(listOf("d/Gezi.efnotes", "d/Resim")) { done++ }
        assertEquals(1, done)
        assertNull(lock.asking)
    }

    @Test fun aLockedOneWaitsForThePasscode() {
        var done = 0
        var closed = 0
        lock.pass(listOf("d/Botanik.efnotes"), closed = { closed++ }) { done++ }
        assertEquals(0, done)
        assertEquals("d/Botanik.efnotes", lock.asking!!.uri)
        lock.answer(lock.asking!!, false)
        assertEquals(0 to 1, done to closed)
        lock.pass(listOf("d/Botanik.efnotes")) { done++ }
        lock.give()
        assertEquals(1, done)
        // Handing it out once does not leave it open.
        assertTrue(lock.shut("d/Botanik.efnotes"))
    }

    @Test fun aFolderWithALockedOneInItWaitsToo() {
        assertTrue(lock.shut("d/Ders"))
        assertFalse(lock.isLocked("d/Ders"))
        assertFalse(lock.shut("d/De"))
        lock.pass(listOf("d/Ders", "d/Gezi.efnotes")) {}
        assertNull("no one cover to show", lock.asking!!.uri)
    }

    @Test fun oneLetInStaysOpenOnlyWhileItIsOnScreen() {
        lock.pass(listOf("d/Botanik.efnotes"), stay = true) {}
        lock.give()
        assertFalse(lock.shut("d/Botanik.efnotes"))
        assertTrue(lock.shut("d/Ders/Fizik.efnotes"))
        lock.keepOnly(listOf("d/Botanik.efnotes", "d/Gezi.efnotes"))
        assertFalse(lock.shut("d/Botanik.efnotes"))
        lock.keepOnly(listOf("d/Gezi.efnotes"))
        assertTrue(lock.shut("d/Botanik.efnotes"))
    }

    @Test fun askedForTheSameAgainTheWindowStays() {
        var done = ""
        lock.pass(listOf("d/Botanik.efnotes")) { done += "a" }
        val up = lock.asking
        lock.pass(listOf("d/Botanik.efnotes")) { done += "b" }
        assertSame(up, lock.asking)
        lock.give()
        assertEquals("b", done)
    }

    @Test fun backAfterAWhileItIsCoveredUntilThePasscode() {
        lock.pass(listOf("d/Botanik.efnotes"), stay = true) {}
        lock.give()
        var left = 0
        lock.cover(listOf("d/Gezi.efnotes"), {}) { left++ }
        assertFalse(lock.covered)
        lock.pass(listOf("d/Botanik.efnotes"), stay = true) {}
        lock.give()
        lock.cover(listOf("d/Botanik.efnotes"), {}) { left++ }
        assertTrue(lock.covered)
        lock.give()
        assertFalse(lock.covered)
        assertFalse(lock.shut("d/Botanik.efnotes"))
        lock.cover(listOf("d/Botanik.efnotes"), {}) { left++ }
        lock.answer(lock.asking!!, false)
        assertFalse(lock.covered)
        assertEquals(1, left)
        assertTrue(lock.shut("d/Botanik.efnotes"))
    }

    @Test fun theFirstLockAsksForAPasscodeToBeMade() {
        val fresh = NoteLock(LockStore(JsonStore(java.io.File(dir.root, "fresh.json"))))
        var done = 0
        fresh.withCode { done++ }
        assertEquals(NoteLock.Want.MAKE, fresh.asking!!.want)
        fresh.make("1234")
        fresh.give()
        fresh.withCode { done++ }
        assertEquals(2, done)
        assertNull(fresh.asking)
    }

    @Test fun namesAreReadOffTheKeys() {
        assertEquals("Botanik", NoteLock.nameOf("com.android.externalstorage.documents|primary:Efnotes/Ders/Botanik.xnote"))
        assertEquals("Sunum", NoteLock.nameOf("a|primary:Sunum.pdf"))
        assertTrue(NoteLock.hidden("a|primary:Efnotes/.xnotes/trash/17-ab/Botanik.xnote"))
        assertFalse(NoteLock.hidden("a|primary:Efnotes/Botanik.xnote"))
        assertNotNull(lock.keys)
    }
}
