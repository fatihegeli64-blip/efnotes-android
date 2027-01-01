package com.xnotes.gl

/**
 * Efnotes: how long the canvas keeps the ink once the wet pad has let it down too often.
 *
 * A stroke the pad lets down is out of sight until it is found out, so a pad that does it again and again is worse
 * to write with than none at all. It used to be let go of for good, and a note stayed without it until it was
 * opened again. Now it is only rested, longer each time, and comes back by itself.
 *
 * Main thread only, with times off one uptime clock.
 */
class PadRest {
    private var strikes = 0
    private var last = 0L
    private var next = FIRST_MS

    /** The pad let a stroke down. Returns how long to rest it (ms), or 0 to go on with it. */
    fun strike(now: Long): Long {
        if (strikes > 0 && now - last > FORGIVEN_MS) {
            strikes = 0
            next = FIRST_MS
        }
        last = now
        if (++strikes < STRIKES) return 0L
        val rest = next
        next = (next * 2).coerceAtMost(LONGEST_MS)
        return rest
    }

    /** The pad is back from a rest: one more strike soon after, and it goes on another. */
    fun back(now: Long) {
        strikes = STRIKES - 1
        last = now
    }

    companion object {
        /** Strikes close together that send the pad to rest. */
        const val STRIKES = 3

        /** Going this long without one wipes the slate (ms). */
        const val FORGIVEN_MS = 60_000L

        const val FIRST_MS = 30_000L
        const val LONGEST_MS = 480_000L
    }
}
