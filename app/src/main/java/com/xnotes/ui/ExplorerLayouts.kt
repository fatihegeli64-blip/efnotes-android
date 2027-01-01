package com.xnotes.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.settings.ExplorerSortKey
import com.xnotes.settings.ExplorerView
import com.xnotes.settings.TileSize
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Columns the gallery shows at [size] in [width]: covers near the size's own width, stretched or shrunk to fill the row. */
internal fun galleryColumns(width: Dp, size: TileSize): Int {
    val cover = when (size) { TileSize.S -> 128.dp; TileSize.M -> 172.dp; TileSize.L -> 250.dp; TileSize.XL -> 340.dp }
    return Math.round((width - GALLERY_EDGE * 2 + GALLERY_GAP) / (cover + GALLERY_GAP)).coerceAtLeast(1)
}

/** Between two covers in the gallery, and from the outer ones to the pane's edge. */
internal val GALLERY_GAP = 28.dp
private val GALLERY_EDGE = LIBRARY_IN

/** How wide a cover on the timeline is. */
internal fun timelineCard(size: TileSize): Dp = when (size) { TileSize.S -> 92.dp; TileSize.M -> 118.dp; TileSize.L -> 150.dp; TileSize.XL -> 190.dp }

/** List: the row of titles, the top folder's pinned notes on a shelf and a header of sortable column names, all scrolling away with the cards of rows under them. */
@Composable
internal fun ListBody(
    b: ExplorerBody,
    state: LazyListState,
    wide: Boolean,
    onSort: ((ExplorerSortKey) -> Unit)?,
    chips: @Composable () -> Unit,
    top: (LazyListScope.() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val line = ROW_LINE_IN + LIST_COVER + 16.dp + (if (b.host.selecting()) 38.dp else 0.dp)
    LazyColumn(state = state, modifier = modifier, contentPadding = PaddingValues(top = EXPLORER_HEADER, bottom = 96.dp)) {
        item(key = "chips", contentType = "chips") { chips() }
        top?.invoke(this)
        if (b.pinned.isNotEmpty()) {
            item(key = "pinned", contentType = "pinned") { PinnedShelf(b, whole = false, Modifier.padding(top = 4.dp, bottom = 8.dp)) }
        }
        item(key = "columnHeads", contentType = "columnHeads") {
            Row(Modifier.fillMaxWidth().height(40.dp).padding(start = line, end = 12.dp + LIST_MORE), verticalAlignment = Alignment.CenterVertically) {
                ColumnHead(stringResource(R.string.sort_name), ExplorerSortKey.NAME, b, onSort, Modifier.weight(1f))
                if (wide) {
                    ColumnHead(stringResource(R.string.page), null, b, null, Modifier.width(LIST_PAGES_W), TextAlign.End)
                    ColumnHead(stringResource(R.string.sort_size), ExplorerSortKey.SIZE, b, onSort, Modifier.width(LIST_SIZE_W), TextAlign.End)
                    val byCreated = b.view.sortKey == ExplorerSortKey.CREATED
                    ColumnHead(stringResource(if (byCreated) R.string.created else R.string.modified), if (byCreated) ExplorerSortKey.CREATED else ExplorerSortKey.MODIFIED, b, onSort, Modifier.width(LIST_WHEN_W), TextAlign.End)
                }
            }
        }
        // Folders in a row of their own head the first card; a group named for itself has its own.
        val first = b.groups.firstOrNull()?.takeIf { it.label.isEmpty() }
        val lead = b.folders + first?.items.orEmpty()
        card(b, lead, wide, line)
        b.groups.forEach { g ->
            if (g === first) return@forEach
            item(key = "group:${g.key}", contentType = "header") { GroupHeader(g.label, g.items.size, Modifier.padding(start = ROW_LINE_IN, top = 16.dp)) }
            card(b, g.items, wide, line)
        }
    }
}

/** One card of the list, built row by row. */
private fun LazyListScope.card(b: ExplorerBody, entries: List<BrowseEntry>, wide: Boolean, line: Dp) =
    itemsIndexed(entries, key = { _, e -> e.documentUri }, contentType = { _, _ -> "row" }) { i, e ->
        ListRow(b, e, wide, cardPiece(i, entries.size, line, 0.dp, b.host.isSelected(e) || b.host.isDropTarget(e)))
    }

@Composable
private fun ColumnHead(
    label: String,
    key: ExplorerSortKey?,
    b: ExplorerBody,
    onSort: ((ExplorerSortKey) -> Unit)?,
    modifier: Modifier,
    align: TextAlign = TextAlign.Start,
) {
    val palette = LocalPalette.current
    val active = key != null && b.view.sortKey == key
    val tint = (if (active) palette.accentInk else palette.textDim).toComposeColor()
    Row(
        modifier.fillMaxHeight().then(if (key != null && onSort != null) Modifier.clickable { onSort(key) } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (align == TextAlign.End) Arrangement.End else Arrangement.Start,
    ) {
        PanelText(label, size = 14f, color = tint, weight = FontWeight.SemiBold)
        if (active) {
            Spacer(Modifier.width(4.dp))
            Icon(if (b.view.descending) XnotesIcons.arrowDown else XnotesIcons.arrowUp, null, tint = tint, modifier = Modifier.size(14.dp))
        }
    }
}

/** Gallery: every item in the same frame with its name under it, folders first, under the chip row and any group headings. */
@Composable
internal fun GalleryBody(b: ExplorerBody, state: LazyGridState, columns: Int, chips: @Composable () -> Unit, top: (LazyGridScope.() -> Unit)?, modifier: Modifier = Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = state,
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(GALLERY_GAP),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(start = GALLERY_EDGE, end = GALLERY_EDGE, top = EXPLORER_HEADER, bottom = 96.dp),
    ) {
        item(key = "chips", span = { GridItemSpan(maxLineSpan) }, contentType = "chips") { Box(Modifier.reaching(GALLERY_EDGE)) { chips() } }
        top?.invoke(this)
        if (b.pinned.isNotEmpty()) {
            item(key = "pinned", span = { GridItemSpan(maxLineSpan) }, contentType = "pinned") { PinnedShelf(b, whole = true) }
        }
        // Efnotes: folders stand among the notebooks as big folders, the same size as them.
        items(b.folders, key = { it.documentUri }, contentType = { "folder" }) { BigFolderTile(b, it) }
        b.groups.forEach { g ->
            if (g.label.isNotEmpty()) {
                item(key = "group:${g.key}", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    SectionHeader(g.label, g.items.size)
                }
            }
            items(g.items, key = { it.documentUri }, contentType = { if (it.isDir) "folder" else "page" }) { e ->
                if (e.isDir) BigFolderTile(b, e) else GalleryItem(b, e)
            }
        }
    }
}

/** Takes in the room the grid leaves at its sides, so what stands over the covers keeps the same place in every layout. */
internal fun Modifier.reaching(edge: Dp) = layout { measurable, constraints ->
    val more = edge.roundToPx() * 2
    val placed = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + more, maxWidth = constraints.maxWidth + more))
    layout(constraints.maxWidth, placed.height) { placed.place(-more / 2, 0) }
}

