package com.xnotes.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xnotes.canvas.Fit
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
 * The shade a cover casts from [height] up; for a pane with nothing on it, behind the cover. Under a solid pane the
 * platform leaves the shade out, and low on the screen that gap comes out below the cover as a light line; under one
 * that is seen through, if only just, it draws all of it. A folder stays [solid]: its back does not hide the whole pane.
 */
internal fun Modifier.coverShade(solid: Boolean = false, height: () -> Dp): Modifier = graphicsLayer {
    shadowElevation = height().toPx()
    shape = BOUND
    if (!solid) alpha = 0.99f
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** A book's cover, bound on the left. */
private val BOUND = RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 12.dp, bottomEnd = 12.dp)

/**
 * The soft shade a cover lies over on the shelf: a hairline of it close by, and a wide faint one below. It is painted
 * with the cover, so it neither moves nor comes and goes as the shelf scrolls; the wide one is a small blurred picture
 * that all covers of a size share, so a full shelf blurs nothing and draws one picture a book.
 */
private fun Modifier.shelfShade(bound: Dp, free: Dp, dark: Boolean): Modifier = drawWithCache {
    val k = (size.width / SHADE_FULL_W.toPx()).coerceIn(0.35f, 1f)
    val wide = SHADES.of(ShadeKey(size.width.roundToInt(), size.height.roundToInt(), bound.toPx(), free.toPx(), SHADE_SOFT.toPx() * k, dark))
    val reach = wide.reach
    val to = IntOffset(-reach, (SHADE_FALL.toPx() * k).roundToInt() - reach)
    val over = IntSize(size.width.roundToInt() + 2 * reach, size.height.roundToInt() + 2 * reach)
    val near = List(2) { i ->
        val out = (0.4f + 0.7f * i) * density
        val l = CornerRadius(bound.toPx() + out)
        val r = CornerRadius(free.toPx() + out)
        Path().apply { addRoundRect(RoundRect(-out, density - out, size.width + out, size.height + density + out, l, r, r, l)) }
    }
    val close = Color.Black.copy(alpha = if (dark) 0.16f else 0.045f)
    onDrawBehind {
        drawImage(wide.picture, dstOffset = to, dstSize = over, filterQuality = FilterQuality.Low)
        near.forEach { drawPath(it, close) }
    }
}

/** How far below a cover its wide shade falls, how soft it is, and how wide a cover throws all of it. */
private val SHADE_FALL = 7.5.dp
private val SHADE_SOFT = 9.dp
private val SHADE_FULL_W = 170.dp

/** A wide shade for covers of one size: [w] by [h] px, the corners at the binding and the free edge, how [soft], and for which theme. */
private data class ShadeKey(val w: Int, val h: Int, val bound: Float, val free: Float, val soft: Float, val dark: Boolean)

/** The shade's [picture], a quarter its size, and how far it reaches past the cover. */
private class Shade(val picture: ImageBitmap, val reach: Int)

/** The shades in use, asked for while drawing only. */
private val SHADES = object : LinkedHashMap<ShadeKey, Shade>(8, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<ShadeKey, Shade>) = size > 12

    fun of(key: ShadeKey): Shade = getOrPut(key) { paintShade(key) }
}

private fun paintShade(key: ShadeKey): Shade {
    val small = 4f
    val reach = (ceil(key.soft * 2.8f / small) * small).toInt()
    val at = reach / small
    val w = key.w / small
    val h = key.h / small
    val bitmap = Bitmap.createBitmap(ceil(w + 2 * at).toInt(), ceil(h + 2 * at).toInt(), Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (key.dark) 0x80000000.toInt() else 0x2B1E192D
        maskFilter = BlurMaskFilter(((key.soft / small - 0.5f) / 0.57735f).coerceAtLeast(0.1f), BlurMaskFilter.Blur.NORMAL)
    }
    val l = key.bound / small
    val r = key.free / small
    val face = android.graphics.Path().apply {
        addRoundRect(RectF(at, at, at + w, at + h), floatArrayOf(l, l, r, r, r, r, l, l), android.graphics.Path.Direction.CW)
    }
    Canvas(bitmap).drawPath(face, paint)
    return Shade(bitmap.asImageBitmap(), reach)
}

/**
 * Efnotes: a file as it stands in the library, in the one frame they all share ([modifier] sizes it): its flat
 * cover bound on the left, a notebook with no cover in [cloth] at the binding (ruled while its first page is
 * empty), a canvas as a dotted sheet until something is on it. [marks] are laid over it.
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
    val shape = if (kind == CoverKind.CANVAS) RoundedCornerShape(9.dp) else BOUND
    val paper = palette.paper.toComposeColor()
    val ink = palette.text.toComposeColor()
    val plain = rememberPlain(img, kind != CoverKind.BOOK)
    val canvas = kind == CoverKind.CANVAS
    Box(modifier.shelfShade(if (canvas) 9.dp else 5.dp, if (canvas) 9.dp else 12.dp, palette.isDark).clip(shape).background(paper)) {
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
        // One that is picked pales, under its mark.
        if (selected) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.3f)))
        Box(Modifier.fillMaxSize().border(0.5.dp, ink.copy(alpha = if (palette.isDark) 0.18f else 0.10f), shape))
        marks()
    }
}
