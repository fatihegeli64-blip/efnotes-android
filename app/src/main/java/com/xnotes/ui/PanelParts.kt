package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.settings.SwatchRole
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.picture
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.first

/*
 * Efnotes: what the note's and the canvas's own settings are built of. A page is named in the middle with
 * Back and Reset at its sides; whatever can be shown is shown, its name under its picture and the accent's
 * ring round the chosen one; and a thing that is on or off is a row with a switch.
 */

/** Words on a panel, set as close as the panel's narrow rows need. */
@Composable
internal fun PanelText(
    text: String,
    modifier: Modifier = Modifier,
    size: Float = 17f,
    color: Color = LocalPalette.current.text.toComposeColor(),
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign? = null,
    maxLines: Int = 1,
) = Text(
    text, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.3f).sp, letterSpacing = 0.sp, fontWeight = weight,
    maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align,
)

@Composable
private fun dim(): Color = LocalPalette.current.textDim.toComposeColor()

/** A front page's name: whose settings these are. */
@Composable
internal fun PanelFrontTitle(title: String) {
    Box(Modifier.fillMaxWidth().height(40.dp).padding(start = 12.dp, end = 12.dp, bottom = 8.dp), contentAlignment = Alignment.CenterStart) { PanelText(title, weight = FontWeight.SemiBold) }
}

/** A page's name in the middle, Back before it and, where there is anything to put back, Reset after it. */
@Composable
internal fun PanelTitle(title: String, onBack: () -> Unit, onReset: (() -> Unit)? = null) {
    PageBack(onBack)
    Box(Modifier.fillMaxWidth().height(50.dp).padding(bottom = 6.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { BackMark(onBack) }
        PanelText(title, Modifier.align(Alignment.Center).padding(horizontal = 84.dp), weight = FontWeight.SemiBold)
        if (onReset != null) Box(Modifier.align(Alignment.CenterEnd)) { ResetChip(title, ask = false, onReset = onReset) }
    }
}

/** Back, before the name of a page inside a menu or a popover. */
@Composable
internal fun BackMark(onBack: () -> Unit) {
    val name = stringResource(R.string.back)
    Tooltip(name) {
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(XnotesIcons.chevronLeft, name, tint = LocalPalette.current.text.toComposeColor(), modifier = Modifier.size(22.dp))
        }
    }
}

/** The quiet words over a control inside a card. */
@Composable
internal fun PanelLabel(text: String, modifier: Modifier = Modifier) = PanelText(text, modifier, size = 15f, color = dim(), weight = FontWeight.SemiBold)

/** Opens a page of its own: a [picture] of how things stand there, before its [title]. */
@Composable
internal fun DoorTile(title: String, modifier: Modifier = Modifier, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) {
    Row(
        modifier.height(84.dp).clip(MaterialTheme.shapes.medium).background(cardFill()).clickable(role = Role.Button, onClick = onClick).padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(52.dp).height(60.dp), contentAlignment = Alignment.Center, content = picture)
        PanelText(title, Modifier.weight(1f).padding(start = 11.dp), size = 16f, maxLines = 2)
    }
}

/** One answer of a few, drawn as a [picture] over its [label]; the chosen one is ringed in the accent. */
@Composable
internal fun PictureChoice(label: String, selected: Boolean, modifier: Modifier = Modifier, height: Dp = 88.dp, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) {
    Column(
        modifier.clip(MaterialTheme.shapes.extraSmall).selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.ringed(selected).height(height).widthIn(min = 48.dp), contentAlignment = Alignment.Center, content = picture)
        PictureName(label, selected)
    }
}

/** A sheet of paper as one of a few: [sheet] over its [label], ringed close in the accent while [selected]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SheetChoice(label: String, selected: Boolean?, modifier: Modifier = Modifier, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, sheet: @Composable () -> Unit) {
    Column(
        modifier
            .semantics { if (selected != null) this.selected = selected }
            .combinedClickable(
                remember { MutableInteractionSource() }, indication = null,
                role = if (selected != null) Role.RadioButton else Role.Button, onClick = onClick, onLongClick = onLongClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.ringed(selected == true, corner = 8.dp)) { Box(Modifier.paintedShade(2.dp, SHEET_SHAPE).clip(SHEET_SHAPE)) { sheet() } }
        PanelText(
            label, Modifier.padding(start = 2.dp, end = 2.dp, top = 3.dp), size = 13f, align = TextAlign.Center, maxLines = 2,
            weight = if (selected == true) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

internal val SHEET_SHAPE = RoundedCornerShape(3.dp)

/** The name under a picture that is one of a few. */
@Composable
internal fun PictureName(label: String, selected: Boolean, size: Float = 14f, top: Dp = 6.dp) = PanelText(
    label, Modifier.padding(start = 2.dp, end = 2.dp, top = top), size = size, weight = if (selected) FontWeight.SemiBold else FontWeight.Normal, align = TextAlign.Center,
)

