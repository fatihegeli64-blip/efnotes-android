package com.xnotes.ui

import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.core.graphics.createBitmap
import com.xnotes.R
import com.xnotes.platform.AppIcon
import com.xnotes.platform.AppIcons
import com.xnotes.settings.LibraryGround
import com.xnotes.settings.UiFont
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.UiWords
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: what the app itself wears: the icon it has among the tablet's others, and what its words are set in.
 */

internal val UiFont.labelRes: Int
    get() = when (this) {
        UiFont.PLAIN -> R.string.ui_font_plain
        UiFont.ROUND -> R.string.ui_font_round
        UiFont.BOOK -> R.string.ui_font_book
        UiFont.HAND -> R.string.ui_font_hand
    }

/** How far an icon's corners go in, of its side. */
private const val ICON_ROUND = 0.27f

/** What of an adaptive icon's layers shows lies within a sixth of them on every side. */
private const val ICON_HIDDEN = 0.25f

/** [icon] with the corners the settings draw every icon with, whatever shape the launcher cuts its own to. */
@Composable
internal fun AppIconImage(icon: AppIcon, size: Dp, contentDescription: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val picture = remember(icon, px) { runCatching { context.getDrawable(icon.icon)?.layers(px)?.asImageBitmap() }.getOrNull() }
    val shape = RoundedCornerShape(ICON_ROUND * size)
    val edge = (if (LocalPalette.current.isDark) Color.White else Color.Black).copy(alpha = 0.09f)
    Box(modifier.size(size).paintedShade(3.dp, shape).clip(shape).border(1.dp, edge, shape)) { if (picture != null) Image(picture, contentDescription, Modifier.size(size)) }
}

private fun Drawable.layers(px: Int) = createBitmap(px, px).also { to ->
    val canvas = Canvas(to)
    val out = (px * ICON_HIDDEN).toInt()
    val parts = if (this is AdaptiveIconDrawable) listOfNotNull(background, foreground) else listOf(this)
    for (part in parts) {
        if (this is AdaptiveIconDrawable) part.setBounds(-out, -out, px + out, px + out) else part.setBounds(0, 0, px, px)
        part.draw(canvas)
    }
}

/** The settings' page of the app's icons; a tap has the launcher show that one. */
@Composable
internal fun AppIconPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var shown by remember { mutableStateOf(AppIcons.current(context)) }
    PrefPage(stringResource(R.string.pref_app_icon), onBack) {
        Box(Modifier.padding(top = 4.dp).selectableGroup()) {
            TileGrid(AppIcon.entries.size, 4, gap = 2.dp, rowGap = 14.dp) { i, m ->
                val icon = AppIcon.entries[i]
                val on = icon == shown
                Column(
                    m.selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { AppIcons.apply(context, icon); shown = icon },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(Modifier.ringed(on, gap = 5.dp, corner = 20.dp)) { AppIconImage(icon, 56.dp, null) }
                    PictureName(stringResource(icon.label), on, size = 13f, top = 0.dp)
                }
            }
        }
    }
}

/** The settings' page of what the app's words are set in, each a corner of the library written in it. */
@Composable
internal fun UiFontPage(s: PrefsState, onBack: () -> Unit) {
    val p = s.prefs
    PrefPage(stringResource(R.string.pref_ui_font), onBack) {
        Box(Modifier.selectableGroup()) {
            TileGrid(UiFont.entries.size, 2, gap = 8.dp, rowGap = 14.dp) { i, m ->
                val font = UiFont.entries[i]
                UiWords(font) { FontTile(font, p.uiFont == font, p.libraryGround, m) { s.updateHome(p.copy(uiFont = font)) } }
            }
        }
    }
}

private val FONT_TILE = RoundedCornerShape(14.dp)

@Composable
private fun FontTile(font: UiFont, on: Boolean, ground: LibraryGround, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val touches = remember { MutableInteractionSource() }
    val edge = (if (palette.isDark) Color.White else Color.Black).copy(alpha = 0.1f)
    val plain = if (ground == LibraryGround.PHOTO) LibraryGround.PLAIN else ground
    Column(modifier.selectable(on, touches, indication = null, role = Role.RadioButton, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().ringed(on, gap = 5.dp, corner = 18.dp)) {
            // A picture of the library: nothing in it can be pressed, so nothing in it is read out.
            Column(
                Modifier.fillMaxWidth().aspectRatio(1.18f).border(1.dp, edge, FONT_TILE).clip(FONT_TILE).indication(touches, ripple()).libraryGround(plain, palette)
                    .padding(horizontal = 12.dp).clearAndSetSemantics {},
            ) {
                Row(Modifier.padding(top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    EfnotesLogo(18.dp)
                    Spacer(Modifier.width(6.dp))
                    PanelText("Efnotes", size = 19f, weight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    SAMPLES.forEachIndexed { i, (name, cover) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            SampleBook(cover)
                            PanelText(stringResource(name), Modifier.padding(top = 3.dp), size = 11f, weight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
        PictureName(stringResource(font.labelRes), on, size = 15f, top = 1.dp)
    }
}

/** The books in a [FontTile], by their names. */
private val SAMPLES = listOf(R.string.ui_font_sample_home to Color(0xFF7A9683), R.string.ui_font_sample_school to Color(0xFFE2A384), R.string.ui_font_sample_trip to Color(0xFF34486A))

@Composable
private fun SampleBook(cover: Color) = Box(
    Modifier.fillMaxWidth().aspectRatio(0.78f).paintedShade(2.dp, RoundedCornerShape(3.dp)).clip(RoundedCornerShape(3.dp)).background(cover)
        .drawBehind { drawRect(Color.Black.copy(alpha = 0.12f), Offset(size.width * 0.07f, 0f), Size(size.width * 0.04f, size.height)) },
)
