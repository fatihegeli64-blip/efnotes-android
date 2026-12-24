package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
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
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt

/*
 * Efnotes: what the settings, the Cloud page and a note's panels draw their choices with, so a choice
 * looks the same wherever it is made: a row led by its icon on an accent tile, a picture of each answer,
 * a pill for each thing that is on or off, and the chip that puts a page back to its defaults.
 */

/** How far a row's words start from the card's edge when an icon leads it. */
internal val ICON_ROW_INSET = 68.dp

/** The palest wash of the accent: behind a row's icon, a chosen tile or a pill that is on. */
@Composable
internal fun softAccent(): Color = LocalPalette.current.let { it.accent.toComposeColor().copy(alpha = if (it.isDark) 0.20f else 0.11f) }

/** The accent wash a preview lies on, the same in every page that has one. */
@Composable
internal fun previewWash(): Brush {
    val palette = LocalPalette.current
    val a = palette.accent.toComposeColor()
    val card = cardFill()
    fun tint(k: Float) = a.copy(alpha = if (palette.isDark) k * 1.1f else k).compositeOver(card)
    return Brush.linearGradient(listOf(tint(0.20f), tint(0.10f), tint(0.17f)))
}

/** The white of a card warming to the accent at its end, behind the one thing a page is about. */
@Composable
internal fun heroWash(): Brush = LocalPalette.current.let {
    val card = cardFill()
    Brush.linearGradient(0.3f to card, 1f to it.accent.toComposeColor().copy(alpha = if (it.isDark) 0.22f else 0.13f).compositeOver(card))
}

/** The green of something that is as it should be. */
@Composable
internal fun goodGreen(): Color = if (LocalPalette.current.isDark) Color(0xFF55B783) else Color(0xFF2E8B57)

/** A row's icon on its tile. */
@Composable
internal fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, fill: Color? = null, ink: Color? = null) {
    val palette = LocalPalette.current
    Box(
        modifier.size(38.dp).clip(MaterialTheme.shapes.medium).background(if (enabled) fill ?: softAccent() else panelColors().well),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) ink ?: palette.accent.toComposeColor() else palette.disabled.toComposeColor(), modifier = Modifier.size(20.dp)) }
}

/** The tick at a chosen tile's corner, ringed in the card it stands on. */
@Composable
internal fun ChosenBadge(modifier: Modifier = Modifier, fill: Color? = null, size: Dp = 20.dp, ring: Color = cardFill()) {
    val palette = LocalPalette.current
    Box(
        modifier.size(size + 4.dp).background(ring, CircleShape).padding(2.dp).background(fill ?: palette.accent.toComposeColor(), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(XnotesIcons.check, null, tint = if (fill != null) Color.White else palette.onAccent.toComposeColor(), modifier = Modifier.size(size * 0.62f)) }
}

/** One answer drawn as a [picture] over its [label]; the chosen one is outlined in the accent and, but for the smallest, ticked with a [badge]. */
@Composable
internal fun PictureTile(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    badge: Boolean = true,
    onClick: () -> Unit,
    picture: @Composable () -> Unit,
) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    val accent = palette.accent.toComposeColor()
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().clip(shape)
                .then(if (selected) Modifier.background(accent.copy(alpha = 0.05f)) else Modifier)
                .border(if (selected) 2.dp else 1.dp, if (selected) accent else palette.border.toComposeColor(), shape)
                .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .padding(start = 8.dp, end = 8.dp, top = 11.dp, bottom = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            picture()
            Text(
                label, color = if (selected) accent else (if (enabled) palette.text else palette.disabled).toComposeColor().copy(alpha = if (enabled) 0.8f else 1f),
                fontSize = 13.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected && badge) ChosenBadge(Modifier.align(Alignment.TopEnd).offset(8.dp, (-8).dp))
    }
}

