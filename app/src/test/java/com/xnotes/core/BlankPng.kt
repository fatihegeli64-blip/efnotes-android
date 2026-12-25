package com.xnotes.core

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater

/** The bytes of a clear PNG [width] by [height], made without the desktop's image classes, which Android's tests are not built with. */
fun blankPng(width: Int, height: Int): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
    fun chunk(name: String, body: ByteArray) {
        val named = name.toByteArray(Charsets.US_ASCII) + body
        DataOutputStream(out).run { writeInt(body.size); write(named); writeInt(CRC32().also { it.update(named, 0, named.size) }.value.toInt()) }
    }
    // Eight bits of red, green, blue and alpha a pixel, not interlaced.
    chunk("IHDR", ByteArrayOutputStream().also { DataOutputStream(it).run { writeInt(width); writeInt(height); write(byteArrayOf(8, 6, 0, 0, 0)) } }.toByteArray())
    val rows = Deflater().run {
        setInput(ByteArray(height * (1 + width * 4)))
        finish()
        ByteArray(1024 + height * width / 8).let { it.copyOf(deflate(it)) }.also { end() }
    }
    chunk("IDAT", rows)
    chunk("IEND", ByteArray(0))
    return out.toByteArray()
}
