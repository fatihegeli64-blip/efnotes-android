package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.LocalUiFamily
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/*
 * The rows a page of the settings is built from: a label on the left, and the one control that sets it at the
 * end. A page is a list of [PrefGroup]s, so the search can show any single row.
 */

/** What the search field holds, so a row can light the words that matched. */
internal val LocalPrefQuery = compositionLocalOf { "" }

/** Whether the page is as narrow as a phone. */
internal val LocalPrefNarrow = compositionLocalOf { false }

/** The most room a row's value takes, so its label is never squeezed out. */
@Composable
internal fun prefFieldWidth(): Dp = if (LocalPrefNarrow.current) 150.dp else 200.dp

/**
 * One setting: what the search matches it by, and the [row] that sets it. [words] are the names of its
 * choices, which the search finds it by too.
 */
internal class PrefItem(
    val title: String,
    val words: String? = null,
    val searchable: Boolean = true,
    val row: @Composable () -> Unit,
) {
    fun matches(query: String): Boolean = searchable && (title.contains(query, ignoreCase = true) || words?.contains(query, ignoreCase = true) == true)
}

/** A card of [items] under an optional [caption], [foot] the quiet words under it; [bare], its one item is no card. */
internal class PrefGroup(
    val items: List<PrefItem>,
    val caption: String? = null,
    val foot: String? = null,
    val bare: Boolean = false,
    /** The page's [Part] it is set up in; only a page too heavy for a single frame has more than the one. */
    val part: Int = 0,
)

/**
 * How many parts of a page that is opening stand so far. They are set up a frame apart while the page is still all
 * but unseen, so no single frame has the whole of it to do and holds the screen still; a page [whole] has them all.
 */
internal class PageParts(whole: Boolean) {
    var up by mutableIntStateOf(if (whole) ALL else 1)
    val whole: Boolean get() = up == ALL
    fun finish() { up = ALL }

    private companion object { const val ALL = Int.MAX_VALUE }
}

internal val LocalPageParts = staticCompositionLocalOf { PageParts(whole = true) }

/** The [n]th part of a page, counted from 0, once it is its turn. */
@Composable
internal fun Part(n: Int, content: @Composable () -> Unit) {
    val parts = LocalPageParts.current
    val up by remember(parts, n) { derivedStateOf { parts.up > n } }
    if (up) content()
}

/** The last [Part] any of these is set up in. */
internal val List<PrefGroup>.lastPart: Int get() = maxOfOrNull { it.part } ?: 0

/** [groups] down a page: a caption over each card that has one. */
@Composable
internal fun PrefGroups(groups: List<PrefGroup>) {
    val at = groups.indexOfFirst { it.items.isNotEmpty() }
    groups.forEachIndexed { i, g -> if (g.items.isNotEmpty()) Part(g.part) { GroupCard(g, first = i == at) } }
}

@Composable
private fun GroupCard(g: PrefGroup, first: Boolean) {
    if (g.caption != null) PrefCaption(g.caption, top = if (first) 4.dp else 22.dp)
    else if (!first) Spacer(Modifier.height(16.dp))
    if (g.bare) g.items.forEach { it.row() } else PrefCard(g.items)
    if (g.foot != null) PrefFoot(g.foot)
}

/** A card of rows, a hairline between each. */
@Composable
internal fun PrefCard(items: List<PrefItem>) {
    if (items.isEmpty()) return
    PanelCard(padding = PaddingValues(0.dp)) {
        items.forEachIndexed { i, item ->
            if (i > 0) CardDivider(ROW_IN)
            item.row()
        }
    }
}

/** The quiet heading over a card; a link when [onClick] is given. */
@Composable
internal fun PrefCaption(text: String, top: Dp = 22.dp, onClick: (() -> Unit)? = null) {
    Text(
        text,
        color = LocalPalette.current.textDim.toComposeColor(),
        fontSize = CAPTION_TEXT,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = ROW_IN, end = ROW_IN, top = top, bottom = 8.dp)
            .then(if (onClick == null) Modifier else Modifier.clip(MaterialTheme.shapes.extraSmall).clickable(role = Role.Button, onClick = onClick)),
    )
}

/** The quiet words under a card that say what one of its rows does. */
@Composable
internal fun PrefFoot(text: String) = Text(
    text, color = LocalPalette.current.textDim.toComposeColor(), fontSize = NOTE_TEXT, lineHeight = 18.sp, letterSpacing = 0.sp,
    modifier = Modifier.fillMaxWidth().padding(start = ROW_IN, end = ROW_IN, top = 8.dp),
)

