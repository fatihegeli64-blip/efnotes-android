package com.xnotes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.xnotes.R
import com.xnotes.canvas.ViewingMode
import com.xnotes.core.model.Page
import com.xnotes.core.model.Rgba
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** What the Pages tab needs the activity for: its share sheet, its file pickers and the cover's screen. */
internal class PageActions(
    val share: (pages: List<Int>, asPdf: Boolean) -> Unit,
    val saveAsPdf: (pages: List<Int>) -> Unit,
    val saveAsImages: (pages: List<Int>) -> Unit,
    val insertPdf: (after: Int) -> Unit,
    val insertPictures: (after: Int) -> Unit,
    val pickCover: () -> Unit,
)

/** The list's inset in the panel, and the room between its lines. */
private val LIST_PAD = 20.dp
private val LINE_GAP = 8.dp

/** Room over the first line for the ring of the page in view. */
private val LIST_TOP = 4.dp

/** Between two pages that do not lie as one spread. */
private val PAGE_GAP = 12.dp

/** The line under the pages with their numbers. */
private val CAPTION = 32.dp

/** How much of the list's foot the floating selection bar covers, its margins included, and the paste card. */
private val SELECTION_BAR_ROOM = 80.dp
private val PASTE_CARD_ROOM = 80.dp

/** The place between two lines that takes the pages put by. */
private val PASTE_STRIP = 30.dp

/** A page's corners, on the sides where it does not meet the page beside it. */
private val CORNER = 2.dp
private val RING = 3.dp
private val WHOLE = RoundedCornerShape(CORNER)
private val LEFT_LEAF = RoundedCornerShape(topStart = CORNER, bottomStart = CORNER)
private val RIGHT_LEAF = RoundedCornerShape(topEnd = CORNER, bottomEnd = CORNER)

/** How many pages' pictures the tab holds on to, so a page that moves to another place takes its picture along. */
private const val KEPT_PICTURES = 60

/**
 * The Pages tab: the notebook's pages two to a line, as they lie open when the note shows two at a time and
 * apart when it shows one, a cover in the middle of its own line. A tap turns to a page. A page held is picked
 * up and carried where it should go; let go where it lay, it is selected, and further taps select more.
 * With pages put by, every gap offers to take them.
 */
