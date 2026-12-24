package com.xnotes.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.toComposeColor
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The menus a pane shows inside its own window instead of as popups, glass or not, so there is one
 * way they open: a popup is a window of its own, which glass could not see the page from. Each is
 * drawn by [GlassMenuLayer] over the pane, in the order opened.
 */
@Stable
class GlassMenus(internal val window: android.view.View) {
    internal val open = mutableStateListOf<GlassMenuEntry>()
}

/** The pane's in-window menus if a menu here can join them: not from a dialog or popup, which are windows of their own. */
@Composable
internal fun reachableMenus(): GlassMenus? = LocalGlassMenus.current?.takeIf { it.window === androidx.compose.ui.platform.LocalView.current }

/** The pane's in-window menus, or null where menus stay popups (the infinite canvas). */
val LocalGlassMenus = staticCompositionLocalOf<GlassMenus?> { null }

/** The shape a button here takes while the menu it opened is up, null where it shows nothing: it stays pressed. */
internal val LocalMenuMark = staticCompositionLocalOf<Shape?> { null }

/** A window's own menus: everything in [content] opens its menus in one layer over it, all of them the same way. */
@Composable
internal fun MenuHost(modifier: Modifier = Modifier, mark: Shape? = null, content: @Composable BoxScope.() -> Unit) {
    val window = androidx.compose.ui.platform.LocalView.current
    val menus = remember(window) { GlassMenus(window) }
    // No page passes under a window's menus, so they are solid sheets.
    CompositionLocalProvider(LocalGlassMenus provides menus, LocalGlassBackdrop provides null, LocalOnGlass provides false, LocalMenuMark provides mark) {
        Box(modifier) {
            content()
            GlassMenuLayer(menus, Modifier.matchParentSize().imePadding())
        }
    }
}

/** Whether this is drawn on a glass menu, where cards are faint plates instead of solid fills. */
val LocalOnGlass = staticCompositionLocalOf { false }

/** One open menu: what opened it, where, and what it holds, all as its caller last composed them. */
@Stable
internal class GlassMenuEntry {
    var anchor by mutableStateOf<Rect?>(null)
    var offset by mutableStateOf(DpOffset.Zero)
    var locals by mutableStateOf<CompositionLocalContext?>(null)
    var onDismiss by mutableStateOf({})
    var container by mutableStateOf(Color.Unspecified)
    var modifier by mutableStateOf<Modifier>(Modifier)
    var content by mutableStateOf<@Composable ColumnScope.() -> Unit>({})
    var pinned by mutableStateOf(false)
    var mark by mutableStateOf<Shape?>(null)

    /** Closed by its caller, it goes back into what it came out of; until then it only shows what it last held. */
    var leaving by mutableStateOf(false)

    /** Where it comes out of: the middle of what opened it, as parts of the sheet's own size from its corner. */
    var root by mutableStateOf(TransformOrigin(0f, 0f))
    val grown = Animatable(0f)
    val seen = Animatable(0f)
}

/**
 * A menu over the pane's page, opened from the layout it is called in, as material's dropdown is.
 * The caller's composition locals come along, so the content reads its theme and settings as it
 * would in a popup.
 */
@Composable
internal fun GlassMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    offset: DpOffset,
    menus: GlassMenus,
    container: Color,
    pinned: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val entry = remember { GlassMenuEntry() }
    // A box of no size beside the content reads the bounds of the layout the menu hangs off.
    Box(Modifier.onGloballyPositioned { c -> entry.anchor = (c.parentLayoutCoordinates ?: c).boundsInWindow() })
    if (!expanded) return
    val locals = currentCompositionLocalContext
    val mark = LocalMenuMark.current
    SideEffect {
        entry.mark = mark
        entry.offset = offset
        entry.locals = locals
        entry.onDismiss = onDismissRequest
        entry.container = container
        entry.modifier = modifier
        entry.content = content
        entry.pinned = pinned
    }
    DisposableEffect(menus, entry) {
        entry.leaving = false
        // On its way out still, it turns back.
        if (entry !in menus.open) menus.open.add(entry)
        onDispose { entry.leaving = true }
    }
}

