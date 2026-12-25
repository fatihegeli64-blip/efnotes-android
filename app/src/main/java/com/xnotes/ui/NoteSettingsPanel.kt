package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.canvas.PdfColorFilter
import com.xnotes.canvas.ViewOverrides
import com.xnotes.canvas.ViewSettings
import com.xnotes.canvas.ViewingMode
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
import com.xnotes.settings.Preferences
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * The note bar's gear and the panel it opens. The front page shows how the note stands, its paper, its
 * margins and how its pages lie, each a picture that opens a page of its own, and under them the page,
 * the zoom and the toggles reached for while writing.
 */

private enum class NotePage { HOME, ADD, PAPERS, STYLES, MARGINS, VIEW, CUSTOMIZE, FILTERS }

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
    SettingsButton(stringResource(R.string.note_settings), open, { show(it) }, pinned, labelled) {
        NotePanel(editor, fullscreen, onToggleFullscreen, onImportTemplate, onInsertPicturePages, onInsertPdf, onPage = { pinned = it == NotePage.MARGINS }) { show(false) }
    }
}

@Composable
private fun NotePanel(
    editor: Editor,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onImportTemplate: () -> Unit,
    onInsertPicturePages: (after: Int) -> Unit,
    onInsertPdf: (after: Int) -> Unit,
    onPage: (NotePage) -> Unit,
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
    PanelPages(page) { p ->
        when (p) {
            NotePage.HOME -> HomePage(editor, fullscreen, onToggleFullscreen, { go(it) }, close)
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
            NotePage.STYLES -> StylesPage(editor, styles, onImportTemplate, onBack = { page = NotePage.HOME }, onCustomize = { page = NotePage.CUSTOMIZE })
            NotePage.CUSTOMIZE -> CustomizePage(editor, styles) { page = NotePage.STYLES }
            NotePage.MARGINS -> MarginsPage(editor, margins) { page = NotePage.HOME }
            NotePage.VIEW -> ViewPage(editor, view, onBack = { page = NotePage.HOME }, onFilters = { page = NotePage.FILTERS })
            NotePage.FILTERS -> FiltersPage(editor, view) { page = NotePage.VIEW }
        }
    }
}

// Front page

