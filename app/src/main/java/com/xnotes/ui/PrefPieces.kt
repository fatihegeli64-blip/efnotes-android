package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.accentWash
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: what the settings, the Cloud page and a note's panels draw their choices with, so a choice
 * looks the same wherever it is made: a row led by its icon on an accent tile, a picture of each answer,
 * a pill for each thing that is on or off, and the chip that puts a page back to its defaults.
 */

/** How far a row's words start from the card's edge when an icon leads it. */
internal val ICON_ROW_INSET = 68.dp

/** The palest wash of the accent: behind a row's icon, a chosen tile or a pill that is on. */
@Composable
internal fun softAccent(): Color = LocalPalette.current.accentWash.toComposeColor()

/** The green of something that is as it should be. */
@Composable
internal fun goodGreen(): Color = if (LocalPalette.current.isDark) Color(0xFF55B783) else Color(0xFF2E8B57)

/** A row's icon, as wide as every other so the words after them line up. */
@Composable
internal fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, ink: Color? = null) {
    val palette = LocalPalette.current
    Box(modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (enabled) ink ?: navInk() else palette.textFaint.toComposeColor(), modifier = Modifier.size(22.dp))
    }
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

/** One answer drawn as a [picture] over its [label]; the chosen one is ringed in the accent. */
@Composable
internal fun PictureTile(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Float = 15f,
    onClick: () -> Unit,
    picture: @Composable () -> Unit,
) {
    Column(
        modifier.clip(MaterialTheme.shapes.extraSmall).selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.ringed(selected)) { picture() }
        PictureName(label, selected, size, top = 7.dp)
    }
}

/** [count] tiles in rows of [columns], every one as wide as the next. */
@Composable
internal fun TileGrid(count: Int, columns: Int, modifier: Modifier = Modifier, gap: Dp = 10.dp, rowGap: Dp = gap, tile: @Composable (index: Int, modifier: Modifier) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(rowGap)) {
        for (row in 0 until count step columns) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (i in row until row + columns) if (i < count) tile(i, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** A pill for something that is on or off, on the accent's wash while on; [tight] where a row of them has little room. */
@Composable
internal fun CheckPill(label: String, on: Boolean, icon: ImageVector? = null, height: Dp = 36.dp, tight: Boolean = false, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val ink = (if (on) palette.accentInk else palette.text).toComposeColor()
    Row(
        Modifier.height(height).clip(MaterialTheme.shapes.small).background(if (on) softAccent() else panelColors().well)
            .toggleable(on, role = Role.Checkbox) { onClick() }
            .padding(horizontal = if (tight) 11.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = ink, modifier = Modifier.size(18.dp))
        Text(label, color = ink, fontSize = if (tight) 14.sp else 15.sp, letterSpacing = 0.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
    }
}

/**
 * A page's Reset, at the end of its title. It stands where a finger passes, so it asks before it puts
 * anything back, unless what it resets is in view and quickly put right again.
 */
@Composable
internal fun ResetChip(what: String, ask: Boolean = true, onReset: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    AccentWord(stringResource(R.string.reset)) { if (ask) asking = true else onReset() }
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
internal fun CardLabel(text: String, modifier: Modifier = Modifier, info: String? = null, end: String? = null) {
    val palette = LocalPalette.current
    Row(modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        PanelText(text)
        if (info != null) InfoButton(text, info)
        Spacer(Modifier.weight(1f))
        if (end != null) PanelText(end, color = palette.textDim.toComposeColor())
    }
}

/** The quiet words over a field. */
@Composable
internal fun FieldCaption(text: String, top: Dp = 0.dp) {
    Text(
        text, color = LocalPalette.current.textDim.toComposeColor(), fontSize = CAPTION_TEXT, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        modifier = Modifier.padding(top = top, bottom = 8.dp),
    )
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
