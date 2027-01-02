package com.xnotes.ui

import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.xnotes.core.model.FolderDress
import com.xnotes.core.model.FolderTrim
import com.xnotes.core.model.Motif
import com.xnotes.core.pal.FontFace
import com.xnotes.platform.FolderPictures
import com.xnotes.platform.FontCatalog
import com.xnotes.platform.picture
import kotlin.math.roundToInt

/*
 * Efnotes: what a folder's front wears over its colour: a pattern or a cloth, and a label, its name typed, a ribbon or a
 * sticker in its middle. All of it is drawn in the folder's own units, 184 to its width.
 */

/** Whether [c] is so light that what stands on it has to be darker than it. */
internal fun isPale(c: Color): Boolean = c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f > 0.68f

/** What a front of [motif] in [base] looks like as a whole: cloth and brown paper are paler than what they are dyed in. */
internal fun frontOf(motif: Motif, base: Color): Color = lerp(base, Color.White, when (motif) { Motif.KRAFT -> 0.26f; Motif.LINEN -> 0.12f; else -> 0f })

/** What figures on [base] are dyed. */
internal fun figureOn(base: Color): Color = lerp(base, Color.White, if (isPale(base)) 0.82f else 0.68f)

/** A picture repeated over the area it is drawn on, [units] of a unit to each of its pixels. */
internal fun tiled(picture: ImageBitmap, units: Float): ShaderBrush = object : ShaderBrush() {
    override fun createShader(size: Size) = ImageShader(picture, TileMode.Repeated, TileMode.Repeated).apply {
        setLocalMatrix(android.graphics.Matrix().apply { setScale(units, units) })
    }
}

/** The patterns' pictures hold three of their pixels to a folder's unit, and the cloths' as many. */
internal const val MOTIF_UNIT = 1f / 3f

/** A folder's dress with all it takes to draw it. */
@Immutable
internal class FolderArt(val dress: FolderDress, val motif: List<ImageBitmap>, val sticker: ImageBitmap?, val name: FrontName?) {
    /** Whether figures lie under what is written on it. */
    val busy: Boolean get() = dress.motif != Motif.PLAIN && dress.motif != Motif.LINEN && dress.motif != Motif.KRAFT
}

/** A name set on a folder's front, in the folder's units: cut short where there is no room for all of it. */
internal class FrontName(name: String, trim: FolderTrim, ink: Color) {
    private val room = if (trim == FolderTrim.LABEL) 98f else 148f
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        val label = trim == FolderTrim.LABEL
        typeface = FontCatalog.resolve(FontFace(if (label) "Caveat" else "Courier Prime"), bold = true, italic = false).typeface
        textSize = if (label) 26f else 22f
        color = ink.toArgb()
        textAlign = Paint.Align.CENTER
        // A long name is written smaller before any of it is left out.
        val wide = measureText(name)
        if (wide > room) textSize = (textSize * room / wide).coerceAtLeast(13f)
    }
    val text: String = TextUtils.ellipsize(name, paint, room, TextUtils.TruncateAt.END).toString()
}

/** [dress] on a folder called [name] in [base]. */
@Composable
internal fun rememberFolderArt(dress: FolderDress, name: String, base: Color): FolderArt {
    val context = LocalContext.current
    return remember(dress, name, base) {
        val named = dress.trim == FolderTrim.LABEL || dress.trim == FolderTrim.TYPED
        FolderArt(
            dress,
            FolderPictures.pictures(dress.motif).mapNotNull { FolderPictures.picture(context, it) },
            dress.sticker?.let { FolderPictures.sticker(it) },
            if (named) FrontName(name, dress.trim, nameInk(dress, base)) else null,
        )
    }
}

/** What a name is written in: a deep tone of the folder's colour on a label and on a pale front, near white on any other. */
private fun nameInk(dress: FolderDress, base: Color): Color = when {
    dress.trim == FolderTrim.LABEL -> lerp(base, Color.Black, 0.48f)
    isPale(frontOf(dress.motif, base)) -> lerp(base, Color.Black, 0.66f)
    else -> lerp(base, Color.White, 0.94f)
}

/** The pattern or the cloth of [art] over [area], which is in [base]; whoever draws it cuts it to the front's shape. */
internal fun DrawScope.drawMotif(art: FolderArt, base: Color, at: Offset, area: Size) = translate(at.x, at.y) {
    val (first, eyes) = art.motif.getOrNull(0) to art.motif.getOrNull(1)
    if (first == null) return@translate
    if (!art.busy) {
        drawRect(frontOf(art.dress.motif, base), size = area, alpha = 0.8f)
        drawRect(tiled(first, MOTIF_UNIT), size = area, blendMode = BlendMode.Multiply)
    } else {
        drawRect(tiled(first, MOTIF_UNIT), size = area, colorFilter = ColorFilter.tint(figureOn(base)))
        if (eyes != null) drawRect(tiled(eyes, MOTIF_UNIT), size = area)
    }
}

private fun shape(data: String): Path = PathParser().parsePathString(data).toPath()