@Composable
private fun ColumnScope.HomePage(editor: Editor, fullscreen: Boolean, onToggleFullscreen: () -> Unit, go: (NotePage) -> Unit, close: () -> Unit) {
    val vs = editor.viewSettings
    PanelFrontTitle(stringResource(R.string.note_settings), editor.title)
    PanelCard(padding = PaddingValues(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            // Paper and margins change the pages, which a read-only note leaves as they are.
            if (!editor.readOnly) {
                DoorTile(stringResource(R.string.tile_style), Modifier.weight(1f), onClick = { go(NotePage.STYLES) }) { StylesPreview(editor, 50.dp) }
                DoorTile(stringResource(R.string.tile_margins), Modifier.weight(1f), onClick = { go(NotePage.MARGINS) }) { MarginsPreview(editor) }
            }
            DoorTile(stringResource(R.string.title_view), Modifier.weight(1f), onClick = { go(NotePage.VIEW) }) { LayoutPicture(vs.mode) }
        }
    }
    PanelGap()
    if (!editor.readOnly) {
        PanelCard(padding = PaddingValues(0.dp)) {
            CardRow(stringResource(R.string.add_page), XnotesIcons.plus, more = true) { go(NotePage.ADD) }
        }
        PanelGap()
    }
    PanelCard(padding = PaddingValues(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Column(Modifier.weight(1f)) {
                PanelLabel(stringResource(R.string.caption_page), Modifier.padding(bottom = 6.dp))
                PageStepper(editor)
            }
            Column(Modifier.weight(1f)) {
                PanelLabel(stringResource(R.string.title_zoom), Modifier.padding(bottom = 6.dp))
                ZoomStepper(editor.zoomPercent, enabled = !editor.zoomLocked, onOut = editor::zoomOut, onIn = editor::zoomIn, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(9.dp))
        PagePosition(editor.pageIndex, editor.pageCount)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelLabel(stringResource(R.string.zoom_fit), Modifier.weight(3f))
            PanelLabel(stringResource(R.string.zoom_hold), Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FitTile(stringResource(R.string.fit_page_tile), XnotesIcons.fitPage, Modifier.weight(1f)) { editor.fitPage() }
            FitTile(stringResource(R.string.fit_width_tile), XnotesIcons.fitWidth, Modifier.weight(1f), shortcut = Keys.FIT_ALL) { editor.fitWidth() }
            FitTile(stringResource(R.string.fit_height_tile), XnotesIcons.fitHeight, Modifier.weight(1f)) { editor.fitHeight() }
            ZoomLockTile(editor.zoomLocked, Modifier.weight(1f)) { editor.toggleZoomLock() }
        }
    }
    PanelGap()
    ToggleCards(
        buildList {
            add { m -> FullscreenToggle(fullscreen, m, onToggleFullscreen) }
            // Turning it either way shuts the panel, so the page is in view as the bar or the islands come.
            add { m ->
                val reading = editor.readOnly
                ToggleCard(stringResource(R.string.read_only), XnotesIcons.bookOpen, reading, m, enabled = reading || editor.canReadOnly) {
                    close()
                    editor.toggleReadOnly()
                }
            }
            if (tabTileShown(editor.tabs)) add { m -> HideTabsToggle(editor.tabs, m) }
            // Only where pages scroll: turned pages have nothing to roll.
            if (vs.verticalScroll) add { m ->
                ToggleCard(stringResource(R.string.caption_autoscroll), XnotesIcons.autoscroll, editor.autoScrollOn, m) { editor.setAutoScroll(it) }
            }
        },
    )
}

/** The page in view of them all, between the page before and the one after; a tap on it turns it into a field. */
@Composable
private fun PageStepper(editor: Editor) {
    val palette = LocalPalette.current
    val dim = palette.textDim.toComposeColor()
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    fun jump() {
        text.toIntOrNull()?.let { editor.goToPage((it - 1).coerceIn(0, (editor.pageCount - 1).coerceAtLeast(0))) }
        editing = false
    }
    if (!editing) StepBox(
        XnotesIcons.prev, stringResource(R.string.previous_page), { editor.prevPage() },
        XnotesIcons.next, stringResource(R.string.next_page), { editor.nextPage() },
        Modifier.fillMaxWidth(), lessKey = Keys.PREV_PAGE, moreKey = Keys.NEXT_PAGE,
    ) {
        Row(
            Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = stringResource(R.string.title_go_to_page)) {
                text = "${editor.pageIndex + 1}"
                editing = true
            },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelText("${editor.pageIndex + 1}", size = 15f, weight = FontWeight.SemiBold)
            PanelText(" / ${editor.pageCount}", size = 15f, color = dim)
        }
    } else {
        val shape = MaterialTheme.shapes.small
        Row(
            Modifier.fillMaxWidth().height(44.dp).clip(shape).background(panelColors().well).border(2.dp, palette.accent.toComposeColor(), shape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NativeField(
                value = text, onText = { text = it }, modifier = Modifier.weight(1f).padding(start = 8.dp),
                numeric = true, maxLen = 5, endAlign = true, autoFocus = true, textSp = 16f, onDone = { jump() },
            )
            PanelText(" / ${editor.pageCount}", Modifier.weight(1f), size = 15f, color = dim)
            Box(
                Modifier.fillMaxHeight().background(palette.accent.toComposeColor()).clickable(role = Role.Button, onClick = { jump() }).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { PanelText(stringResource(R.string.go), color = palette.onAccent.toComposeColor(), weight = FontWeight.Medium) }
        }
    }
}

private const val MAX_TICKS = 30

/** Where the page sits in the note: a tick a page, or one track once ticks would crowd. */
@Composable
private fun PagePosition(index: Int, count: Int) {
    val palette = LocalPalette.current
    val on = palette.accent.toComposeColor()
    val past = on.copy(alpha = 0.4f)
    val rest = palette.border.toComposeColor()
    Canvas(Modifier.fillMaxWidth().height(4.dp)) {
        val h = size.height
        val r = CornerRadius(h / 2)
        if (count <= 0) return@Canvas
        if (count <= MAX_TICKS) {
            val gap = 3.dp.toPx()
            val w = (size.width - gap * (count - 1)) / count
            for (i in 0 until count) {
                drawRoundRect(if (i == index) on else if (i < index) past else rest, Offset(i * (w + gap), 0f), Size(w, h), r)
            }
        } else {
            val mark = max(8.dp.toPx(), size.width / count)
            val x = (size.width - mark) * index / (count - 1)
            drawRoundRect(rest, size = size, cornerRadius = r)
            drawRoundRect(past, size = Size(x + mark, h), cornerRadius = r)
            drawRoundRect(on, Offset(x, 0f), Size(mark, h), r)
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

@Composable
private fun StylesPreview(editor: Editor, width: Dp) = PaperPreview(editor, currentPageLook(editor), width)

/** The page in view as [look] draws it, a sheet [width] wide lying on the wash. */
@Composable
private fun PaperPreview(editor: Editor, look: PageLook, width: Dp) {
    val t = look.template
    val (w, h) = editor.currentPageMm
    val shape = RoundedCornerShape(3.dp)
    Box(Modifier.paintedShade(4.dp, shape).clip(shape)) {
        if (t != null) {
            val d = look.drawing
            TemplatePreview(t, look.key, editor.currentPageMm, d.look.ink, d.look.accent, d.look.paper, d.values, width)
        } else Box(
            Modifier.size(width, width * (h / w).coerceIn(0.5, 2.0).toFloat())
                .background(look.drawing.look.paper.toComposeColor()).border(1.dp, previewEdge(), shape),
        )
    }
}

/** The outline of a front-page preview, strong enough to hold a page the colour of the card. */
@Composable
private fun previewEdge(): Color = LocalPalette.current.textDim.toComposeColor().copy(alpha = 0.4f)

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
private fun MarginsPreview(editor: Editor) {
    val palette = LocalPalette.current
    val look = currentPageLook(editor)
    val paper = look.drawing.look.paper.toComposeColor()
    val color = (editor.currentPageMargins.color ?: editor.documentMargins.color)?.toComposeColor() ?: paper
    val (w, h) = editor.currentPageMm
    val f = effectiveMargins(editor)
    val ink = MarginInk(paper, color, previewEdge(), palette.textDim.toComposeColor().copy(alpha = 0.25f), palette.accent.toComposeColor())
    Canvas(Modifier.size(62.dp, 71.dp)) { marginPage(Rect(Offset.Zero, size), (h / w).toFloat(), f, ink, null, 1.dp.toPx(), rules = 8) }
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
private fun StylesPage(editor: Editor, s: StylesState, onImportTemplate: () -> Unit, onBack: () -> Unit, onCustomize: () -> Unit) {
    val palette = LocalPalette.current
    val style = s.style
    val v = s.view(editor, palette.paper)
    fun drawing(e: com.xnotes.platform.TemplateLibrary.Entry): TemplateDrawing {
        val kept = if (s.tab == 0) s.memory.recall(null, e.key) else editor.currentPage?.let { s.memory.recall(it, e.key) }
        return TemplateDrawing.inStrip(e, style, v.shownKey, kept, s.docStyle.takeIf { s.tab == 1 }, v.look.paper, editor.documentDpi)
    }
    // On the cover, its own tab lists cover designs instead of page templates.
    val coverPage = s.tab == 1 && editor.currentPageIsCover

    PanelTitle(stringResource(R.string.title_styles), onBack, onReset = if (s.tab == 0) ({ editor.resetDocumentStyle(s.memory); s.synced(editor) }) else null)
    PanelSegmented(listOf(stringResource(R.string.all_pages), stringResource(R.string.current_page)), s.tab, { s.tab = it })
    PanelGap()
    val shown = v.shown
    PanelCard(padding = PaddingValues(0.dp)) {
        Row(Modifier.fillMaxWidth().height(148.dp).background(previewWash()), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(140.dp), contentAlignment = Alignment.Center) {
                val drawn = if (shown != null) TemplateDrawing.of(shown, style.settings, v.lower?.settings, v.look.paper, editor.documentDpi)
                else TemplateDrawing(v.look, com.xnotes.core.template.TemplateValues(emptyMap(), emptyMap()))
                PaperPreview(editor, PageLook(v.shownKey, shown, drawn), fitted(editor.currentPageMm, 88.dp, 124.dp))
            }
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                PanelText(shown?.let { templateName(it) } ?: stringResource(R.string.paper_plain), size = 18f, weight = FontWeight.SemiBold, maxLines = 2)
                if (shown != null) {
                    Spacer(Modifier.height(10.dp))
                    CardButton(stringResource(if (coverPage) R.string.customize else R.string.paper_spacing_ink), XnotesIcons.sliders, onCustomize)
                }
            }
        }
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 10.dp)) {
            CardLabel(stringResource(R.string.caption_page_colour))
            // A page with no colour of its own takes the note's, and a note with none the theme's.
            PaperColours(
                stringResource(if (s.tab == 0) R.string.paper_theme else R.string.margin_same),
                (if (s.tab == 0) null else s.docStyle.pageColor) ?: palette.paper, style.pageColor, editor,
            ) { s.apply(editor, style.copy(pageColor = it)) }
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 4.dp)) {
        CardLabel(stringResource(R.string.paper_pattern))
        val libraryVersion = TemplateLibraryUi.version
        val choices = remember(libraryVersion, s.tab, coverPage) {
            editor.templateChoices(if (coverPage) com.xnotes.core.template.TemplateKind.COVER else com.xnotes.core.template.TemplateKind.PAGE)
        }
        TemplateGrid(
            entries = choices,
            selected = style.template,
            withDefault = s.tab == 1,
            inheritedKey = s.docStyle.template ?: PageTemplates.NONE,
            paper = v.look.paper,
            pageMm = editor.currentPageMm,
            drawing = { drawing(it) },
            onSelect = { s.pick(editor, it) },
            onImport = onImportTemplate,
            onRemove = { editor.removeTemplate(it) },
            onKeep = { editor.keepNoteTemplate(it) },
        )
    }
    PanelGap()
    PanelCard(padding = PaddingValues(vertical = 2.dp)) {
        NewPageSize(editor)
        if (s.tab == 0 && s.showNewNoteRow && !s.docStyle.isEmpty) {
            CardDivider(14.dp)
            SwitchLine(stringResource(R.string.default_for_new_notes), !editor.newNoteStyle.isEmpty && s.docStyle == editor.newNoteStyle) { on ->
                editor.saveNewNoteStyle(if (on) s.docStyle else PageStyle())
            }
        }
    }
}

/** How wide a page of [mm] is drawn to lie within [width] and [height]. */
private fun fitted(mm: Pair<Double, Double>, width: Dp, height: Dp): Dp = minOf(width, height * (mm.first / mm.second).coerceIn(0.5, 2.0).toFloat())

/** A button standing on a picture's wash. */
@Composable
private fun CardButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    Row(
        Modifier.height(36.dp).clip(shape).background(cardFill()).border(1.dp, palette.border.toComposeColor(), shape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(icon, null, tint = palette.accent.toComposeColor(), modifier = Modifier.size(15.dp))
        PanelText(text, size = 13f, weight = FontWeight.Medium)
    }
}

/** The size of pages added to the note: the page before's, a named size turned either way, or Custom's sides. */
@Composable
private fun NewPageSize(editor: Editor) {
    var choice by remember { mutableStateOf(editor.newPageSize) }
    fun apply(next: PageSizeChoice?) {
        choice = next
        editor.setNewPageSize(next)
    }
    val c = choice
    PanelLine(stringResource(R.string.caption_new_page_size)) {
        // A first pick starts from the Preferences size, so Custom opens on the sides typed there.
        SizeField(c?.size, stringResource(R.string.same_as_previous)) { size ->
            apply(size?.let { (choice ?: editor.preferences.defaultPageChoice).copy(size = it) })
        }
    }
    if (c == null) return
    Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

/** The page size menu dressed as a panel field; [unset] picks null. */
@Composable
private fun SizeField(size: PageSize?, unset: String, onSelect: (PageSize?) -> Unit) {
    val palette = LocalPalette.current
    var expanded by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.small
    Box {
        Row(
            Modifier
                .height(36.dp)
                .clip(shape)
                .background(panelColors().well)
                .border(1.dp, palette.border.toComposeColor(), shape)
                .clickable(role = Role.DropdownList) { expanded = true }
                .padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelText(size?.let { pageSizeLabel(it) } ?: unset, size = 13f)
            Spacer(Modifier.width(8.dp))
            Icon(XnotesIcons.chevronDown, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(15.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ChoiceMenuItem(size == null, onClick = { onSelect(null); expanded = false }) { fg -> Text(unset, color = fg) }
            PageSize.entries.forEach { s ->
                ChoiceMenuItem(s == size, onClick = { onSelect(s); expanded = false }) { fg -> Text(pageSizeLabel(s), color = fg) }
            }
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
    Text(
        listOfNotNull(stringResource(if (s.tab == 0) R.string.all_pages else R.string.current_page), templateAbout(t)).joinToString(" · "),
        color = palette.textDim.toComposeColor(),
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    Spacer(Modifier.height(12.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    val palette = LocalPalette.current
    // The panel stays open while the pages turn, so Current page follows the page in view.
    LaunchedEffect(editor.pageIndex) { s.pageMargins = editor.currentPageMargins }
    val margins = s.margins
    // An unset edge inherits: the current page falls back to the document, the document to none.
    val below = if (s.tab == 1) s.docMargins else null
    fun fraction(e: PageEdge) = (margins.edge(e) ?: below?.edge(e) ?: 0.0).toFloat()
    val percent = (fraction(s.edge) * 100f).coerceIn(0f, 100f)

    PanelTitle(stringResource(R.string.title_margins), onBack, onReset = { s.apply(editor, PageMargins()) })
    PanelSegmented(listOf(stringResource(R.string.all_pages), stringResource(R.string.current_page)), s.tab, { s.tab = it })
    PanelGap()
    val paper = currentPageLook(editor).drawing.look.paper
    val belowColor = below?.color ?: paper
    PanelCard(padding = PaddingValues(0.dp)) {
        val (w, h) = editor.currentPageMm
        EdgePicker(
            aspect = (h / w).toFloat(),
            fractions = FloatArray(4) { fraction(EDGE_ORDER[it]) },
            selected = s.edge,
            ink = MarginInk(
                paper.toComposeColor(), (margins.color ?: belowColor).toComposeColor(), palette.border.toComposeColor(),
                palette.textDim.toComposeColor().copy(alpha = 0.25f), palette.accent.toComposeColor(),
            ),
            onPick = { s.edge = it },
        )
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)) {
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (e in EDGE_ORDER) EdgeButton(stringResource(e.labelRes), e == s.edge, Modifier.weight(1f)) { s.edge = e }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                PanelText(stringResource(R.string.margin_of_edge, stringResource(s.edge.labelRes)), Modifier.weight(1f), size = 13.5f)
                // Back to the edge the other pages have.
                if (s.tab == 1 && margins.edge(s.edge) != null) {
                    val tip = stringResource(R.string.use_default)
                    Tooltip(tip) {
                        Box(Modifier.size(28.dp, 22.dp).clip(CircleShape).clickable(role = Role.Button) { s.apply(editor, margins.withEdge(s.edge, null)) }, contentAlignment = Alignment.Center) {
                            Icon(XnotesIcons.restore, tip, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(14.dp))
                        }
                    }
                }
                PanelText(percentText(percent.roundToInt()), Modifier.padding(start = 6.dp), color = palette.accent.toComposeColor(), weight = FontWeight.SemiBold)
            }
            androidx.compose.material3.Slider(
                value = percent,
                onValueChange = { s.apply(editor, margins.withEdge(s.edge, it.toDouble() / 100.0)) },
                valueRange = 0f..100f,
                modifier = Modifier.fillMaxWidth().height(34.dp),
            )
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 10.dp)) {
        CardLabel(stringResource(R.string.margin_colour))
        PaperColours(stringResource(R.string.margin_same), belowColor, margins.color, editor) { s.apply(editor, margins.copy(color = it)) }
    }
}

private class MarginInk(val paper: Color, val margin: Color, val edge: Color, val rule: Color, val accent: Color)

/**
 * A page of [aspect] (height over width) with its margins as fractions (left, top, right, bottom)
 * laid outside it, fitted into [area] and centred; the [selected] edge is tinted and outlined.
 */
private fun DrawScope.marginPage(area: Rect, aspect: Float, f: FloatArray, ink: MarginInk, selected: PageEdge?, hairline: Float, rules: Int = 16) {
    val (l, t, r, b) = listOf(f[0], f[1], f[2], f[3])
    val unitsW = 1f + l + r
    val unitsH = aspect * (1f + t + b)
    val s = min(area.width / unitsW, area.height / unitsH)
    val ext = Rect(Offset(area.center.x - unitsW * s / 2, area.center.y - unitsH * s / 2), Size(unitsW * s, unitsH * s))
    val page = Rect(ext.left + l * s, ext.top + t * aspect * s, ext.right - r * s, ext.bottom - b * aspect * s)
    drawRect(ink.margin, ext.topLeft, ext.size)
    drawRect(ink.paper, page.topLeft, page.size)
    val step = max(page.height / rules, 3 * hairline)
    var y = page.top + step
    while (y < page.bottom - step / 2) {
        drawLine(ink.rule, Offset(page.left + step / 2, y), Offset(page.right - step / 2, y), hairline)
        y += step
    }
    if (l + t + r + b > 0f) {
        drawRect(ink.accent.copy(alpha = 0.6f), page.topLeft, page.size, style = Stroke(hairline, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * hairline, 3 * hairline))))
    }
    drawRect(ink.edge, ext.topLeft, ext.size, style = Stroke(hairline))
    if (selected == null) return
    val band = when (selected) {
        PageEdge.LEFT -> Rect(ext.left, ext.top, page.left, ext.bottom)
        PageEdge.RIGHT -> Rect(page.right, ext.top, ext.right, ext.bottom)
        PageEdge.TOP -> Rect(ext.left, ext.top, ext.right, page.top)
        PageEdge.BOTTOM -> Rect(ext.left, page.bottom, ext.right, ext.bottom)
    }
    if (band.width < 2 * hairline || band.height < 2 * hairline) {
        // Nothing on that edge yet: mark the edge itself.
        val (a, z) = when (selected) {
            PageEdge.LEFT -> Offset(page.left, ext.top) to Offset(page.left, ext.bottom)
            PageEdge.RIGHT -> Offset(page.right, ext.top) to Offset(page.right, ext.bottom)
            PageEdge.TOP -> Offset(ext.left, page.top) to Offset(ext.right, page.top)
            PageEdge.BOTTOM -> Offset(ext.left, page.bottom) to Offset(ext.right, page.bottom)
        }
        drawLine(ink.accent, a, z, 2.5f * hairline)
    } else {
        drawRect(ink.accent.copy(alpha = 0.3f), band.topLeft, band.size)
        drawRect(ink.accent, band.topLeft, band.size, style = Stroke(2 * hairline))
    }
}

/** The page drawn with its margins on the wash; a tap near an edge picks it. */
@Composable
private fun EdgePicker(aspect: Float, fractions: FloatArray, selected: PageEdge, ink: MarginInk, onPick: (PageEdge) -> Unit) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(196.dp)
            .background(previewWash())
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    val dx = (p.x - size.width / 2f) / (size.width / 2f)
                    val dy = (p.y - size.height / 2f) / (size.height / 2f)
                    onPick(
                        if (abs(dx) > abs(dy)) (if (dx < 0) PageEdge.LEFT else PageEdge.RIGHT)
                        else (if (dy < 0) PageEdge.TOP else PageEdge.BOTTOM),
                    )
                }
            },
    ) {
        val area = Rect(40.dp.toPx(), 13.dp.toPx(), size.width - 40.dp.toPx(), size.height - 13.dp.toPx())
        marginPage(area, aspect, fractions, ink, selected, 1.dp.toPx(), rules = 15)
    }
}

@Composable
private fun EdgeButton(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val shape = MaterialTheme.shapes.small
    Box(
        modifier.height(42.dp).clip(shape).background(if (on) softAccent() else Color.Transparent)
            .border(if (on) 2.dp else 1.dp, if (on) accent else palette.border.toComposeColor(), shape)
            .selectable(on, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { PanelText(text, size = 13.5f, color = if (on) accent else palette.text.toComposeColor(), weight = FontWeight.Medium) }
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
    val palette = LocalPalette.current
    val vs = editor.viewSettings
    fun set(f: (ViewOverrides) -> ViewOverrides) = s.apply(editor, f(editor.viewOverrides))

    PanelTitle(stringResource(R.string.title_view), onBack, onReset = { s.apply(editor, ViewOverrides()) })
    PanelCard(padding = PaddingValues(12.dp)) {
        CardLabel(stringResource(R.string.page_layout))
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            for (mode in ViewingMode.entries) PictureChoice(stringResource(modeLabel(mode)), vs.mode == mode, Modifier.weight(1f), onClick = { set { it.copy(mode = mode) } }) { LayoutPicture(mode) }
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(12.dp)) {
        CardLabel(stringResource(R.string.page_turning))
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            PictureChoice(stringResource(R.string.page_turning_turn), !vs.verticalScroll, Modifier.weight(1f), 96.dp, { set { it.copy(verticalScroll = false) } }) { TurningPicture() }
            PictureChoice(stringResource(R.string.page_turning_scroll), vs.verticalScroll, Modifier.weight(1f), 96.dp, { set { it.copy(verticalScroll = true) } }) { ScrollingPicture() }
        }
        // It lives outside the View settings, so it never stirs the row that hands these to every note.
        if (vs.verticalScroll) {
            Spacer(Modifier.height(12.dp))
            CardDivider(0.dp)
            Row(Modifier.fillMaxWidth().height(50.dp).switches(editor.autoScrollOn) { editor.setAutoScroll(it) }, verticalAlignment = Alignment.CenterVertically) {
                PanelText(stringResource(R.string.caption_autoscroll), Modifier.weight(1f))
                RowSwitch(editor.autoScrollOn)
            }
            if (editor.autoScrollOn) Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                val speed = editor.autoScrollSpeed
                PanelText(stringResource(R.string.caption_autoscroll_speed), Modifier.width(48.dp))
                androidx.compose.material3.Slider(
                    value = speed.toFloat(), onValueChange = { editor.pickAutoScrollSpeed(it.roundToInt()) }, modifier = Modifier.weight(1f).height(34.dp),
                    valueRange = Preferences.AUTOSCROLL_MIN.toFloat()..Preferences.AUTOSCROLL_MAX.toFloat(),
                )
                PanelText(stringResource(R.string.speed_mm_s, tenths(speed)), Modifier.width(76.dp), size = 13.5f, color = palette.accent.toComposeColor(), weight = FontWeight.SemiBold, align = TextAlign.End)
            }
        }
    }
    PanelGap()
    ToggleCards(
        listOf(
            { m -> ToggleCard(stringResource(R.string.caption_free_movement), XnotesIcons.pan, vs.freeMovement, m) { on -> set { it.copy(freeMovement = on) } } },
            { m -> ToggleCard(stringResource(R.string.caption_scrollbar), XnotesIcons.scrollbar, vs.scrollbar, m) { on -> set { it.copy(scrollbar = on) } } },
        ),
    )
    PanelGap()
    PanelCard(padding = PaddingValues(vertical = 2.dp)) {
        PanelLine(stringResource(R.string.rotate)) {
            fun turn(by: Int) = set { it.copy(rotation = ViewSettings.normalizeRotation(vs.rotation + by)) }
            StepBox(
                XnotesIcons.rotateLeft, stringResource(R.string.rotate_left), { turn(-90) },
                XnotesIcons.rotateRight, stringResource(R.string.rotate_right), { turn(90) }, Modifier.width(150.dp),
            ) { PanelText("${vs.rotation}°", size = 15f, weight = FontWeight.SemiBold) }
        }
        CardDivider(14.dp)
        PanelLine(stringResource(R.string.caption_pdf_filters), Modifier.clickable(role = Role.Button, onClick = onFilters)) {
            val accent = palette.accent.toComposeColor()
            PanelText(stringResource(PdfLook.of(vs)?.label ?: R.string.pdf_own), size = 13.5f, color = accent, weight = FontWeight.Medium)
            Spacer(Modifier.width(5.dp))
            Icon(XnotesIcons.next, null, tint = accent, modifier = Modifier.size(16.dp))
        }
        if (s.showDefaultRow && editor.viewOverrides != ViewOverrides()) {
            CardDivider(14.dp)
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
    PanelCard(padding = PaddingValues(0.dp)) {
        Box(Modifier.fillMaxWidth().height(170.dp).background(previewWash()), contentAlignment = Alignment.Center) { BookPicture(shown, 186.dp, 148.dp, both = true) }
        Row(Modifier.padding(12.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val at = PdfLook.of(shown)
            for (look in PdfLook.entries) PictureChoice(stringResource(look.label), at == look, Modifier.weight(1f), 84.dp, { take(look.on(vs)) }) {
                BookPicture(look.on(vs), 43.dp, 68.dp, both = false)
            }
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(vertical = 4.dp)) {
        @Composable
        fun line(label: Int, value: Int, max: Int, to: (Int) -> ViewSettings) = SliderLine(
            stringResource(label), percentText(value), value.toFloat(), 0f..max.toFloat(),
            onDone = {
                held?.let(::take)
                held = null
            },
        ) { held = to(it.roundToInt()) }
        line(R.string.filter_brightness, shown.brightness, 200) { shown.copy(brightness = it) }
        line(R.string.filter_contrast, shown.contrast, 200) { shown.copy(contrast = it) }
        line(R.string.filter_sepia, shown.sepia, 200) { shown.copy(sepia = it) }
        line(R.string.filter_invert, shown.invert, 100) { shown.copy(invert = it) }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(vertical = 2.dp)) {
        TintLine(stringResource(R.string.filter_multiply), vs.multiply, PdfColorFilter.MULTIPLY_OFF, MULTIPLY_START) { c -> set { it.copy(multiply = c) } }
        CardDivider(14.dp)
        TintLine(stringResource(R.string.filter_screen), vs.screen, PdfColorFilter.SCREEN_OFF, SCREEN_START) { c -> set { it.copy(screen = c) } }
        CardDivider(14.dp)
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
