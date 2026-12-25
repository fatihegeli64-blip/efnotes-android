package com.xnotes.format

import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.ImageItem
import com.xnotes.core.util.Svg
import java.io.File
import java.io.FileInputStream

/** Efnotes: what the pictures of a document are called in its bundle, the same for those that are the same picture. */
internal object AssetNames {

    /** The entry each picture among [items] goes under, in their order, beside a file that holds it. */
    fun images(items: Sequence<CanvasItem>): List<Pair<String, File>> {
        val out = ArrayList<Pair<String, File>>()
        val byPath = HashMap<String, Pair<String, File>>()
        val byLength = HashMap<Long, MutableList<Pair<String, File>>>()
        var names = 0
        for (item in items) {
            if (item !is ImageItem) continue
            val file = item.image.file
            val entry = byPath.getOrPut(file.path) {
                val alike = byLength.getOrPut(file.length()) { ArrayList(1) }
                alike.firstOrNull { same(it.second, file) } ?: run {
                    // Readers match assets by manifest name (any extension); .svg keeps the bundle
                    // honest and older readers skip the item they can't decode.
                    val ext = if (Svg.isSvgFile(file)) "svg" else "png"
                    ("assets/image-%03d.%s".format(names++, ext) to file).also { alike += it }
                }
            }
            out += entry
        }
        return out
    }

    private const val MAX_PAIRS = 4096

    /** Files found to hold the same, or not: a picture's file is never written again, so once is enough. */
    private val known = object : LinkedHashMap<String, Boolean>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > MAX_PAIRS
    }

    /** Whether [a] and [b], of one length, hold the same bytes. Files that cannot be read are never the same. */
    private fun same(a: File, b: File): Boolean {
        val length = a.length()
        if (length == 0L) return false
        val key = "${a.path}|${a.lastModified()}|${b.path}|${b.lastModified()}|$length"
        synchronized(known) { known[key] }?.let { return it }
        val found = runCatching { sameBytes(a, b) }.getOrNull() ?: return false
        synchronized(known) { known[key] = found }
        return found
    }

    private fun sameBytes(a: File, b: File): Boolean {
        val x = ByteArray(32 * 1024)
        val y = ByteArray(32 * 1024)
        FileInputStream(a).use { one ->
            FileInputStream(b).use { other ->
                while (true) {
                    val n = fill(one, x)
                    if (n != fill(other, y)) return false
                    for (i in 0 until n) if (x[i] != y[i]) return false
                    if (n < x.size) return true
                }
            }
        }
    }

    private fun fill(from: FileInputStream, to: ByteArray): Int {
        var n = 0
        while (n < to.size) {
            val more = from.read(to, n, to.size - n)
            if (more < 0) break
            n += more
        }
        return n
    }
}
