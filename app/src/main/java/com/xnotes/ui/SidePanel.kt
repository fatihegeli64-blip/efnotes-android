package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.xnotes.R
import com.xnotes.settings.ToolbarPosition
import com.xnotes.ui.glass.GlassSides
import com.xnotes.ui.glass.glass
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.segment
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor

/** How wide the side panel is laid out, docked or floating; on the screen it is [OPENED_SCALE] of it. */
internal val SIDE_PANEL_WIDTH = 332.dp

/** How far in the panel's tabs and its cards lie. */
private val PANEL_IN = 12.dp

/** The side panel's tabs; [SEARCH] is not a tab but the panel taken over by search, from the toolbar. */
enum class SidePanelTab { PAGES, CONTENTS, BOOKMARKS, ANNOTATIONS, SEARCH }

/** The tabs along the panel's top: Annotations only on a note with a PDF. */
private fun shownTabs(editor: Editor): List<SidePanelTab> =
    listOfNotNull(SidePanelTab.PAGES, SidePanelTab.CONTENTS, SidePanelTab.BOOKMARKS, SidePanelTab.ANNOTATIONS.takeIf { editor.hasPdf })

/**
 * The side panel: the note's pages, its contents, its bookmarks and a PDF's marks, each under a named tab, or
 * search in their place. Sharing, saving and the pickers need the activity's launchers, so they're passed in as
 * callbacks; everything else acts on [editor] directly.
 */
@Composable
fun SidePanel(
    editor: Editor,
    onSharePages: (indices: List<Int>, asPdf: Boolean) -> Unit = { _, _ -> },
    onSavePagesAsPdf: (indices: List<Int>) -> Unit = {},
    onSavePagesAsImages: (indices: List<Int>) -> Unit = {},
    onInsertPdf: (after: Int) -> Unit = {},
    /** Efnotes: pictures picked become pages of their own after that page. */
    onInsertPicturePages: (after: Int) -> Unit = {},
    onTemplateFromImage: (com.xnotes.core.template.TemplateKind) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val tab = editor.sidePanelTab.let { if (it == SidePanelTab.ANNOTATIONS && !editor.hasPdf) SidePanelTab.PAGES else it }
    var pickingCover by remember { mutableStateOf(false) }
    if (pickingCover) {
        val front by produceState<NoteFront?>(null) { value = editor.openFront() }
        CoverScreen(
            editor = editor,
            name = editor.title,
            picture = null,
            front = front,
            onPhoto = { onTemplateFromImage(com.xnotes.core.template.TemplateKind.COVER) },
            onDone = { editor.changeCover(it); true },
            onClose = { pickingCover = false },
        )
    }
    // The panel follows the toolbar: a sheet floating over the page beside a floating bar, a strip
    // docked along the page's edge beside a docked one. Either lies over the page, so keeps its touches.
    val sheet = MaterialTheme.shapes.extraLarge
    val glassy = com.xnotes.ui.glass.glassHere()
    val frame = when {
        LocalToolbarLook.current.floating -> Modifier.floatingBar(sheet, menuSheet())
        glassy -> Modifier.glass(RectangleShape, sheet = true, sides = GlassSides.only(ToolbarPosition.RIGHT), lifted = false)
        else -> Modifier.background(menuSheet()).dockedEdge(ToolbarPosition.RIGHT)
    }
    val pageActions = PageActions(onSharePages, onSavePagesAsPdf, onSavePagesAsImages, onInsertPdf, onInsertPicturePages) { pickingCover = true }
    // Its cards lie on the palest grey, as in the bar's menus.
    CompositionLocalProvider(
        LocalOnGreySheet provides true, com.xnotes.ui.glass.LocalOnGlass provides glassy, LocalDensity provides openedDensity(),
        LocalTextStyle provides LocalTextStyle.current.copy(lineHeight = 1.3.em),
    ) {
        Column(
            modifier
                .width(SIDE_PANEL_WIDTH)
                .fillMaxHeight()
                .then(frame)
                .keepsTouches(),
        ) {
            if (tab != SidePanelTab.SEARCH) PanelTabs(editor, tab)
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                when (tab) {
                    SidePanelTab.PAGES -> PagesTab(editor, pageActions)
                    SidePanelTab.CONTENTS -> ContentsTab(editor)
                    SidePanelTab.BOOKMARKS -> BookmarksTab(editor)
                    SidePanelTab.ANNOTATIONS -> AnnotationsTab(editor)
                    SidePanelTab.SEARCH -> SearchTab(editor)
                }
            }
        }
    }
}

