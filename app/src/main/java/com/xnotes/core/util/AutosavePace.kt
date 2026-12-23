package com.xnotes.core.util

/**
 * Efnotes: how long an edit waits before it is written to its file: until [idleMs] pass without
 * another, but never past [longestMs] since the first one not yet written. Writing without a pause
 * used to push the save ahead of it for as long as it went on.
 *
 * The overdue save starts as a stroke ends, never in the middle of one, since edits ask at their end.
 */
class AutosavePace(private val idleMs: Long = IDLE_MS, private val longestMs: Long = LONGEST_MS) {
    private var since = -1L

    /** How long from [now] the edit just made waits. */
    fun waitFrom(now: Long): Long {
        if (since < 0L) since = now
        return if (now - since >= longestMs) 0L else idleMs
    }

    /** A save took its snapshot: the next edit starts the count again. */
    fun saved() { since = -1L }

    companion object {
        const val IDLE_MS = 1200L
        const val LONGEST_MS = 10_000L
    }
}
