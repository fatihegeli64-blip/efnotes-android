package com.xnotes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xnotes.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.sin

/** How the library goes from one place to another: into a folder, back out of one, or aside to a place that is neither. */
internal enum class TurnWay { INTO, OUT_OF, ASIDE }

/**
 * How one goes from [from] to [to], each a folder's chain below the top one, null where a place is no folder.
 * Only a shelf of covers can come out of a folder; [covers] is whether both places stand theirs up.
 */
internal fun turnWay(from: List<String>?, to: List<String>?, covers: Boolean): TurnWay = when {
    from == null || to == null || !covers -> TurnWay.ASIDE
    to.size > from.size && to.subList(0, from.size) == from -> TurnWay.INTO
    from.size > to.size && from.subList(0, to.size) == to -> TurnWay.OUT_OF
    else -> TurnWay.ASIDE
}

/** A place in the library while it is shown: how far each layout of it is scrolled, and the turn its covers are taking. */
@Stable
internal class ShelfPlace(val grid: LazyGridState = LazyGridState(), val gallery: LazyGridState = LazyGridState(), val list: LazyListState = LazyListState()) {
    var turn by mutableStateOf<ShelfTurn?>(null)
}

/**
 * Efnotes: one turn from a place to another. Going [TurnWay.INTO] a folder its notes come out of its cover one
 * after another and take their places while the shelf it stood on goes; [TurnWay.OUT_OF] it they go back in, the
 * last first. [order] is the inner folder's items as they stand, [folder] where its cover is in the window.
 */
@Stable
internal class ShelfTurn(val way: TurnWay, private val order: Map<String, Int>, private val folder: () -> Rect?) {
    private val clock = Animatable(0f)
    var over by mutableStateOf(false)
        private set

    private val last = (order.size - 1).coerceIn(0, MOST)
    private val span = when (way) {
        TurnWay.INTO -> last * COME_STEP + COME
        TurnWay.OUT_OF -> last * GO_STEP + GO
        TurnWay.ASIDE -> ASIDE
    }

    suspend fun run() {
        try {
            clock.animateTo(span.toFloat(), tween(span, easing = LinearEasing))
        } finally {
            over = true
        }
    }

    private fun at(start: Int, length: Int): Float = ((clock.value - start) / length).coerceIn(0f, 1f)

    /** The shelf the folder stands on: it draws near and goes as one enters, and is back as one leaves. */
    fun GraphicsLayerScope.outer() {
        if (over) return
        val there = if (way == TurnWay.INTO) at(0, 200) else 1f - at(0, 220)
        alpha = 1f - there
        scaleX = 1f + 0.03f * Motion.curve.transform(there)
        scaleY = scaleX
    }

    /** One of the folder's own items, [size] large and standing [at] in the window. */
    fun GraphicsLayerScope.inner(uri: String, at: Offset, size: IntSize) {
        if (over || way == TurnWay.ASIDE) return
        val i = (order[uri] ?: last).coerceAtMost(last)
        val k: Float
        if (way == TurnWay.INTO) {
            k = Motion.curve.transform(at(i * COME_STEP, COME))
            alpha = at(i * COME_STEP, 130)
        } else {
            val start = (last - i) * GO_STEP
            k = 1f - Motion.curve.transform(at(start, GO))
            alpha = 1f - at(start + GO - 110, 110)
        }
        val s = 0.3f + 0.7f * k
        scaleX = s
        scaleY = s
        transformOrigin = TransformOrigin.Center
        // Out of sight, or on Drive alone, the folder has no place here: its notes then grow where they stand.
        val from = folder()?.center ?: return
        translationX = (from.x - at.x - size.width / 2f) * (1f - k)
        translationY = (from.y - at.y - size.height / 2f) * (1f - k) - 26.dp.toPx() * sin(PI * k).toFloat()
    }

    /** A place one is not walked to: it comes in from a little below, once the one before it has gone. */
    fun GraphicsLayerScope.arriving() {
        if (over) return
        alpha = at(90, 240)
        val k = 1f - Motion.curve.transform(at(90, ASIDE - 90))
        translationY = 14.dp.toPx() * k
        scaleX = 1f - 0.02f * k
        scaleY = scaleX
    }

    fun GraphicsLayerScope.going() {
        alpha = if (over) 0f else 1f - at(0, 110)
    }

    private companion object {
        /** Milliseconds: an item's way out of the folder and the beat between two; back in; and a turn aside. */
        const val COME = 400
        const val COME_STEP = 38
        const val GO = 300
        const val GO_STEP = 30
        const val ASIDE = 410

        /** However many there are, no more than this many wait for one another. */
        const val MOST = 6
    }
}

/** The place the tiles below stand in. */
internal val LocalShelfPlace = compositionLocalOf<ShelfPlace?> { null }

/** Draws an item on its way out of its folder or back into it. [here] holds the item's own coordinates. */
@Composable
internal fun Modifier.outOfFolder(uri: String, here: Array<LayoutCoordinates?>): Modifier {
    val place = LocalShelfPlace.current ?: return this
    return graphicsLayer {
        val turn = place.turn ?: return@graphicsLayer
        val c = here[0]?.takeIf { it.isAttached } ?: return@graphicsLayer
        with(turn) { inner(uri, c.positionInWindow(), c.size) }
    }
}

/** What is on its way out leaves the touches to what lies under it. */
internal fun Modifier.letsTouchesBy(): Modifier = this then LetsTouchesBy

private object LetsTouchesBy : ModifierNodeElement<TouchesByNode>() {
    override fun create() = TouchesByNode()
    override fun update(node: TouchesByNode) = Unit
    override fun InspectorInfo.inspectableProperties() { name = "letsTouchesBy" }
    override fun hashCode() = 7
    override fun equals(other: Any?) = other === this
}

private class TouchesByNode : Modifier.Node(), PointerInputModifierNode {
    override fun sharePointerInputWithSiblings() = true
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) = Unit
    override fun onCancelPointerInput() = Unit
}
