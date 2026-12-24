package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.nested
import com.xnotes.ui.theme.toComposeColor

/*
 * The pieces of the settings panel both bars' gear opens: a front page of the controls reached for
 * while writing, and rows that slide into pages of their own. The note's and the canvas's panels
 * are built from these, so the two read as one design.
 */

/** Wide enough for four template tiles and a peek of the fifth. */
internal val PANEL_WIDTH = 380.dp

/** Efnotes: how much smaller than its own design the gear's panel and the library's View menu are drawn. */
internal const val PANEL_SCALE = 0.88f

private const val PAGE_MS = 220

/**
 * The panel's three layers: the sheet, a card on it, and a button raised off a card. Dark sits each
 * a step under the chrome's own lifts, which glare once they cover a whole panel; OLED (whose menu
 * is already its darkest tone) keeps the chrome's. Light is a white sheet, its cards the palest grey
 * and what is sunk into them a step darker.
 */
/**
 * Efnotes: set inside a bar's menus. There the light sheet is the palest grey and the cards on it are
 * white, as on the desk's screens; a dialog is a white sheet of its own.
 */
internal val LocalOnGreySheet = androidx.compose.runtime.staticCompositionLocalOf { false }

/** The sheet under a menu's cards, which [LocalOnGreySheet] tells them they lie on. */
@Composable
internal fun menuSheet(): Color = panelColors(greySheet = true).sheet

/** [well] fills a sunken control, a stepper or a track. */
internal class PanelColors(val sheet: Color, val card: Color, val raised: Color, val well: Color)

@Composable
internal fun panelColors(greySheet: Boolean = LocalOnGreySheet.current): PanelColors {
    val p = LocalPalette.current
    // On glass the sheet is the glass itself and cards are faint plates on it.
    if (com.xnotes.ui.glass.LocalOnGlass.current) {
        return if (p.isDark) PanelColors(Color.Transparent, Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.22f))
        else PanelColors(Color.Transparent, Color.Black.copy(alpha = 0.035f), Color.Black.copy(alpha = 0.07f), Color.Black.copy(alpha = 0.04f))
    }
    return when {
        p.isDark && p.menuBg != p.bg -> PanelColors(p.bg.toComposeColor(), p.menuBg.toComposeColor(), p.surface.toComposeColor(), p.bg.toComposeColor())
        p.isDark -> PanelColors(p.menuBg.toComposeColor(), p.surface.toComposeColor(), p.surfaceHi.toComposeColor(), p.bg.toComposeColor())
        greySheet -> PanelColors(p.materialColors.surfaceContainerLow.toComposeColor(), p.menuBg.toComposeColor(), p.bg.toComposeColor(), p.bg.toComposeColor())
        else -> PanelColors(p.menuBg.toComposeColor(), p.materialColors.surfaceContainerLow.toComposeColor(), p.surfaceHi.toComposeColor(), p.bg.toComposeColor())
    }
}

/** The gear, [label] under it on a bar that names its buttons, and the panel [content] fills while [open]. */
@Composable
internal fun SettingsButton(name: String, open: Boolean, onOpen: (Boolean) -> Unit, pinned: Boolean = false, labelled: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    // Pinned, the panel lets the page be used and only the gear or Back closes it.
    BackHandler(enabled = open && pinned) { onOpen(false) }
    Box {
        // Written under its icon where there is room for it: a rail is too narrow for more than the one word.
        val label = when {
            !labelled -> null
            LocalBar.current.vertical -> stringResource(R.string.toolbar_settings_chip)
            else -> name
        }
        ToolbarIcon(XnotesIcons.settings, name, active = open, label = label) { onOpen(!open) }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { if (!pinned) onOpen(false) },
            shape = MaterialTheme.shapes.large,
            containerColor = menuSheet(),
            inWindow = true,
            pinned = pinned,
        ) {
            // Efnotes: the whole panel drawn a size smaller, so it covers less of the page.
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * PANEL_SCALE, d.fontScale),
                LocalOnGreySheet provides true,
            ) {
                // Sized text keeps material's 24sp line otherwise, which the panel's fixed rows and tiles clip.
                ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
                    Column(Modifier.width(PANEL_WIDTH).padding(horizontal = 12.dp, vertical = 4.dp), content = content)
                }
            }
        }
    }
}

/** Whether the page this is read on is the one shown, not one on its way out: only that one answers Back. */
internal val LocalPageShown = androidx.compose.runtime.staticCompositionLocalOf { true }

/** Back on a menu's sub-page goes where its own arrow does, a page up, and leaves the menu open. */
@Composable
internal fun PageBack(onBack: () -> Unit) = BackHandler(enabled = LocalPageShown.current, onBack = onBack)

