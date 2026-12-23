package com.xnotes.platform

import com.xnotes.core.util.SaveJournal
import org.json.JSONObject

/**
 * Efnotes: whether a session from the last run holds edits its document's file lacks. Its sidecar says
 * when its document was taken, and the save it was written beside, if one was still under way. The
 * [SaveJournal] says which saves landed.
 */
internal object SessionAge {
    private const val TAKEN = "taken"
    private const val AWAITS = "awaits"

    /** A session of a document in use, with no [taken] of its own, holds what it held until now. */
    fun write(sidecar: JSONObject, taken: Long, awaits: Long) {
        sidecar.put(TAKEN, if (taken > 0L) taken else System.currentTimeMillis())
        if (awaits > 0L) sidecar.put(AWAITS, awaits) else sidecar.remove(AWAITS)
    }

    /** Whether the save this session was written beside never landed, so that its edits are only here. */
    fun saveMissing(sidecar: JSONObject, landed: Long?): Boolean = sidecar.optLong(AWAITS, 0L).let { it > 0L && (landed ?: 0L) < it }

    /** Whether the file holds all this session does, or null when nothing tells. */
    fun outdated(sidecar: JSONObject, landed: Long?): Boolean? {
        val taken = sidecar.optLong(TAKEN, 0L)
        return if (landed == null || taken <= 0L) null else landed >= taken
    }
}
