package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.search.SearchHit
import com.xnotes.core.search.SearchResults
import com.xnotes.core.search.SearchSnippet
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.LocalUiFamily
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor

/**
 * The side panel's search, opened from the toolbar, its name and a close in place of the tabs: the query, where the
 * current match stands with prev/next and how it matches, then every match, a card to a page, each in a line of its context.
 * The search session lives exactly as long as it is on screen.
 */
@Composable
internal fun SearchTab(editor: Editor) {
    DisposableEffect(editor) {
        editor.openSearchSession()
        onDispose { editor.closeSearchSession() }
    }
    val focusManager = LocalFocusManager.current
    val results = editor.searchResults
    val asked = editor.searchQuery.isNotBlank() && results != null
    Column(Modifier.fillMaxSize()) {
        PanelHead(stringResource(R.string.find_in_note)) { RoundPlate(XnotesIcons.close, stringResource(R.string.close_search)) { editor.closeSearch() } }
        QueryField(editor)
        if (asked) StepBar(editor, results!!)
        Progress(results)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                !asked -> EmptySheet(stringResource(R.string.type_to_search), EmptyArt.SEARCH)
                results!!.count == 0 -> if (results.done) EmptySheet(stringResource(R.string.no_matches), EmptyArt.SEARCH)
                else -> MatchList(editor, results) { focusManager.clearFocus() }
            }
        }
    }
}

@Composable
private fun QueryField(editor: Editor) {
    val palette = LocalPalette.current
    val focus = remember { FocusRequester() }
    // The last query comes back selected, so typing replaces it.
    var field by remember { mutableStateOf(TextFieldValue(editor.searchQuery, TextRange(0, editor.searchQuery.length))) }
    LaunchedEffect(editor.searchFocusTick) {
        runCatching { focus.requestFocus() }
        field = field.copy(selection = TextRange(0, field.text.length))
    }
    DisposableEffect(editor) { onDispose { editor.panelFieldFocused = false } }
    val typed = field.text.isNotEmpty()
    Row(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(44.dp).clip(MaterialTheme.shapes.medium).background(panelColors().well).padding(start = 14.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(XnotesIcons.search, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(19.dp))
        Box(Modifier.weight(1f).padding(start = 9.dp), contentAlignment = Alignment.CenterStart) {
            if (!typed) PanelText(stringResource(R.string.type_a_word), color = palette.textFaint.toComposeColor())
            BasicTextField(
                value = field,
                onValueChange = {
                    field = it
                    editor.searchFor(it.text)
                },
                singleLine = true,
                textStyle = TextStyle(fontFamily = LocalUiFamily.current, color = palette.text.toComposeColor(), fontSize = ROW_TEXT),
                cursorBrush = SolidColor(palette.accent.toComposeColor()),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { editor.searchStep(forward = true) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .onFocusChanged { editor.panelFieldFocused = it.isFocused }
                    .onPreviewKeyEvent { e ->
                        // A keyboard's Enter steps on, Shift+Enter back.
                        if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                            editor.searchStep(forward = !e.isShiftPressed)
                            true
                        } else {
                            false
                        }
                    },
            )
        }
        if (typed) {
            Tooltip(stringResource(R.string.clear_search)) {
                IconButton(onClick = { field = TextFieldValue(""); editor.searchFor("") }, modifier = Modifier.size(40.dp)) {
                    Box(Modifier.size(20.dp).background(palette.textFaint.toComposeColor(), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(XnotesIcons.close, stringResource(R.string.clear_search), tint = palette.sheet.toComposeColor(), modifier = Modifier.size(11.dp))
                    }
                }
            }
        }
    }
}

/** Which match is shown out of how many, the way to the one before and after it, and how the words are to match. */
@Composable
private fun StepBar(editor: Editor, results: SearchResults) {
    val palette = LocalPalette.current
    val any = results.count > 0
    val at = editor.searchCurrent?.let(results::indexOf)?.takeIf { it >= 0 }
    // "10000+" once a scan hit its cap.
    val total = if (results.capped) "${results.count}+" else "${results.count}"
    var asking by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 26.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val count = if (at == null) total else stringResource(R.string.search_position, "${at + 1}", total)
        PanelText(
            if (any || results.done) "$count ${stringResource(R.string.search_results)}" else stringResource(R.string.searching),
            Modifier.weight(1f), size = 15f, color = palette.textDim.toComposeColor(),
        )
        PlainButton(XnotesIcons.chevronUp, stringResource(R.string.previous_match), any, Keys.PREV_MATCH) { editor.searchStep(forward = false) }
        PlainButton(XnotesIcons.chevronDown, stringResource(R.string.next_match), any, Keys.NEXT_MATCH) { editor.searchStep(forward = true) }
        Box {
            PlainButton(XnotesIcons.moreH, stringResource(R.string.search_options)) { asking = true }
            TileMenu(asking, { asking = false }, 260.dp) {
                PanelCard(padding = PaddingValues(0.dp)) {
                    DropdownMenuItem({ PanelText(stringResource(R.string.whole_words)) }, { asking = false; editor.toggleSearchWholeWords() }, selected = editor.searchWholeWords)
                    DropdownMenuItem({ PanelText(stringResource(R.string.match_case)) }, { asking = false; editor.toggleSearchMatchCase() }, selected = editor.searchMatchCase)
                }
            }
        }
    }
}

/** A round button with no ground of its own. */
@Composable
private fun PlainButton(icon: ImageVector, description: String, enabled: Boolean = true, shortcut: String? = null, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Tooltip(description, shortcut = shortcut) {
        IconButton(onClick = onClick, modifier = Modifier.size(44.dp), enabled = enabled) {
            Icon(icon, description, tint = (if (enabled) palette.text else palette.textFaint).toComposeColor(), modifier = Modifier.size(22.dp))
        }
    }
}

/** How far a scan has read the PDF; the room stays when there is nothing to show, so the list never jumps. */
@Composable
private fun Progress(results: SearchResults?) {
    val palette = LocalPalette.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(2.dp)) {
        if (results != null && !results.done && results.toRead > 0) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(palette.border.toComposeColor()))
            Box(
                Modifier
                    .fillMaxWidth(results.read.toFloat() / results.toRead)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(palette.accent.toComposeColor()),
            )
        }
    }
}