/** Shows [page]; a deeper one (by [depth]) slides in from the end and Back slides it out again. */
@Composable
internal fun <P> PanelPages(page: P, depth: (P) -> Int, content: @Composable ColumnScope.(P) -> Unit) {
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            val dir = if (depth(targetState) >= depth(initialState)) 1 else -1
            (slideInHorizontally(tween(PAGE_MS)) { w -> dir * w / 6 } + fadeIn(tween(PAGE_MS))) togetherWith
                (slideOutHorizontally(tween(PAGE_MS)) { w -> -dir * w / 6 } + fadeOut(tween(PAGE_MS / 2))) using
                SizeTransform { _, _ -> tween(PAGE_MS) }
        },
        label = "settingsPage",
    ) { p ->
        androidx.compose.runtime.CompositionLocalProvider(LocalPageShown provides (p == page)) { Column(Modifier.fillMaxWidth()) { content(p) } }
    }
}

/** A block of related controls: a card on the panel, or a rounder one on the desk. */
@Composable
internal fun PanelCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(if (LocalOnDesk.current) MaterialTheme.shapes.large else MaterialTheme.shapes.medium)
            .background(cardFill())
            .padding(padding),
        content = content,
    )
}

/** The space between groups on a panel's front page. */
@Composable
internal fun PanelGap() {
    Spacer(Modifier.height(10.dp))
}

/** A panel's title row: Back when it is a sub-page, the [title], and an optional Reset. */
@Composable
internal fun PanelHeader(title: String, onBack: (() -> Unit)? = null, onReset: (() -> Unit)? = null) {
    val palette = LocalPalette.current
    if (onBack != null) PageBack(onBack)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp).heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) RoundButton(XnotesIcons.prev, stringResource(R.string.back), 38.dp, onClick = onBack)
        Text(
            title,
            color = palette.text.toComposeColor(),
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = if (onBack != null) 10.dp else 8.dp),
        )
        if (onReset != null) ResetChip(title, ask = false, onReset = onReset)
    }
}

/** A setting's [label] with its control beside it, every control of a card starting level; [note] is the small print under the label. */
@Composable
internal fun PanelRow(label: String, note: String? = null, control: @Composable RowScope.() -> Unit) {
    val palette = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(112.dp).padding(end = 8.dp)) {
            Text(label, color = palette.text.toComposeColor(), fontSize = 14.sp, letterSpacing = 0.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) Text(note, color = palette.textDim.toComposeColor(), fontSize = 11.sp, maxLines = 1)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = control)
    }
}

/** A small heading over a group, with room for a value or a link at its [end]. */
@Composable
internal fun PanelCaption(text: String, modifier: Modifier = Modifier, end: (@Composable RowScope.() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().height(20.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = LocalPalette.current.textDim.toComposeColor(),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        end?.invoke(this)
    }
    Spacer(Modifier.height(6.dp))
}

/** The accent figure at a caption's end, such as an edge's percentage. */
@Composable
internal fun CaptionValue(text: String) {
    Text(text, color = LocalPalette.current.accent.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
}

/** A quiet hint at a caption's end. */
@Composable
internal fun CaptionHint(text: String) {
    Text(text, color = LocalPalette.current.textDim.toComposeColor().copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 1)
}

/** A circular button on a card, such as the page arrows. */
@Composable
internal fun RoundButton(icon: ImageVector, label: String, size: Dp = 44.dp, enabled: Boolean = true, selected: Boolean = false, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Tooltip(label) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(if (selected) palette.selectionBackground.toComposeColor() else if (LocalOnDesk.current || LocalOnGreySheet.current) cardFill() else panelColors().raised)
                .marked(selected)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = (if (!enabled) palette.disabled else if (selected) palette.selectionForeground else palette.text).toComposeColor(), modifier = Modifier.size(20.dp))
        }
    }
}

