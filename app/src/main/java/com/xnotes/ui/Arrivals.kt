package com.xnotes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.setOutline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.ui.theme.Coming
import com.xnotes.ui.theme.Motion

/**
 * A sheet on its way in or out as far as [c] says: out of its [root], [small] as it starts.
 * It is clipped to [shape] and lifted [height] off what it lies on, [beneath] drawn between the two. While it moves
 * it is one picture: its letters would otherwise be made anew for every size it passes through. [least] is how well
 * it is seen before it starts.
 */
@Composable
internal fun Modifier.arrives(
    c: Coming, shape: Shape, height: Dp, small: Float, least: Float = 0f,
    beneath: Modifier = Modifier, root: () -> TransformOrigin = { TransformOrigin.Center },
): Modifier {
    val shade = floatShade()
    return graphicsLayer {
        val left = 1f - c.along
        alpha = c.seen.coerceAtLeast(least)
        scaleX = 1f - (1f - small) * left
        scaleY = scaleX
        transformOrigin = root()
        // Each part goes faint by itself, so the shade round the sheet is not cut off at its edge.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }.drawWithCache {
        val edge = shape.createOutline(size, layoutDirection, this)
        val sheet = Path().apply { addOutline(edge) }
        val cast = obtainGraphicsLayer().apply {
            record {}
            setOutline(edge)
            shadowElevation = height.toPx()
            ambientShadowColor = shade
            spotShadowColor = shade
        }
        onDrawBehind {
            if (cast.shadowElevation == 0f || c.seen == 0f) return@onDrawBehind
            cast.alpha = c.seen
            // While the sheet can be seen through, its own shade is kept from under it.
            if (c.seen < 1f) clipPath(sheet, ClipOp.Difference) { drawLayer(cast) } else drawLayer(cast)
        }
    }.then(beneath).graphicsLayer {
        this.shape = shape
        clip = true
        compositingStrategy = if (c.settled) CompositingStrategy.Auto else CompositingStrategy.Offscreen
    }
}

/**
 * A panel on its way in or out as far as [c] says: from a little toward its edge, [inset] off which it lies. It goes
 * faint as one, with the room its shade falls in.
 */
internal fun Modifier.slidesIn(c: Coming, inset: PaddingValues = PaddingValues()): Modifier = graphicsLayer {
    translationX = -PANEL_ASIDE.toPx() * (1f - c.along)
    alpha = c.seen
}.layout { measurable, room ->
    val p = measurable.measure(room)
    layout((p.width + PANEL_SHADE.roundToPx()).coerceAtMost(room.maxWidth), p.height) { p.place(0, 0) }
}.padding(inset)

private val PANEL_ASIDE = 48.dp
private val PANEL_SHADE = 40.dp

/** How one page takes another's place: over it where it lies, or from a little aside as a step [DEEPER], and that step back [OUT]. */
internal enum class Turn { NONE, OVER, DEEPER, OUT }

/**
 * The pictures of pages turned between, a new one for each. One taken up again for another page is counted wrongly by
 * Compose (1.11.2), which then lets go of it while a window on its way out still shows it.
 */
private class Pictures(private val from: GraphicsContext) : RememberObserver {
    private val held = mutableListOf<GraphicsLayer>()

    fun fresh(): GraphicsLayer = from.createGraphicsLayer().also { held += it }

    fun keepOnly(one: GraphicsLayer?) {
        held.forEach { if (it !== one) from.releaseGraphicsLayer(it) }
        held.retainAll { it === one }
    }

    override fun onRemembered() = Unit
    override fun onForgotten() = keepOnly(null)
    override fun onAbandoned() = keepOnly(null)
}

/** One page's turn to be shown, drawn into [picture], over or under the picture of the page it takes the place of, [was]. */
@Stable
private class Shown(val turn: Turn, val picture: GraphicsLayer, val was: GraphicsLayer?) {
    val way = Animatable(if (turn == Turn.NONE) 1f else 0f)
    var over by mutableStateOf(turn == Turn.NONE)
}

private class Last<P>(var page: P, var shown: Shown)

/**
 * Shows [page], told from others by its [id], and turns to the next one as [how] says. The next one is there at
 * once, and takes the touches; of the one before it only a picture is left. Lying on a [ground] of its own, a page
 * covers the one under it, which then need not go faint too.
 */
@Composable
internal fun <P> Turning(page: P, id: Any?, how: (from: P, to: P) -> Turn, modifier: Modifier = Modifier, ground: Color = Color.Transparent, content: @Composable (P) -> Unit) {
    val graphics = LocalGraphicsContext.current
    val pictures = remember { Pictures(graphics) }
    val last = remember { arrayOfNulls<Last<P>>(1) }
    val shown = remember(id) { last[0].let { Shown(if (it == null) Turn.NONE else how(it.page, page), pictures.fresh(), it?.shown?.picture) } }
    SideEffect { last[0] = Last(page, shown) }
    LaunchedEffect(shown) {
        if (!shown.over) shown.way.animateTo(1f, if (shown.turn == Turn.OVER) Motion.fade(OVER_MS) else Motion.move(if (shown.turn == Turn.OUT) OUT_MS else DEEPER_MS))
        shown.over = true
        // Nothing of the page before is held on to.
        pictures.keepOnly(shown.picture)
    }
    val covers = ground.alpha == 1f
    val before = Modifier.drawBehind {
        val was = shown.was
        if (shown.over || was == null) return@drawBehind
        val at = shown.way.value
        was.translationX = if (shown.turn == Turn.OUT) BESIDE.toPx() * at else 0f
        was.alpha = if (covers && shown.turn != Turn.OUT) 1f else 1f - at
        drawLayer(was)
    }
    Box(modifier, propagateMinConstraints = true) {
        if (shown.turn != Turn.OUT) Spacer(Modifier.matchParentSize().then(before))
        key(shown) { Box(
            Modifier
                .graphicsLayer {
                    val left = 1f - shown.way.value
                    if (shown.turn == Turn.DEEPER) translationX = BESIDE.toPx() * left
                    if (!covers || shown.turn != Turn.OUT) alpha = 1f - left
                    compositingStrategy = if (shown.over) CompositingStrategy.Auto else CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    val now = shown.picture
                    now.translationX = 0f
                    now.alpha = 1f
                    now.record { this@drawWithContent.drawContent() }
                    drawLayer(now)
                }
                .background(ground),
            propagateMinConstraints = true,
        ) { content(page) } }
        if (shown.turn == Turn.OUT) Spacer(Modifier.matchParentSize().then(before))
    }
}

/** How far aside a deeper page starts, and goes again. */
private val BESIDE = 26.dp

private const val OVER_MS = 120
private const val DEEPER_MS = 180
private const val OUT_MS = 130

/** The turn from a page so deep to another. */
internal fun deeper(from: Int, to: Int): Turn = if (to > from) Turn.DEEPER else if (to < from) Turn.OUT else Turn.NONE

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
        LaunchedEffect(next) { next.way.animateTo(1f, Motion.glide(SLIDE_MS)) }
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

private const val SLIDE_MS = 180

/** Gives under a finger that presses [by], a little smaller than it is. */
@Composable
internal fun Modifier.gives(by: InteractionSource, to: Float = 0.95f): Modifier {
    val down by by.collectIsPressedAsState()
    val size = animateFloatAsState(if (down) to else 1f, Motion.move(140), label = "gives")
    return graphicsLayer { scaleX = size.value; scaleY = size.value }
}