/** A row of the matches: a page's name over its card (null [hit]), or a match, [at] of the [of] in the card. */
private class MatchLine(val page: Int, val hit: SearchHit?, val at: Int, val of: Int)

@Composable
private fun MatchList(editor: Editor, results: SearchResults, onPick: () -> Unit) {
    val current = editor.searchCurrent
    val rows = remember(results) {
        ArrayList<MatchLine>(results.count + results.pagesWithHits.size).apply {
            for (p in results.pagesWithHits) {
                val hits = results.hitsOn(p)
                add(MatchLine(p, null, 0, 0))
                hits.forEachIndexed { i, hit -> add(MatchLine(p, hit, i, hits.size)) }
            }
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(current) {
        val i = if (current == null) -1 else rows.indexOfFirst { it.hit === current }
        if (i >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == i }) listState.scrollToItem((i - 1).coerceAtLeast(0))
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = LIST_IN) {
        items(rows.size, key = { rowKey(rows[it]) }) { k ->
            val row = rows[k]
            val hit = row.hit
            if (hit == null) {
                PanelText(
                    stringResource(R.string.page_n, row.page + 1), Modifier.fillMaxWidth().padding(start = PLATE_IN, top = if (k == 0) 8.dp else 14.dp, bottom = 5.dp),
                    size = 15f, color = LocalPalette.current.textDim.toComposeColor(), weight = FontWeight.SemiBold,
                )
            } else {
                MatchRow(hit, cardPiece(row.at, row.of, line = PLATE_IN, end = PLATE_IN, wash = hit === current)) {
                    onPick()
                    editor.showSearchHit(hit)
                }
            }
        }
    }
}

private fun rowKey(row: MatchLine): Any = row.hit?.let { "h${it.page}:${it.target}:${it.start}" } ?: "p${row.page}"

/** One match in a line of its context, the match itself over a yellow mark. */
@Composable
private fun MatchRow(hit: SearchHit, ground: Modifier, onClick: () -> Unit) {
    val snippet = remember(hit) { SearchSnippet.of(hit) }
    val mark = if (LocalPalette.current.isDark) MARK_DARK else MARK
    var laid by remember(hit) { mutableStateOf<TextLayoutResult?>(null) }
    Box(ground.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = onClick).padding(horizontal = PLATE_IN, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
        Text(
            snippet.text,
            color = LocalPalette.current.text.toComposeColor(),
            fontSize = 16.sp,
            letterSpacing = 0.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { laid = it },
            modifier = Modifier.drawBehind {
                val text = laid ?: return@drawBehind
                val last = text.getLineEnd(text.lineCount - 1, visibleEnd = true)
                val from = snippet.matchStart.coerceIn(0, last)
                val to = snippet.matchEnd.coerceIn(from, last)
                if (from == to) return@drawBehind
                val out = 2.dp.toPx()
                for (line in text.getLineForOffset(from)..text.getLineForOffset(to - 1)) {
                    val a = text.getHorizontalPosition(maxOf(from, text.getLineStart(line)), true)
                    val b = text.getHorizontalPosition(minOf(to, text.getLineEnd(line, visibleEnd = true)), true)
                    drawRoundRect(mark, Offset(minOf(a, b) - out, text.getLineTop(line)), Size(kotlin.math.abs(b - a) + 2 * out, text.getLineBottom(line) - text.getLineTop(line)), CornerRadius(4.dp.toPx()))
                }
            },
        )
    }
}

/** The marker over a match. */
private val MARK = Color(0x80F2C522)
private val MARK_DARK = Color(0x66F2C522)
