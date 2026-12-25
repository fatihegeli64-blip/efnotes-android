package com.xnotes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.xnotes.R
import com.xnotes.core.model.PageTemplates
import com.xnotes.platform.TemplateLibrary
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/** A paper a new page can come on: [key] is what the page is given, null following the note; [entry] draws it, null for plain. */
private class PaperChoice(val key: String?, val entry: TemplateLibrary.Entry?)

/** How many papers stand on [AddPageCards] before the rest are asked for. */
private const val FIRST_PAPERS = 4

/** The note's [own] paper first, as null, then plain and the rest of the [library] in its order; a paper is never there twice. */
internal fun paperKeys(library: List<String>, own: String?): List<String?> = buildList {
    add(null)
    // Without a template of its own the note's paper is the plain one.
    val drawn = own != null && own in library
    if (drawn) add(PageTemplates.NONE)
    addAll(if (drawn) library - own!! else library)
}

@Composable
private fun paperChoices(editor: Editor): List<PaperChoice> {
    val own = editor.documentStyle.template
    val version = TemplateLibraryUi.version
    return remember(editor, own, version) {
        val library = editor.templateChoices().sortedBy { templatePlace(it.template) }
        val byKey = library.associateBy { it.key }
        paperKeys(library.map { it.key }, own).map { PaperChoice(it, byKey[it ?: own]) }
    }
}

/**
 * What adding a page offers, in a page's menu and in the note's settings alike: four papers, each a tap away
 * from the page, and under them all the papers, a page made of a photo and the pages of a PDF. [sheet] is how
 * wide a paper is drawn, and [head] stands over them in their card; [onPick] gets a paper's template, null for
 * the note's own.
 */
@Composable
internal fun AddPageCards(
    editor: Editor,
    sheet: Dp,
    onPick: (String?) -> Unit,
    onAll: () -> Unit,
    onPictures: () -> Unit,
    onPdf: () -> Unit,
    head: (@Composable () -> Unit)? = null,
) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    PanelCard(padding = PaddingValues(0.dp)) {
        head?.invoke()
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = if (head != null) 2.dp else 12.dp, bottom = 9.dp)) {
            for (c in paperChoices(editor).take(FIRST_PAPERS)) PaperSheet(editor, c, sheet, Modifier.weight(1f)) { onPick(c.key) }
        }
    }
    PanelCard(padding = PaddingValues(0.dp)) {
        CardRow(stringResource(R.string.all_templates), XnotesIcons.layoutGrid, more = true, onClick = onAll)
        CardRow(stringResource(R.string.insert_picture_page), XnotesIcons.picturePage, onClick = onPictures)
        CardRow(stringResource(R.string.insert_pdf), XnotesIcons.importDoc, onClick = onPdf)
    }
}

/** Every paper a page can come on, [columns] to a row under [head]; past [room] tall they scroll in their card. */
@Composable
internal fun AllPapersCard(editor: Editor, sheet: Dp, columns: Int, room: Dp = Dp.Unspecified, onPick: (String?) -> Unit, head: (@Composable () -> Unit)? = null) {
    val papers = paperChoices(editor)
    PanelCard(padding = PaddingValues(0.dp)) {
        head?.invoke()
        val scrolls = if (room.isSpecified) Modifier.heightIn(max = room).verticalScroll(rememberScrollState()) else Modifier
        TileGrid(papers.size, columns, scrolls.padding(start = 6.dp, end = 6.dp, top = if (head != null) 2.dp else 12.dp, bottom = 9.dp), gap = 9.dp) { i, m ->
            PaperSheet(editor, papers[i], sheet, m) { onPick(papers[i].key) }
        }
    }
}

/** One paper: a small page of it, [sheet] wide, over its name. */
@Composable
private fun PaperSheet(editor: Editor, choice: PaperChoice, sheet: Dp, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val style = editor.documentStyle
    val paper = style.pageColor ?: palette.paper
    val mm = editor.currentPageMm
    val tall = sheet * (mm.second / mm.first).coerceIn(0.5, 2.0).toFloat()
    val e = choice.entry
    val name = when {
        e == null -> stringResource(R.string.paper_plain)
        choice.key == null -> stringResource(R.string.margin_same)
        else -> templateName(e.template)
    }
    Column(
        modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 2.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(sheet, tall).pageShade().clip(SHEET).background(paper.toComposeColor()).border(1.dp, palette.border.toComposeColor(), SHEET)) {
            if (e != null) {
                val drawn = TemplateDrawing.inStrip(e, style, style.template ?: PageTemplates.NONE, null, null, paper, editor.documentDpi)
                rememberTemplateThumb(e.template, TemplateThumbs.spec(e.key, mm, drawn, thumbPx(sheet)), keep = true)?.let { Image(it, null, Modifier.size(sheet, tall)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        PanelText(name, size = 12f, color = palette.text.toComposeColor().copy(alpha = 0.85f), align = TextAlign.Center, maxLines = 2)
    }
}

private val SHEET = RoundedCornerShape(4.dp)
