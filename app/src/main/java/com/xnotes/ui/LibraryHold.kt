package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.settings.ExplorerLayout
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Efnotes: what a held finger has taken off the shelf. With [menu] it stands lifted over the dimmed library,
 * its menu beside it; once the finger moves on it is [carried], alone or with everything picked, until it is
 * let go over a folder or falls back into its place. [frame] is where it stands in the window, null when that is
 * not known; [covers] is whether that is a cover, which can be lifted, and not a row. [grab] is where the finger took it.
 */
@Stable
internal class Held(val entry: BrowseEntry, val frame: Rect?, val covers: Boolean, val menu: Boolean, val grab: Offset = Offset.Zero) {
    /** Up until its menu is left; then it settles back. */
    var up by mutableStateOf(true)
    var carried by mutableStateOf<List<BrowseEntry>>(emptyList())
    /** The finger's way since it took hold. */
    var shift by mutableStateOf(Offset.Zero)
    /** The folder it goes into, once let go over one. */
    var into by mutableStateOf<Rect?>(null)
    val lift = Animatable(0f)
    val carry = Animatable(0f)
    val sink = Animatable(0f)

    /** How much of [e]'s own cover is left on the shelf: none under the lifted one, a trace while it is away. */
    fun leaves(e: BrowseEntry): Float = when {
        !covers || frame == null -> 1f
        e.documentUri == entry.documentUri -> 0.28f * carry.value
        carried.any { it.documentUri == e.documentUri } -> 1f - 0.72f * carry.value
        else -> 1f
    }

    /** Let go over [folder]: into it. */
    suspend fun drop(folder: Rect) {
        into = folder
        sink.animateTo(1f, Motion.medium())
    }

    /** Let go over nothing: back to its place. */
    suspend fun fallBack() = coroutineScope {
        val from = shift
        launch { carry.animateTo(0f, Motion.medium()) }
        launch { lift.animateTo(0f, Motion.medium()) }
        Animatable(1f).animateTo(0f, Motion.medium()) { shift = from * value }
        Unit
    }
}

/** How far a lifted cover stands out, and the one under a finger that has only pressed. */
internal const val LIFTED = 1.045f
internal const val PRESSED = 0.965f

private val HOLD_MENU = 264.dp
private val HOLD_GAP = 22.dp
private val HOLD_EDGE = 12.dp

/**
 * Where the menu of a cover from [left] to [right] starts across a window [window] wide, and whether it hangs
 * to the right of it: on the side that has the room, the right first; over the cover's far half when neither has.
 */
internal fun holdMenuX(left: Float, right: Float, width: Float, gap: Float, edge: Float, window: Float): Pair<Float, Boolean> = when {
    right + gap + width <= window - edge -> right + gap to true
    left - gap - width >= edge -> left - gap - width to false
    left + right < window -> (window - edge - width).coerceAtLeast(edge) to true
    else -> edge to false
}

/** The window's size in pixels; the screen's until the window says. */
@Composable
internal fun windowSize(): IntSize {
    val own = LocalWindowInfo.current.containerSize
    if (own.width > 0 && own.height > 0) return own
    val screen = LocalConfiguration.current
    return with(LocalDensity.current) { IntSize(screen.screenWidthDp.dp.roundToPx(), screen.screenHeightDp.dp.roundToPx()) }
}

/** Lays this over the whole window, whatever pane it is called in. */
internal fun Modifier.overWindow(width: Int, height: Int): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(Constraints.fixed(width, height))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val at = coordinates?.positionInWindow() ?: Offset.Zero
        p.place(-at.x.roundToInt(), -at.y.roundToInt())
    }
}

