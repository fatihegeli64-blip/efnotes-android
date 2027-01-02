package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.canvas.Fit
import com.xnotes.canvas.PdfColorFilter
import com.xnotes.canvas.ViewOverrides
import com.xnotes.canvas.ViewSettings
import com.xnotes.canvas.ViewingMode
import com.xnotes.core.model.FrontPage
import com.xnotes.core.model.Orientation
import com.xnotes.core.model.PageEdge
import com.xnotes.core.model.PageMargins
import com.xnotes.core.model.PageSize
import com.xnotes.core.model.PageSizeChoice
import com.xnotes.core.model.PageStyle
import com.xnotes.core.model.PageTemplates
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TemplateMemory
import com.xnotes.core.model.TemplateSettings
import com.xnotes.core.template.Template
import com.xnotes.platform.FrontMaker
import com.xnotes.settings.Preferences
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.accentWash
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The note bar's gear and the panel it opens. The front page shows how the note stands, its paper, its
 * margins and how its pages lie, each a card that opens a page of its own beside the one that adds a page,
 * and under them the page, the zoom and the switches reached for while writing.
 */

private enum class NotePage { HOME, ADD, PAPERS, STYLES, PATTERNS, MARGINS, VIEW, CUSTOMIZE, FILTERS, MAKE }

/**
 * The gear and its panel; [onOpenChange] hears it open and shut, as the reading islands must to stay up meanwhile.
 * [onInsertPicturePages] and [onInsertPdf] pick what comes in after a page.
 */
@Composable
internal fun NoteSettingsButton(
    editor: Editor,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onImportTemplate: () -> Unit,
    labelled: Boolean = false,
    onInsertPicturePages: (after: Int) -> Unit = {},
    onInsertPdf: (after: Int) -> Unit = {},
    onOpenChange: (Boolean) -> Unit = {},
) {
    var open by remember { mutableStateOf(false) }
    // Margins stay open while the pages are turned, so several can be set in one go.
    var pinned by remember { mutableStateOf(false) }
    fun show(v: Boolean) {
        open = v
        if (!v) pinned = false
    }
    PrewarmTemplateThumbs(editor, open)
    val context = androidx.compose.ui.platform.LocalContext.current
    // Read a while after the note is up, so opening one and the gear stay as quick as they were.
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(PICTURES_DELAY_MS)
        readPagePictures(context)
    }
    DisposableEffect(open) {
        onOpenChange(open)
        onDispose { if (open) onOpenChange(false) }
    }
    // Efnotes: the first page's window, with what the note has read before it comes.
    val scope = rememberCoroutineScope()
    var fronting by remember { mutableStateOf<FirstPage?>(null) }
    SettingsButton(stringResource(R.string.note_settings), open, { show(it) }, pinned, labelled) {
        NotePanel(
            editor, fullscreen, onToggleFullscreen, onImportTemplate, onInsertPicturePages, onInsertPdf, onPage = { pinned = it == NotePage.MARGINS },
            onFirstPage = { show(false); scope.launch { fronting = FirstPage(editor.openFirstPage(), editor.frontMm, editor.firstPageWritten) } },
        ) { show(false) }
    }
    fronting?.let { first ->
        val failed = stringResource(R.string.err_first_page)
        FrontScreen(editor, editor.title, first.pageMm, first.now, first.written, onDone = { front ->
            val dress = front?.let { withContext(Dispatchers.Default) { runCatching { FrontMaker.make(context.applicationContext, it, first.pageMm) }.getOrNull() } }
            if (front != null && dress == null) editor.message = failed else editor.changeFirstPage(dress)
            front == null || dress != null
        }) { fronting = null }
    }
}

/** What the open note's first page is as its window opens. */
private class FirstPage(val now: FrontPage?, val pageMm: Pair<Double, Double>, val written: Boolean)

