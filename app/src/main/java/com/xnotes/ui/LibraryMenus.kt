package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.sync.Mark
import com.xnotes.core.util.DocumentKind
import com.xnotes.platform.sync.SyncEngine
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: what the library offers for a notebook or a folder. The menu is tiles for what is wanted most over
 * cards of the rest, and what it leads to (sharing, a folder's colour) turns inside it instead of opening elsewhere.
 */

/** The colours a folder is offered; the first is none of its own, which is the theme's. */
internal val FOLDER_COLORS: List<Rgba?> = listOf(null) +
    listOf(0xE05252, 0xF0913A, 0xE6BA2E, 0x529E6E, 0x2F9C95, 0x3F6FB6, 0x33507F, 0x8B64C9, 0xD96BA0, 0x9A6B4B, 0x6B7280)
        .map { Rgba(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) }

/** What a folder of the colour [c] is drawn in: the colour itself, or the theme's. */
@Composable
internal fun folderTint(c: Rgba?): Color = c?.toComposeColor() ?: LocalPalette.current.accent.toComposeColor()

/** Every colour round a disc: what stands for a colour of one's own. */
internal val EVERY_COLOUR = Brush.sweepGradient(
    listOf(Color(0xFFE05252), Color(0xFFE6BA2E), Color(0xFF52A06E), Color(0xFF3FA6C9), Color(0xFF3F6FB6), Color(0xFF8B64C9), Color(0xFFE05252)),
)

/** The gold of a favourite's star. */
internal val FAVOURITE = Color(0xFFF2B02E)

/** The room a card leaves about rows that keep their own. */
internal val NO_ROOM = PaddingValues(0.dp)

/** A small folder of the colour [c], as the library draws them. */
@Composable
internal fun FolderPicture(c: Rgba?, width: Dp = 30.dp, modifier: Modifier = Modifier) {
    val tint = folderTint(c)
    Canvas(modifier.size(width, width * (25f / 30f))) { folder(tint, 4.dp.toPx() * (width / 30.dp)) }
}

/** A folder's [FOLDER_COLORS] in rows of [columns], each a small folder, [chosen] ringed. */
@Composable
internal fun FolderColours(chosen: Rgba?, columns: Int, onPick: (Rgba?) -> Unit) {
    val accent = LocalPalette.current.accent.toComposeColor()
    val shape = MaterialTheme.shapes.small
    val dense = columns > 4
    FOLDER_COLORS.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            row.forEach { c ->
                val on = c == chosen
                val name = if (c == null) stringResource(R.string.theme_colour) else colourWord(c)
                Box(
                    Modifier.weight(1f).widthIn(max = 54.dp).height(if (dense) 42.dp else 48.dp).clip(shape)
                        .then(if (on) Modifier.background(softAccent()).border(1.5.dp, accent, shape) else Modifier)
                        .semantics { contentDescription = name }
                        .selectable(on, role = Role.RadioButton) { onPick(c) },
                    contentAlignment = Alignment.Center,
                ) { FolderPicture(c, if (dense) 29.dp else 34.dp) }
            }
        }
    }
}

/** The way to a colour that is not among a folder's own, with the folder in it once it has one. */
@Composable
internal fun MoreColours(chosen: Rgba?, onPick: (Rgba) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().height(44.dp).clickable(role = Role.Button) { picking = true }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(19.dp).clip(CircleShape).background(EVERY_COLOUR))
            PanelText(stringResource(R.string.another_colour), Modifier.weight(1f).padding(start = 13.dp))
            if (chosen !in FOLDER_COLORS) FolderPicture(chosen, 22.dp, Modifier.padding(end = 8.dp))
            Icon(XnotesIcons.chevronRight, null, tint = LocalPalette.current.textDim.toComposeColor(), modifier = Modifier.size(15.dp))
        }
        if (picking) ColorPickerPopup(chosen, emptyList(), { picking = false }, onPick)
    }
}

/** One of a library menu's quick actions: its [icon] in the theme colour, or in [tint], over its [label]. */
@Composable
internal fun RowScope.QuickTile(label: String, icon: ImageVector, tint: Color? = null, enabled: Boolean = true, fill: Color? = null, onClick: () -> Unit) =
    ActionTile(label, onClick, enabled, height = 58.dp, gap = 5.dp, fill = fill) {
        val palette = LocalPalette.current
        Icon(icon, null, tint = if (!enabled) palette.disabled.toComposeColor() else tint ?: palette.accent.toComposeColor(), modifier = Modifier.size(20.dp))
    }