/** A gallery shelf's or a section's heading: its icon and label, and how many stand under it. */
@Composable
private fun SectionHeader(label: String, count: Int, icon: ImageVector? = null) = Row(
    Modifier.padding(top = 4.dp).height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    val palette = LocalPalette.current
    if (icon != null) Icon(icon, null, tint = palette.accent.toComposeColor(), modifier = Modifier.size(18.dp))
    PanelText(label, size = 20f, weight = FontWeight.Bold)
    PanelText("$count", size = 15f, color = palette.textDim.toComposeColor())
}

/** The top folder's pinned notes on a shelf of their own that scrolls sideways, closed by the heading over the folder's own items. */
@Composable
private fun PinnedShelf(b: ExplorerBody, whole: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        SectionHeader(stringResource(R.string.favourites), b.pinned.size, icon = XnotesIcons.star)
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(b.pinned, key = { it.documentUri }) { PinnedCard(b, it, whole) }
        }
        Spacer(Modifier.height(16.dp))
        SectionHeader(b.restLabel, b.restCount)
    }
}

/**
 * Columns: one column per folder along the path from the top folder, then a preview of the picked file.
 * [levels] is that path, (document id, name) from the top down; [arrange] sorts and filters a folder's listing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColumnsBody(
    b: ExplorerBody,
    root: String,
    levels: List<Pair<String, String>>,
    refreshKey: Int,
    arrange: (List<BrowseEntry>) -> List<BrowseEntry>,
    picked: BrowseEntry?,
    onOpenFolder: (level: Int, BrowseEntry) -> Unit,
    onPickFile: (level: Int, BrowseEntry) -> Unit,
    preview: @Composable (BrowseEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val scroll = rememberScrollState()
    val rule = palette.rule.toComposeColor()
    val dim = palette.textDim.toComposeColor()
    // Keep the deepest column in view as the path grows; the new width lands a frame after the change.
    LaunchedEffect(levels.size, picked?.documentUri) { snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) } }
    BoxWithConstraints(modifier.padding(bottom = 4.dp).clip(MaterialTheme.shapes.medium).background(cardFill())) {
        val columnW = if (maxWidth < 900.dp) 196.dp else 260.dp
        val columnsW = (maxWidth - 280.dp).coerceAtLeast(columnW)
        Row(Modifier.fillMaxSize()) {
            Row(Modifier.width(minOf(columnsW, (columnW + 1.dp) * levels.size)).fillMaxHeight().horizontalScroll(scroll)) {
                levels.forEachIndexed { i, (docId, name) -> key(docId) {
                    val entries by produceState(b.editor.cachedChildren(root, docId), root, docId, refreshKey) {
                        value = withContext(Dispatchers.IO) { b.editor.browseChildren(root, docId) }
                    }
                    val shown = remember(entries, arrange) { entries?.let(arrange) }
                    val next = levels.getOrNull(i + 1)?.first
                    Column(Modifier.width(columnW).fillMaxHeight().padding(horizontal = 8.dp)) {
                        PanelText(name, Modifier.height(40.dp).padding(start = 10.dp, top = 11.dp), size = 14f, color = dim, weight = FontWeight.SemiBold)
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 80.dp)) {
                            items(shown.orEmpty(), key = { it.documentUri }) { e ->
                                val onPath = e.isDir && next != null && b.editor.browseDocId(e.documentUri) == next
                                val on = onPath || !e.isDir && picked?.documentUri == e.documentUri || b.host.isSelected(e)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .background(chosenWash(on))
                                        .combinedClickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = { if (e.isDir) onOpenFolder(i, e) else onPickFile(i, e) },
                                            onLongClick = { b.host.onLongClick(e) },
                                        )
                                        .alpha(b.dim(e))
                                        .padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(Modifier.width(LIST_COVER), contentAlignment = Alignment.Center) {
                                        if (e.isDir) Icon(XnotesIcons.folderFilled, null, tint = folderTint(b.colorOf(e)), modifier = Modifier.size(24.dp))
                                        else SmallCover(b, e, 22.dp)
                                    }
                                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        OpenMark(b, e)
                                        PanelText(b.label(e), size = 15f, color = chosenInk(on), weight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                                    }
                                    if (e.isDir) Icon(XnotesIcons.chevronRight, null, tint = chosenInk(on).copy(alpha = 0.5f), modifier = Modifier.size(16.dp)) else LockMark(b, e)
                                }
                            }
                        }
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(rule))
                } }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (picked != null) preview(picked) else EmptyNote(stringResource(R.string.pick_note_hint), Modifier.fillMaxSize())
            }
        }
    }
}

/** When [e] sits on the Timeline: the day it was created, or last saved when the view asks or no creation time is known. */
internal fun ExplorerView.timelineTime(e: BrowseEntry): Long = if (timelineByCreated && e.created > 0) e.created else e.modified

