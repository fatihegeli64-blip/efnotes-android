package com.xnotes.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.canvas.PdfColorFilter
import com.xnotes.canvas.ViewSettings
import com.xnotes.canvas.ViewingMode
import com.xnotes.platform.DeskPictures
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt

/*
 * Efnotes: a written notebook and a printed book in small, which the page settings show their answers
 * with: how the pages lie, how one goes to the next, and what the colour settings make of a PDF.
 */

private val NOTE_PAGES = listOf(R.drawable.page_note_left, R.drawable.page_note_right)
private val BOOK_PAGES = listOf(R.drawable.page_book_left, R.drawable.page_book_right, R.drawable.page_book_photo)

/** The paper of both, shown until their pictures have been read. */
private val PAPER = Color(0xFFFEFDFA)

/** Has the pictures here read ahead of the pages that show them. */
internal fun readPagePictures(context: Context) {
    for (id in NOTE_PAGES + BOOK_PAGES) DeskPictures.fetch(context, id) {}
}

private fun DrawScope.sheet(picture: ImageBitmap?, at: Offset, to: Size, filter: ColorFilter? = null) {
    if (picture == null) drawRect(PAPER, at, to, colorFilter = filter)
    else drawImage(
        picture, dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()), dstSize = IntSize(to.width.roundToInt(), to.height.roundToInt()),
        filterQuality = FilterQuality.High, colorFilter = filter,
    )
}

/** The shade of a sheet lying on the wash. */
private fun DrawScope.shade(at: Offset, to: Size) {
    val d = 1.dp.toPx()
    for (i in 1..6) drawRoundRect(
        Color.Black.copy(alpha = 0.032f), at - Offset(i * 0.7f * d, i * 0.2f * d - d), Size(to.width + i * 1.4f * d, to.height + i * 0.9f * d), CornerRadius(4 * d),
    )
}

/** The dip where two pages meet, [reach] to either side of [x]. */
private fun DrawScope.fold(x: Float, top: Float, high: Float, reach: Float) = drawRect(
    Brush.horizontalGradient(listOf(Color.Transparent, Color(0x30000000), Color.Transparent), startX = x - reach, endX = x + reach),
    Offset(x - reach, top), Size(reach * 2, high),
)

/** How [mode] lays a notebook's pages out: one, two, or its cover alone. */
@Composable
internal fun LayoutPicture(mode: ViewingMode, scale: Float = 1f) {
    val pages = picturesOf(NOTE_PAGES)
    val a = LocalPalette.current.accent.toComposeColor()
    if (mode == ViewingMode.SINGLE) Canvas(Modifier.size(46.dp * scale, 68.dp * scale)) {
        shade(Offset.Zero, size)
        sheet(pages[1], Offset.Zero, size)
    } else Canvas(Modifier.size(86.dp * scale, 62.dp * scale)) {
        val w = size.width / 2
        val d = scale * 1.dp.toPx()
        if (mode == ViewingMode.DOUBLE) {
            shade(Offset.Zero, size)
            sheet(pages[0], Offset.Zero, Size(w, size.height))
            sheet(pages[1], Offset(w, 0f), Size(w, size.height))
            fold(w, 0f, size.height, 7 * d)
        } else {
            val deep = lerp(a, Color(0xFF35202C), 0.45f)
            drawRoundRect(
                a.copy(alpha = 0.55f), Offset(d, d), Size(w - 3 * d, size.height - 2 * d), CornerRadius(3 * d),
                style = Stroke(1.3f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * d, 3 * d))),
            )
            shade(Offset(w, 0f), Size(w, size.height))
            drawRoundRect(Brush.horizontalGradient(listOf(deep, lerp(deep, Color.White, 0.14f), deep), startX = w, endX = size.width), Offset(w, 0f), Size(w, size.height), CornerRadius(3 * d))
            drawRect(Color.Black.copy(alpha = 0.16f), Offset(w, 0f), Size(4.5f * d, size.height))
            drawRoundRect(Color(0xFFFBF3EC), Offset(w + 12 * d, 14 * d), Size(w - 20 * d, 15 * d), CornerRadius(2 * d))
            drawRect(deep.copy(alpha = 0.6f), Offset(w + 15 * d, 19 * d), Size(w - 26 * d, 1.4f * d))
            drawRect(deep.copy(alpha = 0.35f), Offset(w + 17 * d, 23 * d), Size(w - 30 * d, 1.2f * d))
        }
    }
}

