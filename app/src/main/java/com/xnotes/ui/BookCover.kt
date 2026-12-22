package com.xnotes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Width over height of every cover in the library: a notebook, planner, PDF, canvas or folder takes the same frame. */
internal const val BOOK_RATIO = 5f / 7f

/** The cloth down the binding of a notebook with no cover, as a share of its width. */
private const val CLOTH = 0.11f

/** What stands in the library for a file. */
internal enum class CoverKind { BOOK, BARE, CANVAS }

/**
 * Whether a page [ratio] wide to its height fills the library's frame, the little that sticks out cut;
 * a page lying on its side, or a strip of one, would lose too much, so it is shown whole on a mount.
 */
internal fun fillsBook(ratio: Float): Boolean = ratio in 0.5f..1.02f

/** Whether [px], a [w] by [h] picture, is one plain colour within its edges: a page nothing is on yet. */
internal fun isPlain(px: IntArray, w: Int, h: Int): Boolean {
    if (w < 8 || h < 8 || px.size < w * h) return false
    val mx = w / 25 + 1
    val my = h / 25 + 1
    val base = px[(h / 2) * w + w / 2]
    fun far(a: Int, b: Int) = abs(a - b) > PLAIN_SLACK
    for (y in my until h - my) {
        for (at in y * w + mx until y * w + w - mx) {
            val c = px[at]
            if (c != base && (far(c shr 16 and 0xFF, base shr 16 and 0xFF) || far(c shr 8 and 0xFF, base shr 8 and 0xFF) || far(c and 0xFF, base and 0xFF))) return false
        }
    }
    return true
}

private const val PLAIN_SLACK = 5

@Composable
private fun rememberPlain(img: ImageBitmap?, ask: Boolean): Boolean {
    val plain by produceState(false, img, ask) {
        value = img != null && ask && withContext(Dispatchers.Default) {
            val px = IntArray(img.width * img.height)
            runCatching { img.readPixels(px); isPlain(px, img.width, img.height) }.getOrDefault(false)
        }
    }
    return plain
}

/**
 * Efnotes: a file as it stands in the library, in the one frame they all share ([modifier] sizes it): its
 * cover bound on the left, a notebook with no cover in [cloth] at the binding (ruled while its first page
 * is empty), a canvas as a dotted sheet until something is on it. [marks] are laid over it.
 */
@Composable
internal fun BookCover(
    img: ImageBitmap?,
    kind: CoverKind,
    cloth: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    marks: @Composable BoxScope.() -> Unit = {},
) {
    val palette = LocalPalette.current
    val shape = if (kind == CoverKind.CANVAS) RoundedCornerShape(9.dp) else RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 12.dp, bottomEnd = 12.dp)
    val paper = palette.paper.toComposeColor()
    val ink = palette.text.toComposeColor()
    val plain = rememberPlain(img, kind != CoverKind.BOOK)
    Box(modifier.shadow(if (selected) 2.dp else 5.dp, shape).clip(shape).background(paper)) {
        when {
            kind == CoverKind.CANVAS && (plain || img == null) -> {
                val dot = lerp(paper, ink, 0.2f)
                Box(Modifier.fillMaxSize().drawBehind {
                    val step = 17.dp.toPx()
                    val across = (size.width / step).toInt()
                    val down = (size.height / step).toInt()
                    val x0 = (size.width - (across - 1) * step) / 2f
                    val y0 = (size.height - (down - 1) * step) / 2f
                    for (i in 0 until across) for (j in 0 until down) drawCircle(dot, 1.1.dp.toPx(), Offset(x0 + i * step, y0 + j * step))
                })
                Box(Modifier.align(Alignment.Center).clip(RoundedCornerShape(14.dp)).background(paper).padding(9.dp)) {
                    Icon(XnotesIcons.canvas, null, tint = lerp(paper, ink, 0.28f), modifier = Modifier.size(44.dp))
                }
            }
            kind == CoverKind.BARE -> {
                val rule = lerp(paper, ink, 0.09f)
                Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(1f - CLOTH)) {
                    if (img != null && !plain) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Box(Modifier.fillMaxSize().drawBehind {
                        val step = size.height / 14f
                        for (i in 1..13) drawLine(rule, Offset(0f, i * step), Offset(size.width, i * step), 1.dp.toPx())
                    })
                }
                val edge = lerp(cloth, Color.Black, 0.12f)
                Box(Modifier.fillMaxHeight().fillMaxWidth(CLOTH).background(Brush.horizontalGradient(0f to edge, 0.3f to cloth, 0.75f to cloth, 1f to edge)))
            }
            img == null -> Icon(XnotesIcons.file, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(28.dp).align(Alignment.Center))
            kind == CoverKind.CANVAS || fillsBook(pageRatio(img, BOOK_RATIO)) -> Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else -> Box(Modifier.fillMaxSize().background(lerp(cloth, paper, 0.82f)).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Image(img, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
        // The binding: light on the board's edge, then the fold it opens at.
        if (kind == CoverKind.BOOK) Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.10f), 0.016f to Color.White.copy(alpha = 0.18f), 0.034f to Color.Transparent,
                    0.05f to Color.Black.copy(alpha = 0.11f), 0.075f to Color.Transparent, 1f to Color.Transparent,
                ),
            ),
        )
        if (selected) Box(Modifier.fillMaxSize().background(palette.selectionBackground.withAlpha(77).toComposeColor()))
        Box(
            Modifier.fillMaxSize().border(
                if (selected) 2.dp else 0.5.dp,
                if (selected) palette.accent.toComposeColor() else ink.copy(alpha = if (palette.isDark) 0.18f else 0.10f), shape,
            ),
        )
        marks()
    }
}
