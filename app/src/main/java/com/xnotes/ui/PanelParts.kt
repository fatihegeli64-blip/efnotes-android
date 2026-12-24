package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.settings.SwatchRole
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: what the note's and the canvas's own settings are built of. A page is named in the middle with
 * Back and Reset at its sides; whatever can be shown is shown, its picture on the accent's wash over its
 * name; and a thing that is on or off is a card of its own.
 */

/** Words on a panel, set as close as the panel's narrow rows need. */
@Composable
internal fun PanelText(
    text: String,
    modifier: Modifier = Modifier,
    size: Float = 14f,
    color: Color = LocalPalette.current.text.toComposeColor(),
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign? = null,
    maxLines: Int = 1,
) = Text(
    text, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.3f).sp, letterSpacing = 0.sp, fontWeight = weight,
    maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align,
)

@Composable
private fun accent(): Color = LocalPalette.current.accent.toComposeColor()

@Composable
private fun dim(): Color = LocalPalette.current.textDim.toComposeColor()

@Composable
private fun edge(): Color = LocalPalette.current.border.toComposeColor()

/** A front page's name at its start, and whose settings these are at its end. */
@Composable
internal fun PanelFrontTitle(title: String, whose: String) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 10.dp).height(38.dp), verticalAlignment = Alignment.CenterVertically) {
        PanelText(title, size = 17f, weight = FontWeight.SemiBold)
        PanelText(whose, Modifier.weight(1f).padding(start = 14.dp), size = 13f, color = dim(), align = TextAlign.End)
    }
}

/** A page's name in the middle, Back before it and, where there is anything to put back, Reset after it. */
@Composable
internal fun PanelTitle(title: String, onBack: () -> Unit, onReset: (() -> Unit)? = null) {
    PageBack(onBack)
    Box(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp).height(38.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { RoundButton(XnotesIcons.prev, stringResource(R.string.back), 38.dp, onClick = onBack) }
        PanelText(title, Modifier.align(Alignment.Center).padding(horizontal = 84.dp), size = 17f, weight = FontWeight.SemiBold)
        if (onReset != null) Box(Modifier.align(Alignment.CenterEnd)) { ResetChip(title, ask = false, onReset = onReset) }
    }
}

/** The quiet word over a control inside a card. */
@Composable
internal fun PanelLabel(text: String, modifier: Modifier = Modifier) = PanelText(text, modifier.padding(start = 2.dp), size = 12f, color = dim(), weight = FontWeight.Medium)

/** Opens a page of its own: a [picture] of how things stand there, over its [title]. */
@Composable
internal fun DoorTile(title: String, modifier: Modifier = Modifier, height: Dp = 92.dp, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier.clip(shape).border(1.dp, edge(), shape).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(height).background(previewWash()), contentAlignment = Alignment.Center, content = picture)
        PanelText(title, Modifier.padding(horizontal = 3.dp, vertical = 9.dp), size = 13f, weight = FontWeight.SemiBold)
    }
}

/** One answer of a few, drawn as a [picture] over its [label]; the chosen one is outlined and ticked. */
@Composable
internal fun PictureChoice(label: String, selected: Boolean, modifier: Modifier = Modifier, height: Dp = 88.dp, onClick: () -> Unit, picture: @Composable BoxScope.() -> Unit) {
    val shape = MaterialTheme.shapes.medium
    val ink = accent()
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().clip(shape).then(if (selected) Modifier.background(softAccent()) else Modifier)
                .border(if (selected) 2.dp else 1.dp, if (selected) ink else edge(), shape)
                .selectable(selected, role = Role.RadioButton, onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().height(height).background(previewWash()), contentAlignment = Alignment.Center, content = picture)
            PanelText(label, Modifier.padding(horizontal = 3.dp, vertical = 8.dp), size = 13f, color = if (selected) ink else LocalPalette.current.text.toComposeColor(), weight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
        }
        if (selected) ChosenBadge(Modifier.align(Alignment.TopEnd).offset(7.dp, (-7).dp), size = 18.dp)
    }
}

/** Something that is on or off, on a card of its own: its [icon] on a disc that fills while it is on. */
@Composable
internal fun ToggleCard(label: String, icon: ImageVector, on: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier.heightIn(min = 56.dp).clip(shape).background(if (on) softAccent() else cardFill())
            .border(1.dp, if (on) accent().copy(alpha = 0.45f) else edge(), shape)
            .switches(on, enabled, onChange).padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(if (on) accent() else panelColors().well), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (on) palette.onAccent.toComposeColor() else if (enabled) dim() else palette.disabled.toComposeColor(), modifier = Modifier.size(17.dp))
        }
        PanelText(
            label, Modifier.padding(start = 10.dp), size = 13.5f, weight = FontWeight.Medium, maxLines = 2,
            color = (if (enabled || on) palette.text else palette.disabled).toComposeColor(),
        )
    }
}

/** [cards] two to a row, the odd one out as wide as the row. */
@Composable
internal fun ToggleCards(cards: List<@Composable (Modifier) -> Unit>) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        cards.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { row.forEach { it(Modifier.weight(1f)) } } }
    }
}

