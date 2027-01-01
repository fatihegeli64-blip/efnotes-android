package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolbarItem
import com.xnotes.ui.theme.barChosen
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import com.xnotes.settings.ToolbarLanding
import com.xnotes.settings.toolbarLanding
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.settings.ToolbarLook
import com.xnotes.settings.ToolbarPosition
import com.xnotes.settings.ToolbarSize
import com.xnotes.ui.glass.GlassSides
import com.xnotes.ui.glass.glass
import com.xnotes.ui.glass.leavesLetByTouches
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/** The toolbar look from Preferences, provided once above both panes. */
val LocalToolbarLook = staticCompositionLocalOf { ToolbarLook() }

/** What every toolbar widget sizes itself by, and which way the bar runs. */
internal data class BarMetrics(
    val button: Dp,
    val circle: Dp,
    val icon: Dp,
    val swatch: Dp,
    val rule: Dp,
    val label: TextUnit,
    val edge: ToolbarPosition = ToolbarPosition.TOP,
) {
    val vertical: Boolean get() = edge.vertical

    /** Across the bar: one button with a little air either side. */
    // Efnotes: taller across, so the pens lie long and the names under the icons have room, on every edge alike.
    val thickness: Dp get() = button + 20.dp

    /** How long a pen's picture is: more than the bar is across, its back end hidden past the bar's own edge. */
    val pen: Dp get() = thickness * 1.625f

    /** How far the armed pen's tip stands out over the page. */
    val reach: Dp get() = thickness * 0.11f

    /** How far short of the page's side of the bar a pen's tip lies. */
    fun penBack(armed: Boolean): Dp = if (armed) -reach else thickness * 0.14f
}

/** The edge across from this one, which a bar on this edge faces. */
internal val ToolbarPosition.opposite: ToolbarPosition
    get() = when (this) {
        ToolbarPosition.TOP -> ToolbarPosition.BOTTOM
        ToolbarPosition.BOTTOM -> ToolbarPosition.TOP
        ToolbarPosition.LEFT -> ToolbarPosition.RIGHT
        ToolbarPosition.RIGHT -> ToolbarPosition.LEFT
    }

/** The arrow pointing at an edge: a bar folds away toward its own, and unfolds toward the opposite one. */
internal fun chevronTo(edge: ToolbarPosition): androidx.compose.ui.graphics.vector.ImageVector = when (edge) {
    ToolbarPosition.TOP -> XnotesIcons.chevronUp
    ToolbarPosition.BOTTOM -> XnotesIcons.chevronDown
    ToolbarPosition.LEFT -> XnotesIcons.chevronLeft
    ToolbarPosition.RIGHT -> XnotesIcons.chevronRight
}

internal fun barMetrics(size: ToolbarSize): BarMetrics = when (size) {
    ToolbarSize.COMPACT -> BarMetrics(38.dp, 32.dp, 20.dp, 24.dp, 26.dp, 12.sp)
    ToolbarSize.REGULAR -> BarMetrics(44.dp, 36.dp, 22.dp, 28.dp, 30.dp, 13.sp)
    ToolbarSize.COMFORTABLE -> BarMetrics(50.dp, 40.dp, 26.dp, 34.dp, 34.dp, 14.sp)
}

internal val LocalBar = staticCompositionLocalOf { barMetrics(ToolbarSize.REGULAR) }

/** Where a menu opens from its anchor; a side rail sets it so its menus open beside the rail. */
internal val LocalMenuOffset = compositionLocalOf { DpOffset.Zero }

/** How far a floating bar sits in from the canvas edge. */
private val FLOAT_MARGIN = 8.dp

/** How far the pill of a folded bar sits in from its edge, and what it and its air take there. */
private val PILL_MARGIN = 10.dp
private val PILL_ACROSS = 40.dp
private val PILL_DEPTH = PILL_MARGIN + PILL_ACROSS

/** What a floating bar covers of the canvas, for overlays that must stay out from under it. */
internal val LocalToolbarCover = compositionLocalOf { PaddingValues(0.dp) }

