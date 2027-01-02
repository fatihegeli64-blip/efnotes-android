package com.xnotes.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.settings.Look
import com.xnotes.settings.MaterialColourMode
import com.xnotes.settings.Preferences
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Efnotes: the theme colours: three calm, professional ones first, then the web app's, in its order. */
private val EFNOTES_THEMES = listOf(
    R.string.look_graphite to 0x4b5563, R.string.look_navy to 0x2f4a6d, R.string.look_sage to 0x5b7b6b,
    R.string.look_indigo to 0x4f46e5, R.string.look_ocean to 0x0b7fd6, R.string.look_emerald to 0x0f9d74,
    R.string.look_rose to 0xe0457b, R.string.look_classic to 0x876b55, R.string.look_plum to 0xb0577f,
    R.string.look_peach to 0xe07b2e, R.string.look_lavender to 0x7c4dce, R.string.look_teal to 0x2f8f9d,
).map { (name, v) -> name to Rgba((v shr 16) and 255, (v shr 8) and 255, v and 255) }

/** The name of the theme colour [p] has, or that it is one of your own. */
@Composable
internal fun themeColourName(p: Preferences): String {
    val named = EFNOTES_THEMES.firstOrNull { p.materialMode == MaterialColourMode.CUSTOM && it.second == p.materialAccent }
    val look = if (named != null || p.materialMode != MaterialColourMode.CUSTOM) null else Look.entries.firstOrNull { it.accent == p.materialAccent }
    return stringResource(named?.first ?: look?.labelRes ?: R.string.look_custom)
}

/** The theme colours to pick from, and every other for one of your own, seven to a line. */
@Composable
internal fun ThemeColours(p: Preferences, update: (Preferences) -> Unit) {
    val preset = p.materialMode == MaterialColourMode.CUSTOM
    val custom = !preset || EFNOTES_THEMES.none { it.second == p.materialAccent }
    var picking by remember { mutableStateOf(false) }
    fun pick(c: Rgba) = update(p.copy(materialMode = MaterialColourMode.CUSTOM, materialAccent = c, materialSurface = null, bookBoard = null))
    TileGrid(EFNOTES_THEMES.size + 1, THEMES_A_LINE, Modifier.selectableGroup(), gap = 0.dp, rowGap = 2.dp) { i, m ->
        Box(m, contentAlignment = Alignment.Center) {
            if (i < EFNOTES_THEMES.size) {
                val (name, c) = EFNOTES_THEMES[i]
                val on = preset && p.materialAccent == c
                ThemeDot(stringResource(name), on, { pick(c) }) { ColourDot(c.toComposeColor(), on, THEME_DOT) }
            } else {
                ThemeDot(stringResource(R.string.material_custom_colour), custom, { picking = true }) { RainbowDot(p.materialAccent.toComposeColor().takeIf { custom }, THEME_DOT) }
                if (picking) ColorPickerPopup(p.materialAccent, emptyList(), { picking = false }) { pick(it) }
            }
        }
    }
}

private const val THEMES_A_LINE = 7
private val THEME_DOT = 30.dp

/** The touch round a theme colour called [name]. */
@Composable
private fun ThemeDot(name: String, on: Boolean, onClick: () -> Unit, dot: @Composable () -> Unit) =
    Box(Modifier.size(44.dp).clip(CircleShape).semantics { contentDescription = name }.selectable(on, role = Role.RadioButton, onClick = onClick), contentAlignment = Alignment.Center) { dot() }