@Composable
private fun NotePanel(
    editor: Editor,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onImportTemplate: () -> Unit,
    onInsertPicturePages: (after: Int) -> Unit,
    onInsertPdf: (after: Int) -> Unit,
    onPage: (NotePage) -> Unit,
    onFirstPage: () -> Unit,
    close: () -> Unit,
) {
    var page by remember { mutableStateOf(NotePage.HOME) }
    LaunchedEffect(page) { onPage(page) }
    // Each trip in from the front page reads the page as it is now, since the panel can turn pages.
    var visit by remember { mutableIntStateOf(0) }
    val styles = remember(visit) { StylesState(editor) }
    val margins = remember(visit) { MarginsState(editor) }
    val view = remember(visit, editor.viewDefaultsDark) { ViewState(editor) }
    fun go(to: NotePage) {
        if (page == NotePage.HOME) visit++
        page = to
    }
    PanelPages(page, { when (it) { NotePage.HOME -> 0; NotePage.PAPERS, NotePage.PATTERNS, NotePage.CUSTOMIZE, NotePage.FILTERS -> 2; else -> 1 } }) { p ->
        when (p) {
            NotePage.HOME -> HomePage(editor, fullscreen, onToggleFullscreen, { go(it) }, onFirstPage, close)
            // The panel shuts, so the new page is in view.
            NotePage.ADD -> {
                PanelTitle(stringResource(R.string.add_page), onBack = { page = NotePage.HOME })
                AddPageCards(
                    editor, GRID_THUMB_W, onPick = { close(); editor.addPage(it) }, onAll = { page = NotePage.PAPERS },
                    onPictures = { close(); onInsertPicturePages(editor.state.pageToFollow()) }, onPdf = { close(); onInsertPdf(editor.state.pageToFollow()) },
                )
            }
            NotePage.PAPERS -> {
                PanelTitle(stringResource(R.string.all_templates), onBack = { page = NotePage.ADD })
                AllPapersCard(editor, GRID_THUMB_W, 4, onPick = { close(); editor.addPage(it) })
            }
            NotePage.STYLES -> StylesPage(editor, styles, onImportTemplate, onBack = { page = NotePage.HOME }, onAll = { page = NotePage.PATTERNS }, onCustomize = { page = NotePage.CUSTOMIZE })
            NotePage.PATTERNS -> {
                PanelTitle(stringResource(R.string.paper_all_patterns), onBack = { page = NotePage.STYLES })
                Patterns(editor, styles, all = true, onImportTemplate)
            }
            NotePage.CUSTOMIZE -> CustomizePage(editor, styles) { page = NotePage.STYLES }
            NotePage.MARGINS -> MarginsPage(editor, margins) { page = NotePage.HOME }
            NotePage.VIEW -> ViewPage(editor, view, onBack = { page = NotePage.HOME }, onFilters = { page = NotePage.FILTERS })
            NotePage.FILTERS -> FiltersPage(editor, view) { page = NotePage.VIEW }
            NotePage.MAKE -> MakePage(editor) { page = NotePage.HOME }
        }
    }
}

// Front page

@Composable
private fun HomePage(editor: Editor, fullscreen: Boolean, onToggleFullscreen: () -> Unit, go: (NotePage) -> Unit, onFirstPage: () -> Unit, close: () -> Unit) {
    PanelFrontTitle(editor.title)
    // Paper, margins and new pages change the note, which a read-only one leaves as it is.
    val doors = buildList<@Composable (Modifier) -> Unit> {
        if (!editor.readOnly) {
            add { m -> DoorTile(stringResource(R.string.tile_style), m, onClick = { go(NotePage.STYLES) }) { PaperPreview(editor, currentPageLook(editor), fitted(editor.currentPageMm, 46.dp, 62.dp)) } }
            add { m -> DoorTile(stringResource(R.string.tile_margins), m, onClick = { go(NotePage.MARGINS) }) { MarginsPreview(editor) } }
        }
        add { m -> DoorTile(stringResource(R.string.title_view), m, onClick = { go(NotePage.VIEW) }) { LayoutPicture(editor.viewSettings.mode, 0.6f) } }
        if (!editor.readOnly) add { m -> DoorTile(stringResource(R.string.add_page), m, onClick = { go(NotePage.ADD) }) { AddPicture(editor) } }
    }
    TileGrid(doors.size, if (doors.size > 1) 2 else 1, gap = 8.dp) { i, m -> doors[i](m) }
    PanelGap()
    PanelCard(padding = PaddingValues(0.dp)) {
        PageLine(editor)
        CardDivider()
        ZoomLine(editor.zoomPercent, enabled = !editor.zoomLocked, onOut = editor::zoomOut, onIn = editor::zoomIn)
        CardDivider()
        FitLine(editor)
        CardDivider()
        SwitchLine(stringResource(R.string.zoom_hold), editor.zoomLocked) { editor.toggleZoomLock() }
    }
    PanelGap()
    if (!editor.readOnly) {
        PanelRows(
            listOf(
                { DoorLine(stringResource(R.string.front_page), onClick = onFirstPage) },
                { DoorLine(stringResource(R.string.book_make)) { go(NotePage.MAKE) } },
            ),
        )
        PanelGap()
    }
    PanelRows(
        buildList {
            add { FullscreenLine(fullscreen, onToggleFullscreen) }
            // Turning it either way shuts the panel, so the page is in view as the bar or the islands come.
            add {
                val reading = editor.readOnly
                SwitchLine(stringResource(R.string.read_only), reading, enabled = reading || editor.canReadOnly) {
                    close()
                    editor.toggleReadOnly()
                }
            }
            if (tabTileShown(editor.tabs)) add { HideTabsLine(editor.tabs) }
        },
    )
}

/** The page in view of them all, and the one before and after it; a tap on the number turns it into a field. */
@Composable
private fun PageLine(editor: Editor) {
    val palette = LocalPalette.current
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    fun jump() {
        text.toIntOrNull()?.let { editor.goToPage((it - 1).coerceIn(0, (editor.pageCount - 1).coerceAtLeast(0))) }
        editing = false
    }
    PanelLine(stringResource(R.string.caption_page)) {
        if (!editing) StepBox(
            XnotesIcons.prev, stringResource(R.string.previous_page), { editor.prevPage() },
            XnotesIcons.next, stringResource(R.string.next_page), { editor.nextPage() },
            lessKey = Keys.PREV_PAGE, moreKey = Keys.NEXT_PAGE,
        ) {
            Box(
                Modifier.height(40.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClickLabel = stringResource(R.string.title_go_to_page)) {
                    text = "${editor.pageIndex + 1}"
                    editing = true
                }.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) { LineValue("${editor.pageIndex + 1} / ${editor.pageCount}") }
        } else {
            Row(
                Modifier.width(118.dp).height(36.dp).clip(MaterialTheme.shapes.small).background(panelColors().well).padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NativeField(
                    value = text, onText = { text = it }, modifier = Modifier.weight(1f).padding(start = 8.dp),
                    numeric = true, maxLen = 5, endAlign = true, autoFocus = true, textSp = 17f, onDone = { jump() },
                )
                LineValue(" / ${editor.pageCount}")
            }
            AccentWord(stringResource(R.string.go), Modifier.padding(start = 4.dp).offset(x = 12.dp), weight = FontWeight.SemiBold) { jump() }
        }
    }
}