/** Draws [held] over the library: the dim, the cover off its shelf (or the pile being carried), and its menu. */
@Composable
internal fun HoldLayer(b: ExplorerBody, held: Held, over: Boolean, onDismiss: () -> Unit, onGone: () -> Unit) {
    val window = windowSize()
    val density = LocalDensity.current
    val carrying = held.carried.isNotEmpty()
    LaunchedEffect(held, held.up, carrying) {
        when {
            carrying -> { held.lift.snapTo(1f); held.carry.animateTo(1f, Motion.medium(out = true)) }
            held.up -> held.lift.animateTo(1f, Motion.medium())
            else -> {
                held.lift.animateTo(0f, Motion.medium(out = true))
                onGone()
            }
        }
    }
    BackHandler(enabled = held.menu && held.up && !carrying, onBack = onDismiss)
    val hole = with(density) { 12.dp.toPx() }
    Box(Modifier.overWindow(window.width, window.height)) {
        if (held.menu) Box(
            Modifier.fillMaxSize()
                .drawBehind {
                    val a = held.lift.value * (1f - held.carry.value)
                    if (a <= 0f) return@drawBehind
                    // A row has no cover to lift, so the dim leaves it bare instead.
                    val row = held.frame?.takeIf { !held.covers }
                    val veil = Path().apply {
                        addRect(Rect(Offset.Zero, size))
                        if (row != null) { addRoundRect(RoundRect(row, CornerRadius(hole))); fillType = PathFillType.EvenOdd }
                    }
                    drawPath(veil, Color(0xFF261622).copy(alpha = 0.36f * a))
                }
                .then(
                    if (!held.up || carrying) Modifier else Modifier.pointerInput(held) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false).consume()
                            onDismiss()
                        }
                    },
                ),
        )
        val cover = if (held.covers) held.frame else if (!carrying) null else with(density) {
            // A row has no cover of its own to carry, so a small one comes up under the finger.
            Rect(held.grab.x - 55.dp.toPx(), held.grab.y - 77.dp.toPx(), held.grab.x + 55.dp.toPx(), held.grab.y + 77.dp.toPx())
        }
        if (cover != null) LiftedCover(b, held, over, cover)
        if (held.menu) HoldMenu(b, held, window.width.toFloat(), window.height.toFloat(), onDismiss)
    }
}

/** Whether a layout stands its files up as covers, which can be lifted off their shelf. */
internal val ExplorerLayout.showsCovers: Boolean get() = this == ExplorerLayout.GALLERY || this == ExplorerLayout.GRID