/** The tabs along the panel's top, each its icon, which fills in on the one in view. */
@Composable
private fun PanelTabs(editor: Editor, current: SidePanelTab) {
    val palette = LocalPalette.current
    val tabs = shownTabs(editor)
    Box(Modifier.padding(start = PANEL_IN, top = PANEL_IN, end = PANEL_IN)) {
        PanelSegmented(tabs.size, tabs.indexOf(current), { editor.sidePanelTab = tabs[it] }, height = 40.dp, shape = MaterialTheme.shapes.medium) { i, on ->
            val ink = (if (on) palette.accentInk else palette.text).toComposeColor()
            BarGlyph(tabs[i].icon, stringResource(tabs[i].label), on, ink, palette.segment.toComposeColor(), 21.dp)
        }
    }
}

/** A tab's name, large, with the one button it has at the end. */
@Composable
internal fun PanelHead(title: String, button: (@Composable () -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 22.dp, end = PANEL_IN, top = PANEL_IN, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    PanelText(title, Modifier.weight(1f), size = 24f, weight = FontWeight.Bold)
    if (button != null) button() else Spacer(Modifier.height(44.dp))
}

private val SidePanelTab.label: Int
    get() = when (this) {
        SidePanelTab.PAGES -> R.string.pages
        SidePanelTab.CONTENTS -> R.string.contents
        SidePanelTab.BOOKMARKS -> R.string.bookmarks
        SidePanelTab.ANNOTATIONS -> R.string.annotations
        SidePanelTab.SEARCH -> R.string.search
    }

private val SidePanelTab.icon: ImageVector
    get() = when (this) {
        SidePanelTab.PAGES -> XnotesIcons.thumbnails
        SidePanelTab.CONTENTS -> XnotesIcons.contents
        SidePanelTab.BOOKMARKS -> XnotesIcons.bookmark
        SidePanelTab.ANNOTATIONS -> XnotesIcons.highlight
        SidePanelTab.SEARCH -> XnotesIcons.search
    }

/** The current text style with figures of one width, so counts and page numbers line up. */
@Composable
internal fun tabular(): TextStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")

@Composable
private fun BookmarksTab(editor: Editor) {
    var showAdd by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<com.xnotes.core.model.Bookmark?>(null) }
    // Read the versions so the list recomposes on add/remove, and when pages move under the marks.
    val bookmarks = remember(editor.bookmarkVersion, editor.contentVersion) { editor.bookmarks }

    Column(Modifier.fillMaxSize()) {
        PanelHead(stringResource(R.string.bookmarks)) { RoundPlate(XnotesIcons.plus, stringResource(R.string.bookmark_this_page)) { showAdd = true } }
        if (bookmarks.isEmpty()) {
            EmptySheet(stringResource(R.string.no_bookmarks), EmptyArt.PAGES)
        } else {
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = LIST_IN) {
                itemsIndexed(bookmarks) { i, bm ->
                    BookmarkRow(editor, bm, bm.label, bm.page, here = bm.page == editor.pageIndex, cardPiece(i, bookmarks.size, line = 50.dp)) { renaming = bm }
                }
            }
        }
    }

    renaming?.let { mark ->
        var label by remember(mark) { mutableStateOf(mark.label) }
        val rename = { if (label.isNotBlank()) { editor.renameBookmark(mark, label); renaming = null } }
        SheetDialog(
            title = stringResource(R.string.rename_bookmark),
            onDismiss = { renaming = null },
            foot = { ConfirmButtons(stringResource(R.string.rename), { renaming = null }, enabled = label.isNotBlank(), onConfirm = rename) },
        ) {
            DialogField(label, { label = it }, onDone = rename)
        }
    }

    if (showAdd) {
        val defaultLabel = stringResource(R.string.page_n, editor.pageIndex + 1)
        var label by remember { mutableStateOf(defaultLabel) }
        val add = { editor.addBookmark(label.ifBlank { defaultLabel }); showAdd = false }
        SheetDialog(
            title = stringResource(R.string.add_bookmark),
            onDismiss = { showAdd = false },
            foot = { ConfirmButtons(stringResource(R.string.add), { showAdd = false }, onConfirm = add) },
        ) {
            DialogField(label, { label = it }, onDone = add)
        }
    }
}

/** Round a tab's cards. */
internal val LIST_IN = PaddingValues(start = PANEL_IN, end = PANEL_IN, bottom = PANEL_IN)

/** What a tab with nothing in it shows: a picture and what is missing, a little above the middle. */
@Composable
internal fun EmptySheet(text: String, art: EmptyArt) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 90.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
) {
    EmptyIllustration(art)
    Spacer(Modifier.height(10.dp))
    PanelText(text, size = 14f, color = LocalPalette.current.text.toComposeColor().copy(alpha = 0.8f), weight = FontWeight.Medium, align = TextAlign.Center, maxLines = 3)
}

