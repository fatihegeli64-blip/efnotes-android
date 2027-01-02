package com.xnotes.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.canvas.Fit
import com.xnotes.core.model.ItemLook
import com.xnotes.core.model.Rgba
import com.xnotes.core.sync.Mark
import com.xnotes.core.sync.SyncPaths
import com.xnotes.core.util.DocumentKind
import com.xnotes.platform.DocMetaStore
import com.xnotes.platform.PdfExports
import com.xnotes.platform.sync.SyncEngine
import com.xnotes.settings.ExplorerSortKey
import com.xnotes.settings.ExplorerView
import com.xnotes.settings.PinnedFolder
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import java.time.Instant
import java.time.ZoneId
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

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
    /** The ••• under an entry: the menu a held finger brings up. */
    val onMenu: (BrowseEntry) -> Unit,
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
    val togglePin: (BrowseEntry) -> Unit,
    val toggleNotePin: (BrowseEntry) -> Unit,
    /** Sends a file out, as the file it is or as a PDF. */
    val share: (BrowseEntry, asPdf: Boolean) -> Unit,
    val saveCopy: (BrowseEntry) -> Unit,
    val exportPdf: (BrowseEntry) -> Unit,
    val convert: (BrowseEntry) -> Unit,
    val preview: (BrowseEntry) -> Unit,
    val editCover: (BrowseEntry) -> Unit,
    /** Opens the window a folder's colour, pattern and ornament are set in. */
    val editFolder: (BrowseEntry) -> Unit,
    /** Puts a file under the passcode, or takes it out from under it. */
    val lock: (BrowseEntry, on: Boolean) -> Unit,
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

    /** Efnotes: what [e] is made up with besides its cover. */
    fun make(e: BrowseEntry): com.xnotes.core.model.BookMake = (meta(e)?.make) ?: editor.knownMake(e)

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

    /** The colour a folder was given. Only folders carry one: a notebook has its cover. */
    fun colorOf(e: BrowseEntry): Rgba? = e.color.takeIf { e.isDir }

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

/** The top of a document's first page, cropped to fill a square. */
@Composable
internal fun EntryThumb(editor: Editor, entry: BrowseEntry, modifier: Modifier = Modifier) =
    ThumbImage(rememberThumb(editor, entry, whole = false), whole = false, modifier)

/** The top of [entry]'s first page as a square, or with [whole] the page entire; seeded from memory, null until loaded, and for a locked file whose page this would show. */
@Composable
internal fun rememberThumb(editor: Editor, entry: BrowseEntry, whole: Boolean): ImageBitmap? =
    if (editor.veils(entry.documentUri)) null else if (entry.cloud) rememberCloudCover(entry) else rememberFileThumb(editor, entry, whole)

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

/** A page's width over height from its rendered thumbnail, or [fallback] until that has loaded. */
internal fun pageRatio(img: ImageBitmap?, fallback: Float): Float = img?.let { it.width.toFloat() / it.height } ?: fallback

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
        if (pages > 1) TileBadge(XnotesIcons.pages, "$pages", Modifier.align(Alignment.BottomEnd))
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
    if (!e.isDir && b.editor.lock.isLocked(e.documentUri)) LockBadge(Modifier.align(Alignment.BottomEnd))
}

/** Efnotes: a white star on a dark round on the cover of a favourite. */
@Composable
internal fun FavouriteStar(b: ExplorerBody, e: BrowseEntry) {
    if (e.isDir || !b.host.isNotePinned(e)) return
    Box(Modifier.size(28.dp).background(Color(0x75141014), CircleShape), contentAlignment = Alignment.Center) {
        Icon(XnotesIcons.starFilled, stringResource(R.string.favourite), tint = Color.White, modifier = Modifier.size(16.dp))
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
            IconButton(onClick = { if (e.cloud) open = true else b.host.onMenu(e) }, modifier = Modifier.size(width = size, height = 36.dp)) {
                Icon(XnotesIcons.moreH, stringResource(R.string.more_for, b.label(e)), tint = tint, modifier = Modifier.size(18.dp))
            }
        }
        if (e.cloud) CloudEntryMenu(b, e, open) { open = false }
    }
}

/** What converting [e] is called: a note becomes a PDF and a PDF a note, and nothing else converts. */
internal fun convertLabel(e: BrowseEntry): Int? = if (e.isDir) null else when (DocumentKind.ofName(e.name)) {
    DocumentKind.NOTE -> R.string.convert_to_pdf
    DocumentKind.PDF -> R.string.convert_to_note
    else -> null
}