/** The room a picture keeps round it, and in it the accent's ring while the picture is the chosen one. */
@Composable
internal fun Modifier.ringed(on: Boolean, gap: Dp = 5.dp, corner: Dp = 12.dp): Modifier {
    val ink = LocalPalette.current.accent.toComposeColor()
    return (if (on) drawBehind {
        val w = 2.5.dp.toPx()
        drawRoundRect(ink, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(corner.toPx()), style = Stroke(w))
    } else this).padding(gap)
}

/** A value beside the two buttons that change it. */
@Composable
internal fun StepBox(
    less: ImageVector, lessLabel: String, onLess: () -> Unit,
    more: ImageVector, moreLabel: String, onMore: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, lessKey: String? = null, moreKey: String? = null,
    value: @Composable RowScope.() -> Unit,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        value()
        StepPair(lessLabel, moreLabel, onLess, onMore, canLess = enabled, canMore = enabled, lessKey = lessKey, moreKey = moreKey, lessIcon = less, moreIcon = more)
    }
}

/** Whether rows lie in a window, which gives them more room than a popover does. */
internal val LocalRoomy = staticCompositionLocalOf { false }

/** How far in a card's rows start, and the least height of one. */
@Composable
internal fun lineIn(): Dp = if (LocalRoomy.current) ROW_IN else PLATE_IN

@Composable
internal fun lineMin(): Dp = if (LocalRoomy.current) ROW_MIN else 46.dp

/** A setting on a card: its [label], and the control at the row's end. */
@Composable
internal fun PanelLine(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, control: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = lineMin()).padding(horizontal = lineIn(), vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        PanelText(label, Modifier.weight(1f).padding(end = 10.dp), color = LocalPalette.current.let { if (enabled) it.text else it.textFaint }.toComposeColor(), maxLines = 2)
        control()
    }
}

/** A switch on a card, the whole row its target, its [key] named where there is a keyboard. */
@Composable
internal fun SwitchLine(label: String, on: Boolean, enabled: Boolean = true, key: String? = null, onChange: (Boolean) -> Unit) {
    val row = @Composable { PanelLine(label, Modifier.switches(on, enabled, onChange), enabled) { RowSwitch(on, enabled) } }
    if (key == null) row() else Tooltip(label, Modifier.fillMaxWidth(), shortcut = key) { row() }
}

/** [rows] under one another on one plate, a hairline between each; nothing when there are none. */
@Composable
internal fun PanelRows(rows: List<@Composable () -> Unit>) {
    if (rows.isEmpty()) return
    PanelCard(padding = PaddingValues(0.dp)) {
        rows.forEachIndexed { i, row ->
            if (i > 0) CardDivider()
            row()
        }
    }
}

/** A row that does something at once, its [label] in the accent's ink where nothing else says it is a button, or in the danger colour. */
@Composable
internal fun ActionLine(label: String, enabled: Boolean = true, accent: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = lineMin()).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = lineIn(), vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { PanelText(label, color = (if (!enabled) palette.textFaint else if (danger) palette.danger else if (accent) palette.accentInk else palette.text).toComposeColor(), maxLines = 2) }
}

/** A row that opens a page of its own, [value] before its arrow. */
@Composable
internal fun DoorLine(label: String, value: String? = null, enabled: Boolean = true, onClick: () -> Unit) =
    PanelLine(label, Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick), enabled) {
        if (value != null) PanelText(value, Modifier.widthIn(max = 150.dp).padding(end = 6.dp), color = dim())
        RowArrow()
    }

