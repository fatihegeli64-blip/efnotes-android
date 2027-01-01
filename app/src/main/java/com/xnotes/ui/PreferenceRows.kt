package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor

/*
 * The rows Preferences pages are built from: a label on the left, and the setting's one control in
 * a column down the right edge. A page is a list of [PrefGroup]s so search can show any single row.
 */

/** What the search field holds, so a row can light the words that matched. */
internal val LocalPrefQuery = compositionLocalOf { "" }

/** Whether the page is too narrow for a label beside a slider or two fields. */
internal val LocalPrefNarrow = compositionLocalOf { false }

/** The most room a row's value takes, so its label is never squeezed out. */
@Composable
internal fun prefFieldWidth(): Dp = if (LocalPrefNarrow.current) 150.dp else 220.dp

/**
 * One setting: what search matches it by, and the [row] that sets it. [words] are the names of its
 * choices, which search finds it by too, and [inset] where the hairline over the row starts.
 */
internal class PrefItem(
    val title: String,
    val desc: String? = null,
    val searchable: Boolean = true,
    val words: String? = null,
    val inset: Dp = ROW_IN,
    val row: @Composable () -> Unit,
) {
    fun matches(query: String): Boolean =
        searchable && listOf(title, desc, words).any { it?.contains(query, ignoreCase = true) == true }
}

/** Where a row's hairline starts: under its words, past the icon that leads them. */
private fun insetOf(icon: ImageVector?): Dp = if (icon != null) ICON_ROW_INSET else ROW_IN

/**
 * A card of [items] under an optional [caption], [hint] at the caption's end; [head] is a table's column
 * headings. A page with more to show than rows draws the group as [body], on a card unless [bare], and
 * search still finds each setting among the [items].
 */
internal class PrefGroup(
    val items: List<PrefItem>,
    val caption: String? = null,
    val info: String? = null,
    val hint: String? = null,
    /** Whether [hint] is short enough to stand beside the caption on a narrow page too. */
    val hintFits: Boolean = false,
    val head: (@Composable () -> Unit)? = null,
    val bare: Boolean = false,
    /** How far it stands from the group over it. */
    val top: Dp = 16.dp,
    /** The page's [Part] it is set up in; only a page too heavy for a single frame has more than the one. */
    val part: Int = 0,
    val body: (@Composable () -> Unit)? = null,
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
    if (g.caption != null) PrefCaption(g.caption, g.info, g.hint.takeIf { g.hintFits || !LocalPrefNarrow.current }, top = if (first) 4.dp else 22.dp)
    else Spacer(Modifier.height(if (first) 0.dp else g.top))
    when {
        g.body == null -> PrefCard(g.items, g.head)
        g.bare -> g.body.invoke()
        else -> PanelCard(padding = PaddingValues(0.dp)) { g.body.invoke() }
    }
}

/** A card of rows, a hairline between each. */
@Composable
internal fun PrefCard(items: List<PrefItem>, head: (@Composable () -> Unit)? = null) {
    if (items.isEmpty()) return
    PanelCard(padding = PaddingValues(0.dp)) {
        head?.invoke()
        items.forEachIndexed { i, item ->
            if (i > 0 || head != null) CardDivider(item.inset)
            item.row()
        }
    }
}

