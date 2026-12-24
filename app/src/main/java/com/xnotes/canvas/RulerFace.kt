package com.xnotes.canvas

import com.xnotes.core.geometry.Geometry
import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.Rgba
import com.xnotes.core.pal.FontFace
import com.xnotes.core.pal.FontSpec
import com.xnotes.core.pal.Renderer
import kotlin.math.ceil

/**
 * Efnotes: the ruler as it is seen: a clear strip with bevelled edges over the page, millimetres along both and
 * the centimetres numbered from its zero, which lies near the screen's left while the ruler is in the middle.
 */
internal class RulerFace(dark: Boolean) {
    private val ink = if (dark) Rgba(227, 234, 240) else Rgba(51, 65, 78)
    private val shades = if (dark) listOf(Rgba(74, 86, 97, 236), Rgba(58, 68, 78, 220), Rgba(64, 75, 85, 214), Rgba(55, 65, 74, 220), Rgba(44, 52, 60, 236))
    else listOf(Rgba(247, 250, 253, 230), Rgba(230, 238, 245, 184), Rgba(237, 243, 248, 168), Rgba(224, 233, 241, 184), Rgba(211, 222, 232, 230))
    private val gleam = Rgba(255, 255, 255, if (dark) 60 else 242)
    private val bevel = Rgba(255, 255, 255, if (dark) 34 else 140)
    private val groove = if (dark) Rgba(0, 0, 0, 60) else Rgba(80, 100, 120, 31)
    private val topEdge = if (dark) Rgba(120, 136, 150) else Rgba(159, 176, 191)
    private val lowEdge = if (dark) Rgba(104, 120, 134) else Rgba(147, 165, 181)
    private val shadow = Rgba(0, 0, 0, if (dark) 14 else 6)

    /** Draw [ruler] over a screen [w] x [h] px, a centimetre of the page being [cmPx] on it and a dp [dp]. */
    fun draw(r: Renderer, ruler: Ruler, w: Double, h: Double, cmPx: Double, dp: Double) {
        if (cmPx <= 0.0) return
        // Drawn lying level about its centre and turned as a whole.
        val d = ruler.direction()
        val ends = listOf(Pt(0.0, 0.0), Pt(w, 0.0), Pt(0.0, h), Pt(w, h)).map { Geometry.dot(it - ruler.center, d) }
        val from = ruler.center.x + ends.min() - 4.0 * dp
        val to = ruler.center.x + ends.max() + 4.0 * dp
        val top = ruler.center.y - ruler.thicknessPx / 2.0
        val low = top + ruler.thicknessPx
        fun band(y: Double, tall: Double, color: Rgba) = r.fillRect(Rect(from, y, to - from, tall), color)
        r.save()
        r.turn(ruler.angleRad, ruler.center)
        for (i in 1..7) band(low, i * 1.7 * dp, shadow)
        r.fillShaded(Rect(from, top, to - from, low - top), shades, STOPS)
        band(top, 1.6 * dp, gleam)
        band(top - 0.6 * dp, 0.9 * dp, topEdge)
        band(low - dp, dp, lowEdge)
        band(top + 27.0 * dp, 1.1 * dp, bevel)
        band(top + 28.1 * dp, 0.8 * dp, groove)
        band(low - 28.0 * dp, 1.1 * dp, bevel)
        lines(r, from, to, top, low, ruler.center.x - (w / 2.0 - ZERO_DP * dp), cmPx / 10.0, dp)
        r.restore()
    }

    private fun lines(r: Renderer, from: Double, to: Double, top: Double, low: Double, zero: Double, mm: Double, dp: Double) {
        val step = RulerMath.lineStep(mm / dp)
        val number = RulerMath.numberStep(mm / dp) * 10
        val faint = ink.copy(a = 178)
        val font = FontSpec(NUMBER_DP * dp / POINTS_TO_PX, FontFace.SANS)
        var j = ceil((from - zero) / (step * mm)).toInt() * step
        while (zero + j * mm <= to) {
            val x = zero + j * mm
            val whole = j % 10 == 0
            val long = (if (whole) 17.0 else if (j % 5 == 0) 12.5 else 8.0) * dp
            val wide = (if (whole) 1.3 else 0.9) * dp
            val color = if (whole) ink else faint
            r.fillRect(Rect(x - wide / 2.0, top + 1.5 * dp, wide, long), color)
            r.fillRect(Rect(x - wide / 2.0, low - 1.5 * dp - long, wide, long), color)
            if (j >= 0 && j % number == 0) {
                val text = (j / 10).toString()
                r.drawTextRun(text, x - text.length * NUMBER_DP * DIGIT * dp / 2.0, top + 31.0 * dp, font, ink)
            }
            j += step
        }
    }

    private companion object {
        val STOPS = floatArrayOf(0f, 0.16f, 0.5f, 0.84f, 1f)

        /** How far in from the screen's left the zero lies while the ruler is in the middle. */
        const val ZERO_DP = 34.0

        const val NUMBER_DP = 12.0

        /** A digit's width, in its size. */
        const val DIGIT = 0.5615

        /** Pixels to a point of [FontSpec.pointSize]. */
        const val POINTS_TO_PX = 150.0 / 72.0
    }
}
