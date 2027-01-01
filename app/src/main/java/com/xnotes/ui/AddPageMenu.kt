package com.xnotes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.xnotes.R
import com.xnotes.core.model.PageTemplates
import com.xnotes.platform.TemplateLibrary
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
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    PanelCard(padding = PaddingValues(0.dp)) {
        head?.invoke()
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = if (head != null) 2.dp else 12.dp, bottom = 12.dp)) {
            for (c in paperChoices(editor).take(FIRST_PAPERS)) PaperSheet(editor, c, sheet, Modifier.weight(1f)) { onPick(c.key) }
        }
    }
    PanelCard(padding = PaddingValues(0.dp)) {
        DoorLine(stringResource(R.string.all_templates), onClick = onAll)
        CardDivider()
        ActionLine(stringResource(R.string.insert_picture_page) + "…", onClick = onPictures)
        CardDivider()
        ActionLine(stringResource(R.string.insert_pdf) + "…", onClick = onPdf)
    }
}

/** Every paper a page can come on, [columns] to a row under [head]; past [room] tall they scroll in their card. */
@Composable
internal fun AllPapersCard(editor: Editor, sheet: Dp, columns: Int, room: Dp = Dp.Unspecified, onPick: (String?) -> Unit, head: (@Composable () -> Unit)? = null) {
    val papers = paperChoices(editor)
    PanelCard(padding = PaddingValues(0.dp)) {
        head?.invoke()
        val scrolls = if (room.isSpecified) Modifier.heightIn(max = room).verticalScroll(rememberScrollState()) else Modifier
        TileGrid(papers.size, columns, scrolls.padding(start = 4.dp, end = 4.dp, top = if (head != null) 2.dp else 12.dp, bottom = 12.dp), gap = 0.dp, rowGap = 9.dp) { i, m ->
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
    SheetChoice(name, null, modifier, onClick) {
        Box(Modifier.size(sheet, tall).background(paper.toComposeColor())) {
            if (e != null) {
                val drawn = TemplateDrawing.inStrip(e, style, style.template ?: PageTemplates.NONE, null, null, paper, editor.documentDpi)
                rememberTemplateThumb(e.template, TemplateThumbs.spec(e.key, mm, drawn, thumbPx(sheet)), keep = true)?.let { Image(it, null, Modifier.size(sheet, tall)) }
            }
        }
    }
}