/** What the page is fitted by: the one that holds now is marked, and none once the zoom is another. */
@Composable
private fun FitLine(editor: Editor) {
    // Where two come to the same zoom, the one that was asked for.
    var asked by remember { mutableStateOf<Fit?>(null) }
    val now = remember(editor.zoomPercent, editor.pageIndex, editor.viewSettings, asked) { editor.state.fitsNow() }
    val at = asked?.takeIf { it in now } ?: now.firstOrNull()
    PanelLine(stringResource(R.string.zoom_fit)) {
        Box(Modifier.width(206.dp)) {
            PanelSegmented(
                listOf(stringResource(R.string.fit_page_tile), stringResource(R.string.fit_width_tile), stringResource(R.string.fit_height_tile)), at?.ordinal ?: -1,
                { i ->
                    asked = Fit.entries[i]
                    editor.fit(Fit.entries[i])
                },
            )
        }
    }
}

/** A blank page with a plus on it. */
@Composable
private fun AddPicture(editor: Editor) {
    val palette = LocalPalette.current
    val (w, h) = editor.currentPageMm
    val wide = fitted(editor.currentPageMm, 46.dp, 62.dp)
    Box(
        Modifier.size(wide, wide * (h / w).coerceIn(0.5, 2.0).toFloat()).paintedShade(2.dp, SHEET_SHAPE).clip(SHEET_SHAPE).background((editor.documentStyle.pageColor ?: palette.paper).toComposeColor()),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(26.dp).background(palette.accentWash.toComposeColor(), CircleShape), contentAlignment = Alignment.Center) {
            Icon(XnotesIcons.plus, null, tint = palette.accentInk.toComposeColor(), modifier = Modifier.size(16.dp))
        }
    }
}

/** How long after the note's bar is up its settings' pictures are read. */
private const val PICTURES_DELAY_MS = 1500L

/** Tenths as the autoscroll slider shows them: "1.2", "5". */
private fun tenths(v: Int): String = if (v % 10 == 0) "${v / 10}" else "%.1f".format(v / 10f)

// What the front page shows

/** How the current page draws its template: the Styles popup's current-page reading of it. */
private class PageLook(val key: String, val template: Template?, val drawing: TemplateDrawing)

@Composable
private fun currentPageLook(editor: Editor): PageLook {
    val doc = editor.documentStyle
    val page = editor.currentPageStyle
    val key = page.template ?: doc.template ?: PageTemplates.NONE
    val t = if (key == PageTemplates.NONE) null else editor.templateFor(key)
    val lower = doc.takeIf { (it.template ?: PageTemplates.NONE) == key }
    val look = TemplateLook.of(page, lower, LocalPalette.current.paper, below = doc)
    val drawing = if (t != null) TemplateDrawing.of(t, page.settings, lower?.settings, look.paper, editor.documentDpi)
    else TemplateDrawing(look, com.xnotes.core.template.TemplateValues(emptyMap(), emptyMap()))
    return PageLook(key, t, drawing)
}

/** The page in view as [look] draws it, a sheet [width] wide. */
@Composable
private fun PaperPreview(editor: Editor, look: PageLook, width: Dp) {
    val t = look.template
    val (w, h) = editor.currentPageMm
    Box(Modifier.paintedShade(2.dp, SHEET_SHAPE).clip(SHEET_SHAPE)) {
        if (t != null) {
            val d = look.drawing
            TemplatePreview(t, look.key, editor.currentPageMm, d.look.ink, d.look.accent, d.look.paper, d.values, width)
        } else Box(Modifier.size(width, width * (h / w).coerceIn(0.5, 2.0).toFloat()).background(look.drawing.look.paper.toComposeColor()))
    }
}

/** The current page's margins as fractions: its own edges over the note's. */
private fun effectiveMargins(editor: Editor): FloatArray {
    val doc = editor.documentMargins
    val page = editor.currentPageMargins
    return floatArrayOf(
        (page.left ?: doc.left ?: 0.0).toFloat(),
        (page.top ?: doc.top ?: 0.0).toFloat(),
        (page.right ?: doc.right ?: 0.0).toFloat(),
        (page.bottom ?: doc.bottom ?: 0.0).toFloat(),
    )
}

private val EDGE_ORDER = listOf(PageEdge.LEFT, PageEdge.TOP, PageEdge.RIGHT, PageEdge.BOTTOM)

private fun FloatArray.of(e: PageEdge): Float = this[EDGE_ORDER.indexOf(e)]

