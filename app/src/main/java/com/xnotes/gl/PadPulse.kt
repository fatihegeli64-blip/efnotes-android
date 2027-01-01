package com.xnotes.gl

/**
 * Whether the wet pad still answers what it is asked.
 *
 * While the pad has a stroke the canvas leaves that ink out, so a pad that has quietly stopped
 * drawing leaves nothing on the glass until the pen lifts. EGL and the driver report none of it to
 * the thread that is asking: a lost context swallows every call, a target that cannot be made draws
 * nothing, and a thread stuck in the driver never comes back. So every request is timed, and one
 * that failed, or was not answered inside [patienceMs], says the pad may not be trusted.
 *
 * Asked from the main thread and answered from the pad's, with times off one uptime clock.
 */
class PadPulse(private val patienceMs: Long = PATIENCE_MS) {

    /** When the oldest unanswered request was made, or 0 with none waiting. */
    @Volatile
    private var askedAt = 0L

    /** Whether a request failed, which only a new surface gets over; one merely late is caught up with. */
    @Volatile
    var broken = false
        private set

    fun asked(now: Long) {
        if (askedAt == 0L) askedAt = now
    }

    /** The request was worked through; [ok] is whether the pad could do what it was asked. */
    fun answered(ok: Boolean) {
        askedAt = 0L
        if (!ok) broken = true
    }

    fun stalled(now: Long): Boolean {
        val since = askedAt
        return broken || (since != 0L && now - since > patienceMs)
    }

    /** A new surface owes nothing to the old one. */
    fun reset() {
        askedAt = 0L
        broken = false
    }

    companion object {
        /** Longer than any present or busy moment of the device, and short enough to be a hiccup to the hand (ms). */
        const val PATIENCE_MS = 120L
    }
}