/** The favourite star's tile, gold once [on]. */
@Composable
internal fun RowScope.FavouriteTile(on: Boolean, onClick: () -> Unit) =
    QuickTile(stringResource(R.string.favourite), if (on) XnotesIcons.starFilled else XnotesIcons.star, if (on) FAVOURITE else null, onClick = onClick)

/** A heading over a menu's tiles. */
@Composable
internal fun TileCaption(text: String) =
    PanelText(text, Modifier.padding(horizontal = 6.dp), size = 12.5f, color = LocalPalette.current.textDim.toComposeColor(), weight = FontWeight.Medium)

/** The way back from a menu's inner page, by its [title]. */
@Composable
internal fun MenuPageHead(title: String, onBack: () -> Unit) {
    val ink = LocalPalette.current.text.toComposeColor()
    Row(
        Modifier.fillMaxWidth().height(34.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onBack).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(XnotesIcons.prev, stringResource(R.string.back), tint = ink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        PanelText(title, size = 16f, weight = FontWeight.SemiBold)
    }
}

/** The ways a [kind] of file goes out ([send]) or onto the device ([keep]): as the file it is, or as a PDF. A PDF is only ever one. */
@Composable
internal fun ColumnScope.ShareWays(kind: EntryKind, send: (asPdf: Boolean) -> Unit, keep: (asPdf: Boolean) -> Unit) {
    if (kind == EntryKind.PDF) {
        TileRow {
            QuickTile(stringResource(R.string.send), XnotesIcons.share) { send(true) }
            QuickTile(stringResource(R.string.keep_on_device), XnotesIcons.save) { keep(true) }
        }
        return
    }
    val file = stringResource(R.string.efnotes_file)
    listOf(stringResource(R.string.send) to send, stringResource(R.string.keep_on_device) to keep).forEach { (title, way) ->
        TileCaption(title)
        TileRow {
            QuickTile(file, XnotesIcons.notebook) { way(false) }
            QuickTile("PDF", XnotesIcons.pdfFile) { way(true) }
        }
    }
}

/** [ShareWays] hanging off a button of their own. */
@Composable
internal fun ShareMenu(expanded: Boolean, onDismiss: () -> Unit, kind: EntryKind, send: (asPdf: Boolean) -> Unit, keep: (asPdf: Boolean) -> Unit) =
    TileMenu(expanded, onDismiss, 264.dp) {
        ShareWays(kind, { onDismiss(); send(it) }) { onDismiss(); keep(it) }
        Spacer(Modifier.height(1.dp))
    }

/** The pages an entry's menu turns between. */
private enum class EntryPage { MAIN, SHARE, COLOUR }

/** What can be done with what [held] has off the shelf. */
@Composable
internal fun EntryMenu(b: ExplorerBody, held: Held, onDismiss: () -> Unit) {
    var page by remember(held) { mutableStateOf(EntryPage.MAIN) }
    BackHandler(enabled = page != EntryPage.MAIN && held.up) { page = EntryPage.MAIN }
    AnimatedContent(
        page,
        transitionSpec = {
            val deeper = targetState != EntryPage.MAIN
            (slideInHorizontally(Motion.medium()) { if (deeper) it / 4 else -it / 4 } + fadeIn(Motion.medium()))
                .togetherWith(slideOutHorizontally(Motion.medium()) { if (deeper) -it / 4 else it / 4 } + fadeOut(Motion.small()))
        },
        label = "entryMenu",
    ) { p ->
        CompositionLocalProvider(LocalPageShown provides (p == page), LocalOnGreySheet provides true) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (p) {
                    EntryPage.MAIN -> EntryMain(b, held.entry, onDismiss) { page = it }
                    EntryPage.SHARE -> {
                        val e = held.entry
                        val m = b.host.menu
                        MenuPageHead(stringResource(R.string.share)) { page = EntryPage.MAIN }
                        ShareWays(b.kind(e), { onDismiss(); m.share(e, it) }) { asPdf -> onDismiss(); if (asPdf) m.exportPdf(e) else m.saveCopy(e) }
                    }
                    // A colour shows on the folder beside the menu at once, so the menu waits for another try.
                    EntryPage.COLOUR -> {
                        val pick: (Rgba?) -> Unit = { c -> held.recolour(c); b.host.menu.color(held.entry, c) }
                        MenuPageHead(stringResource(R.string.folder_colour)) { page = EntryPage.MAIN }
                        PanelCard(padding = PaddingValues(8.dp)) { FolderColours(held.entry.color, 4, pick) }
                        PanelCard(padding = NO_ROOM) { MoreColours(held.entry.color, pick) }
                    }
                }
            }
        }
    }
}

