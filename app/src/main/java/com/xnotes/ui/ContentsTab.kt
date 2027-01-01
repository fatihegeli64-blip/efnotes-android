package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Bookmark
import com.xnotes.core.util.PlannerContents
import com.xnotes.platform.PdfOutlineEntry
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor

/** A line of the Contents tab. Lines make up cards: this one is [at] of the [of] in its own. */
private class Line(val key: String, val what: Any, val at: Int, val of: Int, val marked: Boolean)

/** The days of a planner's month, under its line. */
private class Days(val entry: PlannerContents.Entry)

/** One of the note's own headings: its [index] among them, its [mark], and whether others stand under it. */
private class Heading(val index: Int, val mark: Bookmark, val parent: Boolean)

/** An outline entry the tab shows: its [index] among the entries, the page it opens, and whether entries nest under it. */
private class TocRow(val index: Int, val entry: PdfOutlineEntry, val target: Int, val parent: Boolean)

/**
 * The Contents tab: a ready-made planner's months, each opening on its days; a PDF's own outline, a card to a
 * chapter; and in a notebook of one's own the headings given to its pages, with the way to give the one in view another.
 */
@Composable
internal fun ContentsTab(editor: Editor) {
    // tocVersion bumps when the off-thread outline parse lands (and to empty on document swap).
    val version = editor.tocVersion
    val here = editor.pageIndex
    val headings = remember(editor.bookmarkVersion, editor.contentVersion) { editor.headings }
    val planner = remember(editor.bookmarkVersion, editor.contentVersion, version) { editor.plannerContents() }
    val outline = remember(version) { editor.tableOfContents }
    val targets = remember(version, editor.contentVersion) { editor.tocTargets() }
    val folded = editor.tocFolded
    val month = planner?.entryAt(here) ?: -1
    var open by remember { mutableIntStateOf(month) }
    // Headings whose subheadings are folded away, by their place.
    var shut by remember(headings.size) { mutableStateOf(emptySet<Int>()) }
    // The month being read opens; another one opened stays until the reading moves on.
    LaunchedEffect(month) { open = month }
    // A renamed heading is the same mark in the same list, so the versions say what the list alone would not.
    val lines = remember(editor.bookmarkVersion, editor.contentVersion, headings, planner, outline, targets, folded, here, open, shut) {
        buildList {
            addAll(headingLines(headings, here, shut))
            if (planner != null) addAll(plannerLines(planner, month, open)) else addAll(outlineLines(outline, targets, folded, here))
        }
    }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Bookmark?>(null) }
    Column(Modifier.fillMaxSize()) {
        PanelHead(stringResource(R.string.contents), if (editor.readOnly) null else ({ RoundPlate(XnotesIcons.plus, stringResource(R.string.add_heading_here)) { adding = true } }))
        if (lines.isEmpty()) {
            EmptySheet(stringResource(R.string.no_headings), EmptyArt.PAGES)
            return@Column
        }
        val listState = rememberLazyListState()
        LaunchedEffect(planner != null, outline) {
            val at = lines.indexOfFirst { it.marked }
            if (at > 3) listState.scrollToItem(at - 3)
        }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = LIST_IN) {
            items(lines.size, key = { lines[it].key }) { i ->
                val line = lines[i]
                // A month's days belong to it, with no line between the two.
                val ground = Modifier.padding(top = if (line.at == 0 && i > 0) 12.dp else 0.dp).then(cardPiece(line.at, line.of, line = if (line.what is Days) null else 18.dp))
                when (val what = line.what) {
                    is Heading -> ContentsLine(
                        what.mark.label, what.mark.page, what.mark.level ?: 0, line.marked, ground,
                        fold = if (what.parent) what.index in shut else null,
                        onFold = { shut = if (what.index in shut) shut - what.index else shut + what.index },
                        onClick = { editor.goToPage(what.mark.page) },
                        menu = if (editor.readOnly) null else ({ HeadingMenu(editor, what.mark) { renaming = what.mark } }),
                    )
                    is PlannerContents.Entry -> {
                        val at = planner!!.entries.indexOf(what)
                        ContentsLine(
                            // Its day is the mark while the month stands open.
                            what.label, what.page, 0, line.marked && (open != at || what.days.isEmpty()), ground, strong = open == at && what.days.isNotEmpty(),
                            fold = if (what.days.isEmpty()) null else open != at,
                            onFold = { open = if (open == at) -1 else at },
                            onClick = { open = at; editor.goToPage(what.page) },
                        )
                    }
                    is Days -> DayGrid(what.entry.days, here, ground) { editor.goToPage(it) }
                    is TocRow -> ContentsLine(
                        what.entry.title, what.target, what.entry.level, line.marked, ground,
                        fold = if (what.parent) what.index in folded else null,
                        onFold = { editor.tocFolded = if (what.index in folded) folded - what.index else folded + what.index },
                        onClick = { editor.goToPage(what.target) },
                    )
                }
            }
        }
    }
    if (adding) HeadingDialog(stringResource(R.string.add_heading), "", 0, editor.pageIndex, { adding = false }) { title, level -> editor.addHeading(title, level); adding = false }
    renaming?.let { mark ->
        HeadingDialog(stringResource(R.string.rename), mark.label, null, mark.page, { renaming = null }) { title, _ -> editor.renameBookmark(mark, title); renaming = null }
    }
}