@Composable
internal fun PagesTab(editor: Editor, actions: PageActions) {
    // contentVersion drives a fresh read of the order whenever the page list changes.
    val pages = remember(editor.contentVersion) { editor.pagesSnapshot() }
    val mode = editor.viewSettings.mode
    val facing = mode != ViewingMode.SINGLE
    val hasCover = pages.firstOrNull()?.cover == true
    val coverAlone = hasCover || mode == ViewingMode.COVER
    val lines = remember(pages.size, coverAlone) { pageLines(pages.size, coverAlone) }
    // Open the panel on the current page, not page 1 (re-runs each open: a hidden panel leaves composition).
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = remember { pageLineOf(editor.pageIndex, coverAlone).coerceIn(0, lines.lastIndex.coerceAtLeast(0)) })
    val selecting = editor.inPageSelectionMode
    // A read-only note's pages are only turned to: none is picked up, moved or given a menu.
    val reading = editor.readOnly
    val pasting = editor.pagesToPaste.takeIf { !reading && !selecting }
    // One panel-wide "the list has stopped moving" flag. The custom scrollbar amplifies a slow
    // finger scrub into large page-space jumps, so the old per-row 150ms debounce still fired ~8
    // renders per window it swept past and stormed the CPU / the single-threaded PDF render lock.
    // Gating every row on this flag means a scrub renders nothing until it settles, then the
    // resting window renders once. drop(1) ignores snapshotFlow's initial emission so first-open
    // paints immediately. Keyed on listState only, not contentVersion, so edits don't reset it.
    val settled by produceState(initialValue = true, listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .drop(1)
            .collectLatest {
                value = false
                delay(150)
                value = true
            }
    }
    val pictures = remember {
        object : LinkedHashMap<Long, ImageBitmap>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ImageBitmap>) = size > KEPT_PICTURES
        }
    }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    // A drag of pages: what it carries, the finger in this box's space, and the line and gap they'd land in.
    var drag by remember { mutableStateOf<PageDrag?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var drop by remember { mutableStateOf<Drop?>(null) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val pad = with(density) { LIST_PAD.toPx() }
    val head = with(density) { LIST_TOP.toPx() }
    val apart = if (facing) 0.dp else PAGE_GAP
    val lay = rememberUpdatedState(PageLay(pages, lines, facing, hasCover, pasting != null && !hasCover))
    fun dropAt(at: Offset): Drop? {
        val rows = listState.layoutInfo.visibleItemsInfo
        val row = rows.firstOrNull { at.y - head < it.offset + it.size } ?: rows.lastOrNull() ?: return null
        val line = lay.value.lines.getOrNull(row.index) ?: return null
        val gap = line.gapAt((at.x - pad) / (boxSize.width - 2 * pad).coerceAtLeast(1f))
        // Never above a cover.
        return Drop(row.index, if (lay.value.hasCover) gap.coerceAtLeast(1) else gap)
    }
    /** The page under [at] and where its picture lies in this box. */
    fun pageAt(at: Offset): Pair<Int, Rect>? {
        val now = lay.value
        val row = listState.layoutInfo.visibleItemsInfo.firstOrNull { at.y - head in it.offset.toFloat()..(it.offset + it.size).toFloat() } ?: return null
        val line = now.lines.getOrNull(row.index) ?: return null
        val gapPx = with(density) { apart.toPx() }
        val w = (boxSize.width - 2 * pad - gapPx) / 2f
        val tall = line.pages.maxOf { editor.pageAspectRatio(now.pages[it]) } * w
        val top = head + row.offset + if (now.stripFirst && row.index == 0) with(density) { (PASTE_STRIP + LINE_GAP).toPx() } else 0f
        for (i in line.pages) {
            val h = editor.pageAspectRatio(now.pages[i]) * w
            val x = if (line.alone) (boxSize.width - w) / 2f else pad + (i - line.first) * (w + gapPx)
            val r = Rect(Offset(x, top + (tall - h) / 2f), Size(w, h))
            if (r.contains(at)) return i to r
        }
        return null
    }
    // Held near the top or bottom edge, the list keeps scrolling so a far page can be reached.
    LaunchedEffect(drag != null) {
        val band = with(density) { 56.dp.toPx() }
        val step = with(density) { 22.dp.toPx() }
        while (drag != null) {
            // Selected pages carried, the selection bar floats over the list's foot meanwhile.
            val bottom = boxSize.height - if (editor.inPageSelectionMode) with(density) { SELECTION_BAR_ROOM.toPx() } else 0f
            val y = finger.y
            val delta = when {
                y < band -> -((band - y) / band).coerceIn(0f, 1f) * step
                y > bottom - band -> ((y - (bottom - band)) / band).coerceIn(0f, 1f) * step
                else -> 0f
            }
            if (delta != 0f) {
                listState.scrollBy(delta)
                drop = dropAt(finger)
            }
            delay(16L)
        }
    }
    // A page added from here is brought into view once it is on the list, unless its line is there already.
    val added = remember { booleanArrayOf(false) }
    LaunchedEffect(pages) {
        if (!added[0]) return@LaunchedEffect
        added[0] = false
        val line = pageLineOf(editor.pageIndex, coverAlone)
        val seen = listState.layoutInfo.let { l -> l.visibleItemsInfo.any { it.index == line && it.offset >= 0 && it.offset + it.size <= l.viewportEndOffset } }
        if (!seen) listState.scrollToItem((line - 1).coerceAtLeast(0))
    }
    val holds = !reading && pasting == null
    Column(Modifier.fillMaxSize()) {
        PanelHead(stringResource(R.string.pages), if (reading) null else ({ PagesMore(editor, actions) { after, template -> added[0] = true; editor.insertPageAfter(after, template) } }))
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .onSizeChanged { boxSize = it }
                // Long-presses live on the panel, not the pages, so a drag keeps running while the list
                // scrolls its pressed line away. Taps stay with the pages.
                .pointerInput(editor, holds) {
                    if (!holds) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Only a held, near-still single finger qualifies; a lift, a scroll or a second finger ends the wait first.
                        var tapped = false
                        val longPress = try {
                            withTimeout(viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val e = awaitPointerEvent()
                                    val c = e.changes.firstOrNull { it.id == down.id }
                                    if (c == null || c.isConsumed) return@withTimeout false
                                    if (!c.pressed) {
                                        tapped = true
                                        return@withTimeout false
                                    }
                                    if (e.changes.any { it.id != down.id && it.pressed }) return@withTimeout false
                                    if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeout false
                                }
                                @Suppress("UNREACHABLE_CODE") false
                            }
                        } catch (_: PointerEventTimeoutCancellationException) {
                            true
                        }
                        if (!longPress) {
                            // A tap no page took landed on the panel's empty space, which lets the selection go.
                            if (tapped && editor.inPageSelectionMode) editor.clearPageSelection()
                            return@awaitEachGesture
                        }
                        // A scroll begun while the app was busy must not carry a page off.
                        var lifted = false
                        if (!liesStill(down) { lifted = true }) return@awaitEachGesture
                        val (index, lies) = pageAt(down.position) ?: return@awaitEachGesture
                        val page = lay.value.pages.getOrNull(index) ?: return@awaitEachGesture
                        // Claim the gesture to the up, ahead of the page, so its click can't undo what the press did.
                        suspend fun AwaitPointerEventScope.holdToUp() {
                            do {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                e.changes.forEach { it.consume() }
                            } while (e.changes.any { it.id == down.id && it.pressed })
                        }
                        val chosen = editor.isPageSelected(page)
                        val carried = (if (chosen) editor.selectedPagesInOrder() else listOf(page)).filter { !it.cover }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        // A cover is never carried, only selected.
                        if (page.cover || carried.isEmpty()) {
                            if (!chosen) editor.togglePageSelection(index)
                            if (!lifted) holdToUp()
                            return@awaitEachGesture
                        }
                        if (lifted) {
                            if (!chosen) editor.togglePageSelection(index)
                            return@awaitEachGesture
                        }
                        finger = down.position
                        drop = null
                        drag = PageDrag(carried, lies, editor.cachedPageThumbnail(page) ?: pictures[page.uid])
                        // Let go where it lay, the page goes back and is selected instead.
                        var travelled = false
                        var let = false
                        try {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) {
                                    // A cancelled gesture lifts the finger already consumed; only a real lift drops.
                                    let = !c.isConsumed
                                    c.consume()
                                    break
                                }
                                // Read the move before consuming it: a consumed change reports none.
                                finger += c.positionChange()
                                c.consume()
                                if ((finger - down.position).getDistance() > viewConfiguration.touchSlop) travelled = true
                                if (travelled) drop = dropAt(finger)
                            }
                        } finally {
                            val to = drop
                            val moved = let && travelled && to != null && editor.movePages(carried, to.gap)
                            drag = null
                            drop = null
                            if (moved && chosen) editor.clearPageSelection()
                            if (let && !travelled && !chosen) editor.togglePageSelection(index)
                        }
                    }
                },
        ) {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                // Room under the last page so it can scroll clear of what floats over the list's foot.
                contentPadding = PaddingValues(
                    start = LIST_PAD, end = LIST_PAD, top = LIST_TOP,
                    bottom = when { selecting -> SELECTION_BAR_ROOM; pasting != null -> PASTE_CARD_ROOM; else -> 8.dp },
                ),
                verticalArrangement = Arrangement.spacedBy(LINE_GAP),
            ) {
                itemsIndexed(lines) { at, line ->
                    if (line.last > pages.lastIndex) return@itemsIndexed
                    Column(verticalArrangement = Arrangement.spacedBy(LINE_GAP)) {
                        if (pasting != null && at == 0 && !hasCover) PasteStrip { editor.pastePagesAfter(-1) }
                        PageLineRow(
                            editor, line, pages, pictures, facing, selecting, settled, reading, pasting != null,
                            lifted = drag?.pages, gap = drop?.takeIf { it.line == at }?.gap, actions,
                            onAdd = { after, template -> added[0] = true; editor.insertPageAfter(after, template) },
                        )
                        if (pasting != null) PasteStrip { editor.pastePagesAfter(line.last) }
                    }
                }
            }
            drag?.let { DragStack(it, finger, boxSize) }
            VerticalScrollbar(listState, Modifier.align(Alignment.CenterEnd))
            if (selecting) PageSelectionBar(editor, actions, Modifier.align(Alignment.BottomCenter))
            else pasting?.let { PasteCard(it, Modifier.align(Alignment.BottomCenter)) { editor.stopPastingPages() } }
        }
    }
}