@Composable
private fun marginInk(editor: Editor, margin: Rgba?): MarginInk {
    val palette = LocalPalette.current
    val paper = currentPageLook(editor).drawing.look.paper
    return MarginInk(paper.toComposeColor(), (margin ?: paper).toComposeColor(), palette.textDim.toComposeColor().copy(alpha = 0.3f), palette.accent.toComposeColor())
}

@Composable
private fun MarginsPreview(editor: Editor) {
    val f = effectiveMargins(editor)
    // With none yet, the one most often wanted stands for them.
    val shown = if (f.all { it <= 0f }) floatArrayOf(0.22f, 0f, 0f, 0f) else f
    MarginPage(editor, shown, marginInk(editor, editor.currentPageMargins.color ?: editor.documentMargins.color), null, 46.dp, 62.dp, rules = 9)
}

private fun modeLabel(m: ViewingMode) = when (m) {
    ViewingMode.SINGLE -> R.string.view_single
    ViewingMode.DOUBLE -> R.string.view_double
    ViewingMode.COVER -> R.string.view_cover
}

// Paper

/** The Paper page's working copy, kept above the pages so Customize shares it. */
private class StylesState(editor: Editor) {
    var tab by mutableIntStateOf(0) // 0 = All Pages, 1 = Current Page
    var docStyle by mutableStateOf(editor.documentStyle)
    var pageStyle by mutableStateOf(editor.currentPageStyle)
    // "Default for new notes" shows once All Pages differs from the saved default and stays for the visit.
    var showNewNoteRow by mutableStateOf(editor.documentStyle != editor.newNoteStyle)
    val memory = TemplateMemory()
    val style: PageStyle get() = if (tab == 0) docStyle else pageStyle

    // Both levels are read back: a template picked for All Pages also changes the pages following it.
    fun synced(editor: Editor) {
        docStyle = editor.documentStyle
        pageStyle = editor.currentPageStyle
        if (docStyle != editor.newNoteStyle) showNewNoteRow = true
    }

    fun apply(editor: Editor, next: PageStyle) {
        if (tab == 0) editor.setDocumentStyle(next) else editor.setCurrentPageStyle(next)
        synced(editor)
    }

    fun pick(editor: Editor, key: String?) {
        if (tab == 0) editor.setDocumentTemplate(key ?: PageTemplates.NONE, memory) else editor.setCurrentPageTemplate(key, memory)
        synced(editor)
    }
}

/** What the level on show draws: its template, the level below whose settings show through, its colours. */
private class StylesView(val shownKey: String, val shown: Template?, val lower: PageStyle?, val look: TemplateLook)

private fun StylesState.view(editor: Editor, defaultPaper: Rgba): StylesView {
    // With no template of its own, the page tab shows the document's.
    val inherited = if (tab == 0) PageTemplates.NONE else docStyle.template ?: PageTemplates.NONE
    val shownKey = style.template ?: inherited
    val shown = if (shownKey == PageTemplates.NONE) null else editor.templateFor(shownKey)
    val lower = docStyle.takeIf { tab == 1 && (it.template ?: PageTemplates.NONE) == shownKey }
    return StylesView(shownKey, shown, lower, TemplateLook.of(style, lower, defaultPaper, below = if (tab == 1) docStyle else null))
}

@Composable
private fun StylesPage(editor: Editor, s: StylesState, onImportTemplate: () -> Unit, onBack: () -> Unit, onAll: () -> Unit, onCustomize: () -> Unit) {
    val palette = LocalPalette.current
    val style = s.style
    val shown = s.view(editor, palette.paper).shown
    val count = patternChoices(editor, s).size + if (s.tab == 1) 2 else 1

    PanelTitle(stringResource(R.string.title_styles), onBack, onReset = if (s.tab == 0) ({ editor.resetDocumentStyle(s.memory); s.synced(editor) }) else null)
    LevelTabs(s.tab) { s.tab = it }
    Patterns(editor, s, all = false, onImportTemplate)
    PanelGap()
    val more = count + 1 > GRID_FIRST
    if (more || shown != null) {
        PanelRows(
            buildList {
                if (more) add { DoorLine(stringResource(R.string.paper_all_patterns), "$count", onClick = onAll) }
                if (shown != null) add { DoorLine(stringResource(if (s.coverPage(editor)) R.string.customize else R.string.paper_spacing_ink), onClick = onCustomize) }
            },
        )
        PanelGap()
    }
    PanelCard(padding = PaddingValues(0.dp)) {
        // A page with no colour of its own takes the note's, and a note with none the theme's.
        PaperColours(
            stringResource(R.string.caption_page_colour), stringResource(if (s.tab == 0) R.string.paper_theme else R.string.margin_same),
            (if (s.tab == 0) null else s.docStyle.pageColor) ?: palette.paper, style.pageColor, editor,
        ) { s.apply(editor, style.copy(pageColor = it)) }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(0.dp)) {
        NewPageSize(editor)
        if (s.tab == 0 && s.showNewNoteRow && !s.docStyle.isEmpty) {
            CardDivider()
            SwitchLine(stringResource(R.string.default_for_new_notes), !editor.newNoteStyle.isEmpty && s.docStyle == editor.newNoteStyle) { on ->
                editor.saveNewNoteStyle(if (on) s.docStyle else PageStyle())
            }
        }
    }
}

