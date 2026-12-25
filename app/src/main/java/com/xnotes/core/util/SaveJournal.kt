package com.xnotes.core.util

import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest

/**
 * Efnotes: keeps what a save is putting into a document's file until all of it is in there.
 *
 * A file behind a storage provider can only be written in place: it is emptied and filled again, or
 * its end is written over. An app that dies in between leaves half of it, and sending it to the
 * background and off the recents list, which begins a save and ends the app, does just that. So the
 * bytes wait in [dir] first, under the name of the file they are for, and the next launch puts in what
 * was cut off, see [cuts] and [finish].
 *
 * It also tells until the next launch which saves landed, by when what they hold was taken from the
 * document ([landed]): a session written beside a save is only needed when that save is not there.
 *
 * One save is kept per file, the last to begin. What is held is on the disk before the file is touched,
 * and [write][put] is to have the file there before it says it is done, so that not even a dead battery
 * finds neither whole; see [settle].
 */
class SaveJournal(private val dir: File) {

    /** A save that did not get to its end: [bytes] belong in the file at [uri] from [at] on, and end it. */
    class Cut internal constructor(
        internal val key: String,
        val uri: String,
        val at: Long,
        internal val was: Long,
        internal val over: String?,
        internal val asOf: Long,
        val bytes: File,
    )

    private val busy = HashSet<String>()

    /**
     * Runs [write] with the bytes a save of the file at [uri] puts there, holding them here meanwhile.
     * They go in from [at] on, over a file [was] long, when they are not all of it; the document gave
     * them at [asOf], 0 when that is not known. When they are all of it, [over] is the [look] of the file
     * they replace, by which [finish] can tell it was not touched yet. [bytes] is back where it was when
     * [write] says it is done. Of a save that failed they stay here, as the file may hold a part of them.
     */
    fun put(uri: String, bytes: File, asOf: Long, at: Long = 0L, was: Long = -1L, over: String? = null, write: (File) -> Boolean): Boolean {
        val key = keyOf(uri)
        // Two saves of one file at once: the second goes out as if there were no journal.
        if (!synchronized(busy) { busy.add(key) }) return write(bytes)
        try {
            val held = hold(key, uri, bytes, asOf, at, was, over) ?: return write(bytes).also { if (it) mark(key, asOf) }
            if (!write(held)) return false
            mark(key, asOf)
            file(key, NOTE).delete()
            held.renameTo(bytes)
            return true
        } finally {
            synchronized(busy) { busy.remove(key) }
        }
    }

    private fun hold(key: String, uri: String, bytes: File, asOf: Long, at: Long, was: Long, over: String?): File? {
        dir.mkdirs()
        val held = file(key, BYTES)
        file(key, NOTE).delete() // what the last failed save left is not for these bytes
        if (!bytes.renameTo(held)) return null
        val said = JSONObject().put("uri", uri).put("at", at).put("was", was).put("asOf", asOf).put("length", held.length()).putOpt("over", over)
        val kept = runCatching {
            writeWhole(file(key, NOTE), said.toString()).also { if (it) { held.settle(); file(key, NOTE).settle() } }
        }.getOrDefault(false)
        if (kept) return held
        file(key, NOTE).delete()
        held.renameTo(bytes)
        return null
    }

    /** The saves that never got to their end and are not under way now. What cannot be read of them is thrown away. */
    fun cuts(): List<Cut> {
        val files = dir.listFiles().orEmpty()
        val out = ArrayList<Cut>()
        synchronized(busy) {
            for (key in files.map { it.name.substringBefore('.') }.distinct()) {
                if (key in busy) continue
                val note = file(key, NOTE)
                val bytes = file(key, BYTES)
                val said = if (note.exists() && System.currentTimeMillis() - note.lastModified() < KEPT_MS) runCatching { JSONObject(note.readText()) }.getOrNull() else null
                if (said != null && bytes.exists() && bytes.length() == said.optLong("length", -1L)) {
                    out += Cut(key, said.getString("uri"), said.getLong("at"), said.getLong("was"), said.optString("over").ifEmpty { null }, said.getLong("asOf"), bytes)
                } else {
                    note.delete()
                    bytes.delete()
                }
            }
        }
        return out
    }

