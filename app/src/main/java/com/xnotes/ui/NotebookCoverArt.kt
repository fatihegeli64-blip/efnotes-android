package com.xnotes.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.StringRes
import com.xnotes.R
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Efnotes: the New notebook sheet's cover tabs. */
internal enum class CoverGroup(@StringRes val label: Int) {
    BASIC(R.string.nb_tab_basic),
    PATTERN(R.string.nb_tab_patterns),
    LANDSCAPE(R.string.nb_tab_landscape),
    GRAPHIC(R.string.nb_tab_graphic),
}

/** Efnotes: a cover design, painted in the chosen colour by [NotebookCoverArt]. */
internal enum class CoverDesign(val group: CoverGroup, @StringRes val label: Int) {
    NONE(CoverGroup.BASIC, R.string.nb_cover_none),
    PLAIN(CoverGroup.BASIC, R.string.nb_cover_plain),
    GRADIENT(CoverGroup.BASIC, R.string.nb_cover_gradient),
    STRIPED(CoverGroup.BASIC, R.string.nb_cover_striped),
    DOTS(CoverGroup.PATTERN, R.string.nb_cover_dots),
    CHECK(CoverGroup.PATTERN, R.string.nb_cover_check),
    WAVES(CoverGroup.PATTERN, R.string.nb_cover_waves),
    TERRAZZO(CoverGroup.PATTERN, R.string.nb_cover_terrazzo),
    MOUNTAINS(CoverGroup.LANDSCAPE, R.string.nb_cover_mountains),
    SUNSET(CoverGroup.LANDSCAPE, R.string.nb_cover_sunset),
    OCEAN(CoverGroup.LANDSCAPE, R.string.nb_cover_ocean),
    NIGHT(CoverGroup.LANDSCAPE, R.string.nb_cover_night),
    CIRCLES(CoverGroup.GRAPHIC, R.string.nb_cover_circles),
    ARCHES(CoverGroup.GRAPHIC, R.string.nb_cover_arches),
    BLOCKS(CoverGroup.GRAPHIC, R.string.nb_cover_blocks),
    TRIANGLES(CoverGroup.GRAPHIC, R.string.nb_cover_triangles),
}

/**
 * Efnotes: paints a notebook cover into an Android canvas, the same code for the sheet's previews
 * and for the picture laid on the new note's cover page. Every length is a share of the width, so
 * a thumbnail and the full page look alike.
 */
internal object NotebookCoverArt {

    /** The cover colours offered, as ARGB. */
    val COLOURS = intArrayOf(
        0xFF8E4A6B.toInt(), 0xFF4F6BC8.toInt(), 0xFF5FA88A.toInt(), 0xFFB8804A.toInt(), 0xFF7A62B0.toInt(),
        0xFFC0626A.toInt(), 0xFF4A4F58.toInt(), 0xFFD9B45A.toInt(), 0xFFE58FB0.toInt(), 0xFF7FB8DE.toInt(),
    )

