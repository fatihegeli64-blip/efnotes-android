package com.xnotes.format

import com.xnotes.core.model.Document
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.Calendar
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry

/**
 * Efnotes: writes the end of a bundle, all that follows its stored assets, without making anew what the
 * file already has of it.
 *
 * Nearly all of that end is the manifest, and nearly all of the manifest is ink on pages nobody touched
 * since the last save. So it is deflated in parts, each page one, that lean on nothing outside
 * themselves: a part reads the same wherever in the entry it lies, and to any reader the entry is the
 * one ordinary deflated stream it always was. Of a save this keeps where the parts went and a [mark][JsonMark]
 * of what each was made from. The next one goes over the pages for their marks alone, leaves the parts
 * ahead of the first page that changed where they lie, takes later ones over as they are, and writes out
 * only what is new. A stroke in a notebook of hundreds of full pages is then a page's work, not a
 * notebook's.
 *
 * What it keeps it goes by only while the file still has the very manifest it wrote, told by its
 * directory record, and a part taken over is checked first: one that does not read back as it was
 * written is made again from the document.
 */
internal object NoteTail {

    /** One part of a manifest: its mark, where in the entry's data it lies, and what its text and its bytes add up to. */
    class Part(val a: Long, val b: Long, val at: Long, val size: Long, val text: Long, val textCrc: Long, val seal: Long)

    /** Where a save left a manifest: its directory record, where its data starts, and its parts. */
    class Laid(val record: ByteArray, val dataAt: Long, val parts: List<Part>)

    /** The bundle a save finds: [ch] to read it, the entries behind its stored assets, and what is known of its manifest. */
    class Old private constructor(internal val ch: FileChannel, internal val small: List<ZipTail.Entry>, internal val laid: Laid) {
        companion object {
            /** What can be gone by of the bundle in [ch], whose directory is [dir]; null when its manifest is not the one [laid] tells of. */
            fun of(ch: FileChannel, dir: ZipTail.Directory, laid: Laid?): Old? {
                val last = dir.entries.maxByOrNull { it.localOffset } ?: return null
                if (laid == null || !last.record.contentEquals(laid.record)) return null
                return Old(ch, dir.entries.filter { it !== last }.sortedBy { it.localOffset }, laid)
            }
        }
    }

    /** What [write] made: it goes into the file from [at] on, which is [length] long then. [raw] is the manifest's own length. */
    class Made(val at: Long, val length: Long, val laid: Laid, val raw: Long, val kept: Int, val moved: Int, val fresh: Int)

    /**
     * Writes into [out] what follows the stored assets [head] of a bundle, which end at [headEnd]: the
     * small entries and the manifest of [doc], and the directory. [old] is the bundle the last save left.
     *
     * [inPlace], [head] is of that same bundle, and [out] is given only what has to change of it, for
     * its caller to lay over the file from [Made.at] on; null, with nothing written, when that is less
     * than [min] into the file. Otherwise [out] is the new bundle itself, holding [head] so far.
     *
     * Null as well when the result would not fit a plain zip.
     */
    fun write(
        out: FileChannel,
        codec: DocumentCodec,
        doc: Document,
        assets: List<Pair<String, File>>,
        audio: List<Pair<String, File>>,
        head: List<ZipTail.Entry>,
        headEnd: Long,
        old: Old?,
        inPlace: Boolean,
        min: Long = 0L,
    ): Made? {
        val small = codec.smallEntries(doc)
        val parts = codec.manifestParts(doc, assets, audio)
        val laid = old?.laid
        val mark = JsonMark()
        fun markOf(i: Int): JsonMark = mark.start(kindOf(i, parts.size)).also { parts[i](it) }

        // The entries between can stay when they say the same, and with them the manifest's first parts.
        val between = if (inPlace) old?.small?.drop(head.size).orEmpty() else emptyList()
        var same = 0
        if (inPlace && laid != null && between.size == small.size && between.indices.all { between[it].holds(small[it]) }) {
            // The last part is always written again, being what the entry ends with.
            while (same < parts.size - 1 && same < laid.parts.size - 1 && markOf(same).let { it.a == laid.parts[same].a && it.b == laid.parts[same].b }) same++
        }
        val at = if (same > 0) laid!!.dataAt + laid.parts[same].at else headEnd
        if (inPlace && at < min) return null

        val sink = Sink(out, ahead = if (inPlace) at else 0L, pos = at)
        val records = head.mapTo(ArrayList()) { it.record }
        val now = dosTime()
        val dataAt: Long
        val record: ByteArray
        if (same > 0) {
            between.mapTo(records) { it.record }
            dataAt = laid!!.dataAt
            record = laid.record.copyOf()
        } else {
            for ((name, bytes) in small) records += sink.entry(name, bytes, now)
            record = record(MANIFEST, STREAMED, now, sink.pos)
            sink.header(MANIFEST, STREAMED, now, 0L, 0L, 0L)
            dataAt = sink.pos
        }

        val packer = Packer(sink)
        val text = BufferedWriter(OutputStreamWriter(packer, Charsets.UTF_8), 32 * 1024)
        val there = if (laid == null) emptyMap() else HashMap<Long, Part>(laid.parts.size * 2).also { m -> for (p in laid.parts) m[p.a] = p }
        val done = ArrayList<Part>(parts.size)
        for (i in 0 until same) done += laid!!.parts[i]
        var moved = 0
        try {
            for (i in same until parts.size) {
                val last = i == parts.size - 1
                if (laid != null && !last) {
                    markOf(i)
                    val part = there[mark.a]?.takeIf { it.b == mark.b && it !== laid.parts.last() }
                    val bytes = part?.let { read(old.ch, laid.dataAt + it.at, it) }
                    if (bytes != null) {
                        done += Part(part.a, part.b, sink.pos - dataAt, part.size, part.text, part.textCrc, part.seal)
                        sink.write(bytes, 0, bytes.size)
                        moved++
                        continue
                    }
                }
                val j = JsonWrite(text)
                if (i > 0) j.inArray(after = i > 1)
                val from = sink.pos
                mark.start(kindOf(i, parts.size))
                parts[i](JsonMarked(j, mark))
                text.flush()
                packer.end(last)
                done += Part(mark.a, mark.b, from - dataAt, sink.pos - from, packer.text, packer.textCrc, packer.seal)
                packer.next()
            }
        } finally {
            packer.close()
        }

        val size = sink.pos - dataAt
        var raw = 0L
        var crc = 0L
        for (p in done) {
            crc = Crc.combine(crc, p.textCrc, p.text)
            raw += p.text
        }
        if (size > MAX_U32 || raw > MAX_U32) return null
        sink.write(le(16) { putInt(DESCRIPTOR_SIG).putInt(crc.toInt()).putInt(size.toInt()).putInt(raw.toInt()) })
        ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN).putInt(16, crc.toInt()).putInt(20, size.toInt()).putInt(24, raw.toInt())
        records += record

