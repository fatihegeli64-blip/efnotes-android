package com.xnotes.platform

import com.xnotes.platform.LockStore.Answer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LockStoreTest {
    @get:Rule val dir = TemporaryFolder()
    private var clock = 1_000_000L

    private val file by lazy { java.io.File(dir.root, "locks.json") }
    private fun open() = LockStore(JsonStore(file)) { clock }
    private fun again(s: LockStore): LockStore { s.settle(); return open() }

    @Test fun onlyTheRightCodePasses() {
        val s = open()
        assertFalse(s.hasCode)
        s.setCode("0412")
        assertTrue(s.hasCode)
        assertEquals(Answer.Wrong, s.check("0413"))
        assertEquals(Answer.Right, s.check("0412"))
    }

    @Test fun theCodeAndTheLocksLastAndTheCodeIsNotWrittenDown() {
        val s = open()
        s.setCode("7391")
        s.lock("a|x/Botanik.efnotes", true)
        s.fingerprint = false
        val t = again(s)
        assertFalse("7391" in file.readText())
        assertEquals(Answer.Right, t.check("7391"))
        assertEquals(setOf("a|x/Botanik.efnotes"), t.keys)
        assertFalse(t.fingerprint)
    }

    @Test fun fiveWrongOnesMakeItWaitAndClosingTheAppDoesNotHelp() {
        var s = open()
        s.setCode("1111")
        repeat(4) { assertEquals(Answer.Wrong, s.check("2222")) }
        s = again(s)
        assertEquals(Answer.Wait(30_000), s.check("2222"))
        assertEquals(Answer.Wait(30_000), s.check("1111")) // not even the right one
        s = again(s)
        clock += 29_000
        assertEquals(Answer.Wait(1_000), s.check("1111"))
        clock += 1_000
        assertEquals(0L, s.waiting())
        assertEquals(Answer.Right, s.check("1111"))
    }

    @Test fun theRightCodeStartsTheCountAfresh() {
        val s = open()
        s.setCode("1111")
        repeat(4) { s.check("2222") }
        s.check("1111")
        repeat(4) { assertEquals(Answer.Wrong, s.check("2222")) }
    }

    @Test fun aClockSetBackDoesNotLockItForGood() {
        val s = open()
        s.setCode("1111")
        repeat(5) { s.check("2222") }
        clock -= 3_600_000
        assertEquals(30_000L, s.waiting())
        clock += 30_000
        assertEquals(0L, s.waiting())
    }

    @Test fun aNewCodeKeepsWhatIsLocked() {
        val s = open()
        s.setCode("1111")
        s.lock("k", true)
        s.setCode("2222")
        assertEquals(Answer.Wrong, s.check("1111"))
        assertEquals(Answer.Right, s.check("2222"))
        assertEquals(setOf("k"), s.keys)
    }

    @Test fun aLockFollowsItsNotebook() {
        val s = open()
        s.setCode("1111")
        s.lock("a|d/Ders/Fizik.efnotes", true)
        s.lock("a|d/Botanik.efnotes", true)
        s.rekeyTree("a|d/Ders", "a|d/Okul")
        s.rekeyTree("a|d/Botanik.efnotes", "a|d/Bitkiler.efnotes")
        assertEquals(setOf("a|d/Okul/Fizik.efnotes", "a|d/Bitkiler.efnotes"), s.keys)
        // One beside it whose name only begins alike is another file.
        s.rekeyTree("a|d/Bitki", "a|d/Su")
        assertTrue("a|d/Bitkiler.efnotes" in s.keys)
        s.copied("a|d/Okul", "a|d/Okul copy")
        assertTrue("a|d/Okul copy/Fizik.efnotes" in s.keys && "a|d/Okul/Fizik.efnotes" in s.keys)
        s.copied("a|d/Resim.efnotes", "a|d/Resim copy.efnotes")
        assertFalse("a|d/Resim copy.efnotes" in s.keys)
        s.forget("a|d/Okul")
        assertEquals(setOf("a|d/Bitkiler.efnotes", "a|d/Okul copy/Fizik.efnotes"), again(s).keys)
        s.lock("a|d/Bitkiler.efnotes", false)
        assertEquals(setOf("a|d/Okul copy/Fizik.efnotes"), s.keys)
    }

    @Test fun locksWithoutACodeAreLetGo() {
        file.writeText("""{"notes":["k"]}""")
        assertTrue(open().keys.isEmpty())
    }
}
