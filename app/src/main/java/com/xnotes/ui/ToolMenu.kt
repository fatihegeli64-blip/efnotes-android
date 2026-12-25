package com.xnotes.ui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.tools.ToolConversions
import com.xnotes.settings.SwatchRole
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt

/*
 * The pieces of a tool's menu, the one a second tap on an armed tool opens. They are the settings
 * panel's sheet, cards and controls at a menu's width, so the two read as one design.
 */

internal val TOOL_MENU_WIDTH = 300.dp

/** A card's rows start and end this far in. */
private val ROW_START = 14.dp
private val ROW_END = 10.dp

/** One group of a card: a row, or a switch and the sliders it opens. */
internal typealias MenuGroup = @Composable ColumnScope.() -> Unit

/** A tool's menu: its [title], [onBack] before it on an inner page, an optional [action] at the title's end, and the cards of [content]. */
@Composable
internal fun ToolMenu(
    title: String,
    onDismiss: () -> Unit,
    width: Dp = TOOL_MENU_WIDTH,
    focusable: Boolean = true,
    scale: Float = EFNOTES_MENU_SCALE,
    onBack: (() -> Unit)? = null,
    action: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = focusable),
        shape = MaterialTheme.shapes.large,
        containerColor = menuSheet(),
        inWindow = true,
    ) {
        if (onBack != null) PageBack(onBack)
        // Efnotes: tool menus open compact like the web app's, everything inside drawn at ~4/5 size.
        val d = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * scale, d.fontScale),
            LocalOnGreySheet provides true,
        ) {
        // Sized text keeps material's 24sp line otherwise, which the fixed rows clip.
        ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
            Column(Modifier.width(width).padding(horizontal = 10.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Held in from the sheet's round corners, which a title or chip at the cards' edge would crowd.
                Row(Modifier.fillMaxWidth().padding(start = if (onBack == null) 14.dp else 4.dp, top = 4.dp, end = 4.dp).height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) RoundButton(XnotesIcons.prev, stringResource(R.string.back), 32.dp, onClick = onBack)
                    Text(
                        title,
                        color = LocalPalette.current.text.toComposeColor(),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 8.dp),
                    )
                    action?.invoke(this)
                }
                content()
            }
        }
        }
    }
}

/**
 * A menu [width] wide without a title: tiles in a [TileRow] and cards of [CardRow]s on the grey sheet, which
 * say by themselves what they do.
 */
@Composable
internal fun TileMenu(expanded: Boolean, onDismiss: () -> Unit, width: Dp, focusable: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = focusable),
        shape = MaterialTheme.shapes.large,
        containerColor = menuSheet(),
        inWindow = true,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalOnGreySheet provides true) {
            Column(Modifier.width(width).padding(horizontal = 9.dp, vertical = 1.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

/** A row of [ActionTile]s, each as wide as the next. */
@Composable
internal fun TileRow(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), content = content)

/** An action as a card: its [picture] over its [label]. */
@Composable
internal fun RowScope.ActionTile(label: String, onClick: () -> Unit, enabled: Boolean = true, height: Dp = 62.dp, gap: Dp = 6.dp, fill: Color? = null, picture: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Column(
        Modifier.weight(1f).height(height).clip(MaterialTheme.shapes.small).background(fill ?: cardFill()).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        picture()
        Spacer(Modifier.height(gap))
        PanelText(label, Modifier.padding(horizontal = 3.dp), size = 12f, color = (if (enabled) palette.text else palette.disabled).toComposeColor().copy(alpha = 0.85f), align = TextAlign.Center)
    }
}

/** An [ActionTile] with an [icon] for its picture. */
@Composable
internal fun RowScope.IconTile(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) = ActionTile(label, onClick, enabled) {
    Icon(icon, contentDescription = null, tint = LocalPalette.current.let { if (enabled) it.text else it.disabled }.toComposeColor(), modifier = Modifier.size(21.dp))
}

/**
 * An action as a row of a card: its [icon] in the theme colour and its [label]; a [note] under it says why it
 * cannot be chosen now. [danger] colours one that takes something away, [more] marks one that opens further rows, and
 * [value] says before that what is set there.
 */
@Composable
internal fun CardRow(
    label: String, icon: ImageVector, enabled: Boolean = true, note: String? = null, danger: Boolean = false, more: Boolean = false, value: String? = null, onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 42.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = (if (!enabled) palette.disabled else if (danger) palette.danger else palette.accent).toComposeColor(), modifier = Modifier.size(19.dp))
        Column(Modifier.weight(1f).padding(start = 13.dp)) {
            PanelText(label, size = 14f, color = (if (!enabled) palette.disabled else if (danger) palette.danger else palette.text).toComposeColor())
            if (note != null) PanelText(note, size = 12f, color = palette.textDim.toComposeColor())
        }
        if (value != null) PanelText(value, Modifier.widthIn(max = 150.dp).padding(start = 8.dp, end = 6.dp), size = 13f, color = palette.textDim.toComposeColor())
        if (more) Icon(XnotesIcons.chevronRight, contentDescription = null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(15.dp))
    }
}