/** A choice or action chip, a small [RowButton]; selected it wears the selection container, as the popups' chips do. */
@Composable
internal fun PanelChip(text: String, selected: Boolean = false, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val fg = when {
        !enabled -> palette.disabled
        selected -> palette.selectionForeground
        else -> palette.text
    }.toComposeColor()
    val shape = MaterialTheme.shapes.small
    Row(
        Modifier
            .height(30.dp)
            .clip(shape)
            .background(if (selected) palette.selectionBackground.toComposeColor() else panelColors().well)
            .border(1.dp, (if (selected) palette.accent else palette.border).toComposeColor(), shape)
            .marked(selected)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * A row of [count] segments, equal unless [weight] says otherwise, the [selected] one filled; [segment] draws
 * each. The fill slides over to a new pick; with none picked there is none.
 */
@Composable
internal fun PanelSegmented(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    height: Dp = 34.dp,
    weight: (Int) -> Float = { 1f },
    raised: Boolean = false,
    segment: @Composable (index: Int, on: Boolean) -> Unit,
) {
    val palette = LocalPalette.current
    val outer = MaterialTheme.shapes.small
    val inner = outer.nested(3.dp, LocalDensity.current)
    // Where the fill starts and how wide it is, as parts of the row.
    val whole = (0 until count).sumOf { weight(it).toDouble() }.toFloat()
    val last = remember { mutableIntStateOf(selected) }
    if (selected >= 0) last.intValue = selected
    val at = last.intValue.coerceIn(0, (count - 1).coerceAtLeast(0))
    val none = selected < 0
    val from = animateFloatAsState((0 until at).sumOf { weight(it).toDouble() }.toFloat() / whole, if (none) snap() else Motion.medium(), label = "segmentAt")
    val wide = animateFloatAsState(weight(at) / whole, if (none) snap() else Motion.medium(), label = "segmentWide")
    val shown = animateFloatAsState(if (none) 0f else 1f, Motion.small(), label = "segmentShown")
    val fill = if (raised) cardFill() else palette.selectionBackground.toComposeColor()
    Row(
        Modifier
            .fillMaxWidth()
            .selectableGroup()
            .clip(outer)
            .background(panelColors().well)
            .then(if (raised) Modifier else Modifier.border(1.dp, palette.border.toComposeColor(), outer))
            .padding(3.dp)
            .drawBehind {
                if (shown.value <= 0f) return@drawBehind
                translate(size.width * from.value) {
                    // A raised one is of the card's own colour, told apart by the line of shade under it.
                    if (raised) translate(top = 1.dp.toPx()) {
                        drawOutline(inner.createOutline(Size(size.width * wide.value, size.height), layoutDirection, this), Color.Black, alpha = 0.13f * shown.value)
                    }
                    drawOutline(inner.createOutline(Size(size.width * wide.value, size.height), layoutDirection, this), fill, alpha = shown.value)
                }
            },
    ) {
        for (i in 0 until count) {
            val on = i == selected
            Box(
                Modifier
                    .weight(weight(i))
                    .height(height)
                    .clip(inner)
                    .selectable(on, role = Role.Tab) { onSelect(i) }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) { segment(i, on) }
        }
    }
}

/** [PanelSegmented] with a word on each segment. */
@Composable
internal fun PanelSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, height: Dp = 34.dp, weight: (Int) -> Float = { 1f }) {
    val palette = LocalPalette.current
    PanelSegmented(options.size, selected, onSelect, height, weight) { i, on ->
        // The word turns as the fill reaches or leaves it.
        val ink by animateColorAsState((if (on) palette.selectionForeground else palette.textDim).toComposeColor(), Motion.medium(), label = "segmentInk")
        Text(
            options[i],
            color = ink,
            fontSize = 13.sp,
            // Its words share one width, so they stand no further apart than they must.
            letterSpacing = 0.sp,
            fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One switch on a card, the whole row its target, led by its [icon] and with a [note] under its label where it has them. */
@Composable
internal fun PanelSwitch(label: String, checked: Boolean, enabled: Boolean = true, icon: ImageVector? = null, note: String? = null, onChange: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (note != null) 58.dp else 52.dp)
            .switches(checked, enabled, onChange)
            .padding(start = if (icon != null) 14.dp else 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = (if (enabled) palette.accent else palette.disabled).toComposeColor(), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(label, color = (if (enabled) palette.text else palette.textDim).toComposeColor(), fontSize = 14.sp)
            if (note != null) Text(note, color = palette.textDim.toComposeColor(), fontSize = 12.sp, letterSpacing = 0.sp)
        }
        RowSwitch(checked, enabled)
    }
}

/** A front-page tile that opens a page: a small [preview] over its [title] and what it is set to now. */
@Composable
internal fun PageTile(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit, preview: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(panelColors().well)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 3.dp, end = 3.dp, top = 12.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(62.dp), contentAlignment = Alignment.Center) { preview() }
        Spacer(Modifier.height(8.dp))
        // A name too long for its tile is set smaller, down to a floor, before it is cut.
        var nameSize by remember(title) { mutableFloatStateOf(13f) }
        Text(
            title, color = palette.text.toComposeColor(), fontSize = nameSize.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (it.hasVisualOverflow && nameSize > 11f) nameSize -= 0.5f },
        )
        Text(value, color = palette.textDim.toComposeColor(), fontSize = 12.sp, letterSpacing = 0.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The hairline between rows of a card, inset from its start and, no further than the rows' ends, from its end. */
@Composable
internal fun CardDivider(start: Dp = 16.dp) {
    Box(Modifier.fillMaxWidth().padding(start = start, end = minOf(start, 14.dp)).height(1.dp).background(LocalPalette.current.border.toComposeColor()))
}

/** A labelled checkbox, its box pulled back so it lines up with the captions above it. */
@Composable
internal fun PanelCheck(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().offset(x = (-10).dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
        Text(label, color = LocalPalette.current.text.toComposeColor(), fontSize = 13.sp)
    }
}

/** A labelled slider with its value at the caption's end. */
@Composable
internal fun PanelSlider(
    label: String,
    value: String,
    position: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onChangeFinished: (() -> Unit)? = null,
    onChange: (Float) -> Unit,
) {
    PanelCaption(label) { CaptionValue(value) }
    Slider(
        value = position.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange,
        onValueChangeFinished = onChangeFinished,
        valueRange = range,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(32.dp),
    )
}

/** A front-page row that opens a page: a small [preview], its [title] and what it is set to now. */
@Composable
internal fun NavRow(title: String, subtitle: String, onClick: () -> Unit, preview: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(32.dp, 42.dp), contentAlignment = Alignment.Center) { preview() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = palette.text.toComposeColor(), fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(subtitle, color = palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(XnotesIcons.next, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(18.dp))
    }
}

/** Whether the gear offers Hide tabs: tabs are in use, or the strip is hidden. */
internal fun tabTileShown(tabs: OpenTabs): Boolean = tabs.enabled || tabs.hidden

/** Hides the tab strip or brings it back. */
@Composable
internal fun HideTabsSwitch(tabs: OpenTabs) =
    PanelSwitch(stringResource(R.string.hide_tabs), tabs.hidden, icon = XnotesIcons.tabs) { tabs.toggleHidden() }

/** Full screen's row, its key named where there is a keyboard. */
@Composable
internal fun FullscreenSwitch(on: Boolean, onToggle: () -> Unit) =
    PanelSwitch(stringResource(R.string.toolbar_fullscreen), on, icon = XnotesIcons.fullscreen, note = if (keyboardAttached()) Keys.FULLSCREEN else null) { onToggle() }

/** The zoom stepper: out, the percentage, in. */
@Composable
internal fun ZoomStepper(percent: Int, enabled: Boolean, onOut: () -> Unit, onIn: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    val tint = (if (enabled) palette.text else palette.disabled).toComposeColor()
    Row(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(panelColors().well)
            .border(1.dp, palette.border.toComposeColor(), shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val out = stringResource(R.string.zoom_out)
        Tooltip(out, shortcut = Keys.ZOOM_OUT) {
            Box(Modifier.width(42.dp).fillMaxHeight().clickable(enabled = enabled, role = Role.Button, onClick = onOut), contentAlignment = Alignment.Center) {
                Icon(XnotesIcons.minus, out, tint = tint, modifier = Modifier.size(18.dp))
            }
        }
        Text(
            percentText(percent),
            color = palette.text.toComposeColor(),
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        val inLabel = stringResource(R.string.zoom_in)
        Tooltip(inLabel, shortcut = Keys.ZOOM_IN) {
            Box(Modifier.width(42.dp).fillMaxHeight().clickable(enabled = enabled, role = Role.Button, onClick = onIn), contentAlignment = Alignment.Center) {
                Icon(XnotesIcons.plus, inLabel, tint = tint, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** The zoom lock beside the stepper, filled while locked. */
@Composable
internal fun ZoomLockButton(locked: Boolean, onToggle: () -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    val label = stringResource(if (locked) R.string.unlock_zoom else R.string.lock_zoom)
    Tooltip(label) {
        Box(
            Modifier
                .size(44.dp)
                .clip(shape)
                .background(if (locked) palette.selectionBackground.toComposeColor() else panelColors().well)
                .border(1.dp, (if (locked) palette.accent else palette.border).toComposeColor(), shape)
                .clickable(role = Role.Button, onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (locked) XnotesIcons.lock else XnotesIcons.unlock,
                label,
                tint = (if (locked) palette.selectionForeground else palette.text).toComposeColor(),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** A fit button: the [icon] of what it fits over its [label]. */
@Composable
internal fun FitTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, shortcut: String? = null, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    Tooltip(label, modifier, shortcut = shortcut) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(shape)
                .background(panelColors().well)
                .border(1.dp, palette.border.toComposeColor(), shape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, null, tint = (if (enabled) palette.accent else palette.disabled).toComposeColor(), modifier = Modifier.size(24.dp, 20.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, color = (if (enabled) palette.text else palette.disabled).toComposeColor().copy(alpha = 0.8f), fontSize = 12.sp, letterSpacing = 0.sp, maxLines = 1)
        }
    }
}