/** The tab as a drag reads it. */
private class PageLay(val pages: List<Page>, val lines: List<PageLine>, val facing: Boolean, val hasCover: Boolean, val stripFirst: Boolean)

/** Where carried pages would land: the [gap] before the page of that index, shown on [line]. */
private data class Drop(val line: Int, val gap: Int)

/** Pages being carried; the one pressed [lay] in the panel and shows as [picture]. */
private class PageDrag(val pages: List<Page>, val lay: Rect, val picture: ImageBitmap?)

/** One line: its pages, their numbers and menus under them, and where a drag or a paste would put pages between them. */
@Composable
private fun PageLineRow(
    editor: Editor,
    line: PageLine,
    pages: List<Page>,
    pictures: MutableMap<Long, ImageBitmap>,
    facing: Boolean,
    selecting: Boolean,
    settled: Boolean,
    reading: Boolean,
    pasting: Boolean,
    lifted: List<Page>?,
    gap: Int?,
    actions: PageActions,
    onAdd: (after: Int, template: String?) -> Unit,
) {
    val apart = if (facing) 0.dp else PAGE_GAP
    val width = (SIDE_PANEL_WIDTH - LIST_PAD * 2 - apart) / 2
    val tall = line.pages.maxOf { editor.pageAspectRatio(pages[it]) }
    val accent = LocalPalette.current.accent.toComposeColor()
    val ground = LocalPalette.current.menuBg.toComposeColor()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (line.alone) Alignment.CenterHorizontally else Alignment.Start) {
        Box {
            Row(
                // Two pages that meet lie on one shade, so neither throws its own on the other.
                (if (line.paired && facing) Modifier.pageShade() else Modifier).drawWithContent {
                    drawContent()
                    if (gap != null) dropMark((gap - line.first) * (size.width / line.pages.count()), accent, ground)
                    if (pasting && line.paired) drawLine(accent, Offset(size.width / 2, 1.dp.toPx()), Offset(size.width / 2, size.height - 1.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
                },
                horizontalArrangement = Arrangement.spacedBy(apart),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (i in line.pages) key(pages[i].uid) {
                    val shape = if (!facing || !line.paired) WHOLE else if (i == line.first) LEFT_LEAF else RIGHT_LEAF
                    PagePicture(editor, i, pages[i], pictures, shape, width, width * tall, selecting, settled, reading, pasting, lifted?.any { it === pages[i] } == true)
                }
            }
            if (pasting && line.paired) PasteHere(Modifier.align(Alignment.Center)) { editor.pastePagesAfter(line.first) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(apart)) {
            for (i in line.pages) key(pages[i].uid) { PageCaption(editor, i, pages[i], width, current = i == editor.pageIndex && !pasting, plain = selecting || reading || pasting, actions, onAdd) }
        }
    }
}

/** The shade of a page toward the spine it meets the other at, and the hairline between the two, which the right one draws. */
private fun DrawScope.spineShade(left: Boolean) {
    val reach = 10.dp.toPx()
    val dark = Color.Black.copy(alpha = 0.10f)
    if (left) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, dark), size.width - reach, size.width), Offset(size.width - reach, 0f), Size(reach, size.height))
    else {
        drawRect(Brush.horizontalGradient(listOf(dark, Color.Transparent), 0f, reach), Offset.Zero, Size(reach, size.height))
        drawRect(dark, Offset.Zero, Size(1.dp.toPx(), size.height))
    }
}

/** A page's own faint edge, left out where it meets the page beside it. */
private fun DrawScope.pageEdge(shape: Shape, color: Color) {
    val w = 1.dp.toPx()
    val over = 4 * w
    val from = if (shape == RIGHT_LEAF) -over else 0f
    val to = size.width + if (shape == LEFT_LEAF) over else 0f
    drawRoundRect(color, Offset(from + w / 2, w / 2), Size(to - from - w, size.height - w), CornerRadius(CORNER.toPx() - w / 2), style = Stroke(w))
}

/** The frame round the page in view, outside it so nothing of it is hidden. */
private fun DrawScope.pageRing(color: Color) {
    val w = RING.toPx()
    drawRoundRect(color, Offset(-w / 2, -w / 2), Size(size.width + w, size.height + w), CornerRadius(RING.toPx()), style = Stroke(w))
}

/** The upright mark at [x], over the gap the carried pages would land in. */
private fun DrawScope.dropMark(x: Float, accent: Color, ground: Color) {
    val d = 1.dp.toPx()
    drawLine(ground, Offset(x, 0f), Offset(x, size.height), 7 * d, StrokeCap.Round)
    drawLine(accent, Offset(x, 0f), Offset(x, size.height), 4 * d, StrokeCap.Round)
    drawCircle(accent, 5 * d, Offset(x, 0f))
    drawCircle(accent, 5 * d, Offset(x, size.height))
}