/** One of a few, as a row that says the one picked and opens the rest in a list. */
@Composable
internal fun PickLine(label: String, options: List<String>, selected: Int, enabled: Boolean = true, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    PanelLine(label, Modifier.clickable(enabled = enabled, role = Role.DropdownList) { open = true }, enabled) {
        Box {
            Row(Modifier.widthIn(max = 200.dp), verticalAlignment = Alignment.CenterVertically) { PickedValue(options.getOrElse(selected) { "" }, enabled) }
            DropdownMenu(open, { open = false }) {
                options.forEachIndexed { i, name -> ChoiceMenuItem(i == selected, { open = false; onPick(i) }) { ink -> Text(name, color = ink, fontSize = ROW_TEXT, letterSpacing = 0.sp, maxLines = 1) } }
            }
        }
    }
}

/** What stands over a slider: its [label], and at the row's end the [value] it is set to. */
@Composable
internal fun SliderHead(label: String, value: String, enabled: Boolean = true, end: (@Composable RowScope.() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PanelText(label, Modifier.weight(1f).padding(end = 8.dp), color = LocalPalette.current.let { if (enabled) it.text else it.textFaint }.toComposeColor())
        PanelText(value, color = dim())
        end?.invoke(this)
    }
}

/** A slider under its [label] and the [value] it stands at. */
@Composable
internal fun SliderLine(
    label: String, value: String, at: Float, range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true, onDone: (() -> Unit)? = null, onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = lineIn()).padding(top = 11.dp, bottom = 9.dp)) {
        SliderHead(label, value, enabled)
        Slider(at.coerceIn(range.start, range.endInclusive), onChange, Modifier.fillMaxWidth().height(34.dp), enabled = enabled, valueRange = range, onValueChangeFinished = onDone)
    }
}

/** The papers a page is most often given, each by its name. */
private val PAPERS = listOf(
    R.string.paper_white to Rgba(255, 255, 255),
    R.string.paper_cream to Rgba(0xFB, 0xF4, 0xE4),
    R.string.paper_grey to Rgba(0xE6, 0xE6, 0xE6),
    R.string.paper_charcoal to Rgba(0x2B, 0x2B, 0x2E),
    R.string.paper_black to Rgba(0x0E, 0x0E, 0x10),
)

internal val RAINBOW = Brush.sweepGradient(
    listOf(Color(0xFFFF3333), Color(0xFFCC33FF), Color(0xFF3366FF), Color(0xFF00CCCC), Color(0xFF33CC33), Color(0xFFFFCC00), Color(0xFFFF3333)),
)

/** The circle that opens a colour picker: a rainbow round the colour that is [shown] in it, or round the plate it lies on. */
@Composable
internal fun OwnColourDot(shown: Color?, modifier: Modifier = Modifier) {
    val plate = cardFill()
    Canvas(modifier) {
        drawCircle(RAINBOW)
        val in1 = size.minDimension / 2 - 3.5.dp.toPx()
        drawCircle(plate, in1)
        if (shown != null) drawCircle(shown, in1 - 2.dp.toPx())
    }
}

/** A round of [colour], in a ring of itself while it is the one in use. */
@Composable
internal fun ColourDot(colour: Color, on: Boolean, size: Dp = 28.dp, modifier: Modifier = Modifier) {
    val edge = LocalPalette.current.rule.toComposeColor()
    val dim = dim()
    Canvas(modifier.size(size)) {
        drawCircle(colour)
        val pale = colour.alpha < 1f || (colour.luminance() > 0.72f) != (edge.luminance() > 0.5f)
        if (pale) drawCircle(edge, this.size.minDimension / 2 - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
        if (on) drawCircle(if (colour.luminance() > 0.9f && edge.luminance() < 0.5f) dim else colour, this.size.minDimension / 2 + 4.25.dp.toPx(), style = Stroke(2.5.dp.toPx()))
    }
}

/** The round for no colour at all: bare, with a line struck through it. */
@Composable
internal fun NoDot(on: Boolean, size: Dp = 28.dp, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val edge = lerp(palette.plate.toComposeColor(), palette.text.toComposeColor(), 0.28f)
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawCircle(edge, r - 0.7.dp.toPx(), style = Stroke(1.4.dp.toPx()))
        val d = r * 0.62f
        drawLine(palette.danger.toComposeColor(), Offset(r - d, r + d), Offset(r + d, r - d), 1.8.dp.toPx(), StrokeCap.Round)
        if (on) drawCircle(palette.accent.toComposeColor(), r + 4.25.dp.toPx(), style = Stroke(2.5.dp.toPx()))
    }
}

