package com.xnotes.ui

import com.xnotes.ui.glass.GlassSides
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.RectangleShape
import com.xnotes.ui.glass.drawGlassBead
import com.xnotes.ui.glass.glass
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.settings.ToolbarPosition
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.toComposeColor

/** How wide the side panel is, docked or floating. */
internal val SIDE_PANEL_WIDTH = 256.dp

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
    onImportTemplate: () -> Unit = {},
    onTemplateFromImage: (com.xnotes.core.template.TemplateKind) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val picked = editor.sidePanelTab.let { if (it == SidePanelTab.ANNOTATIONS && !editor.hasPdf) SidePanelTab.PAGES else it }
    val lastTab = remember { arrayOf(picked) }
    // Closing search picks the tab before it again; the panel still leaves as the search it was.
    val tab = if (LocalPanelLeaving.current) lastTab[0] else picked
    var pickingCover by remember { mutableStateOf(false) }
    if (pickingCover) {
        NewNoteScreen(
            editor = editor,
            initialName = "",
            error = null,
            busy = false,
            onImportTemplate = onImportTemplate,
            onTemplateFromImage = onTemplateFromImage,
            onCreate = { _, _ -> },
            onClose = { pickingCover = false },
            coverEdit = CoverEdit(editor.firstPageMm, editor.coverStyle) { style ->
                editor.setCover(style)
                pickingCover = false
            },
        )
    }
    // The panel follows the toolbar: a sheet floating over the page beside a floating bar, a strip
    // docked along the page's edge beside a docked one. Either lies over the page, so keeps its touches.
    val sheet = MaterialTheme.shapes.large
    val glassy = com.xnotes.ui.glass.glassHere()
    val frame = when {
        LocalToolbarLook.current.floating -> Modifier.floatingBar(sheet, menuSheet())
        glassy -> Modifier.glass(RectangleShape, sheet = true, sides = GlassSides.only(ToolbarPosition.RIGHT), lifted = false)
        else -> Modifier.background(menuSheet()).dockedEdge(ToolbarPosition.RIGHT)
    }
    val pageActions = PageActions(onSharePages, onSavePagesAsPdf, onSavePagesAsImages, onInsertPdf, onInsertPicturePages) { pickingCover = true }
    // Its cards lie on the palest grey, as in the bar's menus.
    CompositionLocalProvider(LocalOnGreySheet provides true, com.xnotes.ui.glass.LocalOnGlass provides glassy) {
        Column(
            modifier
                .width(SIDE_PANEL_WIDTH)
                .fillMaxHeight()
                .then(frame)
                .keepsTouches(),
        ) {
            if (tab == SidePanelTab.SEARCH) SearchHeader(editor) else PanelTabs(editor, tab)
            // Search is no tab beside the others, and is typed into at once.
            val swap = rememberSideSwap(tab.ordinal, atOnce = tab == SidePanelTab.SEARCH || lastTab[0] == SidePanelTab.SEARCH)
            SideEffect { lastTab[0] = tab }
            val on = SidePanelTab.entries[swap.shown].let { if (it == SidePanelTab.ANNOTATIONS && !editor.hasPdf) SidePanelTab.PAGES else it }
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds().then(swap.slide)) {
                when (on) {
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

/** Whether the side panel is on its way out. */
private val LocalPanelLeaving = compositionLocalOf { false }

/** The side panel's way in from its edge and back to it. [content] lies in the pane's box. */
@Composable
fun SidePanelSlide(open: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        open,
        enter = slideInHorizontally(tween(320, easing = Motion.curve)) { -it },
        exit = slideOutHorizontally(tween(220, easing = Motion.curve)) { -it },
    ) { CompositionLocalProvider(LocalPanelLeaving provides !open, content = content) }
}

/** The tabs along the panel's top, each named under its icon; the chosen one sits in a wash that glides over to each new pick. */
@Composable
private fun PanelTabs(editor: Editor, current: SidePanelTab) {
    val palette = LocalPalette.current
    val tabs = shownTabs(editor)
    val names = tabs.map { stringResource(it.label) }
    // Four names have no room to spare, so the longest takes a little from the others.
    val longest = names.indices.maxBy { names[it].length }
    val shares = tabs.indices.map { if (tabs.size > 3 && it == longest) 1.14f else 1f }
    var room by remember { mutableStateOf(0f) }
    val at = tabs.indexOf(current).coerceAtLeast(0)
    val one = room / shares.sum()
    val glide = rememberGlide(if (room > 0f) one * (shares.take(at).sum() + shares[at] / 2f) else null)
    val shape = MaterialTheme.shapes.medium
    val fill = softAccent()
    val bead = com.xnotes.ui.glass.glassHere()
    Row(
        Modifier
            .fillMaxWidth()
            .height(62.dp)
            .padding(5.dp)
            .onSizeChanged { room = it.width.toFloat() }
            .drawBehind {
                if (glide.visible == 0f) return@drawBehind
                val w = one * shares[at] - 2.dp.toPx()
                val faded = fill.copy(alpha = fill.alpha * glide.visible)
                val x = glide.start(w).coerceIn(0f, (size.width - w - glide.stretch).coerceAtLeast(0f))
                translate(x, 0f) {
                    if (bead) drawGlassBead(Offset.Zero, Size(w + glide.stretch, size.height), faded, palette.isDark)
                    else drawOutline(shape.createOutline(Size(w + glide.stretch, size.height), layoutDirection, this), faded)
                }
            },
    ) {
        tabs.forEachIndexed { i, tab -> PanelTab(editor, tab, names[i], shares[i], if (tabs.size > 3) 11f else 11.5f) }
    }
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
        SidePanelTab.ANNOTATIONS -> XnotesIcons.markup
        SidePanelTab.SEARCH -> XnotesIcons.search
    }

@Composable
private fun RowScope.PanelTab(editor: Editor, tab: SidePanelTab, name: String, share: Float, size: Float) {
    val palette = LocalPalette.current
    val selected = editor.sidePanelTab == tab
    val tint by animateColorAsState((if (selected) palette.accent else palette.textDim).toComposeColor(), tween(GLIDE_TINT_MS), label = "tabTint")
    // No ripple: the wash is the feedback, as on the toolbar.
    Column(
        Modifier.weight(share).fillMaxHeight()
            .selectable(selected, remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { editor.sidePanelTab = tab },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        PanelText(name, size = size, color = tint, weight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
    }
}

/** The current text style with figures of one width, so counts and page numbers line up. */
@Composable
internal fun tabular(): TextStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")

@Composable
private fun BookmarksTab(editor: Editor) {
    val palette = LocalPalette.current
    var showAdd by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<com.xnotes.core.model.Bookmark?>(null) }
    // Read the versions so the list recomposes on add/remove, and when pages move under the marks.
    val bookmarks = remember(editor.bookmarkVersion, editor.contentVersion) { editor.bookmarks }

    Column(Modifier.fillMaxSize()) {
        PanelAdd(stringResource(R.string.bookmark_this_page)) { showAdd = true }
        if (bookmarks.isEmpty()) {
            EmptySheet(stringResource(R.string.no_bookmarks), EmptyArt.PAGES)
        } else {
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 12.dp)) {
                itemsIndexed(bookmarks) { i, bm ->
                    BookmarkRow(editor, bm, bm.label, bm.page, here = bm.page == editor.pageIndex, cardPiece(i, bookmarks.size)) { renaming = bm }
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

/** The button over a tab's list that puts something new in it. */
@Composable
internal fun PanelAdd(label: String, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().height(42.dp).clip(MaterialTheme.shapes.medium)
            .background(palette.accent.toComposeColor()).clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(XnotesIcons.plus, null, tint = palette.onAccent.toComposeColor(), modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        PanelText(label, size = 13.5f, color = palette.onAccent.toComposeColor(), weight = FontWeight.Medium)
    }
}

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

/** The ground of row [i] of the [count] that make up one card of a long list, which is built row by row. */
@Composable
internal fun cardPiece(i: Int, count: Int): Modifier {
    val round = MaterialTheme.shapes.medium
    val none = CornerSize(0.dp)
    val shape = when {
        count == 1 -> round
        i == 0 -> round.copy(bottomStart = none, bottomEnd = none)
        i == count - 1 -> round.copy(topStart = none, topEnd = none)
        else -> RectangleShape
    }
    return Modifier.clip(shape).background(cardFill())
}

/** Every text markup in the note, page by page: the marked text, its note when it has one, and its page. */
@Composable
private fun AnnotationsTab(editor: Editor) {
    val palette = LocalPalette.current
    val marks = remember(editor.contentVersion) {
        editor.pagesSnapshot().flatMapIndexed { i, page -> page.markups.map { i to it } }
    }
    if (marks.isEmpty()) {
        EmptyHint(stringResource(R.string.no_annotations))
        return
    }
    LazyColumn(Modifier.fillMaxWidth()) {
        // Keyed by place: a copied page carries its markups with their ids, so an id can show twice.
        itemsIndexed(marks) { i, (page, mark) ->
            if (i > 0) Box(Modifier.padding(start = 26.dp, end = 8.dp).fillMaxWidth().height(1.dp).background(palette.border.toComposeColor()))
            AnnotationRow(mark, page, here = page == editor.pageIndex) { editor.goToPage(page) }
        }
    }
}

/** One markup: a bar in its colour, the text it marks, its note, and its page. */
@Composable
private fun AnnotationRow(mark: com.xnotes.core.model.TextMarkup, page: Int, here: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable(onClick = onClick).padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().clip(CircleShape).background(mark.color.toComposeColor()))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                mark.text.replace('\n', ' ').trim(),
                color = palette.textDim.toComposeColor(),
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            mark.note?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    note,
                    color = palette.text.toComposeColor(),
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Text(
            "${page + 1}",
            color = if (here) accent else palette.textDim.toComposeColor(),
            fontSize = 12.sp,
            style = tabular(),
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** One bookmark: its ribbon, filled when it marks the page in view, its label and page, and its menu. */
@Composable
private fun BookmarkRow(editor: Editor, mark: com.xnotes.core.model.Bookmark, label: String, page: Int, here: Boolean, ground: Modifier, onRename: () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    Row(
        ground.fillMaxWidth().height(46.dp).clickable { editor.goToPage(page) }.padding(start = 12.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (here) XnotesIcons.bookmarkFilled else XnotesIcons.bookmark, null, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        PanelText(
            label, Modifier.weight(1f), size = 14f,
            color = if (here) accent else palette.text.toComposeColor(), weight = if (here) FontWeight.SemiBold else FontWeight.Normal,
        )
        PanelText(
            "${page + 1}", Modifier.padding(start = 8.dp), size = 13f,
            color = if (here) accent else palette.textDim.toComposeColor(), weight = if (here) FontWeight.SemiBold else FontWeight.Medium,
        )
        BookmarkMenu(editor, mark, onRename)
    }
}

/** A bookmark row's three-dot menu: Rename and Delete. */
@Composable
private fun BookmarkMenu(editor: Editor, mark: com.xnotes.core.model.Bookmark, onRename: () -> Unit) {
    val palette = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        Tooltip(stringResource(R.string.bookmark_options)) {
            IconButton(onClick = { open = true }, modifier = Modifier.size(36.dp)) {
                Icon(XnotesIcons.more, stringResource(R.string.bookmark_options), tint = palette.textDim.toComposeColor(), modifier = Modifier.size(16.dp))
            }
        }
        TileMenu(open, { open = false }, 214.dp) {
            PanelCard(padding = PaddingValues(0.dp)) { CardRow(stringResource(R.string.rename), XnotesIcons.edit) { open = false; onRename() } }
            PanelCard(padding = PaddingValues(0.dp)) { CardRow(stringResource(R.string.delete), XnotesIcons.trash, danger = true) { open = false; editor.removeBookmark(mark) } }
        }
    }
}

@Composable
internal fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(text, color = LocalPalette.current.textDim.toComposeColor(), fontSize = 12.sp)
    }
}
