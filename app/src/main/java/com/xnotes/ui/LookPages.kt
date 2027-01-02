package com.xnotes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.settings.BarSkin
import com.xnotes.settings.InkSet
import com.xnotes.settings.Look
import com.xnotes.settings.PenLook
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: the settings' pages of how things look, each a list of the choices as they will be seen.
 */

internal val PenLook.labelRes: Int
    get() = when (this) {
        PenLook.CLASSIC -> R.string.look_classic
        PenLook.PASTEL -> R.string.look_pastel
        PenLook.ROSE -> R.string.look_rose
        PenLook.SEA -> R.string.look_sea
        PenLook.WOOD -> R.string.look_wood
        PenLook.BLACK -> R.string.look_black
    }

internal val Look.labelRes: Int
    get() = when (this) {
        Look.PLAIN -> R.string.look_plain
        Look.ROSE -> R.string.look_rose
        Look.LAVENDER -> R.string.look_lavender
        Look.SEA -> R.string.look_sea
        Look.FOREST -> R.string.look_forest
        Look.COFFEE -> R.string.look_coffee
        Look.NIGHT -> R.string.look_desk_night
    }

internal val InkSet.labelRes: Int
    get() = when (this) {
        InkSet.CLASSIC -> R.string.look_classic
        InkSet.PASTEL -> R.string.look_pastel
        InkSet.VIVID -> R.string.look_vivid
        InkSet.EARTH -> R.string.look_earth
        InkSet.SEA -> R.string.look_sea
        InkSet.FOREST -> R.string.look_forest
        InkSet.ROSE -> R.string.look_rose
        InkSet.LAVENDER -> R.string.look_lavender
        InkSet.OWN -> R.string.ink_set_own
    }

/** One look of a few: its [name] over a [picture] of it as wide as the page, ringed while it is the one in use. */
@Composable
private fun LookChoice(name: String, on: Boolean, onClick: () -> Unit, picture: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = onClick)) {
        PanelText(name, Modifier.padding(start = 10.dp, bottom = 3.dp), size = 15f, weight = if (on) FontWeight.SemiBold else FontWeight.Normal)
        // A picture of the bar: nothing in it can be pressed, so nothing in it is read out.
        Box(Modifier.fillMaxWidth().ringed(on, gap = 5.dp, corner = 20.dp).clearAndSetSemantics {}) { picture() }
    }
}

private val CHOICES_APART = 12.dp

@Composable
internal fun BarSkinPage(s: PrefsState, onBack: () -> Unit) {
    val p = s.prefs
    PrefPage(stringResource(R.string.pref_bar_skin), onBack) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(CHOICES_APART)) {
            BarSkin.entries.forEachIndexed { i, skin ->
                val look = p.toolbarLook.copy(skin = skin)
                LookChoice(stringResource(skin.labelRes), skin == p.toolbarLook.skin, { s.updateHome(p.copy(toolbarLook = look)) }) { Later(i, BAR_ROOM) { LookBar(p, look) } }
            }
        }
    }
}

/** How high the bar of a [LookBar] is. */
private val BAR_ROOM = 40.dp

@Composable
internal fun PenLookPage(s: PrefsState, onBack: () -> Unit) {
    val p = s.prefs
    PrefPage(stringResource(R.string.pref_pen_look), onBack) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(CHOICES_APART)) {
            for (pens in PenLook.entries) {
                LookChoice(stringResource(pens.labelRes), pens == p.toolbarLook.pens, { s.updateHome(p.copy(toolbarLook = p.toolbarLook.copy(pens = pens))) }) { PenStrip(pens) }
            }
        }
    }
}

/** The colours a pen's menu opens on, a row for each set. */
@Composable
internal fun InkSetPage(s: PrefsState, onBack: () -> Unit) {
    val p = s.prefs
    val inks = p.inks
    val rows = InkSet.entries.mapNotNull { set -> (if (set == InkSet.OWN) inks.own else set.colours)?.let { set to it } }
    PrefPage(stringResource(R.string.pref_ink_set), onBack) {
        PanelCard(padding = PaddingValues(vertical = 4.dp)) {
            Column(Modifier.selectableGroup()) {
                for ((set, colours) in rows) InkRow(stringResource(set.labelRes), colours, set == inks.set) { s.updateHome(p.copy(inks = inks.copy(set = set))) }
            }
        }
        Spacer(Modifier.height(14.dp))
        PrefGroups(listOf(PrefGroup(listOf(actionItem(stringResource(if (inks.own == null) R.string.ink_set_make else R.string.ink_set_change)) { s.open(PrefCategory.PEN, PrefSub.OWN_INKS) }))))
    }
}

@Composable
private fun InkRow(name: String, colours: List<Rgba>, on: Boolean, onClick: () -> Unit) = Column(
    Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = onClick).padding(start = 16.dp, end = 12.dp, top = 9.dp, bottom = 10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PanelText(name, Modifier.weight(1f), size = 16f, weight = if (on) FontWeight.SemiBold else FontWeight.Normal)
        ChosenTick(on)
    }
    Dots(colours, 17.dp, 5.5.dp)
}

@Composable
private fun Dots(colours: List<Rgba>, size: Dp, gap: Dp) = Row(horizontalArrangement = Arrangement.spacedBy(gap)) { for (c in colours) ColourDot(c.toComposeColor(), false, size) }

/** The set of one's own: a tap on a colour puts another in its place, and the set is the one in use from then on. */
@Composable
internal fun OwnInksPage(s: PrefsState, onBack: () -> Unit) {
    val inks = s.prefs.inks
    val colours = inks.own ?: inks.colours
    var changing by remember { mutableStateOf<Int?>(null) }
    PrefPage(stringResource(R.string.ink_set_own), onBack) {
        PanelCard(padding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)) {
            TileGrid(colours.size, OWN_ACROSS, gap = 0.dp, rowGap = 10.dp) { i, m ->
                Box(m.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                    val c = colours[i].toComposeColor()
                    Box(Modifier.size(48.dp).clip(CircleShape).saysColour(c, false).clickable(role = Role.Button) { changing = i }, contentAlignment = Alignment.Center) { ColourDot(c, false, 36.dp) }
                }
            }
        }
    }
    changing?.let { at ->
        var kept by remember(at) { mutableStateOf<Rgba?>(null) }
        ColorPickerPopup(
            colours[at], s.editor.recentColors,
            onDismiss = {
                changing = null
                kept?.let { s.updateHome(s.prefs.copy(inks = s.prefs.inks.withOwn(at, it))) }
            },
            onPick = { kept = it },
        )
    }
}

private const val OWN_ACROSS = 4
