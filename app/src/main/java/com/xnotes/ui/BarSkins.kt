package com.xnotes.ui

import android.content.Context
import android.graphics.Matrix
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawOutline
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.platform.DeskPictures
import com.xnotes.settings.BarSkin
import com.xnotes.settings.ToolbarLook
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Palette
import com.xnotes.ui.theme.barChosen
import com.xnotes.ui.theme.barTile
import com.xnotes.ui.theme.mixTo
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: what a note's bar is made of. Only the bar itself changes with it: what its buttons are, where they
 * stand and everything that opens out of them stay as they are.
 */

/** What stands on a bar is drawn in: its words and icons, one that cannot be used, the chosen one and the tile behind it, the lines between, and the bar's own colour. */
@Immutable
internal class BarInk(val text: Color, val off: Color, val chosen: Color, val tile: Color, val rule: Color, val ground: Color)

/** The ink of the bar this is in; null on the plain bar and in everything that is no bar, where the theme's own holds. */
internal val LocalBarInk = compositionLocalOf<BarInk?> { null }

@Composable
internal fun barInk(): BarInk = LocalBarInk.current ?: LocalPalette.current.let { p -> remember(p) { p.barInk(BarSkin.PLAIN) } }

private val WHITE = Rgba(255, 255, 255)
private val BLACK = Rgba(0, 0, 0)
private val LIGHT_INK = Rgba(0xf6, 0xf0, 0xea)

/** How much of its own light [skin] has in this theme: one that is dark of itself is the same in both. */
private fun Palette.barLight(skin: BarSkin): Double = if (isDark) skin.dusk else 1.0

internal fun Palette.barInk(skin: BarSkin): BarInk {
    val own = skin.ground
    if (own == null) return BarInk(
        text.toComposeColor(), disabled.toComposeColor(), barChosen.toComposeColor(), barTile.toComposeColor(), border.toComposeColor(), panel.toComposeColor(),
    )
    val ground = own.mixTo(BLACK, 1 - barLight(skin))
    val light = isDark || skin.dark
    val ink = if (light) LIGHT_INK else text
    return BarInk(
        text = ink.toComposeColor(),
        off = ink.withAlpha(90).toComposeColor(),
        chosen = (if (!light) barChosen else if (isDark) accent else accent.mixTo(WHITE, 0.62)).toComposeColor(),
        tile = ground.mixTo(accent, if (light) 0.34 else 0.15).toComposeColor(),
        rule = ink.withAlpha(if (light) 60 else 44).toComposeColor(),
        ground = ground.toComposeColor(),
    )
}

/** The picture of this bar, or null for one that is painted. */
private val BarSkin.picture: Int?
    get() = when (this) {
        BarSkin.LINEN -> R.drawable.bar_linen
        BarSkin.WOOD -> R.drawable.bar_wood
        BarSkin.LEATHER -> R.drawable.bar_leather
        BarSkin.PLAIN, BarSkin.ROSE, BarSkin.NIGHT -> null
    }

/** Has the picture the bar of [look] needs read ahead of it, so a note opens with its bar whole. */
internal fun readBarPicture(context: Context, look: ToolbarLook) {
    look.skin.picture?.let { DeskPictures.fetch(context, it) {} }
}

private val NIGHT_HIGH = Color(0xFF3A3157)
private val NIGHT_LOW = Color(0xFF1B1828)

/** The bar's picture as many times as it takes along a bar [across], every other one mirrored so no seam shows. */
private fun along(picture: ImageBitmap, across: Float, vertical: Boolean): Brush {
    val scale = across / picture.height
    return ShaderBrush(
        ImageShader(picture, TileMode.Mirror, TileMode.Mirror).apply {
            setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                if (vertical) postRotate(90f)
            })
        },
    )
}

/** Lays [skin] under what this holds, within [shape], along a bar that is [vertical] or not. */
@Composable
internal fun Modifier.barGround(skin: BarSkin, shape: Shape, vertical: Boolean): Modifier {
    val palette = LocalPalette.current
    val ground = remember(palette, skin) { palette.barInk(skin).ground }
    val light = palette.barLight(skin).toFloat()
    val picture = skin.picture?.let { id -> picturesOf(remember(id) { listOf(id) })[0] }
    return drawWithCache {
        val edge = shape.createOutline(size, layoutDirection, this)
        val brush = when {
            picture != null -> along(picture, if (vertical) size.width else size.height, vertical)
            skin == BarSkin.NIGHT -> Brush.linearGradient(listOf(NIGHT_HIGH, NIGHT_LOW), Offset.Zero, Offset(size.width, size.height))
            else -> SolidColor(ground)
        }
        val dusk = if (picture != null && light < 1f) ColorFilter.lighting(Color(light, light, light), Color.Black) else null
        onDrawBehind { drawOutline(edge, brush, colorFilter = dusk) }
    }
}

internal val BarSkin.labelRes: Int
    get() = when (this) {
        BarSkin.PLAIN -> R.string.bar_skin_plain
        BarSkin.ROSE -> R.string.look_rose
        BarSkin.LINEN -> R.string.look_desk_linen
        BarSkin.WOOD -> R.string.look_wood
        BarSkin.LEATHER -> R.string.look_desk_leather
        BarSkin.NIGHT -> R.string.look_desk_night
    }
