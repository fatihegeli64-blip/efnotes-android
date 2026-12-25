package com.xnotes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/** What a preview can do with the file it shows; [openBeside] is null when there's no other note to pair it with. */
internal class PreviewActions(
    val open: () -> Unit,
    val openBeside: (() -> Unit)?,
    val favourite: () -> Unit,
    /** Sends the file out, or [keep]s a copy on the device: as it is, or as a PDF. */
    val share: (asPdf: Boolean) -> Unit,
    val keep: (asPdf: Boolean) -> Unit,
    val move: () -> Unit,
)

/** The first pages of a note, small, and whether the first of them is its cover. */
internal class PageStrip(val pages: List<ImageBitmap>, val cover: Boolean)

/**
 * A file up close without opening it: its cover, what it is, when it was made and changed, where it lives,
 * its first pages, and what is done with it most. The Columns layout shows it beside the columns; the menu's
 * Preview, and a tap with "Tapping a file shows a preview" on, show it in a dialog, with a way to [onClose] it.
 */
@Composable
internal fun FilePreview(b: ExplorerBody, e: BrowseEntry, where: String?, actions: PreviewActions, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null) {
    val palette = LocalPalette.current
    val dim = palette.textDim.toComposeColor()
    val kind = b.kind(e)
    val pages = b.leaves(e)
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 400.dp
            val cover: @Composable () -> Unit = { FileCover(b, e, Modifier.size(168.dp, 236.dp)) }
            val details: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f).padding(top = 4.dp, start = 4.dp, end = 4.dp)) {
                            PanelText(b.label(e), size = 19f, weight = FontWeight.SemiBold, maxLines = 2)
                            val count = if (pages > 0 && kind != EntryKind.CANVAS) " · " + pluralStringResource(R.plurals.pages_count, pages, pages) else ""
                            PanelText(kindLabel(kind) + count, size = 13f, color = dim)
                        }
                        if (onClose != null) ExplorerIcon(XnotesIcons.close, stringResource(R.string.close_preview), dim, onClick = onClose)
                    }
                    PanelCard(padding = PaddingValues(horizontal = 14.dp, vertical = 5.dp)) {
                        DetailRow(stringResource(R.string.modified), formatFull(b.words, e.modified, b.clock24, b.zone))
                        DetailRow(stringResource(R.string.created), formatFull(b.words, e.created, b.clock24, b.zone))
                        DetailRow(stringResource(R.string.sort_size), formatSize(e.size))
                        if (where != null) DetailRow(stringResource(R.string.where_label), where)
                    }
                }
            }
            if (stacked) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { cover() }
                details(Modifier.fillMaxWidth())
            } else Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { cover(); details(Modifier.weight(1f)) }
        }
        if (kind != EntryKind.CANVAS && pages > 1) FirstPages(b, e, pages)
        TileRow {
            FavouriteTile(b.host.isNotePinned(e), actions.favourite)
            var sharing by remember(e) { mutableStateOf(false) }
            ActionTile(stringResource(R.string.share), { sharing = true }, height = 58.dp, gap = 5.dp) {
                Icon(XnotesIcons.share, null, tint = palette.accent.toComposeColor(), modifier = Modifier.size(20.dp))
                ShareMenu(sharing, { sharing = false }, kind, actions.share, actions.keep)
            }
            QuickTile(stringResource(R.string.side_by_side), XnotesIcons.split, enabled = actions.openBeside != null) { actions.openBeside?.invoke() }
            QuickTile(stringResource(R.string.move), XnotesIcons.moveToFolder, onClick = actions.move)
        }
        BarButton(stringResource(R.string.open), XnotesIcons.bookOpen, Modifier.fillMaxWidth(), onClick = actions.open)
    }
}

private const val PREVIEW_PAGES = 12
private val STRIP_HEIGHT = 79.dp
private val STRIP_WIDTH = 56.dp

/** The first pages in a row that slides, each over its number; the cover says it is one and is not counted. */
@Composable
private fun FirstPages(b: ExplorerBody, e: BrowseEntry, pages: Int) {
    val px = with(LocalDensity.current) { STRIP_HEIGHT.roundToPx() }
    val strip by key(b.editor.thumbnailVersion) {
        produceState<PageStrip?>(null, e.documentUri, e.modified) { value = b.editor.pageStrip(e.documentUri, e.name, PREVIEW_PAGES, px) }
    }
    // A file that could not be read has no pages to show.
    if (strip?.pages?.isEmpty() != true) PanelCard(padding = PaddingValues(12.dp)) {
        TileCaption(stringResource(R.string.pages))
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val shown = strip
            if (shown == null) items(minOf(pages, PREVIEW_PAGES)) { StripPage(null, "") }
            else itemsIndexed(shown.pages) { i, img ->
                StripPage(img, if (!shown.cover) "${i + 1}" else if (i == 0) stringResource(R.string.cover) else "$i")
            }
        }
    }
}

@Composable
private fun StripPage(img: ImageBitmap?, label: String) {
    val palette = LocalPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        val shape = RoundedCornerShape(2.dp)
        Box(
            Modifier.height(STRIP_HEIGHT).widthIn(min = 40.dp, max = 124.dp).clip(shape)
                .background(palette.paper.toComposeColor())
                .border(1.dp, palette.paperBorder.toComposeColor(), shape),
        ) {
            if (img != null) Image(img, null, contentScale = ContentScale.Fit, modifier = Modifier.height(STRIP_HEIGHT))
            else Spacer(Modifier.size(STRIP_WIDTH, STRIP_HEIGHT))
        }
        PanelText(label, size = 11.5f, color = palette.textDim.toComposeColor())
    }
}

@Composable
private fun DetailRow(label: String, value: String) = Row(Modifier.fillMaxWidth().height(31.dp), verticalAlignment = Alignment.CenterVertically) {
    PanelText(label, size = 13f, color = LocalPalette.current.textDim.toComposeColor())
    Spacer(Modifier.width(12.dp))
    PanelText(value, Modifier.weight(1f), size = 13f, align = TextAlign.End)
}

/** [FilePreview] in a dialog. */
@Composable
internal fun FilePreviewDialog(b: ExplorerBody, e: BrowseEntry, where: String?, actions: PreviewActions, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = MaterialTheme.shapes.large
        CompositionLocalProvider(LocalOnDesk provides false, LocalOnGreySheet provides true) {
            Box(
                Modifier.padding(24.dp).widthIn(max = 520.dp).heightIn(max = 760.dp).clip(shape)
                    .background(menuSheet()).border(1.dp, LocalPalette.current.border.toComposeColor(), shape),
            ) { FilePreview(b, e, where, actions, onClose = onDismiss) }
        }
    }
}
