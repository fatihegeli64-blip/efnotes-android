package com.xnotes.canvas

import android.view.MotionEvent
import com.xnotes.core.geometry.Pt

/** Fingers (or a pen) on an [InteractionController], in viewport px, as Android would report them. */
class Touches(private val ctrl: InteractionController) {
    private val down = LinkedHashMap<Int, MotionEvent.Finger>()
    private var now = 1_000L
    private var since = 0L

    fun wait(ms: Long) = apply { now += ms }

    fun press(id: Int, at: Pt, pen: Boolean = false) = apply {
        now += 10
        if (down.isEmpty()) since = now
        down[id] = MotionEvent.Finger(id, at.x, at.y, if (pen) MotionEvent.TOOL_TYPE_STYLUS else MotionEvent.TOOL_TYPE_FINGER)
        send(if (down.size == 1) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_POINTER_DOWN, id)
    }

    /** Every finger in [to] goes from where it is to there, together, in [steps]. */
    fun drag(vararg to: Pair<Int, Pt>, steps: Int = 12) = apply {
        val from = to.associate { (id, _) -> id to down.getValue(id) }
        for (s in 1..steps) {
            now += 8
            for ((id, p) in to) {
                val f = from.getValue(id)
                down[id] = MotionEvent.Finger(id, f.x + (p.x - f.x) * s / steps, f.y + (p.y - f.y) * s / steps, f.toolType)
            }
            send(MotionEvent.ACTION_MOVE, down.keys.first())
        }
    }

    /** The fingers go through [ways] while the app is busy: one event brings it all, the last place as where they are. */
    fun dragWhileBusy(ways: List<Map<Int, Pt>>) = apply {
        val past = ways.map { way ->
            now += 8
            for ((id, p) in way) down[id] = MotionEvent.Finger(id, p.x, p.y, down.getValue(id).toolType)
            down.values.toList()
        }
        ctrl.onTouch(MotionEvent(MotionEvent.ACTION_MOVE, 0, past.last(), since, now, 0, past.dropLast(1)))
    }

    fun lift(id: Int, takenBack: Boolean = false) = apply {
        now += 10
        send(if (down.size == 1) MotionEvent.ACTION_UP else MotionEvent.ACTION_POINTER_UP, id, if (takenBack) MotionEvent.FLAG_CANCELED else 0)
        down.remove(id)
    }

    fun cancel() = apply {
        send(MotionEvent.ACTION_CANCEL, down.keys.first())
        down.clear()
    }

    private fun send(action: Int, id: Int, flags: Int = 0) {
        ctrl.onTouch(MotionEvent(action, down.keys.indexOf(id), down.values.toList(), since, now, flags))
    }
}