    /**
     * Puts the rest of [cut] into its file, open for reading as [read] and for writing as [write];
     * true when all of it is in there now. Only a file holding a first part of it and nothing past
     * that is touched, or the very one the save was to replace, when the app ended while the bytes here
     * were still on their way to the disk: one that something else has written since stays.
     */
    fun finish(cut: Cut, read: FileChannel, write: FileChannel): Boolean {
        val whole = FileInputStream(cut.bytes).use { input ->
            val bytes = input.channel
            val same = if (read.size() < cut.at) -1L else commonLength(read, cut.at, bytes)
            val ends = read.size() == cut.at + same
            when {
                same < 0L -> false
                same == bytes.size() && ends -> true
                // Over the end of a file it grows with what is written, and is cut to length last.
                (ends && (cut.at == 0L || same > 0L)) || (cut.at > 0L && read.size() == cut.was) -> {
                    write.layDown(cut.at, bytes)
                    write.settle()
                    true
                }
                cut.over != null && look(read) == cut.over -> {
                    // Nothing says these were on the disk before the app ended, and the file is emptied for them now.
                    cut.bytes.settle()
                    file(cut.key, NOTE).settle()
                    write.truncate(0L)
                    write.layDown(0L, bytes)
                    write.settle()
                    true
                }
                else -> false
            }
        }
        if (whole) mark(cut.key, cut.asOf)
        file(cut.key, NOTE).delete()
        cut.bytes.delete()
        return whole
    }

    /** Says that a save of the file at [uri] landed some other way than [put]; see [landed]. */
    fun landed(uri: String, asOf: Long) = mark(keyOf(uri), asOf)

    /** When the document gave what the last save to land in the file at [uri] holds; null when none is known to have. */
    fun landed(uri: String): Long? = runCatching { file(keyOf(uri), DONE).takeIf { it.exists() }?.readText()?.toLong() }.getOrNull()

    /** Lets go of what [landed] tells, once the sessions of the last run have been gone through. */
    fun forgetLanded() {
        dir.listFiles()?.forEach { if (it.name.endsWith(DONE)) it.delete() }
    }

    private fun mark(key: String, asOf: Long) {
        if (asOf > 0L) writeWhole(file(key, DONE), asOf.toString(), settled = true) else file(key, DONE).delete()
    }

    private fun writeWhole(to: File, text: String, settled: Boolean = false): Boolean = runCatching {
        dir.mkdirs()
        val temp = File(dir, "${to.name}.tmp")
        temp.writeText(text)
        if (settled) temp.settle()
        temp.renameTo(to)
    }.getOrDefault(false)

    private fun file(key: String, kind: String) = File(dir, key + kind)

    companion object {
        private const val NOTE = ".json"
        private const val BYTES = ".bytes"
        private const val DONE = ".done"
        private const val BUFFER = 64 * 1024

        /** A file that has not been there to finish for this long is not coming back. */
        private const val KEPT_MS = 30L * 24 * 60 * 60 * 1000

        private val open = HashMap<String, SaveJournal>()

        /** The journal of the app whose own files are in [filesDir]: one for all that save. */
        fun of(filesDir: File): SaveJournal = synchronized(open) { open.getOrPut(filesDir.path) { SaveJournal(File(filesDir, "savejournal")) } }

        private fun keyOf(uri: String): String =
            MessageDigest.getInstance("SHA-1").digest(uri.toByteArray()).joinToString("") { "%02x".format(it) }

        /** What tells [file] from any other version of it: its length, and its end, where a bundle keeps the sums of all it holds. */
        fun look(file: FileChannel): String {
            val size = file.size()
            val end = ByteBuffer.allocate(minOf(size, BUFFER.toLong()).toInt())
            while (end.hasRemaining() && file.read(end, size - end.capacity() + end.position()) > 0) Unit
            end.flip()
            return "$size " + MessageDigest.getInstance("SHA-1").apply { update(end) }.digest().joinToString("") { "%02x".format(it) }
        }

        /** How many bytes of [file] from [at] on are those [bytes] begins with. */
        private fun commonLength(file: FileChannel, at: Long, bytes: FileChannel): Long {
            val a = ByteBuffer.allocate(BUFFER)
            val b = ByteBuffer.allocate(BUFFER)
            var same = 0L
            while (true) {
                a.clear()
                b.clear()
                while (a.hasRemaining() && file.read(a, at + same + a.position()) > 0) Unit
                while (b.hasRemaining() && bytes.read(b, same + b.position()) > 0) Unit
                val n = minOf(a.position(), b.position())
                for (i in 0 until n) if (a.get(i) != b.get(i)) return same + i
                same += n
                if (n < BUFFER) return same
            }
        }
    }
}

/** Writes all of [bytes] over this file from [at] on, and ends it there. */
fun FileChannel.layDown(at: Long, bytes: FileChannel) {
    val buf = ByteBuffer.allocateDirect(64 * 1024)
    var pos = 0L
    while (true) {
        buf.clear()
        if (bytes.read(buf, pos) <= 0) break
        buf.flip()
        while (buf.hasRemaining()) {
            val n = write(buf, at + pos)
            if (n <= 0) throw IOException("short write")
            pos += n
        }
    }
    truncate(at + pos)
}