/** How much smaller than the stock sheets Efnotes' tool menus draw. */
internal const val EFNOTES_MENU_SCALE = 0.8f

/** A card of [groups], a hairline between each; nothing when there are none. */
@Composable
internal fun MenuCard(groups: List<MenuGroup>) {
    if (groups.isEmpty()) return
    PanelCard(padding = PaddingValues(0.dp)) {
        groups.forEachIndexed { i, group ->
            if (i > 0) CardDivider(ROW_START)
            group()
        }
    }
}

/** A switch across the card, the whole row its target; [note] follows the label in the smaller print. */
@Composable
internal fun MenuSwitch(label: String, checked: Boolean, enabled: Boolean = true, note: String? = null, onChange: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .switches(checked, enabled, onChange)
            .padding(start = ROW_START, end = ROW_END),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = (if (enabled) palette.text else palette.disabled).toComposeColor(),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (note == null) Modifier.weight(1f) else Modifier,
        )
        if (note != null) {
            Text(
                note, color = palette.textDim.toComposeColor(), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
        }
        RowSwitch(checked, enabled)
    }
}

/** A [label] with its control at the row's end. */
@Composable
internal fun MenuRow(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(start = ROW_START, end = ROW_END),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = LocalPalette.current.text.toComposeColor(),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        content()
    }
}

/**
 * A slider under its [label] and value. One a switch opens is its [child] and sits close under it.
 * It lands on whole numbers unless given another [step], so the value shown is the value given.
 */
@Composable
internal fun MenuSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float = 1f,
    child: Boolean = false,
    onChangeFinished: (() -> Unit)? = null,
    onChange: (Float) -> Unit,
) {
    val shown = if (step > 0f) snapTo(value, range, step) else value.coerceIn(range.start, range.endInclusive)
    val number = if (step % 1f != 0f) "%.1f".format(shown).trimEnd('0').trimEnd('.', ',') else "%.0f".format(shown)
    Column(Modifier.padding(start = 10.dp, end = 10.dp, top = if (child) 0.dp else 10.dp, bottom = 8.dp)) {
        PanelCaption(label) { CaptionValue(number) }
        Slider(
            value = shown,
            onValueChange = { onChange(if (step > 0f) snapTo(it, range, step) else it) },
            onValueChangeFinished = onChangeFinished,
            valueRange = range,
            steps = if (step > 0f) (((range.endInclusive - range.start) / step).roundToInt() - 1).coerceAtLeast(0) else 0,
            // Stops this fine would draw as a speckled track; the value already names each one.
            colors = if (step > 0f) NoTicks else SliderDefaults.colors(),
            modifier = Modifier.fillMaxWidth().height(32.dp),
        )
    }
}

/** An ink width slider: it lands only on [stops], spread evenly along the track, and names the width drawn. */
@Composable
internal fun WidthSlider(
    label: String,
    value: Double,
    stops: DoubleArray,
    onChangeFinished: (() -> Unit)? = null,
    onChange: (Double) -> Unit,
) {
    val at = ToolConversions.nearestStop(stops, value)
    val number = "%.1f".format(stops[at]).trimEnd('0').trimEnd('.', ',')
    Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 8.dp)) {
        PanelCaption(label) { CaptionValue(number) }
        Slider(
            value = at.toFloat(),
            onValueChange = { i ->
                val next = i.roundToInt().coerceIn(0, stops.lastIndex)
                if (next != at) onChange(stops[next])
            },
            onValueChangeFinished = onChangeFinished,
            valueRange = 0f..stops.lastIndex.toFloat(),
            steps = (stops.size - 2).coerceAtLeast(0),
            colors = NoTicks,
            modifier = Modifier.fillMaxWidth().height(32.dp),
        )
    }
}

/**
 * A slider whose [shown] value reads dim while it follows a default ([own] false); with its own
 * value it takes the accent and, given [onReset], a way back to the default.
 */
