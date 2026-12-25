package com.xnotes.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.settings.ExplorerLayout
import com.xnotes.settings.ExplorerSortKey
import com.xnotes.settings.ExplorerView
import com.xnotes.settings.FolderPlacement
import com.xnotes.settings.GroupBy
import com.xnotes.settings.ThumbShape
import com.xnotes.settings.TileSize
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.nested
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt

internal fun layoutIcon(l: ExplorerLayout): ImageVector = when (l) {
    ExplorerLayout.GRID -> XnotesIcons.layoutGrid
    ExplorerLayout.GALLERY -> XnotesIcons.gallery
    ExplorerLayout.LIST -> XnotesIcons.list
    ExplorerLayout.COLUMNS -> XnotesIcons.columns
    ExplorerLayout.TIMELINE -> XnotesIcons.timeline
}

/** Which way a sort runs, in words that fit its field: A to Z, Newest first, Largest first. */
@Composable
internal fun directionLabel(k: ExplorerSortKey, descending: Boolean): String = when (k) {
    ExplorerSortKey.NAME -> if (descending) stringResource(R.string.sort_z_to_a) else stringResource(R.string.sort_a_to_z)
    ExplorerSortKey.SIZE -> if (descending) stringResource(R.string.largest_first) else stringResource(R.string.smallest_first)
    else -> if (descending) stringResource(R.string.newest_first) else stringResource(R.string.oldest_first)
}

/** Height of the explorer's header, which floats over the files once they scroll under it. */
internal val EXPLORER_HEADER = 56.dp

/** Keeps a pointer from reaching whatever lies under this element, without consuming it. */
private val BlockPointer = Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }

/** A floating control's own surface, edge and shadow, faded in by [lift] (0 to 1) while files scroll under it. */
internal fun Modifier.floatingBacking(lift: () -> Float, shape: Shape, fill: Color, edge: Color, shadow: () -> Float = lift): Modifier = this
    .graphicsLayer {
        shadowElevation = 3.dp.toPx() * shadow()
        this.shape = shape
        clip = false
    }
    .drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val stroke = Stroke(1.dp.toPx())
        onDrawBehind {
            val l = lift()
            if (l > 0f) {
                drawOutline(outline, fill.copy(alpha = fill.alpha * l))
                drawOutline(outline, edge.copy(alpha = edge.alpha * l), style = stroke)
            }
        }
    }
    .then(BlockPointer)

/** Side padding that grows from nothing to [pad] with [lift], giving a floating pill room for its rounded ends. */
internal fun Modifier.liftPadding(lift: () -> Float, pad: Dp): Modifier = layout { measurable, constraints ->
    val p = (pad.toPx() * lift()).roundToInt()
    val placeable = measurable.measure(constraints.offset(horizontal = -2 * p))
    layout(placeable.width + 2 * p, placeable.height) { placeable.place(p, 0) }
}

