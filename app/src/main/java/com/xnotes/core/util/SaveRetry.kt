package com.xnotes.core.util

/**
 * Efnotes: when a save that failed is tried again. The tries come further and further apart, from
 * [firstMs] to [longestMs], and none is made with no room to write in. Room made since the last one,
 * someone clearing out the full storage, has the next follow at once.
 *
 * [room] is how much was free as the save failed.
 */
class SaveRetry(room: Long, private val firstMs: Long = FIRST_MS, private val longestMs: Long = LONGEST_MS) {
    private var least = room
    private var wait = firstMs
    private var waited = 0L

    /** [elapsedMs] have passed since it was last asked, and [room] bytes are free now: whether to try. */
    fun due(elapsedMs: Long, room: Long): Boolean {
        waited += elapsedMs
        val more = room > least + MORE_ROOM
        if (!more && (waited < wait || room <= NO_ROOM)) {
            least = minOf(least, room)
            return false
        }
        least = room
        waited = 0L
        wait = if (more) firstMs else (wait * 2).coerceAtMost(longestMs)
        return true
    }

    companion object {
        const val FIRST_MS = 3_000L
        const val LONGEST_MS = 30_000L
        private const val MORE_ROOM = 2L * 1024 * 1024
        private const val NO_ROOM = 1024L * 1024
        private const val SPARE = 8L * 1024 * 1024

        /**
         * The room a save of a file [fileBytes] long is sure to fit in: the whole of it made up beside
         * the old one, and again on its way in. A save that failed with less was up against a full storage.
         */
        fun roomFor(fileBytes: Long): Long = 2L * fileBytes.coerceAtLeast(0L) + SPARE
    }
}