/** The ground of row [i] of the [count] that make up one card of a long list, which is built row by row, a hairline over all but the first from [line] in, or none. */
@Composable
internal fun cardPiece(i: Int, count: Int, line: Dp? = 18.dp, end: Dp = 18.dp, wash: Boolean = false): Modifier {
    val round = MaterialTheme.shapes.medium
    val none = CornerSize(0.dp)
    val shape = when {
        count == 1 -> round
        i == 0 -> round.copy(bottomStart = none, bottomEnd = none)
        i == count - 1 -> round.copy(topStart = none, topEnd = none)
        else -> RectangleShape
    }
    val rule = LocalPalette.current.rule.toComposeColor()
    return Modifier.clip(shape).background(cardFill()).then(if (wash) Modifier.background(softAccent()) else Modifier).then(
        if (i == 0 || line == null) Modifier else Modifier.drawWithContent {
            drawContent()
            drawRect(rule, Offset(line.toPx(), 0f), Size(size.width - line.toPx() - end.toPx(), 1.dp.toPx()))
        },
    )
}

/** Every text markup in the note, page by page: the marked text, its note when it has one, and its page. */
@Composable
private fun AnnotationsTab(editor: Editor) {
    val marks = remember(editor.contentVersion) {
        editor.pagesSnapshot().flatMapIndexed { i, page -> page.markups.map { i to it } }
    }
    Column(Modifier.fillMaxSize()) {
        PanelHead(stringResource(R.string.annotations))
        if (marks.isEmpty()) {
            EmptySheet(stringResource(R.string.no_annotations), EmptyArt.PAGES)
            return@Column
        }
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = LIST_IN) {
            // Keyed by place: a copied page carries its markups with their ids, so an id can show twice.
            itemsIndexed(marks) { i, (page, mark) ->
                AnnotationRow(mark, page, cardPiece(i, marks.size, line = 32.dp, end = PLATE_IN, wash = page == editor.pageIndex)) { editor.goToPage(page) }
            }
        }
    }
}

/** One markup: a bar in its colour, the text it marks with its note, and its page. */
@Composable
private fun AnnotationRow(mark: com.xnotes.core.model.TextMarkup, page: Int, ground: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        ground.fillMaxWidth().height(IntrinsicSize.Min).clickable(onClick = onClick).padding(horizontal = PLATE_IN, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(mark.color.toComposeColor(), CircleShape))
        Column(Modifier.weight(1f)) {
            PanelText(mark.text.replace('\n', ' ').trim(), size = 16f, maxLines = 3)
            mark.note?.takeIf { it.isNotBlank() }?.let { PanelText(it, Modifier.padding(top = 4.dp), size = 14f, color = palette.textDim.toComposeColor(), maxLines = 3) }
        }
        PageNumber(page)
    }
}

/** The number of the [page] a row leads to. */
@Composable
internal fun PageNumber(page: Int, modifier: Modifier = Modifier, ink: Color = LocalPalette.current.textDim.toComposeColor()) = PanelText("${page + 1}", modifier, color = ink)

/** A quiet button at a row's end, as tall as the row. */
@Composable
internal fun RowEnd(icon: ImageVector, says: String, picture: Dp = 20.dp, ink: Color = LocalPalette.current.textFaint.toComposeColor(), onClick: () -> Unit) = Box(
    Modifier.size(40.dp, 46.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = says },
    contentAlignment = Alignment.Center,
) { Icon(icon, null, tint = ink, modifier = Modifier.size(picture)) }

/** One bookmark: its ribbon, filled when it marks the page in view, its label and page, and its menu. */
@Composable
private fun BookmarkRow(editor: Editor, mark: com.xnotes.core.model.Bookmark, label: String, page: Int, here: Boolean, ground: Modifier, onRename: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        ground.fillMaxWidth().heightIn(min = 50.dp).then(if (here) Modifier.background(softAccent()) else Modifier).clickable { editor.goToPage(page) }.padding(start = PLATE_IN, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (here) XnotesIcons.bookmarkFilled else XnotesIcons.bookmark, null, tint = if (here) palette.accentInk.toComposeColor() else navInk(), modifier = Modifier.size(21.dp))
        PanelText(label, Modifier.weight(1f).padding(start = 12.dp), weight = if (here) FontWeight.SemiBold else FontWeight.Normal)
        PageNumber(page, Modifier.padding(start = 8.dp))
        BookmarkMenu(editor, mark, onRename)
    }
}

/** A bookmark row's three-dot menu: Rename and Delete. */
@Composable
private fun BookmarkMenu(editor: Editor, mark: com.xnotes.core.model.Bookmark, onRename: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RowEnd(XnotesIcons.moreH, stringResource(R.string.bookmark_options)) { open = true }
        TileMenu(open, { open = false }, 214.dp) {
            PanelCard(padding = PaddingValues(0.dp)) { CardRow(stringResource(R.string.rename), XnotesIcons.edit) { open = false; onRename() } }
            PanelCard(padding = PaddingValues(0.dp)) { CardRow(stringResource(R.string.delete), XnotesIcons.trash, danger = true) { open = false; editor.removeBookmark(mark) } }
        }
    }
}
