package com.xnotes.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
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
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.accentWash
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.nested
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.segment
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor

/*
 * The pieces of the settings panel both bars' gear opens: a front page of the controls reached for
 * while writing, and rows that slide into pages of their own. The note's and the canvas's panels
 * are built from these, so the two read as one design.
 */

/** How wide the gear's panel stands. */
internal val PANEL_WIDTH = 368.dp

/**
 * Set inside a menu, a popover or a side panel: there the sheet is the pale ground and the cards on it are white,
 * as in a window. A dialog is a white sheet of its own.
 */
internal val LocalOnGreySheet = androidx.compose.runtime.staticCompositionLocalOf { false }

/** The sheet under a menu's cards, which [LocalOnGreySheet] tells them they lie on. */
@Composable
internal fun menuSheet(): Color = panelColors(greySheet = true).sheet

/** The [sheet], a [card] on it, a chip [raised] off a card, and the [well] that fills a control: a stepper, a track, a field. */
internal class PanelColors(val sheet: Color, val card: Color, val raised: Color, val well: Color)

@Composable
internal fun panelColors(greySheet: Boolean = LocalOnGreySheet.current): PanelColors {
    val p = LocalPalette.current
    // On glass the sheet is the glass itself and cards are faint plates on it.
    if (com.xnotes.ui.glass.LocalOnGlass.current) {
        return if (p.isDark) PanelColors(Color.Transparent, Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.22f))
        else PanelColors(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.07f), Color.Black.copy(alpha = 0.06f))
    }
    val fill = p.fill.toComposeColor()
    val raised = fill.compositeOver(p.plate.toComposeColor())
    return when {
        p.isDark || greySheet -> PanelColors(p.ground.toComposeColor(), p.plate.toComposeColor(), raised, fill)
        else -> PanelColors(p.sheet.toComposeColor(), p.ground.toComposeColor(), raised, fill)
    }
}

/** The gear, [label] under it on a bar that names its buttons, and the panel [content] fills while [open]. */
@Composable
internal fun SettingsButton(name: String, open: Boolean, onOpen: (Boolean) -> Unit, pinned: Boolean = false, labelled: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    // Pinned, the panel lets the page be used and only the gear or Back closes it.
    BackHandler(enabled = open && pinned) { onOpen(false) }
    Box {
        // One word under its icon, like the rest of the bar; it is still spoken in full.
        ToolbarIcon(XnotesIcons.sliders, name, active = open, label = if (labelled) stringResource(R.string.toolbar_settings_chip) else null, spoken = name) { onOpen(!open) }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { if (!pinned) onOpen(false) },
            shape = MaterialTheme.shapes.large,
            containerColor = menuSheet(),
            inWindow = true,
            pinned = pinned,
        ) {
            OnPopover { Column(Modifier.width(PANEL_WIDTH).padding(start = POPOVER_IN, end = POPOVER_IN, bottom = 6.dp), content = content) }
        }
    }
}

/** Back on a menu's sub-page goes where its own arrow does, a page up, and leaves the menu open. */
@Composable
internal fun PageBack(onBack: () -> Unit) = BackHandler(onBack = onBack)

/** Shows [page], each with a state of its own; a deeper one, by its [depth], comes from a little toward the end, and goes back there. */
@Composable
internal fun <P : Enum<P>> PanelPages(page: P, depth: (P) -> Int, content: @Composable ColumnScope.(P) -> Unit) =
    Turning(page, page, { a, b -> deeper(depth(a), depth(b)) }) { Column(Modifier.fillMaxWidth()) { content(it) } }

/** A block of related controls: a white plate on the ground of a window or a popover. */
@Composable
internal fun PanelCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    // In a menu of plain rows the sheet itself is the plate.
    if (LocalPlainMenu.current) {
        Column(modifier.fillMaxWidth().padding(padding), content = content)
        return
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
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

/** A small heading over a group, with room for a value or a link at its [end]. */
@Composable
internal fun PanelCaption(text: String, modifier: Modifier = Modifier, gap: Dp = 0.dp, end: (@Composable RowScope.() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = gap).height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = LocalPalette.current.textDim.toComposeColor(),
            fontSize = CAPTION_TEXT,
            letterSpacing = 0.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        end?.invoke(this)
    }
}

/** The quiet figure at a caption's end, such as an edge's percentage. */
@Composable
internal fun CaptionValue(text: String) {
    Text(text, color = LocalPalette.current.textDim.toComposeColor(), fontSize = CAPTION_TEXT, letterSpacing = 0.sp, maxLines = 1)
}

/** A circular button on a card, such as the page arrows. */
@Composable
internal fun RoundButton(
    icon: ImageVector, label: String, size: Dp = 44.dp, picture: Dp = 20.dp, enabled: Boolean = true, shortcut: String? = null, selected: Boolean = false, onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Tooltip(label, shortcut = shortcut) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(if (selected) palette.accentWash.toComposeColor() else panelColors().well)
                .marked(selected)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = (if (!enabled) palette.textFaint else if (selected) palette.accentInk else palette.text).toComposeColor(), modifier = Modifier.size(picture))
        }
    }
}

