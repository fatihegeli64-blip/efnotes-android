package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.window.PopupProperties
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.settings.SwatchRole
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.picture
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map

/*
 * The pieces of a tool's menu, the one a second tap on an armed tool opens: a popover of white plates on a
 * pale ground. A menu of plain actions is a white sheet of rows instead ([TileMenu]).
 */

internal val TOOL_MENU_WIDTH = 328.dp

/** One group of a card: a row, or a switch and the sliders it opens. */
internal typealias MenuGroup = @Composable ColumnScope.() -> Unit

/** A tool's menu: its [title], [onBack] before it on an inner page, an optional [action] at the title's end, and the cards of [content]. */
@Composable
internal fun ToolMenu(
    title: String,
    onDismiss: () -> Unit,
    width: Dp = TOOL_MENU_WIDTH,
    focusable: Boolean = true,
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
        OnPopover {
            Column(Modifier.width(width).padding(start = POPOVER_IN, end = POPOVER_IN, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(POPOVER_GAP)) {
                // The menu's own margin above it is part of the title's room.
                if (onBack == null) Row(Modifier.fillMaxWidth().height(40.dp).padding(start = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    PanelText(title, Modifier.weight(1f), weight = FontWeight.SemiBold)
                    action?.invoke(this)
                } else Box(Modifier.fillMaxWidth().height(44.dp)) {
                    Box(Modifier.align(Alignment.CenterStart)) { BackMark(onBack) }
                    PanelText(title, Modifier.align(Alignment.Center).padding(horizontal = 84.dp), weight = FontWeight.SemiBold)
                    if (action != null) Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = action)
                }
                content()
            }
        }
    }
}

/** The space between a popover's plates. */
internal val POPOVER_GAP = 10.dp

/** What lies on a popover's own ground. */
@Composable
internal fun OnPopover(content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalOnGreySheet provides true,
    LocalPlainMenu provides false,
    LocalRoomy provides false,
    // Sized text keeps material's 24sp line otherwise, which the fixed rows clip.
    LocalTextStyle provides LocalTextStyle.current.copy(lineHeight = 1.3.em),
    content = content,
)

/** Set inside a [TileMenu], whose groups lie on the sheet itself, a hairline between them, and not on plates. */
internal val LocalPlainMenu = staticCompositionLocalOf { false }

/** A menu [width] wide without a title: a [TileRow] of its first actions and groups of [CardRow]s, a hairline between each. */
@Composable
internal fun TileMenu(expanded: Boolean, onDismiss: () -> Unit, width: Dp, focusable: Boolean = true, content: @Composable () -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = focusable),
        shape = MaterialTheme.shapes.large,
        inWindow = true,
    ) { MenuGroups(Modifier.width(width), content) }
}

/** Each thing in [content] under the last, a hairline in the space between the two. */
@Composable
internal fun MenuGroups(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val rule = LocalPalette.current.rule.toComposeColor()
    val lines = remember { mutableStateOf(intArrayOf()) }
    CompositionLocalProvider(LocalPlainMenu provides true, LocalOnGreySheet provides false, LocalTextStyle provides LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
        Layout(
            content,
            modifier.drawBehind {
                val inset = MENU_IN.toPx()
                for (y in lines.value) drawRect(rule, Offset(inset, y.toFloat()), Size(size.width - 2 * inset, 1.dp.toPx()))
            },
        ) { parts, constraints ->
            val laid = parts.map { it.measure(constraints.copy(minHeight = 0)) }.filter { it.height > 0 }
            val gap = 15.dp.roundToPx()
            val tall = laid.sumOf { it.height } + gap * (laid.size - 1).coerceAtLeast(0)
            layout(laid.maxOfOrNull { it.width } ?: constraints.minWidth, tall) {
                var y = 0
                val at = ArrayList<Int>()
                for ((i, p) in laid.withIndex()) {
                    if (i > 0) { at.add(y + gap / 2); y += gap }
                    p.place(0, y)
                    y += p.height
                }
                lines.value = at.toIntArray()
            }
        }
    }
}

