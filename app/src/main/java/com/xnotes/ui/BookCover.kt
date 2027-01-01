package com.xnotes.ui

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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.xnotes.canvas.Fit
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.abs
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

/** How far (dp) a book of [pages] stands off the shelf behind its cover: a hair for a single sheet, a thick block for a year's planner. */
internal fun bookDepth(pages: Int): Float = 2.5f + 7.5f * pages.coerceIn(1, THICKEST) / THICKEST

/** The page count from which a book looks no thicker. */
private const val THICKEST = 400

/** The mean of [px], colours sampled off a cover's free edge; null of nothing. */
internal fun meanColour(px: IntArray): Int? {
    if (px.isEmpty()) return null
    var r = 0L
    var g = 0L
    var b = 0L
    for (c in px) { r += c shr 16 and 0xFF; g += c shr 8 and 0xFF; b += c and 0xFF }
    val n = px.size
    return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
}

/** The colour the back board takes from a cover: that of its outer quarter, read off a few of its rows. */
private fun boardColour(img: ImageBitmap): Color? = runCatching {
    val w = img.width / 4
    val rows = 9
    val px = IntArray(w * rows)
    for (i in 0 until rows) img.readPixels(px, 0, img.height * (i + 1) / (rows + 1), w, 1, bufferOffset = i * w, stride = w)
    meanColour(px)?.let { Color(it) }
}.getOrNull()

/**
 * Efnotes: a file as it stands in the library, in the one frame they all share ([modifier] sizes it): its
 * cover bound on the left, a notebook with no cover in [cloth] at the binding (ruled while its first page
 * is empty), a canvas as a dotted sheet until something is on it. [marks] are laid over it.
 *
 * Its [pages] show behind the cover as the block of leaves they are, with the back board under them, so a
 * full book looks full; the frame stays the same and the cover gives up the room.
 */
@Composable
internal fun BookCover(
    img: ImageBitmap?,
    kind: CoverKind,
    cloth: Color,
    selected: Boolean,
    pages: Int,
    modifier: Modifier = Modifier,
    marks: @Composable BoxScope.() -> Unit = {},
) {
    if (kind == CoverKind.CANVAS) return CoverFace(img, kind, cloth, selected, 5.dp, modifier, marks)
    val palette = LocalPalette.current
    val depth = bookDepth(pages).dp
    val board = lerp(remember(img, kind, cloth) { img?.takeIf { kind == CoverKind.BOOK }?.let(::boardColour) ?: cloth }, Color.Black, 0.28f)
    // The leaves are the paper the cover shows: a bare notebook's own in dark theme, cream inside a bound one.
    val own = palette.isDark && kind == CoverKind.BARE
    val paper = palette.paper.toComposeColor()
    val ink = palette.text.toComposeColor()
    val sheet = if (own) lerp(paper, ink, 0.34f) else if (palette.isDark) Color(0xFFD9D3C7) else Color(0xFFFAF6EC)
    val line = if (own) lerp(paper, ink, 0.14f) else if (palette.isDark) Color(0xFFA39C8E) else Color(0xFFCFC6B4)
    Box(modifier) {
        Box(Modifier.fillMaxSize().padding(start = depth, top = depth).coverShade { 5.dp })
        Box(Modifier.fillMaxSize().drawBehind { drawBlock(depth.toPx(), board, sheet, line) })
        CoverFace(img, kind, cloth, selected, 1.5.dp, Modifier.fillMaxSize().padding(end = depth, bottom = depth), marks)
    }
}

/** What stands behind a cover: the back board [depth] down and to the right, then the leaves between, each a sheet with its line of shade. */
private fun DrawScope.drawBlock(depth: Float, board: Color, sheet: Color, line: Color) {
    val w = size.width - depth
    val h = size.height - depth
    val leaf = Path()
    fun lay(at: Float, inset: Float, bound: Dp, free: Dp, color: Color) {
        val l = CornerRadius(bound.toPx())
        val r = CornerRadius(free.toPx())
        leaf.rewind()
        leaf.addRoundRect(RoundRect(at, at + inset, at + w - inset, at + h - inset, l, r, r, l))
        drawPath(leaf, color)
    }
    val thick = minOf(1.6.dp.toPx(), depth * 0.6f)
    lay(depth, 0f, 5.dp, 12.dp, lerp(board, Color.Black, 0.25f))
    lay(depth - thick * 0.35f, 0f, 5.dp, 12.dp, board)
    lay(depth - thick * 0.7f, 0f, 5.dp, 12.dp, board)
    val step = 1.15.dp.toPx()
    val hair = 0.35.dp.toPx()
    var at = depth - thick
    // The boards stand past the leaves, by less where there are few, so some paper always shows.
    val square = minOf(1.3.dp.toPx(), at * 0.35f)
    while (at > 0f) {
        lay(at, square, 3.dp, 11.dp, line)
        lay(at - hair, square, 3.dp, 11.dp, sheet)
        at -= step
    }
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

/** The front of what [BookCover] stands up, [lift] off what is under it. */
@Composable
private fun CoverFace(
    img: ImageBitmap?,
    kind: CoverKind,
    cloth: Color,
    selected: Boolean,
    lift: Dp,
    modifier: Modifier,
    marks: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val shape = if (kind == CoverKind.CANVAS) RoundedCornerShape(9.dp) else BOUND
    val paper = palette.paper.toComposeColor()
    val ink = palette.text.toComposeColor()
    val plain = rememberPlain(img, kind != CoverKind.BOOK)
    Box(modifier.shadow(lift, shape).clip(shape).background(paper)) {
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