/** A value between the two buttons that change it. */
@Composable
internal fun StepBox(
    less: ImageVector, lessLabel: String, onLess: () -> Unit,
    more: ImageVector, moreLabel: String, onMore: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, lessKey: String? = null, moreKey: String? = null,
    value: @Composable RowScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.small
    val tint = LocalPalette.current.let { if (enabled) it.text else it.disabled }.toComposeColor()
    @Composable
    fun button(icon: ImageVector, label: String, key: String?, onClick: () -> Unit) = Tooltip(label, shortcut = key) {
        Box(Modifier.width(40.dp).fillMaxHeight().clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
    Row(modifier.height(44.dp).clip(shape).background(panelColors().well).border(1.dp, edge(), shape), verticalAlignment = Alignment.CenterVertically) {
        button(less, lessLabel, lessKey, onLess)
        Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = value)
        button(more, moreLabel, moreKey, onMore)
    }
}

/** A setting on a card: its [label], and the control at the row's end. */
@Composable
internal fun PanelLine(label: String, modifier: Modifier = Modifier, control: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        PanelText(label, Modifier.weight(1f).padding(end = 8.dp), maxLines = 2)
        control()
    }
}

/** A switch on a card, the whole row its target. */
@Composable
internal fun SwitchLine(label: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    PanelLine(label, Modifier.switches(on, enabled, onChange)) { RowSwitch(on, enabled) }

/** A slider in one line: its [label], the track and the [value] it stands at. */
@Composable
internal fun SliderLine(
    label: String, value: String, at: Float, range: ClosedFloatingPointRange<Float>,
    labelWidth: Dp = 84.dp, valueWidth: Dp = 48.dp, enabled: Boolean = true, onDone: (() -> Unit)? = null, onChange: (Float) -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        PanelText(label, Modifier.width(labelWidth).padding(end = 6.dp), size = 13.5f, color = LocalPalette.current.let { if (enabled) it.text else it.textDim }.toComposeColor())
        Slider(at.coerceIn(range.start, range.endInclusive), onChange, Modifier.weight(1f).height(34.dp), enabled = enabled, valueRange = range, onValueChangeFinished = onDone)
        PanelText(value, Modifier.padding(start = 4.dp).width(valueWidth), size = 13.5f, color = if (enabled) accent() else dim(), weight = FontWeight.SemiBold, align = TextAlign.End)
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

private val RAINBOW = Brush.sweepGradient(
    listOf(Color(0xFFE5484D), Color(0xFFF5B83D), Color(0xFF46A758), Color(0xFF3E8EED), Color(0xFF9B5DE5), Color(0xFFE5484D)),
)

/** The circle that opens a colour picker: the rainbow, or the colour of one's own that is [shown] in it. */
@Composable
internal fun OwnColourDot(shown: Color?, modifier: Modifier = Modifier) {
    Box(modifier.clip(CircleShape).then(if (shown != null) Modifier.background(shown).border(1.dp, edge(), CircleShape) else Modifier.background(RAINBOW)), contentAlignment = Alignment.Center) {
        if (shown == null) Box(Modifier.fillMaxSize(0.55f).clip(CircleShape).background(cardFill()), contentAlignment = Alignment.Center) {
            Icon(XnotesIcons.plus, null, tint = dim(), modifier = Modifier.size(11.dp))
        }
    }
}

/**
 * The colour of a paper: [none] first, for the one it has when none is picked, which is [follows]; then the
 * usual papers by name; then any other colour. [store] keeps those last picked here.
 */
@Composable
internal fun PaperColours(none: String, follows: Rgba, value: Rgba?, store: SwatchStore, onPick: (Rgba?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val own = value != null && PAPERS.none { it.second == value }
    @Composable
    fun RowScope.one(name: String, on: Boolean, onClick: () -> Unit, dot: @Composable BoxScope.() -> Unit) {
        val ink = accent()
        Column(
            Modifier.weight(1f).clip(MaterialTheme.shapes.small).selectable(on, role = Role.RadioButton, onClick = onClick).padding(top = 6.dp, bottom = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                Box(Modifier.size(36.dp).then(if (on) Modifier.border(2.dp, ink, CircleShape) else Modifier).padding(4.dp), contentAlignment = Alignment.Center, content = dot)
                if (on) ChosenBadge(Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp), size = 15.dp)
            }
            PanelText(name, Modifier.padding(top = 4.dp), size = 11.5f, color = if (on) ink else dim(), weight = if (on) FontWeight.Medium else FontWeight.Normal)
        }
    }
    @Composable
    fun plain(c: Color) = Box(Modifier.fillMaxSize().clip(CircleShape).background(c).border(1.dp, edge(), CircleShape))
    Box {
        Row(Modifier.fillMaxWidth()) {
            one(none, value == null, { onPick(null) }) {
                Box(
                    Modifier.fillMaxSize().clip(CircleShape).background(follows.toComposeColor()).border(1.dp, edge(), CircleShape)
                        .drawBehind { drawLine(Color(0xFFD9738F), Offset(size.width * 0.82f, size.height * 0.18f), Offset(size.width * 0.18f, size.height * 0.82f), 1.6.dp.toPx()) },
                )
            }
            for ((name, c) in PAPERS) one(stringResource(name), value == c, { onPick(c) }) { plain(c.toComposeColor()) }
            one(stringResource(R.string.colour_choose), own, { picking = true }) { OwnColourDot(value?.takeIf { own }?.toComposeColor(), Modifier.fillMaxSize()) }
        }
        if (picking) KeptColourPicker(value ?: follows, store, SwatchRole.PAPER, { picking = false }) { onPick(it) }
    }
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