/** The label's card and the line inside its edge, 116 by 44. */
private val labelCard by lazy { shape("M7 1H109A6 6 0 0 0 115 7V37A6 6 0 0 0 109 43H7A6 6 0 0 0 1 37V7A6 6 0 0 0 7 1Z") }
private val labelLine by lazy { shape("M10.5 4H105.5A6 6 0 0 0 112 10.5V33.5A6 6 0 0 0 105.5 40H10.5A6 6 0 0 0 4 33.5V10.5A6 6 0 0 0 10.5 4Z") }

/** A bow's two ends and its loops, about its knot. */
private val bowEnds by lazy { shape("M0 0L-11 25M0 0L11 25") }
private val bowLoops by lazy { shape("M0 0C-20-16-30-6-26 5-21 13-8 8 0 0ZM0 0C20-16 30-6 26 5 21 13 8 8 0 0Z") }

internal val LABEL_CARD = Color(0xFFF4ECD8)

/** What stands in the middle of a front [width] wide whose upper edge is at [top]: [art]'s label, typed name, ribbon or sticker, on [base]. */
internal fun DrawScope.drawTrim(art: FolderArt, base: Color, width: Float, top: Float) {
    val middle = width / 2f
    when (art.dress.trim) {
        FolderTrim.NONE -> {}
        FolderTrim.LABEL -> art.name?.let { name ->
            val k = 1.05f
            withTransform({ translate(middle - 58f * k, top + 42f); scale(k, k, Offset.Zero) }) {
                translate(0f, 1.4f) { drawPath(labelCard, Color.Black.copy(alpha = 0.16f)) }
                drawPath(labelCard, LABEL_CARD)
                drawPath(labelLine, lerp(base, Color.Black, 0.25f), style = Stroke(1.1f))
            }
            write(name, middle, top + 42f + 23f)
        }
        FolderTrim.TYPED -> art.name?.let { name ->
            write(name, middle, top + 64f)
            drawLine(
                Color(name.paint.color).copy(alpha = 0.6f), Offset(34f, top + 84f), Offset(width - 34f, top + 84f), 1.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f)),
            )
        }
        FolderTrim.RIBBON -> {
            // On a pale front it is a deeper tone of the same colour; on any other, cream.
            val pale = isPale(frontOf(art.dress.motif, base))
            val silk = if (pale) deeper(base, 0.16f) else Color(0xFFF1E3CB)
            val fold = if (pale) deeper(base, 0.34f) else Color(0xFFD9C29A)
            drawRect(Color.Black.copy(alpha = 0.1f), Offset(0f, top + 53f), Size(width, 13f))
            drawRect(silk, Offset(0f, top + 52f), Size(width, 13f))
            translate(middle, top + 58f) {
                translate(0f, 1.6f) { drawPath(bowLoops, Color.Black.copy(alpha = 0.14f)) }
                drawPath(bowEnds, fold, style = Stroke(5f, cap = StrokeCap.Round))
                drawPath(bowLoops, silk)
                drawPath(bowLoops, fold, style = Stroke(1.5f))
                drawCircle(fold, 5f, Offset.Zero)
            }
        }
        FolderTrim.STICKER -> art.sticker?.let { picture ->
            val k = minOf(STICKER_ROOM / picture.width, STICKER_ROOM / picture.height)
            val size = IntSize((picture.width * k * FINE).roundToInt(), (picture.height * k * FINE).roundToInt())
            val centre = Offset(middle, top + 64f)
            rotate(-6f, centre) {
                // Laid down in whole steps finer than a unit, so it keeps its own proportions.
                withTransform({ translate(centre.x - size.width / FINE / 2f, centre.y - size.height / FINE / 2f); scale(1f / FINE, 1f / FINE, Offset.Zero) }) {
                    drawImage(picture, dstOffset = IntOffset(0, (1.6f * FINE).roundToInt()), dstSize = size, colorFilter = ColorFilter.tint(Color.Black.copy(alpha = 0.16f)))
                    drawImage(picture, dstSize = size)
                }
            }
        }
    }
}

private const val STICKER_ROOM = 72f
private const val FINE = 16f

/** [c] richer and darker by [by], as the same cloth in the shade is. */
private fun deeper(c: Color, by: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[1] = (hsv[1] + by * 1.7f * (if (hsv[1] < 0.04f) 0f else 1f)).coerceAtMost(0.85f)
    hsv[2] = hsv[2] * (1f - by * 0.65f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** [name] with the middle of its letters at [y]. */
private fun DrawScope.write(name: FrontName, x: Float, y: Float) = drawIntoCanvas {
    val m = name.paint.fontMetrics
    it.nativeCanvas.drawText(name.text, x, y - (m.ascent + m.descent) / 2f, name.paint)
}

/** How a folder's count stands out on [base]: the ground under it, if its front is figured, and its ink. */
internal fun countInk(art: FolderArt, base: Color): Pair<Color?, Color> {
    val pale = isPale(frontOf(art.dress.motif, base))
    val ink = if (pale) lerp(base, Color.Black, 0.55f) else Color.White
    return (if (art.busy) lerp(base, if (pale) Color.White else Color.Black, if (pale) 0.55f else 0.14f) else null) to ink
}
