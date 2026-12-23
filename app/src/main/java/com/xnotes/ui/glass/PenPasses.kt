package com.xnotes.ui.glass

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize

/**
 * Efnotes: a pen that comes down on the page to write writes, though a menu is still open over it.
 * The colour menu stays open while colours are tried, so the first line after picking one used to
 * only close the menu. The same touch now closes it and reaches the page.
 *
 * Which touches pass is settled while the touch looks for what it landed on: [scrim], under the menu
 * and over the page, notes it was reached, and [layer], round them both, lets the page be found too.
 * A touch on the menu itself never reaches [scrim], and stays the menu's.
 */
internal class PenPasses(private val writes: () -> Boolean) {
    private var offMenu = false

    /** Round the menus and their scrims. */
    val layer: Modifier = SharedTouch { (offMenu && writes()).also { offMenu = false } }

    /** On the scrim behind a menu. */
    val scrim: Modifier = SharedTouch { offMenu = true; false }
}

/** What the touch going down now is made with, told before anything on screen gets it. */
object Press {
    /** Whether it is the pen's tip. */
    var pen = false

    /** When a menu let a touch by to the page, on the clock touches carry. */
    var letByAt = -1L
}

/** A bar over the page takes no touch a menu let by: there the touch only closes the menu, as it would a button's own. */
internal fun Modifier.leavesLetByTouches(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.uptimeMillis != Press.letByAt) return@awaitEachGesture
        down.consume()
        do {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            e.changes.forEach { it.consume() }
        } while (e.changes.any { it.pressed })
    }
}

private class SharedTouch(private val shares: () -> Boolean) : ModifierNodeElement<SharedTouchNode>() {
    override fun create() = SharedTouchNode(shares)
    override fun update(node: SharedTouchNode) { node.shares = shares }
    override fun InspectorInfo.inspectableProperties() { name = "sharedTouch" }
    override fun hashCode() = shares.hashCode()
    override fun equals(other: Any?) = other is SharedTouch && other.shares === shares
}

private class SharedTouchNode(var shares: () -> Boolean) : Modifier.Node(), PointerInputModifierNode {
    override fun sharePointerInputWithSiblings() = shares()
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) = Unit
    override fun onCancelPointerInput() = Unit
}