/** [count] tiles in rows of [columns], every one as wide as the next. */
@Composable
internal fun TileGrid(count: Int, columns: Int, modifier: Modifier = Modifier, gap: Dp = 10.dp, tile: @Composable (index: Int, modifier: Modifier) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        for (row in 0 until count step columns) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (i in row until row + columns) if (i < count) tile(i, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** A pill for something that is on or off, ticked and washed in the accent while on; [tight] where a row of them has little room. */
@Composable
internal fun CheckPill(label: String, on: Boolean, icon: ImageVector? = null, height: Dp = 36.dp, tight: Boolean = false, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val ink = if (on) palette.accent.toComposeColor() else palette.textDim.toComposeColor()
    Row(
        Modifier.height(height).clip(CircleShape)
            .then(if (on) Modifier.background(softAccent()) else Modifier)
            .border(1.dp, if (on) palette.accent.toComposeColor().copy(alpha = 0.35f) else palette.border.toComposeColor(), CircleShape)
            .toggleable(on, role = Role.Checkbox) { onClick() }
            .padding(start = if (tight) 9.dp else if (icon != null || on) 10.dp else 13.dp, end = if (tight) 10.dp else if (icon != null && on) 11.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 6.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = ink, modifier = Modifier.size(16.dp))
        else if (on) Icon(XnotesIcons.check, null, tint = ink, modifier = Modifier.size(13.dp))
        Text(label, color = ink, fontSize = if (tight) 12.5.sp else 13.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (icon != null && on) Icon(XnotesIcons.check, null, tint = ink, modifier = Modifier.size(13.dp))
    }
}

/**
 * A page's Reset, at the end of its title. It stands where a finger passes, so it asks before it puts
 * anything back, unless what it resets is in view and quickly put right again.
 */
@Composable
internal fun ResetChip(what: String, ask: Boolean = true, onReset: () -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    var asking by remember { mutableStateOf(false) }
    Box(
        Modifier.height(36.dp).clip(shape).background(cardFill())
            .border(1.dp, palette.border.toComposeColor(), shape)
            .clickable(role = Role.Button) { if (ask) asking = true else onReset() }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(R.string.reset), color = palette.text.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
    if (asking) SheetDialog(
        title = stringResource(R.string.pref_reset_ask, what),
        onDismiss = { asking = false },
        text = stringResource(R.string.pref_reset_ask_body),
        foot = {
            ConfirmButtons(stringResource(R.string.reset), { asking = false }) {
                asking = false
                onReset()
            }
        },
    )
}

/** A small heading over a control inside a card, with its [info] and what it is set to at the [end]. */
@Composable
internal fun CardLabel(text: String, modifier: Modifier = Modifier, info: String? = null, end: String? = null, note: String? = null) {
    val palette = LocalPalette.current
    Row(modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = palette.text.toComposeColor().copy(alpha = 0.8f), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (info != null) InfoButton(text, info)
        Spacer(Modifier.weight(1f))
        if (end != null) Text(end, color = palette.accent.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (note != null) Text(note, color = palette.textDim.toComposeColor(), fontSize = 12.5.sp, letterSpacing = 0.sp, maxLines = 1)
    }
}

/** The quiet words over a field. */
@Composable
internal fun FieldCaption(text: String, top: Dp = 0.dp) {
    Text(
        text, color = LocalPalette.current.textDim.toComposeColor(), fontSize = 12.sp, letterSpacing = 0.sp, maxLines = 1,
        modifier = Modifier.padding(top = top, bottom = 6.dp),
    )
}

/** A bordered box inside a card, for one of a few things set side by side. */
@Composable
internal fun InsetCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Column(modifier.clip(shape).border(1.dp, LocalPalette.current.border.toComposeColor(), shape).padding(14.dp)) { content() }
}

/** [a] beside [b] where the page has room for both, one under the other where it does not. */
@Composable
internal fun SideBySide(gap: Dp = 12.dp, a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) {
    if (LocalPrefNarrow.current) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        a(Modifier.fillMaxWidth())
        b(Modifier.fillMaxWidth())
    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        a(Modifier.weight(1f))
        b(Modifier.weight(1f))
    }
}

/** A dot of colour. */
@Composable
internal fun Dot(color: Color, size: Dp = 14.dp) {
    Box(Modifier.size(size).background(color, CircleShape))
}

/** A short rounded bar, as the previews draw a tool or a line of text with. */
@Composable
internal fun Dash(color: Color, width: Dp, height: Dp = 3.dp) {
    Box(Modifier.width(width).height(height).background(color, RoundedCornerShape(height / 2)))
}

/** A slider beside its [label], its value at the end in the accent, with a [note] under the track where it needs one; it lands on whole [step]s when given one. */
@Composable
internal fun LabelSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float = 0f, note: String? = null, onChange: (Float) -> Unit) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = palette.text.toComposeColor(), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(SLIDER_LABEL))
            Slider(
                value = value.coerceIn(range.start, range.endInclusive),
                onValueChange = onChange,
                valueRange = range,
                steps = if (step > 0f) (((range.endInclusive - range.start) / step).roundToInt() - 1).coerceAtLeast(0) else 0,
                colors = if (step > 0f) NoTicks else SliderDefaults.colors(),
                modifier = Modifier.weight(1f).height(36.dp),
            )
            Text(
                "%.0f".format(value), color = palette.accent.toComposeColor(), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(38.dp),
            )
        }
        if (note != null) Text(note, color = palette.textDim.toComposeColor(), fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(start = SLIDER_LABEL, bottom = 14.dp))
    }
}

private val SLIDER_LABEL = 92.dp