/** The faint shade a page lies on, drawn with it so it never comes and goes as the list scrolls. */
internal fun Modifier.pageShade(): Modifier = drawBehind {
    val d = 1.dp.toPx()
    for (i in 3 downTo 1) {
        val out = i * 0.9f * d
        drawRoundRect(SHADE, Offset(-out, d - out), Size(size.width + 2 * out, size.height + 2 * out), CornerRadius(CORNER.toPx() + out))
    }
}

private val SHADE = Color.Black.copy(alpha = 0.035f)

/** A dashed frame just inside the edge, for a place something can go. */
private fun Modifier.dashedPlace(color: Color, inset: Dp, corner: Dp): Modifier = drawBehind {
    val d = 1.dp.toPx()
    val i = inset.toPx()
    drawRoundRect(
        color, Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(corner.toPx()),
        style = Stroke(1.3f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5 * d, 4 * d))),
    )
}

/** One page's picture, [width] wide and centred in a line [height] tall; framed when it is the page in view, [pasting] aside, whose lines the frame would pass for. */
@Composable
private fun PagePicture(
    editor: Editor,
    index: Int,
    page: Page,
    pictures: MutableMap<Long, ImageBitmap>,
    shape: Shape,
    width: Dp,
    height: Dp,
    selecting: Boolean,
    settled: Boolean,
    reading: Boolean,
    pasting: Boolean,
    /** Lifted in a drag: its place stands empty while it is carried. */
    lifted: Boolean,
) {
    val palette = LocalPalette.current
    val current = index == editor.pageIndex && !pasting
    val selected = editor.isPageSelected(page)
    val bitmap by key(editor.thumbnailVersion) {
        produceState(editor.cachedPageThumbnail(page) ?: pictures[page.uid], page, editor.contentVersion, editor.pdfThumbTick, settled) {
            val cached = editor.cachedPageThumbnail(page)
            if (cached != null) {
                value = cached
            } else if (settled) {
                // Render only once the panel has stopped moving (see the panel-wide `settled` flag in
                // PagesTab): a scroll keeps `settled` false, so pages swept past never render, and the
                // producer relaunches and renders this one when motion settles.
                editor.pageThumbnail(page, 300)?.let { value = it }
            }
            value?.let { pictures[page.uid] = it }
        }
    }
    val name = stringResource(R.string.page_n, index + 1)
    Box(Modifier.size(width, height), contentAlignment = Alignment.Center) {
        val picture = Modifier.size(width, width * editor.pageAspectRatio(page))
        if (lifted) {
            Box(picture.clip(shape).background(panelColors().well).dashedPlace(palette.textDim.toComposeColor().copy(alpha = 0.6f), 7.dp, CORNER))
            return@Box
        }
        val ring = palette.accent.toComposeColor()
        Box(
            picture
                .then(if (selected || current) Modifier.zIndex(1f).drawWithContent { drawContent(); pageRing(ring) } else Modifier)
                .then(if (shape == WHOLE) Modifier.pageShade() else Modifier)
                .clip(shape)
                .background(palette.paper.toComposeColor())
                // Tap navigates (or toggles selection in select mode). Long-presses belong to the
                // panel (see PagesTab), so a drag survives the line scrolling away.
                .clickable { if (selecting) editor.togglePageSelection(index) else editor.goToPage(index) }
                .semantics {
                    contentDescription = name
                    if (!reading) onLongClick { editor.togglePageSelection(index); true }
                }
                .drawWithContent {
                    drawContent()
                    if (shape != WHOLE) spineShade(left = shape == LEFT_LEAF)
                    if (selected) drawRect(palette.accent.toComposeColor().copy(alpha = 0.22f))
                    if (!selected && !current) pageEdge(shape, palette.border.toComposeColor())
                },
        ) {
            bitmap?.let { Image(it, null, Modifier.fillMaxSize()) }
            if (selecting) SelectMark(selected, Modifier.align(Alignment.TopStart))
        }
    }
}

/** Under a page: its number, and behind it the page's menu; [plain] leaves the menu out. */
@Composable
private fun PageCaption(editor: Editor, index: Int, page: Page, width: Dp, current: Boolean, plain: Boolean, actions: PageActions, onAdd: (after: Int, template: String?) -> Unit) {
    val palette = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    var sizing by remember { mutableStateOf(false) }
    var extracting by remember { mutableStateOf<Boolean?>(null) }
    Box(Modifier.size(width, CAPTION), contentAlignment = Alignment.Center) {
        val says = stringResource(R.string.page_options)
        Row(
            (if (plain) Modifier else Modifier.clip(CircleShape).clickable(role = Role.Button) { open = true }.semantics { contentDescription = says }).fillMaxHeight().widthIn(min = 64.dp).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ink = (if (current) palette.accentInk else palette.text).toComposeColor()
            PanelText("${index + 1}", size = 15f, color = ink, weight = if (current) FontWeight.SemiBold else FontWeight.Normal)
            if (!plain) Icon(XnotesIcons.chevronDown, null, tint = if (current) ink else palette.textFaint.toComposeColor(), modifier = Modifier.size(14.dp))
        }
        if (open) PageMenu(editor, index, page, { open = false }, { sizing = true }, { extracting = it }, actions, onAdd)
    }
    extracting?.let { move -> ExtractDialog(editor, listOf(index), move) { extracting = null } }
    if (sizing) {
        editor.pageSizeChoice(index)?.let { initial ->
            PageSizeDialog(initial, onApply = { sizing = false; editor.resizePages(listOf(index), it) }) { sizing = false }
        } ?: run { sizing = false }
    }
}

