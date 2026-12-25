package com.xnotes.core.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.ReadableByteChannel
import java.nio.channels.WritableByteChannel

class CopyOverTest {

    private fun file(text: String): File =
        File.createTempFile("copy", null).apply { writeText(text); deleteOnExit() }

    @Test
    fun `a whole temp replaces what the destination held`() {
        val temp = file("the note as it is now")
        val note = file("the note as it was, and longer than the new one")

        assertTrue(copyOver(temp, 8) { FileOutputStream(note) })

        assertArrayEquals(temp.readBytes(), note.readBytes())
    }

    @Test
    fun `a temp that has gone leaves the destination whole`() {
        val temp = file("the note as it is now")
        val note = file("the note as it was")
        var opened = false
        temp.delete() // what a temp dir purged under a save in flight does

        assertFalse(copyOver(temp, 8) { opened = true; FileOutputStream(note) })

        assertFalse("opening the note is what truncates it", opened)
        assertEquals("the note as it was", note.readText())
    }

    @Test
    fun `a destination that will not open is a failed copy`() {
        assertFalse(copyOver(file("the note as it is now"), 8) { null })
    }

    /** A disk that takes the bytes and answers [says] when asked to keep them; a null keeps them. */
    private class Disk(private val says: String?, private val real: FileChannel) : FileOutputStream(File("/dev/null")) {
        var asked = 0
        override fun write(b: ByteArray, off: Int, len: Int) { real.write(ByteBuffer.wrap(b, off, len)) }
        override fun getChannel(): FileChannel = object : FileChannel() {
            override fun force(metaData: Boolean) { asked++; says?.let { throw IOException(it) } }
            override fun size() = real.size()
            override fun position() = real.position()
            override fun position(p: Long) = apply { real.position(p) }
            override fun truncate(size: Long) = apply { real.truncate(size) }
            override fun read(d: ByteBuffer) = real.read(d)
            override fun read(d: ByteBuffer, p: Long) = real.read(d, p)
            override fun read(d: Array<out ByteBuffer>, o: Int, l: Int) = real.read(d, o, l)
            override fun write(s: ByteBuffer) = real.write(s)
            override fun write(s: ByteBuffer, p: Long) = real.write(s, p)
            override fun write(s: Array<out ByteBuffer>, o: Int, l: Int) = real.write(s, o, l)
            override fun transferTo(p: Long, c: Long, t: WritableByteChannel) = real.transferTo(p, c, t)
            override fun transferFrom(s: ReadableByteChannel, p: Long, c: Long) = real.transferFrom(s, p, c)
            override fun map(m: MapMode, p: Long, s: Long) = real.map(m, p, s)
            override fun lock(p: Long, s: Long, shared: Boolean) = real.lock(p, s, shared)
            override fun tryLock(p: Long, s: Long, shared: Boolean) = real.tryLock(p, s, shared)
            override fun implCloseChannel() = Unit
        }
    }

    private fun copyOnto(says: String?): Pair<Disk, Result<Boolean>> {
        val disk = Disk(says, FileOutputStream(file("")).channel)
        return disk to runCatching { copyOver(file("the note as it is now"), 8) { disk } }
    }

    @Test
    fun `a copy is done once the disk has it`() {
        val (disk, done) = copyOnto(null)
        assertEquals(1, disk.asked)
        assertTrue(done.getOrThrow())
    }

    @Test
    fun `a disk that could not keep it is a failed copy`() {
        for (why in listOf("No space left on device", "I/O error", "Disk quota exceeded")) assertTrue(why, copyOnto(why).second.isFailure)
    }

    @Test
    fun `a provider that cannot promise it still takes the copy`() {
        for (why in listOf("Invalid argument", "Function not implemented")) assertTrue(why, copyOnto(why).second.getOrThrow())
    }
}
