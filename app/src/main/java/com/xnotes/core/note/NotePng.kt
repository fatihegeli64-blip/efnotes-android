package com.xnotes.core.note

import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.CRC32

/**
 * A sticky note's look, written in its own picture: a PNG text chunk right after the header, which every reader of
 * pictures passes over. So a note stays one through saving, copying and sharing, and a crop, which makes a new
 * picture, makes a plain one of it.
 */
object NotePng {

    private const val KEY = "efnotes-note"

    /** Where a PNG's header chunk ends: its signature, then the thirteen bytes of the header in their frame. */
    private const val AFTER_HEADER = 8 + 4 + 4 + 13 + 4
    private const val MOST = 200

    /** [png] with [look] written in it; as it is when it is no PNG. */
    fun marked(png: ByteArray, look: NoteLook): ByteArray {
        if (png.size <= AFTER_HEADER || png[1] != 'P'.code.toByte() || png[2] != 'N'.code.toByte()) return png
        val body = "tEXt$KEY\u0000${look.text}".toByteArray(Charsets.ISO_8859_1)
        val crc = CRC32().apply { update(body) }.value.toInt()
        return png.copyOfRange(0, AFTER_HEADER) + bytes(body.size - 4) + body + bytes(crc) + png.copyOfRange(AFTER_HEADER, png.size)
    }

    /** The look written in [file], or null when it is any other picture. Reads its first few bytes alone. */
    fun read(file: File): NoteLook? = runCatching { file.inputStream().use(::read) }.getOrNull()

    fun read(input: InputStream): NoteLook? {
        val d = DataInputStream(input)
        val head = ByteArray(AFTER_HEADER).also { d.readFully(it) }
        if (head[1] != 'P'.code.toByte() || head[2] != 'N'.code.toByte()) return null
        val size = d.readInt()
        if (size !in KEY.length + 1..MOST) return null
        val body = String(ByteArray(size + 4).also { d.readFully(it) }, Charsets.ISO_8859_1)
        return if (body.startsWith("tEXt$KEY\u0000")) NoteLook.of(body.substring(5 + KEY.length)) else null
    }

    private fun bytes(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
}