/** The header's segmented control for jumping between layouts. */
@Composable
internal fun LayoutSwitcher(layouts: List<ExplorerLayout>, current: ExplorerLayout, lift: () -> Float = { 0f }, onPick: (ExplorerLayout) -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    val inner = shape.nested(3.dp, LocalDensity.current)
    // The same strip as every other row of choices, on a card's fill since it lies on the desk.
    Row(
        Modifier.height(40.dp).floatingBacking(lift, shape, palette.surface.toComposeColor(), Color.Transparent)
            .clip(shape).background(cardFill()).padding(3.dp),
    ) {
        layouts.forEach { l ->
            val on = l == current
            Tooltip(stringResource(l.labelRes)) {
                Box(
                    Modifier
                        .width(40.dp)
                        .height(34.dp)
                        .clip(inner)
                        .background(if (on) palette.selectionBackground.toComposeColor() else Color.Transparent)
                        .clickable { onPick(l) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(layoutIcon(l), stringResource(l.labelRes), tint = (if (on) palette.selectionForeground else palette.textDim).toComposeColor(), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** A plain icon button in the explorer's header and bars, named by a tooltip. */
@Composable
internal fun ExplorerIcon(icon: ImageVector, desc: String, tint: Color? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Tooltip(desc) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(40.dp)) {
            Icon(
                icon, desc,
                tint = (tint ?: palette.text.toComposeColor()).copy(alpha = if (enabled) 1f else 0.35f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** A heading over one group of items: its name and how many it holds. */
@Composable
internal fun GroupHeader(label: String, count: Int, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Row(modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = palette.text.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)
        Text("$count", color = palette.textDim.toComposeColor(), fontSize = 13.sp)
    }
}


/** A small label pinned over a thumbnail: the kind of note, or its page count. */
@Composable
internal fun TileBadge(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier
            .height(22.dp)
            .clip(shape)
            .background(palette.bg.withAlpha(if (palette.isDark) 200 else 235).toComposeColor())
            .border(1.dp, palette.border.toComposeColor(), shape)
            .padding(start = 6.dp, end = if (text.isEmpty()) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(13.dp))
        if (text.isNotEmpty()) Text(text, color = palette.text.toComposeColor(), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** The select-mode circle on a tile, filled with a check once the tile is picked. */
@Composable
internal fun CheckRing(selected: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Box(
        modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) palette.accent.toComposeColor() else Color.White.copy(alpha = 0.8f))
            .border(if (selected) 2.dp else 1.5.dp, if (selected) palette.accent.toComposeColor() else Color.Black.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(XnotesIcons.check, null, tint = palette.onAccent.toComposeColor(), modifier = Modifier.size(14.dp))
    }
}

/** A square checkbox for list rows in select mode. */
@Composable
internal fun RowCheck(selected: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.extraSmall
    Box(
        modifier
            .size(18.dp)
            .clip(shape)
            .background(if (selected) palette.accent.toComposeColor() else Color.Transparent)
            .border(2.dp, if (selected) palette.accent.toComposeColor() else palette.textDim.toComposeColor(), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(XnotesIcons.check, null, tint = palette.onAccent.toComposeColor(), modifier = Modifier.size(12.dp))
    }
}

/** Every value control in the View menu is this wide, so their edges line up down a card. */
private val PICKER_WIDTH = 236.dp

private val VIEW_MENU_WIDTH = 380.dp

/** What the files show beside their names: [pills] under [label], ticked on or off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShowPills(label: String, pills: @Composable () -> Unit) = Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
    CardLabel(label)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { pills() }
}

@Composable
private fun ShowPill(label: String, on: Boolean, onClick: () -> Unit) = CheckPill(label, on, height = 34.dp, tight = true, onClick = onClick)

/** The folder the library shows: its [name], where it is ([path], when its provider says) and the ways to another or to none. */
internal class LibraryFolder(val name: String, val path: String?, val onChange: () -> Unit, val onForget: () -> Unit)

/** Where a folder its provider calls [docId] is, as its names one after another; null when [name] is not at the end of what it says. */
internal fun folderPath(docId: String, name: String): String? =
    docId.substringAfter(':', "").trim('/').takeIf { it.substringAfterLast('/') == name }?.replace("/", " / ")

/**
 * The explorer's View menu: every setting of [view] its layout uses, applied as it's tapped.
 * [everyFolder] is whether one view serves every folder; off, each folder keeps its own. [wideRows]
 * is whether the list has room for its columns, which show the time and the size whatever is picked.
 */
@Composable
internal fun ViewOptionsMenu(
    view: ExplorerView,
    layouts: List<ExplorerLayout>,
    everyFolder: Boolean,
    onChange: (ExplorerView) -> Unit,
    onReset: () -> Unit,
    onEveryFolder: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    folder: LibraryFolder,
    onSelectAll: () -> Unit,
    /** Whether the Timeline takes in what is in the folders below; null for the layouts that never do. */
    below: Boolean? = null,
    onBelow: (Boolean) -> Unit = {},
    wideRows: Boolean = false,
) {
    var atFolder by remember { mutableStateOf(false) }
    val title = stringResource(if (atFolder) R.string.main_folder else R.string.toolbar_view)
    ToolMenu(
        title,
        onDismiss,
        width = VIEW_MENU_WIDTH,
        scale = PANEL_SCALE,
        onBack = if (atFolder) ({ atFolder = false }) else null,
        action = if (atFolder) null else ({ ResetChip(title, ask = false, onReset = onReset) }),
    ) {
        AnimatedContent(
            atFolder,
            transitionSpec = {
                (slideInHorizontally(Motion.medium()) { if (targetState) it / 4 else -it / 4 } + fadeIn(Motion.medium()))
                    .togetherWith(slideOutHorizontally(Motion.medium()) { if (targetState) -it / 4 else it / 4 } + fadeOut(Motion.small()))
            },
            label = "viewMenu",
        ) { inner ->
            CompositionLocalProvider(LocalPageShown provides (inner == atFolder)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (inner) MainFolder(folder, onDismiss)
                    else {
                        LayoutCard(view, layouts, below, onBelow, wideRows, onChange)
                        if (view.layout != ExplorerLayout.TIMELINE) SortCard(view, onChange)
                        MenuCard(buildList<MenuGroup> {
                            if (view.layout != ExplorerLayout.COLUMNS && view.layout != ExplorerLayout.TIMELINE) add {
                                val groups = GroupBy.entries
                                MenuChoice(stringResource(R.string.opt_group_by), groups.map { stringResource(it.labelRes) }, groups.indexOf(view.groupBy)) { onChange(view.copy(groupBy = groups[it])) }
                            }
                            if (view.layout != ExplorerLayout.TIMELINE) add {
                                val places = FolderPlacement.entries
                                MenuChoice(
                                    stringResource(R.string.kind_folders),
                                    places.map { stringResource(if (it == FolderPlacement.TOP) R.string.folders_on_top_short else it.labelRes) },
                                    places.indexOf(view.folders),
                                ) { onChange(view.copy(folders = places[it])) }
                            }
                            add { MenuSwitch(stringResource(R.string.view_every_folder), everyFolder, onChange = onEveryFolder) }
                        })
                        PanelCard(padding = NO_ROOM) {
                            CardRow(stringResource(R.string.select_all), XnotesIcons.selectAll) { onDismiss(); onSelectAll() }
                            CardDivider(46.dp)
                            CardRow(stringResource(R.string.main_folder), XnotesIcons.folder, value = folder.name, more = true) { atFolder = true }
                        }
                    }
                }
            }
        }
    }
}

/** How the files are drawn: the layout, how large, and what only that layout has to say. */
@Composable
private fun LayoutCard(view: ExplorerView, layouts: List<ExplorerLayout>, below: Boolean?, onBelow: (Boolean) -> Unit, wideRows: Boolean, onChange: (ExplorerView) -> Unit) {
    val layout = view.layout
    MenuCard(buildList<MenuGroup> {
        add {
            Column(Modifier.padding(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 12.dp)) {
                TileGrid(layouts.size, layouts.size, gap = 7.dp) { i, m ->
                    val l = layouts[i]
                    LayoutTile(layoutIcon(l), stringResource(l.shortRes), l == layout, m) { onChange(view.copy(layout = l)) }
                }
            }
            if (layout != ExplorerLayout.LIST && layout != ExplorerLayout.COLUMNS) SizeRow(view, onChange)
        }
        when (layout) {
            ExplorerLayout.LIST -> {
                add { MenuSwitch(stringResource(R.string.opt_compact_rows), view.compactRows) { onChange(view.copy(compactRows = it)) } }
                if (!wideRows && !view.compactRows) add {
                    ShowPills(stringResource(R.string.opt_show_on_rows)) {
                        ShowPill(stringResource(R.string.show_time), view.showTime) { onChange(view.copy(showTime = !view.showTime)) }
                        ShowPill(stringResource(R.string.sort_size), view.showSize) { onChange(view.copy(showSize = !view.showSize)) }
                    }
                }
            }
            ExplorerLayout.TIMELINE -> {
                add {
                    MenuChoice(
                        stringResource(R.string.opt_place_by),
                        listOf(stringResource(R.string.created), stringResource(R.string.modified)),
                        if (view.timelineByCreated) 0 else 1,
                    ) { onChange(view.copy(timelineByCreated = it == 0)) }
                }
                if (below != null) add { MenuSwitch(stringResource(R.string.include_subfolders), below, onChange = onBelow) }
                add { MenuSwitch(stringResource(R.string.show_kind_mark), view.showKind) { onChange(view.copy(showKind = it)) } }
            }
            ExplorerLayout.GRID -> {
                add {
                    MenuSwitch(stringResource(R.string.opt_whole_page_thumbs), view.thumb == ThumbShape.PAGE) {
                        onChange(view.copy(thumb = if (it) ThumbShape.PAGE else ThumbShape.TOP))
                    }
                }
                add { MenuSwitch(stringResource(R.string.show_page_count), view.showPages) { onChange(view.copy(showPages = it)) } }
            }
            else -> Unit
        }
    })
}

/** How large the covers stand, between a small grid and a large one. */
@Composable
private fun SizeRow(view: ExplorerView, onChange: (ExplorerView) -> Unit) {
    val dim = LocalPalette.current.textDim.toComposeColor()
    val sizes = TileSize.entries
    MenuRow(stringResource(R.string.opt_tile_size)) {
        Icon(XnotesIcons.layoutGrid, null, tint = dim, modifier = Modifier.size(15.dp))
        Slider(
            value = view.tileSize.ordinal.toFloat(),
            onValueChange = { v ->
                val size = sizes[v.roundToInt().coerceIn(0, sizes.lastIndex)]
                if (size != view.tileSize) onChange(view.copy(tileSize = size))
            },
            valueRange = 0f..sizes.lastIndex.toFloat(),
            steps = sizes.size - 2,
            colors = NoTicks,
            modifier = Modifier.padding(horizontal = 10.dp).width(PICKER_WIDTH - 60.dp).height(32.dp),
        )
        Icon(XnotesIcons.layoutGrid, null, tint = dim, modifier = Modifier.size(22.dp))
    }
}

/** What the files are ordered by, and which way round. */
@Composable
private fun SortCard(view: ExplorerView, onChange: (ExplorerView) -> Unit) = PanelCard(padding = PaddingValues(14.dp)) {
    CardLabel(stringResource(R.string.sort_by))
    val keys = listOf(ExplorerSortKey.MODIFIED, ExplorerSortKey.CREATED, ExplorerSortKey.NAME, ExplorerSortKey.SIZE)
    TileGrid(keys.size, keys.size, gap = 7.dp) { i, m ->
        val k = keys[i]
        LayoutTile(sortIcon(k), sortWord(k), k == view.sortKey, m) {
            if (k != view.sortKey) onChange(view.copy(sortKey = k, descending = k != ExplorerSortKey.NAME))
        }
    }
    Spacer(Modifier.height(10.dp))
    // Names read A to Z first; dates and sizes newest and largest first.
    val orders = if (view.sortKey == ExplorerSortKey.NAME) listOf(false, true) else listOf(true, false)
    PanelSegmented(orders.map { directionLabel(view.sortKey, it) }, orders.indexOf(view.descending), { onChange(view.copy(descending = orders[it])) }, height = 32.dp)
}

/** The library's own folder: which it is, another in its place, or none. */
@Composable
private fun MainFolder(folder: LibraryFolder, onDismiss: () -> Unit) {
    PanelCard(padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FolderPicture(null, 44.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                PanelText(folder.name, size = 15f, weight = FontWeight.SemiBold)
                if (folder.path != null) PanelText(folder.path, size = 12.5f, color = LocalPalette.current.textDim.toComposeColor())
            }
        }
    }
    PanelCard(padding = NO_ROOM) {
        CardRow(stringResource(R.string.choose_other_folder), XnotesIcons.folder) { onDismiss(); folder.onChange() }
        CardDivider(46.dp)
        CardRow(stringResource(R.string.forget_folder), XnotesIcons.unlink, danger = true) { onDismiss(); folder.onForget() }
    }
}

private fun sortIcon(k: ExplorerSortKey): ImageVector = when (k) {
    ExplorerSortKey.MODIFIED -> XnotesIcons.clock
    ExplorerSortKey.CREATED -> XnotesIcons.calendar
    ExplorerSortKey.NAME -> XnotesIcons.fontFace
    ExplorerSortKey.SIZE -> XnotesIcons.database
}

/** What a sort goes by, in a word that fits its tile. */
@Composable
private fun sortWord(k: ExplorerSortKey): String = stringResource(
    when (k) {
        ExplorerSortKey.MODIFIED -> R.string.sort_modified_short
        ExplorerSortKey.CREATED -> R.string.sort_created_short
        ExplorerSortKey.NAME -> R.string.sort_name
        ExplorerSortKey.SIZE -> R.string.sort_size
    },
)

/** A choice as its icon over its name; the chosen one is outlined in the accent. */
@Composable
private fun LayoutTile(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    val accent = palette.accent.toComposeColor()
    val ink = if (on) accent else palette.text.toComposeColor().copy(alpha = 0.8f)
    Column(
        modifier.height(62.dp).clip(shape)
            .then(if (on) Modifier.background(accent.copy(alpha = 0.05f)) else Modifier)
            .border(if (on) 2.dp else 1.dp, if (on) accent else palette.border.toComposeColor(), shape)
            .selectable(on, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
        Text(label, color = ink, fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One of a few [options], all in view beside the [label]. */
@Composable
private fun MenuChoice(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    MenuRow(label) {
        Box(Modifier.width(PICKER_WIDTH)) { PanelSegmented(options, selected, onPick, height = 30.dp, weight = { 0.6f + options[it].length * 0.1f }) }
    }
}

/** A layout's name where five of them stand side by side. */
private val ExplorerLayout.shortRes: Int
    get() = when (this) {
        ExplorerLayout.COLUMNS -> R.string.layout_columns_short
        ExplorerLayout.TIMELINE -> R.string.layout_timeline_short
        else -> labelRes
    }

/** A value on a sunken field as [RowButton] is, ringed in the accent while its list is open; Preferences shares it. */
@Composable
internal fun PickerField(
    value: String,
    icon: ImageVector?,
    open: Boolean,
    modifier: Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    Row(
        modifier
            .height(36.dp)
            .clip(shape)
            .background(panelColors().well)
            .border(1.dp, (if (open) palette.accent else palette.border).toComposeColor(), shape)
            .clickable(enabled = enabled, role = Role.DropdownList, onClick = onClick)
            .padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = palette.accent.toComposeColor(), modifier = Modifier.size(16.dp))
        leading?.invoke()
        Text(value, color = (if (enabled) palette.text else palette.disabled).toComposeColor(), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(if (open) XnotesIcons.chevronUp else XnotesIcons.chevronDown, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(16.dp))
    }
}

/** A thin rule across the explorer, like the one under the Columns header. */
@Composable
internal fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.border.toComposeColor()))
}

/** Dim, centred text filling an empty explorer body. */
@Composable
internal fun EmptyNote(text: String, modifier: Modifier = Modifier) {
    Box(modifier.heightIn(min = 160.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(text, color = LocalPalette.current.textDim.toComposeColor(), fontSize = 14.sp, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
    }
}