/**
 * Lays a pane out with its [bar] along the edge it was last put on. The bar, docked as a band or
 * floating as a pill, is handed to [content] to lay over its canvas, and [onCover] learns how many
 * px of each edge (left, top, right, bottom) it covers so the canvas keeps its pages clear of it.
 * [strip] runs along the bottom, over a floating bar or a band docked there, and in a row of its
 * own under a band on any other edge. A long press on the bar lifts it, and [onPlace] hears where it was put down. While
 * [reading], the bar fades off toward its edge, its room goes to the pages and [islands] lie over
 * the canvas in its place, covering nothing. With a [seat], the window draws the bar across the
 * split instead, and the pane only keeps clear of it where it runs. While [hidden] the bar leaves as it does for
 * reading, with no islands in its place.
 */
@Composable
internal fun ColumnScope.ToolbarAround(
    bar: @Composable () -> Unit,
    onCover: (Double, Double, Double, Double) -> Unit,
    onPlace: (ToolbarPosition, floating: Boolean) -> Unit,
    strip: @Composable () -> Unit = {},
    reading: Boolean = false,
    islands: @Composable BoxScope.() -> Unit = {},
    seat: SplitSeat? = null,
    hidden: Boolean = false,
    collapsedPill: (@Composable () -> Unit)? = null,
    content: @Composable (floatingBar: @Composable BoxScope.() -> Unit) -> Unit,
) {
    val look = LocalToolbarLook.current
    val move = remember { ToolbarMove() }
    move.onPlace = onPlace
    val own = seat == null
    // The canvas keeps its view and the panels their state while the bar changes edge around them.
    val latest by rememberUpdatedState(content)
    val body = remember { movableContentOf<@Composable BoxScope.() -> Unit> { floatingBar -> latest(floatingBar) } }
    val thickness = barMetrics(look.size).thickness
    val depth = thickness + FLOAT_MARGIN
    val floats = look.floating && !reading
    val gone = reading || hidden
    val position = look.position
    val under = seat?.under(position) ?: true
    if (seat != null) SideEffect { seat.reportStrip(move.strip) }
    // A docked bar lies over the page as a band, so the pages scroll under it as they do a floating one.
    val px = with(LocalDensity.current) {
        when {
            gone || !under -> 0.0
            look.floating -> depth.toPx().toDouble()
            else -> thickness.toPx().toDouble()
        }
    }
    // A band docked along the bottom keeps the edge, so the strip rides over the page just above it.
    val stripOver = !look.floating && position == ToolbarPosition.BOTTOM
    // A floating strip covers the bottom too, over a bar floating there, as does one riding a bottom band.
    val stripPx = with(LocalDensity.current) {
        when {
            move.strip <= 0 -> 0.0
            floats -> move.strip + FLOAT_MARGIN.toPx().toDouble()
            stripOver -> move.strip.toDouble()
            else -> 0.0
        }
    }
    // Overlays keep clear of the islands along the top as they do of a floating bar.
    val readingCover = PaddingValues(top = ISLAND_MARGIN + barMetrics(look.size).thickness)
    // Overlays keep clear of a folded bar's pill as well, but for the top, where it hangs in the middle, over nothing.
    val pillClear = if (collapsedPill != null && under && position != ToolbarPosition.TOP) PILL_DEPTH else 0.dp
    // Overlays keep clear of the strip too where it lies over the canvas.
    val stripCover = with(LocalDensity.current) { stripPx.toFloat().toDp() }
    SideEffect {
        onCover(
            if (position == ToolbarPosition.LEFT) px else 0.0,
            if (position == ToolbarPosition.TOP) px else 0.0,
            if (position == ToolbarPosition.RIGHT) px else 0.0,
            (if (position == ToolbarPosition.BOTTOM) px else 0.0) + stripPx,
        )
    }
    CompositionLocalProvider(LocalToolbarMove provides move.takeIf { own }) {
        Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { move.area = it }) {
            if (!look.floating) {
                // The band lies over the canvas along its edge.
                val docked: @Composable BoxScope.() -> Unit = {
                    if (own && !gone) Box(Modifier.align(edgeOf(position)).zIndex(1f).leavesLetByTouches()) { bar() }
                    if (stripOver) {
                        Box(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = if (gone) 0.dp else thickness)
                                .onSizeChanged { move.strip = it.height },
                        ) { strip() }
                    }
                    islands()
                }
                CompositionLocalProvider(LocalToolbarCover provides if (reading) readingCover else edgeCover(position, if (under && !hidden) thickness else pillClear, stripCover)) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { body(docked) }
                        // Under a band on any other edge, the strip takes its own row along the bottom.
                        if (!stripOver) Box(Modifier.onSizeChanged { move.strip = it.height }) { strip() }
                    }
                }
            } else {
                val clear = if (under && !hidden) depth else 0.dp
                val cover = when (position) {
                    ToolbarPosition.TOP -> PaddingValues(top = clear)
                    ToolbarPosition.BOTTOM -> PaddingValues(bottom = clear)
                    ToolbarPosition.LEFT -> PaddingValues.Absolute(left = clear)
                    ToolbarPosition.RIGHT -> PaddingValues.Absolute(right = clear)
                }
                CompositionLocalProvider(LocalToolbarCover provides if (reading) readingCover else edgeCover(position, if (under && !hidden) clear else pillClear, stripCover)) {
                    Box(Modifier.fillMaxSize()) {
                        body {
                            if (own && !gone) Box(Modifier.align(edgeOf(position)).padding(FLOAT_MARGIN).leavesLetByTouches()) { bar() }
                            // The strip floats along the bottom of what the bar leaves clear.
                            if (!reading) Box(Modifier.align(Alignment.BottomCenter).padding(cover).padding(FLOAT_MARGIN).onSizeChanged { move.strip = it.height }) { strip() }
                            islands()
                        }
                    }
                }
            }
            if (own) ToolbarLandingMark(move, look.size) { move.strip }
            // Efnotes: folded away, the bar leaves a small pill on its edge to unfold it, over a strip along the bottom.
            if (own && collapsedPill != null) {
                val lift = if (position == ToolbarPosition.BOTTOM) stripCover else 0.dp
                Box(Modifier.align(edgeOf(position)).padding(bottom = lift).padding(PILL_MARGIN).zIndex(3f)) { collapsedPill() }
            }
        }
    }
}