/** A page's title in the middle of its head, Back before it where there is a page to go back to, and after it the word that puts back what the page holds ([onReset]) or what else stands there ([trailing]). */
@Composable
internal fun PrefPageTitle(title: String, onBack: (() -> Unit)? = null, onReset: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    Box(Modifier.padding(horizontal = PAGE_IN)) {
        ScreenHeader(
            title,
            leading = onBack?.let { { HeaderButton(XnotesIcons.chevronLeft, stringResource(R.string.back), onClick = it) } },
            // Its word ends where the cards do: the touch round it reaches past them.
            trailing = onReset?.let { { Box(Modifier.offset(x = 8.dp)) { ResetChip(title, onReset = it) } } } ?: trailing?.let { { it() } },
        )
    }
}

/** [text] with every match of the search lit in the accent. */
@Composable
private fun lit(text: String): AnnotatedString {
    val query = LocalPrefQuery.current.trim()
    if (query.isEmpty()) return AnnotatedString(text)
    val accent = LocalPalette.current.accentInk.toComposeColor()
    return buildAnnotatedString {
        append(text)
        var from = 0
        while (true) {
            val at = text.indexOf(query, from, ignoreCase = true)
            if (at < 0) break
            addStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold), at, at + query.length)
            from = at + query.length
        }
    }
}

/** A row's title. */
@Composable
internal fun PrefLabel(title: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val palette = LocalPalette.current
    Text(
        lit(title), modifier.padding(end = 12.dp),
        color = (if (enabled) palette.text else palette.textFaint).toComposeColor(), fontSize = ROW_TEXT, lineHeight = 22.sp, letterSpacing = 0.sp,
    )
}

/** What a row is set to, quiet at its end. */
@Composable
internal fun PrefValue(text: String, modifier: Modifier = Modifier) =
    PanelText(text, modifier.widthIn(max = prefFieldWidth()), color = LocalPalette.current.textDim.toComposeColor())

/** The frame of a row: its label, and its control at the end. */
@Composable
internal fun PrefRow(
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    enabled: Boolean = true,
    /** How a row that [switches] stands; [onClick] flips it. */
    checked: Boolean? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_MIN)
            .then(
                when {
                    onClick == null -> Modifier
                    checked != null -> Modifier.switches(checked, enabled) { onClick() }
                    else -> Modifier.clickable(enabled = enabled, role = role, onClick = onClick)
                },
            )
            .padding(horizontal = ROW_IN, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** What a row is set to, which a tap opens the [items] to choose from over, their end in line with its own. */
@Composable
internal fun PrefField(
    value: String,
    modifier: Modifier = Modifier.widthIn(max = prefFieldWidth()),
    enabled: Boolean = true,
    listWidth: Dp = 250.dp,
    leading: (@Composable () -> Unit)? = null,
    items: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var width by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val list = maxOf(listWidth, width)
    // The field's own margin stands out past the row's, so its arrows end where a switch does.
    Box(Modifier.offset(x = PICKER_IN).then(modifier).onSizeChanged { width = with(density) { it.width.toDp() } }, contentAlignment = Alignment.CenterEnd) {
        PickerField(value, open, Modifier, enabled = enabled, leading = leading) { open = !open }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.width(list),
            offset = DpOffset(width - list + PICKER_IN, 2.dp),
        ) { items { open = false } }
    }
}

/** What is typed at a row's end; [suffix] trails the text. */
@Composable
internal fun PrefTextInput(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    suffix: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val palette = LocalPalette.current
    val dim = palette.textDim.toComposeColor()
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.height(40.dp).clip(MaterialTheme.shapes.small).background(chosenWash(focused)).padding(horizontal = PICKER_IN),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (value.isEmpty() && placeholder != null) PanelText(placeholder, color = dim)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = LocalUiFamily.current, color = (if (focused) palette.text else palette.textDim).toComposeColor(), fontSize = ROW_TEXT, letterSpacing = 0.sp, textAlign = TextAlign.End),
                cursorBrush = SolidColor(palette.accent.toComposeColor()),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            )
        }
        if (suffix != null) PanelText(suffix, Modifier.padding(start = 6.dp), color = dim)
    }
}