/** The index of the last of [pages] on or before [here], the later one of a tie; -1 when none is. */
private fun readingAt(pages: List<Int>, here: Int): Int {
    var best = -1
    for (i in pages.indices) if (pages[i] in 0..here && (best < 0 || pages[i] >= pages[best])) best = i
    return best
}

/** The note's own headings: a card from each heading to the next, less the subheadings under one that is [shut]. */
private fun headingLines(headings: List<Bookmark>, here: Int, shut: Set<Int>): List<Line> {
    val reading = readingAt(headings.map { it.page }, here)
    return cards(headings.indices.toList()) { headings[it].level == 0 }.flatMap { whole ->
        val top = whole.first()
        val card = if (top in shut && headings[top].level == 0) listOf(top) else whole
        // What is folded away shows on the heading that holds it.
        card.mapIndexed { n, i -> Line("h$i", Heading(i, headings[i], i == top && whole.size > 1 && headings[top].level == 0), n, card.size, i == reading || (card.size < whole.size && reading in whole)) }
    }
}

/** A planner's parts: its months in one card, the days of the [open] one under it, and what else it has in cards of their own. */
private fun plannerLines(planner: PlannerContents, reading: Int, open: Int): List<Line> {
    val entries = planner.entries
    return cards(entries.indices.toList()) { entries[it].month == null || entries.getOrNull(it - 1)?.month == null }.flatMap { card ->
        val rows = card.flatMap { i -> listOfNotNull<Pair<String, Any>>("p$i" to entries[i], if (i == open && entries[i].days.isNotEmpty()) "d$i" to Days(entries[i]) else null) }
        rows.mapIndexed { n, (key, what) -> Line(key, what, n, rows.size, reading >= 0 && what === entries[reading]) }
    }
}

/** A PDF's outline: a card from each first-level entry to the next, less what is folded away. */
private fun outlineLines(entries: List<PdfOutlineEntry>, targets: IntArray, folded: Set<Int>, here: Int): List<Line> {
    val rows = ArrayList<TocRow>()
    var shut = Int.MAX_VALUE
    for (i in entries.indices) {
        val e = entries[i]
        if (e.level > shut) continue
        shut = Int.MAX_VALUE
        val parent = (entries.getOrNull(i + 1)?.level ?: -1) > e.level
        rows += TocRow(i, e, targets.getOrElse(i) { -1 }, parent)
        if (parent && i in folded) shut = e.level
    }
    // The entry being read leads furthest on without passing the page; folded away, it shows on the row that holds it.
    val reading = readingAt(targets.asList(), here)
    val marked = if (reading < 0) -1 else rows.indexOfLast { it.index <= reading }
    return cards(rows.indices.toList()) { rows[it].entry.level == 0 }.flatMap { card ->
        card.mapIndexed { n, i -> Line("t${rows[i].index}", rows[i], n, card.size, i == marked) }
    }
}

/** [rows] cut into cards, a new one [from] each that starts one. */
private fun cards(rows: List<Int>, from: (Int) -> Boolean): List<List<Int>> {
    val out = ArrayList<ArrayList<Int>>()
    for (row in rows) if (out.isEmpty() || from(row)) out += arrayListOf(row) else out.last() += row
    return out
}

/** The deepest level that still steps in. */
private const val MAX_DEPTH = 5

