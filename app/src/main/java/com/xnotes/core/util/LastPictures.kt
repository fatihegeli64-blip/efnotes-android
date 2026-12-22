package com.xnotes.core.util

import java.io.File

/**
 * Efnotes: the picture each document last stood as in the library, by its identity. The thumbnail
 * cache drops a picture the moment it may be out of date (a save, a change of theme), and drawing the
 * next one means reading the whole file; this one stays up in the meantime. It is only ever a stand-in,
 * so no theme or save drops it, only its document going.
 */
class LastPictures(dir: File, maxFiles: Int = 256) {
    private val files = ThumbnailCacheFiles(dir, FORMAT, maxFiles)
    private val generation by lazy { files.useTheme("any") }

    fun <T> load(key: String, read: (File) -> T?): T? = files.load(key, generation, read)

    fun has(key: String): Boolean = load(key) { true } == true

    fun store(key: String, write: (File) -> Unit) = files.store(key, generation, write)

    /** The document known as [from] is now [to]: its picture goes with it. */
    fun move(from: String, to: String) {
        if (from == to) return
        val picture = load(from) { it.readBytes() }
        if (picture != null) store(to) { it.writeBytes(picture) } else remove(to)
        remove(from)
    }

    fun remove(key: String) = files.remove(key)

    fun clear() = files.prune(emptySet())

    private companion object {
        const val FORMAT = 1
    }
}

/** What [draw] gives, tried again after each of [waits] (ms) while it gives nothing; null when it never does. */
suspend fun <T : Any> drawnWithin(waits: LongArray, draw: suspend () -> T?): T? {
    draw()?.let { return it }
    for (wait in waits) {
        kotlinx.coroutines.delay(wait)
        draw()?.let { return it }
    }
    return null
}
