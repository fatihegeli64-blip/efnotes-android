package com.xnotes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.sync.Mark
import com.xnotes.core.sync.SyncPaths
import com.xnotes.core.util.DocumentKind
import com.xnotes.platform.DocMetaStore
import com.xnotes.platform.sync.SyncEngine
import com.xnotes.settings.ExplorerSortKey
import com.xnotes.settings.ExplorerView
import com.xnotes.settings.ThumbShape
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.toComposeColor
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** What tiles do when they're used: every callback an explorer tile reaches for, built once per folder tree. */
@Stable
internal class TileHost(
    val isSelected: (BrowseEntry) -> Boolean,
    val selecting: () -> Boolean,
    val isCut: (BrowseEntry) -> Boolean,
    val isPinned: (BrowseEntry) -> Boolean,
    val isNotePinned: (BrowseEntry) -> Boolean,
    val isDropTarget: (BrowseEntry) -> Boolean,
    val isPulsing: (BrowseEntry) -> Boolean,
    val onPulseDone: (BrowseEntry) -> Unit,
    val onClick: (BrowseEntry) -> Unit,
    val onLongClick: (BrowseEntry) -> Unit,
    val onPlaced: (BrowseEntry, LayoutCoordinates) -> Unit,
    /** The tile that stood at these coordinates has gone; the entry may stand elsewhere already. */
    val onGone: (BrowseEntry, LayoutCoordinates) -> Unit,
    val menu: EntryActions,
    /** How much of an entry's cover shows on the shelf: none of one a held finger has lifted off it. */
    val presence: (BrowseEntry) -> Float = { 1f },
)

/** The overflow menu's actions for one entry. */
@Stable
internal class EntryActions(
    val rename: (BrowseEntry) -> Unit,
    val copy: (BrowseEntry) -> Unit,
    val cut: (BrowseEntry) -> Unit,
    val moveTo: (BrowseEntry) -> Unit,
    val delete: (BrowseEntry) -> Unit,
    val color: (BrowseEntry, Rgba?) -> Unit,
    val nameColor: (Rgba) -> Unit,
    val togglePin: (BrowseEntry) -> Unit,
    val toggleNotePin: (BrowseEntry) -> Unit,
    val share: (BrowseEntry) -> Unit,
    val saveCopy: (BrowseEntry) -> Unit,
    val exportPdf: (BrowseEntry) -> Unit,
    val convert: (BrowseEntry) -> Unit,
    val preview: (BrowseEntry) -> Unit,
    /** Starts picking several, this one first. */
    val select: (BrowseEntry) -> Unit = {},
    /** Google Drive sync: a cloud-only note downloaded or deleted from Drive, an item kept out of sync or let back in, and a question answered. */
    val download: (BrowseEntry) -> Unit = {},
    val deleteFromDrive: (BrowseEntry) -> Unit = {},
    val dontSync: (BrowseEntry, Boolean) -> Unit = { _, _ -> },
    val resolve: (BrowseEntry) -> Unit = {},
)

/** Everything an explorer layout draws from: the view, what's in it, and how to describe each item. */
@Stable
internal class ExplorerBody(
    val editor: Editor,
    /** The identities of the files open in tabs ([OpenTabs.openKeys]). */
    val openKeys: Set<String> = emptySet(),
    val view: ExplorerView,
    /** Folders drawn in their own row above the files; empty when they're mixed in or hidden. */
    val folders: List<BrowseEntry>,
    val groups: List<EntryGroup>,
    /** Notes pinned to the top of the top folder, on a shelf above everything there; empty elsewhere. */
    val pinned: List<BrowseEntry> = emptyList(),
    /** The heading over the folder's own items below [pinned]. */
    val restLabel: String = "",
    /** The folder a pinned note lives in, as its path under the top folder; null for one in the top folder itself. */
    val pinnedWhere: (BrowseEntry) -> String? = { null },
    val metas: Map<String, DocMetaStore.Meta?>,
    /** Item counts for folders, by uri; empty when folder counts are off. */
    val counts: Map<String, Int>,
    val now: Long,
    val clock24: Boolean,
    val dateStyle: String,
    val showExtensions: Boolean,
    /** What the menus call deleting: "Move to trash" while Trash is on. */
    val deleteLabel: String,
    val host: TileHost,
    val words: ExplorerWords,
    /** A line to show under an item in place of its date, as Recent does with when it was opened. */
    val metaOverride: ((BrowseEntry) -> String?)? = null,
    /** The folder each item sits in, shown where items come from many folders. */
    val whereOf: ((BrowseEntry) -> String?)? = null,
    /** Whether Google Drive sync is connected, so tiles carry its marks. */
    val syncing: Boolean = false,
) {
    val zone: ZoneId = ZoneId.systemDefault()

    /** How many of the folder's own items show under [restLabel]. */
    val restCount: Int get() = folders.size + groups.sumOf { it.items.size }

    fun label(e: BrowseEntry): String = if (e.isDir || showExtensions) e.name else DocumentKind.stripSuffix(e.name)

    /** Whether [e] is a file open in a tab. */
    fun isOpen(e: BrowseEntry): Boolean = !e.isDir && openKeys.isNotEmpty() && com.xnotes.platform.PdfExports.keyOf(e.documentUri) in openKeys

    fun meta(e: BrowseEntry): DocMetaStore.Meta? = metas[e.documentUri]

    fun kind(e: BrowseEntry): EntryKind = entryKind(e)

    fun pages(e: BrowseEntry): Int = meta(e)?.pages ?: 0

    /** Efnotes: how many pages thick [e] stands: as last read when the file has changed since, so its cover never shifts while it is read again. */
    fun leaves(e: BrowseEntry): Int = pages(e).takeIf { it > 0 } ?: editor.knownPages(e)

    /** Efnotes: what stands in the library for [e]: a canvas's sheet, a notebook without a cover, or a cover. */
    fun coverKind(e: BrowseEntry): CoverKind = when {
        kind(e) == EntryKind.CANVAS -> CoverKind.CANVAS
        meta(e)?.bare == true -> CoverKind.BARE
        else -> CoverKind.BOOK
    }

    fun whenText(e: BrowseEntry, withTime: Boolean = view.showTime): String =
        formatWhen(words, if (view.sortKey == ExplorerSortKey.CREATED) e.created else e.modified, now, dateStyle, withTime, clock24, zone)

    /** The line under a tile's name: its date, and its size when tiles show sizes. */
    fun metaText(e: BrowseEntry): String {
        metaOverride?.invoke(e)?.let { return it }
        if (e.isDir) return counts[e.documentUri]?.let { itemsLabel(words, it) } ?: whenText(e)
        return listOfNotNull(whenText(e).ifEmpty { null }, formatSize(e.size).takeIf { view.showSize }).joinToString(" · ")
    }

    fun colorOf(e: BrowseEntry): Rgba? = e.color.takeIf { view.showColour }

    /** How faint [e] draws: a cut item faint, a note or folder only on Drive dimmed. */
    fun dim(e: BrowseEntry): Float = when {
        host.isCut(e) -> 0.4f
        e.cloud -> 0.55f
        else -> 1f
    }
}

