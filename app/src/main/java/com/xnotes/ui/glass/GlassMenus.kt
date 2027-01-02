package com.xnotes.ui.glass

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import com.xnotes.settings.ToolbarPosition
import com.xnotes.ui.Eyedropper
import com.xnotes.ui.arrives
import com.xnotes.ui.openedDensity
import com.xnotes.ui.theme.Coming
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Pace
import com.xnotes.ui.theme.toComposeColor
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.xnotes.ui.glass.LocalPopover
import kotlin.math.roundToInt

/**
 * The menus a pane shows inside its own window instead of as popups, glass or not, so there is one
 * way they open: a popup is a window of its own, which glass could not see the page from. Each is
 * drawn by [GlassMenuLayer] over the pane, in the order opened.
 */
@Stable
class GlassMenus(internal val window: android.view.View) {
    /** In the order opened, those on their way out among them. */
    internal val open = mutableStateListOf<GlassMenuEntry>()

    /** Whether a [GlassMenuLayer] is there for a menu to take its way out on. */
    internal var drawn = false

    /** The one on top that is up. */
    internal fun top(): GlassMenuEntry? = open.lastOrNull { !it.leaving }
}

/** The pane's in-window menus if a menu here can join them: not from a dialog or popup, which are windows of their own. */
@Composable
internal fun reachableMenus(): GlassMenus? = LocalGlassMenus.current?.takeIf { it.window === androidx.compose.ui.platform.LocalView.current }

/** The pane's in-window menus, or null where menus stay popups (the infinite canvas). */
val LocalGlassMenus = staticCompositionLocalOf<GlassMenus?> { null }

/** The shape a button here takes while the menu it opened is up, null where it shows nothing: it stays pressed. */
internal val LocalMenuMark = staticCompositionLocalOf<Shape?> { null }

/** The edge the bar lies on whose button a menu opens from: it opens clear of the bar and points back at the button. Null where a menu just hangs off what it is in. */
internal val LocalMenuPointer = staticCompositionLocalOf<ToolbarPosition?> { null }

/** Whether a menu opened here is a tool's own small one, which has less of a way out of its button. */
internal val LocalPopover = staticCompositionLocalOf { false }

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
    var points by mutableStateOf<ToolbarPosition?>(null)

    /** Where the arrow of one that [points] stands, as it was last laid out. */
    var arrow by mutableStateOf<PointedPlace?>(null)

    /** Where it comes out of: the middle of what opened it, as parts of the sheet's own size from its corner. */
    var root by mutableStateOf(TransformOrigin(0f, 0f))
    var popover by mutableStateOf(false)
    var coming by mutableStateOf(Coming())

    /** Closed by its caller, it goes back into what it came out of; until then it only shows what it last held. */
    var leaving by mutableStateOf(false)

    /** Closed by a touch that went on to the page, it is gone at once: nothing moves over a line being drawn. */
    var atOnce = false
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
    val points = LocalMenuPointer.current
    val popover = LocalPopover.current
    SideEffect {
        entry.popover = popover
        entry.mark = mark
        entry.points = points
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
        if (entry !in menus.open) {
            entry.coming = Coming()
            menus.open.add(entry)
        }
        entry.atOnce = false
        onDispose { if (entry.atOnce || !menus.drawn || Eyedropper.target != null) menus.open.remove(entry) else entry.leaving = true }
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
        fun top() = menus.top()?.takeIf { !it.pinned }
        PenPasses({ top() != null }, { writing.value() }, { passes ->
            if (passes) menus.open.removeAll { it.leaving }
        }) { down, passes ->
            val entry = top() ?: return@PenPasses
            // On the button it came out of, going on would open it again.
            val onButton = entry.anchor?.let { a -> host?.takeIf { it.isAttached }?.localToWindow(down.position)?.let(a::contains) } == true
            if (passes) Press.letByAt = down.uptimeMillis
            if (passes) menus.open.forEach { it.atOnce = true }
            if (passes && !onButton) written.value(down.uptimeMillis) else down.consume()
            entry.onDismiss()
        }
    }
    DisposableEffect(menus) {
        menus.drawn = true
        onDispose {
            menus.drawn = false
            menus.open.removeAll { it.leaving }
        }
    }
    Box(modifier.fillMaxSize().onGloballyPositioned { host = it }.then(passes.layer)) {
        menus.top()?.let { top -> BackHandler(enabled = !top.pinned) { top.onDismiss() } }
        val first = open.firstOrNull { !it.leaving }
        for (entry in open) key(entry) {
            LaunchedEffect(entry.leaving) {
                entry.coming.move(!entry.leaving, if (entry.popover) Pace.POPOVER else Pace.MENU)
                if (entry.leaving) menus.open.remove(entry)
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

/** How small a menu is as it leaves its button, and a tool's own small one. */
private const val SPROUT = 0.55f
private const val SPROUT_POPOVER = 0.8f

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
            translate(at.x, at.y) { drawOutline(shape.createOutline(r.size, layoutDirection, this), accent, alpha = 0.13f * entry.coming.seen) }
        },
    )
}

