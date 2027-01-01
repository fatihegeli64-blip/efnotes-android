package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.settings.ExplorerLayout
import com.xnotes.settings.ExplorerSortKey
import com.xnotes.settings.ExplorerView
import com.xnotes.settings.FolderPlacement
import com.xnotes.settings.GroupBy
import com.xnotes.settings.TileSize
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.min

internal fun layoutIcon(l: ExplorerLayout): ImageVector = when (l) {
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

/** Height of the library's top row, which floats over the files as they scroll under it. */
internal val EXPLORER_HEADER = 64.dp

/** A heading over one group of items: its name and how many it holds. */
@Composable
internal fun GroupHeader(label: String, count: Int, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Row(modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelText(label, size = 15f, color = palette.textDim.toComposeColor(), weight = FontWeight.SemiBold)
        PanelText("$count", size = 15f, color = palette.textFaint.toComposeColor())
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

/** The mark of an item that can be picked, over its picture: a white ring, or filled and ticked. */
@Composable
internal fun CheckRing(selected: Boolean, modifier: Modifier = Modifier) =
    if (selected) RoundCheck(true, modifier) else Box(modifier.size(24.dp).background(Color.White.copy(alpha = 0.35f), CircleShape).border(1.6.dp, Color.White, CircleShape).paintedRim())

/** A faint line about a white ring, so it stands out on a white page too. */
private fun Modifier.paintedRim(): Modifier = drawBehind { drawCircle(Color.Black.copy(alpha = 0.18f), size.minDimension / 2 + 0.5.dp.toPx(), style = Stroke(1.dp.toPx())) }

/** The mark of a list row in select mode. */
@Composable
internal fun RowCheck(selected: Boolean, modifier: Modifier = Modifier) = RoundCheck(selected, modifier, 22.dp)

/** The folder the library shows: its [name], where it is ([path], when its provider says) and the ways to another or to none. */
internal class LibraryFolder(val name: String, val path: String?, val onChange: () -> Unit, val onForget: () -> Unit)

/** Where a folder its provider calls [docId] is, as its names one after another; null when [name] is not at the end of what it says. */
internal fun folderPath(docId: String, name: String): String? =
    docId.substringAfter(':', "").trim('/').takeIf { it.substringAfterLast('/') == name }?.replace("/", " / ")

/** The pages of the [ViewMenu]: itself, and what its rows with more behind them open. */
private enum class ViewPage { MAIN, GROUP, FOLDERS, SIZE, ROWS, DAYS, LIBRARY }

/**
 * The library's View menu: every setting of [view] its layout uses, applied as it's tapped.
 * [everyFolder] is whether one view serves every folder; off, each folder keeps its own. [wideRows]
 * is whether the list has room for its columns, which show the time and the size whatever is picked.
 */
@Composable
internal fun ViewMenu(
    open: Boolean,
    view: ExplorerView,
    layouts: List<ExplorerLayout>,
    everyFolder: Boolean,
    onChange: (ExplorerView) -> Unit,
    onEveryFolder: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    folder: LibraryFolder,
    onPick: () -> Unit,
    /** Whether the Timeline takes in what is in the folders below; null for the layouts that never do. */
    below: Boolean? = null,
    onBelow: (Boolean) -> Unit = {},
    wideRows: Boolean = false,
) = TileMenu(open, onDismiss, 280.dp) {
    var page by remember { mutableStateOf(ViewPage.MAIN) }
    val layout = view.layout
    val timeline = layout == ExplorerLayout.TIMELINE
    if (page != ViewPage.MAIN) BackHandler { page = ViewPage.MAIN }
    @Composable
    fun head(title: Int) = MenuPageHead(stringResource(title)) { page = ViewPage.MAIN }
    when (page) {
        ViewPage.MAIN -> {
            TileRow { layouts.forEach { l -> LayoutTile(l, l == layout) { onChange(view.copy(layout = l)) } } }
            CardRow(stringResource(R.string.pick_items), XnotesIcons.circleCheck) { onDismiss(); onPick() }
            if (!timeline) Column {
                listOf(ExplorerSortKey.MODIFIED, ExplorerSortKey.CREATED, ExplorerSortKey.NAME, ExplorerSortKey.SIZE).forEach { k ->
                    val on = k == view.sortKey
                    // Tapped again, the one in use turns round.
                    PickRow(sortWord(k), on, end = if (!on) null else if (view.descending) XnotesIcons.chevronDown else XnotesIcons.chevronUp, endLabel = directionLabel(k, view.descending)) {
                        onChange(if (on) view.copy(descending = !view.descending) else view.copy(sortKey = k, descending = k != ExplorerSortKey.NAME))
                    }
                }
            }
            Column {
                if (layout == ExplorerLayout.GALLERY || layout == ExplorerLayout.LIST) PickRow(stringResource(R.string.opt_group_by), note = stringResource(view.groupBy.labelRes), more = true) { page = ViewPage.GROUP }
                if (!timeline) PickRow(stringResource(R.string.kind_folders), note = placeWord(view.folders), more = true) { page = ViewPage.FOLDERS }
                if (layout == ExplorerLayout.GALLERY || timeline) PickRow(stringResource(R.string.opt_tile_size), note = sizeWord(view.tileSize), more = true) { page = ViewPage.SIZE }
                if (layout == ExplorerLayout.LIST) {
                    if (!wideRows && !view.compactRows) PickRow(
                        stringResource(R.string.opt_show_on_rows),
                        note = listOfNotNull(stringResource(R.string.show_time).takeIf { view.showTime }, stringResource(R.string.sort_size).takeIf { view.showSize }).joinToString(", ").ifEmpty { stringResource(R.string.none) },
                        more = true,
                    ) { page = ViewPage.ROWS }
                    PickRow(stringResource(R.string.opt_compact_rows), view.compactRows) { onChange(view.copy(compactRows = !view.compactRows)) }
                }
                if (timeline) {
                    PickRow(stringResource(R.string.opt_place_by), note = stringResource(if (view.timelineByCreated) R.string.sort_by_created else R.string.sort_by_modified), more = true) { page = ViewPage.DAYS }
                    if (below != null) PickRow(stringResource(R.string.include_subfolders), below) { onBelow(!below) }
                }
            }
            Column {
                PickRow(stringResource(R.string.view_every_folder), everyFolder) { onEveryFolder(!everyFolder) }
                PickRow(stringResource(R.string.main_folder), note = folder.name, more = true) { page = ViewPage.LIBRARY }
            }
        }
        ViewPage.GROUP -> { head(R.string.opt_group_by); Column { GroupBy.entries.forEach { g -> PickRow(stringResource(g.labelRes), g == view.groupBy) { onChange(view.copy(groupBy = g)) } } } }
        ViewPage.FOLDERS -> { head(R.string.kind_folders); Column { FolderPlacement.entries.forEach { f -> PickRow(placeWord(f), f == view.folders) { onChange(view.copy(folders = f)) } } } }
        ViewPage.SIZE -> { head(R.string.opt_tile_size); Column { TileSize.entries.forEach { z -> PickRow(sizeWord(z), z == view.tileSize) { onChange(view.copy(tileSize = z)) } } } }
        ViewPage.ROWS -> {
            head(R.string.opt_show_on_rows)
            Column {
                PickRow(stringResource(R.string.show_time), view.showTime) { onChange(view.copy(showTime = !view.showTime)) }
                PickRow(stringResource(R.string.sort_size), view.showSize) { onChange(view.copy(showSize = !view.showSize)) }
            }
        }
        ViewPage.DAYS -> {
            head(R.string.opt_place_by)
            Column {
                PickRow(stringResource(R.string.sort_by_created), view.timelineByCreated) { onChange(view.copy(timelineByCreated = true)) }
                PickRow(stringResource(R.string.sort_by_modified), !view.timelineByCreated) { onChange(view.copy(timelineByCreated = false)) }
            }
        }
        // The library's own folder: which it is, another in its place, or none.
        ViewPage.LIBRARY -> {
            head(R.string.main_folder)
            Row(Modifier.padding(horizontal = MENU_IN, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                FolderPicture(null, 40.dp)
                Column(Modifier.padding(start = 12.dp)) {
                    PanelText(folder.name, weight = FontWeight.SemiBold)
                    if (folder.path != null) PanelText(folder.path, size = 13f, color = LocalPalette.current.textDim.toComposeColor(), maxLines = 2)
                }
            }
            Column {
                CardRow(stringResource(R.string.choose_other_folder), XnotesIcons.folder) { onDismiss(); folder.onChange() }
                CardRow(stringResource(R.string.forget_folder), XnotesIcons.unlink, danger = true) { onDismiss(); folder.onForget() }
            }
        }
    }
}

@Composable
private fun placeWord(f: FolderPlacement): String = stringResource(if (f == FolderPlacement.TOP) R.string.folders_on_top_short else f.labelRes)

@Composable
private fun sizeWord(z: TileSize): String = stringResource(
    when (z) {
        TileSize.S -> R.string.size_s
        TileSize.M -> R.string.size_m
        TileSize.L -> R.string.size_l
        TileSize.XL -> R.string.size_xl
    },
)

/** What a sort goes by. */
@Composable
private fun sortWord(k: ExplorerSortKey): String = stringResource(
    when (k) {
        ExplorerSortKey.MODIFIED -> R.string.sort_by_modified
        ExplorerSortKey.CREATED -> R.string.sort_by_created
        ExplorerSortKey.NAME -> R.string.sort_name
        ExplorerSortKey.SIZE -> R.string.sort_size
    },
)

/** A layout as its icon alone; the one in use lies on the accent's wash. */
@Composable
private fun RowScope.LayoutTile(layout: ExplorerLayout, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.weight(1f).height(37.dp).clip(MaterialTheme.shapes.small).background(chosenWash(on)).selectable(on, role = Role.RadioButton, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Icon(layoutIcon(layout), stringResource(layout.labelRes), tint = chosenInk(on), modifier = Modifier.size(23.dp)) }

/** What a row is set to, at its end, with the mark of a list that opens over it; [leading] stands before the words. */
@Composable
internal fun PickerField(
    value: String,
    open: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier.height(40.dp).clip(MaterialTheme.shapes.small).background(chosenWash(open))
            .clickable(enabled = enabled, role = Role.DropdownList, onClick = onClick).padding(horizontal = PICKER_IN),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) { PickedValue(value, enabled, leading) }
}

/** How far in a [PickerField]'s words stand: its touch reaches past them. */
internal val PICKER_IN = 8.dp

/** A thin rule across the explorer, like the one under the Columns header. */
@Composable
internal fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.rule.toComposeColor()))
}

/** Dim, centred text filling an empty explorer body. */
@Composable
internal fun EmptyNote(text: String, modifier: Modifier = Modifier) {
    Box(modifier.heightIn(min = 160.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
        PanelText(text, color = LocalPalette.current.textDim.toComposeColor(), align = TextAlign.Center, maxLines = 4)
    }
}