/** One line: its [title], the [page] it opens (-1 for none), and a way to [fold] what lies under it. */
@Composable
private fun ContentsLine(
    title: String, page: Int, level: Int, marked: Boolean, ground: Modifier, strong: Boolean = false,
    fold: Boolean? = null, onFold: () -> Unit = {}, onClick: () -> Unit, menu: (@Composable () -> Unit)? = null,
) {
    val palette = LocalPalette.current
    val ink = when {
        marked -> palette.accentInk
        page < 0 -> palette.textFaint
        else -> palette.text
    }.toComposeColor()
    Row(
        ground.fillMaxWidth().heightIn(min = 46.dp).background(if (marked) softAccent() else Color.Transparent)
            .then(if (page >= 0) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 18.dp + 20.dp * level.coerceIn(0, MAX_DEPTH), end = if (fold == null && menu == null) 18.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PanelText(title, Modifier.weight(1f).padding(vertical = 5.dp), color = ink, weight = if (marked || strong || (menu != null && level == 0)) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2)
        if (page >= 0) PageNumber(page, Modifier.padding(start = 8.dp), if (marked) ink else palette.textDim.toComposeColor())
        if (fold != null) RowEnd(
            if (fold) XnotesIcons.chevronRight else XnotesIcons.chevronDown, stringResource(if (fold) R.string.expand_entry else R.string.collapse_entry), 17.dp,
            (if (marked) palette.accentInk else palette.textFaint).toComposeColor(), onFold,
        )
        menu?.invoke()
    }
}

/** A month's days, a week to a row; the one being read is filled. */
@Composable
private fun DayGrid(days: List<Int>, here: Int, ground: Modifier, onPick: (Int) -> Unit) {
    val palette = LocalPalette.current
    val reading = readingAt(days, here)
    Column(ground.padding(start = 10.dp, end = 10.dp, bottom = 10.dp)) {
        for (week in days.indices.chunked(7)) Row(Modifier.fillMaxWidth()) {
            for (d in week.first()..week.first() + 6) {
                val page = days.getOrNull(d)
                val on = d == reading
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (page != null) Box(
                        Modifier.size(38.dp).clip(CircleShape).background(if (on) palette.accent.toComposeColor() else Color.Transparent)
                            .then(if (page >= 0) Modifier.clickable { onPick(page) } else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        PanelText(
                            "${d + 1}", size = 16f, color = (if (on) palette.onAccent else if (page < 0) palette.textFaint else palette.text).toComposeColor(),
                            weight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

/** What can be done to a heading. */
@Composable
private fun HeadingMenu(editor: Editor, mark: Bookmark, onRename: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RowEnd(XnotesIcons.moreH, stringResource(R.string.heading_options)) { open = true }
        TileMenu(open, { open = false }, 230.dp) {
            PanelCard(padding = PaddingValues(0.dp)) {
                CardRow(stringResource(R.string.rename), XnotesIcons.edit) { open = false; onRename() }
                val under = mark.level != 0
                CardRow(stringResource(if (under) R.string.make_heading else R.string.make_subheading), XnotesIcons.contents) { open = false; editor.setHeadingLevel(mark, if (under) 0 else 1) }
            }
            PanelCard(padding = PaddingValues(0.dp)) {
                CardRow(stringResource(R.string.delete_heading), XnotesIcons.trash, danger = true) { open = false; editor.removeBookmark(mark) }
            }
        }
    }
}

/** Names a heading for [page]; with a [level] it also asks whether it stands under another. */
@Composable
private fun HeadingDialog(name: String, title: String, level: Int?, page: Int, onDismiss: () -> Unit, onDone: (String, Int) -> Unit) {
    var text by remember { mutableStateOf(title) }
    var at by remember { mutableIntStateOf(level ?: 0) }
    val done = { if (text.isNotBlank()) onDone(text.trim(), at) }
    SheetDialog(
        title = name,
        onDismiss = onDismiss,
        foot = { ConfirmButtons(stringResource(if (level == null) R.string.rename else R.string.add), onDismiss, enabled = text.isNotBlank(), onConfirm = done) },
    ) {
        DialogField(text, { text = it }, autoFocus = true, end = stringResource(R.string.page_n, page + 1), onDone = done)
        if (level != null) PanelSegmented(listOf(stringResource(R.string.heading), stringResource(R.string.subheading)), at, { at = it })
    }
}