/** The quiet heading over a card, a few words about it at its end; a link when [onClick] is given. */
@Composable
internal fun PrefCaption(text: String, info: String? = null, hint: String? = null, top: Dp = 22.dp, onClick: (() -> Unit)? = null) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(start = ROW_IN, end = ROW_IN, top = top, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = palette.textDim.toComposeColor(),
            fontSize = CAPTION_TEXT,
            letterSpacing = 0.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = if (onClick == null) Modifier else Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .clickable(role = Role.Button, onClick = onClick),
        )
        if (info != null) InfoButton(text, info)
        if (hint != null) {
            Spacer(Modifier.weight(1f))
            Text(hint, color = palette.textDim.toComposeColor(), fontSize = CAPTION_TEXT, letterSpacing = 0.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

/** The quiet words under a card that say what one of its rows does. */
@Composable
internal fun PrefFoot(text: String) = Text(
    text, color = LocalPalette.current.textDim.toComposeColor(), fontSize = NOTE_TEXT, lineHeight = 18.sp, letterSpacing = 0.sp,
    modifier = Modifier.fillMaxWidth().padding(start = ROW_IN, end = ROW_IN, top = 8.dp),
)

/** A page's title in the middle of its head, Back before it when it was opened over another, and after it the word that puts back what the page holds ([onReset]). */
@Composable
internal fun PrefPageTitle(title: String, onBack: (() -> Unit)? = null, info: String? = null, onReset: (() -> Unit)? = null) {
    ScreenHeader(
        title,
        leading = onBack?.let { { HeaderButton(XnotesIcons.chevronLeft, stringResource(R.string.back), onClick = it) } },
        beside = info?.let { { InfoButton(title, it) } },
        trailing = onReset?.let { { ResetChip(title, onReset = it) } },
    )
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

/** A row's title, the (i) after it, and the line under it that says what it does. */
@Composable
internal fun PrefLabel(title: String, desc: String? = null, info: String? = null, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Column(modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                lit(title),
                color = (if (enabled) palette.text else palette.textFaint).toComposeColor(),
                fontSize = ROW_TEXT,
                lineHeight = 22.sp,
                letterSpacing = 0.sp,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (info != null) InfoButton(title, info)
        }
        if (desc != null) Text(lit(desc), color = palette.textDim.toComposeColor(), fontSize = NOTE_TEXT, lineHeight = 17.sp, letterSpacing = 0.sp)
    }
}

/** The frame of a row: its [icon], its label, and its control at the end. */
@Composable
internal fun PrefRow(
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    enabled: Boolean = true,
    icon: ImageVector? = null,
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
    ) {
        if (icon != null) {
            IconTile(icon, enabled = enabled)
            Spacer(Modifier.width(14.dp))
        }
        content()
    }
}

/**
 * The (i) after a label: a tap opens [text], the longer story of [about]. It lays out a line tall
 * and draws its round target over the row's padding, so it never makes a row taller.
 */
@Composable
internal fun InfoButton(about: String, text: String) {
    val palette = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    val label = stringResource(R.string.pref_about, about)
    Box(
        Modifier.layout { measurable, constraints ->
            val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            val h = 20.dp.roundToPx()
            layout(p.width, h) { p.place(0, (h - p.height) / 2) }
        },
    ) {
        Box(
            Modifier
                .padding(start = 2.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(if (open) panelColors().raised else Color.Transparent)
                .clickable(role = Role.Button) { open = true }
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(XnotesIcons.info, null, tint = (if (open) palette.accent else palette.textDim).toComposeColor(), modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.width(340.dp)) {
            Text(
                text,
                color = palette.text.toComposeColor(),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
    }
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
    Box(modifier.onSizeChanged { width = with(density) { it.width.toDp() } }, contentAlignment = Alignment.CenterEnd) {
        PickerField(value, open, Modifier, enabled = enabled, leading = leading) { open = !open }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.width(list),
            offset = DpOffset(width - list + PICKER_IN, 2.dp),
        ) { items { open = false } }
    }
}

/** Typed text on a sunken field like the value fields, ringed in the accent while it has the keyboard; [suffix] trails the text. */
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
    val shape = MaterialTheme.shapes.small
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .height(40.dp)
            .clip(shape)
            .background(panelColors().well)
            .then(if (focused) Modifier.border(2.dp, palette.accent.toComposeColor(), shape) else Modifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty() && placeholder != null) Text(placeholder, color = palette.textDim.toComposeColor(), fontSize = ROW_TEXT, letterSpacing = 0.sp, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.text.toComposeColor(), fontSize = ROW_TEXT, letterSpacing = 0.sp),
                cursorBrush = SolidColor(palette.accent.toComposeColor()),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            )
        }
        if (suffix != null) Text(suffix, color = palette.textDim.toComposeColor(), fontSize = ROW_TEXT, letterSpacing = 0.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

/** A field for one of [options], led by the [icon] of the one chosen. */
@Composable
internal fun <T> ChoiceField(
    options: List<Pair<T, String>>,
    selected: T,
    modifier: Modifier = Modifier.widthIn(max = prefFieldWidth()),
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onSelect: (T) -> Unit,
) {
    val value = options.firstOrNull { it.first == selected }?.second ?: ""
    val leading: (@Composable () -> Unit)? = icon?.let { { Icon(it, null, tint = LocalPalette.current.textDim.toComposeColor(), modifier = Modifier.padding(end = 6.dp).size(18.dp)) } }
    PrefField(value, modifier, enabled, leading = leading) { close ->
        options.forEach { (option, label) ->
            ChoiceMenuItem(option == selected, onClick = { close(); if (option != selected) onSelect(option) }) { fg -> Text(label, color = fg) }
        }
    }
}

/** A field for several of [options], each a label and whether it is on; the list stays open while they are ticked. */
@Composable
internal fun ChecksField(options: List<Pair<String, Boolean>>, onToggle: (Int) -> Unit) {
    val on = options.count { it.second }
    val value = if (on == options.size) stringResource(R.string.pref_all_n, on) else stringResource(R.string.shown_of, on, options.size)
    PrefField(value) {
        options.forEachIndexed { i, (label, checked) ->
            DropdownMenuItem(text = { Text(label) }, onClick = { onToggle(i) }, trailingIcon = { ChosenTick(checked) })
        }
    }
}

/** A switch row; a [picture] of what it does stands before the switch. */
internal fun switchItem(
    title: String,
    checked: Boolean,
    desc: String? = null,
    info: String? = null,
    icon: ImageVector? = null,
    picture: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) = PrefItem(title, desc, inset = insetOf(icon)) {
    PrefRow(onClick = { onChange(!checked) }, enabled = enabled, icon = icon, checked = checked) {
        PrefLabel(title, desc, info, enabled, Modifier.weight(1f))
        if (picture != null) {
            picture()
            Spacer(Modifier.width(14.dp))
        }
        RowSwitch(checked, enabled)
    }
}

/** A row choosing one of [options] on a value field, [lead] before what it holds. */
internal fun <T> choiceItem(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    desc: String? = null,
    info: String? = null,
    icon: ImageVector? = null,
    lead: ImageVector? = null,
    onSelect: (T) -> Unit,
) = PrefItem(title, desc, words = options.joinToString(" ") { it.second }, inset = insetOf(icon)) {
    PrefRow(icon = icon) {
        PrefLabel(title, desc, info, modifier = Modifier.weight(1f))
        ChoiceField(options, selected, icon = lead, onSelect = onSelect)
    }
}

/** A row choosing one of a few [options] on segments [width] across; a narrow page puts them under the label. */
internal fun <T> segmentItem(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    desc: String? = null,
    info: String? = null,
    icon: ImageVector? = null,
    width: Dp = 230.dp,
    onSelect: (T) -> Unit,
) = PrefItem(title, desc, words = options.joinToString(" ") { it.second }, inset = insetOf(icon)) {
    @Composable
    fun segments() = PanelSegmented(options.map { it.second }, options.indexOfFirst { it.first == selected }, { onSelect(options[it].first) })
    if (LocalPrefNarrow.current) BlockRow(title, desc, info, icon) { segments() }
    else PrefRow(icon = icon) {
        PrefLabel(title, desc, info, modifier = Modifier.weight(1f))
        Box(Modifier.width(width)) { segments() }
    }
}

/** A row whose control needs the card's width, set under its label; one [beside] it goes under only on a narrow page. */
internal fun blockItem(
    title: String,
    desc: String? = null,
    info: String? = null,
    icon: ImageVector? = null,
    words: String? = null,
    beside: Boolean = false,
    control: @Composable () -> Unit,
) = PrefItem(title, desc, words = words, inset = insetOf(icon)) {
    if (beside && !LocalPrefNarrow.current) PrefRow(icon = icon) {
        PrefLabel(title, desc, info, modifier = Modifier.weight(1f))
        control()
    } else BlockRow(title, desc, info, icon, control)
}

@Composable
private fun BlockRow(title: String, desc: String?, info: String?, icon: ImageVector?, control: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        PrefRow(icon = icon) { PrefLabel(title, desc, info, modifier = Modifier.weight(1f)) }
        // Under the label's words, unless the page is too narrow to give up the room.
        Box(Modifier.fillMaxWidth().padding(start = if (icon != null && !LocalPrefNarrow.current) ICON_ROW_INSET else ROW_IN, end = ROW_IN, bottom = 14.dp)) { control() }
    }
}

/** A row choosing several of [options] on a value field. */
internal fun checksItem(
    title: String,
    options: List<Pair<String, Boolean>>,
    desc: String? = null,
    info: String? = null,
    icon: ImageVector? = null,
    onToggle: (Int) -> Unit,
) = PrefItem(title, desc, words = options.joinToString(" ") { it.first }, inset = insetOf(icon)) {
    PrefRow(icon = icon) {
        PrefLabel(title, desc, info, modifier = Modifier.weight(1f))
        ChecksField(options, onToggle)
    }
}

/** A row with any [control] at its end. */
internal fun controlItem(
    title: String,
    desc: String? = null,
    info: String? = null,
    icon: ImageVector? = null,
    control: @Composable RowScope.() -> Unit,
) = PrefItem(title, desc, inset = insetOf(icon)) {
    PrefRow(icon = icon) {
        PrefLabel(title, desc, info, modifier = Modifier.weight(1f))
        control()
    }
}

/** The column headings over a card of [pairItem] rows, each over its field. */
@Composable
internal fun TableHead(first: String, second: String) {
    val palette = LocalPalette.current
    val width = prefFieldWidth()
    @Composable
    fun heading(text: String) = Text(
        text,
        color = palette.textDim.toComposeColor(),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width(width).padding(start = 12.dp),
    )
    Row(Modifier.fillMaxWidth().height(40.dp).padding(start = 16.dp, end = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
        Spacer(Modifier.weight(1f))
        heading(first)
        Spacer(Modifier.width(8.dp))
        heading(second)
    }
}

/** A row of a two-column card: its label, then [first] and [second] under the [TableHead]'s columns. A narrow page puts the fields under the label. */
internal fun pairItem(
    title: String,
    desc: String? = null,
    words: String? = null,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) = PrefItem(title, desc, words = words) {
    @Composable
    fun fields() = Row(verticalAlignment = Alignment.CenterVertically) {
        first()
        Spacer(Modifier.width(8.dp))
        second()
    }
    if (LocalPrefNarrow.current) {
        Column(Modifier.fillMaxWidth().padding(horizontal = ROW_IN, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrefLabel(title, desc)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { fields() }
        }
    } else {
        PrefRow {
            PrefLabel(title, desc, modifier = Modifier.weight(1f))
            fields()
        }
    }
}

/** A slider row: the label, [value] in words at its end, and the track under both. It lands on whole steps when given [steps]. */
internal fun sliderItem(
    title: String,
    value: String,
    position: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    desc: String? = null,
    info: String? = null,
    onChangeFinished: (() -> Unit)? = null,
    onChange: (Float) -> Unit,
) = PrefItem(title, desc) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ROW_IN).padding(top = 12.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrefLabel(title, desc, info, modifier = Modifier.weight(1f))
            PanelText(value, color = LocalPalette.current.textDim.toComposeColor())
        }
        Slider(
            value = position.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            onValueChangeFinished = onChangeFinished,
            valueRange = range,
            steps = steps,
            modifier = Modifier.fillMaxWidth().height(36.dp),
        )
    }
}

/** A row that opens a page or runs an action, with a chevron at its end. */
internal fun navItem(
    title: String,
    desc: String? = null,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) = PrefItem(title, desc, inset = insetOf(icon)) { PrefNavRow(title, desc, icon, trailing, onClick) }

@Composable
internal fun PrefNavRow(title: String, desc: String?, icon: ImageVector?, trailing: (@Composable () -> Unit)?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_MIN)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = ROW_IN, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconTile(icon)
            Spacer(Modifier.width(14.dp))
        }
        PrefLabel(title, desc, modifier = Modifier.weight(1f))
        if (trailing != null) Box(Modifier.padding(end = 6.dp)) { trailing() }
        RowArrow()
    }
}

/** A row that says what it does in the accent, or in [color], and does it. */
@Composable
internal fun PrefActionRow(title: String, color: Color? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    PrefRow(onClick = onClick, role = Role.Button, enabled = enabled) {
        PanelText(title, color = color ?: (if (enabled) palette.accentInk else palette.textFaint).toComposeColor())
    }
}

/** A button at a page's end, or on a row; [color] marks one that cannot be undone. */
@Composable
internal fun PrefTextButton(label: String, modifier: Modifier = Modifier, color: Color? = null, onClick: () -> Unit) {
    RowButton(modifier, onClick = onClick) { ink -> PanelText(label, size = 15f, color = color ?: ink, weight = FontWeight.SemiBold) }
}
