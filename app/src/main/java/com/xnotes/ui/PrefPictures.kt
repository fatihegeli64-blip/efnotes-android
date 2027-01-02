package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.xnotes.core.model.Rgba
import com.xnotes.core.tools.ToolbarItem
import com.xnotes.settings.ToolbarPosition
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.LocalUiFamily
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.bookCover
import com.xnotes.ui.theme.mixTo
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.segment
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.flow.first

/*
 * Efnotes: the small pictures the settings explain their choices with. Each is drawn from the setting it
 * stands for, so a page shows what a choice does before it is made.
 */

/** The line icon of a toolbar's tool; the pens, which are pictures of their own, have none. */
internal val ToolbarItem.glyph: ImageVector?
    get() = when (this) {
        ToolbarItem.HOME -> XnotesIcons.prev
        ToolbarItem.SIDEBAR -> XnotesIcons.sidebar
        ToolbarItem.PAN -> XnotesIcons.pan
        ToolbarItem.SELECT -> XnotesIcons.select
        ToolbarItem.LASSO -> XnotesIcons.lasso
        ToolbarItem.INSERT_SPACE -> XnotesIcons.insertSpace
        ToolbarItem.SCREENSHOT -> XnotesIcons.scissors
        ToolbarItem.STICKER -> XnotesIcons.sticker
        ToolbarItem.PHOTO -> XnotesIcons.image
        ToolbarItem.NOTE -> XnotesIcons.stickyNote
        ToolbarItem.WAND -> XnotesIcons.magicWand
        ToolbarItem.TAPE -> XnotesIcons.tape
        ToolbarItem.SHAPE -> XnotesIcons.shape
        ToolbarItem.RULER -> XnotesIcons.ruler
        ToolbarItem.TEXT -> XnotesIcons.text
        ToolbarItem.TEXT_BOX -> XnotesIcons.textBox
        ToolbarItem.MARKUP -> XnotesIcons.markup
        ToolbarItem.IMAGE -> XnotesIcons.plus
        ToolbarItem.UNDO -> XnotesIcons.undo
        ToolbarItem.REDO -> XnotesIcons.redo
        ToolbarItem.SEARCH -> XnotesIcons.search
        ToolbarItem.COLORS -> XnotesIcons.palette
        else -> null
    }

/** The screen a toolbar stands on, as [EdgePicture] draws it. */
private val EDGE_SCREEN = Size(72f, 104f)

/** An open notebook on a screen with its toolbar along [edge]. */
@Composable
internal fun EdgePicture(edge: ToolbarPosition) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val screen = (if (palette.isDark) Rgba(0x54, 0x4f, 0x5a) else Rgba(0xe4, 0xe4, 0xec)).toComposeColor()
    val cover = palette.bookCover.toComposeColor()
    val paper = palette.paper.toComposeColor()
    val seam = palette.rule.toComposeColor()
    Canvas(Modifier.size(EDGE_SCREEN.width.dp, EDGE_SCREEN.height.dp)) {
        val k = size.width / EDGE_SCREEN.width
        fun box(colour: Color, x: Float, y: Float, w: Float, h: Float, round: Float) = drawRoundRect(colour, Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(round * k))
        box(screen, 0f, 0f, EDGE_SCREEN.width, EDGE_SCREEN.height, 12f)
        fun book(x: Float, y: Float, w: Float) {
            val h = w * 1.05f
            box(cover, x, y, w, h, 2f)
            box(paper, x + 1.5f, y + 1.5f, w - 3f, h - 3f, 1f)
            drawLine(seam, Offset((x + w / 2) * k, (y + 1.5f) * k), Offset((x + w / 2) * k, (y + h - 1.5f) * k), 1.dp.toPx())
        }
        when (edge) {
            ToolbarPosition.TOP -> { box(accent, 14f, 12f, 44f, 8f, 4f); book(18f, 34f, 36f) }
            ToolbarPosition.BOTTOM -> { box(accent, 14f, 84f, 44f, 8f, 4f); book(18f, 24f, 36f) }
            ToolbarPosition.LEFT -> { box(accent, 8f, 24f, 8f, 54f, 4f); book(24f, 30f, 40f) }
            ToolbarPosition.RIGHT -> { box(accent, 56f, 24f, 8f, 54f, 4f); book(8f, 30f, 40f) }
        }
    }
}

/** The stylus with its two side buttons, each under its number: the first in the accent, the second in a paler one. */
@Composable
internal fun StylusPicture(modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val first = palette.accent.toComposeColor()
    val second = palette.accent.mixTo(Rgba(255, 255, 255), if (palette.isDark) 0.35 else 0.45).toComposeColor()
    val body = (if (palette.isDark) palette.segment else Rgba(255, 255, 255)).toComposeColor()
    val edge = palette.rule.toComposeColor()
    val nib = if (palette.isDark) Color(0xFF9A96A2) else Color(0xFF2B2B2E)
    val numbers = rememberTextMeasurer()
    val names = TextStyle(fontFamily = LocalUiFamily.current, fontSize = with(LocalDensity.current) { 13.dp.toSp() }, fontWeight = FontWeight.SemiBold)
    Canvas(modifier.fillMaxWidth().aspectRatio(STYLUS.width / STYLUS.height)) {
        scale(size.width / STYLUS.width, size.width / STYLUS.width, Offset.Zero) {
            val barrel = Path().apply {
                moveTo(12f, 33f); lineTo(62f, 20f); lineTo(372f, 20f)
                quadraticTo(380f, 20f, 380f, 28f); lineTo(380f, 38f); quadraticTo(380f, 46f, 372f, 46f)
                lineTo(62f, 46f); close()
            }
            drawPath(barrel, body)
            drawPath(barrel, edge, style = Stroke(1.2f, join = StrokeJoin.Round))
            drawLine(edge, Offset(62f, 20f), Offset(62f, 46f), 1.2f)
            drawPath(Path().apply { moveTo(12f, 33f); lineTo(29f, 28.5f); lineTo(29f, 37.5f); close() }, nib)
            drawRoundRect(first, Offset(96f, 28.5f), Size(62f, 9f), CornerRadius(4.5f))
            drawRoundRect(second, Offset(168f, 28.5f), Size(62f, 9f), CornerRadius(4.5f))
        }
        // Outside the scaling, so they are drawn at the size they are measured.
        val k = size.width / STYLUS.width
        listOf(127f, 199f).forEachIndexed { i, x ->
            val said = numbers.measure("${i + 1}", names.copy(color = if (i == 0) palette.accentInk.toComposeColor() else palette.textDim.toComposeColor()))
            drawText(said, topLeft = Offset(x * k - said.size.width / 2f, 9f * k - said.size.height / 2f))
        }
    }
}

private val STYLUS = Size(395f, 52f)
