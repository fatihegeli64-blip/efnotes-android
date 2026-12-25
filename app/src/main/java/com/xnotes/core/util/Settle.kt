package com.xnotes.core.util

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileChannel

/**
 * Efnotes: waits until what was written here is on the disk. Without it the bytes are only promised:
 * they survive the app, but for up to half a minute not the battery, and a file emptied to be written
 * again can come back empty.
 *
 * What keeps the file may not know how to promise that, a cloud folder's say; its bytes are as good as
 * they were then. A disk that says it could not keep them has the save fail.
 */
fun FileChannel.settle() {
    try {
        force(true)
    } catch (e: IOException) {
        val why = e.message.orEmpty()
        if (LOST.any { it in why }) throw e
    }
}

/** [settle] for all that was written to this file, by whoever wrote it. */
fun File.settle() = RandomAccessFile(this, "rw").use { it.channel.settle() }

/** What the system calls a disk that is full or failing. */
private val LOST = listOf("No space left", "I/O error", "quota")
