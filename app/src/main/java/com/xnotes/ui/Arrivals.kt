package com.xnotes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xnotes.ui.arrives
import com.xnotes.ui.theme.Coming
import com.xnotes.ui.theme.Motion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * A sheet on its way in or out as far as [c] says: out of its [root], [small] as it starts, and [under] its place.
 * It is clipped to [shape] and lifted [height] off what it lies on, [beneath] drawn between the two. While it moves
 * it is one picture: its letters would otherwise be made anew for every size it passes through. [least] is how well
 * it is seen before it starts.
 */
@Composable
internal fun Modifier.arrives(
    c: Coming, shape: Shape, height: Dp, small: Float, under: Dp = 0.dp, least: Float = 0f,
    beneath: Modifier = Modifier, root: () -> TransformOrigin = { TransformOrigin.Center },
): Modifier {
    val shade = floatShade()
    return graphicsLayer {
        val left = 1f - c.along
        alpha = c.seen.coerceAtLeast(least)
        scaleX = 1f - (1f - small) * left
        scaleY = scaleX
        translationY = under.toPx() * left
        transformOrigin = root()
        // Each part goes faint by itself, so the shade round the sheet is not cut off at its edge.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }.graphicsLayer {
        shadowElevation = height.toPx() * c.seen
        this.shape = shape
        ambientShadowColor = shade
        spotShadowColor = shade
    }.then(beneath).graphicsLayer {
        this.shape = shape
        clip = true
        compositingStrategy = if (c.settled) CompositingStrategy.Auto else CompositingStrategy.Offscreen
    }
}

/** Keeps what comes from an edge at that edge until [c] brings it in. It lies [inset] off the edge. */
internal fun Modifier.slidesIn(c: Coming, inset: Dp = 0.dp): Modifier = graphicsLayer { translationX = -(size.width + inset.toPx() * 2f) * (1f - c.along) }

/** How one page takes another's place: beside it the way a row of tabs runs or against it, up into the same place, or over it as a step deeper, and that step back. */
internal enum class Turn { NONE, FORTH, BACK, RISE, DEEPER, OUT }

/** One page's turn to be shown, drawn into [picture]; [before] holds the picture of the page it takes the place of. */
@Stable
private class Shown(val turn: Turn, val picture: Int) {
    val way = Animatable(if (turn == Turn.NONE) 1f else 0f)
    val before = Animatable(if (turn == Turn.NONE) 0f else 1f)
    var over by mutableStateOf(turn == Turn.NONE)
}

private class Last<P>(var page: P, var shown: Shown)

/**
 * Shows [page], told from others by its [id], and turns to the next one as [how] says. The next one is there at
 * once, and takes the touches; of the one before it only a picture is left. Going deeper, a page needs the
 * [ground] it lies on to cover the one under it.
 */