/** What can be done with a notebook that is only on Drive. */
@Composable
private fun CloudEntryMenu(b: ExplorerBody, e: BrowseEntry, expanded: Boolean, onDismiss: () -> Unit) {
    val m = b.host.menu
    TileMenu(expanded, onDismiss, 232.dp) {
        PanelCard(padding = NO_ROOM) { CardRow(stringResource(R.string.sync_download), XnotesIcons.fromDrive) { onDismiss(); m.download(e) } }
        PanelCard(padding = NO_ROOM) { CardRow(stringResource(R.string.sync_delete_from_drive), XnotesIcons.trash, danger = true) { onDismiss(); m.deleteFromDrive(e) } }
    }
}

/** Keeps a tile's coordinates registered for hit-testing a drag, and drops them when it leaves. */
@Composable
private fun Modifier.registered(b: ExplorerBody, e: BrowseEntry): Modifier {
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(e.documentUri) { onDispose { here[0]?.let { b.host.onGone(e, it) } } }
    return this.onPlaced { here[0] = it; b.host.onPlaced(e, it) }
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

/** One row of the List layout, on the [ground] of its card. [wide] shows the Pages, Size and date columns. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ListRow(b: ExplorerBody, e: BrowseEntry, wide: Boolean, ground: Modifier) {
    val palette = LocalPalette.current
    val selecting = b.host.selecting()
    val compact = b.view.compactRows
    val kind = b.kind(e)
    val dim = palette.textDim.toComposeColor()
    Row(
        ground
            .fillMaxWidth()
            .heightIn(min = if (compact) 48.dp else 66.dp)
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .registered(b, e)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { b.host.onClick(e) },
                onLongClick = if (e.isDir) ({ b.host.onLongClick(e) }) else null,
            )
            .padding(start = ROW_LINE_IN, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            RoundCheck(b.host.isSelected(e))
            Spacer(Modifier.width(14.dp))
        }
        Box(Modifier.width(LIST_COVER), contentAlignment = Alignment.Center) {
            when {
                e.isDir -> Icon(XnotesIcons.folderFilled, null, tint = folderTint(b.colorOf(e)), modifier = Modifier.size(if (compact) 26.dp else 30.dp))
                compact -> Icon(kindIcon(kind), null, tint = dim, modifier = Modifier.size(22.dp))
                else -> SmallCover(b, e, LIST_COVER)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OpenMark(b, e, 0.dp)
                SyncMark(b, e, 0.dp)
                PanelText(b.label(e), Modifier.weight(1f, fill = false), weight = FontWeight.Medium)
                if (b.host.isPinned(e)) Icon(XnotesIcons.pin, stringResource(R.string.pinned_to_sidebar), tint = dim, modifier = Modifier.size(14.dp))
                if (!e.isDir && b.host.isNotePinned(e)) Icon(XnotesIcons.starFilled, stringResource(R.string.favourite), tint = palette.textFaint.toComposeColor(), modifier = Modifier.size(14.dp))
                LockMark(b, e)
            }
            val said = listOfNotNull(b.whereOf?.invoke(e), b.metaText(e).ifEmpty { null }.takeIf { !wide })
            if (!compact && said.isNotEmpty()) PanelText(said.joinToString(" · "), size = 13f, color = dim)
        }
        if (wide) {
            @Composable
            fun cell(text: String, width: Dp) = PanelText(text, Modifier.width(width), size = 15f, color = dim, align = TextAlign.End)
            cell(if (e.isDir || kind == EntryKind.CANVAS) "" else b.pages(e).takeIf { it > 0 }?.toString().orEmpty(), LIST_PAGES_W)
            cell(if (e.isDir) b.counts[e.documentUri]?.let { itemsLabel(b.words, it) }.orEmpty() else formatSize(e.size), LIST_SIZE_W)
            cell(b.metaOverride?.invoke(e) ?: b.whenText(e, withTime = true), LIST_WHEN_W)
        }
        if (!selecting) EntryMenuButton(b, e, dim, size = LIST_MORE) else Spacer(Modifier.width(LIST_MORE))
    }
}

/** The small lock beside the name of a file under the passcode, where its cover is too small to carry one. */
@Composable
internal fun LockMark(b: ExplorerBody, e: BrowseEntry, modifier: Modifier = Modifier) {
    if (!e.isDir && b.editor.lock.isLocked(e.documentUri)) Icon(XnotesIcons.lock, stringResource(R.string.lock_locked), tint = LocalPalette.current.accentInk.toComposeColor(), modifier = modifier.size(15.dp))
}

/** A file's cover small enough for a row: the picture alone, bound on its left. */
@Composable
internal fun SmallCover(b: ExplorerBody, e: BrowseEntry, width: Dp) {
    val shape = RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 5.dp, bottomEnd = 5.dp)
    val palette = LocalPalette.current
    val img = rememberThumb(b.editor, e, whole = true)
    Box(Modifier.size(width, width / BOOK_RATIO).shadow(1.5.dp, shape).clip(shape).background(palette.paper.toComposeColor()), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(kindIcon(b.kind(e)), null, tint = palette.textFaint.toComposeColor(), modifier = Modifier.size(width * 0.5f))
    }
}