/**
 * Timeline: every file under the folder, a row per day it was created (or last saved) on, for one month at a
 * time. The month stands on a card above them, a dot for each file of a day; tapping a day scrolls to it.
 */
@Composable
internal fun TimelineBody(
    b: ExplorerBody,
    items: List<BrowseEntry>,
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    listState: LazyListState,
    chips: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = b.zone
    val today = remember(b.now) { Instant.ofEpochMilli(b.now).atZone(zone).toLocalDate() }
    val view = b.view
    val byDay = remember(items, month, view.timelineByCreated) {
        items.filter { view.timelineTime(it) > 0 }
            .groupBy { Instant.ofEpochMilli(view.timelineTime(it)).atZone(zone).toLocalDate() }
            .filterKeys { YearMonth.from(it) == month }
            .toSortedMap(compareByDescending { it })
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val card = timelineCard(b.view.tileSize)
    // The chip row and the month scroll away with the days, which start after them.
    val lead = 2
    LazyColumn(state = listState, modifier = modifier, contentPadding = PaddingValues(top = EXPLORER_HEADER, bottom = 96.dp)) {
        item(key = "chips", contentType = "chips") { chips() }
        item(key = "month", contentType = "month") {
            MonthCard(b.words, month, today, counts = { byDay[it]?.size ?: 0 }, onMonth) { date ->
                val index = byDay.keys.indexOf(date)
                if (index >= 0) scope.launch { listState.scrollToItem(lead + index, -with(density) { EXPLORER_HEADER.roundToPx() }) }
            }
        }
        if (byDay.isEmpty()) {
            item(key = "none", contentType = "none") { EmptyNote(stringResource(if (view.timelineByCreated) R.string.nothing_created_in else R.string.nothing_saved_in, b.words.month(month.month))) }
        } else {
            byDay.forEach { (date, files) ->
                item(key = date.toString(), contentType = "day") { TimelineDay(b, date, today, files, card) }
            }
        }
    }
}

/** The most dots a day carries: one for each of its files, up to these. */
private const val DAY_DOTS = 3

/** A month on a card: its name, the ways to the ones about it, and its days, each over a dot for every file it has. */
@Composable
private fun MonthCard(words: ExplorerWords, month: YearMonth, today: LocalDate, counts: (LocalDate) -> Int, onMonth: (YearMonth) -> Unit, onDay: (LocalDate) -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    Column(Modifier.fillMaxWidth().widthIn(max = 760.dp).clip(MaterialTheme.shapes.medium).background(cardFill()).padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 14.dp)) {
        Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            PanelText(words.monthYear(month.month, month.year), Modifier.weight(1f).padding(start = 14.dp), size = 20f, weight = FontWeight.Bold)
            PillIcon(XnotesIcons.chevronLeft, stringResource(R.string.previous_month)) { onMonth(month.minusMonths(1)) }
            PillIcon(XnotesIcons.chevronRight, stringResource(R.string.next_month), enabled = month < YearMonth.from(today)) { onMonth(month.plusMonths(1)) }
        }
        Row(Modifier.fillMaxWidth().height(26.dp), verticalAlignment = Alignment.CenterVertically) {
            java.time.DayOfWeek.entries.forEach { d ->
                PanelText(words.shortWeekday(d), Modifier.weight(1f), size = 13f, color = palette.textDim.toComposeColor(), weight = FontWeight.SemiBold, align = TextAlign.Center)
            }
        }
        val before = month.atDay(1).dayOfWeek.value - 1
        for (week in 0 until (before + month.lengthOfMonth() + 6) / 7) Row(Modifier.fillMaxWidth().padding(top = if (week == 0) 0.dp else 4.dp)) {
            for (i in 0 until 7) {
                val d = week * 7 + i - before + 1
                if (d !in 1..month.lengthOfMonth()) { Spacer(Modifier.weight(1f)); continue }
                val date = month.atDay(d)
                val n = counts(date)
                Column(
                    Modifier.weight(1f).height(46.dp).clickable(remember { MutableInteractionSource() }, indication = null, enabled = n > 0) { onDay(date) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val now = date == today
                    Box(Modifier.size(34.dp).then(if (now) Modifier.background(accent, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                        PanelText("$d", color = (if (now) palette.onAccent else if (date.isAfter(today)) palette.textFaint else palette.text).toComposeColor(), weight = if (now) FontWeight.SemiBold else FontWeight.Normal)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(minOf(n, DAY_DOTS)) { Box(Modifier.size(6.dp).background(accent, CircleShape)) } }
                }
            }
        }
    }
}

/** A day on the timeline: its number and weekday, and the covers of what it has in a row that slides. */
@Composable
private fun TimelineDay(b: ExplorerBody, date: LocalDate, today: LocalDate, files: List<BrowseEntry>, card: Dp) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(start = LIBRARY_IN, top = 22.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        Column(Modifier.width(74.dp).padding(top = 2.dp)) {
            PanelText("${date.dayOfMonth}", size = 30f, weight = FontWeight.Bold)
            PanelText(b.words.weekday(date.dayOfWeek), size = 15f, color = palette.textDim.toComposeColor())
            val rel = when (date) {
                today -> b.words.today
                today.minusDays(1) -> b.words.yesterday
                else -> null
            }
            if (rel != null) PanelText(rel, size = 15f, color = palette.accentInk.toComposeColor(), weight = FontWeight.SemiBold)
        }
        // Its covers' shades reach past them, so the row keeps a little room about them.
        LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(26.dp), contentPadding = PaddingValues(start = 4.dp, end = LIBRARY_IN, bottom = 4.dp)) {
            items(files.sortedByDescending { b.view.timelineTime(it) }, key = { it.documentUri }) { TimelineCard(b, it, card) }
        }
    }
}