/** What the button by the tab's name opens: what is done to the notebook's pages as a whole. */
@Composable
private fun PagesMore(editor: Editor, actions: PageActions, onAdd: (after: Int, template: String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundPlate(XnotesIcons.moreH, stringResource(R.string.pages_menu)) { open = true }
        if (!open) return@Box
        val close = { open = false }
        var at by remember { mutableStateOf(PageMenuAt.MAIN) }
        TileMenu(true, close, if (at == PageMenuAt.MAIN) PAGE_MENU_WIDTH else ADD_MENU_WIDTH) {
            if (at != PageMenuAt.MAIN) {
                AddPageRows(editor, at, editor.pageIndex, actions, { at = it }, close, onAdd)
                return@TileMenu
            }
            PanelCard(padding = PaddingValues(0.dp)) {
                CardRow(stringResource(R.string.add_page), XnotesIcons.plus, more = true) { at = PageMenuAt.ADD }
                if (editor.canPastePages) CardRow(stringResource(R.string.paste_pages_here), XnotesIcons.paste) { close(); editor.pastePagesAfter(editor.pageIndex) }
            }
            PanelCard(padding = PaddingValues(0.dp)) {
                CardRow(stringResource(R.string.select_this_page), XnotesIcons.check) { close(); if (!editor.isPageSelected(editor.pageIndex)) editor.togglePageSelection(editor.pageIndex) }
                CardRow(stringResource(R.string.select_all), XnotesIcons.selectAll) { close(); editor.selectAllPages() }
            }
        }
    }
}

// --- pages put by -------------------------------------------------------------------------------

/** The place between two lines, taking the pages put by when tapped: a line across with the words in it. */
@Composable
private fun PasteStrip(onClick: () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    Row(
        Modifier.fillMaxWidth().height(PASTE_STRIP).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).height(2.dp).background(accent, CircleShape))
        PanelText(stringResource(R.string.paste_pages_here), Modifier.padding(horizontal = 10.dp), size = 15f, color = palette.accentInk.toComposeColor(), weight = FontWeight.Medium)
        Box(Modifier.weight(1f).height(2.dp).background(accent, CircleShape))
    }
}

/** The place between two pages of a line, on the line drawn between them. */
@Composable
private fun PasteHere(modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val says = stringResource(R.string.paste_pages_here)
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp).background(palette.plate.toComposeColor(), CircleShape).padding(2.dp).background(palette.accent.toComposeColor(), CircleShape), contentAlignment = Alignment.Center) {
            Icon(XnotesIcons.plus, null, tint = palette.onAccent.toComposeColor(), modifier = Modifier.size(17.dp))
        }
    }
}

/** What stands at the panel's foot while pages wait to be put down: which they are, and a way out. */
@Composable
private fun PasteCard(clip: PageClipboard.Clip, modifier: Modifier, onStop: () -> Unit) = FootBar(modifier) {
    val count = clip.cargo.size
    PanelText(
        if (count == 1) stringResource(R.string.page_n, clip.number) else pluralStringResource(R.plurals.pages_count, count, count),
        Modifier.weight(1f).padding(start = 12.dp),
    )
    Box(Modifier.height(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onStop).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        PanelText(stringResource(R.string.cancel), color = LocalPalette.current.accentInk.toComposeColor(), weight = FontWeight.SemiBold)
    }
}

