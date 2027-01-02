package com.xnotes.ui

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Orientation
import com.xnotes.core.model.PageSize
import com.xnotes.core.model.Rgba
import com.xnotes.core.sync.Direction
import com.xnotes.core.sync.SyncPaths
import com.xnotes.core.template.TemplateKind
import com.xnotes.core.util.DocKeys
import com.xnotes.core.util.DocumentKind
import com.xnotes.planner.PlannerPdf
import com.xnotes.platform.PdfOpenError
import com.xnotes.platform.sync.SyncEngine
import com.xnotes.settings.ExplorerLayout
import com.xnotes.settings.ExplorerSortKey
import com.xnotes.settings.ExplorerView
import com.xnotes.settings.FolderPlacement
import com.xnotes.settings.GroupBy
import com.xnotes.settings.TileSize
import com.xnotes.ui.glass.MenuHost
import com.xnotes.ui.glass.keepsake
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Pace
import com.xnotes.ui.theme.Palette
import com.xnotes.ui.theme.nested
import com.xnotes.ui.theme.paler
import com.xnotes.ui.theme.picture
import com.xnotes.ui.theme.rememberComing
import com.xnotes.ui.theme.shelfLayers
import com.xnotes.ui.theme.toComposeColor
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Which pane the backstage shows on the right. */
enum class BackstageView { HOME, PREFERENCES, ABOUT, TRASH, SYNC }

/** Whether the Home explorer is awaiting a new file/folder name. */
internal enum class CreateMode { NONE, FILE, CANVAS, FOLDER, QUICK, PLANNER, DIARY }

/** Entries copied or cut in the explorer; each remembers the folder it was listed in. */
private data class ClipItem(val entries: List<BrowseEntry>, val isCut: Boolean)

/** The stem (no extension) offered for a fresh note in [entries], from the filename template. */
private fun nextUntitled(editor: Editor, entries: List<BrowseEntry>?): String =
    editor.newNoteStem(entries.orEmpty().filter { !it.isDir }.map { it.name.lowercase() }.toSet())

/**
 * The full-screen "File" area (the home screen): an in-app file explorer rooted at a folder the user
 * granted, beside a navigation sidebar. On wide screens the sidebar collapses into an icon rail; on
 * phones it is a slide-over drawer. Creating things lives in the explorer's create button.
 */
@Composable
fun Backstage(
    editor: Editor,
    view: BackstageView,
    onSelectView: (BackstageView) -> Unit,
    onImportPdf: () -> Unit,
    onOpenFile: (String) -> Unit,
    onPickRoot: () -> Unit,
    onShareFile: (uri: String, asPdf: Boolean) -> Unit,
    onSaveCopyFile: (String) -> Unit,
    onExportFilePdf: (String) -> Unit,
    /** Home is the app's root: back from here leaves the app rather than dropping into the editor. */
    onExitApp: () -> Unit,
    /** Preferences asked to import a Helix code theme. */
    onImportCodeTheme: () -> Unit = {},
    /** Preferences asked to import a font file. */
    onImportFont: () -> Unit = {},
    /** Preferences asked to export the settings ([export]) or import them. */
    onBackup: (export: Boolean) -> Unit = {},
    /** Two picked files are to be opened together, one per pane of a split view. */
    onOpenSplit: (String, String) -> Unit = { _, _ -> },
    /** Several files are to be shared at once, as they are. */
    onShareFiles: (List<String>) -> Unit = {},
    /** Opens a file beside the note last open; null when there's no note to pair it with. */
    onOpenBeside: (String) -> (() -> Unit)? = { null },
    /** Picked items are to be exported as PDFs, zipped under the given name; the callback runs once a destination is chosen. */
    onExportPdfs: (List<BrowseEntry>, String, () -> Unit) -> Unit = { _, _, _ -> },
    /** The New note screen asked to import a template file. */
    onImportTemplate: () -> Unit = {},
    /** The New note screen asked to make a cover or page template from a picture. */
    onTemplateFromImage: (com.xnotes.core.template.TemplateKind) -> Unit = {},
) {
    // Below this width the sidebar becomes a slide-over drawer instead of a persistent pane.
    val compact = LocalConfiguration.current.screenWidthDp < COMPACT_WIDTH_DP
    // A folder is required to import into; without one, send the user to pick a folder first.
    val calls = ExplorerCalls(
        openFile = onOpenFile,
        pickRoot = onPickRoot,
        importPdf = { if (editor.browseRoot != null) onImportPdf() else onPickRoot() },
        shareFile = onShareFile,
        shareFiles = onShareFiles,
        saveCopyFile = onSaveCopyFile,
        exportFilePdf = onExportFilePdf,
        openSplit = onOpenSplit,
        openBeside = onOpenBeside,
        exportPdfs = onExportPdfs,
        importTemplate = onImportTemplate,
        templateFromImage = onTemplateFromImage,
    )
    // The backstage is the root of the stack — ordinary base content, not a dialog. The activity
    // window already runs edge-to-edge with the system bars hidden (EditorActivity.applyFullscreen).
    BackstageContent(editor, view, onSelectView, calls, onExitApp, onImportCodeTheme, onImportFont, onBackup)
}

/** Width from which the library's places fit its top row, and a window stands clear of the screen's sides. */
internal const val COMPACT_WIDTH_DP = 600

/** The library's own room from the screen's sides. */
private val PANE_GUTTER = 16.dp

/**
 * Efnotes: the library's backdrop, the same soft wash as behind a note's pages, tinted by the theme
 * colour (plain in dark mode).
 */
internal fun Modifier.efnotesDesk(palette: com.xnotes.ui.theme.Palette): Modifier =
    // The library's desk is the pages' one, faded: the books stand out, not the wash behind them.
    drawBehind { drawEfnotesDesk(palette.shelfLayers.paler(palette, if (palette.isDark) 0.4 else 0.6)) }

/** Efnotes: the desk's washes over this whole area. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawEfnotesDesk(layers: List<com.xnotes.ui.theme.DeskLayer>) {
    val m = maxOf(size.width, size.height)
    for (l in layers) when (l) {
        is com.xnotes.ui.theme.DeskLayer.Fill -> drawRect(l.color.toComposeColor())
        is com.xnotes.ui.theme.DeskLayer.Linear -> drawRect(
            androidx.compose.ui.graphics.Brush.linearGradient(
                *l.stops.zip(l.colors).map { (s, c) -> s to c.toComposeColor() }.toTypedArray(),
                start = androidx.compose.ui.geometry.Offset.Zero,
                end = androidx.compose.ui.geometry.Offset(size.width * l.toX, size.height * l.toY),
            ),
        )
        is com.xnotes.ui.theme.DeskLayer.Cloud -> {
            val c = l.color.toComposeColor()
            drawRect(
                androidx.compose.ui.graphics.Brush.radialGradient(
                    listOf(c.copy(alpha = l.alpha / 255f), c.copy(alpha = 0f)),
                    center = androidx.compose.ui.geometry.Offset(size.width * l.x, size.height * l.y),
                    radius = m * l.radius,
                ),
            )
        }
    }
}

@Composable
private fun BackstageContent(
    editor: Editor,
    view: BackstageView,
    onSelectView: (BackstageView) -> Unit,
    calls: ExplorerCalls,
    onExitApp: () -> Unit,
    onImportCodeTheme: () -> Unit,
    onImportFont: () -> Unit,
    onBackup: (Boolean) -> Unit,
) {
    val palette = LocalPalette.current
    var createMode by remember { mutableStateOf(CreateMode.NONE) }
    var drawerOpen by remember { mutableStateOf(false) }
    val prefs = remember(editor.prefsVersion) { editor.preferences }
    val dismissDrawer = { drawerOpen = false }

    val selectView: (BackstageView) -> Unit = { v ->
        if (v == BackstageView.HOME) createMode = CreateMode.NONE
        onSelectView(v)
        drawerOpen = false
    }
    // A sidebar pick the explorer has yet to act on, and what it is showing.
    var explorerNav by remember { mutableStateOf<ExplorerNav?>(null) }
    var explorerFolder by remember { mutableStateOf<String?>(null) }
    var explorerRecent by remember { mutableStateOf(false) }
    var explorerShelf by remember { mutableStateOf<LibraryShelf?>(null) }
    val link = remember(explorerNav) {
        ExplorerLink(explorerNav, { explorerNav = null }) { folder, recent, shelf ->
            explorerFolder = folder; explorerRecent = recent; explorerShelf = shelf
        }
    }
    // A tab's Show in folder lands on the folder its file is in.
    LaunchedEffect(editor.tabs.revealFolder) {
        val folder = editor.tabs.revealFolder ?: return@LaunchedEffect
        editor.tabs.revealFolder = null
        onSelectView(BackstageView.HOME)
        explorerNav = ExplorerNav(folder)
    }
    val scope = rememberCoroutineScope()
    // Favourites live in the notes folder, so pick up another device's edits whenever Home comes back.
    LaunchedEffect(editor.browseRoot, editor.tabs.homeEpoch) {
        withContext(Dispatchers.IO) { editor.loadNotePins() }
    }
    val recentActive = view == BackstageView.HOME && explorerRecent
    val shelfActive = if (view == BackstageView.HOME) explorerShelf else null
    val pins = if (prefs.sidebarPinned) editor.sidebarPins else emptyList()
    val activePin = if (view != BackstageView.HOME || explorerFolder == null || recentActive || shelfActive != null) -1
    else pins.indexOfFirst { runCatching { editor.browseDocId(it.uri) }.getOrNull() == explorerFolder }
    // With Trash off it leaves the sidebar, once whatever was already in it is restored or emptied.
    val trashCount = if (editor.browseRoot != null && (prefs.trashDays != 0 || editor.trashCount > 0)) editor.trashCount else -1
    LaunchedEffect(editor.browseRoot) { editor.browseRoot?.let { r -> withContext(Dispatchers.IO) { editor.purgeExpiredTrash(r, prefs.trashDays) } } }
    val showRecent = prefs.sidebarRecent && editor.browseRoot != null
    // Only whether sync needs the user, so a transfer's progress never recomposes the sidebar.
    val syncAlert by remember { com.xnotes.platform.sync.SyncEngine.state.map { it.needsYou }.distinctUntilChanged().flowOn(Dispatchers.Default) }.collectAsState(false)
    // Hidden from the sidebar, Sync still shows while something there needs the user.
    val sync = if (prefs.sidebarSync || syncAlert) syncAlert else null
    // What the menu says of the library and its pinned folders, read while it is open; what is known stands at once.
    val looks by produceState(editor.knownLooks(pins), drawerOpen, pins) {
        val root = editor.browseRoot
        if (drawerOpen && root != null) value = withContext(Dispatchers.IO) { editor.folderLooks(root, pins) }
    }
    val books = if (!drawerOpen) null else editor.browseRoot?.let { r -> editor.cachedChildren(r, editor.browseRootDocId(r))?.count { !it.isDir } }
    val nav = remember(view, pins, activePin, trashCount, showRecent, recentActive, shelfActive, sync, looks, books) {
        SidebarNav(
            view = view,
            homeSelected = view == BackstageView.HOME && activePin < 0 && !recentActive && shelfActive == null,
            shelf = shelfActive,
            onShelf = { selectView(BackstageView.HOME); explorerNav = ExplorerNav(null, shelf = it) },
            recent = if (!showRecent) null else recentActive,
            onRecent = { selectView(BackstageView.HOME); explorerNav = ExplorerNav(null, recent = true) },
            pins = pins,
            activePin = activePin,
            trashCount = trashCount,
            sync = sync,
            syncLive = { !editor.homeCovered },
            onHome = { selectView(BackstageView.HOME); explorerNav = ExplorerNav(null) },
            onSelectView = selectView,
            onOpenPin = { selectView(BackstageView.HOME); explorerNav = ExplorerNav(it.uri) },
            onUnpin = { editor.unpinFolder(it.uri) },
            books = books,
            look = { looks[it.uri] },
        )
    }

    // Home is the app's root, so it owns every back press while it's up (the editor sits
    // underneath in the same activity — letting the dialog dismiss would just bounce back to
    // it, and the editor's own handler would re-open Home: an endless loop). Back peels off
    // one layer at a time — drawer, Preferences, an in-progress create — and once at the bare
    // Home screen it leaves the app instead. A deeper explorer folder is popped first by the
    // explorer's own (more-nested) handler before this one ever sees the press.
    BackHandler {
        when {
            editor.tabs.backWhileOpening() -> Unit // a book just tapped is put back
            drawerOpen -> dismissDrawer()
            view != BackstageView.HOME -> selectView(BackstageView.HOME)
            createMode != CreateMode.NONE -> createMode = CreateMode.NONE
            else -> onExitApp()
        }
    }

    // Efnotes: the menu stands over the library, from its button, on every screen.
    MenuHost(Modifier.fillMaxSize().efnotesDesk(palette), mark = CircleShape) {
        val trash = view == BackstageView.TRASH
        BackstageMain(
            if (trash) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize(), editor, { drawerOpen = true },
            calls, createMode, { createMode = it }, link,
        )
        // Trash is a page of its own in the library's place, which stays as it is under it.
        val bin = rememberComing(trash, Pace.PAGE, standing = true)
        if (trash || bin.there) Box(Modifier.fillMaxSize().graphicsLayer { alpha = bin.seen }.efnotesDesk(palette).then(if (trash) Modifier.solid() else Modifier).keepsake(!trash)) {
            if (trash) CompositionLocalProvider(LocalOnDesk provides true) {
                Box(Modifier.fillMaxSize().padding(start = PANE_GUTTER, end = PANE_GUTTER, top = 4.dp)) {
                    TrashPane(editor, { drawerOpen = true }) { selectView(BackstageView.HOME) }
                }
            }
        }
        LibraryWindows(editor, view, selectView, onImportCodeTheme, onImportFont, onBackup, calls.pickRoot)
        val drawer = rememberComing(drawerOpen, Pace.PANEL)
        if (drawerOpen || drawer.there) {
            Box(
                // On its way out it leaves the library to the finger.
                Modifier.fillMaxSize().darkens(drawer)
                    .then(if (!drawerOpen) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null) { dismissDrawer() }),
            )
            Box(Modifier.slidesIn(drawer, PaddingValues(SIDEBAR_IN)).keepsake(!drawerOpen)) { if (drawerOpen) Opened { LibrarySidebar(Modifier, nav, dismissDrawer) } }
        }
    }
}

/** A sidebar pick for the explorer: a pinned folder, or none for the root. */
private class ExplorerNav(val folderUri: String?, val recent: Boolean = false, val shelf: LibraryShelf? = null)