/** A field for one of [options]. */
@Composable
internal fun <T> ChoiceField(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier.widthIn(max = prefFieldWidth()), enabled: Boolean = true, onSelect: (T) -> Unit) {
    val value = options.firstOrNull { it.first == selected }?.second ?: ""
    PrefField(value, modifier, enabled) { close ->
        options.forEach { (option, label) ->
            ChoiceMenuItem(option == selected, onClick = { close(); if (option != selected) onSelect(option) }) { fg -> Text(label, color = fg) }
        }
    }
}

/** A switch row. */
internal fun switchItem(title: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) = PrefItem(title) {
    PrefRow(onClick = { onChange(!checked) }, enabled = enabled, checked = checked) {
        PrefLabel(title, Modifier.weight(1f), enabled)
        RowSwitch(checked, enabled)
    }
}

/** A row choosing one of [options]; search finds it as [about] too, where its title alone leaves out whose it is. */
internal fun <T> choiceItem(title: String, options: List<Pair<T, String>>, selected: T, about: String? = null, onSelect: (T) -> Unit) =
    PrefItem(title, words = (listOfNotNull(about) + options.map { it.second }).joinToString(" ")) {
        PrefRow {
            PrefLabel(title, Modifier.weight(1f))
            ChoiceField(options, selected, onSelect = onSelect)
        }
    }

/** A row choosing one of two or three [options] on segments [width] across. */
internal fun <T> segmentItem(title: String, options: List<Pair<T, String>>, selected: T, width: Dp = 190.dp, onSelect: (T) -> Unit) =
    PrefItem(title, words = options.joinToString(" ") { it.second }) {
        PrefRow {
            PrefLabel(title, Modifier.weight(1f))
            Box(Modifier.width(width)) { PanelSegmented(options.map { it.second }, options.indexOfFirst { it.first == selected }, { onSelect(options[it].first) }, height = 36.dp, slide = false) }
        }
    }

/** A row with any [control] at its end. */
internal fun controlItem(title: String, words: String? = null, control: @Composable RowScope.() -> Unit) = PrefItem(title, words) {
    PrefRow {
        PrefLabel(title, Modifier.weight(1f))
        control()
    }
}

/** A row that says how something stands, with nothing to set. */
internal fun valueItem(title: String, value: String) = controlItem(title) { PrefValue(value) }

/** A slider row: the label, [value] in words at its end, and the track under both. It lands on whole steps when given [steps]. */
internal fun sliderItem(
    title: String,
    value: String,
    position: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit,
) = PrefItem(title) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ROW_IN).padding(top = 12.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrefLabel(title, Modifier.weight(1f))
            PanelText(value, color = LocalPalette.current.textDim.toComposeColor())
        }
        Slider(
            value = position.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            modifier = Modifier.fillMaxWidth().height(36.dp).semantics { contentDescription = title },
        )
    }
}

/** A row that opens a page, what it is set to before its arrow. */
internal fun navItem(title: String, value: String? = null, lead: (@Composable () -> Unit)? = null, onClick: () -> Unit) = PrefItem(title, words = value) {
    PrefRow(onClick = onClick, role = Role.Button) {
        lead?.invoke()
        PrefLabel(title, Modifier.weight(1f))
        if (value != null) PrefValue(value, Modifier.padding(end = 6.dp))
        RowArrow()
    }
}

/** A row that says what it does in the accent, or in red when that cannot be undone, and does it. */
internal fun actionItem(title: String, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) = PrefItem(title) {
    val palette = LocalPalette.current
    PrefRow(onClick = onClick, role = Role.Button, enabled = enabled) {
        PanelText(title, color = (if (!enabled) palette.textFaint else if (danger) palette.danger else palette.accentInk).toComposeColor(), maxLines = 2)
    }
}

/** One of a few a card lists, ticked while it is [on]: the only one that is, or, with [several], one of them. */
internal fun tickItem(title: String, on: Boolean, icon: ImageVector? = null, several: Boolean = false, onClick: () -> Unit) = PrefItem(title) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = ROW_MIN)
            .then(if (several) Modifier.toggleable(on, role = Role.Checkbox) { onClick() } else Modifier.selectable(on, role = Role.RadioButton, onClick = onClick))
            .padding(horizontal = ROW_IN, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = navInk(), modifier = Modifier.padding(end = 14.dp).size(22.dp))
        PrefLabel(title, Modifier.weight(1f))
        ChosenTick(on)
    }
}
