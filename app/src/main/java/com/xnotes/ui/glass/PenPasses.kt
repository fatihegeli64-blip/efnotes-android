package com.xnotes.ui.glass

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize

/**
 * Efnotes: whose a touch is over a pane with menus. One on a menu is the menu's. One off it closes
 * it, and a pen that [writes] there goes on to the page with the same touch: the colour menu stays
 * open while colours are tried, and the first line after picking one used to only close it. With
 * no menu that [closes], every touch is the page's, one still on its way out included.
 *
 * Settled while the touch looks for what it landed on: [menu] notes it was reached, and [layer],
 * round them all, lets the page be found too. The page's touches run through [layer] for as long as
 * they last, and end if it goes away, so it stays put whether a menu is up or not. [onPage] hears of each touch
 * off the menus first, and whether the page gets it.
 */
internal class PenPasses(
    private val closes: () -> Boolean,
    private val writes: () -> Boolean,
    private val onPage: (passes: Boolean) -> Unit,
    private val offMenu: (down: PointerInputChange, passes: Boolean) -> Unit,
) {
    private var onMenu = false
    private var closing = false
    private var passing = false

    /** Round the menus, over the page. */
    val layer: Modifier = SharedTouch(
        shares = {
            closing = !onMenu && closes()
            passing = !onMenu && (!closing || writes())
            onMenu = false
            passing
        },
        onDown = {
            onPage(passing)
            if (closing) offMenu(it, passing)
            closing = false
        },
    )

    /** On a menu, and on what keeps a touch from the menu under it. */
    val menu: Modifier = SharedTouch(shares = { onMenu = true; false })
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

private class SharedTouch(private val shares: () -> Boolean, private val onDown: (PointerInputChange) -> Unit = {}) : ModifierNodeElement<SharedTouchNode>() {
    override fun create() = SharedTouchNode(shares, onDown)
    override fun update(node: SharedTouchNode) {
        node.shares = shares
        node.onDown = onDown
    }
    override fun InspectorInfo.inspectableProperties() { name = "sharedTouch" }
    override fun hashCode() = shares.hashCode()
    override fun equals(other: Any?) = other is SharedTouch && other.shares === shares && other.onDown === onDown
}

private class SharedTouchNode(var shares: () -> Boolean, var onDown: (PointerInputChange) -> Unit) : Modifier.Node(), PointerInputModifierNode {
    override fun sharePointerInputWithSiblings() = shares()
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        // Before anything the touch landed on has heard of it.
        if (pass == PointerEventPass.Initial) pointerEvent.changes.forEach { if (it.changedToDownIgnoreConsumed()) onDown(it) }
    }
    override fun onCancelPointerInput() = Unit
}