        val directoryAt = sink.pos
        for (r in records) sink.write(r)
        val directory = sink.pos - directoryAt
        if (sink.pos + END_LEN > MAX_U32 || records.size > 0xFFFE) return null
        sink.write(
            le(END_LEN) {
                putInt(END_SIG).putInt(0).putShort(records.size.toShort()).putShort(records.size.toShort())
                putInt(directory.toInt()).putInt(directoryAt.toInt()).putShort(0)
            },
        )
        out.truncate(sink.pos - sink.ahead)
        return Made(at, sink.pos, Laid(record, dataAt, done), raw, same, moved, parts.size - same - moved)
    }

    /** What sort of part the [i]th of [count] is: a page after another begins with a comma, the first does not. */
    private fun kindOf(i: Int, count: Int): Int = when (i) {
        0 -> 0
        count - 1 -> 3
        1 -> 1
        else -> 2
    }

    /** Whether this entry holds just what [entry] is to. */
    private fun ZipTail.Entry.holds(entry: Pair<String, ByteArray>): Boolean =
        name == entry.first && size == entry.second.size.toLong() && u32(record, 16) == crcOf(entry.second)

    /** The bytes of [part], [at] in [ch], or null when they are not what was written there. */
    private fun read(ch: FileChannel, at: Long, part: Part): ByteArray? = try {
        val bytes = ByteArray(part.size.toInt())
        val buf = ByteBuffer.wrap(bytes)
        while (buf.hasRemaining() && ch.read(buf, at + buf.position()) > 0) Unit
        bytes.takeIf { !buf.hasRemaining() && crcOf(it) == part.seal }
    } catch (_: IOException) {
        null
    }

    /** Writes on from [pos] in the whole file, of which [ch] holds what follows [ahead]. */
    private class Sink(val ch: FileChannel, val ahead: Long, var pos: Long) {

        fun write(b: ByteArray, off: Int = 0, len: Int = b.size) {
            val buf = ByteBuffer.wrap(b, off, len)
            while (buf.hasRemaining()) {
                val n = ch.write(buf, pos - ahead)
                if (n <= 0) throw IOException("short write")
                pos += n
            }
        }

        fun header(name: String, flags: Int, time: Int, crc: Long, size: Long, raw: Long) {
            val bytes = name.toByteArray(Charsets.UTF_8)
            write(
                le(30 + bytes.size) {
                    putInt(LOCAL_SIG).putShort(VERSION).putShort(flags.toShort()).putShort(ZipEntry.DEFLATED.toShort()).putInt(time)
                    putInt(crc.toInt()).putInt(size.toInt()).putInt(raw.toInt()).putShort(bytes.size.toShort()).putShort(0).put(bytes)
                },
            )
        }

        /** Writes [bytes] as the entry [name], and returns its directory record. */
        fun entry(name: String, bytes: ByteArray, time: Int): ByteArray {
            val packed = java.io.ByteArrayOutputStream(bytes.size / 2 + 64)
            val deflater = Deflater(Deflater.BEST_SPEED, true)
            try {
                java.util.zip.DeflaterOutputStream(packed, deflater).use { it.write(bytes) }
            } finally {
                deflater.end()
            }
            val crc = crcOf(bytes)
            val record = record(name, UTF8, time, pos)
            ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN).putInt(16, crc.toInt()).putInt(20, packed.size()).putInt(24, bytes.size)
            header(name, UTF8, time, crc, packed.size().toLong(), bytes.size.toLong())
            write(packed.toByteArray())
            return record
        }
    }

    /** Deflates what is written to it into [sink], in parts that each stand on their own. */
    private class Packer(private val sink: Sink) : OutputStream() {
        private val deflater = Deflater(Deflater.BEST_SPEED, true)
        private val buf = ByteArray(64 * 1024)
        private val crc = CRC32()
        private val packed = CRC32()

        /** How long the part's text is so far, and what it and its bytes add up to. */
        var text = 0L
            private set
        val textCrc: Long get() = crc.value
        val seal: Long get() = packed.value

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len <= 0) return
            crc.update(b, off, len)
            text += len
            deflater.setInput(b, off, len)
            while (!deflater.needsInput()) put(deflater.deflate(buf, 0, buf.size, Deflater.NO_FLUSH))
        }

        /** Ends the part on a whole byte, with nothing after it able to refer back; the [last] ends the stream. */
        fun end(last: Boolean) {
            if (last) {
                deflater.finish()
                while (!deflater.finished()) put(deflater.deflate(buf, 0, buf.size))
            } else {
                do {
                    val n = deflater.deflate(buf, 0, buf.size, Deflater.FULL_FLUSH)
                    put(n)
                } while (n == buf.size)
            }
        }

        fun next() {
            deflater.reset()
            crc.reset()
            packed.reset()
            text = 0L
        }

        private fun put(n: Int) {
            if (n <= 0) return
            packed.update(buf, 0, n)
            sink.write(buf, 0, n)
        }

        override fun close() = deflater.end()
    }

    private const val MANIFEST = "manifest.json"
    private const val LOCAL_SIG = 0x04034b50
    private const val RECORD_SIG = 0x02014b50
    private const val DESCRIPTOR_SIG = 0x08074b50
    private const val END_SIG = 0x06054b50
    private const val END_LEN = 22
    private const val VERSION: Short = 20
    private const val MAX_U32 = 0xFFFFFFFFL

    /** An entry's name is UTF-8; and of one [STREAMED], its lengths follow its data, so its header never changes with them. */
    private const val UTF8 = 0x0800
    private const val STREAMED = UTF8 or 0x0008

    private fun le(size: Int, put: ByteBuffer.() -> Unit): ByteArray =
        ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply(put).array()

    /** The directory record of the entry [name], whose header is at [at]; its sums and lengths are still to go in. */
    private fun record(name: String, flags: Int, time: Int, at: Long): ByteArray {
        val bytes = name.toByteArray(Charsets.UTF_8)
        return le(46 + bytes.size) {
            putInt(RECORD_SIG).putShort(VERSION).putShort(VERSION).putShort(flags.toShort()).putShort(ZipEntry.DEFLATED.toShort()).putInt(time)
            position(28)
            putShort(bytes.size.toShort())
            putInt(42, at.toInt())
            position(46)
            put(bytes)
        }
    }

    private fun u32(b: ByteArray, at: Int): Long = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getInt(at).toLong() and MAX_U32

    private fun crcOf(b: ByteArray): Long = CRC32().also { it.update(b, 0, b.size) }.value

    /** Now, as a zip says it: the time in the low half, the date in the high one. */
    private fun dosTime(): Int = Calendar.getInstance().run {
        val date = ((get(Calendar.YEAR) - 1980).coerceIn(0, 127) shl 9) or ((get(Calendar.MONTH) + 1) shl 5) or get(Calendar.DAY_OF_MONTH)
        val time = (get(Calendar.HOUR_OF_DAY) shl 11) or (get(Calendar.MINUTE) shl 5) or (get(Calendar.SECOND) / 2)
        (date shl 16) or time
    }
}

/** Efnotes: the CRC-32 of two stretches of bytes one after the other, from each one's own. */
internal object Crc {

    private const val POLY = 0xEDB88320L

    /** The sum of what sums to [first] followed by [length] bytes that sum to [second]. */
    fun combine(first: Long, second: Long, length: Long): Long {
        if (length <= 0L) return first
        // What a run of zero bits does to a sum is a matrix over its 32 bits; squaring it doubles the run.
        var odd = LongArray(32)
        odd[0] = POLY
        for (i in 1 until 32) odd[i] = 1L shl (i - 1)
        var even = square(odd) // two zero bits
        odd = square(even) // four
        var sum = first
        var left = length
        while (left != 0L) {
            even = square(odd)
            if (left and 1L != 0L) sum = times(even, sum)
            left = left shr 1
            odd = even
        }
        return sum xor second
    }

    private fun times(m: LongArray, v: Long): Long {
        var sum = 0L
        var bits = v
        var i = 0
        while (bits != 0L) {
            if (bits and 1L != 0L) sum = sum xor m[i]
            bits = bits ushr 1
            i++
        }
        return sum
    }

    private fun square(m: LongArray) = LongArray(32) { times(m, m[it]) }
}
