package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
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
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.flow.map

/*
 * Efnotes: what the library offers for a notebook or a folder. The menu is its three first actions side by side over
 * rows of the rest, and what it leads to (the ways of sharing) turns inside it instead of opening elsewhere.
 */

/** The colours a folder is offered beside every other; null, none of its own, is the theme's. */
internal val FOLDER_COLORS: List<Rgba?> = listOf(0x3F6DB5, 0x549F6B, 0xD98A34, null, 0x6B4FD8, 0x8E8E93)
    .map { c -> c?.let { Rgba(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) } }

/** What a folder of the colour [c] is drawn in: the colour itself, or the theme's. */
@Composable
internal fun folderTint(c: Rgba?): Color = c?.toComposeColor() ?: LocalPalette.current.accent.toComposeColor()

/** Every colour round a disc: what stands for a colour of one's own. */
internal val EVERY_COLOUR = Brush.sweepGradient(
    listOf(Color(0xFFE05252), Color(0xFFE6BA2E), Color(0xFF52A06E), Color(0xFF3FA6C9), Color(0xFF3F6FB6), Color(0xFF8B64C9), Color(0xFFE05252)),
)

/** The room a card leaves about rows that keep their own. */
internal val NO_ROOM = PaddingValues(0.dp)

/** A small folder of the colour [c], as the library draws them. */
@Composable
internal fun FolderPicture(c: Rgba?, width: Dp = 30.dp, modifier: Modifier = Modifier) {
    Icon(XnotesIcons.folderFilled, null, tint = folderTint(c), modifier = modifier.size(width))
}

/** A folder's [FOLDER_COLORS] and the way to every other, as a row of dots [size] across, [chosen] ringed. */
@Composable
internal fun FolderColours(chosen: Rgba?, size: Dp, modifier: Modifier = Modifier, onPick: (Rgba?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        val target = Modifier.size(size + 4.dp)
        FOLDER_COLORS.forEach { c ->
            val on = c == chosen
            val name = if (c == null) stringResource(R.string.theme_colour) else colourWord(c)
            Box(
                target.semantics { contentDescription = name }.selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onPick(c) },
                contentAlignment = Alignment.Center,
            ) { ColourDot(folderTint(c), on, size) }
        }
        Box(target, contentAlignment = Alignment.Center) {
            val name = stringResource(R.string.another_colour)
            Box(Modifier.semantics { contentDescription = name }.clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { picking = true }) {
                RainbowDot(chosen?.takeIf { it !in FOLDER_COLORS }?.toComposeColor(), size)
            }
            if (picking) ColorPickerPopup(chosen, emptyList(), { picking = false }, onPick)
        }
    }
}

/** One of a library menu's quick actions: its [icon] in the theme colour, or in [tint], over its [label]. */
@Composable
internal fun RowScope.QuickTile(label: String, icon: ImageVector, tint: Color? = null, enabled: Boolean = true, fill: Color? = null, onClick: () -> Unit) =
    ActionTile(label, onClick, enabled, height = 58.dp, gap = 5.dp, fill = fill) {
        val palette = LocalPalette.current
        Icon(icon, null, tint = if (!enabled) palette.disabled.toComposeColor() else tint ?: palette.accent.toComposeColor(), modifier = Modifier.size(20.dp))
    }

/** The way back from a menu's inner page, by its [title]. */
@Composable
internal fun MenuPageHead(title: String, onBack: () -> Unit) {
    val ink = LocalPalette.current.text.toComposeColor()
    Row(
        Modifier.fillMaxWidth().height(MENU_ROW).clickable(role = Role.Button, onClick = onBack).padding(horizontal = MENU_IN),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(XnotesIcons.chevronLeft, stringResource(R.string.back), tint = ink, modifier = Modifier.size(20.dp))
        PanelText(title, Modifier.padding(start = 12.dp), weight = FontWeight.SemiBold)
    }
}

/** The ways a [kind] of file goes out ([send]) or onto the device ([keep]): as the file it is, or as a PDF. A PDF is only ever one. */
@Composable
internal fun ShareWays(kind: EntryKind, send: (asPdf: Boolean) -> Unit, keep: (asPdf: Boolean) -> Unit) {
    val own = kind != EntryKind.PDF
    Column {
        if (own) CardRow(stringResource(R.string.send_efnotes), XnotesIcons.notebook) { send(false) }
        CardRow(stringResource(R.string.send_pdf), XnotesIcons.pdfFile) { send(true) }
    }
    Column {
        if (own) CardRow(stringResource(R.string.keep_efnotes), XnotesIcons.exportDoc) { keep(false) }
        CardRow(stringResource(R.string.keep_pdf), XnotesIcons.download) { keep(true) }
    }
}

