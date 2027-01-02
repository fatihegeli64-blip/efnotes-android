package com.xnotes.platform

import com.xnotes.core.model.BookMake
import com.xnotes.core.util.DocKeys
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * What the explorer shows about each note without opening it (its page count and whether it annotates a
 * PDF), keyed by document identity like [CreationTimeStore]. Each entry carries the file's modified time
 * when it was read, so a file changed since (by this app or a sync) is read again. Writes to disk are
 * batched: a folder of new notes fills in one tile at a time, and each would otherwise rewrite the file.
 */
class DocMetaStore(private val store: JsonStore) {

    /** [bare]: a notebook without a cover. [imported]: a PDF that was brought in, for the library to tell apart. [make]: its ribbon, band, edges and binding. */
    class Meta(val pages: Int, val pdf: Boolean, val modified: Long, val bare: Boolean = false, val imported: Boolean = false, val make: BookMake = BookMake.PLAIN) {
        internal fun same(o: Meta) = pages == o.pages && pdf == o.pdf && modified == o.modified && bare == o.bare && imported == o.imported && make == o.make
    }

    private val metas: HashMap<String, Meta> = load()
    private val writer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "doc-meta").apply { isDaemon = true } }
    private var scheduled = false

    private fun load(): HashMap<String, Meta> {
        val out = HashMap<String, Meta>()
        val o = store.read()
        for (key in o.keys()) {
            val m = o.optJSONObject(key) ?: continue
            // Written before covers were noted: known, but no longer current, so the file is read once more.
            val modified = if (m.has("bare")) m.optLong("modified", 0L) else STALE
            out[key] = Meta(m.optInt("pages", 0), m.optBoolean("pdf", false), modified, m.optBoolean("bare", false), m.optBoolean("imported", false), BookMake.read(m.optString("book")))
        }
        return out
    }

    /** The meta read from [key] while it was last modified at [modified], or null when it has changed since. */
    @Synchronized
    fun get(key: String, modified: Long): Meta? = metas[key]?.takeIf { it.modified == modified }

    /** The meta last read from [key], however old. */
    @Synchronized
    fun latest(key: String): Meta? = metas[key]

    @Synchronized
    fun put(key: String, meta: Meta) {
        val old = metas[key]
        if (old != null && old.same(meta)) return
        metas[key] = meta
        writeSoon()
    }

    /** Carry entries across a rename or move, a folder's descendants included. */
    @Synchronized
    fun rekeyTree(from: String, to: String) {
        val moves = metas.keys.mapNotNull { k -> DocKeys.moved(k, from, to)?.let { k to it } }
        if (moves.isEmpty()) return
        val values = moves.map { (old, _) -> metas.remove(old) }
        moves.forEachIndexed { i, (_, new) -> values[i]?.let { metas[new] = it } }
        writeSoon()
    }

    @Synchronized
    fun removeMatching(predicate: (String) -> Boolean) {
        if (metas.keys.removeAll(predicate)) writeSoon()
    }

    @Synchronized
    fun clear() {
        metas.clear()
        writeSoon()
    }

    // Called with the lock held. A change after a write took its snapshot schedules the next write.
    private fun writeSoon() {
        if (scheduled) return
        scheduled = true
        writer.schedule({ store.write(takeSnapshot()) }, WRITE_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    @Synchronized
    private fun takeSnapshot(): JSONObject {
        scheduled = false
        val o = JSONObject()
        for ((k, m) in metas) {
            val one = JSONObject().put("pages", m.pages).put("pdf", m.pdf).put("modified", m.modified).put("bare", m.bare).put("imported", m.imported)
            if (m.make != BookMake.PLAIN) one.put("book", m.make.write())
            o.put(k, one)
        }
        return o
    }

    private companion object {
        const val WRITE_DELAY_MS = 1500L
        const val STALE = Long.MIN_VALUE
    }
}