@Composable
internal fun ParamSlider(
    label: String,
    shown: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    own: Boolean,
    steps: Int = 0,
    child: Boolean = false,
    onReset: (() -> Unit)? = null,
    onChange: (Float) -> Unit,
) {
    val palette = LocalPalette.current
    Column(Modifier.padding(start = 10.dp, end = 10.dp, top = if (child) 0.dp else 8.dp, bottom = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().height(28.dp).padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                label,
                color = palette.textDim.toComposeColor(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(shown, color = (if (own) palette.accent else palette.textDim).toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (own && onReset != null) {
                val tip = stringResource(R.string.use_default)
                Tooltip(tip) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onReset),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(22.dp).background(panelColors().raised, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(XnotesIcons.restore, tip, tint = palette.text.toComposeColor(), modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = if (steps > 0) NoTicks else SliderDefaults.colors(),
            modifier = Modifier.fillMaxWidth().height(32.dp),
        )
    }
}

/**
 * A colour on a card: [label], and Default beside the colour. Its picker offers the [role]'s
 * circles first, and the colour last picked joins the front of them.
 */
@Composable
internal fun ColourRow(label: String, value: Rgba?, suggested: Rgba, store: SwatchStore, role: SwatchRole, onChange: (Rgba?) -> Unit) {
    MenuRow(label) {
        ColorOrNone(stringResource(R.string.default_choice), value, suggested, onChange) { onDismiss, onPick ->
            var last by remember { mutableStateOf<Rgba?>(null) }
            ColorPickerPopup(
                initial = value ?: suggested,
                recents = store.swatches(role),
                onDismiss = {
                    last?.let { picked ->
                        val next = (listOf(picked) + store.swatches(role).filter { it != picked }).take(store.swatches(role).size)
                        next.forEachIndexed { i, c -> if (store.swatches(role).getOrNull(i) != c) store.setSwatch(role, i, c) }
                    }
                    onDismiss()
                },
                onPick = { last = it.copy(a = 255); onPick(it) },
            )
        }
    }
}

/** A segmented choice across the top of a card. */
@Composable
internal fun MenuSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Box(Modifier.padding(start = 10.dp, top = 10.dp, end = 10.dp)) { PanelSegmented(options, selected, onSelect) }
}

/** A segmented choice of [icons], each named by its tip. */
@Composable
internal fun IconSegmented(icons: List<ImageVector>, labels: List<String>, selected: Int, height: Dp = 36.dp, onSelect: (Int) -> Unit) {
    val palette = LocalPalette.current
    PanelSegmented(icons.size, selected, onSelect, height) { i, on ->
        Tooltip(labels[i], Modifier.fillMaxSize()) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icons[i], labels[i],
                    tint = (if (on) palette.selectionForeground else palette.textDim).toComposeColor(),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** Minus, the [value], plus: a number stepped one at a time. */
@Composable
internal fun MenuStepper(
    value: String,
    less: String,
    more: String,
    modifier: Modifier = Modifier,
    canLess: Boolean = true,
    canMore: Boolean = true,
    onLess: () -> Unit,
    onMore: () -> Unit,
) = StepperFrame(less, more, modifier, canLess, canMore, onLess, onMore) {
    Text(
        value,
        color = LocalPalette.current.text.toComposeColor(),
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = Modifier.weight(1f),
    )
}

/** Less and more, with the [middle] between them that they step. */
@Composable
internal fun StepperFrame(
    less: String,
    more: String,
    modifier: Modifier = Modifier,
    canLess: Boolean = true,
    canMore: Boolean = true,
    onLess: () -> Unit,
    onMore: () -> Unit,
    middle: @Composable RowScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    Row(
        modifier
            .height(36.dp)
            .clip(shape)
            .background(panelColors().well)
            .border(1.dp, palette.border.toComposeColor(), shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepperEnd(XnotesIcons.minus, less, canLess, onLess)
        middle()
        StepperEnd(XnotesIcons.plus, more, canMore, onMore)
    }
}

@Composable
private fun StepperEnd(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Tooltip(label) {
        Box(
            Modifier.width(36.dp).fillMaxHeight().clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = (if (enabled) palette.textDim else palette.disabled).toComposeColor(), modifier = Modifier.size(16.dp))
        }
    }
}

/** An icon tile of a single-choice grid, such as the shapes; the chosen one is filled. */
@Composable
internal fun MenuTile(icon: ImageVector, label: String, selected: Boolean, size: Dp, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Tooltip(label) {
        Box(
            Modifier
                .size(size)
                .clip(MaterialTheme.shapes.small)
                .background(if (selected) palette.selectionBackground.toComposeColor() else Color.Transparent)
                .selectable(selected, role = Role.RadioButton, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = (if (selected) palette.selectionForeground else palette.textDim).toComposeColor(),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** A button on the sheet under the cards, such as the tape's Reveal all. */
@Composable
internal fun MenuAction(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier
            .height(44.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(panelColors().card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(16.dp))
        Text(label, color = palette.text.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