    fun mix(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - u) + ((b shr shift) and 0xFF) * u).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    fun dark(c: Int, t: Float) = mix(c, 0xFF000000.toInt(), t)
    fun light(c: Int, t: Float) = mix(c, 0xFFFFFFFF.toInt(), t)
    private fun alpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    fun luminance(c: Int): Float =
        (0.2126f * ((c shr 16) and 0xFF) + 0.7152f * ((c shr 8) and 0xFF) + 0.0722f * (c and 0xFF)) / 255f

    /** Paints [design] in [colour] at [w] by [h] pixels, then [title] and [subtitle] when given. */
    fun paint(c: Canvas, w: Int, h: Int, design: CoverDesign, colour: Int, title: String?, subtitle: String?) {
        val W = w.toFloat()
        val H = h.toFloat()
        val s = W / 100f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val base = colour
        c.save()
        c.clipRect(0f, 0f, W, H)
        // Where the title sits: high on a landscape, so it stays in the sky.
        var titleY = H * 0.36f
        var ink = 0xFFFFFFFF.toInt()
        when (design) {
            CoverDesign.NONE -> c.drawColor(light(base, 0.9f))
            CoverDesign.PLAIN -> c.drawColor(dark(base, 0.12f))
            CoverDesign.GRADIENT -> {
                p.shader = LinearGradient(0f, 0f, W * 0.3f, H, dark(base, 0.18f), light(base, 0.28f), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, W, H, p)
            }
            CoverDesign.STRIPED -> {
                c.drawColor(dark(base, 0.1f))
                p.color = alpha(dark(base, 0.35f), 150)
                c.save()
                c.rotate(45f, W / 2, H / 2)
                val d = max(W, H) * 1.5f
                var x = -d
                while (x < d) {
                    c.drawRect(W / 2 + x, H / 2 - d, W / 2 + x + 1.6f * s, H / 2 + d, p)
                    x += 3.4f * s
                }
                c.restore()
            }
            CoverDesign.DOTS -> {
                c.drawColor(dark(base, 0.08f))
                p.color = alpha(light(base, 0.6f), 170)
                val step = 8f * s
                var row = 0
                var y = step / 2
                while (y < H + step) {
                    var x = if (row % 2 == 0) step / 2 else step
                    while (x < W + step) {
                        c.drawCircle(x, y, 1.5f * s, p)
                        x += step
                    }
                    y += step * 0.866f
                    row++
                }
            }
            CoverDesign.CHECK -> {
                c.drawColor(dark(base, 0.12f))
                val step = 16f * s
                p.color = alpha(light(base, 0.45f), 60)
                var x = 0f
                while (x < W) { c.drawRect(x, 0f, x + 6f * s, H, p); x += step }
                var y = 0f
                while (y < H) { c.drawRect(0f, y, W, y + 6f * s, p); y += step }
                p.color = alpha(dark(base, 0.5f), 90)
                x = 9f * s
                while (x < W) { c.drawRect(x, 0f, x + 0.8f * s, H, p); x += step }
                y = 9f * s
                while (y < H) { c.drawRect(0f, y, W, y + 0.8f * s, p); y += step }
            }
            CoverDesign.WAVES -> {
                c.drawColor(dark(base, 0.1f))
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.1f * s
                p.color = alpha(light(base, 0.55f), 120)
                val path = Path()
                var y = 4f * s
                while (y < H + 8f * s) {
                    path.reset()
                    var x = 0f
                    path.moveTo(0f, y)
                    while (x <= W) {
                        path.lineTo(x, y + sin(x / (16f * s) * 2 * PI).toFloat() * 2.2f * s)
                        x += s
                    }
                    c.drawPath(path, p)
                    y += 7f * s
                }
                p.style = Paint.Style.FILL
            }
            CoverDesign.TERRAZZO -> {
                c.drawColor(light(base, 0.82f))
                ink = dark(base, 0.45f)
                val r = java.util.Random(7)
                val tones = intArrayOf(base, dark(base, 0.25f), light(base, 0.35f), mix(base, 0xFFD9B45A.toInt(), 0.5f))
                repeat(140) {
                    p.color = alpha(tones[r.nextInt(tones.size)], 210)
                    val cx = r.nextFloat() * W
                    val cy = r.nextFloat() * H
                    val rad = (0.8f + r.nextFloat() * 2.6f) * s
                    val path = Path()
                    val n = 5 + r.nextInt(3)
                    for (k in 0 until n) {
                        val a = k * 2 * PI / n + r.nextFloat() * 0.6
                        val rr = rad * (0.6f + r.nextFloat() * 0.6f)
                        val px = cx + (kotlin.math.cos(a) * rr).toFloat()
                        val py = cy + (sin(a) * rr).toFloat()
                        if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    c.drawPath(path, p)
                }
            }
            CoverDesign.MOUNTAINS -> {
                p.shader = LinearGradient(0f, 0f, 0f, H * 0.6f, light(base, 0.55f), light(base, 0.3f), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, W, H, p)
                p.shader = null
                p.color = alpha(0xFFFFFFFF.toInt(), 215)
                c.drawCircle(W * 0.72f, H * 0.17f, 7f * s, p)
                ridge(c, p, W, H, s, H * 0.38f, dark(base, 0.25f), floatArrayOf(0.0f, 0.55f, 0.16f, 0.4f, 0.3f, 0.52f, 0.48f, 0.36f, 0.62f, 0.48f, 0.78f, 0.34f, 1f, 0.46f))
                ridge(c, p, W, H, s, H * 0.5f, dark(base, 0.42f), floatArrayOf(0.0f, 0.6f, 0.2f, 0.52f, 0.42f, 0.62f, 0.66f, 0.5f, 0.86f, 0.6f, 1f, 0.54f))
                ridge(c, p, W, H, s, H * 0.62f, dark(base, 0.58f), floatArrayOf(0.0f, 0.72f, 0.3f, 0.66f, 0.58f, 0.74f, 0.82f, 0.68f, 1f, 0.74f))
                titleY = H * 0.26f
            }
            CoverDesign.SUNSET -> {
                val horizon = H * 0.62f
                p.shader = LinearGradient(0f, 0f, 0f, horizon, dark(base, 0.15f), light(base, 0.35f), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, W, horizon, p)
                p.shader = LinearGradient(0f, horizon, 0f, H, dark(base, 0.55f), dark(base, 0.7f), Shader.TileMode.CLAMP)
                c.drawRect(0f, horizon, W, H, p)
                p.shader = null
                p.color = alpha(0xFFFFFFFF.toInt(), 230)
                c.save()
                c.clipRect(0f, 0f, W, horizon)
                c.drawCircle(W / 2, horizon, 13f * s, p)
                c.restore()
                p.color = alpha(0xFFFFFFFF.toInt(), 150)
                for (k in 0 until 6) {
                    val half = (12f - k * 1.8f) * s
                    val y = horizon + (2.5f + k * 2.6f) * s
                    c.drawRect(W / 2 - half, y, W / 2 + half, y + 0.7f * s, p)
                }
                titleY = H * 0.3f
            }
            CoverDesign.OCEAN -> {
                p.shader = LinearGradient(0f, 0f, 0f, H * 0.5f, light(base, 0.65f), light(base, 0.3f), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, W, H, p)
                p.shader = null
                val path = Path()
                for (k in 0 until 7) {
                    val top = H * (0.44f + k * 0.085f)
                    path.reset()
                    path.moveTo(0f, H)
                    var x = 0f
                    while (x <= W) {
                        path.lineTo(x, top + sin((x / (28f * s) + k * 0.7f) * 2 * PI).toFloat() * 2.4f * s)
                        x += s
                    }
                    path.lineTo(W, H)
                    path.close()
                    p.color = mix(light(base, 0.15f), dark(base, 0.4f), k / 6f)
                    c.drawPath(path, p)
                }
                titleY = H * 0.24f
            }
            CoverDesign.NIGHT -> {
                p.shader = LinearGradient(0f, 0f, 0f, H, dark(base, 0.72f), dark(base, 0.45f), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, W, H, p)
                p.shader = null
                val r = java.util.Random(11)
                repeat(70) {
                    p.color = alpha(0xFFFFFFFF.toInt(), 90 + r.nextInt(150))
                    c.drawCircle(r.nextFloat() * W, r.nextFloat() * H, (0.2f + r.nextFloat() * 0.45f) * s, p)
                }
                val moon = Path().apply { addCircle(W * 0.72f, H * 0.15f, 7f * s, Path.Direction.CW) }
                val bite = Path().apply { addCircle(W * 0.76f, H * 0.13f, 6.2f * s, Path.Direction.CW) }
                moon.op(bite, Path.Op.DIFFERENCE)
                p.color = alpha(light(base, 0.85f), 240)
                c.drawPath(moon, p)
            }
            CoverDesign.CIRCLES -> {
                c.drawColor(dark(base, 0.1f))
                p.color = alpha(light(base, 0.35f), 120)
                c.drawCircle(W * 0.15f, H * 0.85f, 45f * s, p)
                p.color = alpha(dark(base, 0.45f), 140)
                c.drawCircle(W * 0.95f, H * 0.12f, 30f * s, p)
                p.color = alpha(light(base, 0.65f), 120)
                c.drawCircle(W * 0.7f, H * 0.7f, 14f * s, p)
            }
            CoverDesign.ARCHES -> {
                c.drawColor(light(base, 0.78f))
                ink = dark(base, 0.45f)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 7f * s
                val cx = W / 2
                val cy = H * 0.98f
                val tones = intArrayOf(dark(base, 0.3f), base, light(base, 0.3f), light(base, 0.55f))
                for (k in tones.indices) {
                    p.color = tones[k]
                    val r = (44f - k * 9f) * s
                    c.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 180f, 180f, false, p)
                }
                p.style = Paint.Style.FILL
                titleY = H * 0.3f
            }
            CoverDesign.BLOCKS -> {
                c.drawColor(light(base, 0.75f))
                ink = dark(base, 0.5f)
                p.color = base
                c.drawRect(0f, H * 0.62f, W * 0.58f, H, p)
                p.color = dark(base, 0.3f)
                c.drawRect(W * 0.58f, H * 0.74f, W, H, p)
                p.color = light(base, 0.4f)
                c.drawRect(W * 0.7f, 0f, W, H * 0.22f, p)
                p.color = mix(base, 0xFFD9B45A.toInt(), 0.55f)
                c.drawRect(W * 0.58f, H * 0.62f, W * 0.8f, H * 0.74f, p)
                titleY = H * 0.36f
            }
            CoverDesign.TRIANGLES -> {
                c.drawColor(dark(base, 0.12f))
                val step = 12f * s
                val rows = (H / step).toInt() + 2
                val cols = (W / step).toInt() + 2
                for (j in 0 until rows) for (i in 0 until cols) {
                    val shade = ((i * 7 + j * 13) % 5) / 4f
                    p.color = alpha(if ((i + j) % 2 == 0) light(base, 0.5f) else dark(base, 0.5f), (20 + shade * 60).toInt())
                    val x = i * step
                    val y = j * step
                    val t = Path()
                    if ((i + j) % 2 == 0) {
                        t.moveTo(x, y); t.lineTo(x + step, y); t.lineTo(x, y + step)
                    } else {
                        t.moveTo(x + step, y); t.lineTo(x + step, y + step); t.lineTo(x, y + step)
                    }
                    t.close()
                    c.drawPath(t, p)
                }
            }
        }
        p.shader = null
        p.style = Paint.Style.FILL
        // The cloth's spine, a soft band down the left edge.
        if (design != CoverDesign.NONE) {
            p.shader = LinearGradient(0f, 0f, 5f * s, 0f, alpha(0xFF000000.toInt(), 46), alpha(0xFF000000.toInt(), 0), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 5f * s, H, p)
            p.shader = null
        }
        drawWords(c, W, s, titleY, title, subtitle, ink)
        c.restore()
    }

    private fun ridge(c: Canvas, p: Paint, W: Float, H: Float, s: Float, unused: Float, colour: Int, pts: FloatArray) {
        val path = Path()
        path.moveTo(0f, H)
        var k = 0
        while (k < pts.size) {
            path.lineTo(pts[k] * W, pts[k + 1] * H)
            k += 2
        }
        path.lineTo(W, H)
        path.close()
        p.color = colour
        c.drawPath(path, p)
    }

    private fun drawWords(c: Canvas, W: Float, s: Float, y: Float, title: String?, subtitle: String?, ink: Int) {
        val t = title?.trim().orEmpty()
        val sub = subtitle?.trim().orEmpty()
        if (t.isEmpty() && sub.isEmpty()) return
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            setShadowLayer(1.2f * s, 0f, 0.4f * s, alpha(0xFF000000.toInt(), if (luminance(ink) > 0.5f) 90 else 0))
        }
        var at = y
        if (t.isNotEmpty()) {
            tp.textSize = 9f * s
            val width = tp.measureText(t)
            if (width > W * 0.82f) tp.textSize *= W * 0.82f / width
            c.drawText(t, W / 2, at, tp)
            at += 8f * s
        }
        if (sub.isNotEmpty()) {
            tp.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            tp.letterSpacing = 0.12f
            tp.textSize = min(4.6f * s, 4.6f * s)
            val width = tp.measureText(sub)
            if (width > W * 0.82f) tp.textSize *= W * 0.82f / width
            c.drawText(sub, W / 2, at, tp)
        }
    }
}