/** A page lifted from its corner and on its way over. */
@Composable
internal fun TurningPicture() {
    val pages = picturesOf(NOTE_PAGES)
    Canvas(Modifier.size(112.dp, 78.dp)) {
        val d = 1.dp.toPx()
        val w = size.width / 2
        val h = size.height - 6 * d
        val y = 6 * d
        shade(Offset(0f, y), Size(size.width, h))
        sheet(pages[0], Offset(0f, y), Size(w, h))
        sheet(pages[1], Offset(w, y), Size(w, h))
        fold(w, y, h, 8 * d)
        val leaf = Path().apply {
            moveTo(w, y)
            cubicTo(w + 10 * d, y - 5 * d, w + 24 * d, y - 6 * d, w + 33 * d, y - 3 * d)
            cubicTo(w + 29 * d, y + h * 0.3f, w + 27 * d, y + h * 0.62f, w + 31 * d, y + h - 7 * d)
            cubicTo(w + 21 * d, y + h - 8 * d, w + 9 * d, y + h - 4 * d, w, y + h)
            close()
        }
        val under = Path().apply {
            moveTo(w, y); lineTo(w + 42 * d, y)
            cubicTo(w + 37 * d, y + h * 0.4f, w + 38 * d, y + h * 0.7f, w + 44 * d, y + h)
            lineTo(w, y + h); close()
        }
        clipRect(w, y, size.width, y + h) {
            drawPath(under, Brush.horizontalGradient(listOf(Color(0x55000000), Color(0x3A000000), Color.Transparent), startX = w, endX = w + 46 * d))
        }
        drawPath(leaf, Brush.horizontalGradient(0f to Color(0xFFDDD5CC), 0.3f to Color(0xFFFFFDF9), 0.72f to Color(0xFFFAF5EE), 1f to Color(0xFFD8CEC4), startX = w, endX = w + 33 * d))
        drawPath(leaf, Color(0x40806A5C), style = Stroke(0.8f * d))
        clipPath(leaf) {
            for (i in 0..8) drawLine(Color(0x55A9BCD2), Offset(w + 3 * d, y + (10 + i * 7) * d), Offset(w + 28 * d, y + (7.5f + i * 7) * d), 0.8f * d)
        }
    }
}

/** Pages one under the other, sliding by. */
@Composable
internal fun ScrollingPicture() {
    val pages = picturesOf(NOTE_PAGES)
    val a = LocalPalette.current.accent.toComposeColor()
    Canvas(Modifier.size(112.dp, 88.dp)) {
        val d = 1.dp.toPx()
        val page = Size(60 * d, 88 * d)
        val x = (size.width - page.width) / 2 - 6 * d
        clipRect(0f, 0f, size.width, size.height) {
            for ((i, y) in listOf(-60f, 34f).withIndex()) {
                shade(Offset(x, y * d), page)
                sheet(pages[i], Offset(x, y * d), page)
            }
        }
        val at = x + page.width + 15 * d
        val line = Stroke(2.2f * d, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(a, Offset(at, 24 * d), Offset(at, 62 * d), 2.2f * d, StrokeCap.Round)
        val heads = Path().apply {
            moveTo(at - 5 * d, 29 * d); lineTo(at, 23.5f * d); lineTo(at + 5 * d, 29 * d)
            moveTo(at - 5 * d, 57 * d); lineTo(at, 62.5f * d); lineTo(at + 5 * d, 57 * d)
        }
        drawPath(heads, a, style = line)
    }
}

/** A printed book as [vs] colours it, [both] its pages or only the first. Its photo keeps its own colours where [vs] says so. */
@Composable
internal fun BookPicture(vs: ViewSettings, width: Dp, height: Dp, both: Boolean) {
    val pages = picturesOf(BOOK_PAGES)
    val filter = remember(vs) { vs.pdfMatrix()?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
    Canvas(Modifier.size(width, height)) {
        val page = Size(if (both) size.width / 2 else size.width, size.height)
        shade(Offset.Zero, size)
        sheet(pages[0], Offset.Zero, page, filter)
        pages[2]?.let { photo ->
            drawImage(
                photo, dstOffset = IntOffset((page.width * 0.1028f).roundToInt(), (page.height * 0.196f).roundToInt()),
                dstSize = IntSize((page.width * 0.7944f).roundToInt(), (page.height * 0.2886f).roundToInt()),
                filterQuality = FilterQuality.High, colorFilter = filter.takeUnless { vs.keepImages },
            )
        }
        if (both) {
            sheet(pages[1], Offset(page.width, 0f), page, filter)
            fold(page.width, 0f, size.height, 12.dp.toPx())
        }
    }
}

/** What these settings do to a PDF page's colours, or null while they leave them alone. */
private fun ViewSettings.pdfMatrix(): FloatArray? =
    if (!filtersOn) null else PdfColorFilter.matrix(contrast, invert, brightness, sepia, multiply, screen, keepHues)