/** The round of every colour, which opens a picker; [ring]ed in the colour picked there while that is the one in use. */
@Composable
internal fun RainbowDot(ring: Color?, size: Dp = 28.dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    drawCircle(RAINBOW)
    if (ring != null) drawCircle(ring, this.size.minDimension / 2 + 4.25.dp.toPx(), style = Stroke(2.5.dp.toPx()))
}

/** What the colour [value] of a paper is called beside [PaperColours]: [none] when none is picked, nothing for one of one's own. */
@Composable
internal fun paperName(none: String, value: Rgba?): String = if (value == null) none else PAPERS.firstOrNull { it.second == value }?.let { stringResource(it.first) } ?: ""

/**
 * The colour of a paper, as a row of a card: its [label] and the name of the one in use over a row of rounds.
 * [none] is first, for the one it has when none is picked, which is [follows]; then the usual papers; then any
 * other colour. [store] keeps those last picked here.
 */
@Composable
internal fun PaperColours(label: String, none: String, follows: Rgba, value: Rgba?, store: SwatchStore, onPick: (Rgba?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val own = value != null && PAPERS.none { it.second == value }
    val edge = LocalPalette.current.rule.toComposeColor()
    DotsLine(label, paperName(none, value)) {
        DotChoice(none, value == null, { onPick(null) }) {
            Canvas(Modifier.size(DOT)) {
                drawCircle(follows.toComposeColor())
                drawCircle(edge, size.minDimension / 2 - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
                drawLine(Color(0xFFD7003A), Offset(size.width * 0.8f, size.height * 0.2f), Offset(size.width * 0.2f, size.height * 0.8f), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        for ((name, c) in PAPERS) DotChoice(stringResource(name), value == c, { onPick(c) }) { ColourDot(c.toComposeColor(), on = false, DOT) }
        Box {
            DotChoice(stringResource(R.string.colour_choose), own, { picking = true }) { OwnColourDot(value?.takeIf { own }?.toComposeColor(), Modifier.size(DOT)) }
            if (picking) KeptColourPicker(value ?: follows, store, SwatchRole.PAPER, { picking = false }) { onPick(it) }
        }
    }
}

private val DOT = 30.dp

/** A row of a card that is set with [dots]: its [label], and the [value] it is set to, over them. */
@Composable
internal fun DotsLine(label: String, value: String? = null, dots: @Composable RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = lineIn(), end = lineIn(), top = 12.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PanelText(label, Modifier.weight(1f))
            if (!value.isNullOrEmpty()) PanelText(value, color = dim())
        }
        Row(Modifier.fillMaxWidth().padding(top = 9.dp).selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween, content = dots)
    }
}

/** A round that is one of a few, in a ring clear of it while it is the one in use. */
@Composable
internal fun DotChoice(name: String, on: Boolean, onClick: () -> Unit, ring: Color = Color.Unspecified, dot: @Composable () -> Unit) {
    val ink = if (ring.isSpecified) ring else dim()
    Box(
        Modifier.size(DOT + 11.dp).clip(CircleShape).selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name }
            .drawBehind { if (on) drawCircle(ink, size.minDimension / 2 - 1.25.dp.toPx(), style = Stroke(2.5.dp.toPx())) },
        contentAlignment = Alignment.Center,
    ) { dot() }
}

/** A colour picker that offers the [role]'s own colours, and puts the one last picked before them. */
@Composable
internal fun KeptColourPicker(initial: Rgba, store: SwatchStore, role: SwatchRole, onDismiss: () -> Unit, onPick: (Rgba) -> Unit) {
    var last by remember { mutableStateOf<Rgba?>(null) }
    ColorPickerPopup(
        initial = initial,
        recents = store.swatches(role),
        onDismiss = {
            last?.let { picked -> store.remember(role, picked) }
            onDismiss()
        },
        onPick = { last = it.copy(a = 255); onPick(it) },
    )
}

/** Puts [picked] before the [role]'s other colours, the last of them giving way. */
internal fun SwatchStore.remember(role: SwatchRole, picked: Rgba) {
    val was = swatches(role)
    (listOf(picked) + was.filter { it != picked }).take(was.size).forEachIndexed { i, c -> if (was.getOrNull(i) != c) setSwatch(role, i, c) }
}