/** The cover itself, off the shelf: lifted a little by its menu, smaller under a carrying finger so the folder below shows. */
@Composable
private fun LiftedCover(b: ExplorerBody, held: Held, over: Boolean, frame: Rect) {
    val density = LocalDensity.current
    val size = with(density) { Modifier.size(frame.width.toDp(), frame.height.toDp()) }
    val near = remember(held) { Animatable(0f) }
    LaunchedEffect(over) { near.animateTo(if (over) 1f else 0f, Motion.small()) }
    val pile = held.carried.filter { it.documentUri != held.entry.documentUri }.take(2)
    Box(
        Modifier
            .graphicsLayer {
                val lift = held.lift.value
                val carry = held.carry.value
                val sink = held.sink.value
                val from = if (held.up) PRESSED else 1f
                val still = from + (LIFTED - from) * lift
                val away = 0.80f - 0.14f * near.value
                val s = (still + (away - still) * carry) * (1f - 0.8f * sink)
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin.Center
                val goal = held.into
                var x = frame.left + held.shift.x
                var y = frame.top + held.shift.y
                if (goal != null) {
                    x += (goal.center.x - frame.width / 2f - x) * sink
                    y += (goal.center.y - frame.height / 2f - y) * sink
                }
                translationX = x
                translationY = y
                alpha = (1f - ((sink - 0.45f) / 0.55f).coerceIn(0f, 1f)) * (if (held.covers) 1f else carry)
            },
    ) {
        val soft = RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 12.dp, bottomEnd = 12.dp)
        pile.reversed().forEachIndexed { i, e ->
            val step = 9.dp * (pile.size - i)
            Box(Modifier.graphicsLayer { translationX = step.toPx() * held.carry.value; translationY = step.toPx() * held.carry.value; alpha = held.carry.value }) {
                EntryCover(b, e, size.shadow(8.dp, soft), marks = false)
            }
        }
        // Its shadow falls further the higher it stands.
        Box(size.graphicsLayer { shadowElevation = 22.dp.toPx() * held.lift.value; shape = soft; clip = false })
        EntryCover(b, held.entry, size, marks = held.carried.size < 2)
        if (held.carried.size > 1) {
            val palette = LocalPalette.current
            Box(
                Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp).clip(CircleShape).background(palette.accent.toComposeColor()),
                contentAlignment = Alignment.Center,
            ) { Text("${held.carried.size}", color = palette.onAccent.toComposeColor(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun HoldMenu(b: ExplorerBody, held: Held, windowW: Float, windowH: Float, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    val density = LocalDensity.current
    val shape = MaterialTheme.shapes.large
    val edge = with(density) { HOLD_EDGE.toPx() }
    val width = with(density) { minOf(HOLD_MENU.toPx(), windowW - 2 * edge) }
    val (x, onRight) = remember(held, windowW) {
        val f = held.frame
        if (f == null || f.width > windowW * 0.6f) (windowW - width) / 2f to true
        else holdMenuX(f.left, f.right, width, with(density) { HOLD_GAP.toPx() }, edge, windowW)
    }
    val open = held.up && held.carried.isEmpty()
    val show = remember(held) { Animatable(0f) }
    LaunchedEffect(open) { show.animateTo(if (open) 1f else 0f, if (open) Motion.medium() else Motion.small()) }
    Column(
        Modifier
            .layout { measurable, constraints ->
                val p = measurable.measure(Constraints(minWidth = width.roundToInt(), maxWidth = width.roundToInt(), maxHeight = (windowH - 2 * edge).roundToInt().coerceAtLeast(0)))
                val f = held.frame
                val top = when {
                    f == null -> (windowH - p.height) / 2f
                    // Beside a cover it starts with it; a row keeps its menu under it, or over it.
                    f.width <= windowW * 0.6f -> f.top
                    f.bottom + edge + p.height <= windowH - edge -> f.bottom + edge
                    else -> f.top - edge - p.height
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    p.place(x.roundToInt(), top.coerceIn(edge, (windowH - edge - p.height).coerceAtLeast(edge)).roundToInt())
                }
            }
            .graphicsLayer {
                transformOrigin = TransformOrigin(if (onRight) 0f else 1f, 0.12f)
                val s = 0.86f + 0.14f * show.value
                scaleX = s
                scaleY = s
                alpha = (show.value * 1.6f).coerceAtMost(1f)
            }
            .shadow(14.dp, shape)
            .background(palette.menuBg.toComposeColor(), shape)
            .border(1.dp, palette.border.toComposeColor(), shape)
            .clip(shape)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
    ) {
        EntryMenuRows(b, held.entry, onDismiss, named = true)
    }
}

/** The pages an entry's menu turns between. */
private enum class EntryPage { MAIN, COLOUR, MORE }

/**
 * What can be done with [e], most wanted first and every row with its name; the rest wait one page in, under
 * Other. [named] heads it with the item's name, where the menu does not hang off it.
 */
@Composable
internal fun EntryMenuRows(b: ExplorerBody, e: BrowseEntry, onDismiss: () -> Unit, named: Boolean) {
    var page by remember(e.documentUri) { mutableStateOf(EntryPage.MAIN) }
    if (!named) {
        EntryMenuPage(b, e, page, { page = it }, onDismiss, named = false)
        return
    }
    AnimatedContent(
        page,
        transitionSpec = {
            val deeper = targetState != EntryPage.MAIN
            (slideInHorizontally(Motion.medium()) { if (deeper) it / 4 else -it / 4 } + fadeIn(Motion.medium()))
                .togetherWith(slideOutHorizontally(Motion.medium()) { if (deeper) -it / 4 else it / 4 } + fadeOut(Motion.small()))
        },
        label = "entryMenu",
    ) { p ->
        androidx.compose.runtime.CompositionLocalProvider(LocalPageShown provides (p == page)) { Column { EntryMenuPage(b, e, p, { page = it }, onDismiss, named = true) } }
    }
}

@Composable
private fun EntryMenuPage(b: ExplorerBody, e: BrowseEntry, page: EntryPage, onPage: (EntryPage) -> Unit, onDismiss: () -> Unit, named: Boolean) {
    val m = b.host.menu
    fun act(what: () -> Unit): () -> Unit = { onDismiss(); what() }
    when (page) {
        EntryPage.COLOUR -> {
            ColorCodeMenuContent({ onPage(EntryPage.MAIN) }) { c -> onDismiss(); m.color(e, c) }
            e.color?.let { c -> MenuItem(stringResource(R.string.name_colour_ellipsis), XnotesIcons.text, onClick = act { m.nameColor(c) }) }
        }
        EntryPage.MORE -> {
            MenuBack(stringResource(R.string.more)) { onPage(EntryPage.MAIN) }
            if (!e.isDir) MenuItem(stringResource(R.string.preview), XnotesIcons.eye, onClick = act { m.preview(e) })
            MenuItem(stringResource(R.string.copy), XnotesIcons.copy, onClick = act { m.copy(e) })
            MenuItem(stringResource(R.string.cut), XnotesIcons.cut, onClick = act { m.cut(e) })
            if (!e.isDir) {
                MenuItem(stringResource(R.string.save_copy_ellipsis), XnotesIcons.save, onClick = act { m.saveCopy(e) })
                convertLabel(e)?.let { MenuItem(stringResource(it), XnotesIcons.exportDoc, onClick = act { m.convert(e) }) }
            }
            if (b.syncing) {
                val mark = com.xnotes.platform.sync.SyncEngine.markOf(e.documentUri, e.isDir)
                // The toggle is the entry's own line only: a folder above or the top folder's Don't sync leaves it as it is.
                when {
                    mark == com.xnotes.core.sync.Mark.PROBLEM -> MenuItem(stringResource(R.string.sync_choose_version), XnotesIcons.alert, onClick = act { m.resolve(e) })
                    com.xnotes.platform.sync.SyncEngine.ownIgnore(e.documentUri, e.isDir) -> MenuItem(stringResource(R.string.sync_do_sync), XnotesIcons.sync, onClick = act { m.dontSync(e, false) })
                    else -> MenuItem(stringResource(R.string.sync_dont_sync), XnotesIcons.thisDevice, onClick = act { m.dontSync(e, true) })
                }
            }
        }
        EntryPage.MAIN -> {
            if (named) {
                EntryMenuHead(b, e)
                MenuDivider()
            }
            if (e.isDir) {
                val on = b.host.isPinned(e)
                MenuItem(stringResource(if (on) R.string.unpin_from_sidebar else R.string.pin_to_sidebar), XnotesIcons.pin, onClick = act { m.togglePin(e) })
            } else {
                val on = b.host.isNotePinned(e)
                MenuItem(stringResource(if (on) R.string.unpin_from_top else R.string.pin_to_top), XnotesIcons.star, onClick = act { m.toggleNotePin(e) })
            }
            MenuItem(stringResource(R.string.rename), XnotesIcons.edit, onClick = act { m.rename(e) })
            MenuItem(stringResource(R.string.move_to_folder), XnotesIcons.moveToFolder, onClick = act { m.moveTo(e) })
            MenuItem(stringResource(R.string.colour_code), XnotesIcons.palette, more = true, onClick = { onPage(EntryPage.COLOUR) })
            MenuDivider()
            if (!e.isDir) MenuItem(stringResource(R.string.share), XnotesIcons.share, onClick = act { m.share(e) })
            MenuItem(stringResource(R.string.export_pdf), XnotesIcons.pdfFile, onClick = act { m.exportPdf(e) })
            MenuItem(stringResource(R.string.more), XnotesIcons.moreH, more = true, onClick = { onPage(EntryPage.MORE) })
            MenuDivider()
            MenuItem(stringResource(R.string.select_several), XnotesIcons.selectAll, onClick = act { m.select(e) })
            MenuItem(b.deleteLabel, XnotesIcons.trash, danger = true, onClick = act { m.delete(e) })
        }
    }
}

/** Whose menu it is: the name, then how long it is and when it was last written in. */
@Composable
private fun EntryMenuHead(b: ExplorerBody, e: BrowseEntry) {
    val palette = LocalPalette.current
    val pages = b.leaves(e)
    val much = if (e.isDir) b.counts[e.documentUri]?.let { itemsLabel(b.words, it) } else if (pages > 0) pluralStringResource(R.plurals.pages_count, pages, pages) else null
    val line = listOfNotNull(much, b.whenText(e, withTime = false).ifEmpty { null }).joinToString(" · ")
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(b.label(e), color = palette.text.toComposeColor(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (line.isNotEmpty()) Text(line, color = palette.textDim.toComposeColor(), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** While items are picked the header itself says so: leave, how many, and all of them. */
@Composable
internal fun SelectionHeader(count: Int, lift: () -> Float, onClear: () -> Unit, onSelectAll: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val fill = palette.surface.toComposeColor()
    val edge = palette.border.toComposeColor()
    Box(modifier.fillMaxWidth().height(EXPLORER_HEADER).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        Box(Modifier.align(Alignment.CenterStart)) { HeaderButton(XnotesIcons.close, stringResource(R.string.clear_selection), Modifier.floatingBacking(lift, CircleShape, fill, edge), onClear) }
        Box(Modifier.align(Alignment.Center).height(40.dp).floatingBacking(lift, CircleShape, fill, edge).liftPadding(lift, 16.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.n_selected, count), color = palette.text.toComposeColor(), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Box(
            Modifier.align(Alignment.CenterEnd).height(40.dp).floatingBacking(lift, CircleShape, fill, edge).clip(CircleShape)
                .clickable(role = Role.Button, onClick = onSelectAll).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.select_all), color = palette.accent.toComposeColor(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    }
}

/** What can be done with the picked items, each by its name, floating where the thumb is. */
@Composable
internal fun SelectionDock(modifier: Modifier = Modifier, actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier.widthIn(max = 520.dp).fillMaxWidth().height(76.dp).shadow(14.dp, shape)
            .background(palette.menuBg.toComposeColor(), shape).border(1.dp, palette.border.toComposeColor(), shape).clip(shape)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = actions,
    )
}

@Composable
internal fun androidx.compose.foundation.layout.RowScope.DockAction(icon: ImageVector, label: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val ink = (if (!enabled) palette.disabled else if (danger) palette.danger else palette.text).toComposeColor()
    Column(
        Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(22.dp))
        Text(label, color = ink, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}