/** What [e] is, which for a file is what its name says: a note made from a PDF is a note, and only a `.pdf` is a PDF. */
internal fun entryKind(e: BrowseEntry): EntryKind = when {
    e.isDir -> EntryKind.FOLDER
    else -> when (DocumentKind.ofName(e.name)) {
        DocumentKind.CANVAS -> EntryKind.CANVAS
        DocumentKind.PDF -> EntryKind.PDF
        else -> EntryKind.NOTE
    }
}

internal fun kindIcon(k: EntryKind): ImageVector = when (k) {
    EntryKind.FOLDER -> XnotesIcons.folder
    EntryKind.NOTE -> XnotesIcons.file
    EntryKind.PDF -> XnotesIcons.pdf
    EntryKind.CANVAS -> XnotesIcons.canvas
}

@Composable
internal fun kindLabel(k: EntryKind): String = when (k) {
    EntryKind.FOLDER -> stringResource(R.string.folder)
    EntryKind.NOTE -> stringResource(R.string.kind_note)
    EntryKind.PDF -> stringResource(R.string.kind_pdf_note)
    EntryKind.CANVAS -> stringResource(R.string.kind_canvas)
}

/** A document's first page: the top cropped to fill [shape]'s square, or the whole page fitted in. */
@Composable
internal fun EntryThumb(editor: Editor, entry: BrowseEntry, shape: ThumbShape, modifier: Modifier = Modifier) {
    val whole = shape == ThumbShape.PAGE
    ThumbImage(rememberThumb(editor, entry, whole), whole, modifier)
}

/** The top of [entry]'s first page as a square, or with [whole] the page entire; seeded from memory, null until loaded. */
@Composable
internal fun rememberThumb(editor: Editor, entry: BrowseEntry, whole: Boolean): ImageBitmap? =
    if (entry.cloud) rememberCloudCover(entry) else rememberFileThumb(editor, entry, whole)

/** Drive's cover of a note only on Drive, decoded once and kept for the session. */
private val cloudCovers = android.util.LruCache<String, ImageBitmap>(48)

@Composable
private fun rememberCloudCover(entry: BrowseEntry): ImageBitmap? {
    val key = "${entry.cloudPath}@${entry.modified}"
    val cover by produceState(cloudCovers.get(key), key) {
        if (value != null) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.xnotes.platform.sync.SyncEngine.cover(entry.cloudPath)?.let { bytes ->
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }?.also { cloudCovers.put(key, it) }
    }
    return cover
}

/** Efnotes: the cover the file last stood as stays up until its picture is drawn; a read that fails (a save may be going out) is tried again. */
@Composable
private fun rememberFileThumb(editor: Editor, entry: BrowseEntry, whole: Boolean): ImageBitmap? = key(editor, editor.thumbnailVersion, entry.documentUri) {
    val thumb by produceState<ImageBitmap?>(
        (if (whole) editor.cachedPageThumb(entry.documentUri, entry.name, entry.modified) else editor.cachedNoteTile(entry.documentUri, entry.name, entry.modified))
            ?: editor.lastCover(entry.documentUri),
        entry.documentUri, entry.modified, whole,
    ) {
        if (value == null) value = editor.loadLastCover(entry.documentUri)
        com.xnotes.core.util.drawnWithin(THUMB_RETRIES) {
            if (whole) editor.pageThumbnail(entry.documentUri, entry.name, entry.modified) else editor.tileThumbnail(entry.documentUri, entry.name, entry.modified)
        }?.let { value = it }
    }
    thumb
}

private val THUMB_RETRIES = longArrayOf(1_500L, 5_000L, 15_000L)

/** Width over height of an A4 page upright, and of the landscape frame a canvas is drawn in. */
internal const val A4_RATIO = 100f / 141f
internal const val CANVAS_RATIO = 141f / 100f

/** A page's width over height from its rendered thumbnail, or [fallback] until that has loaded. */
internal fun pageRatio(img: ImageBitmap?, fallback: Float): Float = img?.let { it.width.toFloat() / it.height } ?: fallback

/** The largest size with a page's shape ([ratio], width over height) that fits within [maxW] by [maxH]. */
internal fun pageFit(ratio: Float, maxW: Dp, maxH: Dp): DpSize =
    if (maxW / maxH > ratio) DpSize(maxH * ratio, maxH) else DpSize(maxW, maxW / ratio)