/** The sidebar's line into the explorer: a pick to act on, and where the explorer reports what it shows. */
private class ExplorerLink(
    val nav: ExplorerNav?,
    val onNavHandled: () -> Unit,
    val onPlace: (folderDocId: String?, recent: Boolean, shelf: LibraryShelf?) -> Unit,
)

/** The library itself. */
@Composable
private fun BackstageMain(
    modifier: Modifier,
    editor: Editor,
    onShowSidebar: () -> Unit,
    calls: ExplorerCalls,
    createMode: CreateMode,
    onCreateMode: (CreateMode) -> Unit,
    link: ExplorerLink,
) {
    CompositionLocalProvider(LocalOnDesk provides true) {
        Box(modifier.padding(start = PANE_GUTTER, end = PANE_GUTTER, top = 4.dp, bottom = 12.dp)) {
            HomePane(editor, calls, createMode, onCreateMode, onShowSidebar, link)
        }
    }
}

/** Efnotes: the settings in a window over the library while [view] is on them, opened at the page it names. */
@Composable
private fun LibraryWindows(
    editor: Editor,
    view: BackstageView,
    onSelectView: (BackstageView) -> Unit,
    onImportCodeTheme: () -> Unit,
    onImportFont: () -> Unit,
    onBackup: (Boolean) -> Unit,
    onPickRoot: () -> Unit,
) {
    val close = { onSelectView(BackstageView.HOME) }
    // What was put back or brought in from a window stands in the library behind it.
    val before = remember { arrayOf(view) }
    LaunchedEffect(view) {
        if (view == BackstageView.HOME && before[0] != BackstageView.HOME) editor.listAgain()
        before[0] = view
    }
    FloatWindow(view != BackstageView.HOME && view != BackstageView.TRASH, close) {
        val start = when (view) {
            BackstageView.SYNC -> PrefCategory.SYNC
            BackstageView.ABOUT -> PrefCategory.ABOUT
            else -> null
        }
        PreferencesPane(editor, close, onImportCodeTheme, onImportFont, onBackup, onPickRoot, live = !editor.homeCovered, start = start)
    }
}

/** What the explorer hands back to the activity: opening, sharing and exporting files it can't do itself. */
private class ExplorerCalls(
    val openFile: (String) -> Unit,
    val pickRoot: () -> Unit,
    val importPdf: () -> Unit,
    /** Sends a file out, as the file it is or as a PDF. */
    val shareFile: (uri: String, asPdf: Boolean) -> Unit,
    val shareFiles: (List<String>) -> Unit,
    val saveCopyFile: (String) -> Unit,
    val exportFilePdf: (String) -> Unit,
    val openSplit: (String, String) -> Unit,
    /** Opens a file beside the note last open, or null when there is none to pair it with. */
    val openBeside: (String) -> (() -> Unit)?,
    /** Exports picked items as PDFs, zipped under the given name; the callback runs once a destination is chosen. */
    val exportPdfs: (List<BrowseEntry>, String, () -> Unit) -> Unit,
    val importTemplate: () -> Unit,
    val templateFromImage: (com.xnotes.core.template.TemplateKind) -> Unit,
)

@Composable
private fun HomePane(
    editor: Editor,
    calls: ExplorerCalls,
    createMode: CreateMode,
    onCreateMode: (CreateMode) -> Unit,
    onShowSidebar: () -> Unit,
    link: ExplorerLink,
) {
    val focusManager = LocalFocusManager.current
    // A tap on empty space anywhere in the pane drops focus from the search field, dismissing it
    // (children like tiles and buttons consume their own taps, so this only fires "outside").
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }) {
        ExplorerSection(editor, calls, createMode, onCreateMode, onShowSidebar, link)
    }
}

