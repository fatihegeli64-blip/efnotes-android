package com.xnotes.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.settings.MaterialColourMode
import com.xnotes.settings.Preferences
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.bookCover
import com.xnotes.ui.theme.deskLayers
import com.xnotes.ui.theme.toComposeColor

/** Efnotes: the theme colours: three calm, professional ones first, then the web app's, in its order. */
private val EFNOTES_THEMES = listOf(
    R.string.look_graphite to 0x4b5563, R.string.look_navy to 0x2f4a6d, R.string.look_sage to 0x5b7b6b,
    R.string.look_indigo to 0x4f46e5, R.string.look_ocean to 0x0b7fd6, R.string.look_emerald to 0x0f9d74,
    R.string.look_rose to 0xe0457b, R.string.look_classic to 0x876b55, R.string.look_plum to 0xb0577f,
    R.string.look_peach to 0xe07b2e, R.string.look_lavender to 0x7c4dce, R.string.look_teal to 0x2f8f9d,
).map { (name, v) -> name to Rgba((v shr 16) and 255, (v shr 8) and 255, v and 255) }

/**
 * Efnotes: the head of the appearance page: the desk, the bar and an open book as they will look, over
 * the theme colours.
 */
@Composable
internal fun EfnotesLookCard(p: Preferences, update: (Preferences) -> Unit) {
    val palette = LocalPalette.current
    val look = palette.copy(deskStyle = p.deskStyle)
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(158.dp).drawBehind { drawEfnotesDesk(look.deskLayers()) }) {
            val ink = palette.text.toComposeColor().copy(alpha = 0.8f)
            Row(
                Modifier.align(Alignment.TopCenter).padding(start = 20.dp, end = 20.dp, top = 15.dp).fillMaxWidth().height(36.dp)
                    .shadow(5.dp, RoundedCornerShape(18.dp))
                    .background(if (palette.isDark) Color(0xF0222430) else Color(0xF2FFFFFF), RoundedCornerShape(18.dp))
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(15.dp),
            ) {
                for (icon in listOf(XnotesIcons.pan, XnotesIcons.lasso, XnotesIcons.eraser, XnotesIcons.sticker)) Icon(icon, null, tint = ink, modifier = Modifier.size(17.dp))
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(30.dp, 24.dp).background(palette.accent.toComposeColor(), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                    Icon(XnotesIcons.settings, null, tint = palette.onAccent.toComposeColor(), modifier = Modifier.size(15.dp))
                }
            }
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 64.dp).size(196.dp, 84.dp)
                    .shadow(8.dp, RoundedCornerShape(7.dp))
                    .background(palette.bookCover.toComposeColor(), RoundedCornerShape(7.dp))
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                repeat(2) { Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFBF6EA), RoundedCornerShape(3.dp)).ruled(9.dp, Color(0xFFE4DDCC))) }
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)) {
            val named = EFNOTES_THEMES.firstOrNull { p.materialMode == MaterialColourMode.CUSTOM && it.second == p.materialAccent }
            CardLabel(stringResource(R.string.look_theme_colour), end = stringResource(if (named != null) named.first else R.string.look_custom))
            ThemeColours(p, update)
        }
    }
}

/** The theme colours to pick from, and a wheel for one of your own; on one line where they fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemeColours(p: Preferences, update: (Preferences) -> Unit) {
    val accent = LocalPalette.current.accent.toComposeColor()
    val custom = p.materialMode == MaterialColourMode.SYSTEM || EFNOTES_THEMES.none { it.second == p.materialAccent }
    var picking by remember { mutableStateOf(false) }
    fun pick(c: Rgba) = update(p.copy(materialMode = MaterialColourMode.CUSTOM, materialAccent = c, materialSurface = null))
    @Composable
    fun dots() {
        for ((name, c) in EFNOTES_THEMES) ThemeDot(p.materialMode == MaterialColourMode.CUSTOM && p.materialAccent == c, accent, c.toComposeColor(), stringResource(name)) { pick(c) }
        Box {
            ThemeDot(custom, accent, null, stringResource(R.string.material_custom_colour)) { picking = true }
            if (picking) ColorPickerPopup(p.materialAccent, emptyList(), { picking = false }) { pick(it) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // A full line spreads to both edges; a broken one keeps its dots together.
        if (maxWidth >= 44.dp * (EFNOTES_THEMES.size + 1)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { dots() }
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { dots() }
    }
}

/** A round theme colour called [name], ringed in the accent and ticked while chosen; with no [fill] it is the custom colour's +. */
@Composable
internal fun ThemeDot(on: Boolean, ring: Color, fill: Color?, name: String? = null, onClick: () -> Unit) {
    val dim = LocalPalette.current.textDim.toComposeColor()
    Box(
        Modifier.size(38.dp).clip(CircleShape)
            .then(if (on) Modifier.border(2.dp, ring, CircleShape) else Modifier)
            .then(if (name != null) Modifier.semantics { contentDescription = name } else Modifier)
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .padding(4.dp).clip(CircleShape)
            .then(
                if (fill != null) Modifier.background(fill)
                else Modifier.background(Brush.sweepGradient(listOf(Color(0xFFE0457B), Color(0xFFE07B2E), Color(0xFF0F9D74), Color(0xFF0B7FD6), Color(0xFF7C4DCE), Color(0xFFE0457B)))),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (fill != null) {
            if (on) Icon(XnotesIcons.check, null, tint = if (fill.luminance() > 0.6f) Color(0xFF2B2830) else Color.White, modifier = Modifier.size(17.dp))
        } else {
            Box(Modifier.size(18.dp).background(Color.White.copy(alpha = 0.9f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(XnotesIcons.plus, null, tint = dim, modifier = Modifier.size(13.dp))
            }
        }
    }
}
