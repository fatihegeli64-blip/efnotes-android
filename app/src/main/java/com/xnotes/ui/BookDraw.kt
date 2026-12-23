package com.xnotes.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.xnotes.canvas.BookPose
import com.xnotes.canvas.LooseBook

/** Draws [block], all of it within [r], as one thing [alpha] strong. */
internal inline fun DrawScope.asOne(r: Rect, alpha: Float, block: DrawScope.() -> Unit) {
    if (alpha >= 1f) return block()
    val canvas = drawContext.canvas
    canvas.saveLayer(r, Paint().also { it.alpha = alpha.coerceAtLeast(0f) })
    block()
    canvas.restore()
}

/** A soft-edged [colour] on [r], its corners [round] and its edge [blur] wide. */
internal fun DrawScope.drawSoft(r: Rect, round: Float, blur: Float, colour: Color) = drawIntoCanvas {
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.color = colour.toArgb()
    p.maskFilter = android.graphics.BlurMaskFilter(blur, android.graphics.BlurMaskFilter.Blur.NORMAL)
    it.nativeCanvas.drawRoundRect(r.left, r.top, r.right, r.bottom, round, round, p)
}

/** [book] as it lies at [pose], [open] of the way open; see [LooseBook.draw]. */
internal fun DrawScope.drawLoose(book: LooseBook, pose: BookPose, open: Float, px: Double) =
    drawIntoCanvas { book.draw(it.nativeCanvas, pose, open.toDouble(), px) }
