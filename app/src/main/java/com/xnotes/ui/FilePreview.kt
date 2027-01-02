package com.xnotes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.R
import com.xnotes.canvas.Fit
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.first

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

/** A file up close without opening it: its cover, what it is called and how long it is. */
@Composable
private fun PreviewFront(b: ExplorerBody, e: BrowseEntry, cover: Dp) {
    val pages = b.leaves(e)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        FileCover(b, e, Modifier.size(cover, cover / BOOK_RATIO))
        PanelText(b.label(e), Modifier.padding(top = 20.dp), size = 22f, weight = FontWeight.Bold, align = TextAlign.Center, maxLines = 2)
        val much = if (pages > 0 && b.kind(e) != EntryKind.CANVAS) pluralStringResource(R.plurals.pages_count, pages, pages) else kindLabel(b.kind(e))
        PanelText(much, Modifier.padding(top = 3.dp), size = 15f, color = LocalPalette.current.textDim.toComposeColor())
    }
}

/** What the Columns layout shows beside its columns: the file picked there, and the way into it. */
@Composable
internal fun FilePreview(b: ExplorerBody, e: BrowseEntry, actions: PreviewActions, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 40.dp, bottom = 18.dp)) {
        PreviewFront(b, e, 176.dp)
        Spacer(Modifier.height(22.dp))
        val rule = LocalPalette.current.rule.toComposeColor()
        @Composable
        fun line(label: Int, value: String, first: Boolean = false) {
            if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(rule))
            DetailRow(stringResource(label), value, 44.dp, 15f)
        }
        line(R.string.sort_size, formatSize(e.size), first = true)
        line(R.string.modified, b.whenText(e, withTime = true))
        line(R.string.created, formatWhen(b.words, e.created, b.now, b.dateStyle, true, b.clock24, b.zone))
        Capsule(stringResource(R.string.open), Modifier.fillMaxWidth().padding(top = 18.dp), CapsuleKind.AHEAD, height = 48.dp, onClick = actions.open)
        actions.openBeside?.let { Capsule(stringResource(R.string.open_beside), Modifier.fillMaxWidth().padding(top = 10.dp), height = 48.dp, weight = FontWeight.Medium, onClick = it) }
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
    if (strip?.pages?.isEmpty() != true) PanelCard(padding = PaddingValues(vertical = 14.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = ROW_IN)) {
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
        PanelText(label, size = 13f, color = palette.textDim.toComposeColor())
    }
}

@Composable
private fun DetailRow(label: String, value: String, height: Dp = ROW_MIN, size: Float = 17f) = Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
    PanelText(label, size = size)
    Spacer(Modifier.width(12.dp))
    PanelText(value, Modifier.weight(1f), size = size, color = LocalPalette.current.textDim.toComposeColor(), align = TextAlign.End)
}

/**
 * A file up close in a window of its own: its front, when it was made and changed and where it lives, its first
 * pages, and the ways into it; its star, sharing and moving stand in the window's bar. The menu's Preview shows it, and
 * a tap with "Tapping a file shows a preview" on.
 */
@Composable
internal fun FilePreviewDialog(b: ExplorerBody, e: BrowseEntry, where: String?, actions: PreviewActions, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = MaterialTheme.shapes.extraLarge
        val palette = LocalPalette.current
        val kind = b.kind(e)
        CompositionLocalProvider(LocalOnDesk provides true, LocalRoomy provides true, LocalDensity provides openedDensity()) {
            Column(Modifier.padding(24.dp).widthIn(max = 540.dp).heightIn(max = 940.dp).floats(shape).clip(shape).background(palette.ground.toComposeColor())) {
                WindowBar("", start = { WindowClose(onDismiss) }) {
                    FloatPill {
                        val on = b.host.isNotePinned(e)
                        var sharing by remember(e) { mutableStateOf(false) }
                        PillIcon(if (on) XnotesIcons.starFilled else XnotesIcons.star, stringResource(R.string.favourite), tint = if (on) palette.accent.toComposeColor() else null, onClick = actions.favourite)
                        Box {
                            PillIcon(XnotesIcons.share, stringResource(R.string.share)) { sharing = true }
                            ShareMenu(sharing, { sharing = false }, kind, actions.share, actions.keep)
                        }
                        PillIcon(XnotesIcons.moveToFolder, stringResource(R.string.move), onClick = actions.move)
                    }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    PreviewFront(b, e, 190.dp)
                    PanelCard(padding = PaddingValues(horizontal = ROW_IN)) {
                        DetailRow(stringResource(R.string.modified), formatFull(b.words, e.modified, b.clock24, b.zone))
                        Hairline()
                        DetailRow(stringResource(R.string.created), formatFull(b.words, e.created, b.clock24, b.zone))
                        Hairline()
                        DetailRow(stringResource(R.string.sort_size), formatSize(e.size))
                        if (where != null) { Hairline(); DetailRow(stringResource(R.string.where_label), where) }
                    }
                    val pages = b.leaves(e)
                    if (kind != EntryKind.CANVAS && pages > 1) FirstPages(b, e, pages)
                }
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Capsule(stringResource(R.string.open_beside), Modifier.weight(1f), CapsuleKind.PLATE, enabled = actions.openBeside != null, height = 50.dp) { actions.openBeside?.invoke() }
                    Capsule(stringResource(R.string.open), Modifier.weight(1f), CapsuleKind.AHEAD, height = 50.dp, onClick = actions.open)
                }
            }
        }
    }
}