/** How far a menu keeps in from the pane's edges. */
private val EDGE = 8.dp

/**
 * Draws [menus] over the pane, each beside what opened it, closed by a touch outside it or Back.
 * Over a page, a touch that [writes] there goes on to it as well, and [onWrite] hears when it
 * went down, on the clock touches carry (see [PenPasses]).
 */
@Composable
fun GlassMenuLayer(menus: GlassMenus, modifier: Modifier = Modifier, writes: () -> Boolean = { false }, onWrite: (Long) -> Unit = {}) {
    val open = menus.open
    var host by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val writing = rememberUpdatedState(writes)
    val written = rememberUpdatedState(onWrite)
    val passes = remember(menus) {
        fun top() = menus.open.lastOrNull { !it.leaving }?.takeIf { !it.pinned }
        PenPasses({ top() != null }, { writing.value() }) { down, passes ->
            val entry = top() ?: return@PenPasses
            // On the button it came out of, going on would open it again.
            val onButton = entry.anchor?.let { a -> host?.takeIf { it.isAttached }?.localToWindow(down.position)?.let(a::contains) } == true
            if (passes) Press.letByAt = down.uptimeMillis
            if (passes && !onButton) written.value(down.uptimeMillis) else down.consume()
            entry.onDismiss()
        }
    }
    Box(modifier.fillMaxSize().onGloballyPositioned { host = it }.then(passes.layer)) {
        val top = open.lastOrNull { !it.leaving }
        if (open.isNotEmpty()) BackHandler(enabled = top != null && !top.pinned) { top?.onDismiss?.invoke() }
        val first = open.firstOrNull { !it.leaving }
        for (entry in open) key(entry) {
            LaunchedEffect(entry.leaving) {
                val out = entry.leaving
                coroutineScope {
                    launch { entry.seen.animateTo(if (out) 0f else 1f, tween(if (out) 80 else 70, if (out) CLOSE_MS - 80 else 0, LinearEasing)) }
                    launch { entry.grown.animateTo(if (out) 0f else 1f, tween(if (out) CLOSE_MS else Motion.MEDIUM, easing = Motion.curve)) }
                }
                if (out) menus.open.remove(entry)
            }
            entry.mark?.let { PressedMark(entry, it, host) }
            // A touch off a menu closes it and goes no further, as it would off a popup: not to a menu
            // under it either.
            if (entry !== first && !entry.pinned && !entry.leaving) Box(
                Modifier.fillMaxSize().then(passes.menu).pointerInput(entry) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        entry.onDismiss()
                    }
                },
            )
            GlassMenuSheet(entry, host, passes.menu)
        }
    }
}

/** How long a menu takes to go back into its button. */
private const val CLOSE_MS = 150

/** How small a menu is as it leaves its button. */
private const val SPROUT = 0.55f

/** The button a menu came out of, still pressed while it is up. Only a button: a menu off a whole row or a page marks nothing. */
@Composable
private fun PressedMark(entry: GlassMenuEntry, shape: Shape, host: LayoutCoordinates?) {
    val accent = LocalPalette.current.accent.toComposeColor()
    Box(
        Modifier.fillMaxSize().drawBehind {
            val area = host?.takeIf { it.isAttached } ?: return@drawBehind
            val r = entry.anchor ?: return@drawBehind
            if (r.width > MARK_MOST.toPx() || r.height > MARK_MOST.toPx() || r.isEmpty) return@drawBehind
            val at = area.windowToLocal(r.topLeft)
            translate(at.x, at.y) { drawOutline(shape.createOutline(r.size, layoutDirection, this), accent, alpha = 0.13f * entry.seen.value) }
        },
    )
}

private val MARK_MOST = 76.dp