/** A choice or action chip: a small capsule, on the accent's wash while [selected]. */
@Composable
internal fun PanelChip(text: String, selected: Boolean = false, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val fg = when {
        !enabled -> palette.textFaint
        selected -> palette.accentInk
        else -> palette.text
    }.toComposeColor()
    Row(
        Modifier
            .height(36.dp)
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) palette.accentWash.toComposeColor() else panelColors().well)
            .marked(selected)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Text(text, color = fg, fontSize = 15.sp, letterSpacing = 0.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
    }
}

/**
 * A row of [count] segments, equal unless [weight] says otherwise, the [selected] one lifted off the track;
 * [segment] draws each. With none picked nothing is lifted. A new pick has the lifted one [slide] over to it.
 */
@Composable
internal fun PanelSegmented(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    height: Dp = 32.dp,
    weight: (Int) -> Float = { 1f },
    shape: androidx.compose.foundation.shape.CornerBasedShape = MaterialTheme.shapes.small,
    slide: Boolean = true,
    segment: @Composable (index: Int, on: Boolean) -> Unit,
) {
    val palette = LocalPalette.current
    val inner = shape.nested(2.dp, LocalDensity.current)
    val lifted = palette.segment.toComposeColor()
    val pill = remember { Slide() }
    pill.to(selected, slide)
    Row(
        Modifier
            .fillMaxWidth()
            .selectableGroup()
            .clip(shape)
            .background(panelColors().well)
            .padding(2.dp)
            .then(with(pill) {
                Modifier.mark {
                    val lid = inner.createOutline(it, layoutDirection, this)
                    // White on the pale track, told apart by the line of shade under it.
                    translate(top = 1.dp.toPx()) { drawOutline(lid, Color.Black, alpha = 0.09f) }
                    drawOutline(lid, lifted)
                }
            }),
    ) {
        for (i in 0 until count) {
            val on = i == selected
            Box(
                Modifier
                    .weight(weight(i))
                    .height(height)
                    .then(with(pill) { Modifier.spot(i) })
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
internal fun PanelSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, height: Dp = 32.dp, weight: (Int) -> Float = { 1f }, slide: Boolean = true) {
    val palette = LocalPalette.current
    PanelSegmented(options.size, selected, onSelect, height, weight, slide = slide) { i, on ->
        Text(
            options[i],
            color = palette.text.toComposeColor(),
            fontSize = 14.sp,
            // Its words share one width, so they stand no further apart than they must.
            letterSpacing = 0.sp,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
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
            .heightIn(min = if (note != null) 60.dp else 50.dp)
            .switches(checked, enabled, onChange)
            .padding(horizontal = PLATE_IN),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = (if (enabled) palette.text else palette.textFaint).toComposeColor(), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(label, color = (if (enabled) palette.text else palette.textFaint).toComposeColor(), fontSize = ROW_TEXT, letterSpacing = 0.sp)
            if (note != null) Text(note, color = palette.textDim.toComposeColor(), fontSize = NOTE_TEXT, letterSpacing = 0.sp)
        }
        RowSwitch(checked, enabled)
    }
}

/** How far in a plate's words start, in a menu or a popover. */
internal val PLATE_IN = 16.dp

/** How far in the plates of a popover lie. */
internal val POPOVER_IN = 12.dp

/** The hairline between rows of a card, inset from its start and, no further than the rows' ends, from its end. */
@Composable
internal fun CardDivider(start: Dp = lineIn()) {
    if (LocalPlainMenu.current) return
    Box(Modifier.fillMaxWidth().padding(start = start, end = minOf(start, ROW_IN)).height(1.dp).background(LocalPalette.current.rule.toComposeColor()))
}

/** A labelled mark that is on or off. */
@Composable
internal fun PanelCheck(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RoundCheck(checked)
        Text(label, color = LocalPalette.current.text.toComposeColor(), fontSize = ROW_TEXT, letterSpacing = 0.sp)
    }
}

/** Whether the gear offers Hide tabs: tabs are in use, or the strip is hidden. */
internal fun tabTileShown(tabs: OpenTabs): Boolean = tabs.enabled || tabs.hidden

/** Hides the tab strip or brings it back. */
@Composable
internal fun HideTabsLine(tabs: OpenTabs) = SwitchLine(stringResource(R.string.hide_tabs), tabs.hidden) { tabs.toggleHidden() }

/** Full screen, its key named where there is a keyboard. */
@Composable
internal fun FullscreenLine(on: Boolean, onToggle: () -> Unit) = SwitchLine(stringResource(R.string.toolbar_fullscreen), on, key = Keys.FULLSCREEN) { onToggle() }

/** The zoom: what it stands at, and out and in. */
@Composable
internal fun ZoomLine(percent: Int, enabled: Boolean, onOut: () -> Unit, onIn: () -> Unit) = PanelLine(stringResource(R.string.title_zoom)) {
    StepBox(
        XnotesIcons.minus, stringResource(R.string.zoom_out), onOut, XnotesIcons.plus, stringResource(R.string.zoom_in), onIn,
        enabled = enabled, lessKey = Keys.ZOOM_OUT, moreKey = Keys.ZOOM_IN,
    ) { LineValue(percentText(percent)) }
}

/** What a row is set to, in quiet words before its control. */
@Composable
internal fun LineValue(text: String, modifier: Modifier = Modifier) = PanelText(text, modifier, color = LocalPalette.current.textDim.toComposeColor())