/** [ShareWays] hanging off a button of their own. */
@Composable
internal fun ShareMenu(expanded: Boolean, onDismiss: () -> Unit, kind: EntryKind, send: (asPdf: Boolean) -> Unit, keep: (asPdf: Boolean) -> Unit) =
    TileMenu(expanded, onDismiss, SHARE_MENU) { ShareWays(kind, { onDismiss(); send(it) }) { onDismiss(); keep(it) } }

/** How wide an entry's menu stands: a file's, a folder's, and the ways of sharing. */
private val FILE_MENU = 258.dp
private val FOLDER_MENU = 244.dp
private val SHARE_MENU = 288.dp

/** The room the menu of [held] takes across. */
internal fun entryMenuWidth(held: Held): Dp = if (held.sharing) SHARE_MENU else if (held.entry.isDir) FOLDER_MENU else FILE_MENU

/** What can be done with what [held] has off the shelf. */
@Composable
internal fun EntryMenu(b: ExplorerBody, held: Held, onDismiss: () -> Unit) {
    BackHandler(enabled = held.sharing) { held.sharing = false }
    val e = held.entry
    val m = b.host.menu
    fun act(what: () -> Unit): () -> Unit = { onDismiss(); what() }
    MenuGroups {
        if (held.sharing) {
            MenuPageHead(stringResource(R.string.share)) { held.sharing = false }
            ShareWays(b.kind(e), { onDismiss(); m.share(e, it) }) { asPdf -> onDismiss(); if (asPdf) m.exportPdf(e) else m.saveCopy(e) }
            return@MenuGroups
        }
        if (e.isDir) Column {
            TileRow {
                val on = b.host.isPinned(e)
                IconTile(stringResource(if (on) R.string.folder_unpin else R.string.folder_pin), if (on) XnotesIcons.pinFilled else XnotesIcons.pin, onClick = act { m.togglePin(e) })
                IconTile(stringResource(R.string.rename_short), XnotesIcons.edit, onClick = act { m.rename(e) })
                IconTile(stringResource(R.string.move), XnotesIcons.moveToFolder, onClick = act { m.moveTo(e) })
            }
            // A colour shows on the folder beside the menu at once, so the menu waits for another try.
            FolderColours(e.color, 22.dp, Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp)) { c -> held.recolour(c); m.color(e, c) }
        } else TileRow {
            IconTile(stringResource(R.string.favourite), if (b.host.isNotePinned(e)) XnotesIcons.starFilled else XnotesIcons.star, onClick = act { m.toggleNotePin(e) })
            IconTile(stringResource(R.string.move), XnotesIcons.moveToFolder, onClick = act { m.moveTo(e) })
            IconTile(stringResource(R.string.share), XnotesIcons.share) { held.sharing = true }
        }
        Column {
            if (!e.isDir) {
                CardRow(stringResource(R.string.preview), XnotesIcons.eye, onClick = act { m.preview(e) })
                CardRow(stringResource(R.string.rename_more), XnotesIcons.edit, onClick = act { m.rename(e) })
                if (DocumentKind.ofName(e.name) == DocumentKind.NOTE) CardRow(stringResource(R.string.edit_cover_more), XnotesIcons.palette, onClick = act { m.editCover(e) })
                convertLabel(e)?.let { CardRow(stringResource(it), XnotesIcons.exportDoc, onClick = act { m.convert(e) }) }
            }
            if (b.syncing) when {
                SyncEngine.markOf(e.documentUri, e.isDir) == Mark.PROBLEM -> CardRow(stringResource(R.string.sync_choose_version), XnotesIcons.alert, onClick = act { m.resolve(e) })
                // The entry's own line only: a folder above, or the top folder's, leaves it as it is.
                SyncEngine.ownIgnore(e.documentUri, e.isDir) -> CardRow(stringResource(R.string.sync_do_sync), XnotesIcons.sync, onClick = act { m.dontSync(e, false) })
                else -> CardRow(stringResource(R.string.sync_dont_sync), XnotesIcons.thisDevice, onClick = act { m.dontSync(e, true) })
            }
        }
        Column {
            if (e.isDir) CardRow(stringResource(R.string.export_pdf_action), XnotesIcons.pdfFile, onClick = act { m.exportPdf(e) })
            CardRow(stringResource(R.string.copy), XnotesIcons.copy, onClick = act { m.copy(e) })
            CardRow(stringResource(R.string.cut), XnotesIcons.cut, onClick = act { m.cut(e) })
            CardRow(stringResource(R.string.pick_items), XnotesIcons.circleCheck, onClick = act { m.select(e) })
        }
        CardRow(b.deleteLabel, XnotesIcons.trash, danger = true, onClick = act { m.delete(e) })
    }
}
