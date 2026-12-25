package com.xnotes.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.xnotes.core.note.NoteLook
import com.xnotes.core.note.NoteShape
import com.xnotes.core.note.NoteSheet
import kotlin.math.ceil

/*
 * Efnotes: the sticky notes' papers. One hand draws both the menu's tiles and the picture that goes on the page, so
 * what is chosen is what comes. All of it is lines, fills and gradients, with no blur the device would have to do.
 */

/** Room around a note's paper for its shadow, and the tape, the pin or the clip over its edge. */
internal const val NOTE_PAD = 16f

/** What the notes cast on the page. */
private const val SHADE = 0.24f

/** The px a note's picture has to each of its units: sharp still on a page brought up four times. */
private const val NOTE_PX = 4f

/** The picture [look] goes on the page as. Takes tens of ms; not for the main thread. */
internal fun notePicture(look: NoteLook): ImageBitmap = noteBitmap(look, NOTE_PX, fine = true)

/** [look] at [scale] px to a unit, its room included. A tile's shadow is laid in fewer steps than a page's. */
internal fun noteBitmap(look: NoteLook, scale: Float, fine: Boolean): ImageBitmap {
    val w = ceil((look.shape.w + 2 * NOTE_PAD) * scale)
    val h = ceil((look.shape.h + 2 * NOTE_PAD) * scale)
    val out = ImageBitmap(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(w, h)) {
        scale(scale, Offset.Zero) { translate(NOTE_PAD, NOTE_PAD) { note(look, if (fine) 14 else 6, hair = (1f / scale).coerceAtLeast(1f)) } }
    }
    return out
}

/** [hair] is the print's thinnest line: a whole px on a tile, or it would be gone from it. */
private fun DrawScope.note(look: NoteLook, steps: Int, hair: Float) {
    val paper = Color(0xFF000000L or look.rgb.toLong())
    val w = look.shape.w
    val h = look.shape.h
    val shade = lerp(paper, Color(0xFF2A2030), 0.8f)
    // The print is the paper's own colour deepened, and lightened on a paper too dark for that.
    val print = lerp(paper, if (paper.luminance() < 0.22f) Color.White else Color(0xFF3A2A1A), 0.62f)
    val edge = outline(look.shape, w, h)
    val cut = holes(look.shape, w, h)?.let { h1 -> Path().apply { fillType = PathFillType.EvenOdd; addPath(edge); addPath(h1) } } ?: edge

    // Paper held at its top alone stands off the page at its foot.
    if (look.shape in STANDS_OFF) {
        val foot = Path().apply {
            moveTo(w * 0.05f, h * 0.8f); lineTo(w * 0.025f, h + 4f)
            quadraticTo(w * 0.5f, h - 8f, w * 0.975f, h + 4f); lineTo(w * 0.95f, h * 0.8f); close()
        }
        soft(foot, shade, SHADE * 1.5f, 8f, 0f, steps)
    }
    soft(edge, shade, SHADE, 9f, 3f, steps)
    drawPath(
        cut,
        Brush.linearGradient(
            0f to lerp(paper, Color.White, 0.3f), 0.45f to paper, 1f to lerp(paper, Color(0xFF7A5A30), 0.07f),
            start = Offset.Zero, end = Offset(w * 0.35f, h),
        ),
    )
    clipPath(cut) { print(look.sheet, room(look.shape, w, h), print, hair) }
    when (look.shape) {
        NoteShape.CLASSIC -> clipPath(edge) { drawRect(print, Offset.Zero, Size(w, h * 0.13f), alpha = 0.07f) }
        NoteShape.CURL -> curl(paper, print, w, h, steps)
        NoteShape.TORN -> drawPath(tornEdge(w, h), Color.White, alpha = 0.75f, style = Stroke(2.2f, join = StrokeJoin.Round))
        NoteShape.TAPED -> tape(look.rgb, w, steps)
        NoteShape.PINNED -> pin(w)
        NoteShape.CLIPPED -> clip(w, steps)
        NoteShape.BUBBLE, NoteShape.TAG -> Unit
    }
}

private val STANDS_OFF = setOf(NoteShape.CLASSIC, NoteShape.TAPED, NoteShape.PINNED, NoteShape.CLIPPED)