@Composable
internal fun <P> Turning(page: P, id: Any?, how: (from: P, to: P) -> Turn, modifier: Modifier = Modifier, ground: Color = Color.Transparent, content: @Composable (P) -> Unit) {
    val pictures = listOf(rememberGraphicsLayer(), rememberGraphicsLayer())
    val last = remember { arrayOfNulls<Last<P>>(1) }
    val shown = remember(id) { last[0].let { if (it == null) Shown(Turn.NONE, 0) else Shown(how(it.page, page), 1 - it.shown.picture) } }
    SideEffect { last[0] = Last(page, shown) }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current
    LaunchedEffect(shown) {
        if (shown.over) return@LaunchedEffect
        coroutineScope {
            launch { shown.before.animateTo(0f, Motion.fade(BEFORE_MS)) }
            launch { shown.way.animateTo(1f, Motion.spring(shown.turn.ms)) }
        }
        shown.over = true
        // Nothing of the page before is held on to.
        pictures[1 - shown.picture].record(density, rtl, IntSize(1, 1)) {}
    }
    val before = Modifier.drawBehind {
        if (shown.over) return@drawBehind
        val at = shown.way.value
        val was = pictures[1 - shown.picture]
        was.translationX = when (shown.turn) { Turn.DEEPER -> -UNDER * was.size.width * at; Turn.OUT -> was.size.width * at; else -> 0f }
        was.alpha = if (shown.turn == Turn.DEEPER || shown.turn == Turn.OUT) 1f else shown.before.value
        drawLayer(was)
    }
    Box(modifier, propagateMinConstraints = true) {
        if (shown.turn != Turn.OUT) Spacer(Modifier.matchParentSize().then(before))
        Box(
            Modifier
                .graphicsLayer {
                    val left = 1f - shown.way.value
                    when (shown.turn) {
                        Turn.NONE -> Unit
                        Turn.FORTH -> translationX = BESIDE.toPx() * left
                        Turn.BACK -> translationX = -BESIDE.toPx() * left
                        Turn.RISE -> translationY = 18.dp.toPx() * left
                        Turn.DEEPER -> translationX = size.width * left
                        Turn.OUT -> translationX = -UNDER * size.width * left
                    }
                    if (shown.turn != Turn.DEEPER && shown.turn != Turn.OUT) alpha = 1f - left
                    compositingStrategy = if (shown.over) CompositingStrategy.Auto else CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    val now = pictures[shown.picture]
                    now.translationX = 0f
                    now.alpha = 1f
                    now.record { this@drawWithContent.drawContent() }
                    drawLayer(now)
                }
                .background(ground),
            propagateMinConstraints = true,
        ) { key(id) { content(page) } }
        if (shown.turn == Turn.OUT) Spacer(Modifier.matchParentSize().then(before))
    }
}

/** How far aside a page starts that comes from beside the one before it, and how far that is pushed off by one going over it, of its width. */
internal val BESIDE = 44.dp
private const val UNDER = 0.28f

/** How long the page before is still to be seen. */
private const val BEFORE_MS = 110

private val Turn.ms: Int get() = when (this) { Turn.RISE -> 300; Turn.DEEPER -> 420; Turn.OUT -> 340; else -> 380 }

/** The turn from one of a row of tabs to another, by where each stands. */
internal fun aside(from: Int, to: Int): Turn = if (to > from) Turn.FORTH else if (to < from) Turn.BACK else Turn.NONE

/**
 * What marks the chosen part of a row: each part says where it stands with [spot], and [mark] draws behind them all
 * at where the mark is now, on its way over from the part chosen before.
 */
@Stable
internal class Slide {
    private class Run(val from: Offset?) { val way = Animatable(if (from == null) 1f else 0f) }

    private val spots = mutableStateMapOf<Int, Offset>()
    private var run = Run(null)
    private var on = -1

    @Composable
    fun to(part: Int, moves: Boolean) {
        val next = remember(part) { Snapshot.withoutReadObservation { Run(if (moves) at() else null) } }
        run = next
        on = part
        LaunchedEffect(next) { next.way.animateTo(1f, Motion.spring(SLIDE_MS)) }
    }

    /** Where the mark starts and how wide it is. */
    private fun at(): Offset? {
        val goal = spots[on] ?: return null
        val from = run.from ?: return goal
        return lerp(from, goal, run.way.value)
    }

    fun Modifier.spot(part: Int): Modifier = onPlaced { spots[part] = Offset(it.positionInParent().x, it.size.width.toFloat()) }

    fun Modifier.mark(draw: DrawScope.(size: Size) -> Unit): Modifier = drawBehind {
        val now = at() ?: return@drawBehind
        translate(left = now.x) { draw(Size(now.y, size.height)) }
    }
}

private const val SLIDE_MS = 380

/** Gives under a finger that presses [by], a little smaller than it is. */
@Composable
internal fun Modifier.gives(by: InteractionSource, to: Float = 0.92f): Modifier {
    val down by by.collectIsPressedAsState()
    val size = animateFloatAsState(if (down) to else 1f, Motion.spring(140), label = "gives")
    return graphicsLayer { scaleX = size.value; scaleY = size.value }
}