/** Whether what is set here is every page's or the one in view's. */
@Composable
private fun LevelTabs(tab: Int, onPick: (Int) -> Unit) {
    PanelSegmented(listOf(stringResource(R.string.all_pages), stringResource(R.string.current_page)), tab, onPick, height = 34.dp)
    PanelGap()
}

/** On the cover, its own tab lists cover designs instead of page templates. */
private fun StylesState.coverPage(editor: Editor): Boolean = tab == 1 && editor.currentPageIsCover

@Composable
private fun patternChoices(editor: Editor, s: StylesState): List<com.xnotes.platform.TemplateLibrary.Entry> {
    val libraryVersion = TemplateLibraryUi.version
    val cover = s.coverPage(editor)
    return remember(libraryVersion, s.tab, cover) { editor.templateChoices(if (cover) com.xnotes.core.template.TemplateKind.COVER else com.xnotes.core.template.TemplateKind.PAGE) }
}

/** What a page can be ruled with: the first few, or [all] of them and Import. */
@Composable
private fun Patterns(editor: Editor, s: StylesState, all: Boolean, onImportTemplate: () -> Unit) {
    val style = s.style
    val v = s.view(editor, LocalPalette.current.paper)
    PanelCard(padding = PaddingValues(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)) {
        TemplateGrid(
            entries = patternChoices(editor, s),
            all = all,
            selected = style.template,
            withDefault = s.tab == 1,
            inheritedKey = s.docStyle.template ?: PageTemplates.NONE,
            paper = v.look.paper,
            pageMm = editor.currentPageMm,
            drawing = { e ->
                val kept = if (s.tab == 0) s.memory.recall(null, e.key) else editor.currentPage?.let { s.memory.recall(it, e.key) }
                TemplateDrawing.inStrip(e, style, v.shownKey, kept, s.docStyle.takeIf { s.tab == 1 }, v.look.paper, editor.documentDpi)
            },
            onSelect = { s.pick(editor, it) },
            onImport = onImportTemplate,
            onRemove = { editor.removeTemplate(it) },
            onKeep = { editor.keepNoteTemplate(it) },
        )
    }
}

/** How wide a page of [mm] is drawn to lie within [width] and [height]. */
private fun fitted(mm: Pair<Double, Double>, width: Dp, height: Dp): Dp = minOf(width, height * (mm.first / mm.second).coerceIn(0.5, 2.0).toFloat())