/** A row of [ActionTile]s, each as wide as the next. */
@Composable
internal fun TileRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = if (LocalPlainMenu.current) 8.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(if (LocalPlainMenu.current) 0.dp else 8.dp), content = content)

/** An action as its [picture] over its [label]; on a popover's ground it has a plate of its own. */
@Composable
internal fun RowScope.ActionTile(label: String, onClick: () -> Unit, enabled: Boolean = true, height: Dp = 60.dp, gap: Dp = 5.dp, fill: Color? = null, picture: @Composable () -> Unit) {
    val palette = LocalPalette.current
    Column(
        Modifier.weight(1f).height(height).clip(MaterialTheme.shapes.small)
            .background(fill ?: if (LocalPlainMenu.current) Color.Transparent else cardFill()).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        picture()
        Spacer(Modifier.height(gap))
        PanelText(label, Modifier.padding(horizontal = 2.dp), size = 13f, color = (if (enabled) palette.text else palette.textFaint).toComposeColor(), align = TextAlign.Center)
    }
}

/** An [ActionTile] with an [icon] for its picture. */
@Composable
internal fun RowScope.IconTile(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) = ActionTile(label, onClick, enabled) {
    Icon(icon, contentDescription = null, tint = LocalPalette.current.let { if (enabled) it.text else it.textFaint }.toComposeColor(), modifier = Modifier.size(23.dp))
}

/**
 * An action as a row of a menu or a card: its [icon] and its [label]; a [note] under it says why it
 * cannot be chosen now. [danger] colours one that takes something away, [more] marks one that opens further rows, and
 * [value] says before that what is set there.
 */
@Composable
internal fun CardRow(
    label: String, icon: ImageVector, enabled: Boolean = true, note: String? = null, danger: Boolean = false, more: Boolean = false, value: String? = null, onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val ink = (if (!enabled) palette.textFaint else if (danger) palette.danger else palette.text).toComposeColor()
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (LocalPlainMenu.current) MENU_ROW else lineMin()).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (LocalPlainMenu.current) MENU_IN else lineIn(), vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(MENU_ICON))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            PanelText(label, color = ink)
            if (note != null) PanelText(note, size = 13f, color = palette.textDim.toComposeColor(), maxLines = 2)
        }
        if (value != null) PanelText(value, Modifier.widthIn(max = 150.dp).padding(start = 8.dp, end = 6.dp), color = palette.textDim.toComposeColor())
        if (more) RowArrow()
    }
}

/**
 * A choice as a row of a plain menu: ticked while [on], the words of every row in line whether ticked or not. [note]
 * under it says what is set there, [more] marks one that opens further rows, and [end] is a mark at its end, called [endLabel].
 */
@Composable
internal fun PickRow(label: String, on: Boolean = false, note: String? = null, more: Boolean = false, end: ImageVector? = null, endLabel: String? = null, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = MENU_ROW).semantics { if (!more) selected = on }.clickable(role = Role.Button, onClick = onClick).padding(horizontal = MENU_IN, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChosenTick(on)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            PanelText(label)
            if (note != null) PanelText(note, size = 13f, color = palette.textDim.toComposeColor())
        }
        if (end != null) Icon(end, endLabel, tint = palette.text.toComposeColor(), modifier = Modifier.size(18.dp))
        if (more) RowArrow()
    }
}

/** A card of [groups], a hairline between each; nothing when there are none. */
@Composable
internal fun MenuCard(groups: List<MenuGroup>) {
    if (groups.isEmpty()) return
    PanelCard(padding = PaddingValues(0.dp)) {
        groups.forEachIndexed { i, group ->
            if (i > 0) CardDivider()
            group()
        }
    }
}

/** A switch across the card, the whole row its target; [note] follows the label in the smaller print. */
@Composable
internal fun MenuSwitch(label: String, checked: Boolean, enabled: Boolean = true, note: String? = null, onChange: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = lineMin()).switches(checked, enabled, onChange).padding(horizontal = lineIn(), vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            PanelText(label, color = (if (enabled) palette.text else palette.textFaint).toComposeColor(), maxLines = 2)
            if (note != null) PanelText(note, size = 13f, color = palette.textDim.toComposeColor(), maxLines = 2)
        }
        RowSwitch(checked, enabled)
    }
}