/** The menu's front page: whose it is, four quick actions, then the rest in cards, what throws it away by itself. */
@Composable
private fun ColumnScope.EntryMain(b: ExplorerBody, e: BrowseEntry, onDismiss: () -> Unit, onPage: (EntryPage) -> Unit) {
    val m = b.host.menu
    fun act(what: () -> Unit): () -> Unit = { onDismiss(); what() }
    EntryHead(b, e)
    TileRow {
        if (e.isDir) {
            val on = b.host.isPinned(e)
            QuickTile(stringResource(if (on) R.string.folder_unpin else R.string.folder_pin), if (on) XnotesIcons.pinFilled else XnotesIcons.pin, onClick = act { m.togglePin(e) })
        } else FavouriteTile(b.host.isNotePinned(e), act { m.toggleNotePin(e) })
        QuickTile(stringResource(R.string.rename_short), XnotesIcons.edit, onClick = act { m.rename(e) })
        QuickTile(stringResource(R.string.move), XnotesIcons.moveToFolder, onClick = act { m.moveTo(e) })
        if (e.isDir) ActionTile(stringResource(R.string.colour_short), { onPage(EntryPage.COLOUR) }, height = 58.dp, gap = 5.dp) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { FolderPicture(e.color, 22.dp) }
        } else QuickTile(stringResource(R.string.share), XnotesIcons.share) { onPage(EntryPage.SHARE) }
    }
    PanelCard(padding = NO_ROOM) {
        if (e.isDir) CardRow(stringResource(R.string.export_pdf), XnotesIcons.pdfFile, onClick = act { m.exportPdf(e) })
        else {
            CardRow(stringResource(R.string.preview), XnotesIcons.eye, onClick = act { m.preview(e) })
            if (DocumentKind.ofName(e.name) == DocumentKind.NOTE) CardRow(stringResource(R.string.edit_cover), XnotesIcons.palette, onClick = act { m.editCover(e) })
            convertLabel(e)?.let { CardRow(stringResource(it), XnotesIcons.exportDoc, onClick = act { m.convert(e) }) }
        }
        if (b.syncing) when {
            SyncEngine.markOf(e.documentUri, e.isDir) == Mark.PROBLEM -> CardRow(stringResource(R.string.sync_choose_version), XnotesIcons.alert, onClick = act { m.resolve(e) })
            // The entry's own line only: a folder above, or the top folder's, leaves it as it is.
            SyncEngine.ownIgnore(e.documentUri, e.isDir) -> CardRow(stringResource(R.string.sync_do_sync), XnotesIcons.sync, onClick = act { m.dontSync(e, false) })
            else -> CardRow(stringResource(R.string.sync_dont_sync), XnotesIcons.thisDevice, onClick = act { m.dontSync(e, true) })
        }
    }
    PanelCard(padding = NO_ROOM) {
        CardRow(stringResource(R.string.copy), XnotesIcons.copy, onClick = act { m.copy(e) })
        CardRow(stringResource(R.string.cut), XnotesIcons.cut, onClick = act { m.cut(e) })
        CardRow(stringResource(R.string.select_several), XnotesIcons.selectAll, onClick = act { m.select(e) })
    }
    PanelCard(padding = NO_ROOM) { CardRow(b.deleteLabel, XnotesIcons.trash, danger = true, onClick = act { m.delete(e) }) }
}

/** Whose menu it is: the name, then how long it is and when it was last written in. */
@Composable
private fun EntryHead(b: ExplorerBody, e: BrowseEntry) {
    val pages = b.leaves(e)
    val much = if (e.isDir) b.counts[e.documentUri]?.let { itemsLabel(b.words, it) } else if (pages > 0) pluralStringResource(R.plurals.pages_count, pages, pages) else null
    val line = listOfNotNull(much, b.whenText(e, withTime = false).ifEmpty { null }).joinToString(" · ")
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 3.dp, bottom = 1.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        PanelText(b.label(e), size = 16f, weight = FontWeight.SemiBold)
        if (line.isNotEmpty()) PanelText(line, size = 12.5f, color = LocalPalette.current.textDim.toComposeColor())
    }
}
