package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.search.SearchHit
import com.xnotes.core.search.SearchResults
import com.xnotes.core.search.SearchSnippet
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/** Search's own head in place of the tabs: its name, and a close that gives the panel its tabs back. */
@Composable
internal fun SearchHeader(editor: Editor) {
    Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PanelText(stringResource(R.string.find_in_note), Modifier.weight(1f), size = 16f, weight = FontWeight.SemiBold)
        RoundButton(XnotesIcons.close, stringResource(R.string.close_search), size = 34.dp, picture = 16.dp) { editor.closeSearch() }
    }
}

/** A round button on the panel's grey, [size] across. */
@Composable
private fun RoundButton(icon: ImageVector, description: String, size: Dp, picture: Dp, enabled: Boolean = true, shortcut: String? = null, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Tooltip(description, shortcut = shortcut) {
        Box(
            Modifier.size(size + 6.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(3.dp).background(cardFill(), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, description, tint = (if (enabled) palette.text else palette.disabled).toComposeColor(), modifier = Modifier.size(picture)) }
    }
}

/**
 * The side panel's search, opened from the toolbar: the query and how it matches, where the current
 * match stands with prev/next, then every match, a card to a page, each in a line of its context.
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
        QueryField(editor)
        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CheckPill(stringResource(R.string.whole_words), editor.searchWholeWords, tight = true, height = 32.dp) { editor.toggleSearchWholeWords() }
            CheckPill(stringResource(R.string.match_case), editor.searchMatchCase, tight = true, height = 32.dp) { editor.toggleSearchMatchCase() }
        }
        if (asked && (results!!.count > 0 || !results.done)) StepBar(editor, results)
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
    val shape = MaterialTheme.shapes.medium
    val typed = field.text.isNotEmpty()
    Row(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(44.dp).clip(shape).background(cardFill())
            .border(if (typed) 1.5.dp else 1.dp, (if (typed) palette.accent else palette.border).toComposeColor(), shape).padding(start = 12.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(XnotesIcons.search, null, tint = palette.accent.toComposeColor(), modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f).padding(start = 9.dp), contentAlignment = Alignment.CenterStart) {
            if (!typed) PanelText(stringResource(R.string.type_a_word), size = 15f, color = palette.textDim.toComposeColor())
            BasicTextField(
                value = field,
                onValueChange = {
                    field = it
                    editor.searchFor(it.text)
                },
                singleLine = true,
                textStyle = TextStyle(color = palette.text.toComposeColor(), fontSize = 15.sp),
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
                IconButton(onClick = { field = TextFieldValue(""); editor.searchFor("") }, modifier = Modifier.size(38.dp)) {
                    Icon(XnotesIcons.close, stringResource(R.string.clear_search), tint = palette.textDim.toComposeColor(), modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

/** Which match is shown out of how many, and the way to the one before and after it. */
@Composable
private fun StepBar(editor: Editor, results: SearchResults) {
    val palette = LocalPalette.current
    val any = results.count > 0
    val at = editor.searchCurrent?.let(results::indexOf)?.takeIf { it >= 0 }
    // "10000+" once a scan hit its cap.
    val total = if (results.capped) "${results.count}+" else "${results.count}"
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 7.dp, top = 6.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        if (any) {
            PanelText(if (at == null) total else stringResource(R.string.search_position, "${at + 1}", total), size = 14f, color = palette.accent.toComposeColor(), weight = FontWeight.SemiBold)
            PanelText(stringResource(R.string.search_results), Modifier.weight(1f).padding(start = 7.dp), size = 13f, color = palette.textDim.toComposeColor())
        } else {
            PanelText(stringResource(R.string.searching), Modifier.weight(1f), size = 13f, color = palette.textDim.toComposeColor())
        }
        RoundButton(XnotesIcons.chevronUp, stringResource(R.string.previous_match), 32.dp, 17.dp, any, Keys.PREV_MATCH) { editor.searchStep(forward = false) }
        RoundButton(XnotesIcons.chevronDown, stringResource(R.string.next_match), 32.dp, 17.dp, any, Keys.NEXT_MATCH) { editor.searchStep(forward = true) }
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

/** A row of the matches: a page's name over its matches (null [hit]), or one of them; [at] of the [of] in the page's card. */
private class MatchLine(val page: Int, val hit: SearchHit?, val at: Int, val of: Int)

@Composable
private fun MatchList(editor: Editor, results: SearchResults, onPick: () -> Unit) {
    val current = editor.searchCurrent
    val rows = remember(results) {
        ArrayList<MatchLine>(results.count + results.pagesWithHits.size).apply {
            for (p in results.pagesWithHits) {
                val hits = results.hitsOn(p)
                add(MatchLine(p, null, 0, hits.size + 1))
                hits.forEachIndexed { i, hit -> add(MatchLine(p, hit, i + 1, hits.size + 1)) }
            }
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(current) {
        val i = if (current == null) -1 else rows.indexOfFirst { it.hit === current }
        if (i >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == i }) listState.scrollToItem((i - 1).coerceAtLeast(0))
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
        items(rows.size, key = { rowKey(rows[it]) }) { k ->
            val row = rows[k]
            val ground = Modifier.padding(top = if (row.at == 0) 8.dp else 0.dp).then(cardPiece(row.at, row.of))
                .padding(start = 6.dp, end = 6.dp, top = if (row.at == 0) 8.dp else 0.dp, bottom = if (row.at == row.of - 1) 6.dp else 0.dp)
            val hit = row.hit
            if (hit == null) {
                PanelText(
                    stringResource(R.string.page_n, row.page + 1), ground.fillMaxWidth().padding(start = 7.dp, bottom = 3.dp),
                    size = 12f, color = LocalPalette.current.textDim.toComposeColor(), weight = FontWeight.Medium,
                )
            } else {
                MatchRow(hit, hit === current, ground) {
                    onPick()
                    editor.showSearchHit(hit)
                }
            }
        }
    }
}

private fun rowKey(row: MatchLine): Any = row.hit?.let { "h${it.page}:${it.target}:${it.start}" } ?: "p${row.page}"

@Composable
private fun MatchRow(hit: SearchHit, current: Boolean, ground: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val text = remember(hit, accent) {
        val s = SearchSnippet.of(hit)
        buildAnnotatedString {
            append(s.text)
            addStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold, background = accent.copy(alpha = 0.14f)), s.matchStart, s.matchEnd)
        }
    }
    Text(
        text,
        color = palette.text.toComposeColor(),
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = ground
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(if (current) softAccent() else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp),
    )
}
