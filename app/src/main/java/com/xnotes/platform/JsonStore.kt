package com.xnotes.platform

import android.content.Context
import com.xnotes.core.util.settle
import org.json.JSONObject
import java.io.File

/**
 * Reads and atomically writes a single UTF-8 JSON file (PAL §11). Failure
 * tolerant: a missing/corrupt file yields an empty object; a failed write is
 * swallowed (settings are a convenience and must never crash the app). With [backup], a second copy
 * synced to the disk stands in when the file itself did not survive a power loss. [settled] has the
 * file itself on the disk before a write returns, for what is written off the main thread and matters.
 */
class JsonStore(private val file: File, private val backup: Boolean = false, private val settled: Boolean = false) {

    private val copy get() = File(file.parentFile, "${file.name}.bak")

    fun read(): JSONObject = parse(file) ?: (if (backup) parse(copy) else null) ?: JSONObject()

    /** The object [f] holds, or null when it is missing or not whole. */
    private fun parse(f: File): JSONObject? = try {
        if (f.exists()) JSONObject(f.readText(Charsets.UTF_8)) else null
    } catch (_: Exception) {
        null
    }

    fun write(obj: JSONObject) {
        try {
            val text = obj.toString()
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(text, Charsets.UTF_8)
            if (settled) tmp.settle()
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
            if (backup) keepCopy(text)
        } catch (_: Exception) {
            // ignore — settings persistence is best-effort
        }
    }

    /**
     * Efnotes: a second copy, forced onto the disk. A rename alone survives the app being killed but
     * not the battery running out: the file can come back empty, and every setting with it. Syncing
     * takes a while, so it is done off the caller's thread; writes in quick succession share one.
     */
    private fun keepCopy(text: String) {
        val key = file.absolutePath
        if (waiting.put(key, text) != null) return // the copy already on its way takes this text instead
        copier.execute {
            val latest = waiting.remove(key) ?: return@execute
            try {
                val tmp = File(file.parentFile, "${file.name}.bak.tmp")
                java.io.FileOutputStream(tmp).use { out ->
                    out.write(latest.toByteArray(Charsets.UTF_8))
                    out.fd.sync()
                }
                tmp.renameTo(copy)
            } catch (_: Exception) {
                // ignore — the main file stands
            }
        }
    }

    companion object {
        private val waiting = java.util.concurrent.ConcurrentHashMap<String, String>()
        private val copier = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "json-copy").apply { isDaemon = true } }

        /** The app's per-user settings file under the private config directory. */
        fun settings(context: Context): JsonStore =
            JsonStore(File(File(context.filesDir, "config"), "settings.json"), backup = true)

        /** Per-note view state (zoom/scroll) for folder notes, under the private config directory. */
        fun viewStates(context: Context): JsonStore =
            JsonStore(File(File(context.filesDir, "config"), "view_states.json"))

        /** App-tracked creation times for explorer items, under the private config directory. */
        fun createdTimes(context: Context): JsonStore =
            JsonStore(File(File(context.filesDir, "config"), "created_times.json"))

        /** Where playback stood in each recording, under the private config directory. */
        fun audioPositions(context: Context): JsonStore =
            JsonStore(File(File(context.filesDir, "config"), "audio_positions.json"))

        /** Page counts and PDF flags the explorer read from notes, under the private config directory. */
        fun docMeta(context: Context): JsonStore =
            JsonStore(File(File(context.filesDir, "config"), "doc_meta.json"))

        /** Efnotes: the passcode and the notebooks it guards, kept twice and forced onto the disk: lost, they would all stand open. */
        fun locks(context: Context): JsonStore =
            JsonStore(File(File(context.filesDir, "config"), "locks.json"), backup = true, settled = true)
    }
}