/** A [label] with its control at the row's end. */
@Composable
internal fun MenuRow(label: String, content: @Composable RowScope.() -> Unit) = PanelLine(label, control = content)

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
    MenuSlide(child, { SliderHead(label, number) }) {
        Slider(
            value = shown,
            onValueChange = { onChange(if (step > 0f) snapTo(it, range, step) else it) },
            onValueChangeFinished = onChangeFinished,
            valueRange = range,
            steps = if (step > 0f) (((range.endInclusive - range.start) / step).roundToInt() - 1).coerceAtLeast(0) else 0,
            modifier = Modifier.fillMaxWidth().height(SLIDE),
        )
    }
}

/** How high a slider's own row is, its thumb in the middle. */
internal val SLIDE = 34.dp

@Composable
private fun MenuSlide(child: Boolean, head: @Composable () -> Unit, slider: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = lineIn()).padding(top = if (child) 4.dp else 11.dp, bottom = 9.dp)) {
        head()
        slider()
    }
}

/**
 * A slider whose [shown] value is a default's until it has one of its [own]; then, given [onReset], there is
 * a way back to the default beside it.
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
    MenuSlide(child, {
        SliderHead(label, shown) {
            if (own && onReset != null) {
                val tip = stringResource(R.string.use_default)
                Tooltip(tip) {
                    Box(Modifier.padding(start = 8.dp).size(28.dp).clip(CircleShape).background(panelColors().well).clickable(role = Role.Button, onClick = onReset), contentAlignment = Alignment.Center) {
                        Icon(XnotesIcons.restore, tip, tint = LocalPalette.current.text.toComposeColor(), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }) {
        Slider(value.coerceIn(range.start, range.endInclusive), onChange, Modifier.fillMaxWidth().height(SLIDE), valueRange = range, steps = steps)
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
    Box(Modifier.padding(start = PLATE_IN, top = 12.dp, end = PLATE_IN, bottom = 4.dp)) { PanelSegmented(options, selected, onSelect) }
}

/** A segmented choice of [icons], each named by its tip. */
@Composable
internal fun IconSegmented(icons: List<ImageVector>, labels: List<String>, selected: Int, height: Dp = 32.dp, onSelect: (Int) -> Unit) {
    val palette = LocalPalette.current
    PanelSegmented(icons.size, selected, onSelect, height) { i, _ ->
        Tooltip(labels[i], Modifier.fillMaxSize()) {
            Box(contentAlignment = Alignment.Center) { Icon(icons[i], labels[i], tint = palette.text.toComposeColor(), modifier = Modifier.size(21.dp)) }
        }
    }
}

/** The [value], and minus and plus after it: a number stepped one at a time. */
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
    PanelText(value, Modifier.weight(1f, fill = false), color = LocalPalette.current.textDim.toComposeColor(), align = TextAlign.End)
}

/** What is stepped, [middle], and less and more after it. */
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
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
        middle()
        StepPair(less, more, onLess, onMore, canLess = canLess, canMore = canMore)
    }
}

/** An icon tile of a single-choice grid, such as the shapes; the chosen one lies on the accent's wash. */
@Composable
internal fun MenuTile(icon: ImageVector, label: String, selected: Boolean, size: Dp, onClick: () -> Unit) {
    Tooltip(label) {
        Box(
            Modifier
                .size(size, 44.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(chosenWash(selected))
                .selectable(selected, role = Role.RadioButton, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = chosenInk(selected), modifier = Modifier.size(24.dp)) }
    }
}

/** A white button on a popover's ground under its cards, such as the tape's Reveal all. */
@Composable
internal fun MenuAction(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Capsule(label, modifier, CapsuleKind.PLATE, pad = 10.dp, onClick = onClick)