/** The paper's outline. */
private fun outline(shape: NoteShape, w: Float, h: Float): Path = Path().apply {
    when (shape) {
        NoteShape.CLASSIC -> {
            moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h - 1.8f)
            quadraticTo(w * 0.62f, h + 0.9f, w * 0.5f, h); quadraticTo(w * 0.25f, h - 0.9f, 0f, h - 2.7f); close()
        }
        NoteShape.CURL -> { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h - CURL); lineTo(w - CURL, h); lineTo(0f, h); close() }
        NoteShape.TORN -> { moveTo(0f, 0f); lineTo(w, 0f); for (p in torn(w, h)) lineTo(p.x, p.y); close() }
        NoteShape.BUBBLE -> {
            val foot = h - TAIL
            val r = 16f
            moveTo(r, 0f); lineTo(w - r, 0f); arcTo(Rect(w - 2 * r, 0f, w, 2 * r), -90f, 90f, false)
            lineTo(w, foot - r); arcTo(Rect(w - 2 * r, foot - 2 * r, w, foot), 0f, 90f, false)
            lineTo(w * 0.36f, foot); lineTo(w * 0.2f, h); lineTo(w * 0.21f, foot)
            lineTo(r, foot); arcTo(Rect(0f, foot - 2 * r, 2 * r, foot), 90f, 90f, false)
            lineTo(0f, r); arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false); close()
        }
        NoteShape.TAG -> {
            val tip = h * 0.36f
            moveTo(8f, 0f); lineTo(w - tip, 0f); lineTo(w, h / 2); lineTo(w - tip, h); lineTo(8f, h)
            quadraticTo(0f, h, 0f, h - 8f); lineTo(0f, 8f); quadraticTo(0f, 0f, 8f, 0f); close()
        }
        else -> addRoundRect(RoundRect(Rect(0f, 0f, w, h), CornerRadius(3f)))
    }
}

/** What is punched out of the paper, the page showing through it, or null for nothing. */
private fun holes(shape: NoteShape, w: Float, h: Float): Path? = when (shape) {
    NoteShape.TORN -> Path().apply {
        val n = (w / HOLES_APART).toInt()
        val first = (w - (n - 1) * HOLES_APART) / 2
        repeat(n) { addOval(Rect(Offset(first + it * HOLES_APART, 12f), 4.4f)) }
    }
    NoteShape.TAG -> Path().apply { addOval(Rect(Offset(w - h * 0.27f, h / 2), 5f)) }
    else -> null
}

/** The part of the paper there is to write on. */
private fun room(shape: NoteShape, w: Float, h: Float): Rect = when (shape) {
    NoteShape.CLASSIC -> Rect(16f, h * 0.13f + 6f, w - 16f, h - 12f)
    NoteShape.TAPED, NoteShape.PINNED, NoteShape.CLIPPED, NoteShape.TORN -> Rect(16f, 30f, w - 16f, h - 12f)
    NoteShape.BUBBLE -> Rect(16f, 12f, w - 16f, h - TAIL - 10f)
    NoteShape.TAG -> Rect(16f, 10f, w - h * 0.5f, h - 6f)
    NoteShape.CURL -> Rect(16f, 14f, w - 16f, h - 12f)
}

private fun DrawScope.print(sheet: NoteSheet, r: Rect, ink: Color, hair: Float) {
    when (sheet) {
        NoteSheet.PLAIN -> Unit
        NoteSheet.LINES, NoteSheet.CHECKLIST -> {
            var y = r.top + LINES_APART
            while (y <= r.bottom) {
                val left = if (sheet == NoteSheet.CHECKLIST) r.left + 22f else r.left
                drawLine(ink, Offset(left, y), Offset(r.right, y), hair, alpha = 0.34f)
                if (sheet == NoteSheet.CHECKLIST) drawRoundRect(ink, Offset(r.left + 0.7f, y - 14.5f), Size(14f, 14f), CornerRadius(3.4f), Stroke(1.4f * hair), 0.6f)
                y += LINES_APART
            }
        }
        NoteSheet.GRID, NoteSheet.DOTS -> {
            val nx = (r.width / GRID_APART).toInt()
            val ny = (r.height / GRID_APART).toInt()
            // Whole squares alone, in the middle of the room.
            val x0 = r.left + (r.width - nx * GRID_APART) / 2
            val x1 = x0 + nx * GRID_APART
            val y1 = r.top + ny * GRID_APART
            if (sheet == NoteSheet.DOTS) {
                for (i in 0..nx) for (j in 0..ny) drawCircle(ink, 1.3f * hair, Offset(x0 + i * GRID_APART, r.top + j * GRID_APART), 0.45f)
            } else {
                for (i in 0..nx) drawLine(ink, Offset(x0 + i * GRID_APART, r.top), Offset(x0 + i * GRID_APART, y1), hair, alpha = 0.25f)
                for (j in 0..ny) drawLine(ink, Offset(x0, r.top + j * GRID_APART), Offset(x1, r.top + j * GRID_APART), hair, alpha = 0.25f)
            }
        }
    }
}

/** The corner turned up from the page, its back lighter than its face. */
private fun DrawScope.curl(paper: Color, ink: Color, w: Float, h: Float, steps: Int) {
    val f = CURL
    val leaf = Path().apply {
        moveTo(w, h - f); quadraticTo(w - f * 0.72f, h - f * 0.92f, w - f * 0.94f, h - f * 0.86f)
        quadraticTo(w - f * 0.86f, h - f * 0.5f, w - f, h); close()
    }
    clipPath(outline(NoteShape.CURL, w, h)) { soft(leaf, ink, 0.3f, 5f, 0f, steps) }
    drawPath(
        leaf,
        Brush.linearGradient(
            0f to lerp(paper, Color.White, 0.62f), 0.6f to lerp(paper, Color.White, 0.25f), 1f to lerp(paper, Color(0xFF5A4020), 0.22f),
            start = Offset(w - f * 0.86f, h - f * 0.86f), end = Offset(w - f * 0.32f, h - f * 0.32f),
        ),
    )
}