@Composable
private fun GlassMenuSheet(entry: GlassMenuEntry, host: LayoutCoordinates?, touch: Modifier) {
    val locals = entry.locals ?: return
    val shape = MaterialTheme.shapes.large
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val glassy = glassHere()
    val edge = LocalPalette.current.border.toComposeColor()
    // Glass where the page passes under it; otherwise the solid sheet a popup menu had.
    val sheet = if (glassy) Modifier.glass(shape, sheet = true) else Modifier.shadow(6.dp, shape).background(entry.container, shape).border(1.dp, edge, shape)
    CompositionLocalProvider(locals) {
        CompositionLocalProvider(LocalOnGlass provides glassy) {
            Box(
                Modifier
                    .placeBy(entry, host, density.run { EDGE.roundToPx() }, rtl)
                    .graphicsLayer {
                        alpha = entry.seen.value
                        transformOrigin = entry.root
                        scaleX = SPROUT + (1f - SPROUT) * entry.grown.value
                        scaleY = scaleX
                    }
                    .then(sheet)
                    .clip(shape)
                    .then(if (entry.leaving) Modifier else touch)
                    // What it is about may be gone by the time it goes back, so it leaves as a picture.
                    .keepsake(entry.leaving),
            ) {
                // All of it goes at once, the column that scrolls included: left behind without its rows
                // that would draw itself again, empty, in the picture kept of it.
                if (!entry.leaving) Column(
                    entry.modifier
                        // As material's dropdown does: as wide as the widest row, so rows that fill the width stop there.
                        .width(IntrinsicSize.Max)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                ) { entry.content(this) }
            }
        }
    }
}

/**
 * Places the sheet as material places a dropdown: under its anchor's start edge, moved by the
 * entry's offset, above the anchor when there is no room below, and kept inside the pane.
 */
private fun Modifier.placeBy(entry: GlassMenuEntry, host: LayoutCoordinates?, edge: Int, rtl: Boolean): Modifier = layout { measurable, constraints ->
    val area = host?.takeIf { it.isAttached }
    val w = area?.size?.width ?: constraints.maxWidth
    val h = area?.size?.height ?: constraints.maxHeight
    val p = measurable.measure(Constraints(maxWidth = (w - 2 * edge).coerceAtLeast(0), maxHeight = (h - 2 * edge).coerceAtLeast(0)))
    val a = entry.anchor?.let { r -> area?.let { Rect(it.windowToLocal(r.topLeft), it.windowToLocal(r.bottomRight)) } }
    val dy = entry.offset.y.roundToPx()
    val x = if (a == null) edge else menuX(a.left.roundToInt(), a.right.roundToInt(), p.width, entry.offset.x.roundToPx(), w, edge, rtl)
    var y = if (a == null) edge else a.bottom.roundToInt() + dy
    if (a != null && y + p.height > h - edge) {
        val above = a.top.roundToInt() - dy - p.height
        y = if (above >= edge) above else h - edge - p.height
    }
    y = y.coerceAtLeast(edge)
    if (a != null && p.width > 0 && p.height > 0) {
        // Out of the middle of a button; off a wider anchor, a row or a page, out of the part of it nearest.
        val near = 48.dp.toPx()
        entry.root = TransformOrigin(
            (a.center.x.coerceIn(x - near, x + p.width + near) - x) / p.width,
            (a.center.y.coerceIn(y - near, y + p.height + near) - y) / p.height,
        )
    }
    layout(constraints.maxWidth, constraints.maxHeight) { p.place(x, y) }
}

/**
 * Where a menu [width] wide starts across a pane [pane] wide, off an anchor from [left] to [right]
 * and moved [dx] away from the anchor's start edge. One moved clear past its anchor, as a side
 * rail's is, goes to the anchor's other side when this one has no room, so it never lies over the rail.
 */
internal fun menuX(left: Int, right: Int, width: Int, dx: Int, pane: Int, edge: Int, rtl: Boolean): Int {
    val last = (pane - edge - width).coerceAtLeast(edge)
    val near = if (rtl) right - width - dx else left + dx
    if (near in edge..last) return near
    val far = if (rtl) left + dx else right - dx - width
    if (dx >= right - left && far in edge..last) return far
    return near.coerceIn(edge, last)
}