/** The size of pages added to the note: the page before's, a named size turned either way, or Custom's sides. */
@Composable
private fun NewPageSize(editor: Editor) {
    var choice by remember { mutableStateOf(editor.newPageSize) }
    fun apply(next: PageSizeChoice?) {
        choice = next
        editor.setNewPageSize(next)
    }
    val c = choice
    // A first pick starts from the Preferences size, so Custom opens on the sides typed there.
    PickLine(
        stringResource(R.string.caption_new_page_size), listOf(stringResource(R.string.margin_same)) + PageSize.entries.map { pageSizeLabel(it) },
        c?.size?.let { it.ordinal + 1 } ?: 0,
    ) { i -> apply(if (i == 0) null else (choice ?: editor.preferences.defaultPageChoice).copy(size = PageSize.entries[i - 1])) }
    if (c == null) return
    Row(Modifier.padding(start = PLATE_IN, end = PLATE_IN, bottom = 12.dp, top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (c.size != PageSize.CUSTOM) PanelSegmented(
            listOf(stringResource(R.string.orientation_portrait), stringResource(R.string.orientation_landscape)),
            if (c.orientation == Orientation.PORTRAIT) 0 else 1,
            { i -> apply(c.copy(orientation = if (i == 0) Orientation.PORTRAIT else Orientation.LANDSCAPE)) },
        ) else {
            // The fields keep the callback they were built with, so it reads the choice as it is now.
            SideField(stringResource(R.string.width_mm), c.customWidthMm, Modifier.weight(1f)) { mm -> choice?.let { apply(it.copy(customWidthMm = mm)) } }
            SideField(stringResource(R.string.height_mm), c.customHeightMm, Modifier.weight(1f)) { mm -> choice?.let { apply(it.copy(customHeightMm = mm)) } }
        }
    }
}

/** The Paper page's second page: the shown template's colours and every parameter it declares. */
@Composable
private fun CustomizePage(editor: Editor, s: StylesState, onBack: () -> Unit) {
    val palette = LocalPalette.current
    val v = s.view(editor, palette.paper)
    val t = v.shown
    if (t == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val style = s.style
    val look = v.look
    val dpi = editor.documentDpi
    fun apply(next: PageStyle) = s.apply(editor, next)

    PanelTitle(templateName(t), onBack, onReset = { apply(style.withSettings(TemplateSettings())) })
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TemplateCards(t, style, v.lower, look, dpi, editor, withPaper = false, withInk = true, apply = { apply(it) })
    }
}

// Margins

private class MarginsState(editor: Editor) {
    var tab by mutableIntStateOf(0) // 0 = All Pages, 1 = Current Page
    var edge by mutableStateOf(PageEdge.LEFT)
    var docMargins by mutableStateOf(editor.documentMargins)
    var pageMargins by mutableStateOf(editor.currentPageMargins)
    val margins: PageMargins get() = if (tab == 0) docMargins else pageMargins

    fun apply(editor: Editor, next: PageMargins) {
        if (tab == 0) {
            docMargins = next
            editor.setDocumentMargins(next)
        } else {
            pageMargins = next
            editor.setCurrentPageMargins(next)
        }
    }
}

@Composable
private fun MarginsPage(editor: Editor, s: MarginsState, onBack: () -> Unit) {
    // The panel stays open while the pages turn, so Current page follows the page in view.
    LaunchedEffect(editor.pageIndex) { s.pageMargins = editor.currentPageMargins }
    val margins = s.margins
    // An unset edge inherits: the current page falls back to the document, the document to none.
    val below = if (s.tab == 1) s.docMargins else null
    fun fraction(e: PageEdge) = (margins.edge(e) ?: below?.edge(e) ?: 0.0).toFloat()
    val percent = (fraction(s.edge) * 100f).coerceIn(0f, 100f)

    PanelTitle(stringResource(R.string.title_margins), onBack, onReset = { s.apply(editor, PageMargins()) })
    LevelTabs(s.tab) { s.tab = it }
    val belowColor = below?.color ?: currentPageLook(editor).drawing.look.paper
    Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp), contentAlignment = Alignment.Center) {
        MarginPage(editor, FloatArray(4) { fraction(EDGE_ORDER[it]) }, marginInk(editor, margins.color ?: belowColor), s.edge, 216.dp, 190.dp, rules = 16) { s.edge = it }
    }
    PanelCard(padding = PaddingValues(top = 12.dp)) {
        val name = stringResource(R.string.margin_of_edge, stringResource(s.edge.labelRes))
        Box(Modifier.padding(horizontal = 14.dp)) { PanelSegmented(EDGE_ORDER.map { stringResource(it.labelRes) }, EDGE_ORDER.indexOf(s.edge), { s.edge = EDGE_ORDER[it] }) }
        Column(Modifier.fillMaxWidth().padding(horizontal = PLATE_IN).padding(top = 12.dp, bottom = 9.dp)) {
            SliderHead(name, percentText(percent.roundToInt())) {
                // Back to the edge the other pages have.
                if (s.tab == 1 && margins.edge(s.edge) != null) {
                    val tip = stringResource(R.string.use_default)
                    Tooltip(tip) {
                        Box(
                            Modifier.padding(start = 8.dp).size(28.dp).clip(CircleShape).background(panelColors().well).clickable(role = Role.Button) { s.apply(editor, margins.withEdge(s.edge, null)) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(XnotesIcons.restore, tip, tint = LocalPalette.current.text.toComposeColor(), modifier = Modifier.size(16.dp)) }
                    }
                }
            }
            Slider(percent, { s.apply(editor, margins.withEdge(s.edge, it.toDouble() / 100.0)) }, Modifier.fillMaxWidth().height(34.dp), valueRange = 0f..100f)
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(0.dp)) {
        PaperColours(stringResource(R.string.margin_colour), stringResource(R.string.margin_like_paper), belowColor, margins.color, editor) { s.apply(editor, margins.copy(color = it)) }
    }
}

private class MarginInk(val paper: Color, val margin: Color, val rule: Color, val accent: Color)

/**
 * The page in view with its margins as fractions ([f]: left, top, right, bottom) laid outside it, as large as
 * [maxW] by [maxH] takes; the [selected] edge is tinted strongest, and with [onPick] a tap near one picks it.
 */
@Composable
private fun MarginPage(editor: Editor, f: FloatArray, ink: MarginInk, selected: PageEdge?, maxW: Dp, maxH: Dp, rules: Int, onPick: ((PageEdge) -> Unit)? = null) {
    val (w, h) = editor.currentPageMm
    val aspect = (h / w).toFloat()
    val unitsW = 1f + f[0] + f[2]
    val unitsH = aspect * (1f + f[1] + f[3])
    val s = minOf(maxW / unitsW, maxH / unitsH)
    val pick by rememberUpdatedState(onPick)
    Canvas(
        Modifier.size(s * unitsW, s * unitsH).paintedShade(2.dp, SHEET_SHAPE).clip(SHEET_SHAPE).then(
            if (onPick == null) Modifier else Modifier.pointerInput(Unit) {
                detectTapGestures { p ->
                    val dx = (p.x - size.width / 2f) / (size.width / 2f)
                    val dy = (p.y - size.height / 2f) / (size.height / 2f)
                    pick?.invoke(
                        if (abs(dx) > abs(dy)) (if (dx < 0) PageEdge.LEFT else PageEdge.RIGHT)
                        else (if (dy < 0) PageEdge.TOP else PageEdge.BOTTOM),
                    )
                }
            },
        ),
    ) {
        val u = size.width / unitsW
        val page = Rect(f[0] * u, f[1] * aspect * u, size.width - f[2] * u, size.height - f[3] * aspect * u)
        val hair = 1.dp.toPx()
        drawRect(ink.margin)
        drawRect(ink.paper, page.topLeft, page.size)
        val step = max(page.height / rules, 3 * hair)
        var y = page.top + step
        while (y < page.bottom - step / 2) {
            drawLine(ink.rule, Offset(page.left, y), Offset(page.right, y), hair)
            y += step
        }
        for ((i, e) in EDGE_ORDER.withIndex()) {
            if (f[i] <= 0f && e != selected) continue
            val band = when (e) {
                PageEdge.LEFT -> Rect(0f, 0f, page.left, size.height)
                PageEdge.RIGHT -> Rect(page.right, 0f, size.width, size.height)
                PageEdge.TOP -> Rect(0f, 0f, size.width, page.top)
                PageEdge.BOTTOM -> Rect(0f, page.bottom, size.width, size.height)
            }
            drawRect(ink.accent.copy(alpha = if (selected == null || e == selected) 0.16f else 0.06f), band.topLeft, band.size)
            val (a, z) = when (e) {
                PageEdge.LEFT -> page.topLeft.copy(y = 0f) to page.bottomLeft.copy(y = size.height)
                PageEdge.RIGHT -> page.topRight.copy(y = 0f) to page.bottomRight.copy(y = size.height)
                PageEdge.TOP -> page.topLeft.copy(x = 0f) to page.topRight.copy(x = size.width)
                PageEdge.BOTTOM -> page.bottomLeft.copy(x = 0f) to page.bottomRight.copy(x = size.width)
            }
            // One with nothing on it yet is marked along the page's own edge.
            drawLine(ink.accent.copy(alpha = if (selected == null || e == selected) 1f else 0.4f), a, z, if (e == selected) 2 * hair else 1.5f * hair)
        }
    }
}

// View

private class ViewState(editor: Editor) {
    // Same visit-sticky rule as the Styles page's "Default for new notes" row.
    var showDefaultRow by mutableStateOf(editor.viewSettings != editor.viewDefaults)
    // Unchecking "Default for all notes" goes back to the defaults this visit opened with.
    val openedDefaults: ViewSettings = editor.viewDefaults

    fun apply(editor: Editor, new: ViewOverrides) {
        editor.updateViewOverrides(new)
        if (editor.viewSettings != editor.viewDefaults) showDefaultRow = true
    }
}

@Composable
private fun ViewPage(editor: Editor, s: ViewState, onBack: () -> Unit, onFilters: () -> Unit) {
    val vs = editor.viewSettings
    fun set(f: (ViewOverrides) -> ViewOverrides) = s.apply(editor, f(editor.viewOverrides))

    PanelTitle(stringResource(R.string.title_view), onBack, onReset = { s.apply(editor, ViewOverrides()) })
    PanelCard(padding = PaddingValues(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            for (mode in ViewingMode.entries) PictureChoice(stringResource(modeLabel(mode)), vs.mode == mode, Modifier.weight(1f), onClick = { set { it.copy(mode = mode) } }) { LayoutPicture(mode) }
        }
    }
    PanelCaption(stringResource(R.string.page_turning), Modifier.padding(top = 12.dp, bottom = 4.dp))
    PanelCard(padding = PaddingValues(0.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp).selectableGroup()) {
            PictureChoice(stringResource(R.string.page_turning_turn), !vs.verticalScroll, Modifier.weight(1f), 92.dp, { set { it.copy(verticalScroll = false) } }) { TurningPicture() }
            PictureChoice(stringResource(R.string.page_turning_scroll), vs.verticalScroll, Modifier.weight(1f), 92.dp, { set { it.copy(verticalScroll = true) } }) { ScrollingPicture() }
        }
        // It lives outside the View settings, so it never stirs the row that hands these to every note.
        if (vs.verticalScroll) {
            CardDivider()
            SwitchLine(stringResource(R.string.caption_autoscroll), editor.autoScrollOn) { editor.setAutoScroll(it) }
            if (editor.autoScrollOn) {
                val speed = editor.autoScrollSpeed
                CardDivider()
                SliderLine(
                    stringResource(R.string.caption_autoscroll_speed), stringResource(R.string.speed_mm_s, tenths(speed)), speed.toFloat(),
                    Preferences.AUTOSCROLL_MIN.toFloat()..Preferences.AUTOSCROLL_MAX.toFloat(),
                ) { editor.pickAutoScrollSpeed(it.roundToInt()) }
            }
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(0.dp)) {
        SwitchLine(stringResource(R.string.caption_free_movement), vs.freeMovement) { on -> set { it.copy(freeMovement = on) } }
        CardDivider()
        SwitchLine(stringResource(R.string.caption_scrollbar), vs.scrollbar) { on -> set { it.copy(scrollbar = on) } }
        CardDivider()
        PanelLine(stringResource(R.string.rotate)) {
            fun turn(by: Int) = set { it.copy(rotation = ViewSettings.normalizeRotation(vs.rotation + by)) }
            StepBox(
                XnotesIcons.rotateLeft, stringResource(R.string.rotate_left), { turn(-90) },
                XnotesIcons.rotateRight, stringResource(R.string.rotate_right), { turn(90) },
            ) { LineValue("${vs.rotation}°") }
        }
        CardDivider()
        DoorLine(stringResource(R.string.caption_pdf_filters), stringResource(PdfLook.of(vs)?.label ?: R.string.pdf_own), onClick = onFilters)
    }
    if (s.showDefaultRow && editor.viewOverrides != ViewOverrides()) {
        PanelGap()
        PanelCard(padding = PaddingValues(0.dp)) {
            SwitchLine(stringResource(R.string.default_for_all_notes), vs == editor.viewDefaults) { on ->
                editor.updateViewDefaults(if (on) vs else s.openedDefaults.takeIf { it != vs } ?: editor.factoryViewDefaults)
            }
        }
    }
}

/** Ready-made colours for a PDF: as printed, on warm paper, light on dark, and a little darker. */
private enum class PdfLook(val label: Int, val contrast: Int = 100, val invert: Int = 0, val brightness: Int = 100, val tint: Rgba = PdfColorFilter.MULTIPLY_OFF) {
    NORMAL(R.string.pdf_normal),
    WARM(R.string.pdf_warm, tint = MULTIPLY_START),
    NIGHT(R.string.pdf_night, invert = 90),
    DIM(R.string.pdf_dim, brightness = 80);

    /** These colours for [vs], whose layout and pictures stay as they are. */
    fun on(vs: ViewSettings): ViewSettings = vs.copy(
        contrast = contrast, invert = invert, brightness = brightness, sepia = 0, multiply = tint, screen = PdfColorFilter.SCREEN_OFF, keepHues = this == NIGHT,
    )

    companion object {
        /** The one [vs] stands at, if any: a night a shade darker, as the dark theme's own is, is still a night. */
        fun of(vs: ViewSettings): PdfLook? = entries.firstOrNull { it.on(vs) == vs } ?: NIGHT.takeIf {
            vs.invert >= NIGHT.invert && NIGHT.on(vs) == vs.copy(invert = NIGHT.invert, keepHues = true)
        }
    }
}

@Composable
private fun FiltersPage(editor: Editor, s: ViewState, onBack: () -> Unit) {
    val vs = editor.viewSettings
    // What a slider under the finger stands at. The pages take it on release, since every change draws the PDF anew.
    var held by remember { mutableStateOf<ViewSettings?>(null) }
    val shown = held ?: vs
    fun set(f: (ViewOverrides) -> ViewOverrides) = s.apply(editor, f(editor.viewOverrides))
    fun take(to: ViewSettings) = set {
        it.copy(
            contrast = to.contrast, invert = to.invert, brightness = to.brightness, sepia = to.sepia,
            multiply = to.multiply, screen = to.screen, keepHues = to.keepHues,
        )
    }

    PanelTitle(stringResource(R.string.caption_pdf_filters), onBack, onReset = {
        set { it.copy(contrast = null, invert = null, brightness = null, sepia = null, multiply = null, screen = null, keepImages = null, keepHues = null) }
    })
    Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp), contentAlignment = Alignment.Center) { BookPicture(shown, 232.dp, 163.dp, both = true) }
    PanelCard(padding = PaddingValues(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            val at = PdfLook.of(shown)
            for (look in PdfLook.entries) PictureChoice(stringResource(look.label), at == look, Modifier.weight(1f), 84.dp, { take(look.on(vs)) }) {
                BookPicture(look.on(vs), 50.dp, 70.dp, both = false)
            }
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(0.dp)) {
        @Composable
        fun line(label: Int, value: Int, max: Int, to: (Int) -> ViewSettings) = SliderLine(
            stringResource(label), percentText(value), value.toFloat(), 0f..max.toFloat(),
            onDone = {
                held?.let(::take)
                held = null
            },
        ) { held = to(it.roundToInt()) }
        line(R.string.filter_brightness, shown.brightness, 200) { shown.copy(brightness = it) }
        CardDivider()
        line(R.string.filter_contrast, shown.contrast, 200) { shown.copy(contrast = it) }
        CardDivider()
        line(R.string.filter_sepia, shown.sepia, 200) { shown.copy(sepia = it) }
        CardDivider()
        line(R.string.filter_invert, shown.invert, 100) { shown.copy(invert = it) }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(0.dp)) {
        TintLine(stringResource(R.string.filter_multiply), vs.multiply, PdfColorFilter.MULTIPLY_OFF, MULTIPLY_START) { c -> set { it.copy(multiply = c) } }
        CardDivider()
        TintLine(stringResource(R.string.filter_screen), vs.screen, PdfColorFilter.SCREEN_OFF, SCREEN_START) { c -> set { it.copy(screen = c) } }
        CardDivider()
        SwitchLine(stringResource(R.string.caption_keep_images), vs.keepImages) { on -> set { it.copy(keepImages = on) } }
    }
}

/** What a tint's colour side offers before one is picked: warm paper, and deep blue ink. */
private val MULTIPLY_START = Rgba(0xF4, 0xE8, 0xCC, 255)
private val SCREEN_START = Rgba(0x1B, 0x2A, 0x41, 255)

/**
 * A tint's row. None is written as the colour that changes nothing (white laid over the paper, black under
 * the ink), so "no tint" needs no flag of its own.
 */
@Composable
private fun TintLine(label: String, value: Rgba, off: Rgba, suggested: Rgba, onChange: (Rgba) -> Unit) = PanelLine(label) {
    val own = value.takeIf { it != off }
    ColorOrNone(stringResource(R.string.off), own, suggested, onChange = { onChange(it ?: off) }) { d, p -> PageColorGridPopup(own ?: suggested, d, p) }
}