/** A thumbnail on the page colour: cropped to its top, or with [whole] fitted in entire; a file icon until it loads. */
@Composable
internal fun ThumbImage(img: ImageBitmap?, whole: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Box(modifier.background(palette.paper.toComposeColor())) {
        if (img != null) {
            Image(
                img, null,
                contentScale = if (whole) ContentScale.Fit else ContentScale.Crop,
                alignment = if (whole) Alignment.Center else Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(XnotesIcons.file, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(28.dp).align(Alignment.Center))
        }
    }
}

/** The kind and page-count badges a thumbnail carries, as far as the view shows them. */
@Composable
internal fun ThumbBadges(b: ExplorerBody, e: BrowseEntry, inset: Dp = 8.dp, named: Boolean = true) {
    Box(Modifier.fillMaxSize().padding(inset)) {
        val kind = b.kind(e)
        if (named && b.view.showKind && (kind == EntryKind.PDF || kind == EntryKind.CANVAS)) {
            TileBadge(kindIcon(kind), if (kind == EntryKind.PDF) "PDF" else stringResource(R.string.kind_canvas), Modifier.align(Alignment.BottomStart))
        }
        val pages = b.pages(e)
        if (b.view.showPages && pages > 1) TileBadge(XnotesIcons.pages, "$pages", Modifier.align(Alignment.BottomEnd))
        CoverMarks(b, e)
    }
}

/** What is going on with a file, in its cover's top corners: its sync mark, then an export's ring and a favourite's star. */
@Composable
private fun BoxScope.CoverMarks(b: ExplorerBody, e: BrowseEntry) {
    SyncBadge(b, e, Modifier.align(Alignment.TopStart))
    Row(Modifier.align(Alignment.TopEnd), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ExportRing(e)
        FavouriteStar(b, e)
    }
}

/** Efnotes: a yellow star on a white disc on the cover of a favourite. */
@Composable
internal fun FavouriteStar(b: ExplorerBody, e: BrowseEntry) {
    if (e.isDir || !b.host.isNotePinned(e)) return
    val label = stringResource(R.string.favourite)
    androidx.compose.foundation.Canvas(Modifier.size(26.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape).padding(5.dp).semantics { contentDescription = label }) {
        val star = androidx.compose.ui.graphics.Path()
        val cx = size.width / 2f
        val cy = size.height / 2f + size.height * 0.04f
        val outer = size.minDimension * 0.5f
        val inner = outer * 0.45f
        for (k in 0 until 10) {
            val r = if (k % 2 == 0) outer else inner
            val a = Math.toRadians(-90.0 + k * 36.0)
            val x = cx + (r * kotlin.math.cos(a)).toFloat()
            val y = cy + (r * kotlin.math.sin(a)).toFloat()
            if (k == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        drawPath(star, Color(0xFFF2B632))
        drawPath(star, Color(0xFFF2B632), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/**
 * A ring on the tile of a PDF whose pages are being drawn again, as far round as that has got.
 * It reads the running exports itself, so their progress redraws the ring and nothing around it.
 */
@Composable
internal fun ExportRing(e: BrowseEntry, modifier: Modifier = Modifier) {
    if (e.isDir || DocumentKind.ofName(e.name) != DocumentKind.PDF) return
    val running by com.xnotes.platform.PdfExports.progress.collectAsState()
    if (running.isEmpty()) return
    val key = remember(e.documentUri) { com.xnotes.platform.PdfExports.keyOf(e.documentUri) }
    val fraction = running[key] ?: return
    val palette = LocalPalette.current
    Box(
        modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(palette.bg.withAlpha(if (palette.isDark) 200 else 235).toComposeColor())
            .border(1.dp, palette.border.toComposeColor(), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            progress = { fraction },
            modifier = Modifier.size(13.dp),
            color = palette.accent.toComposeColor(),
            trackColor = palette.border.toComposeColor(),
            strokeWidth = 2.dp,
        )
    }
}

/** [e]'s sync mark, worked out off the main thread on each change, so a tile recomposes only when its own mark does. */
@Composable
private fun rememberSyncMark(e: BrowseEntry): Mark {
    val marks = remember(e.documentUri, e.cloud, e.isDir, e.size, e.modified) {
        SyncEngine.state.map { markOf(e, it) }.distinctUntilChanged().heldWhileMoving { it.moving }.flowOn(Dispatchers.Default)
    }
    return marks.collectAsState(remember(marks) { markOf(e, SyncEngine.state.value) }).value
}

private fun markOf(e: BrowseEntry, s: SyncEngine.State): Mark = when {
    !e.cloud -> SyncEngine.markOf(e.documentUri, e.isDir, if (e.isDir) -1L else e.size, if (e.isDir) -1L else e.modified)
    SyncPaths.key(e.cloudPath) in s.transfers -> Mark.FETCHING
    else -> Mark.CLOUD
}

/** How long what moves stays shown once it stops: longer than the step from one transfer to the next. */
private const val MOVING_HOLD_MS = 500L

/** [this], holding a moving value a moment after it stops, so the step between two transfers never flashes what lies under it. */
internal fun <T> Flow<T>.heldWhileMoving(moving: (T) -> Boolean): Flow<T> = channelFlow {
    collectLatest { if (!moving(it)) delay(MOVING_HOLD_MS); send(it) }
}

/** How far what moves at [e] has got and, for a folder, how many move inside; null once nothing does. */
@Composable
private fun rememberMoving(b: ExplorerBody, e: BrowseEntry): Pair<Float, Int>? {
    val path = remember(e.documentUri) { if (e.cloud) e.cloudPath else SyncEngine.pathOf(e.documentUri) } ?: return null
    val now = { s: SyncEngine.State -> if (e.isDir) SyncEngine.movingIn(path) else s.transfers[SyncPaths.key(path)]?.let { it.fraction to 1 } }
    // Under an open note the ring holds still: its steps would keep the window drawing.
    val live = !b.editor.homeCovered
    // Once its transfer ends it keeps the last step, for the moment its mark is held.
    val moving by remember(path, e.isDir, live) { if (live) SyncEngine.state.map(now).filterNotNull().distinctUntilChanged() else emptyFlow() }
        .collectAsState(now(SyncEngine.state.value))
    return moving
}

/** A moving note's percent, or how many notes move inside a folder. */
@Composable
private fun movingLabel(fraction: Float, count: Int, folder: Boolean): String =
    if (folder && count > 1) "$count" else percentText((fraction * 100).toInt())

/**
 * What sync says of [e] at the top left of its thumbnail: synced, waiting, on Drive only, paused,
 * kept here only or needing the user, and while it moves a ring with how far it has got. The check
 * ring takes the corner while selecting.
 */
@Composable
internal fun SyncBadge(b: ExplorerBody, e: BrowseEntry, modifier: Modifier = Modifier) {
    if (!b.syncing && !e.cloud || b.host.selecting()) return
    val mark = rememberSyncMark(e)
    // Efnotes: a note that only waits for its turn shows nothing; the mark comes while it is on its
    // way, or when something went wrong. The sync page still lists what waits, and why.
    if (mark == Mark.WAITING || mark == Mark.BEHIND) return
    val (icon, said) = syncMarkIcon(mark) ?: return
    val palette = LocalPalette.current
    if (mark.moving) {
        val (fraction, count) = rememberMoving(b, e) ?: return
        val label = movingLabel(fraction, count, e.isDir)
        val shape = MaterialTheme.shapes.medium
        val accent = palette.accent.toComposeColor()
        Row(
            modifier
                .height(22.dp)
                .clip(shape)
                .background(palette.bg.withAlpha(if (palette.isDark) 200 else 235).toComposeColor())
                .border(1.dp, palette.border.toComposeColor(), shape)
                .padding(start = 3.dp, end = 7.dp)
                .semantics(mergeDescendants = true) { contentDescription = "$said $label" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(16.dp), color = accent, trackColor = palette.border.toComposeColor(), strokeWidth = 2.dp)
                Icon(icon, null, tint = accent, modifier = Modifier.size(9.dp))
            }
            Text(label, color = palette.text.toComposeColor(), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        return
    }
    if (mark == Mark.PROBLEM) {
        ProblemDot(said, 22.dp, modifier)
        return
    }
    Box(
        modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(palette.bg.withAlpha(if (palette.isDark) 200 else 235).toComposeColor())
            .border(1.dp, palette.border.toComposeColor(), CircleShape)
            .semantics { contentDescription = said },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = syncMarkTint(mark), modifier = Modifier.size(13.dp))
    }
}

/** A red disc with an exclamation mark: a question waits on this note. */
@Composable
private fun ProblemDot(said: String, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(LocalPalette.current.danger.toComposeColor()).semantics { contentDescription = said },
        contentAlignment = Alignment.Center,
    ) {
        Icon(XnotesIcons.exclaim, null, tint = Color.White, modifier = Modifier.size(size * 0.64f))
    }
}

@Composable
private fun EntryMenuButton(b: ExplorerBody, e: BrowseEntry, tint: Color, size: Dp = 32.dp) {
    // A folder only on Drive has nothing to do but open; its slot stays so rows keep their columns.
    if (e.cloud && e.isDir) return Spacer(Modifier.size(width = size, height = 36.dp))
    var open by remember { mutableStateOf(false) }
    Box {
        Tooltip(stringResource(R.string.more)) {
            IconButton(onClick = { open = true }, modifier = Modifier.size(width = size, height = 36.dp)) {
                Icon(XnotesIcons.moreH, stringResource(R.string.more_for, b.label(e)), tint = tint, modifier = Modifier.size(18.dp))
            }
        }
        EntryMenuFor(b, e, open) { open = false }
    }
}

/** What converting [e] is called: a note becomes a PDF and a PDF a note, and nothing else converts. */
internal fun convertLabel(e: BrowseEntry): Int? = if (e.isDir) null else when (DocumentKind.ofName(e.name)) {
    DocumentKind.NOTE -> R.string.convert_to_pdf
    DocumentKind.PDF -> R.string.convert_to_note
    else -> null
}

/** An entry's overflow menu: the same rows a held finger brings up. */
@Composable
internal fun EntryMenuFor(b: ExplorerBody, e: BrowseEntry, expanded: Boolean, onDismiss: () -> Unit) {
    val m = b.host.menu
    if (e.cloud) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            MenuItem(stringResource(R.string.sync_download), XnotesIcons.fromDrive, onClick = { onDismiss(); m.download(e) })
            MenuItem(stringResource(R.string.sync_delete_from_drive), XnotesIcons.trash, danger = true, onClick = { onDismiss(); m.deleteFromDrive(e) })
        }
        return
    }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) { EntryMenuRows(b, e, onDismiss, named = false) }
}

/** Keeps a tile's coordinates registered for hit-testing a drag, and drops them when it leaves. What it holds comes out of its folder. */
@Composable
private fun Modifier.registered(b: ExplorerBody, e: BrowseEntry): Modifier {
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(e.documentUri) { onDispose { here[0]?.let { b.host.onGone(e, it) } } }
    return this.onPlaced { here[0] = it; b.host.onPlaced(e, it) }.outOfFolder(e.documentUri, here)
}

/** What sync says of [e] before its name, where a row or a chip has no thumbnail to carry it: the badge's marks, smaller. */
@Composable
internal fun SyncMark(b: ExplorerBody, e: BrowseEntry, gap: Dp = 6.dp) {
    if (!b.syncing && !e.cloud) return
    val mark = rememberSyncMark(e)
    // Efnotes: a note that only waits for its turn shows nothing; the mark comes while it is on its
    // way, or when something went wrong. The sync page still lists what waits, and why.
    if (mark == Mark.WAITING || mark == Mark.BEHIND) return
    val (icon, said) = syncMarkIcon(mark) ?: return
    val palette = LocalPalette.current
    if (mark.moving) {
        val (fraction, count) = rememberMoving(b, e) ?: return
        val label = movingLabel(fraction, count, e.isDir)
        Row(
            Modifier.padding(end = gap).semantics(mergeDescendants = true) { contentDescription = "$said $label" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(13.dp), color = palette.accent.toComposeColor(), trackColor = palette.border.toComposeColor(), strokeWidth = 2.dp)
            Text(label, color = palette.accent.toComposeColor(), fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        return
    }
    if (mark == Mark.PROBLEM) {
        ProblemDot(said, 14.dp, Modifier.padding(end = gap))
        return
    }
    Icon(icon, said, tint = syncMarkTint(mark), modifier = Modifier.padding(end = gap).size(14.dp))
}

/** The accent dot before the name of a file open in a tab, [gap] from the name. */
@Composable
internal fun OpenMark(b: ExplorerBody, e: BrowseEntry, gap: Dp = 7.dp) {
    if (!b.isOpen(e)) return
    val said = stringResource(R.string.tab_open_mark)
    Box(
        Modifier
            .padding(end = gap)
            .size(8.dp)
            .clip(CircleShape)
            .background(LocalPalette.current.accent.toComposeColor())
            .semantics { contentDescription = said },
    )
}

/** A file in the grid: the outlined thumbnail with its badges, and under it, outside the outline, the name, date and ⋮. */
@Composable
internal fun GridFileTile(b: ExplorerBody, e: BrowseEntry) {
    val palette = LocalPalette.current
    val selecting = b.host.selecting()
    val selected = b.host.isSelected(e)
    val press = remember { MutableInteractionSource() }
    Column(
        Modifier
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .clickable(interactionSource = press, indication = null) { b.host.onClick(e) }
            .registered(b, e),
    ) {
        EntryCover(b, e, Modifier.fillMaxWidth().aspectRatio(b.coverRatio(e)).onShelf(b, e, press)) { if (selecting) CheckRing(selected, Modifier.align(Alignment.TopEnd).padding(8.dp)) }
        // Efnotes: just the name, centred under the cover, its ••• beside it.
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(40.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                OpenMark(b, e)
                Text(
                    b.label(e), color = palette.text.toComposeColor(), fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) {
                if (!selecting) EntryMenuButton(b, e, palette.textDim.toComposeColor())
            }
        }
    }
}

/**
 * A folder as a chip in the folder row: its icon, name, how many items it holds, and ⋮. Selected (or under a
 * dragged selection) it fills with the accent; a dropped move flicks it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FolderChipTile(b: ExplorerBody, e: BrowseEntry, height: Dp = 60.dp) {
    val palette = LocalPalette.current
    val selecting = b.host.selecting()
    val active = b.host.isSelected(e) || b.host.isDropTarget(e)
    val code = b.colorOf(e)?.let { codeTint(it, palette) }
    val accent = palette.accent.toComposeColor()
    val onAccent = palette.selectionForeground.toComposeColor()
    val pulse = remember { Animatable(1f) }
    val pulsing = b.host.isPulsing(e)
    LaunchedEffect(pulsing) {
        if (pulsing) {
            pulse.animateTo(1.08f, tween(110))
            pulse.animateTo(1f, tween(160))
            b.host.onPulseDone(e)
        }
    }
    val shape = MaterialTheme.shapes.small
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .scale(pulse.value)
            .registered(b, e)
            .clip(shape)
            .background((if (active) palette.selectionBackground else palette.chipFill).toComposeColor())
            .then(if (!active && code != null) Modifier.colorHatch(code) else Modifier)
            .border(1.dp, if (active) accent else (code ?: palette.border.toComposeColor()), shape)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { b.host.onClick(e) },
                onLongClick = { b.host.onLongClick(e) },
            )
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .padding(start = 12.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(XnotesIcons.folder, null, tint = if (active) onAccent else (code ?: palette.textDim.toComposeColor()), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SyncMark(b, e)
                Text(b.label(e), color = if (active) onAccent else palette.text.toComposeColor(), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val meta = b.metaOverride?.invoke(e) ?: b.counts[e.documentUri]?.let { itemsLabel(b.words, it) }
            if (meta != null) Text(meta, color = if (active) onAccent else palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1)
        }
        if (b.host.isPinned(e)) Icon(XnotesIcons.pin, stringResource(R.string.pinned_to_sidebar), tint = if (active) onAccent else palette.textDim.toComposeColor(), modifier = Modifier.size(14.dp))
        // Kept in select mode so the chip never changes width; there it only ends the selection.
        if (selecting) {
            IconButton(onClick = { b.host.onClick(e) }, modifier = Modifier.size(width = 32.dp, height = 40.dp)) {
                Icon(XnotesIcons.more, null, tint = if (active) onAccent else palette.textDim.toComposeColor(), modifier = Modifier.size(18.dp))
            }
        } else {
            EntryMenuButton(b, e, palette.textDim.toComposeColor())
        }
    }
}

/** A folder sorted in among file cards: the same outlined square with the folder's icon where a page would be, its name under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FolderCardTile(b: ExplorerBody, e: BrowseEntry) {
    val palette = LocalPalette.current
    val selecting = b.host.selecting()
    val active = b.host.isSelected(e) || b.host.isDropTarget(e)
    val code = b.colorOf(e)?.let { codeTint(it, palette) }
    val accent = palette.accent.toComposeColor()
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .registered(b, e)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { b.host.onClick(e) },
                onLongClick = { b.host.onLongClick(e) },
            ),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(if (b.view.thumb == ThumbShape.PAGE) 100f / 141f else 1f)
                .clip(shape).background(palette.surface.toComposeColor())
                .border(if (active) 2.dp else 1.dp, if (active) accent else (code ?: palette.border.toComposeColor()), shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(XnotesIcons.folder, null, tint = code ?: palette.textDim.toComposeColor(), modifier = Modifier.size(44.dp))
            SyncBadge(b, e, Modifier.align(Alignment.TopStart).padding(8.dp))
            if (selecting) CheckRing(b.host.isSelected(e), Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .padding(start = 10.dp, end = 2.dp, top = 7.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(b.label(e), color = palette.text.toComposeColor(), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(b.metaText(e), color = palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1)
            }
            if (!selecting) EntryMenuButton(b, e, palette.textDim.toComposeColor())
        }
    }
}

/** One row of the List layout. [wide] shows the Kind, Pages and Size columns. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ListRow(b: ExplorerBody, e: BrowseEntry, wide: Boolean) {
    val palette = LocalPalette.current
    val selecting = b.host.selecting()
    val selected = b.host.isSelected(e) || b.host.isDropTarget(e)
    val compact = b.view.compactRows
    val code = b.colorOf(e)?.let { codeTint(it, palette) }
    val kind = b.kind(e)
    val fg = (if (selected) palette.selectionForeground else palette.text).toComposeColor()
    val dim = if (selected) fg.copy(alpha = 0.72f) else palette.textDim.toComposeColor()
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (compact) 40.dp else 56.dp)
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .background(if (selected) palette.selectionBackground.toComposeColor() else Color.Transparent)
            .registered(b, e)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { b.host.onClick(e) },
                onLongClick = if (e.isDir) ({ b.host.onLongClick(e) }) else null,
            )
            .padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            RowCheck(b.host.isSelected(e))
            Spacer(Modifier.width(14.dp))
        }
        val box = if (compact) 28.dp else 40.dp
        val shape = MaterialTheme.shapes.small
        if (e.isDir || compact) {
            Box(Modifier.size(box).clip(shape).background(palette.surface.toComposeColor()), contentAlignment = Alignment.Center) {
                Icon(kindIcon(kind), null, tint = code ?: dim, modifier = Modifier.size(if (compact) 17.dp else 22.dp))
            }
        } else {
            EntryThumb(b.editor, e, ThumbShape.TOP, Modifier.size(box).clip(shape).border(1.dp, palette.border.toComposeColor(), shape))
        }
        Row(Modifier.weight(1f).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f, fill = false)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OpenMark(b, e)
                    SyncMark(b, e)
                    Text(b.label(e), color = fg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val where = b.whereOf?.invoke(e)
                if (!wide && !compact) Text(listOfNotNull(where, b.metaText(e).ifEmpty { null }).joinToString(" · "), color = dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                else if (where != null && !compact) Text(where, color = dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (code != null && !e.isDir) Box(Modifier.size(8.dp).clip(CircleShape).background(code))
            if (b.host.isPinned(e)) Icon(XnotesIcons.pin, stringResource(R.string.pinned_to_sidebar), tint = dim, modifier = Modifier.size(14.dp))
        }
        if (wide) {
            Row(Modifier.width(LIST_KIND_W), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(kindIcon(kind), null, tint = dim, modifier = Modifier.size(16.dp))
                Text(kindLabel(kind), color = dim, fontSize = 13.sp, maxLines = 1)
            }
            Text(if (e.isDir || kind == EntryKind.CANVAS) "–" else b.pages(e).takeIf { it > 0 }?.toString() ?: "", color = fg, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.width(LIST_PAGES_W))
            Text(
                if (e.isDir) b.counts[e.documentUri]?.let { itemsLabel(b.words, it) } ?: "" else formatSize(e.size),
                color = if (e.isDir) dim else fg, fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 1,
                modifier = Modifier.width(LIST_SIZE_W),
            )
            Text(b.metaOverride?.invoke(e) ?: b.whenText(e, withTime = true), color = dim, fontSize = 13.sp, maxLines = 1, modifier = Modifier.width(LIST_WHEN_W).padding(start = 28.dp))
        }
        if (!selecting) EntryMenuButton(b, e, dim, size = 40.dp) else Spacer(Modifier.width(40.dp))
    }
}

/** The width from which the list has room for its columns. */
internal val LIST_WIDE = 720.dp
internal val LIST_KIND_W = 120.dp
internal val LIST_PAGES_W = 70.dp
internal val LIST_SIZE_W = 90.dp
internal val LIST_WHEN_W = 170.dp

/** A file in the gallery: its cover in the frame every item shares, and only its name under it. */
@Composable
internal fun GalleryItem(b: ExplorerBody, e: BrowseEntry) {
    val palette = LocalPalette.current
    val selecting = b.host.selecting()
    val selected = b.host.isSelected(e)
    val code = b.colorOf(e)?.let { codeTint(it, palette) }
    val press = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .clickable(interactionSource = press, indication = null) { b.host.onClick(e) }
            .registered(b, e),
    ) {
        EntryCover(b, e, Modifier.fillMaxWidth().aspectRatio(b.coverRatio(e)).onShelf(b, e, press)) { if (selecting) CheckRing(selected, Modifier.align(Alignment.TopEnd).padding(8.dp)) }
        // Efnotes: only the name under a notebook; no page count or date.
        Row(
            Modifier.fillMaxWidth().height(GALLERY_NAME).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            if (code != null) Box(Modifier.padding(end = 7.dp).size(8.dp).clip(CircleShape).background(code))
            OpenMark(b, e)
            Text(b.label(e), color = palette.text.toComposeColor(), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The height of the name under a gallery item, a folder's with its ••• included, so names line up along a row. */
private val GALLERY_NAME = 44.dp

/** A file on the timeline: a square card, then its name, the time that placed it there and the folder it's in. */
@Composable
internal fun TimelineCard(b: ExplorerBody, e: BrowseEntry, side: Dp) {
    val palette = LocalPalette.current
    val selecting = b.host.selecting()
    val selected = b.host.isSelected(e)
    val code = b.colorOf(e)?.let { codeTint(it, palette) }
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier
            .width(side)
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { b.host.onClick(e) }
            .registered(b, e),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(side).clip(shape).border(if (selected) 2.dp else 1.dp, if (selected) palette.accent.toComposeColor() else (code ?: palette.border.toComposeColor()), shape)) {
            EntryThumb(b.editor, e, ThumbShape.TOP, Modifier.fillMaxSize())
            if (b.view.showKind) {
                val kind = b.kind(e)
                if (kind == EntryKind.PDF || kind == EntryKind.CANVAS) {
                    TileBadge(kindIcon(kind), if (kind == EntryKind.PDF) "PDF" else stringResource(R.string.kind_canvas), Modifier.align(Alignment.BottomStart).padding(6.dp))
                }
            }
            ExportRing(e, Modifier.align(Alignment.TopEnd).padding(6.dp))
            SyncBadge(b, e, Modifier.align(Alignment.TopStart).padding(6.dp))
            if (selecting) CheckRing(selected, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OpenMark(b, e)
                Text(b.label(e), color = palette.text.toComposeColor(), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(formatClock(b.words, b.view.timelineTime(e), b.clock24, b.zone), color = palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1)
                val where = b.whereOf?.invoke(e)
                if (where != null) {
                    Icon(XnotesIcons.folder, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(12.dp))
                    Text(where, color = palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A small folder chip for the gallery's folder row: the icon, the name and how many items it holds. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GalleryFolderChip(b: ExplorerBody, e: BrowseEntry) {
    val palette = LocalPalette.current
    val active = b.host.isSelected(e) || b.host.isDropTarget(e)
    val code = b.colorOf(e)?.let { codeTint(it, palette) }
    val shape = MaterialTheme.shapes.small
    Row(
        Modifier
            .height(44.dp)
            .registered(b, e)
            .clip(shape)
            .background((if (active) palette.selectionBackground else palette.chipFill).toComposeColor())
            .then(if (!active && code != null) Modifier.colorHatch(code) else Modifier)
            .border(1.dp, if (active) palette.accent.toComposeColor() else (code ?: palette.border.toComposeColor()), shape)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { b.host.onClick(e) },
                onLongClick = { b.host.onLongClick(e) },
            )
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val fg = if (active) palette.selectionForeground.toComposeColor() else palette.text.toComposeColor()
        Icon(XnotesIcons.folder, null, tint = if (active) fg else (code ?: palette.textDim.toComposeColor()), modifier = Modifier.size(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SyncMark(b, e)
            Text(b.label(e), color = fg, fontSize = 14.sp, maxLines = 1)
        }
        b.counts[e.documentUri]?.let { Text("$it", color = if (active) fg else palette.textDim.toComposeColor(), fontSize = 12.sp) }
    }
}

internal fun formatClock(w: ExplorerWords, time: Long, clock24: Boolean, zone: ZoneId): String {
    if (time <= 0) return ""
    val t = java.time.Instant.ofEpochMilli(time).atZone(zone).toLocalTime()
    return clockText(w, t, clock24)
}

/**
 * What Home can open with above the top folder's items: a shelf of what was opened lately, the pinned notes
 * ([wholePins] shows their whole first pages) and folders, then a heading for the folder itself.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun HomeShelves(
    b: ExplorerBody,
    recents: List<RecentEntry>,
    pinnedNotes: List<BrowseEntry>,
    wholePins: Boolean,
    pins: List<com.xnotes.settings.PinnedFolder>,
    rootName: String,
    counts: String,
    onSeeAll: () -> Unit,
    onOpenRecent: (BrowseEntry) -> Unit,
    onOpenPin: (com.xnotes.settings.PinnedFolder) -> Unit,
) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        if (recents.isNotEmpty()) {
            ShelfTitle(stringResource(R.string.recent), stringResource(R.string.see_all), onSeeAll)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(recents.take(8).size) { i -> RecentCard(b, recents[i], onOpenRecent) }
            }
            Spacer(Modifier.height(20.dp))
        }
        if (pins.isNotEmpty() || pinnedNotes.isNotEmpty()) {
            ShelfTitle(stringResource(if (pinnedNotes.isNotEmpty()) R.string.favourites else R.string.pinned))
        }
        if (pinnedNotes.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(pinnedNotes, key = { it.documentUri }) { PinnedCard(b, it, wholePins) }
            }
            Spacer(Modifier.height(if (pins.isNotEmpty()) 16.dp else 20.dp))
        }
        if (pins.isNotEmpty()) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                pins.forEach { pin ->
                    val shape = MaterialTheme.shapes.small
                    Row(
                        Modifier.height(44.dp).clip(shape).background(palette.chipFill.toComposeColor()).border(1.dp, palette.border.toComposeColor(), shape)
                            .clickable { onOpenPin(pin) }.padding(start = 12.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(XnotesIcons.folder, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(20.dp))
                        Text(pin.name, color = palette.text.toComposeColor(), fontSize = 14.sp, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.in_folder, rootName), color = palette.text.toComposeColor(), fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(counts, color = palette.textDim.toComposeColor(), fontSize = 12.sp)
        }
    }
}

/** One card on the Recent shelf: the page, its name, when it was opened and the folder it's in. */
@Composable
private fun RecentCard(b: ExplorerBody, r: RecentEntry, onOpen: (BrowseEntry) -> Unit) {
    val palette = LocalPalette.current
    val e = r.entry
    val shape = MaterialTheme.shapes.medium
    val code = b.colorOf(e)?.let { codeTint(it, palette) }
    Column(
        Modifier.width(168.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onOpen(e) },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(Modifier.size(168.dp).clip(shape).border(1.dp, code ?: palette.border.toComposeColor(), shape)) {
            EntryThumb(b.editor, e, ThumbShape.TOP, Modifier.fillMaxSize())
            ThumbBadges(b, e, 6.dp)
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OpenMark(b, e)
            Text(b.label(e), color = palette.text.toComposeColor(), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(openedLabel(b.words, r.opened, b.now, b.zone), color = palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1)
        r.where?.let { where ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(XnotesIcons.folder, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(12.dp))
                Text(where, color = palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A note on the Pinned shelf: the top of its first page, or the whole page standing like the gallery's with
 * [whole], then its name, its date and the folder it lives in when that isn't the top folder.
 */
@Composable
internal fun PinnedCard(b: ExplorerBody, e: BrowseEntry, whole: Boolean) {
    val palette = LocalPalette.current
    val selecting = b.host.selecting()
    val selected = b.host.isSelected(e)
    val code = b.colorOf(e)?.let { codeTint(it, palette) }
    val width = if (whole) 140.dp else 168.dp
    Column(
        Modifier
            .width(width)
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { b.host.onClick(e) }
            .registered(b, e),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (whole) {
            BookCover(rememberThumb(b.editor, e, whole = true), b.coverKind(e), code ?: palette.accent.toComposeColor(), selected, b.leaves(e), Modifier.size(width, width / BOOK_RATIO)) {
                if (selecting) CheckRing(selected, Modifier.align(Alignment.TopEnd).padding(6.dp)) else ThumbBadges(b, e, 6.dp, named = false)
            }
        } else {
            val shape = MaterialTheme.shapes.medium
            Box(Modifier.size(width).clip(shape).border(if (selected) 2.dp else 1.dp, if (selected) palette.accent.toComposeColor() else (code ?: palette.border.toComposeColor()), shape)) {
                EntryThumb(b.editor, e, ThumbShape.TOP, Modifier.fillMaxSize())
                ThumbBadges(b, e, 6.dp)
                if (selecting) CheckRing(selected, Modifier.align(Alignment.TopEnd).padding(6.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OpenMark(b, e)
            Text(b.label(e), color = palette.text.toComposeColor(), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val meta = b.metaText(e)
        if (meta.isNotEmpty()) Text(meta, color = palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        b.pinnedWhere(e)?.let { where ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(XnotesIcons.folder, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(12.dp))
                Text(where, color = palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A heading over a Home shelf, with an optional action at its end. */
@Composable
internal fun ShelfTitle(title: String, action: String? = null, onAction: () -> Unit = {}) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = palette.text.toComposeColor(), fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (action != null) {
            Text(action, color = palette.accent.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(MaterialTheme.shapes.extraSmall).clickable(onClick = onAction).padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }
}

/**
 * Efnotes: a folder as the web app draws it, a big coloured folder (its colour code, else the theme
 * colour) with sheets peeking out and how many items it holds, its name and ••• under it.
 * It takes the frame the covers beside it do; in the [gallery] its name sits as theirs do.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BigFolderTile(b: ExplorerBody, e: BrowseEntry, gallery: Boolean = false) {
    val palette = LocalPalette.current
    val selecting = b.host.selecting()
    val press = remember { MutableInteractionSource() }
    val pulse = remember { Animatable(1f) }
    val pulsing = b.host.isPulsing(e)
    LaunchedEffect(pulsing) {
        if (pulsing) {
            pulse.animateTo(1.06f, tween(110))
            pulse.animateTo(1f, tween(160))
            b.host.onPulseDone(e)
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .scale(pulse.value)
            .registered(b, e)
            .combinedClickable(
                interactionSource = press,
                indication = null,
                onClick = { b.host.onClick(e) },
                onLongClick = { b.host.onLongClick(e) },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EntryCover(b, e, Modifier.fillMaxWidth().aspectRatio(b.coverRatio(e)).onShelf(b, e, press)) {
            if (selecting) CheckRing(b.host.isSelected(e), Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 8.dp))
        }
        Row(
            if (gallery) Modifier.fillMaxWidth().height(GALLERY_NAME) else Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(40.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                SyncMark(b, e)
                Text(
                    b.label(e), color = palette.text.toComposeColor(), fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) {
                if (!selecting) EntryMenuButton(b, e, palette.textDim.toComposeColor())
            }
        }
    }
}

/** How wide an entry's cover stands for its height: a book's in the gallery and where whole pages show, else a square. */
internal fun ExplorerBody.coverRatio(@Suppress("UNUSED_PARAMETER") e: BrowseEntry): Float =
    if (view.layout == com.xnotes.settings.ExplorerLayout.GALLERY || view.thumb == ThumbShape.PAGE) BOOK_RATIO else 1f

/** A cover on its shelf: it gives a little under a finger, and leaves its place to the one a held finger lifts. */
@Composable
private fun Modifier.onShelf(b: ExplorerBody, e: BrowseEntry, press: MutableInteractionSource): Modifier {
    val down by press.collectIsPressedAsState()
    val give = animateFloatAsState(if (down) PRESSED else if (b.host.isDropTarget(e)) LIFTED else 1f, Motion.small(), label = "press")
    return graphicsLayer {
        scaleX = give.value
        scaleY = give.value
        alpha = b.host.presence(e)
    }
}

/**
 * Efnotes: an entry as it stands in the library, the same on its shelf and in the hand: a book's cover, a
 * folder, or the square of the top of a page. [over] is laid on it by the tile, in place of its own marks while
 * items are picked; [marks] off leaves it bare.
 */
@Composable
internal fun EntryCover(b: ExplorerBody, e: BrowseEntry, modifier: Modifier, marks: Boolean = true, over: @Composable BoxScope.() -> Unit = {}) {
    val palette = LocalPalette.current
    if (e.isDir) return FolderFace(b, e, modifier, over)
    val selecting = b.host.selecting()
    val selected = b.host.isSelected(e)
    val accent = palette.accent.toComposeColor()
    val gallery = b.view.layout == com.xnotes.settings.ExplorerLayout.GALLERY
    if (gallery || b.view.thumb == ThumbShape.PAGE) {
        val code = b.colorOf(e)?.let { codeTint(it, palette) }
        BookCover(rememberThumb(b.editor, e, whole = true), b.coverKind(e), code ?: accent, selected, b.leaves(e), modifier) {
            if (marks && !selecting) { if (gallery) Box(Modifier.fillMaxSize().padding(8.dp)) { CoverMarks(b, e) } else ThumbBadges(b, e, named = false) }
            over()
        }
        return
    }
    val shape = MaterialTheme.shapes.medium
    Box(modifier.shadow(if (selected) 2.dp else 5.dp, shape).clip(shape).then(if (selected) Modifier.border(3.dp, accent, shape) else Modifier)) {
        EntryThumb(b.editor, e, b.view.thumb, Modifier.fillMaxSize())
        if (marks && !selecting) ThumbBadges(b, e, named = false)
        over()
    }
}

/** A folder in [base], its corners [round] px: the back, its tab, the sheets inside, then the front with its glow. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.folder(base: Color, round: Float) {
    val back = androidx.compose.ui.graphics.lerp(base, Color.Black, 0.22f)
    val light = androidx.compose.ui.graphics.lerp(base, Color.White, 0.22f)
    val w = size.width
    val h = size.height
    val r = androidx.compose.ui.geometry.CornerRadius(round)
    val tab = androidx.compose.ui.geometry.CornerRadius(round * 5f / 7f)
    val sheet = androidx.compose.ui.geometry.CornerRadius(round * 3f / 7f)
    drawRoundRect(back, topLeft = androidx.compose.ui.geometry.Offset(0f, 0f), size = androidx.compose.ui.geometry.Size(w * 0.45f, h * 0.2f), cornerRadius = tab)
    drawRoundRect(back, topLeft = androidx.compose.ui.geometry.Offset(0f, h * 0.06f), size = androidx.compose.ui.geometry.Size(w, h * 0.94f), cornerRadius = r)
    rotate(-3f, pivot = androidx.compose.ui.geometry.Offset(w * 0.45f, h * 0.3f)) {
        drawRoundRect(Color.White, topLeft = androidx.compose.ui.geometry.Offset(w * 0.07f, h * 0.12f), size = androidx.compose.ui.geometry.Size(w * 0.78f, h * 0.4f), cornerRadius = sheet)
    }
    drawRoundRect(Color(0xFFF8F4EA), topLeft = androidx.compose.ui.geometry.Offset(w * 0.16f, h * 0.17f), size = androidx.compose.ui.geometry.Size(w * 0.77f, h * 0.4f), cornerRadius = sheet)
    drawRoundRect(base.copy(alpha = 0.22f), topLeft = androidx.compose.ui.geometry.Offset(w * 0.02f, h * 0.36f), size = androidx.compose.ui.geometry.Size(w * 0.96f, h * 0.655f), cornerRadius = r)
    drawRoundRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(light, base), startY = h * 0.3f, endY = h),
        topLeft = androidx.compose.ui.geometry.Offset(0f, h * 0.3f), size = androidx.compose.ui.geometry.Size(w, h * 0.7f), cornerRadius = r,
    )
}

/** A folder's big coloured face (its colour code, else the theme colour), sheets peeking out of it. */
@Composable
private fun FolderFace(b: ExplorerBody, e: BrowseEntry, modifier: Modifier, over: @Composable BoxScope.() -> Unit) {
    val palette = LocalPalette.current
    val active = b.host.isSelected(e) || b.host.isDropTarget(e)
    val base = (b.colorOf(e)?.let { codeTint(it, palette) } ?: palette.accent.toComposeColor())
    Box(modifier) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            folder(base, 14.dp.toPx())
            // Picked, or under what is being carried: a line about it, clear of a folder of the same colour.
            if (active) {
                val off = 4.dp.toPx()
                fun about(x: Float, y: Float, wide: Float, high: Float, r: Float) = androidx.compose.ui.graphics.Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(x - off, y - off, x + wide + off, y + high + off, androidx.compose.ui.geometry.CornerRadius(r + off)))
                }
                val line = androidx.compose.ui.graphics.Path.combine(
                    androidx.compose.ui.graphics.PathOperation.Union,
                    about(0f, 0f, w * 0.45f, h * 0.2f, 10.dp.toPx()), about(0f, h * 0.06f, w, h * 0.94f, 14.dp.toPx()),
                )
                drawPath(line, palette.accent.toComposeColor(), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
            }
        }
        b.counts[e.documentUri]?.let { n ->
            Text(
                "$n", color = Color.White, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(MaterialTheme.shapes.small)
                    .background(Color.White.copy(alpha = 0.25f)).padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        SyncBadge(b, e, Modifier.align(Alignment.BottomStart).padding(10.dp))
        over()
    }
}