/** The capsule that floats over the list's foot; its shade is painted, so it never comes and goes as the list scrolls. */
@Composable
private fun FootBar(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = CircleShape
    Row(
        modifier.padding(14.dp).fillMaxWidth().height(52.dp).paintedShade(8.dp, shape).clip(shape).background(LocalPalette.current.sheet.toComposeColor()).solid().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

// --- carried pages ------------------------------------------------------------------------------

/**
 * The carried pages lifted off the list: the pressed page smaller, a little askew and beside the finger, so
 * the mark under it stays in sight, with up to two more peeking out behind it and their count.
 */
@Composable
private fun DragStack(drag: PageDrag, finger: Offset, room: IntSize) {
    val palette = LocalPalette.current
    val density = LocalDensity.current
    val lift = remember(drag) { Animatable(0f) }
    LaunchedEffect(drag) { lift.animateTo(1f, tween(LIFT_MS)) }
    val t = lift.value
    val scale = 1f + (STACK_SCALE - 1f) * t
    val cardW = with(density) { drag.lay.width.toDp() } * scale
    val cardH = with(density) { drag.lay.height.toDp() } * scale
    val behind = (drag.pages.size - 1).coerceAtMost(2)
    val step = 5.dp
    // Hung below and right of the finger, kept inside the panel.
    val (x, y) = with(density) {
        val spread = (step * behind).toPx()
        val toX = (finger.x + 12.dp.toPx()).coerceIn(0f, (room.width - cardW.toPx() - spread).coerceAtLeast(0f))
        val toY = (finger.y + 6.dp.toPx()).coerceIn(0f, (room.height - cardH.toPx() - spread).coerceAtLeast(0f))
        Offset(drag.lay.left + (toX - drag.lay.left) * t, drag.lay.top + (toY - drag.lay.top) * t)
    }
    Box(
        Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.graphicsLayer { rotationZ = STACK_TURN * t }
            .size(cardW + step * behind, cardH + step * behind),
    ) {
        for (i in behind downTo 1) {
            Box(
                Modifier.offset(step * i, step * i).size(cardW, cardH)
                    .background(palette.paper.toComposeColor(), WHOLE)
                    .border(1.dp, palette.accent.toComposeColor(), WHOLE),
            )
        }
        Box(Modifier.size(cardW, cardH).shadow(8.dp * t, WHOLE).background(palette.paper.toComposeColor(), WHOLE).clip(WHOLE).border(2.5.dp, palette.accent.toComposeColor(), WHOLE)) {
            drag.picture?.let { Image(it, null, modifier = Modifier.fillMaxSize()) }
            if (drag.pages.size > 1) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(5.dp).size(22.dp).clip(CircleShape).background(palette.accent.toComposeColor()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${drag.pages.size}", color = palette.onAccent.toComposeColor(), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/** How small and how far askew a carried page gets once lifted, and how long the lift takes. */
private const val STACK_SCALE = 0.72f
private const val STACK_TURN = 4f
private const val LIFT_MS = 150

/** A page's corner mark while pages are being picked: a check on a picked page, an empty ring on the rest. */
@Composable
private fun SelectMark(checked: Boolean, modifier: Modifier) {
    // A ground of its own keeps it clear of the page drawn under it.
    Box(modifier.padding(6.dp).size(28.dp).background(LocalPalette.current.plate.toComposeColor(), CircleShape), contentAlignment = Alignment.Center) { RoundCheck(checked) }
}

// --- a page's menu ------------------------------------------------------------------------------

/** What a page menu shows: its first page, or what one of its rows opens. */
private enum class PageMenuAt { MAIN, SHARE, SAVE, ROTATE, ADD, PAPERS }

private val PAGE_MENU_WIDTH = 252.dp

/** The menu while it adds a page, wide enough for four papers side by side, and how tall all of them get before they scroll. */
private val ADD_MENU_WIDTH = 300.dp
private val PAPERS_ROOM = 430.dp

/** The way back from what a row opened, and its name. */
@Composable
private fun CardBack(label: String, onBack: () -> Unit) {
    PageBack(onBack)
    CardRow(label, XnotesIcons.chevronLeft, onClick = onBack)
}

/** What a menu's Rotate opens; [onTurn] gets clockwise quarter turns. */
@Composable
private fun RotateRows(onBack: () -> Unit, onTurn: (Int) -> Unit) = PanelCard(padding = PaddingValues(0.dp)) {
    CardBack(stringResource(R.string.back_rotate), onBack)
    CardRow(stringResource(R.string.rotate_right), XnotesIcons.rotateRight) { onTurn(1) }
    CardRow(stringResource(R.string.rotate_left), XnotesIcons.rotateLeft) { onTurn(3) }
    CardRow(stringResource(R.string.rotate_upside_down), XnotesIcons.rotateHalf) { onTurn(2) }
}

/** What a menu's Share or Save as opens: Image (PNG) and PDF; [onPick] says which. */
@Composable
private fun PageFormatRows(share: Boolean, onBack: () -> Unit, onPick: (image: Boolean) -> Unit) = PanelCard(padding = PaddingValues(0.dp)) {
    CardBack(stringResource(if (share) R.string.back_share_as else R.string.back_save_as), onBack)
    CardRow(stringResource(R.string.image_png), XnotesIcons.image) { onPick(true) }
    CardRow("PDF", XnotesIcons.pdfFile) { onPick(false) }
}

/** Rotate, Share or Save as for [pages], opened from either menu. */
@Composable
private fun PageSubMenu(editor: Editor, at: PageMenuAt, pages: () -> List<Int>, actions: PageActions, onBack: () -> Unit, onDismiss: () -> Unit) {
    if (at == PageMenuAt.ROTATE) {
        RotateRows(onBack) { turns -> onDismiss(); editor.rotatePages(pages(), turns) }
        return
    }
    PageFormatRows(at == PageMenuAt.SHARE, onBack) { image ->
        val picked = pages()
        onDismiss()
        when {
            at == PageMenuAt.SHARE -> actions.share(picked, !image)
            image -> actions.saveAsImages(picked)
            else -> actions.saveAsPdf(picked)
        }
    }
}

/** What a menu's Add opens: the papers a page after [index] can have, and all of them on [PageMenuAt.PAPERS]. */
@Composable
private fun AddPageRows(editor: Editor, at: PageMenuAt, index: Int, actions: PageActions, onAt: (PageMenuAt) -> Unit, onDismiss: () -> Unit, onAdd: (after: Int, template: String?) -> Unit) {
    val pick = { template: String? -> onDismiss(); onAdd(index, template) }
    if (at == PageMenuAt.PAPERS) {
        AllPapersCard(editor, 72.dp, 3, PAPERS_ROOM, pick) { CardBack(stringResource(R.string.all_templates)) { onAt(PageMenuAt.ADD) } }
        return
    }
    // As wide as the settings' papers are kept drawn, so these stand there at once.
    AddPageCards(
        editor, GRID_THUMB_W, pick, onAll = { onAt(PageMenuAt.PAPERS) },
        onPictures = { onDismiss(); actions.insertPictures(index) }, onPdf = { onDismiss(); actions.insertPdf(index) },
    ) { CardBack(stringResource(R.string.add_page)) { onAt(PageMenuAt.MAIN) } }
}

/** A page's menu: what is done to it most as tiles, the rest in cards of a kind. */
@Composable
private fun PageMenu(editor: Editor, index: Int, page: Page, onDismiss: () -> Unit, onPageSize: () -> Unit, onExtract: (move: Boolean) -> Unit, actions: PageActions, onAdd: (after: Int, template: String?) -> Unit) {
    var at by remember { mutableStateOf(PageMenuAt.MAIN) }
    val one = listOf(index)
    val isPdf = page.pdfPage != null
    val adding = at == PageMenuAt.ADD || at == PageMenuAt.PAPERS
    TileMenu(true, onDismiss, if (adding) ADD_MENU_WIDTH else PAGE_MENU_WIDTH) {
        if (adding) {
            AddPageRows(editor, at, index, actions, { at = it }, onDismiss, onAdd)
            return@TileMenu
        }
        if (at != PageMenuAt.MAIN) {
            PageSubMenu(editor, at, { one }, actions, { at = PageMenuAt.MAIN }, onDismiss)
            return@TileMenu
        }
        TileRow {
            IconTile(stringResource(R.string.add), XnotesIcons.plus) { at = PageMenuAt.ADD }
            IconTile(stringResource(R.string.duplicate), XnotesIcons.duplicate) { onDismiss(); editor.duplicatePages(one) }
            IconTile(stringResource(R.string.copy), XnotesIcons.copy) { editor.copyPages(one); onDismiss() }
            IconTile(stringResource(R.string.cut), XnotesIcons.cut) { onDismiss(); editor.cutPages(one) }
        }
        // The cover is only ever the first page, so only it offers these.
        if (page.cover) PanelCard(padding = PaddingValues(0.dp)) {
            CardRow(stringResource(R.string.edit_cover), XnotesIcons.palette) { onDismiss(); actions.pickCover() }
            CardRow(stringResource(R.string.remove_cover), XnotesIcons.trash, danger = true) { onDismiss(); editor.removeCover() }
        } else if (index == 0) PanelCard(padding = PaddingValues(0.dp)) {
            CardRow(stringResource(R.string.add_cover_ellipsis), XnotesIcons.palette) { onDismiss(); actions.pickCover() }
        }
        if (editor.canPastePages) PanelCard(padding = PaddingValues(0.dp)) {
            CardRow(stringResource(R.string.paste_pages_here), XnotesIcons.paste) { onDismiss(); editor.pastePagesAfter(index) }
        }
        PanelCard(padding = PaddingValues(0.dp)) {
            CardRow(stringResource(R.string.back_rotate), XnotesIcons.rotateRight, more = true) { at = PageMenuAt.ROTATE }
            CardRow(stringResource(R.string.page_size_ellipsis), XnotesIcons.pageSize, enabled = !isPdf) { onDismiss(); onPageSize() }
        }
        PanelCard(padding = PaddingValues(0.dp)) {
            CardRow(stringResource(R.string.share), XnotesIcons.share, more = true) { at = PageMenuAt.SHARE }
            CardRow(stringResource(R.string.back_save_as), XnotesIcons.download, more = true) { at = PageMenuAt.SAVE }
            CardRow(stringResource(R.string.extract_to_new_note), XnotesIcons.extract) { onDismiss(); onExtract(false) }
            CardRow(stringResource(R.string.move_to_new_note), XnotesIcons.moveToFolder) { onDismiss(); onExtract(true) }
        }
        PanelCard(padding = PaddingValues(0.dp)) {
            CardRow(stringResource(R.string.erase_page), XnotesIcons.eraser, danger = true) { onDismiss(); editor.erasePages(one) }
            CardRow(stringResource(R.string.delete_page), XnotesIcons.trash, danger = true) { onDismiss(); editor.deletePages(one) }
        }
    }
}

/** Extract or Move to new note: the name the new note gets, the note's own with which pages suggested, then the pages go into it. */
@Composable
private fun ExtractDialog(editor: Editor, indices: List<Int>, move: Boolean, onDismiss: () -> Unit) {
    val suggested = remember(indices) { editor.extractName(indices) }
    var name by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(suggested, androidx.compose.ui.text.TextRange(0, suggested.length))) }
    val extract = { if (name.text.isNotBlank()) { onDismiss(); editor.extractPages(indices, name.text.trim(), move) } }
    SheetDialog(
        title = stringResource(if (move) R.string.move_to_new_note_title else R.string.extract_to_new_note_title),
        onDismiss = onDismiss,
        foot = {
            ConfirmButtons(stringResource(if (move) R.string.move else R.string.extract), onDismiss, enabled = name.text.isNotBlank(), onConfirm = extract)
        },
    ) {
        DialogField(name, { name = it }, label = stringResource(R.string.new_note_name), autoFocus = true, onDone = extract, onEscape = onDismiss)
    }
}

// --- selected pages -----------------------------------------------------------------------------

/**
 * The bar floating over the panel's foot while pages are selected: Select all, Copy and Delete, and a
 * three-dot menu with the rest. A tap anywhere but the pages and this bar lets the selection go.
 */
@Composable
private fun PageSelectionBar(editor: Editor, actions: PageActions, modifier: Modifier = Modifier) {
    // The bar sits at the panel's foot, so its tips open upward.
    CompositionLocalProvider(LocalTipSide provides TipSide.ABOVE) {
        // Solid, it holds taps between the buttons, which would otherwise reach the pages under it and end the selection.
        FootBar(modifier) {
            BarAction(XnotesIcons.close, stringResource(R.string.clear_selection)) { editor.clearPageSelection() }
            PanelText("${editor.pageSelectionCount}", Modifier.weight(1f).padding(start = 4.dp), weight = FontWeight.SemiBold)
            BarAction(XnotesIcons.selectAll, stringResource(R.string.select_all)) { editor.selectAllPages() }
            // Copied, they wait for the place they go to.
            BarAction(XnotesIcons.copy, stringResource(R.string.copy)) { editor.copyPages(editor.selectedPageIndices()); editor.clearPageSelection() }
            BarAction(XnotesIcons.trash, stringResource(R.string.delete), tint = LocalPalette.current.danger) { editor.deletePages(editor.selectedPageIndices()) }
            PageSelectionMore(editor, actions)
        }
    }
}

/** The selection bar's three-dot menu: everything else that can be done to the selected pages. */
@Composable
private fun PageSelectionMore(editor: Editor, actions: PageActions) {
    var open by remember { mutableStateOf(false) }
    var sizing by remember { mutableStateOf<com.xnotes.core.model.PageSizeChoice?>(null) }
    var extracting by remember { mutableStateOf<Pair<List<Int>, Boolean>?>(null) }
    extracting?.let { (picked, move) -> ExtractDialog(editor, picked, move) { extracting = null } }
    sizing?.let { initial ->
        PageSizeDialog(initial, onApply = { sizing = null; editor.resizePages(editor.selectedPageIndices(), it) }) { sizing = null }
    }
    val close = { open = false }
    Box {
        BarAction(XnotesIcons.moreH, stringResource(R.string.more)) { open = true }
        if (open) TileMenu(true, close, PAGE_MENU_WIDTH) {
            var at by remember { mutableStateOf(PageMenuAt.MAIN) }
            if (at != PageMenuAt.MAIN) {
                PageSubMenu(editor, at, editor::selectedPageIndices, actions, { at = PageMenuAt.MAIN }, close)
                return@TileMenu
            }
            TileRow {
                IconTile(stringResource(R.string.duplicate), XnotesIcons.duplicate) { close(); editor.duplicatePages(editor.selectedPageIndices()) }
                IconTile(stringResource(R.string.cut), XnotesIcons.cut) { close(); editor.cutPages(editor.selectedPageIndices()) }
            }
            PanelCard(padding = PaddingValues(0.dp)) {
                CardRow(stringResource(R.string.back_rotate), XnotesIcons.rotateRight, more = true) { at = PageMenuAt.ROTATE }
                val plain = editor.selectedPagesInOrder().firstOrNull { it.pdfPage == null }
                CardRow(stringResource(R.string.page_size_ellipsis), XnotesIcons.pageSize, enabled = plain != null) {
                    close()
                    sizing = plain?.let { editor.pageSizeChoice(editor.pageIndexOf(it)) }
                }
            }
            PanelCard(padding = PaddingValues(0.dp)) {
                CardRow(stringResource(R.string.share), XnotesIcons.share, more = true) { at = PageMenuAt.SHARE }
                CardRow(stringResource(R.string.back_save_as), XnotesIcons.download, more = true) { at = PageMenuAt.SAVE }
                CardRow(stringResource(R.string.extract_to_new_note), XnotesIcons.extract) { close(); extracting = editor.selectedPageIndices() to false }
                CardRow(stringResource(R.string.move_to_new_note), XnotesIcons.moveToFolder) { close(); extracting = editor.selectedPageIndices() to true }
            }
            PanelCard(padding = PaddingValues(0.dp)) {
                CardRow(stringResource(R.string.erase), XnotesIcons.eraser, danger = true) { close(); editor.erasePages(editor.selectedPageIndices()) }
            }
        }
    }
}

@Composable
private fun BarAction(icon: ImageVector, desc: String, tint: Rgba = LocalPalette.current.text, onClick: () -> Unit) {
    Tooltip(desc) {
        IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
            Icon(icon, desc, tint = tint.toComposeColor(), modifier = Modifier.size(22.dp))
        }
    }
}

private class ScrollbarMetrics(
    val viewport: Float,
    val contentHeight: Float,
    val fraction: Float,
    val avgItem: Float,
    val totalItems: Int,
)

/**
 * A draggable scrollbar for [listState], shown only while the list overflows. Square thumb
 * (no rounded corners) that turns the accent colour while pressed/dragged. Item extents are
 * approximated from the visible items (the thumbnails are near-uniform height), which is
 * accurate enough to position the thumb and map a drag back onto a scroll.
 */
@Composable
private fun VerticalScrollbar(listState: LazyListState, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val spacingPx = with(density) { LINE_GAP.toPx() }
    val minThumbPx = with(density) { 28.dp.toPx() }
    var dragging by remember { mutableStateOf(false) }

    val metrics = remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            val total = info.totalItemsCount
            val viewport = info.viewportSize.height.toFloat()
            if (total == 0 || visible.isEmpty() || viewport <= 0f) return@derivedStateOf null
            val avgItem = visible.sumOf { it.size }.toFloat() / visible.size + spacingPx
            val contentHeight = avgItem * total
            if (contentHeight <= viewport) return@derivedStateOf null // everything fits: no scrollbar
            val scrolled = avgItem * listState.firstVisibleItemIndex + listState.firstVisibleItemScrollOffset
            ScrollbarMetrics(viewport, contentHeight, (scrolled / (contentHeight - viewport)).coerceIn(0f, 1f), avgItem, total)
        }
    }

    val thumbColor = if (dragging) palette.accent.toComposeColor() else palette.textDim.toComposeColor().copy(alpha = 0.55f)
    Box(
        modifier
            .fillMaxHeight()
            .width(12.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (metrics.value == null) return@awaitEachGesture // nothing to scroll
                    down.consume()
                    dragging = true
                    var lastY = down.position.y
                    // Track the thumb position locally (seeded from the current scroll) and accumulate
                    // drag deltas, so rapid moves don't fight the derived state's recomposition lag.
                    var frac = metrics.value?.fraction ?: 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        val dy = change.position.y - lastY
                        lastY = change.position.y
                        val m = metrics.value
                        if (dy != 0f && m != null) {
                            val track = size.height.toFloat()
                            val thumb = (m.viewport / m.contentHeight * track).coerceAtLeast(minThumbPx)
                            val travel = track - thumb
                            if (travel > 0f && m.avgItem > 0f) {
                                // Map the thumb's new track position to an absolute page index + offset
                                // and jump straight there. scrollBy(dy * factor) instead made
                                // LazyColumn measure/compose *every* page it scrolled past on the UI
                                // thread — pegging it for a 497-page PDF. scrollToItem jumps directly
                                // to the destination and only composes the landing window.
                                frac = (frac + dy / travel).coerceIn(0f, 1f)
                                val targetPx = frac * (m.contentHeight - m.viewport)
                                val index = (targetPx / m.avgItem).toInt().coerceIn(0, m.totalItems - 1)
                                val offset = (targetPx - index * m.avgItem).toInt().coerceAtLeast(0)
                                scope.launch { listState.scrollToItem(index, offset) }
                            }
                            change.consume()
                        }
                    }
                    dragging = false
                }
            }
            .drawBehind {
                val m = metrics.value ?: return@drawBehind
                val thumb = (m.viewport / m.contentHeight * size.height).coerceAtLeast(minThumbPx)
                // Slimmer than the strip that takes the finger.
                val wide = 4.dp.toPx()
                drawRoundRect(
                    color = thumbColor,
                    topLeft = Offset(size.width - wide - 2.dp.toPx(), (size.height - thumb) * m.fraction),
                    size = Size(wide, thumb),
                    cornerRadius = CornerRadius(wide / 2),
                )
            },
    )
}
