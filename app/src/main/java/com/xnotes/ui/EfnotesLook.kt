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
 * Efnotes: the appearance card as the web app has it: a preview of the desk, the bar and the book,
 * the theme colour, light / dark / automatic, the desk, and the bar's look.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EfnotesLookCard(p: Preferences, update: (Preferences) -> Unit, updateHome: (Preferences) -> Unit) {
    val palette = LocalPalette.current
    val ink = palette.text.toComposeColor()
    val dim = palette.textDim.toComposeColor()
    val accent = palette.accent.toComposeColor()
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // The preview: the desk as picked, a bar, and the book in the theme colour.
        val look = palette.copy(deskStyle = p.deskStyle)
        Box(
            Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(14.dp))
                .drawBehind { drawEfnotesDesk(look.deskLayers()) },
        ) {
            Row(
                Modifier.align(Alignment.TopCenter).padding(start = 16.dp, end = 16.dp, top = 11.dp).fillMaxWidth().height(26.dp)
                    .shadow(4.dp, RoundedCornerShape(13.dp))
                    .background(if (palette.isDark) Color(0xE6222430) else Color(0xDBFFFFFF), RoundedCornerShape(13.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val dash = if (palette.isDark) Color(0xFFC9CCD9) else Color(0xFF9AA0B2)
                repeat(4) { Box(Modifier.size(12.dp, 4.dp).background(dash, RoundedCornerShape(2.dp))) }
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(12.dp, 4.dp).background(dash, RoundedCornerShape(2.dp)))
            }
            Row(
                Modifier.align(Alignment.TopCenter).padding(top = 46.dp).size(118.dp, 58.dp)
                    .shadow(8.dp, RoundedCornerShape(6.dp))
                    .background(palette.bookCover.toComposeColor(), RoundedCornerShape(6.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                repeat(2) {
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Color(0xFFFBF6EA)).drawBehind {
                            var y = 7.dp.toPx()
                            while (y < size.height) {
                                drawRect(Color(0xFFE4DDCC), topLeft = androidx.compose.ui.geometry.Offset(0f, y), size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
                                y += 7.dp.toPx()
                            }
                        },
                    )
                }
            }
        }

        // Theme colour.
        LookLabel(stringResource(R.string.look_theme_colour))
        var picking by remember { mutableStateOf(false) }
        val custom = p.materialMode == MaterialColourMode.SYSTEM || EFNOTES_THEMES.none { it.second == p.materialAccent }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((_, c) in EFNOTES_THEMES) {
                val on = p.materialMode == MaterialColourMode.CUSTOM && p.materialAccent == c
                ThemeDot(on, accent, c.toComposeColor()) {
                    update(p.copy(materialMode = MaterialColourMode.CUSTOM, materialAccent = c, materialSurface = null))
                }
            }
            Box {
                ThemeDot(custom, accent, null) { picking = true }
                if (picking) ColorPickerPopup(p.materialAccent, emptyList(), { picking = false }) {
                    update(p.copy(materialMode = MaterialColourMode.CUSTOM, materialAccent = it, materialSurface = null))
                }
            }
        }

        // Light, dark or following the system.
        LookLabel(stringResource(R.string.look_mode))
        LookSegments(
            listOf("light" to stringResource(R.string.look_mode_light), "dark" to stringResource(R.string.look_mode_dark), "system" to stringResource(R.string.look_mode_auto)),
            if (p.uiAppearance == "oled") "dark" else p.uiAppearance,
        ) { update(p.copy(uiAppearance = it)) }

        // The desk.
        LookLabel(stringResource(R.string.look_desk))
        val deskNames = listOf(R.string.look_desk_plain, R.string.look_desk_glow, R.string.look_desk_aurora, R.string.look_desk_night)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Preferences.DESK_STYLES.forEachIndexed { i, k ->
                val on = p.deskStyle == k
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { update(p.copy(deskStyle = k)) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        Modifier.fillMaxWidth().height(46.dp)
                            .then(if (on) Modifier.border(2.dp, accent, RoundedCornerShape(12.dp)).padding(4.dp) else Modifier.padding(4.dp))
                            .clip(RoundedCornerShape(9.dp))
                            .drawBehind { drawEfnotesDesk(palette.deskLayers(k)) },
                    )
                    Text(stringResource(deskNames[i]), color = if (on) ink else dim, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // The bar: glass where the system can blur behind it, plain otherwise.
        if (Build.VERSION.SDK_INT >= 31) {
            LookLabel(stringResource(R.string.look_toolbar))
            LookSegments(
                listOf("glass" to stringResource(R.string.look_bar_glass), "plain" to stringResource(R.string.look_bar_plain)),
                if (p.liquidGlass) "glass" else "plain",
            ) { updateHome(p.copy(liquidGlass = it == "glass")) }
        }
    }
}

@Composable
private fun LookLabel(text: String) {
    Text(text, color = LocalPalette.current.text.toComposeColor(), fontSize = 14.sp, fontWeight = FontWeight.Medium)
}

/** A round theme colour, ringed in the accent while chosen; with no [fill] it is the custom colour's +. */
@Composable
private fun ThemeDot(on: Boolean, ring: Color, fill: Color?, onClick: () -> Unit) {
    val dim = LocalPalette.current.textDim.toComposeColor()
    Box(
        Modifier.size(38.dp).clip(CircleShape)
            .then(if (on) Modifier.border(2.dp, ring, CircleShape) else Modifier)
            .clickable(onClick = onClick)
            .padding(4.dp).clip(CircleShape)
            .then(
                if (fill != null) Modifier.background(fill)
                else Modifier.background(Brush.sweepGradient(listOf(Color(0xFFE0457B), Color(0xFFE07B2E), Color(0xFF0F9D74), Color(0xFF0B7FD6), Color(0xFF7C4DCE), Color(0xFFE0457B)))),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (fill == null) {
            Box(Modifier.size(18.dp).background(Color.White.copy(alpha = 0.9f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(XnotesIcons.plus, null, tint = dim, modifier = Modifier.size(13.dp))
            }
        }
    }
}

/** A row of choices in one rounded strip, the chosen one filled in the accent. */
@Composable
private fun <T> LookSegments(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    val palette = LocalPalette.current
    val track = palette.text.toComposeColor().copy(alpha = 0.07f)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(track).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for ((k, label) in options) {
            val on = k == selected
            Box(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(9.dp))
                    .background(if (on) palette.accent.toComposeColor() else Color.Transparent)
                    .clickable { onPick(k) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (on) palette.onAccent.toComposeColor() else palette.text.toComposeColor(),
                    fontSize = 13.5.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}
