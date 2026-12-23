package com.xnotes.platform

import com.xnotes.core.util.DocKeys
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Remembers when each note/folder was created, keyed by document identity (the same
 * authority+id key as [ViewStateStore] and the explorer's per-note view), so the
 * grid can order by creation rather than last-modified. The Storage Access Framework
 * exposes only a last-modified time, never a creation time, so the app tracks it
 * itself: an item the app creates, and any item it later *discovers* under the granted
 * folder, is stamped the first time it's seen ([stampMissing]) with the earlier of then and
 * its modified time, and keeps that stamp until the file's own record replaces it ([put]).
 * Held in memory and mirrored to a small JSON file ([JsonStore.createdTimes]); [clear]ed
 * when the user forgets the folder, since the keys are only meaningful for it.
 *
 * The file is written a moment later on a thread of its own, once for all that changed meanwhile and
 * with the lock let go: the library asks for these times while it scrolls, and a folder of new files
 * records one after another. It goes to disk ahead of [DocMetaStore], which marks a file as read.
 */
class CreationTimeStore(private val store: JsonStore) {

    private val times: MutableMap<String, Long> = load()
    private val writer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "created-times").apply { isDaemon = true } }
    private var scheduled = false

    private fun load(): MutableMap<String, Long> {
        val out = HashMap<String, Long>()
        val o = store.read()
        for (key in o.keys()) out[key] = o.optLong(key, 0L)
        return out
    }

    @Synchronized
    fun get(key: String): Long? = times[key]

    /** Record each key of [stamps] not seen before at its time; persist once if anything changed. */
    @Synchronized
    fun stampMissing(stamps: Map<String, Long>) {
        var changed = false
        for ((k, t) in stamps) if (k !in times) { times[k] = t; changed = true }
        if (changed) writeSoon()
    }

    /** Record the created time a file carries itself, which outranks any first-seen stamp. */
    @Synchronized
    fun put(key: String, time: Long) {
        if (times[key] == time) return
        times[key] = time
        writeSoon()
    }

    /** Carry created times across a rename or move that changed the document id, a folder's descendants included. */
    @Synchronized
    fun rekeyTree(from: String, to: String) {
        val moves = times.keys.mapNotNull { k -> DocKeys.moved(k, from, to)?.let { k to it } }
        if (moves.isEmpty()) return
        val values = moves.map { (old, _) -> times.remove(old) }
        moves.forEachIndexed { i, (_, new) -> values[i]?.let { times[new] = it } }
        writeSoon()
    }

    /** Forget the created time for every key matching [predicate] — a deleted file, or a deleted folder's whole subtree. */
    @Synchronized
    fun removeMatching(predicate: (String) -> Boolean) {
        if (times.keys.removeAll(predicate)) writeSoon()
    }

    /** Forget every created time (e.g. when the granted folder is released). */
    @Synchronized
    fun clear() {
        times.clear()
        writeSoon()
    }

    // Called with the lock held. A change after a write took its snapshot schedules the next write.
    private fun writeSoon() {
        if (scheduled) return
        scheduled = true
        writer.schedule({
            val o = JSONObject()
            for ((k, v) in takeSnapshot()) o.put(k, v)
            store.write(o)
        }, WRITE_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    @Synchronized
    private fun takeSnapshot(): Map<String, Long> {
        scheduled = false
        return HashMap(times)
    }

    private companion object {
        const val WRITE_DELAY_MS = 400L
    }
}