// --- explorer section ---

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ExplorerSection(
    editor: Editor,
    calls: ExplorerCalls,
    createMode: CreateMode,
    onCreateMode: (CreateMode) -> Unit,
    onShowSidebar: () -> Unit,
    link: ExplorerLink,
) {
    val palette = LocalPalette.current
    val root = editor.browseRoot
    val nav = link.nav
    if (root == null) {
        if (nav != null) LaunchedEffect(nav) { link.onNavHandled() }
        Column(Modifier.fillMaxSize()) {
            LibraryBar(start = { RoundPlate(XnotesIcons.sidebar, stringResource(R.string.show_sidebar), onClick = onShowSidebar) }, end = {})
            EfnotesHeading()
            NoLibrary(calls.pickRoot) { editor.useInternalStorage() }
        }
        return
    }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val words = rememberExplorerWords()
    val density = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val compactScreen = screenWidthDp < COMPACT_WIDTH_DP
    val paneWidth = screenWidthDp.dp - PANE_GUTTER * 2
    val prefs = remember(editor.prefsVersion) { editor.preferences }
    val rootDocId = remember(root) { editor.browseRootDocId(root) }
    val stack = remember(root) { mutableStateListOf<Pair<String, String>>() }
    val currentDocId = if (stack.isEmpty()) rootDocId else stack.last().first
    var refreshKey by remember(root) { mutableIntStateOf(0) }
    var fieldError by remember(root) { mutableStateOf<String?>(null) }
    var renaming by remember(root) { mutableStateOf<BrowseEntry?>(null) }
    val selection = remember(root) { mutableStateListOf<BrowseEntry>() }
    // While items are being picked, which begins and ends by itself: none need be.
    var picking by remember(root) { mutableStateOf(false) }
    fun donePicking() { picking = false; selection.clear() }
    // Notes picked for Merge, in pick order, while its review dialog is up.
    var merging by remember(root) { mutableStateOf<List<BrowseEntry>?>(null) }
    merging?.let { picked ->
        MergeDialog(picked, onDismiss = { merging = null }) { order, name ->
            merging = null
            editor.mergeNotes(order.map { it.documentUri }, name) { made ->
                if (made == null) return@mergeNotes
                donePicking()
                refreshKey++
                editor.say(
                    context.getString(R.string.merged_into, com.xnotes.core.util.DocumentKind.stripSuffix(made.name)),
                    context.getString(R.string.open) to { calls.openFile(made.uri) },
                )
            }
        }
    }
    var clipboard by remember(root) { mutableStateOf<ClipItem?>(null) }
    var pendingDelete by remember(root) { mutableStateOf<List<BrowseEntry>?>(null) }
    var moving by remember(root) { mutableStateOf<List<BrowseEntry>?>(null) }
    var previewing by remember(root) { mutableStateOf<BrowseEntry?>(null) }
    var covering by remember(root) { mutableStateOf<BrowseEntry?>(null) }
    var dressing by remember(root) { mutableStateOf<BrowseEntry?>(null) }
    var opError by remember(root) { mutableStateOf<String?>(null) }
    var query by remember(root) { mutableStateOf("") }
    // The search, until it is ended, and what of the library it shows.
    var searchOpen by remember(root) { mutableStateOf(false) }
    var sieve by remember(root) { mutableStateOf(Sieve.ALL) }
    // Set from the sidebar: what was opened lately, from every folder, in place of the folder.
    var showRecent by remember(root) { mutableStateOf(false) }
    // Set from the drawer: the favourites, or the top folder's folders alone, in place of the folder.
    var shelf by remember(root) { mutableStateOf<LibraryShelf?>(null) }
    var includeSubfolders by remember(root) { mutableStateOf(true) }
    var timelineMonth by remember(root) { mutableStateOf<YearMonth?>(null) }
    var columnsPick by remember(root) { mutableStateOf<BrowseEntry?>(null) }
    var metaTick by remember(root) { mutableIntStateOf(0) }
    fun clearUp() { donePicking(); opError = null; columnsPick = null }
    // A sidebar pick replaces the path with a folder's chain from the root, or shows a shelf of its own.
    LaunchedEffect(nav) {
        val target = nav ?: return@LaunchedEffect
        if (target.shelf != null) {
            shelf = target.shelf
            stack.clear()
            opError = null
            showRecent = false
        } else if (target.recent) {
            showRecent = true
            shelf = null
        } else {
            val folderUri = target.folderUri
            val chain = if (folderUri == null) emptyList() else withContext(Dispatchers.IO) { editor.folderChain(root, folderUri) }
            if (chain == null) {
                opError = context.getString(R.string.err_open_folder)
            } else {
                stack.clear()
                stack.addAll(chain)
                opError = null
            }
            showRecent = false
            shelf = null
        }
        donePicking()
        columnsPick = null
        searchOpen = false
        query = ""
        link.onNavHandled()
    }
    LaunchedEffect(currentDocId, showRecent, shelf) { link.onPlace(if (stack.isEmpty()) null else currentDocId, showRecent, shelf) }
    // A search, or a sieve on its own, looks through every folder from here down.
    val searching = query.isNotBlank() || sieve != Sieve.ALL
    LaunchedEffect(searching) { if (searching) { showRecent = false; shelf = null } }
    LaunchedEffect(searchOpen) { if (!searchOpen) sieve = Sieve.ALL }
    // Home opens on the folder last shown when set to; until that's settled, nothing is saved over it.
    var settled by remember(root) { mutableStateOf(false) }
    LaunchedEffect(root) {
        val last = editor.lastFolder
        if (prefs.homeOpensTo == "last" && nav == null && last != null && stack.isEmpty()) {
            withContext(Dispatchers.IO) { editor.folderChain(root, last) }?.let { chain -> if (stack.isEmpty()) stack.addAll(chain) }
        }
        settled = true
    }
    LaunchedEffect(currentDocId, settled) {
        if (settled) editor.setLastFolder(if (stack.isEmpty()) null else android.provider.DocumentsContract.buildDocumentUriUsingTree(android.net.Uri.parse(root), currentDocId).toString())
    }
    // Changing folders drops a stale query so it can't carry into a folder the user just opened.
    LaunchedEffect(currentDocId) { searchOpen = false; query = ""; sieve = Sieve.ALL }
    // Inside a subfolder, back climbs one level out (this sits below the Backstage's root
    // handler, so it's consulted first and only fires while there's a folder to leave).
    BackHandler(enabled = stack.isNotEmpty()) {
        stack.removeAt(stack.lastIndex)
        clearUp()
    }
    BackHandler(enabled = showRecent) {
        showRecent = false
        donePicking()
    }
    BackHandler(enabled = shelf != null) {
        shelf = null
        donePicking()
    }

    val folderKey = editor.folderKey(root, currentDocId)
    val view = editor.viewFor(folderKey)
    val setView: (ExplorerView) -> Unit = { editor.setView(folderKey, it) }
    val setViewNow = rememberUpdatedState(setView)
    val viewNow = rememberUpdatedState(view)
    val flat = searching || showRecent || shelf != null
    val layout = when {
        flat && (view.layout == ExplorerLayout.COLUMNS || view.layout == ExplorerLayout.TIMELINE) -> ExplorerLayout.GALLERY
        compactScreen && view.layout == ExplorerLayout.COLUMNS -> ExplorerLayout.LIST
        else -> view.layout
    }
    val layoutNow = rememberUpdatedState(layout)
    val menuLayouts = ExplorerLayout.entries.filter { (it in prefs.switcherLayouts || it == view.layout) && !(compactScreen && it == ExplorerLayout.COLUMNS) }

    // Listing. Re-keyed on each return to Home so coming back from the editor re-queries the folder, picking up
    // the just-closed note's new mtime (its tile refreshes) and any newly created/discovered items.
    // It says whose it is, so the shelf turns to a folder just opened only once there is something to put on it.
    val listing by produceState(editor.cachedChildren(root, currentDocId)?.let { currentDocId to it }, root, currentDocId, refreshKey, editor.tabs.homeEpoch, editor.treeVersion) {
        if (value?.first != currentDocId) editor.cachedChildren(root, currentDocId)?.let { value = currentDocId to it }
        value = currentDocId to withContext(Dispatchers.IO) { editor.browseChildren(root, currentDocId) }
    }
    val entries = listing?.second
    // Notes only on Google Drive, and the folders holding them, join the folder's own, dimmed, until they
    // are here. Only what the listing needs is read, so a transfer's progress never recomposes the explorer.
    val syncConnected by remember { com.xnotes.platform.sync.SyncEngine.state.map { it.connected }.distinctUntilChanged().flowOn(Dispatchers.Default) }
        .collectAsState(com.xnotes.platform.sync.SyncEngine.state.value.connected)
    val syncTick = remember { com.xnotes.platform.sync.SyncEngine.state.map { it.tick }.distinctUntilChanged().flowOn(Dispatchers.Default) }
        .collectAsState(com.xnotes.platform.sync.SyncEngine.state.value.tick)
    val syncFolder = stack.joinToString("/") { it.second }
    // The count is read inside, so a note going up recomposes the explorer only when the notes on Drive alone change.
    val cloudEntries by remember(entries, syncConnected, syncFolder, currentDocId) {
        val here = entries.orEmpty().mapTo(HashSet()) { it.name.lowercase() }
        derivedStateOf(structuralEqualityPolicy()) {
            syncTick.value
            if (!syncConnected) emptyList() else com.xnotes.platform.sync.SyncEngine.cloudOnly(syncFolder, here).map { d ->
                BrowseEntry(
                    com.xnotes.core.sync.SyncPaths.name(d.path), BrowseEntry.CLOUD_URI + d.path, d.folder, if (d.folder) 0L else d.size, d.modified,
                    d.created.takeIf { it > 0 } ?: d.modified, parentDocId = currentDocId, cloud = true,
                )
            }
        }
    }
    val listed = entries?.let { if (cloudEntries.isEmpty()) it else it + cloudEntries }
    var pulling by remember(root) { mutableStateOf(false) }
    LaunchedEffect(pulling) {
        if (!pulling) return@LaunchedEffect
        delay(600)
        com.xnotes.platform.sync.SyncEngine.state.first { it.status != com.xnotes.platform.sync.SyncEngine.Status.CHECKING }
        pulling = false
    }
    val trimmed = query.trim()
    // When searching, recurse the whole subtree (debounced) and show what matches, wherever it is.
    val results by produceState<List<BrowseEntry>?>(emptyList(), root, currentDocId, trimmed, searching, refreshKey, editor.tabs.homeEpoch, editor.treeVersion) {
        if (!searching) { value = emptyList(); return@produceState }
        value = null
        if (trimmed.isNotEmpty()) delay(250) // debounce keystrokes before walking the tree
        value = withContext(Dispatchers.IO) { editor.searchEntries(root, currentDocId, trimmed) }
    }
    val timeline by produceState<TreeFiles?>(null, root, currentDocId, includeSubfolders, refreshKey, editor.tabs.homeEpoch, editor.treeVersion, layout == ExplorerLayout.TIMELINE) {
        if (layout != ExplorerLayout.TIMELINE) return@produceState
        value = withContext(Dispatchers.IO) { editor.filesUnder(root, currentDocId, includeSubfolders) }
    }
    val shelves = prefs.homeOpensTo == "shelves" && stack.isEmpty() && !flat &&
        (layout == ExplorerLayout.GALLERY || layout == ExplorerLayout.LIST)
    val recents by produceState<List<RecentEntry>?>(null, root, showRecent || shelves, editor.recentDocs, refreshKey, editor.tabs.homeEpoch, editor.treeVersion) {
        if (showRecent || shelves) value = withContext(Dispatchers.IO) { editor.recentEntries(root) }
    }
    val recentByUri = remember(recents) { recents.orEmpty().associateBy { it.entry.documentUri } }
    // Pinned notes head the top folder in the layouts that read top to bottom, nowhere else.
    val showPinned = stack.isEmpty() && !flat &&
        (layout == ExplorerLayout.GALLERY || layout == ExplorerLayout.LIST)
    val pinnedRaw by produceState(emptyList<BrowseEntry>(), root, showPinned, editor.notePins, refreshKey, editor.tabs.homeEpoch, editor.treeVersion) {
        value = if (showPinned && editor.notePins.isNotEmpty()) withContext(Dispatchers.IO) { editor.pinnedEntries(root) } else emptyList()
    }
    // Null until read, so the page never claims to be empty before it knows.
    val favourites by produceState<List<BrowseEntry>?>(null, root, shelf, editor.notePins, refreshKey, editor.tabs.homeEpoch, editor.treeVersion) {
        if (shelf == LibraryShelf.FAVOURITES) value = withContext(Dispatchers.IO) { editor.pinnedEntries(root).filterNot { it.isDir } }
    }
    val pinnedUris = remember(pinnedRaw) { pinnedRaw.mapTo(HashSet()) { it.documentUri } }
    val source: List<BrowseEntry>? = when {
        showRecent -> recents?.map { it.entry }
        searching -> results
        shelf == LibraryShelf.FAVOURITES -> favourites
        shelf == LibraryShelf.FOLDERS -> listed?.filter { it.isDir }
        layout == ExplorerLayout.TIMELINE -> timeline?.files
        // Efnotes: favourites (pinned notes) sit first in the top folder's own grid, with no shelf of their own.
        showPinned && pinnedUris.isNotEmpty() -> listed?.let { l -> pinnedRaw.filterNot { it.isDir } + l.filterNot { it.documentUri in pinnedUris } }
        else -> listed
    }
    val kindOf: (BrowseEntry) -> EntryKind = { entryKind(it) }
    val withCreated: (BrowseEntry) -> BrowseEntry = { e -> editor.createdOf(e).let { if (it == e.created) e else e.copy(created = it) } }
    // A note just left has its save still on its way: it takes its new place at once, not under the finger a moment later.
    val sent = remember(editor.tabs.homeEpoch, editor.treeVersion, entries) { editor.sentToFile }
    val writtenAt = remember(sent) { writtenBy(sent) }
    val arrange: (List<BrowseEntry>) -> List<BrowseEntry> = remember(view.sortKey, view.descending, view.folders, sieve, editor.notePins, searching, metaTick, writtenAt) {
        { list ->
            list.filter { e -> sieve.lets(kindOf(e)) { editor.isNotePinned(e.documentUri) } && (!e.isDir || searching || view.folders != FolderPlacement.HIDDEN) }
                .map(withCreated)
                .sortedWith(explorerComparator(view.sortKey, view.descending, foldersFirst = view.folders != FolderPlacement.MIXED, modifiedOf = writtenAt) { it.created })
        }
    }
    // Recent keeps the order things were opened in.
    val arranged = remember(source, arrange, showRecent, shelf) {
        // The folders page shows them whatever the view does with folders among the notes.
        if (shelf == LibraryShelf.FOLDERS) source?.map(withCreated)?.sortedWith(explorerComparator(view.sortKey, view.descending) { it.created })
        else if (showRecent) source else source?.let(arrange)
    }
    // Columns are how one gets around in that layout, so their folders stay whatever the placement says.
    val columnsArrange: (List<BrowseEntry>) -> List<BrowseEntry> = remember(view.sortKey, view.descending, metaTick) {
        { list ->
            list.map(withCreated)
                .sortedWith(explorerComparator(view.sortKey, view.descending) { it.created })
        }
    }
    val pinned = remember(pinnedRaw, arrange, showPinned) { if (showPinned) arrange(pinnedRaw).filterNot { it.isDir } else emptyList() }
    val now = remember(arranged) { System.currentTimeMillis() }
    val folderRow = remember(arranged, view.folders, layout, shelf) {
        if (shelf == LibraryShelf.FOLDERS) arranged.orEmpty()
        else if (view.folders == FolderPlacement.TOP && layout != ExplorerLayout.TIMELINE) arranged.orEmpty().filter { it.isDir } else emptyList()
    }
    val pool = remember(arranged, view.folders, shelf) { if (shelf == LibraryShelf.FOLDERS) emptyList() else if (view.folders == FolderPlacement.MIXED) arranged.orEmpty() else arranged.orEmpty().filterNot { it.isDir } }
    val groups = remember(pool, view.groupBy, view.sortKey, view.descending, metaTick, showRecent, pinnedUris, writtenAt) {
        groupEntries(
            words,
            pool, if (showRecent) GroupBy.NONE else view.groupBy, view.sortKey, view.descending, kindOf, now, ZoneId.systemDefault(),
            WeekFields.of(java.util.Locale.getDefault()).firstDayOfWeek, writtenAt,
        ).let { gs ->
            // Efnotes: favourites first within each group, the rest in the order chosen.
            if (pinnedUris.isEmpty()) gs else gs.map { g -> EntryGroup(g.key, g.label, g.items.sortedBy { if (it.documentUri in pinnedUris) 0 else 1 }) }
        }
    }
    val metas = remember(arranged, metaTick) { arranged.orEmpty().filter { !it.isDir }.associate { it.documentUri to editor.cachedMeta(it) } }
    val counts by produceState(emptyMap<String, Int>(), root, arranged, prefs.showFolderCounts) {
        val folders = arranged.orEmpty().filter { it.isDir && !it.cloud }
        value = if (!prefs.showFolderCounts || folders.isEmpty()) emptyMap()
        else withContext(Dispatchers.IO) { folders.associate { it.documentUri to editor.folderItemCount(it) } }
    }

    // Drag-to-move state. While a selection is being dragged onto a folder, [dragPos] is the finger
    // position in window coords, [folderSpots] maps each visible folder to its coordinates for
    // hit-testing, [dropTargetUri] is the folder under the finger, and [pulseUri] flashes the folder a
    // dropped move just landed in. [boxCoords] anchors the floating preview into the body's own space.
    // Coordinates, not rects: tiles move every frame of a scroll or resize, and only a drag needs bounds.
    val folderSpots = remember(root) { HashMap<String, LayoutCoordinates>() }
    val fileSpots = remember(root) { HashMap<String, LayoutCoordinates>() }
    var dragItems by remember(root) { mutableStateOf<List<BrowseEntry>>(emptyList()) }
    var dragPos by remember(root) { mutableStateOf<Offset?>(null) }
    var dropTargetUri by remember(root) { mutableStateOf<String?>(null) }
    var pulseUri by remember(root) { mutableStateOf<String?>(null) }
    var boxCoords by remember(root) { mutableStateOf<LayoutCoordinates?>(null) }
    // What a held finger has off the shelf: with its menu, or on its way to a folder.
    var held by remember(root) { mutableStateOf<Held?>(null) }
    val window = windowSize()
    LaunchedEffect(window, currentDocId) { held = null }
    val haptics = LocalHapticFeedback.current
    // Each place keeps how far it was scrolled, so coming back out of a folder finds the shelf as it was left.
    val kept = rememberLazyGridState() to rememberLazyListState()
    val places = remember(root) { HashMap<String, ShelfPlace>() }
    val placeId = when {
        showRecent -> "recent"
        shelf != null -> "shelf:$shelf"
        // Its columns already hold every folder on the way, so they are one place.
        layout == ExplorerLayout.COLUMNS -> "columns"
        else -> "folder:$currentDocId"
    }
    val shownPlace = remember(root) { arrayOfNulls<ShelfPage>(1) }
    val place = remember(root, placeId) {
        val chain = stack.map { it.first }
        val before = shownPlace[0]
        // One opened anew starts at its top; the shelves around it are left as they were.
        if (before == null) ShelfPlace(kept.first, kept.second).also { places[placeId] = it }
        else if (before.chain != null && before.chain.size > chain.size && before.chain.subList(0, chain.size) == chain) places.getOrPut(placeId) { ShelfPlace() }
        else ShelfPlace().also { places[placeId] = it }
    }
    val galleryState = place.gallery
    val listState = place.list
    val timelineState = rememberLazyListState()
    val scrollNow = rememberUpdatedState<ScrollableState>(
        when (layout) { ExplorerLayout.LIST -> listState; ExplorerLayout.TIMELINE -> timelineState; else -> galleryState },
    )
    // Page counts, PDF flags and the created times files record fill in behind the listing, a few files at a
    // time. Each telling lays the whole shelf out anew, so they are told together, and never while it moves.
    LaunchedEffect(source) {
        val todo = source?.filter { !it.isDir && !it.cloud && editor.cachedMeta(it) == null && DocumentKind.isDocument(it.name) }
        if (todo.isNullOrEmpty()) return@LaunchedEffect
        var told = 0L
        var untold = false
        try {
            for (chunk in todo.chunked(6)) {
                withContext(Dispatchers.IO) { chunk.forEach { editor.docMetaFor(it) } }
                untold = true
                val now = android.os.SystemClock.uptimeMillis()
                if (now - told < META_TELLS_MS || scrollNow.value.isScrollInProgress) continue
                metaTick++
                told = now
                untold = false
            }
            snapshotFlow { scrollNow.value.isScrollInProgress }.first { !it }
        } finally {
            if (untold) metaTick++
        }
    }
    fun toggleSelect(e: BrowseEntry) {
        val i = selection.indexOfFirst { it.documentUri == e.documentUri }
        if (i >= 0) selection.removeAt(i) else selection.add(e)
    }
    // The folder under the finger, ignoring any folder that's itself part of the dragged selection.
    fun updateDropTarget(pos: Offset) {
        dropTargetUri = folderSpots.entries
            .firstOrNull { (uri, c) -> c.isAttached && c.boundsInWindow().contains(pos) && dragItems.none { it.documentUri == uri } }?.key
    }
    // While dragging a selection near the top/bottom edge of the body, keep it scrolling so a folder
    // that's currently off-screen can still be reached, the same way the toolbar drag does.
    val autoScrollBand = with(density) { 72.dp.toPx() }
    val headerBand = with(density) { EXPLORER_HEADER.toPx() }
    LaunchedEffect(dragPos != null) {
        while (dragPos != null) {
            val pos = dragPos
            val bc = boxCoords
            if (pos != null && bc != null && bc.isAttached) {
                val b = bc.boundsInWindow()
                val top = b.top + headerBand // the files run up under the header, so its bottom is their top edge
                val delta = when {
                    pos.y < top + autoScrollBand -> -((top + autoScrollBand - pos.y) / autoScrollBand).coerceIn(0f, 1f) * autoScrollBand
                    pos.y > b.bottom - autoScrollBand -> ((pos.y - (b.bottom - autoScrollBand)) / autoScrollBand).coerceIn(0f, 1f) * autoScrollBand
                    else -> 0f
                }
                if (delta != 0f) {
                    scrollNow.value.scrollBy(delta)
                    updateDropTarget(pos)
                }
            }
            delay(16L)
        }
    }

    val callsNow = rememberUpdatedState(calls)
    val searchingNow = rememberUpdatedState(searching)
    val prefsNow = rememberUpdatedState(prefs)
    val rootName by produceState(editor.cachedRootName(root), root) { value = withContext(Dispatchers.IO) { editor.browseRootName(root) } }
    fun openChain(folderUri: String) {
        scope.launch {
            val chain = withContext(Dispatchers.IO) { editor.folderChain(root, folderUri) }
            if (chain == null) opError = context.getString(R.string.err_open_folder) else {
                stack.clear()
                stack.addAll(chain)
                showRecent = false
                shelf = null
                searchOpen = false
                query = ""
                sieve = Sieve.ALL
                clearUp()
            }
        }
    }
    fun openFolder(e: BrowseEntry) {
        opError = null
        // Read afresh: the tile callbacks outlive the composition this was built in.
        if (searchingNow.value || showRecent || shelf != null) openChain(e.documentUri) else {
            stack.add(editor.browseDocId(e.documentUri) to e.name)
            columnsPick = null
        }
    }
    // Into Trash with an Undo, or through the delete-for-good dialog when Trash is off or can't take an item.
    // Efnotes: what hands out or throws away something under the passcode asks for it first.
    fun unlocked(items: List<BrowseEntry>, then: () -> Unit) = editor.lock.pass(items.map { it.documentUri }, then = then)
    fun preview(e: BrowseEntry) = editor.lock.pass(listOf(e.documentUri), stay = true) { previewing = e }
    fun remove(items: List<BrowseEntry>) = unlocked(items) {
        if (items.isEmpty()) return@unlocked
        if (prefsNow.value.trashDays == 0) { pendingDelete = items; return@unlocked }
        donePicking(); opError = null
        scope.launch {
            val (trashed, failed) = withContext(Dispatchers.IO) { editor.trashEntries(root, items) }
            refreshKey++
            if (trashed.isNotEmpty()) {
                val what = if (trashed.size == 1) context.getString(R.string.moved_one_to_trash, entryLabel(trashed.first().entry)) else context.resources.getQuantityString(R.plurals.moved_items_to_trash, trashed.size, trashed.size)
                editor.say(what, context.getString(R.string.undo) to { editor.undoTrash(root, trashed) })
            }
            if (failed.isNotEmpty()) {
                opError = context.resources.getQuantityString(R.plurals.err_move_items_to_trash, failed.size, failed.size)
                pendingDelete = failed
            }
        }
    }
    // Into a folder, saying where, with the way back on the message.
    fun moveInto(items: List<BrowseEntry>, targetDocId: String) {
        opError = null
        scope.launch {
            val away = items.count { it.parentDocId != targetDocId }
            val (moved, where) = withContext(Dispatchers.IO) { editor.moveEntriesInto(root, items, targetDocId) to editor.folderTitle(root, targetDocId) }
            donePicking(); refreshKey++
            val gone = moved.filter { it.from.parentDocId != targetDocId }
            if (moved.size < items.size) opError = context.getString(R.string.err_move_some)
            else if (gone.isNotEmpty() && away > 0 && where != null) {
                val what = if (gone.size == 1) context.getString(R.string.moved_one_into, entryLabel(gone.first().from), where) else context.resources.getQuantityString(R.plurals.moved_items_into, gone.size, gone.size, where)
                editor.say(what, context.getString(R.string.undo) to { editor.undoMove(root, gone) })
            }
        }
    }
    // Colours tried one after another are written in that order, so the last one stays.
    val colouring = remember(root) { Mutex() }
    fun recolour(folder: BrowseEntry, c: Rgba?) {
        scope.launch {
            colouring.withLock { withContext(Dispatchers.IO) { editor.setItemColor(root, folder.parentDocId, folder.name, c) } }
            refreshKey++
        }
    }
    var deletingCloud by remember(root) { mutableStateOf<String?>(null) }
    var resolving by remember(root) { mutableStateOf<String?>(null) }
    var confirmFolder by remember(root) { mutableStateOf<(() -> Unit)?>(null) }
    // A note only on Drive comes down on a tap, and opens once it has; offline, the tap says so instead of spinning.
    fun fetchCloud(e: BrowseEntry, open: Boolean) {
        val name = DocumentKind.stripSuffix(e.name)
        if (!com.xnotes.platform.sync.SyncEngine.isOnline()) {
            editor.say(context.getString(R.string.sync_offline_open, name))
            return
        }
        com.xnotes.platform.sync.SyncEngine.fetch(e.cloudPath) { uri ->
            refreshKey++
            if (uri == null) editor.say(context.getString(R.string.sync_fetch_failed, name))
            else if (open) callsNow.value.openFile(uri)
        }
    }
    // A folder only on Drive is made here, empty, and opened; the notes in it stay on Drive until each is opened.
    var makingFolder by remember(root) { mutableStateOf(false) }
    fun openCloudFolder(e: BrowseEntry) {
        if (makingFolder) return
        makingFolder = true
        scope.launch {
            val uri = withContext(Dispatchers.IO) { editor.newFolder(root, e.parentDocId, e.name) }
            makingFolder = false
            refreshKey++
            if (uri == null) opError = context.getString(R.string.err_create_folder)
            else if ((stack.lastOrNull()?.first ?: rootDocId) == e.parentDocId) openFolder(e.copy(documentUri = uri, cloud = false))
        }
    }
    fun syncPathOf(e: BrowseEntry): String? = com.xnotes.platform.sync.SyncEngine.pathOf(e.documentUri)
    fun takeUp(e: BrowseEntry) {
        renaming = null; opError = null
        held = Held(e, (folderSpots[e.documentUri] ?: fileSpots[e.documentUri])?.coverFrame(layoutNow.value), layoutNow.value.showsCovers, menu = true)
    }
    val host = remember(root) {
        TileHost(
            isSelected = { e -> selection.any { it.documentUri == e.documentUri } },
            selecting = { picking },
            isCut = { e -> clipboard?.let { c -> c.isCut && c.entries.any { it.documentUri == e.documentUri } } == true },
            isPinned = { e -> e.isDir && editor.isPinned(e.documentUri) },
            isNotePinned = { e -> !e.isDir && editor.isNotePinned(e.documentUri) },
            isDropTarget = { e -> dragPos != null && dropTargetUri == e.documentUri },
            isPulsing = { e -> pulseUri == e.documentUri },
            onPulseDone = { e -> if (pulseUri == e.documentUri) pulseUri = null },
            onClick = { e ->
                opError = null
                when {
                    e.cloud -> if (!picking) { if (e.isDir) openCloudFolder(e) else fetchCloud(e, open = true) }
                    picking -> toggleSelect(e)
                    e.isDir -> openFolder(e)
                    prefsNow.value.tapPreviews -> preview(e)
                    else -> callsNow.value.openFile(e.documentUri)
                }
            },
            onLongClick = { e ->
                // While several are being picked a hold picks too; otherwise it brings up the item's menu.
                if (!e.cloud) { if (!picking) takeUp(e) else if (selection.none { it.documentUri == e.documentUri }) selection.add(e) }
            },
            onPlaced = { e, c ->
                // A folder only on Drive takes no drop: nothing moves into it before it is here.
                if (!e.isDir) fileSpots[e.documentUri] = c else if (!e.cloud) folderSpots[e.documentUri] = c
            },
            onGone = { e, c ->
                val spots = if (e.isDir) folderSpots else fileSpots
                // It may stand elsewhere already.
                if (spots[e.documentUri] === c) spots.remove(e.documentUri)
            },
            onMenu = ::takeUp,
            menu = EntryActions(
                rename = { renaming = it },
                copy = { clipboard = ClipItem(listOf(it), false) },
                cut = { clipboard = ClipItem(listOf(it), true) },
                moveTo = { moving = listOf(it) },
                delete = { remove(listOf(it)) },
                color = { e, c -> recolour(e, c) },
                togglePin = { e -> if (editor.isPinned(e.documentUri)) editor.unpinFolder(e.documentUri) else editor.pinFolder(e.documentUri, e.name) },
                toggleNotePin = { e ->
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { editor.setNotePinned(e.documentUri, !editor.isNotePinned(e.documentUri)) }
                        if (!ok) opError = context.getString(R.string.err_pin_note)
                        refreshKey++
                    }
                },
                share = { e, asPdf -> unlocked(listOf(e)) { callsNow.value.shareFile(e.documentUri, asPdf) } },
                saveCopy = { e -> unlocked(listOf(e)) { callsNow.value.saveCopyFile(e.documentUri) } },
                exportPdf = { e -> unlocked(listOf(e)) { if (e.isDir) callsNow.value.exportPdfs(listOf(e), e.name) {} else callsNow.value.exportFilePdf(e.documentUri) } },
                select = { e -> picking = true; if (selection.none { it.documentUri == e.documentUri }) selection.add(e) },
                convert = { e -> unlocked(listOf(e)) { editor.convertDocument(e.documentUri) { refreshKey++ } } },
                preview = { preview(it) },
                // The window for the cover shows the page that stands in for one.
                editCover = { e -> if (editor.veils(e.documentUri)) unlocked(listOf(e)) { covering = e } else covering = e },
                editFolder = { dressing = it },
                lock = { e, on ->
                    if (on) editor.lock.withCode { editor.lock.setLocked(e.documentUri, true) }
                    else unlocked(listOf(e)) { editor.lock.setLocked(e.documentUri, false) }
                },
                download = { e -> fetchCloud(e, open = false) },
                deleteFromDrive = { e -> deletingCloud = e.cloudPath },
                dontSync = { e, on ->
                    syncPathOf(e)?.let { p ->
                        com.xnotes.platform.sync.SyncEngine.ignore(p, e.isDir, on) { ok ->
                            if (!ok) opError = context.getString(R.string.sync_action_failed)
                            refreshKey++
                        }
                    }
                },
                resolve = { e -> resolving = syncPathOf(e) },
            ),
            presence = { e -> held?.leaves(e) ?: 1f },
        )
    }
    val folderNames = timeline?.folderNames
    val clock24 = android.text.format.DateFormat.is24HourFormat(context)
    // Kept while what it describes holds, so a drag (which recomposes this every frame) leaves the tiles be.
    val restLabel = stringResource(R.string.in_folder, rootName ?: stringResource(R.string.folder))
    // Files open in a tab carry a mark; tapping one goes back to its tab.
    val openKeys = remember(editor.tabs.strip.order, editor.tabs.homeEpoch) { editor.tabs.openKeys() }
    val body = remember(view, folderRow, groups, metas, counts, now, clock24, prefs, host, showRecent, recentByUri, folderNames, layout, words, pinned, restLabel, shelves, rootDocId, openKeys, syncConnected) { ExplorerBody(
        editor = editor,
        openKeys = openKeys,
        view = view,
        folders = folderRow,
        groups = groups,
        // Home's shelves, when they're up, take the pinned notes in among their own.
        // Efnotes: no Pinned shelf; favourites lead the grid itself.
        pinned = emptyList(),
        restLabel = restLabel,
        pinnedWhere = { e -> e.parentDocId.takeIf { it != rootDocId }?.removePrefix("$rootDocId/")?.replace("/", " / ") },
        metas = metas,
        counts = counts,
        now = now,
        clock24 = clock24,
        dateStyle = prefs.dateStyle,
        showExtensions = prefs.showExtensions,
        deleteLabel = if (prefs.trashDays == 0) context.getString(R.string.delete) else context.getString(R.string.move_to_trash),
        host = host,
        words = words,
        whereOf = when {
            showRecent -> ({ e -> recentByUri[e.documentUri]?.where })
            layout == ExplorerLayout.TIMELINE && folderNames != null -> ({ e -> folderNames[e.parentDocId] })
            else -> null
        },
        metaOverride = if (showRecent) ({ e -> recentByUri[e.documentUri]?.let { openedLabel(words, it.opened, now) } }) else null,
        syncing = syncConnected,
    ) }
    val pathText = (listOf(rootName ?: stringResource(R.string.folder)) + stack.map { it.second }).joinToString(" / ")
    // The Timeline opens on the month of the newest note, until a month is picked.
    val newestMonth = remember(arranged, view.timelineByCreated) {
        arranged.orEmpty().maxOfOrNull { view.timelineTime(it) }?.takeIf { it > 0 }
            ?.let { YearMonth.from(java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) } ?: YearMonth.now()
    }
    val shownMonth = timelineMonth ?: newestMonth
    // Closed without opening it, a file let in for the preview is shut again.
    fun closePreview() { previewing = null; editor.lock.keepOnly(emptyList()) }
    fun previewActions(e: BrowseEntry) = PreviewActions(
        open = { previewing = null; calls.openFile(e.documentUri) },
        openBeside = calls.openBeside(e.documentUri)?.let { go -> { previewing = null; go() } },
        favourite = { host.menu.toggleNotePin(e) },
        share = { asPdf -> unlocked(listOf(e)) { calls.shareFile(e.documentUri, asPdf) } },
        keep = { asPdf -> unlocked(listOf(e)) { if (asPdf) calls.exportFilePdf(e.documentUri) else calls.saveCopyFile(e.documentUri) } },
        move = { closePreview(); moving = listOf(e) },
    )

    fun paste(clip: ClipItem) {
        opError = null
        scope.launch {
            val allOk = withContext(Dispatchers.IO) {
                val done = if (clip.isCut) editor.moveEntriesInto(root, clip.entries, currentDocId).size
                else editor.copyEntriesInto(root, clip.entries, currentDocId)
                done == clip.entries.size
            }
            refreshKey++
            if (allOk) clipboard = null else opError = context.getString(R.string.err_paste_some)
        }
    }

    // A failed operation shows in the app's snackbar, which stays in view however far the files are scrolled.
    LaunchedEffect(opError) { opError?.let { editor.say(it); opError = null } }
    val empty = when {
        searching && results == null -> EmptyState(stringResource(R.string.searching))
        searching && trimmed.isNotEmpty() && arranged.isNullOrEmpty() -> EmptyState(stringResource(R.string.search_none, trimmed), XnotesIcons.search, stringResource(R.string.search_none_how))
        showRecent && recents == null -> EmptyState(stringResource(R.string.loading))
        showRecent && recents!!.isEmpty() -> EmptyState(stringResource(R.string.recent_empty), XnotesIcons.clock)
        source == null -> EmptyState(stringResource(R.string.loading))
        shelf == LibraryShelf.FAVOURITES && source.isEmpty() -> EmptyState(place = EmptyPlace.FAVOURITES)
        shelf == LibraryShelf.FOLDERS && source.isEmpty() -> EmptyState(place = EmptyPlace.FOLDERS)
        layout == ExplorerLayout.COLUMNS -> null
        pinned.isNotEmpty() -> null
        source.isEmpty() && !searching -> EmptyState(place = if (stack.isEmpty()) EmptyPlace.LIBRARY else EmptyPlace.FOLDER)
        arranged.isNullOrEmpty() -> EmptyState(
            when (sieve) {
                Sieve.ALL -> stringResource(R.string.nothing_to_show)
                Sieve.FAVOURITES -> stringResource(R.string.kind_no_favourites)
                Sieve.PDFS -> stringResource(R.string.no_pdf_notes_here)
                Sieve.NOTES -> stringResource(R.string.kind_no_notes)
                Sieve.CANVASES -> stringResource(R.string.kind_no_canvases)
            },
            XnotesIcons.search,
        )
        else -> null
    }
    val pickable = arranged.orEmpty().filterNot { it.cloud }
    val top = { shelf = null; showRecent = false; stack.clear(); clearUp() }
    val tabs: @Composable (Boolean) -> Unit = { wide ->
        LibraryTabs(if (showRecent) null else when (shelf) { LibraryShelf.FAVOURITES -> LibraryTab.FAVOURITES; LibraryShelf.FOLDERS -> LibraryTab.FOLDERS; null -> LibraryTab.LIBRARY }, wide = wide) { tab ->
            top()
            shelf = when (tab) { LibraryTab.LIBRARY -> null; LibraryTab.FAVOURITES -> LibraryShelf.FAVOURITES; LibraryTab.FOLDERS -> LibraryShelf.FOLDERS }
        }
    }
    val hereColour = remember(currentDocId, listing, editor.treeVersion) {
        val above = if (stack.size < 2) rootDocId else stack[stack.lastIndex - 1].first
        editor.cachedChildren(root, above)?.firstOrNull { it.isDir && editor.browseDocId(it.documentUri) == currentDocId }?.color
    }
    // The files' first row, so it scrolls away with them: where this is, or what the search shows, and what waits to be pasted.
    val chipRow: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            if (searchOpen) {
                Box(Modifier.padding(top = 6.dp)) { PanelSegmented(SIEVES.map { stringResource(it.second) }, SIEVES.indexOfFirst { it.first == sieve }, { sieve = SIEVES[it].first }, height = 36.dp) }
                val found = arranged?.size ?: 0
                if (searching && found > 0) LibraryHeading(pluralStringResource(R.plurals.search_count, found, found), size = 22f) else Spacer(Modifier.height(16.dp))
            } else {
                if (compactScreen && stack.isEmpty() && !showRecent) Box(Modifier.padding(top = 2.dp, bottom = 6.dp)) { tabs(true) }
                when {
                    showRecent -> LibraryHeading(stringResource(R.string.recent)) { if (!recents.isNullOrEmpty()) AccentWord(stringResource(R.string.clear)) { editor.clearRecents() } }
                    shelf == LibraryShelf.FAVOURITES -> LibraryHeading(stringResource(R.string.favourites))
                    shelf == LibraryShelf.FOLDERS -> LibraryHeading(stringResource(R.string.folders))
                    stack.isNotEmpty() -> LibraryHeading(stack.last().second, mark = { Icon(XnotesIcons.folderFilled, null, tint = folderTint(hereColour), modifier = Modifier.size(34.dp)) })
                    else -> EfnotesHeading()
                }
                if (!picking) clipboard?.let { clip ->
                    PasteBar(pluralStringResource(R.plurals.paste_items_here, clip.entries.size, clip.entries.size), onPaste = { paste(clip) }) { clipboard = null }
                }
            }
        }
    }
    // The search's own row is the files' first, so opening it brings the files back to their top.
    val placeNow = rememberUpdatedState(place)
    LaunchedEffect(searchOpen) {
        if (searchOpen) placeNow.value.let { p ->
            when (layoutNow.value) {
                ExplorerLayout.GALLERY -> p.gallery.scrollToItem(0)
                ExplorerLayout.LIST -> p.list.scrollToItem(0)
                else -> Unit
            }
        }
    }

    // What is on the shelf now. A folder just opened keeps the shelf before it up until its own items are read.
    val waiting = placeId.startsWith("folder:") && layout != ExplorerLayout.TIMELINE && listing?.first != currentDocId
    val page = shownPlace[0]?.takeIf { waiting && it.still } ?: ShelfPage(
        placeId, if (placeId.startsWith("folder:")) stack.map { it.first } else null, place, layout, view, body, empty, shelves,
    )
    SideEffect { shownPlace[0] = page }

    val pinchable = layout == ExplorerLayout.GALLERY || layout == ExplorerLayout.TIMELINE
    val filesNow = rememberUpdatedState(arranged.orEmpty())
    val pinnedNow = rememberUpdatedState(pinned)
    val pullState = rememberPullToRefreshState()
    Box(Modifier.fillMaxSize()) {
        Box(
            // The keyboard slides over the files; ending the body at its edge lets the last ones scroll clear of it.
            Modifier.fillMaxSize().imePadding()
                .onPlaced { boxCoords = it }
                // With Google Drive connected, pulling the files down from the top looks for changes there now.
                .pullToRefresh(
                    isRefreshing = pulling,
                    state = pullState,
                    enabled = syncConnected && layout != ExplorerLayout.COLUMNS,
                    onRefresh = {
                        pulling = true
                        com.xnotes.platform.sync.SyncEngine.run(com.xnotes.core.sync.Direction.SYNC)
                    },
                )
                // Pinching the tiles steps their size, a step each time the fingers spread or close far enough.
                .then(if (!pinchable) Modifier else Modifier.pointerInput(layout) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var zoom = 1f
                        do {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            if (e.changes.count { it.pressed } >= 2) {
                                zoom *= e.calculateZoom()
                                e.changes.forEach { if (it.positionChanged()) it.consume() }
                                val step = when { zoom > 1.3f -> 1; zoom < 0.77f -> -1; else -> 0 }
                                if (step != 0) {
                                    val v = viewNow.value
                                    val size = TileSize.entries[(v.tileSize.ordinal + step).coerceIn(0, TileSize.entries.lastIndex)]
                                    if (size != v.tileSize) setViewNow.value(v.copy(tileSize = size))
                                    zoom = 1f
                                }
                            }
                        } while (e.changes.any { it.pressed })
                    }
                })
                // Drag-to-move lives on the container (not the tiles) so the gesture keeps running while
                // the body auto-scrolls and the picked-up tile scrolls out of view. We can't reuse the
                // tiles' clickable for the long-press because a child consuming it (consumeUntilUp) would
                // starve this ancestor, so this is a hand-rolled long-press that hit-tests the file tiles
                // and consumes in the Initial pass (ahead of the tiles) to claim the gesture cleanly.
                .pointerInput(root) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Long-press gate: only a held, near-stationary single finger qualifies. A quick
                        // lift (tap), an early move (scroll) or a second finger (pinch) returns from the
                        // timeout normally so the body keeps those; holding past it throws, which is the signal.
                        // A lift the app only gets to late, busy past the timeout, says itself how long it was held.
                        var lifted: PointerInputChange? = null
                        val longPress = try {
                            withTimeout(viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val up = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                                    if (up != null && up.id == down.id && !up.pressed && !up.isConsumed &&
                                        up.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis &&
                                        (up.position - down.position).getDistance() <= viewConfiguration.touchSlop
                                    ) {
                                        lifted = up
                                        return@withTimeout true
                                    }
                                    val e = awaitPointerEvent()
                                    val c = e.changes.firstOrNull { it.id == down.id }
                                    if (c == null || !c.pressed || c.isConsumed) return@withTimeout false
                                    if (e.changes.any { it.id != down.id && it.pressed }) return@withTimeout false
                                    if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeout false
                                }
                                @Suppress("UNREACHABLE_CODE") false
                            }
                        } catch (_: PointerEventTimeoutCancellationException) {
                            true
                        }
                        if (!longPress) return@awaitEachGesture
                        // A scroll begun while the app was busy must not pick a file up.
                        if (lifted == null && !liesStill(down) { lifted = it }) return@awaitEachGesture
                        // Long-press fired. Find the file tile under the finger; folders answer for themselves.
                        val winDown = boxCoords?.localToWindow(down.position) ?: return@awaitEachGesture
                        fun under(spots: Map<String, LayoutCoordinates>) = spots.entries.firstOrNull { it.value.isAttached && it.value.boundsInWindow().contains(winDown) }
                        val spot = under(fileSpots)
                        if (spot == null) {
                            // A folder's own hold misses a lift the app got to late, and would take it for a tap.
                            val late = lifted ?: return@awaitEachGesture
                            val folder = under(folderSpots)?.let { s -> (filesNow.value + pinnedNow.value).firstOrNull { it.isDir && it.documentUri == s.key } } ?: return@awaitEachGesture
                            late.consume()
                            if (held?.up != true) host.onLongClick(folder)
                            return@awaitEachGesture
                        }
                        val hit = (filesNow.value + pinnedNow.value + timeline?.files.orEmpty()).firstOrNull { it.documentUri == spot.key }?.takeIf { !it.cloud }
                        lifted?.consume()
                        if (hit == null || held?.up == true) {
                            if (lifted == null) do {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                e.changes.forEach { it.consume() }
                            } while (e.changes.any { it.id == down.id && it.pressed })
                            return@awaitEachGesture
                        }
                        // It comes off the shelf: with its menu, or, while several are being picked, as one of them.
                        renaming = null; opError = null
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val among = picking
                        if (among && selection.none { it.documentUri == hit.documentUri }) selection.add(hit)
                        val taken = if (among) selection.toList() else listOf(hit)
                        val h = Held(hit, spot.value.coverFrame(layoutNow.value), layoutNow.value.showsCovers, menu = !among, grab = winDown)
                        held = h
                        // Dragging moves files only.
                        val movable = taken.none { it.isDir }
                        val slack = viewConfiguration.touchSlop * 1.5f
                        var pos = winDown
                        var away = false
                        // Every event is taken in the Initial pass, ahead of the tile, so its click can't follow the hold.
                        while (lifted == null) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val c = e.changes.firstOrNull { it.id == down.id } ?: break
                            // Read the delta before consuming: positionChange() reports zero once consumed.
                            val delta = c.positionChange()
                            c.consume()
                            if (!c.pressed) break
                            pos += delta
                            if (!away) {
                                if (!movable || (pos - winDown).getDistance() < slack) continue
                                away = true
                                dragItems = taken
                                h.carried = taken
                            }
                            dragPos = pos
                            h.shift = pos - winDown
                            updateDropTarget(pos)
                        }
                        if (!away) {
                            if (among) held = null
                            return@awaitEachGesture
                        }
                        // Let go: into the folder under the finger, which gives a beat as they land, or back to their places.
                        val target = dropTargetUri
                        val into = target?.let { folderSpots[it] }?.takeIf { it.isAttached }?.coverFrame(layoutNow.value)
                        dragPos = null; dropTargetUri = null; dragItems = emptyList()
                        scope.launch {
                            if (target != null && into != null) {
                                val targetDocId = editor.browseDocId(target)
                                h.drop(into)
                                pulseUri = target
                                moveInto(taken.filter { it.documentUri != target }, targetDocId)
                            } else {
                                h.fallBack()
                            }
                            if (held === h) held = null
                        }
                    }
                }
                .then(
                    // While picking, a tap beside the tiles ends it.
                    if (picking) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { donePicking() } else Modifier,
                ),
        ) {
            val shelfBlock: (@Composable () -> Unit)? = if (!shelves) null else ({
                HomeShelves(
                    body, recents.orEmpty(), emptyList(), layout == ExplorerLayout.GALLERY,
                    editor.sidebarPins, rootName ?: stringResource(R.string.folder),
                    counts = countsLabel(words, arranged.orEmpty().count { it.isDir }, arranged.orEmpty().count { !it.isDir }),
                    onSeeAll = { showRecent = true; shelf = null; donePicking() },
                    onOpenRecent = { host.onClick(it) },
                    onOpenPin = { openChain(it.uri) },
                )
            })
            val gridTop: (LazyGridScope.() -> Unit)? = shelfBlock?.let { c -> { item(key = "shelves", span = { GridItemSpan(maxLineSpan) }, contentType = "shelves") { c() } } }
            Turning(page, page.id, ::shelfTurn, Modifier.fillMaxSize()) { page -> when {
                page.empty != null && !page.shelves -> Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(EXPLORER_HEADER))
                    chipRow()
                    if (page.empty.place == null) EmptyPane(page.empty.text, page.empty.icon, page.empty.more) else EmptyLibrary(
                        page.empty.place,
                        Starts(
                            quick = { onCreateMode(CreateMode.QUICK) }, planner = { onCreateMode(CreateMode.PLANNER) }, diary = { onCreateMode(CreateMode.DIARY) },
                            note = { onCreateMode(CreateMode.FILE) }, importPdf = calls.importPdf, folder = { onCreateMode(CreateMode.FOLDER) },
                        ),
                    )
                }
                page.layout == ExplorerLayout.GALLERY -> GalleryBody(page.body, page.place.gallery, galleryColumns(paneWidth, page.view.tileSize), chipRow, gridTop, Modifier.fillMaxSize())
                page.layout == ExplorerLayout.LIST -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    ListBody(
                        page.body, page.place.list, wide = maxWidth >= LIST_WIDE,
                        onSort = if (showRecent) null else ({ k -> setView(if (view.sortKey == k) view.copy(descending = !view.descending) else view.copy(sortKey = k, descending = k != ExplorerSortKey.NAME)) }),
                        chips = chipRow,
                        top = shelfBlock?.let { c -> { item(key = "shelves", contentType = "shelves") { c() } } }, modifier = Modifier.fillMaxSize(),
                    )
                }
                layout == ExplorerLayout.TIMELINE -> TimelineBody(body, arranged.orEmpty().filterNot { it.isDir }, shownMonth, { timelineMonth = it }, timelineState, chipRow, Modifier.fillMaxSize())
                // Each column scrolls on its own, so here the chip row stays put under the header.
                else -> Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(EXPLORER_HEADER))
                    chipRow()
                    ColumnsBody(
                        body, root,
                        levels = listOf(rootDocId to (rootName ?: stringResource(R.string.folder))) + stack,
                        refreshKey = refreshKey,
                        arrange = columnsArrange,
                        picked = columnsPick,
                        onOpenFolder = { level, e ->
                            if (picking) { toggleSelect(e); return@ColumnsBody }
                            while (stack.size > level) stack.removeAt(stack.lastIndex)
                            stack.add(editor.browseDocId(e.documentUri) to e.name)
                            columnsPick = null
                        },
                        onPickFile = { level, e ->
                            if (picking) { toggleSelect(e); return@ColumnsBody }
                            while (stack.size > level) stack.removeAt(stack.lastIndex)
                            columnsPick = e
                        },
                        preview = { e -> FilePreview(body, e, previewActions(e), Modifier.fillMaxSize()) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } }
            if (syncConnected) {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = pulling,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = EXPLORER_HEADER),
                    containerColor = palette.surface.toComposeColor(),
                    color = palette.accent.toComposeColor(),
                )
            }
        }
        // The top row floats over the files. While items are picked, and while searching, it gives its place to those.
        when {
            picking -> {
                // Registered with the picks, after the search field's, so Back ends them first.
                BackHandler { donePicking() }
                val all = pickable.isNotEmpty() && selection.size >= pickable.size
                SelectionHeader(selection.size, all, onDone = { donePicking() }, onSelectAll = { selection.clear(); if (!all) selection.addAll(pickable) })
            }
            searchOpen -> Row(Modifier.fillMaxWidth().height(EXPLORER_HEADER), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundPlate(XnotesIcons.sidebar, stringResource(R.string.show_sidebar), onClick = onShowSidebar)
                LibrarySearch(query, { query = it }, { searchOpen = false; query = "" }, Modifier.weight(1f))
            }
            else -> LibraryBar(
                start = {
                    when {
                        showRecent -> RoundPlate(XnotesIcons.chevronLeft, stringResource(R.string.back)) { showRecent = false; donePicking() }
                        stack.isNotEmpty() -> RoundPlate(XnotesIcons.chevronLeft, stringResource(R.string.back)) { stack.removeAt(stack.lastIndex); clearUp() }
                        else -> RoundPlate(XnotesIcons.sidebar, stringResource(R.string.show_sidebar), onClick = onShowSidebar)
                    }
                },
                end = {
                    var optionsOpen by remember { mutableStateOf(false) }
                    FloatPill {
                        PillIcon(XnotesIcons.search, stringResource(R.string.search_notes)) { searchOpen = true }
                        Box {
                            PillIcon(XnotesIcons.moreH, stringResource(R.string.view_options)) { optionsOpen = true }
                            ViewMenu(
                                optionsOpen,
                                view = view.copy(layout = layout),
                                layouts = menuLayouts,
                                everyFolder = !prefs.perFolderViews,
                                // Results shown in the grid for now leave the folder's own layout alone unless another is picked.
                                onChange = { v -> setView(if (v.layout == layout) v.copy(layout = view.layout) else v); if (v.layout != layout) columnsPick = null },
                                onEveryFolder = { every -> editor.applyHomePreferences(editor.preferences.copy(perFolderViews = !every)) },
                                onDismiss = { optionsOpen = false },
                                folder = LibraryFolder(
                                    rootName ?: stringResource(R.string.folder),
                                    path = rootName?.let { folderPath(rootDocId, it) },
                                    onChange = { if (syncConnected) confirmFolder = { calls.pickRoot() } else calls.pickRoot() },
                                    onForget = { if (syncConnected) confirmFolder = { editor.clearBrowseRoot() } else editor.clearBrowseRoot() },
                                ),
                                onPick = { picking = true },
                                below = includeSubfolders.takeIf { layout == ExplorerLayout.TIMELINE },
                                onBelow = { includeSubfolders = it },
                                wideRows = paneWidth >= LIST_WIDE,
                            )
                        }
                    }
                    CreateButton(onCreateMode, calls.importPdf)
                },
            ) { if (!compactScreen) tabs(false) }
        }
        if (picking) {
            val files = selection.filterNot { it.isDir }
            val allFiles = files.isNotEmpty() && files.size == selection.size
            val any = selection.isNotEmpty()
            val brief = screenWidthDp < 520
            SelectionDock(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                delete = { DockAction(XnotesIcons.trash, stringResource(R.string.delete), brief, any, danger = true) { remove(selection.toList()) } },
            ) {
                DockAction(XnotesIcons.moveToFolder, stringResource(R.string.move), brief, any) { moving = selection.toList() }
                var sharing by remember { mutableStateOf(false) }
                Box {
                    // One file can go as a PDF or stay on the device; several only go out as they are.
                    DockAction(XnotesIcons.share, stringResource(R.string.share), brief, allFiles) {
                        if (files.size == 1) sharing = true else {
                            val picked = files.toList()
                            unlocked(picked) { donePicking(); calls.shareFiles(picked.map { it.documentUri }) }
                        }
                    }
                    files.singleOrNull()?.let { f ->
                        ShareMenu(
                            sharing, { sharing = false }, entryKind(f),
                            send = { asPdf -> unlocked(listOf(f)) { donePicking(); calls.shareFile(f.documentUri, asPdf) } },
                        ) { asPdf -> unlocked(listOf(f)) { donePicking(); if (asPdf) calls.exportFilePdf(f.documentUri) else calls.saveCopyFile(f.documentUri) } }
                    }
                }
                DockAction(XnotesIcons.pdfFile, stringResource(R.string.export_pdf_action), brief, any) {
                    val picked = selection.toList()
                    val one = picked.singleOrNull()
                    // One file is saved as it is called; more, or a folder, zip under its name or that of the folder they were picked in.
                    unlocked(picked) {
                        if (one != null && !one.isDir) { donePicking(); calls.exportFilePdf(one.documentUri) }
                        else calls.exportPdfs(picked, one?.name ?: stack.lastOrNull()?.second ?: rootName ?: context.getString(R.string.folder)) { donePicking() }
                    }
                }
                var moreOpen by remember { mutableStateOf(false) }
                Box {
                    DockAction(XnotesIcons.moreH, stringResource(R.string.more), brief, any) { moreOpen = true }
                    TileMenu(moreOpen, { moreOpen = false }, 240.dp) {
                        val pair = files.map { it.documentUri }.distinct().takeIf { it.size == 2 && allFiles }
                        // Notes and PDFs merge: a canvas has no pages, a folder no one order.
                        val notes = files.filter { entryKind(it) != EntryKind.CANVAS }
                        fun act(what: () -> Unit): () -> Unit = { moreOpen = false; what() }
                        Column {
                            CardRow(stringResource(R.string.open_beside), XnotesIcons.split, enabled = pair != null, onClick = act { pair?.let { (a, b) -> donePicking(); calls.openSplit(a, b) } })
                            CardRow(stringResource(R.string.merge), XnotesIcons.layers, enabled = notes.size >= 2 && notes.size == selection.size, onClick = act { notes.toList().let { all -> unlocked(all) { merging = all } } })
                        }
                        Column {
                            CardRow(stringResource(R.string.copy), XnotesIcons.copy, onClick = act { clipboard = ClipItem(selection.toList(), false); donePicking() })
                            CardRow(stringResource(R.string.cut), XnotesIcons.cut, onClick = act { clipboard = ClipItem(selection.toList(), true); donePicking() })
                        }
                    }
                }
            }
        }
        held?.let { h -> HoldLayer(body, h, over = dropTargetUri != null, onDismiss = { h.up = false }, onGone = { if (held === h) held = null }) }
    }

    // A multi-file pick gets no name prompt: it imports straight into the folder on screen, one file
    // at a time, taking each note's name from its source. This runs here because the explorer is
    // where the target folder is known. Cancelling keeps whatever already landed.
    val pendingImports = editor.pendingImports
    if (pendingImports.isNotEmpty() && !editor.importing) {
        // Asked once for all of them: each stays a PDF, or each becomes a note.
        fun land(asPdf: Boolean) {
            scope.launch {
                val n = editor.commitImportsAsync(root, currentDocId, asPdf)
                refreshKey++
                if (n > 0) editor.message = context.resources.getQuantityString(R.plurals.imported_pdfs, n, n)
            }
        }
        // The Preferences answer stands in for the question when one is set.
        if (prefs.importPdfAs != "ask") {
            LaunchedEffect(pendingImports) { land(asPdf = prefs.importPdfAs == "pdf") }
        } else {
            SheetDialog(
                title = pluralStringResource(R.plurals.import_pdfs_title, pendingImports.size, pendingImports.size),
                onDismiss = { editor.requestImports(emptyList()) },
                foot = {
                    DialogButtons {
                        DialogButton(stringResource(R.string.keep_as_pdf), ButtonKind.CHOICE) { land(asPdf = true) }
                        DialogButton(stringResource(R.string.make_a_note), ButtonKind.CHOICE) { land(asPdf = false) }
                    }
                    SheetButton(stringResource(R.string.cancel), Modifier.fillMaxWidth()) { editor.requestImports(emptyList()) }
                },
            )
        }
    }

    val pendingImport = editor.pendingImport
    // Clear any stale error when a fresh name dialog opens for a new operation.
    LaunchedEffect(createMode, pendingImport) { fieldError = null }
    if (createMode == CreateMode.QUICK) {
        LaunchedEffect(Unit) {
            val p = editor.preferences
            val mm = when {
                p.defaultPageSize == com.xnotes.core.model.PageSize.CUSTOM -> p.customPageWidthMm to p.customPageHeightMm
                p.defaultPageOrientation == com.xnotes.core.model.Orientation.PORTRAIT -> p.defaultPageSize.shortMm to p.defaultPageSize.longMm
                else -> p.defaultPageSize.longMm to p.defaultPageSize.shortMm
            }
            val name = context.getString(R.string.quick_note) + " " + java.text.SimpleDateFormat("d MMM HH.mm", java.util.Locale.getDefault()).format(java.util.Date())
            val uri = withContext(Dispatchers.IO) {
                editor.createNoteFile(root, currentDocId, name, Editor.NewNoteSetup(mm.first, mm.second, editor.newNoteStyle, null))
            }
            onCreateMode(CreateMode.NONE)
            if (uri != null) {
                refreshKey++
                callsNow.value.openFile(uri)
            } else {
                editor.message = context.getString(R.string.err_create_note)
            }
        }
    }
    // A ready-made planner or journal: the options, then its pages are drawn into a PDF and imported.
    if (createMode == CreateMode.PLANNER || createMode == CreateMode.DIARY) {
        val kind = if (createMode == CreateMode.PLANNER) com.xnotes.planner.PlannerPdf.Kind.PLANNER else com.xnotes.planner.PlannerPdf.Kind.DIARY
        var progress by remember { mutableStateOf<Float?>(null) }
        PlannerDialog(
            kind = kind,
            busy = progress,
            onDismiss = { onCreateMode(CreateMode.NONE) },
            onCreate = { spec ->
                progress = 0f
                scope.launch {
                    val fallback = context.getString(if (kind == com.xnotes.planner.PlannerPdf.Kind.PLANNER) R.string.planner_new else R.string.diary_new) + " " + spec.year
                    val name = spec.name.trim().ifEmpty { fallback }
                    val uri = withContext(Dispatchers.IO) {
                        val f = editor.plannerScratch()
                        try {
                            val res = com.xnotes.planner.PlannerPdf.generate(spec.copy(name = name), f) { p -> progress = p * 0.8f }
                            progress = 0.85f
                            try {
                                editor.createPlannerNote(root, currentDocId, name, res.file, res.bookmarks, spec.coverPage)
                                    ?: editor.createPlannerNote(root, currentDocId, name, res.plain, res.bookmarks, spec.coverPage)
                            } finally {
                                res.plain.delete()
                            }
                        } catch (t: Throwable) {
                            android.util.Log.w("Efnotes", "planner", t)
                            null
                        } finally {
                            f.delete()
                        }
                    }
                    progress = null
                    onCreateMode(CreateMode.NONE)
                    if (uri != null) {
                        refreshKey++
                        callsNow.value.openFile(uri)
                    } else {
                        editor.message = context.getString(R.string.err_create_note)
                    }
                }
            },
        )
    }
    // A new note gets the New note window; it opens once it is made.
    if (createMode == CreateMode.FILE && pendingImport == null && !editor.importing) {
        var busy by remember { mutableStateOf(false) }
        NewNoteScreen(
            editor = editor,
            initialName = remember { nextUntitled(editor, editor.cachedChildren(root, currentDocId)) },
            error = fieldError,
            busy = busy,
            onImportTemplate = { callsNow.value.importTemplate() },
            onTemplateFromImage = { callsNow.value.templateFromImage(it) },
            onCreate = { n, setup ->
                busy = true
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { editor.createNoteFile(root, currentDocId, n, setup) }
                    busy = false
                    if (uri != null) {
                        fieldError = null
                        onCreateMode(CreateMode.NONE)
                        refreshKey++
                        callsNow.value.openFile(uri)
                    } else {
                        fieldError = context.getString(R.string.err_create_note)
                    }
                }
            },
            onClose = { fieldError = null; onCreateMode(CreateMode.NONE) },
        )
    }
    // Name entry for a new canvas, new folder, or a pending PDF import. Hidden while an import is
    // actually being written, so only the "Importing…" dialog shows.
    if (createMode == CreateMode.FOLDER && pendingImport == null && !editor.importing) NewFolderDialog(
        error = fieldError,
        onConfirm = { name, color ->
            scope.launch {
                val uri = withContext(Dispatchers.IO) { editor.makeFolder(root, currentDocId, name, color) }
                if (uri != null) { onCreateMode(CreateMode.NONE); refreshKey++ } else fieldError = context.getString(R.string.err_create_folder)
            }
        },
        onDismiss = { fieldError = null; onCreateMode(CreateMode.NONE) },
    )
    if ((createMode == CreateMode.CANVAS || pendingImport != null) && !editor.importing) {
        // A PDF coming in is asked whether it stays a PDF unless Preferences already says; text only ever becomes a note.
        val pdfIn = pendingImport != null && !pendingImport.markdown
        val keepPdf = pdfIn && prefs.importPdfAs == "pdf"
        val default = when {
            pendingImport != null -> pendingImport.defaultName // import names default to the source file
            else -> nextUntitled(editor, editor.cachedChildren(root, currentDocId))
        }
        NameDialog(
            title = stringResource(if (pendingImport != null) R.string.import_title else R.string.new_canvas),
            initial = default,
            confirmLabel = when {
                pendingImport == null -> stringResource(R.string.create)
                pendingImport.markdown -> stringResource(R.string.save)
                keepPdf -> stringResource(R.string.keep_as_pdf)
                else -> stringResource(R.string.make_a_note)
            },
            secondLabel = if (pdfIn && prefs.importPdfAs == "ask") stringResource(R.string.keep_as_pdf) else null,
            onSecond = { n ->
                scope.launch {
                    val uri = editor.commitImportAsync(root, currentDocId, n, asPdf = true)
                    when {
                        uri != null -> refreshKey++
                        editor.pendingImport != null -> fieldError = context.getString(
                            if (editor.lastImportError == PdfOpenError.PASSWORD) R.string.err_pdf_password else R.string.err_save_that_note,
                        )
                    }
                }
            },
            allowEmpty = true, // a blank name becomes "untitled_N"
            error = fieldError,
            onConfirm = { n ->
                when {
                    pendingImport != null -> scope.launch {
                        // Land the import in the current folder; it opens only when the user taps it.
                        // commitImportAsync drives the "Importing…" dialog and runs the copy off-thread.
                        val uri = editor.commitImportAsync(root, currentDocId, n, asPdf = keepPdf)
                        when {
                            uri != null -> refreshKey++
                            editor.pendingImport != null -> fieldError = context.getString( // genuine failure; keep the prompt
                                if (editor.lastImportError == PdfOpenError.PASSWORD) R.string.err_pdf_password else R.string.err_save_that_note,
                            )
                            // else: cancelled — the prompt already dismissed (pendingImport cleared)
                        }
                    }
                    else -> scope.launch {
                        val uri = withContext(Dispatchers.IO) { editor.createBlankCanvasFile(root, currentDocId, n) }
                        if (uri != null) { onCreateMode(CreateMode.NONE); refreshKey++ } else fieldError = context.getString(R.string.err_create_canvas)
                    }
                }
            },
            onDismiss = { fieldError = null; if (pendingImport != null) editor.cancelImport() else onCreateMode(CreateMode.NONE) },
        )
    }

    deletingCloud?.let { p -> DeleteFromDriveDialog(editor, p) { deletingCloud = null } }
    resolving?.let { p -> SyncQuestionSheet(editor, p) { resolving = null } }
    confirmFolder?.let { go ->
        SheetDialog(
            title = stringResource(R.string.sync_change_folder_title),
            onDismiss = { confirmFolder = null },
            text = stringResource(R.string.sync_change_folder_body),
            foot = {
                ConfirmButtons(stringResource(R.string.sync_continue), { confirmFolder = null }) {
                    confirmFolder = null
                    go()
                }
            },
        )
    }

    renaming?.let { entry ->
        RenameDialog(
            entry,
            onConfirm = { raw ->
                val kind = DocumentKind.ofName(entry.name)
                val newName = if (entry.isDir || kind == null) raw else DocumentKind.withSuffix(DocumentKind.stripSuffix(raw), kind)
                // Renames touch the open-note binding (Compose state) so run on the main thread.
                val ok = editor.renameDocument(entry.documentUri, newName)
                renaming = null
                if (ok) {
                    // Carry the colour code to the new name (sidecar is keyed by name), then re-list.
                    if (!entry.look.plain) {
                        scope.launch {
                            withContext(Dispatchers.IO) { editor.moveItemLook(root, entry.parentDocId, entry.name, newName) }
                            refreshKey++
                        }
                    } else {
                        refreshKey++
                    }
                }
            },
            onDismiss = { renaming = null },
        )
    }

    moving?.let { items ->
        val movingFolders = remember(items) { items.filter { it.isDir }.map { editor.browseDocId(it.documentUri) } }
        FolderPickerDialog(
            editor, root, rootName ?: stringResource(R.string.folder),
            title = stringResource(R.string.move_to_folder),
            confirmLabel = stringResource(R.string.move),
            start = stack.toList(),
            blocked = { id -> movingFolders.any { com.xnotes.core.util.DocKeys.within(id, it) } },
            stays = { id -> items.all { it.parentDocId == id } },
            onPick = { target ->
                moving = null
                moveInto(items, target)
            },
            onDismiss = { moving = null },
        )
    }

    previewing?.let { e -> FilePreviewDialog(body, e, pathText.takeIf { !flat }, previewActions(e), ::closePreview) }

    covering?.let { e ->
        val front by produceState<NoteFront?>(null, e.documentUri) {
            value = editor.storedFront(e.documentUri, e.name)
            if (value == null) {
                editor.message = context.getString(R.string.err_change_cover)
                covering = null
            }
        }
        CoverScreen(
            editor = editor,
            name = entryLabel(e),
            picture = remember(e.documentUri) { editor.cachedPageThumb(e.documentUri, e.name, e.modified) ?: editor.lastCover(e.documentUri) },
            front = front,
            onPhoto = { callsNow.value.templateFromImage(com.xnotes.core.template.TemplateKind.COVER) },
            onDone = { change -> editor.changeStoredCover(e.documentUri, e.name, change) },
            onClose = { covering = null },
        )
    }

    dressing?.let { e ->
        FolderScreen(
            editor, e, body.counts[e.documentUri],
            onDone = { name, look ->
                // As with a rename from the menu: the open note's binding is Compose state, so it runs here.
                val renamed = name == e.name || editor.renameDocument(e.documentUri, name)
                if (renamed) {
                    withContext(Dispatchers.IO) { editor.setItemLooks(root, e.parentDocId, mapOf(e.name to null, name to look)) }
                    refreshKey++
                }
                renamed
            },
            onClose = { dressing = null },
        )
    }

    pendingDelete?.let { targets ->
        SheetDialog(
            title = stringResource(R.string.delete_confirm_title),
            onDismiss = { pendingDelete = null },
            text = if (targets.size == 1) stringResource(R.string.delete_one_confirm, entryLabel(targets.first()))
            else pluralStringResource(R.plurals.delete_items_confirm, targets.size, targets.size),
            foot = {
                ConfirmButtons(stringResource(R.string.delete), { pendingDelete = null }, ButtonKind.DESTROY) {
                    val items = targets.toList()
                    pendingDelete = null; donePicking(); opError = null
                    scope.launch {
                        val allOk = withContext(Dispatchers.IO) {
                            var ok = true
                            items.forEach { e ->
                                if (editor.deleteDocument(e.documentUri)) {
                                    // Drop its colour entry from the parent sidecar (a deleted folder's
                                    // own sidecar goes with it).
                                    if (!e.look.plain) editor.setItemLooks(root, e.parentDocId, mapOf(e.name to null))
                                } else {
                                    ok = false
                                }
                            }
                            ok
                        }
                        refreshKey++
                        if (!allOk) opError = context.getString(R.string.err_delete_some)
                    }
                }
            },
        )
    }
}

