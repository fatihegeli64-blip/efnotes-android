package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Bookmark
import com.xnotes.core.util.PlannerContents
import com.xnotes.platform.PdfOutlineEntry
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/** A line of the Contents tab. Lines make up cards: this one is [at] of the [of] in its own. */
private class Line(val key: String, val what: Any, val at: Int, val of: Int, val marked: Boolean)

/** The days of a planner's month, under its line. */
private class Days(val entry: PlannerContents.Entry)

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
    // The month being read opens; another one opened stays until the reading moves on.
    LaunchedEffect(month) { open = month }
    // A renamed heading is the same mark in the same list, so the versions say what the list alone would not.
    val lines = remember(editor.bookmarkVersion, editor.contentVersion, headings, planner, outline, targets, folded, here, open) {
        buildList {
            addAll(headingLines(headings, here))
            if (planner != null) addAll(plannerLines(planner, month, open)) else addAll(outlineLines(outline, targets, folded, here))
        }
    }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Bookmark?>(null) }
    Column(Modifier.fillMaxSize()) {
        if (!editor.readOnly && (headings.isNotEmpty() || (planner == null && outline.isEmpty()))) PanelAdd(stringResource(R.string.add_heading_here)) { adding = true }
        if (lines.isEmpty()) {
            EmptySheet(stringResource(R.string.no_headings), EmptyArt.PAGES)
            return@Column
        }
        val listState = rememberLazyListState()
        LaunchedEffect(planner != null, outline) {
            val at = lines.indexOfFirst { it.marked }
            if (at > 3) listState.scrollToItem(at - 3)
        }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 12.dp)) {
            items(lines.size, key = { lines[it].key }) { i ->
                val line = lines[i]
                val ground = Modifier.padding(top = if (line.at == 0) 8.dp else 0.dp).then(cardPiece(line.at, line.of))
                    .padding(start = 4.dp, end = 4.dp, top = if (line.at == 0) 4.dp else 0.dp, bottom = if (line.at == line.of - 1) 4.dp else 0.dp)
                when (val what = line.what) {
                    is Bookmark -> ContentsLine(what.label, what.page, what.level ?: 0, line.marked, ground, onClick = { editor.goToPage(what.page) }) {
                        if (!editor.readOnly) HeadingMenu(editor, what) { renaming = what }
                    }
                    is PlannerContents.Entry -> {
                        val at = planner!!.entries.indexOf(what)
                        ContentsLine(
                            what.label, what.page, 0, line.marked, ground,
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

/** The note's own headings: a card from each heading to the next. */
private fun headingLines(headings: List<Bookmark>, here: Int): List<Line> {
    val reading = readingAt(headings.map { it.page }, here)
    return cards(headings.indices.toList()) { headings[it].level == 0 }.flatMap { card ->
        card.mapIndexed { n, i -> Line("h$i", headings[i], n, card.size, i == reading) }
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
    title: String, page: Int, level: Int, marked: Boolean, ground: Modifier,
    fold: Boolean? = null, onFold: () -> Unit = {}, onClick: () -> Unit, menu: @Composable () -> Unit = {},
) {
    val palette = LocalPalette.current
    val depth = level.coerceIn(0, MAX_DEPTH)
    val top = depth == 0
    val ink = when {
        marked -> palette.accent
        page < 0 -> palette.textDim
        else -> palette.text
    }.toComposeColor()
    Row(
        ground.fillMaxWidth().heightIn(min = if (top) 44.dp else 38.dp).clip(MaterialTheme.shapes.small)
            .background(if (marked) softAccent() else Color.Transparent)
            .then(if (page >= 0) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = if (top) 10.dp else 24.dp + 14.dp * (depth - 1), end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!top) {
            Box(Modifier.size(6.dp).background(if (marked) palette.accent.toComposeColor() else palette.border.toComposeColor(), CircleShape))
            Spacer(Modifier.width(11.dp))
        }
        PanelText(
            title, Modifier.weight(1f).padding(vertical = 6.dp), size = if (top) 14.5f else 13.5f, color = ink,
            weight = if (marked) FontWeight.SemiBold else if (top) FontWeight.Medium else FontWeight.Normal, maxLines = 2,
        )
        if (page >= 0) PanelText(
            "${page + 1}", Modifier.padding(start = 8.dp, end = if (fold == null) 8.dp else 0.dp), size = 13f,
            color = (if (marked) palette.accent else palette.textDim).toComposeColor(), weight = if (marked) FontWeight.SemiBold else FontWeight.Medium,
        )
        if (fold != null) {
            val says = stringResource(if (fold) R.string.expand_entry else R.string.collapse_entry)
            Box(Modifier.size(34.dp, 38.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onFold).semantics { contentDescription = says }, contentAlignment = Alignment.Center) {
                Icon(if (fold) XnotesIcons.chevronRight else XnotesIcons.chevronDown, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(16.dp))
            }
        }
        menu()
    }
}

/** A month's days, a week to a row; the one being read is filled. */
@Composable
private fun DayGrid(days: List<Int>, here: Int, ground: Modifier, onPick: (Int) -> Unit) {
    val palette = LocalPalette.current
    val reading = readingAt(days, here)
    Column(ground.padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 6.dp)) {
        for (week in days.indices.chunked(7)) Row(Modifier.fillMaxWidth()) {
            for (d in week.first()..week.first() + 6) {
                val page = days.getOrNull(d)
                val on = d == reading
                Box(
                    Modifier.weight(1f).height(33.dp).clip(CircleShape)
                        .then(if (page != null && page >= 0) Modifier.clickable { onPick(page) } else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    if (page == null) return@Box
                    if (on) Box(Modifier.size(29.dp).background(palette.accent.toComposeColor(), CircleShape))
                    PanelText(
                        "${d + 1}", size = 13f, color = (if (on) palette.onAccent else if (page < 0) palette.disabled else palette.text).toComposeColor(),
                        weight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** What can be done to a heading. */
@Composable
private fun HeadingMenu(editor: Editor, mark: Bookmark, onRename: () -> Unit) {
    val palette = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    val says = stringResource(R.string.heading_options)
    Box {
        Box(Modifier.size(34.dp, 38.dp).clip(CircleShape).clickable(role = Role.Button) { open = true }.semantics { contentDescription = says }, contentAlignment = Alignment.Center) {
            Icon(XnotesIcons.more, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(16.dp))
        }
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