/** Efnotes: the pill a folded bar leaves behind, holding the [tool] in hand; a tap unfolds the bar. */
@Composable
internal fun CollapsedBarPill(tool: Tool, onExpand: () -> Unit) {
    val palette = LocalPalette.current
    val edge = LocalToolbarLook.current.position
    val held: @Composable () -> Unit = {
        val pen = PEN_IMAGES[tool]
        if (pen != null) {
            PenPicture(pen, PILL_PEN, PILL_ACROSS, PILL_PEN_BACK, edge, null, if (edge.vertical) Modifier.size(PILL_ACROSS, PILL_PEN_ROOM) else Modifier.size(PILL_PEN_ROOM, PILL_ACROSS))
        } else {
            ToolbarItem.fromId(tool.id)?.glyph?.let { BarGlyph(it, null, true, palette.barChosen.toComposeColor(), palette.panel.toComposeColor(), 20.dp) }
        }
    }
    val unfold: @Composable () -> Unit = {
        androidx.compose.material3.Icon(
            com.xnotes.ui.icons.BarGlyphs.rest(chevronTo(edge.opposite)), androidx.compose.ui.res.stringResource(com.xnotes.R.string.show_toolbar),
            tint = palette.text.toComposeColor(), modifier = Modifier.size(20.dp),
        )
    }
    val pill = Modifier.barPill().clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onExpand)
    if (edge.vertical) {
        Column(pill.width(PILL_ACROSS).padding(vertical = 14.dp), Arrangement.spacedBy(9.dp), Alignment.CenterHorizontally) { held(); unfold() }
    } else {
        Row(pill.height(PILL_ACROSS).padding(horizontal = 14.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { held(); unfold() }
    }
}

/** The pen in a folded bar's pill: how long it is drawn, how far its tip stays in, and its room along the pill. */
private val PILL_PEN = 104.dp
private val PILL_PEN_BACK = 7.dp
private val PILL_PEN_ROOM = 24.dp

/**
 * The one bar a side-by-side split shares, drawn by the window along its edge across both panes:
 * a band the whole way, or a pill centred on the window. [bar] is the focused pane's, and while
 * [reading] it is put away as a read-only pane's own bar is. It sits over the panes but takes no touch
 * off the bar itself.
 */
@Composable
internal fun SplitToolbar(
    split: SplitBar,
    bar: @Composable () -> Unit,
    reading: Boolean,
    onPlace: (ToolbarPosition, floating: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    collapsedPill: (@Composable () -> Unit)? = null,
) {
    val look = LocalToolbarLook.current
    val move = split.move
    move.onPlace = onPlace
    val position = look.position
    // A rail down a side stops above the strip row of the pane it runs beside.
    val rail = with(LocalDensity.current) { split.stripBeside(position).toDp() }
    CompositionLocalProvider(LocalToolbarMove provides move) {
        Box(modifier.fillMaxSize().onGloballyPositioned { move.area = it }) {
            if (!reading) {
                val inset = if (look.floating) Modifier.padding(FLOAT_MARGIN) else Modifier.padding(bottom = if (position.vertical) rail else 0.dp)
                Box(Modifier.align(edgeOf(position)).then(inset).leavesLetByTouches()) { bar() }
            }
            ToolbarLandingMark(move, look.size) { split.stripBeside(it) }
            // Efnotes: the shared bar folds to the same pill a single pane's does.
            if (collapsedPill != null) Box(Modifier.align(edgeOf(position)).padding(PILL_MARGIN)) { collapsedPill() }
        }
    }
}

/** The bar a side-by-side split shares, and what the window needs of each pane to lay it out. */
internal class SplitBar {
    val move = ToolbarMove()
    private var firstStrip by mutableIntStateOf(0)
    private var secondStrip by mutableIntStateOf(0)

    /** How tall the strip row is in px of the pane a bar docked on [position] runs beside, or 0. */
    fun stripBeside(position: ToolbarPosition): Int = when (position) {
        ToolbarPosition.LEFT -> firstStrip
        ToolbarPosition.RIGHT -> secondStrip
        else -> 0
    }

    internal fun report(first: Boolean, strip: Int) {
        if (first) firstStrip = strip else secondStrip = strip
    }
}

/** A pane's place under a [SplitBar]: the first (left) pane, or the second. */
internal class SplitSeat(val bar: SplitBar, val first: Boolean) {
    /** Whether the bar on [position] runs over this pane: a band along the top or bottom spans both. */
    fun under(position: ToolbarPosition): Boolean = when (position) {
        ToolbarPosition.LEFT -> first
        ToolbarPosition.RIGHT -> !first
        else -> true
    }

    fun reportStrip(strip: Int) = bar.report(first, strip)
}

/** What a bar [depth] deep on [position] and a strip [strip] tall along the bottom cover of the canvas. */
private fun edgeCover(position: ToolbarPosition, depth: Dp, strip: Dp): PaddingValues = when (position) {
    ToolbarPosition.TOP -> PaddingValues.Absolute(top = depth, bottom = strip)
    ToolbarPosition.BOTTOM -> PaddingValues.Absolute(bottom = depth + strip)
    ToolbarPosition.LEFT -> PaddingValues.Absolute(left = depth, bottom = strip)
    ToolbarPosition.RIGHT -> PaddingValues.Absolute(right = depth, bottom = strip)
}

/** Where a bar on [position] sits in its pane. */
private fun edgeOf(position: ToolbarPosition): Alignment = when (position) {
    ToolbarPosition.TOP -> Alignment.TopCenter
    ToolbarPosition.BOTTOM -> Alignment.BottomCenter
    ToolbarPosition.LEFT -> AbsoluteAlignment.CenterLeft
    ToolbarPosition.RIGHT -> AbsoluteAlignment.CenterRight
}

/** A toolbar lifted by a long press and carried to another edge of its pane. */
internal class ToolbarMove {
    /** The pane the bar is carried about, which the finger is placed in. */
    var area: LayoutCoordinates? = null
    var onPlace: (ToolbarPosition, Boolean) -> Unit = { _, _ -> }

    /** How long the bar is when it hugs its tools, in px along its edge. */
    var hug by mutableFloatStateOf(0f)

    /** How tall the strip along the bottom is, docked or floating, in px; 0 while it is hidden. */
    var strip by mutableIntStateOf(0)

    /** Where the bar would land if put down now; null while it rests. */
    var landing by mutableStateOf<ToolbarLanding?>(null)
        private set
    private var from: ToolbarLanding? = null

    fun lift(look: ToolbarLook) {
        from = ToolbarLanding(look.position, look.floating)
        landing = from
    }

    /** The finger is at [at] in [area]; [thickness] is the bar's, and with [density] gives the bands in px. */
    fun carry(at: Offset, thickness: Float, density: Float) {
        val home = from ?: return
        val size = area?.size ?: return
        landing = toolbarLanding(
            at.x, at.y, size.width.toFloat(), size.height.toFloat(), home,
            pull = thickness + PULL_CLEAR_DP * density, push = PUSH_IN_DP * density, other = OTHER_EDGE_DP * density,
        )
    }

    fun drop() {
        val to = landing
        val home = from
        rest()
        if (to != null && to != home) onPlace(to.position, to.floating)
    }

    fun rest() {
        from = null
        landing = null
    }

    private companion object {
        /** A docked bar floats once the finger is this far past its own thickness from the edge. */
        const val PULL_CLEAR_DP = 24f

        /** A floating bar docks once the finger is pushed this near its edge. */
        const val PUSH_IN_DP = 12f

        /** On an edge the bar did not come from, it docks within this of it. */
        const val OTHER_EDGE_DP = 32f
    }
}

/** The move a toolbar's long press drives; null where a bar cannot be carried. */
internal val LocalToolbarMove = staticCompositionLocalOf<ToolbarMove?> { null }

/**
 * The outline of where a carried bar would land: the whole edge docked, or as long as its tools
 * floating. [stripAt] is how tall the strip row is beside a bar docked on an edge.
 */
@Composable
private fun BoxScope.ToolbarLandingMark(move: ToolbarMove, size: ToolbarSize, stripAt: (ToolbarPosition) -> Int) {
    val landing = move.landing ?: return
    val accent = LocalPalette.current.accent.toComposeColor()
    val thickness = barMetrics(size).thickness
    val vertical = landing.position.vertical
    val length = with(LocalDensity.current) { move.hug.toDp() }
    val shape = if (landing.floating) MaterialTheme.shapes.large else RectangleShape
    val frame = when {
        !landing.floating && vertical -> Modifier.fillMaxHeight().width(thickness)
        !landing.floating -> Modifier.fillMaxWidth().height(thickness)
        vertical -> Modifier.padding(FLOAT_MARGIN).height(length).width(thickness)
        else -> Modifier.padding(FLOAT_MARGIN).width(length).height(thickness)
    }
    // A bar docked on another edge stops at the strip docked along the bottom; any other landing has the strip over it.
    val strip = if (landing.floating || landing.position == ToolbarPosition.BOTTOM) 0.dp else with(LocalDensity.current) { stripAt(landing.position).toDp() }
    Box(Modifier.align(edgeOf(landing.position)).padding(bottom = strip).then(frame).background(accent.copy(alpha = 0.22f), shape).border(2.dp, accent, shape))
}

/** A bar's corners: close to a menu's, in step with the corners chosen in Preferences, and a capsule once it is thin. */
@Composable
internal fun barShape(): RoundedCornerShape {
    val window = MaterialTheme.shapes.large.topStart.toPx(Size.Unspecified, LocalDensity.current)
    return remember(window) { RoundedCornerShape(window * 0.93f) }
}

/**
 * The lifted pill a floating toolbar is drawn as, and the smaller bars that float with it. A bar on
 * the edge [pens] lets the tips of its pens stand out over the page; any other keeps to its shape.
 */
@Composable
internal fun Modifier.barPill(pens: ToolbarPosition? = null): Modifier {
    val palette = LocalPalette.current
    val shape = barShape()
    val kept = if (pens == null) Modifier.clip(shape) else Modifier.keptIn(shape, pens)
    if (com.xnotes.ui.glass.glassHere()) return glass(shape).then(kept)
    val line = if (palette.isDark) palette.border.toComposeColor() else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.08f)
    val shade = androidx.compose.ui.graphics.Color.Black.copy(alpha = if (palette.isDark) 1f else 0.7f)
    return shadow(BAR_LIFT, shape, clip = false, ambientColor = shade, spotColor = shade)
        .background(palette.panel.toComposeColor(), shape)
        // Under what the bar holds, so it does not cross a pen standing out over the page.
        .drawWithCache {
            val edge = shape.createOutline(size, layoutDirection, this)
            onDrawBehind { drawOutline(edge, line, style = Stroke(1.dp.toPx())) }
        }
        .then(kept)
}

private val BAR_LIFT = 10.dp

/** Keeps what is drawn inside [shape], but for the pens of a bar on the edge [pens], which may stand out on the page's side, clear of the corners. */
private fun Modifier.keptIn(shape: RoundedCornerShape, pens: ToolbarPosition): Modifier = drawWithCache {
    val corner = minOf(shape.topStart.toPx(size, this), size.minDimension / 2)
    val out = PEN_ROOM.toPx()
    val room = Path().apply {
        addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
        // Begun well inside the bar, so no seam is left along its edge.
        when (pens) {
            ToolbarPosition.TOP -> addRect(Rect(corner, size.height - corner, size.width - corner, size.height + out))
            ToolbarPosition.BOTTOM -> addRect(Rect(corner, -out, size.width - corner, corner))
            ToolbarPosition.LEFT -> addRect(Rect(size.width - corner, corner, size.width + out, size.height - corner))
            ToolbarPosition.RIGHT -> addRect(Rect(-out, corner, corner, size.height - corner))
        }
    }
    onDrawWithContent { clipPath(room) { this@onDrawWithContent.drawContent() } }
}

/** Room past the bar for the tip of a pen, with a little over for one being pressed. */
private val PEN_ROOM = 14.dp

/** Draws only what is over this box, and past it on the page's side of a bar on [edge], where a pen's tip may stand out. */
internal fun Modifier.openToPage(edge: ToolbarPosition): Modifier = drawWithContent {
    val out = PEN_ROOM.toPx()
    clipRect(
        left = if (edge == ToolbarPosition.RIGHT) -out else 0f,
        top = if (edge == ToolbarPosition.BOTTOM) -out else 0f,
        right = size.width + if (edge == ToolbarPosition.LEFT) out else 0f,
        bottom = size.height + if (edge == ToolbarPosition.TOP) out else 0f,
    ) { this@drawWithContent.drawContent() }
}

/** The ends of a bar too long for its edge melt into its [ground], so it shows that more of it follows; one that is all there has none. */
private fun Modifier.meltsAtEnds(run: ScrollState, vertical: Boolean, ground: androidx.compose.ui.graphics.Color): Modifier = drawWithCache {
    val deep = MELT.toPx()
    val long = if (vertical) size.height else size.width
    val clear = ground.copy(alpha = 0f)
    fun melt(from: Float, to: Float) =
        if (vertical) Brush.verticalGradient(0.2f to ground, 1f to clear, startY = from, endY = to)
        else Brush.horizontalGradient(0.2f to ground, 1f to clear, startX = from, endX = to)
    val head = melt(0f, deep)
    val tail = melt(long, long - deep)
    val band = if (vertical) Size(size.width, deep) else Size(deep, size.height)
    val end = if (vertical) Offset(0f, long - deep) else Offset(long - deep, 0f)
    onDrawWithContent {
        drawContent()
        // Read while drawing: a scroll repaints the two ends and composes nothing.
        if (run.value > 0) drawRect(head, Offset.Zero, band)
        if (run.value < run.maxValue) drawRect(tail, end, band)
    }
}

private val MELT = 22.dp

/** Light docks white strips beside white pages, so a hairline on the strip's [side] facing them keeps the two apart. */
@Composable
internal fun Modifier.dockedEdge(side: ToolbarPosition): Modifier {
    val palette = LocalPalette.current
    if (palette.isDark) return this
    val line = palette.border.toComposeColor()
    return drawBehind {
        val w = 1.dp.toPx()
        when (side) {
            ToolbarPosition.TOP -> drawRect(line, Offset.Zero, Size(size.width, w))
            ToolbarPosition.BOTTOM -> drawRect(line, Offset(0f, size.height - w), Size(size.width, w))
            ToolbarPosition.LEFT -> drawRect(line, Offset.Zero, Size(w, size.height))
            ToolbarPosition.RIGHT -> drawRect(line, Offset(size.width - w, 0f), Size(w, size.height))
        }
    }
}

/**
 * A long press on the bar lifts it for [move]; the drag that follows carries it, and it is put down
 * where the finger leaves. Until the press has lasted, a tap, a scroll and a colour pulled off the
 * bar are all left alone.
 */
private fun Modifier.carriesToolbar(move: ToolbarMove, look: ToolbarLook, thickness: Dp): Modifier {
    val where = arrayOfNulls<LayoutCoordinates>(1)
    return this
        .onGloballyPositioned { where[0] = it }
        .pointerInput(move, look) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val slop = viewConfiguration.touchSlop
                val moved = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed || event.changes.size > 1) break
                        if ((change.position - down.position).getDistance() > slop) break
                    }
                }
                // The loop ended before the wait did: the press let go, or went somewhere.
                if (moved != null) return@awaitEachGesture
                fun inArea(p: Offset): Offset? {
                    val bar = where[0]?.takeIf { it.isAttached } ?: return null
                    val area = move.area?.takeIf { it.isAttached } ?: return null
                    return area.localPositionOf(bar, p)
                }
                move.lift(look)
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        // Nothing under the finger may take this press for its own tap or scroll.
                        event.changes.forEach { it.consume() }
                        if (!change.pressed) {
                            move.drop()
                            break
                        }
                        inArea(change.position)?.let { move.carry(it, thickness.toPx(), density) }
                    }
                } finally {
                    move.rest()
                }
            }
        }
}