/** The search's sieves, in the order they stand under it. */
private val SIEVES = listOf(
    Sieve.ALL to R.string.sieve_all, Sieve.NOTES to R.string.sieve_notes, Sieve.PDFS to R.string.sieve_pdfs,
    Sieve.CANVASES to R.string.sieve_canvases, Sieve.FAVOURITES to R.string.favourite,
)

/** What was cut or copied, waiting to be put down here, and the way to let it go. */
@Composable
private fun PasteBar(label: String, onPaste: () -> Unit, onClear: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(start = LIBRARY_IN, bottom = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Capsule(label, icon = XnotesIcons.paste, kind = CapsuleKind.AHEAD, height = 40.dp, onClick = onPaste)
        PillIcon(XnotesIcons.close, stringResource(R.string.clear_clipboard), LocalPalette.current.textDim.toComposeColor(), onClick = onClear)
    }

internal fun entryLabel(entry: BrowseEntry): String =
    if (entry.isDir) entry.name else com.xnotes.core.util.DocumentKind.stripSuffix(entry.name)

/** Where the cover of the tile standing here is in the window: the tile's top where covers stand, all of it where it is a row. */
private fun LayoutCoordinates.coverFrame(layout: ExplorerLayout): androidx.compose.ui.geometry.Rect? {
    if (!isAttached) return null
    val at = positionInWindow()
    val h = if (layout.showsCovers) size.width / BOOK_RATIO else size.height.toFloat()
    return androidx.compose.ui.geometry.Rect(at.x, at.y, at.x + size.width, at.y + h)
}

// --- shared bits ---

private const val PRESS_FILL_MS = 120L

/** How often, at most, what is read of the files behind the shelf is told to it. */
private const val META_TELLS_MS = 700L

/** A place in the library while it is shown: how far each layout of it is scrolled. */
private class ShelfPlace(val gallery: LazyGridState = LazyGridState(), val list: LazyListState = LazyListState())

/**
 * A place of the library as it was last drawn, for it to stay up until the next one is read. [chain] is the folders
 * down to it, null where it is none.
 */
private class ShelfPage(
    val id: String, val chain: List<String>?, val place: ShelfPlace, val layout: ExplorerLayout, val view: ExplorerView,
    val body: ExplorerBody, val empty: EmptyState?, val shelves: Boolean,
) {
    /** Whether it can be drawn again from this alone. */
    val still: Boolean get() = layout != ExplorerLayout.TIMELINE && layout != ExplorerLayout.COLUMNS
}

/** The turn from one place of the library to another, a tab or a folder. Shown anew, the same place does not turn. */
private fun shelfTurn(from: ShelfPage, to: ShelfPage): Turn {
    fun tab(p: ShelfPage) = when { p.chain != null || p.id == "columns" -> 0; p.id.endsWith(LibraryShelf.FAVOURITES.name) -> 1; p.id.endsWith(LibraryShelf.FOLDERS.name) -> 2; else -> 3 }
    return if (tab(from) == tab(to) && (from.chain?.size ?: 0) == (to.chain?.size ?: 0)) Turn.NONE else Turn.OVER
}

/** What an empty explorer body says under its [icon], with [more] of it, or the [place] that says it in its own way. */
private class EmptyState(val text: String = "", val icon: ImageVector? = null, val more: String? = null, val place: EmptyPlace? = null)

