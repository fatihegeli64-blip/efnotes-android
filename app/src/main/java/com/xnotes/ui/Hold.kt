package com.xnotes.ui

import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange

/** Two slow frames: what a finger did while the app was busy has been heard by then. */
private const val HOLD_GRACE_MS = 34L

/**
 * Whether the finger of [down], held as long as a long-press takes by the clock, really lies still. An app that
 * was busy meanwhile hears the clock before the moves that came in the same time, so a scroll would pass for a
 * hold; those moves are let in first, and the scroll keeps them. A finger that lifts in this time after a hold
 * that long goes to [lifted], and its click with it.
 */
internal suspend fun AwaitPointerEventScope.liesStill(down: PointerInputChange, lifted: (PointerInputChange) -> Unit): Boolean {
    var still = true
    withTimeoutOrNull(HOLD_GRACE_MS) {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val c = e.changes.firstOrNull { it.id == down.id }
            still = c != null && !c.isConsumed && e.changes.none { it.id != down.id && it.pressed } &&
                (c.position - down.position).getDistance() <= viewConfiguration.touchSlop
            if (c != null && still && !c.pressed) {
                still = c.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                if (still) {
                    c.consume()
                    lifted(c)
                }
                break
            }
            if (!still) break
        }
    }
    return still
}