/** How far a menu opens from the bar it came out of. */
private val MENU_GAP = 9.dp

/** The air before a bar's first tool and after its last, in from its round ends. */
private val BAR_ENDS = 6.dp

/**
 * The strip both toolbars are laid out in: a row along the top or bottom, a column down either
 * side. [content] runs along it, centred while it is short and scrolling once it runs long, and
 * [trailing] stays pinned at the end.
 */
@Composable
internal fun ToolbarFrame(
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val look = LocalToolbarLook.current
    val bar = barMetrics(look.size).copy(edge = look.position)
    val palette = LocalPalette.current
    // Docked, the strip fills its edge; floating, a pill only as long as its tools, up to that edge.
    val inner = look.position.opposite
    val glassy = com.xnotes.ui.glass.glassHere()
    val surface = when {
        look.floating -> Modifier.barPill(pens = look.position)
        glassy -> Modifier.glass(RectangleShape, sides = GlassSides.only(inner), lifted = false)
        else -> Modifier.background(palette.panel.toComposeColor()).dockedEdge(inner)
    }
    val stretch = when {
        look.floating -> Modifier
        bar.vertical -> Modifier.fillMaxHeight()
        else -> Modifier.fillMaxWidth()
    }
    // Material places a menu below its anchor; shifting it one bar across and one button up puts it
    // beside the rail, and on a right rail material mirrors it to the left side on its own. Either way it
    // opens clear of the armed pen's tip.
    val menuOffset = if (bar.vertical) DpOffset(bar.thickness + MENU_GAP, -bar.button) else DpOffset(0.dp, MENU_GAP)
    val tipSide = when (look.position) {
        ToolbarPosition.TOP -> TipSide.BELOW
        ToolbarPosition.BOTTOM -> TipSide.ABOVE
        ToolbarPosition.LEFT -> TipSide.RIGHT
        ToolbarPosition.RIGHT -> TipSide.LEFT
    }
    val move = LocalToolbarMove.current
    // A carried bar fades where it stands, so the mark of where it will land reads over it.
    val carried = if (move?.landing != null) 0.45f else 1f
    val carry = if (move != null) Modifier.carriesToolbar(move, look, bar.thickness).graphicsLayer { alpha = carried } else Modifier
    var tools by remember { mutableIntStateOf(0) }
    var pinned by remember { mutableIntStateOf(0) }
    if (move != null) SideEffect { move.hug = (tools + pinned).toFloat() }
    val run = rememberScrollState()
    // Glass has no colour of its own to melt into.
    val melts = if (glassy) Modifier else Modifier.meltsAtEnds(run, bar.vertical, palette.panel.toComposeColor())
    CompositionLocalProvider(LocalBar provides bar, LocalMenuOffset provides menuOffset, com.xnotes.ui.glass.LocalMenuPointer provides look.position, LocalTipSide provides tipSide) {
        if (bar.vertical) {
            Column(
                stretch.width(bar.thickness).then(carry).then(surface),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier
                        .weight(1f, fill = !look.floating)
                        .then(melts)
                        .verticalScroll(run)
                        .onSizeChanged { tools = it.height }
                        .padding(vertical = BAR_ENDS),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { content() }
                if (trailing != null) Column(Modifier.onSizeChanged { pinned = it.height }, horizontalAlignment = Alignment.CenterHorizontally) { trailing() }
            }
        } else {
            Row(
                stretch.height(bar.thickness).then(carry).then(surface),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f, fill = !look.floating)
                        .then(melts)
                        .horizontalScroll(run)
                        .onSizeChanged { tools = it.width }
                        .padding(horizontal = BAR_ENDS),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) { content() }
                if (trailing != null) Row(Modifier.onSizeChanged { pinned = it.width }, verticalAlignment = Alignment.CenterVertically) { trailing() }
            }
        }
    }
}