/** The width from which the list has room for its columns, and how wide each is. */
internal val LIST_WIDE = 620.dp
internal val LIST_PAGES_W = 64.dp
internal val LIST_SIZE_W = 96.dp
internal val LIST_WHEN_W = 136.dp

/** A row's room before its cover, the cover, and its ••• after everything. */
internal val ROW_LINE_IN = 18.dp
internal val LIST_COVER = 34.dp
internal val LIST_MORE = 40.dp

/** A file in the gallery: its cover in the frame every item shares, and only its name under it. */
@Composable
internal fun GalleryItem(b: ExplorerBody, e: BrowseEntry) {
    val press = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .clickable(interactionSource = press, indication = null) { b.host.onClick(e) }
            .registered(b, e),
    ) {
        EntryCover(b, e, Modifier.fillMaxWidth().aspectRatio(BOOK_RATIO).onShelf(b, e, press)) { PickMark(b, e) }
        ShelfName(b, e)
    }
}

/** The mark of an item that can be picked, in its picture's corner while items are. */
@Composable
private fun BoxScope.PickMark(b: ExplorerBody, e: BrowseEntry, inset: Dp = 9.dp) {
    if (b.host.selecting()) CheckRing(b.host.isSelected(e), Modifier.align(Alignment.BottomEnd).padding(inset))
}