private val MARK_MOST = 76.dp

@Composable
private fun GlassMenuSheet(entry: GlassMenuEntry, host: LayoutCoordinates?, touch: Modifier) {
    val locals = entry.locals ?: return
    val shape = MaterialTheme.shapes.large
    val density = LocalDensity.current
    // Inside, everything is smaller than on the screen it lies on.
    val inner = openedDensity()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val glassy = glassHere()
    // Out of its button: glass where the page passes under it; otherwise a solid sheet, its arrow standing out of the side toward its button.
    val small = if (entry.popover) SPROUT_POPOVER else SPROUT
    val sheet = if (glassy) Modifier.graphicsLayer {
        alpha = entry.coming.seen
        transformOrigin = entry.root
        scaleX = small + (1f - small) * entry.coming.along
        scaleY = scaleX
    }.glass(shape, sheet = true).clip(shape)
    else Modifier.arrives(entry.coming, shape, 16.dp, small, beneath = Modifier.drawBehind { entry.arrow?.let { menuArrow(it, entry.container) } }) { entry.root }.background(entry.container)
    CompositionLocalProvider(locals) {
        CompositionLocalProvider(LocalOnGlass provides glassy, LocalDensity provides inner) {
            Box(
                Modifier
                    .placeBy(
                        entry, host, density.run { EDGE.roundToPx() }, rtl, if (glassy) 0 else inner.run { ARROW.roundToPx() },
                        // Past the round corner, and then half the arrow's own foot.
                        (shape.topStart.toPx(Size.Unspecified, inner) + inner.run { ARROW.toPx() }).roundToInt(),
                    )
                    .then(sheet)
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

/** How far the arrow of a menu stands out of it, and the square it is a corner of. */
private val ARROW = 10.dp
private val ARROW_SQUARE = 26.dp

private fun DrawScope.menuArrow(at: PointedPlace, fill: Color) {
    val side = ARROW_SQUARE.toPx()
    val round = CornerRadius(5.dp.toPx())
    // The square's middle, as far in that its rounded corner ends [ARROW] out.
    val deep = side * 0.7071f - round.x * 0.4142f - ARROW.toPx()
    val c = when (at.edge) {
        ToolbarPosition.TOP -> Offset(at.tip.toFloat(), deep)
        ToolbarPosition.BOTTOM -> Offset(at.tip.toFloat(), size.height - deep)
        ToolbarPosition.LEFT -> Offset(deep, at.tip.toFloat())
        ToolbarPosition.RIGHT -> Offset(size.width - deep, at.tip.toFloat())
    }
    rotate(45f, c) {
        for (out in 2 downTo 1) {
            val o = out * 1.dp.toPx()
            drawRoundRect(Color.Black, Offset(c.x - side / 2 - o, c.y - side / 2 - o), Size(side + 2 * o, side + 2 * o), CornerRadius(round.x + o), alpha = 0.03f)
        }
        drawRoundRect(fill, Offset(c.x - side / 2, c.y - side / 2), Size(side, side), round)
    }
}

/** Where a menu that points at its button lies, on which [edge] of it the arrow stands, and how far along that the [tip] is. */
internal class PointedPlace(val x: Int, val y: Int, val edge: ToolbarPosition, val tip: Int)

/**
 * Where a menu [w] by [h] lies that points at the button [at] of a bar on [edge]: [dx] or [dy] off the bar, its
 * middle on the button's as far as the pane [paneW] by [paneH] lets it keep [margin] in, its arrow at least
 * [keep] from its corners. One with no room on its side of a bar along the top or bottom goes to the other.
 */
internal fun pointedPlace(edge: ToolbarPosition, at: Rect, w: Int, h: Int, dx: Int, dy: Int, paneW: Int, paneH: Int, margin: Int, keep: Int): PointedPlace {
    fun within(middle: Float, long: Int, pane: Int) = (middle.roundToInt() - long / 2).coerceIn(margin, (pane - margin - long).coerceAtLeast(margin))
    fun tip(middle: Float, from: Int, long: Int) = (middle.roundToInt() - from).coerceIn(minOf(keep, long / 2), maxOf(long - keep, long / 2))
    if (edge.vertical) {
        val x = if (edge == ToolbarPosition.LEFT) at.left.roundToInt() + dx else at.right.roundToInt() - dx - w
        val y = within(at.center.y, h, paneH)
        return PointedPlace(x.coerceIn(margin, (paneW - margin - w).coerceAtLeast(margin)), y, edge, tip(at.center.y, y, h))
    }
    val below = at.bottom.roundToInt() + dy
    val above = at.top.roundToInt() - dy - h
    val fitsBelow = below + h <= paneH - margin
    val down = if (edge == ToolbarPosition.TOP) fitsBelow || above < margin else above < margin && fitsBelow
    val x = within(at.center.x, w, paneW)
    val y = if (down) below.coerceAtMost((paneH - margin - h).coerceAtLeast(margin)) else above.coerceAtLeast(margin)
    return PointedPlace(x, y, if (down) ToolbarPosition.TOP else ToolbarPosition.BOTTOM, tip(at.center.x, x, w))
}

/**
 * Places the sheet as material places a dropdown: under its anchor's start edge, moved by the
 * entry's offset, above the anchor when there is no room below, and kept inside the pane. One that
 * points at its button goes where [pointedPlace] says.
 */
private fun Modifier.placeBy(entry: GlassMenuEntry, host: LayoutCoordinates?, edge: Int, rtl: Boolean, arrow: Int, keep: Int): Modifier = layout { measurable, constraints ->
    val area = host?.takeIf { it.isAttached }
    val w = area?.size?.width ?: constraints.maxWidth
    val h = area?.size?.height ?: constraints.maxHeight
    val a = entry.anchor?.let { r -> area?.let { Rect(it.windowToLocal(r.topLeft), it.windowToLocal(r.bottomRight)) } }
    val dx = entry.offset.x.roundToPx()
    val dy = entry.offset.y.roundToPx()
    val points = entry.points.takeIf { a != null }
    val room = if (points == null || points.vertical) h - 2 * edge
    else maxOf(h - edge - a!!.bottom.roundToInt() - dy - arrow, a.top.roundToInt() - dy - arrow - edge)
    val p = measurable.measure(Constraints(maxWidth = (w - 2 * edge).coerceAtLeast(0), maxHeight = room.coerceAtLeast(0)))
    if (points != null) {
        val at = pointedPlace(points, a!!, p.width, p.height, dx + arrow, dy + arrow, w, h, edge, keep)
        if (p.width > 0 && p.height > 0) entry.root = menuRoot(a, at.x, at.y, p.width, p.height, 48.dp.toPx())
        return@layout layout(constraints.maxWidth, constraints.maxHeight) {
            entry.arrow = at
            p.place(at.x, at.y)
        }
    }
    val x = if (a == null) edge else menuX(a.left.roundToInt(), a.right.roundToInt(), p.width, dx, w, edge, rtl)
    var y = if (a == null) edge else a.bottom.roundToInt() + dy
    if (a != null && y + p.height > h - edge) {
        val above = a.top.roundToInt() - dy - p.height
        y = if (above >= edge) above else h - edge - p.height
    }
    y = y.coerceAtLeast(edge)
    if (a != null && p.width > 0 && p.height > 0) entry.root = menuRoot(a, x, y, p.width, p.height, 48.dp.toPx())
    layout(constraints.maxWidth, constraints.maxHeight) { p.place(x, y) }
}

/**
 * What a menu [w] by [h] laid at [x] and [y] grows out of, as parts of its size: the middle of a button, or off a
 * wider anchor, a row or a page, the part of it nearest, no further off than [near].
 */
internal fun menuRoot(anchor: Rect, x: Int, y: Int, w: Int, h: Int, near: Float): TransformOrigin = TransformOrigin(
    (anchor.center.x.coerceIn(x - near, x + w + near) - x) / w,
    (anchor.center.y.coerceIn(y - near, y + h + near) - y) / h,
)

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