/** The torn foot, right to left: the same for every note, so a menu's tile and the page's picture match. */
private fun torn(w: Float, h: Float): List<Offset> {
    val dice = java.util.Random(7)
    val n = (w / 6f).toInt()
    return List(n + 1) { Offset(w - it * w / n, h - 4f + (dice.nextFloat() * 6.4f - 3.2f)) }
}

private fun tornEdge(w: Float, h: Float): Path = Path().apply { torn(w, h).forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }

/** A strip of striped tape over the top edge. */
private fun DrawScope.tape(rgb: Int, w: Float, steps: Int) {
    val tw = w * 0.42f
    val th = 25f
    val x = (w - tw) / 2
    val y = -th * 0.52f
    val strip = Path().apply {
        moveTo(x, y); lineTo(x + tw, y)
        for (i in 1..8) lineTo(x + tw + if (i % 2 == 1) 2.6f else 0f, y + th * i / 8)
        lineTo(x, y + th)
        for (i in 7 downTo 1) lineTo(x - if (i % 2 == 1) 2.6f else 0f, y + th * i / 8)
        close()
    }
    // Blue tape, and pink where the paper itself is blue.
    val blue = rgb shr 16 and 255 < (rgb and 255)
    val colour = if (blue) Color(0xFFFFCBD9) else Color(0xFFC1DFF6)
    rotate(-2.5f, Offset(w / 2, 0f)) {
        soft(strip, Color.Black, 0.2f, 3f, 1.4f, steps / 2)
        drawPath(strip, colour, alpha = 0.92f)
        clipPath(strip) {
            var at = x - th
            while (at < x + tw + th) {
                drawLine(Color.White, Offset(at, y + th + 4f), Offset(at + th + 8f, y - 4f), 5f, alpha = 0.5f)
                at += 14f
            }
        }
    }
}

/** A red pin through the top edge's middle, its shadow falling right. */
private fun DrawScope.pin(w: Float) {
    val r = 14f
    val c = Offset(w / 2, r * 0.6f)
    val fall = Offset(c.x + r * 0.62f, c.y + r * 1.02f)
    drawOval(
        Brush.radialGradient(0f to Color.Black.copy(alpha = 0.34f), 0.55f to Color.Black.copy(alpha = 0.22f), 1f to Color.Transparent, center = fall, radius = r * 1.35f),
        Offset(fall.x - r * 1.35f, fall.y - r * 0.85f), Size(r * 2.7f, r * 1.7f),
    )
    drawCircle(Color(0xFF9D2338), r, Offset(c.x, c.y + r * 0.16f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFF2738A), Color(0xFFC62F4B)), Offset(c.x - r * 0.24f, c.y - r * 0.4f), r * 1.6f), r, c)
    val knob = Offset(c.x, c.y - r * 0.1f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFF78EA2), Color(0xFFD23C58)), Offset(knob.x - r * 0.1f, knob.y - r * 0.2f), r * 0.9f), r * 0.56f, knob)
    drawOval(Color.White, Offset(c.x - r * 0.44f, c.y - r * 0.48f), Size(r * 0.44f, r * 0.28f), 0.8f)
}

/** A paper clip over the top edge, to the right. */
private fun DrawScope.clip(w: Float, steps: Int) {
    val x = w * 0.78f
    val wire = Path().apply {
        moveTo(x, 26f); lineTo(x, -2f)
        arcTo(Rect(x, -9f, x + 14f, 5f), 180f, 180f, false)
        lineTo(x + 14f, 34f)
        arcTo(Rect(x - 7f, 23.5f, x + 14f, 44.5f), 0f, 180f, false)
        lineTo(x - 7f, 2f)
    }
    translate(1.6f, 2f) {
        val n = (steps / 2).coerceAtLeast(3)
        for (i in n downTo 1) drawPath(wire, Color.Black, 0.2f / n, Stroke(2f + 4f * i / n, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    drawPath(
        wire,
        Brush.linearGradient(listOf(Color(0xFF8B93A1), Color(0xFFD9DEE6), Color(0xFF7D8592)), Offset(x - 8f, 0f), Offset(x + 15f, 0f)),
        style = Stroke(3.1f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

/**
 * [shape]'s soft shadow, [down] under it, [alpha] at its edge and gone [reach] out from there: around the shape it is
 * drawn in ever thinner outlines, each as faint as the shadow lightens there.
 */
private fun DrawScope.soft(shape: Path, colour: Color, alpha: Float, reach: Float, down: Float, steps: Int) {
    val n = steps.coerceAtLeast(3)
    fun at(t: Float) = (1 - t) * (1 - t)
    translate(0f, down) {
        clipPath(shape, ClipOp.Difference) {
            for (i in n downTo 1) drawPath(shape, colour, alpha * (at((i - 1f) / n) - at(i.toFloat() / n)), Stroke(2 * reach * i / n, join = StrokeJoin.Round))
        }
        drawPath(shape, colour, alpha)
    }
}

private const val CURL = 44f
private const val TAIL = 24f
private const val HOLES_APART = 19f
private const val LINES_APART = 28f
private const val GRID_APART = 16.8f