/** What an item is called, under its picture; nothing else stands there. */
@Composable
private fun ShelfName(b: ExplorerBody, e: BrowseEntry) = Row(
    Modifier.fillMaxWidth().padding(top = 13.dp).heightIn(min = 20.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
) {
    OpenMark(b, e)
    if (e.isDir) SyncMark(b, e)
    PanelText(b.label(e), size = 15f, weight = FontWeight.Medium, align = TextAlign.Center)
}

/** A file on the timeline: its cover, [width] wide, over its name. */
@Composable
internal fun TimelineCard(b: ExplorerBody, e: BrowseEntry, width: Dp) {
    val press = remember { MutableInteractionSource() }
    Column(
        Modifier
            .width(width)
            .alpha(b.dim(e))
            .marked(b.host.isSelected(e))
            .clickable(interactionSource = press, indication = null) { b.host.onClick(e) }
            .registered(b, e),
    ) {
        EntryCover(b, e, Modifier.size(width, width / BOOK_RATIO).onShelf(b, e, press)) { PickMark(b, e, 6.dp) }
        ShelfName(b, e)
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
    Column(
        Modifier.width(168.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onOpen(e) },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(Modifier.size(168.dp).clip(shape).border(1.dp, palette.border.toComposeColor(), shape)) {
            EntryThumb(b.editor, e, Modifier.fillMaxSize())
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
            BookCover(rememberThumb(b.editor, e, whole = true), b.coverKind(e), palette.accent.toComposeColor(), selected, b.leaves(e), Modifier.size(width, width / BOOK_RATIO), b.make(e)) {
                if (selecting) CheckRing(selected, Modifier.align(Alignment.BottomEnd).padding(6.dp)) else ThumbBadges(b, e, 6.dp, named = false)
            }
        } else {
            val shape = MaterialTheme.shapes.medium
            Box(Modifier.size(width).clip(shape).border(if (selected) 2.dp else 1.dp, (if (selected) palette.accent else palette.border).toComposeColor(), shape)) {
                EntryThumb(b.editor, e, Modifier.fillMaxSize())
                ThumbBadges(b, e, 6.dp)
                if (selecting) CheckRing(selected, Modifier.align(Alignment.BottomEnd).padding(6.dp))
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
 * Efnotes: a folder among the books, in the frame their covers take: in its colour (else the theme's), the
 * covers of what is in it leaning out, how many it holds on its front, and its name under it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BigFolderTile(b: ExplorerBody, e: BrowseEntry) {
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
            .graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }
            .registered(b, e)
            .combinedClickable(
                interactionSource = press,
                indication = null,
                onClick = { b.host.onClick(e) },
                onLongClick = { b.host.onLongClick(e) },
            ),
    ) {
        EntryCover(b, e, Modifier.fillMaxWidth().aspectRatio(BOOK_RATIO).onShelf(b, e, press)) { PickMark(b, e) }
        ShelfName(b, e)
    }
}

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

/** [e]'s cover as the shelf shows it, with nothing on it: what stands for a file in a window about it. */
@Composable
internal fun FileCover(b: ExplorerBody, e: BrowseEntry, modifier: Modifier) =
    BookCover(rememberThumb(b.editor, e, whole = true), b.coverKind(e), LocalPalette.current.accent.toComposeColor(), false, b.leaves(e), modifier, b.make(e))

/**
 * Efnotes: an entry as it stands in the library, the same on its shelf and in the hand: a book's cover or a
 * folder. [over] is laid on it by the tile, in place of its own marks while items are picked; [marks] off
 * leaves it bare.
 */
@Composable
internal fun EntryCover(b: ExplorerBody, e: BrowseEntry, modifier: Modifier, marks: Boolean = true, over: @Composable BoxScope.() -> Unit = {}) {
    val palette = LocalPalette.current
    if (e.isDir) return FolderFace(b, e, modifier, over)
    val selecting = b.host.selecting()
    val selected = b.host.isSelected(e)
    val accent = palette.accent.toComposeColor()
    BookCover(rememberThumb(b.editor, e, whole = true), b.coverKind(e), accent, selected, b.leaves(e), modifier, b.make(e)) {
        if (marks && !selecting) Box(Modifier.fillMaxSize().padding(8.dp)) { CoverMarks(b, e) }
        over()
    }
}

/** The covers that lean out of a folder: where each stands and how it is turned, for one, two or three of them, the front one last. */
private val PEEK_PLACES = listOf(
    listOf(Triple(56f, 32f, 0.5f)),
    listOf(Triple(20f, 38f, -5f), Triple(90f, 34f, 5f)),
    listOf(Triple(100f, 40f, 7f), Triple(12f, 39f, -6f), Triple(56f, 32f, 0.5f)),
)

/** A folder's back with its tab, and its front, in a frame [FOLDER_W] wide. */
private val folderBack by lazy { androidx.compose.ui.graphics.vector.PathParser().parsePathString("M0 14A14 14 0 0 1 14 0H64c6 0 9 2 12 6l5 7c2 3 5 5 9 5h80a14 14 0 0 1 14 14V200H0Z").toPath() }
private const val FOLDER_W = 184f
private const val FOLDER_FRONT = 108f

/** A folder in [base], the [covers] of what is in it leaning out between its back and its front; [veil] whitens one that is picked. */
private fun DrawScope.folder(base: Color, art: FolderArt, covers: List<ImageBitmap>, veil: Boolean, ring: Color?) {
    val unit = size.width / FOLDER_W
    val high = size.height / unit
    val front = Path().apply { addRoundRect(RoundRect(0f, FOLDER_FRONT, FOLDER_W, high, CornerRadius(14f))) }
    scale(unit, unit, Offset.Zero) {
        drawPath(folderBack, lerp(base, Color.Black, 0.25f))
        PEEK_PLACES.getOrNull(covers.size - 1)?.forEachIndexed { i, (x, y, turn) -> leaning(covers[covers.size - 1 - i], x, y, turn) }
        drawPath(front, Brush.verticalGradient(listOf(lerp(base, Color.White, 0.28f), base), startY = FOLDER_FRONT, endY = high))
        clipPath(front) {
            drawMotif(art, base, Offset(0f, FOLDER_FRONT), Size(FOLDER_W, high - FOLDER_FRONT))
            drawRoundRect(Color.White.copy(alpha = 0.45f), Offset(0f, FOLDER_FRONT + 0.5f), Size(FOLDER_W, high), CornerRadius(14f), Stroke(1f))
            drawTrim(art, base, FOLDER_W, FOLDER_FRONT)
        }
        if (veil || ring != null) {
            val whole = Path.combine(PathOperation.Union, folderBack, front)
            if (veil) drawPath(whole, Color.White.copy(alpha = 0.3f))
            if (ring != null) drawPath(whole, ring, style = Stroke(3.dp.toPx() / unit))
        }
    }
}

/** A cover standing in a folder, cut to a book's frame and turned about its middle. */
private fun DrawScope.leaning(img: ImageBitmap, x: Float, y: Float, turn: Float) = rotate(turn, Offset(x + PEEK_W / 2f, y + PEEK_H / 2f)) {
    translate(x, y) {
        val edge = Path().apply { addRoundRect(RoundRect(0f, 0f, PEEK_W.toFloat(), PEEK_H.toFloat(), CornerRadius(2f), CornerRadius(5f), CornerRadius(5f), CornerRadius(2f))) }
        drawRoundRect(Color.Black.copy(alpha = 0.16f), Offset(-0.8f, -0.4f), Size(PEEK_W + 1.6f, PEEK_H + 2f), CornerRadius(5f))
        clipPath(edge) {
            val across = minOf(img.width, img.height * PEEK_W / PEEK_H)
            val down = minOf(img.height, img.width * PEEK_H / PEEK_W)
            drawImage(img, IntOffset((img.width - across) / 2, (img.height - down) / 2), IntSize(across, down), IntOffset.Zero, IntSize(PEEK_W, PEEK_H))
            drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.14f), 0.08f to Color.Transparent, 1f to Color.Transparent, endX = PEEK_W.toFloat()), size = Size(PEEK_W.toFloat(), PEEK_H.toFloat()))
        }
    }
}

private const val PEEK_W = 72
private const val PEEK_H = 101

/** The covers that lean out of the folder [e]: what each last stood as, drawn only for one never seen before. */
@Composable
private fun rememberPeek(editor: Editor, e: BrowseEntry): List<ImageBitmap> {
    if (e.cloud) return emptyList()
    val covers by key(editor, e.documentUri) {
        produceState(editor.peekCovers(e), e.modified, editor.thumbnailVersion, editor.lock.keys) {
            value = kotlinx.coroutines.withContext(Dispatchers.IO) { editor.folderPeek(e) }.first
                .filterNot { editor.veils(it.documentUri) }
                .mapNotNull { editor.loadLastCover(it.documentUri) ?: editor.pageThumbnail(it.documentUri, it.name, it.modified) }
        }
    }
    return covers
}

/** The folder [e] in its colour and its dress with what leans out of it, whitened when [picked]; [look] shows it in another. */
@Composable
internal fun FolderPocket(editor: Editor, e: BrowseEntry, picked: Boolean, modifier: Modifier, ring: Color? = null, look: ItemLook = e.look, name: String = e.name) {
    val covers = rememberPeek(editor, e)
    val base = folderTint(look.color)
    val art = rememberFolderArt(look.dress, name, base)
    androidx.compose.foundation.Canvas(modifier) { folder(base, art, covers, picked, ring) }
}

/** How many a folder [look]s to hold, at the end of its front's foot. */
@Composable
internal fun BoxScope.FolderCount(n: Int, look: ItemLook) {
    val base = folderTint(look.color)
    val (ground, ink) = countInk(rememberFolderArt(look.dress, "", base), base)
    PanelText(
        "$n",
        Modifier.align(Alignment.BottomEnd).then(
            if (ground == null) Modifier.padding(end = 12.dp, bottom = 10.dp)
            else Modifier.padding(end = 8.dp, bottom = 8.dp).background(ground, RoundedCornerShape(9.dp)).padding(horizontal = 8.dp, vertical = 1.dp),
        ),
        size = 15f, color = ink, weight = FontWeight.SemiBold,
    )
}

/** A folder's face: its colour, what leans out of it, and how many it holds. */
@Composable
private fun FolderFace(b: ExplorerBody, e: BrowseEntry, modifier: Modifier, over: @Composable BoxScope.() -> Unit) {
    val ring = if (b.host.isDropTarget(e)) LocalPalette.current.accent.toComposeColor() else null
    Box(modifier) {
        FolderPocket(b.editor, e, b.host.isSelected(e), Modifier.fillMaxSize(), ring)
        if (!b.host.selecting()) b.counts[e.documentUri]?.let { n -> FolderCount(n, e.look) }
        SyncBadge(b, e, Modifier.align(Alignment.BottomStart).padding(10.dp))
        over()
    }
}
