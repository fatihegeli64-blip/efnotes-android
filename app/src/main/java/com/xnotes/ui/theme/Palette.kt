package com.xnotes.ui.theme

import com.xnotes.core.model.AudioLook
import com.xnotes.core.model.Rgba
import com.xnotes.settings.Desk
import com.xnotes.settings.DeskDecor
import com.xnotes.settings.Preferences
import kotlin.math.abs

/** The design tokens for one appearance (spec 11 §1), built from a Material 3 scheme. */
data class Palette(
    val bg: Rgba,
    val panel: Rgba,
    val paper: Rgba,
    val paperBorder: Rgba,
    val accent: Rgba,
    val border: Rgba,
    val text: Rgba,
    val textDim: Rgba,
    val surface: Rgba,
    val surfaceHi: Rgba,
    val menuBg: Rgba,
    val isDark: Boolean,
    val materialColors: MaterialColors,
    /** Efnotes: the desk drawn behind the pages. */
    val deskStyle: Desk = Desk.PLAIN,
    /** Efnotes: what lies on it beside the book. */
    val deskDecor: DeskDecor = DeskDecor.NONE,
    /** Efnotes: the open book's cover, null for the one the accent gives it, see [bookCover]. */
    val board: Rgba? = null,
) {
    fun accentAlpha(alpha: Int): Rgba = accent.withAlpha(alpha)

    val onAccent: Rgba get() = materialColors.onPrimary
    /** A chosen thing: dark sets it on its tonal container, light fills it with the accent itself. */
    val selectionBackground: Rgba get() = if (isDark) materialColors.primaryContainer else accent
    val selectionForeground: Rgba get() = if (isDark) materialColors.onPrimaryContainer else onAccent

    /** What lies behind the pages and the home screen: Material's near-white surface in light, the darkest fill in dark. */
    val desk: Rgba get() = if (isDark) bg else materialColors.surface

    /** The inside of a folder chip: white in light, so it stands off the desk; none in dark, where the desk shows through. */
    val chipFill: Rgba get() = if (isDark) Rgba(0, 0, 0, 0) else surface

    /** Material's disabled content: onSurface at 38%. */
    val disabled: Rgba get() = materialColors.onSurface.withAlpha(97)

    /** The destructive tint, for delete actions sat among ordinary ones. */
    val danger: Rgba get() = if (isDark) Rgba(0xff, 0x69, 0x61) else Rgba(0xd7, 0x00, 0x15)

    companion object {
        /** Stands in wherever no theme is provided yet (and in tests). */
        val DEFAULT: Palette by lazy { materialDark(MaterialColors.seeded(Preferences.DEFAULT_MATERIAL_ACCENT, dark = true)) }

        /** Build the full chrome from a Material 3 scheme's tonal surfaces. */
        fun material(appearance: String, m: MaterialColors): Palette = when (appearance) {
            "light" -> materialLight(m)
            "oled" -> materialOled(m)
            else -> materialDark(m)
        }

        /** Clean white: bars, menus and paper are white over a near-white desk, edged by hairlines, not grey fills. */
        fun materialLight(m: MaterialColors): Palette = Palette(
            bg = m.surfaceContainer,
            panel = m.surfaceContainerLowest,
            paper = m.surfaceContainerLowest,
            paperBorder = ColorMath.mix(m.outlineVariant, m.surfaceContainerLowest, 0.2),
            accent = m.primary,
            // Near outlineVariant, so a white chip or field still shows its edge on the grey desk.
            border = ColorMath.mix(m.outlineVariant, m.surfaceContainerHighest, 0.3),
            text = m.onSurface,
            textDim = ColorMath.mix(m.onSurfaceVariant, m.outline, 0.5),
            surface = m.surfaceContainerLowest,
            surfaceHi = m.surfaceContainerHigh,
            menuBg = m.surfaceContainerLowest,
            isDark = false,
            materialColors = m,
        )

        fun materialDark(m: MaterialColors): Palette = Palette(
            bg = m.surfaceContainerLowest,
            panel = m.surface,
            paper = m.surfaceContainerLow,
            paperBorder = m.outlineVariant,
            accent = m.primary,
            // Raw outlineVariant reads too hard against the chrome; sink it a third of the way in.
            border = ColorMath.mix(m.outlineVariant, m.surfaceContainerLowest, 0.35),
            text = m.onSurface,
            textDim = m.onSurfaceVariant,
            surface = m.surfaceContainerHigh,
            surfaceHi = m.surfaceContainerHighest,
            menuBg = m.surfaceContainerLow,
            isDark = true,
            materialColors = m,
        )

        /** Material OLED: the big surfaces drop to pure black, small lifts step down one slot. */
        fun materialOled(m: MaterialColors): Palette {
            val black = hex(0x000000)
            return materialDark(m).copy(
                bg = black,
                panel = black,
                paper = black,
                menuBg = black,
                surface = m.surfaceContainerLow,
                surfaceHi = m.surfaceContainer,
            )
        }

        private fun hex(rgb: Int): Rgba =
            Rgba((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF, 255)
    }
}

/** The audio pill's colours: this theme's accent over its paper. */
fun Palette.audioLook(): AudioLook = with(materialColors) {
    AudioLook.of(primary, onPrimary, primaryContainer, onPrimaryContainer, paper)
}

/** Small pure colour math for accent derivations (spec 11 §1). */
object ColorMath {

    /** Darken toward black by [amount] (0..1). */
    fun darken(c: Rgba, amount: Double): Rgba {
        val a = amount.coerceIn(0.0, 1.0)
        fun mix(v: Int) = (v * (1 - a)).toInt().coerceIn(0, 255)
        return Rgba(mix(c.r), mix(c.g), mix(c.b), c.a)
    }

    /** Linear mix of [a] toward [b] by [t] (0..1). */
    fun mix(a: Rgba, b: Rgba, t: Double): Rgba {
        val k = t.coerceIn(0.0, 1.0)
        fun ch(x: Int, y: Int) = (x + (y - x) * k).toInt().coerceIn(0, 255)
        return Rgba(ch(a.r, b.r), ch(a.g, b.g), ch(a.b, b.b), ch(a.a, b.a))
    }

    fun rgbToHsv(c: Rgba): DoubleArray {
        val r = c.r / 255.0
        val g = c.g / 255.0
        val b = c.b / 255.0
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        var h = when {
            delta < 1e-9 -> 0.0
            max == r -> 60.0 * (((g - b) / delta) % 6.0)
            max == g -> 60.0 * (((b - r) / delta) + 2.0)
            else -> 60.0 * (((r - g) / delta) + 4.0)
        }
        if (h < 0) h += 360.0
        val s = if (max < 1e-9) 0.0 else delta / max
        return doubleArrayOf(h, s, max)
    }

    fun hsvToRgb(h: Double, s: Double, v: Double, alpha: Int = 255): Rgba {
        val c = v * s
        val x = c * (1 - abs((h / 60.0) % 2 - 1))
        val m = v - c
        val (r1, g1, b1) = when {
            h < 60 -> Triple(c, x, 0.0)
            h < 120 -> Triple(x, c, 0.0)
            h < 180 -> Triple(0.0, c, x)
            h < 240 -> Triple(0.0, x, c)
            h < 300 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        fun ch(v0: Double) = ((v0 + m) * 255).toInt().coerceIn(0, 255)
        return Rgba(ch(r1), ch(g1), ch(b1), alpha)
    }
}

/** Efnotes: this colour moved [t] of the way to [to]. */
fun Rgba.mixTo(to: Rgba, t: Double): Rgba = Rgba(
    (r + (to.r - r) * t).toInt().coerceIn(0, 255),
    (g + (to.g - g) * t).toInt().coerceIn(0, 255),
    (b + (to.b - b) * t).toInt().coerceIn(0, 255),
    255,
)

private val WHITE = Rgba(255, 255, 255)
private val BLACK = Rgba(0, 0, 0)

private val GRAPHITE = Rgba(0x3a, 0x3e, 0x46)
private val GRAPHITE_DARK = Rgba(0x26, 0x28, 0x2e)

/** Efnotes: a calm light grey the desk is laid in, with only a breath of the theme colour. */
private val PAPER_GREY = Rgba(0xea, 0xeb, 0xee)

/** The tile behind a bar's chosen button: a breath of the accent over the bar's own ground, solid so an icon's gaps can take it. */
val Palette.barTile: Rgba get() = panel.mixTo(accent, if (isDark) 0.2 else 0.12)

/** What is drawn on [barTile]: the accent, a little deeper in light so a small name still reads on the tile. */
val Palette.barChosen: Rgba get() = if (isDark) accent else accent.mixTo(BLACK, 0.13)

/*
 * Efnotes: what every window, menu and control is made of. A window is a pale ground with white plates on it,
 * and a control on either is a grey fill with no line round it: one that is chosen takes [accentWash] and [accentInk].
 */

/** Whether the theme's big surfaces are pitch black, which leaves only the lifts to tell one thing from another. */
private val Palette.pitch: Boolean get() = isDark && menuBg == bg

/** What the plates of a window or a popover lie on. */
val Palette.ground: Rgba get() = when {
    !isDark -> Rgba(0xf2, 0xf2, 0xf7)
    pitch -> materialColors.surfaceContainer
    else -> materialColors.surfaceContainerHigh
}

/** A plate on the [ground]. */
val Palette.plate: Rgba get() = when {
    !isDark -> WHITE
    pitch -> materialColors.surfaceContainerHigh
    else -> materialColors.surfaceContainerHighest
}

/** The list down the side of a window, beside the [ground] of what it opens. */
val Palette.side: Rgba get() = if (isDark) ground.mixTo(BLACK, 0.1) else Rgba(0xfb, 0xfb, 0xfd)

/** The sheet of a menu of plain rows, or of a question. */
val Palette.sheet: Rgba get() = if (isDark) ground else WHITE

/** A control on a plate or a sheet: a field, a button that is not the way ahead, the track of a row of segments. */
val Palette.fill: Rgba get() = if (isDark) Rgba(150, 145, 155, 66) else Rgba(120, 120, 128, 36)

/** A stronger [fill]: a switch that is off, the track of a slider. */
val Palette.fillHi: Rgba get() = if (isDark) Rgba(150, 145, 155, 92) else Rgba(120, 120, 128, 51)

/** The segment of a row that is chosen, lifted off the row's [fill]. */
val Palette.segment: Rgba get() = if (isDark) plate.mixTo(WHITE, 0.17) else WHITE

/** The hairline between rows. */
val Palette.rule: Rgba get() = if (isDark) Rgba(255, 255, 255, 33) else Rgba(60, 60, 67, 41)

/** The faintest ink: the arrow into another page, the mark of what is not chosen. */
val Palette.textFaint: Rgba get() = text.withAlpha(if (isDark) 107 else 100)

/** Words and icons in the accent, deep enough in light to be read. */
val Palette.accentInk: Rgba get() = barChosen

/** What lies behind a thing that is chosen. */
val Palette.accentWash: Rgba get() = accent.withAlpha(if (isDark) 51 else 31)

/** Efnotes: the book's hard cover: the look's own, or a deep graphite with a hint of the theme colour (calm, like cloth board). */
val Palette.bookCover: Rgba get() = board ?: coverIn(accent, isDark)

/** The cover [accent] gives a book. */
internal fun coverIn(accent: Rgba, dark: Boolean): Rgba = accent.mixTo(if (dark) GRAPHITE_DARK else GRAPHITE, if (dark) 0.78 else 0.8)

/**
 * Efnotes: the desk wash behind the pages and the library, a quiet grey barely tinted by the theme
 * colour: the light top, the middle, the bottom, then the two clouds and the highlight.
 */
val Palette.deskTints: List<Rgba> get() = listOf(
    accent.mixTo(PAPER_GREY, 0.97).mixTo(WHITE, 0.35), accent.mixTo(PAPER_GREY, 0.95), accent.mixTo(PAPER_GREY, 0.96),
    accent.mixTo(PAPER_GREY, 0.88), accent.mixTo(PAPER_GREY, 0.9), WHITE,
)

/** Efnotes: one wash of the desk, in fractions of the area it covers. */
sealed class DeskLayer {
    data class Fill(val color: Rgba) : DeskLayer()
    /** From the top-left corner to ([toX], [toY]) through [colors], at [stops]. */
    data class Linear(val colors: List<Rgba>, val stops: List<Float>, val toX: Float, val toY: Float) : DeskLayer()
    /** A soft cloud at ([x], [y]) fading out over [radius] of the longer side, from [alpha] to none. */
    data class Cloud(val x: Float, val y: Float, val radius: Float, val color: Rgba, val alpha: Int = 255) : DeskLayer()
}

private val NIGHT = Rgba(0x14, 0x14, 0x1c)

/** Efnotes: the colour of the desk [desk] at a glance: what is seen before its picture is, and what ink over it must read on. */
fun Palette.deskGround(desk: Desk = deskStyle): Rgba = when (desk) {
    // Calm by design: the theme colour only tints the grey, it never paints the desk.
    Desk.PLAIN -> if (isDark) this.desk else accent.mixTo(PAPER_GREY, 0.95)
    Desk.NIGHT -> accent.mixTo(NIGHT, 0.88)
    else -> desk.ground!!.mixTo(BLACK, 1 - deskLight(desk))
}

/** Efnotes: how much of its own light the picture of [desk] is seen in, less in a dark theme. */
fun Palette.deskLight(desk: Desk = deskStyle): Double = if (isDark) desk.dusk else 1.0

/** Efnotes: how much of its own light what lies on the desk is seen in: dimmed in a dark theme, yet still to be made out. */
val Palette.decorLight: Double get() = if (isDark) 0.52 else 1.0

/** Efnotes: the washes [desk] is painted with; under a picture, the one colour it is taken for until it is there. */
fun Palette.deskLayers(desk: Desk = deskStyle): List<DeskLayer> {
    val ground = deskGround(desk)
    return when {
        // One light from the top left, as on every other desk.
        desk == Desk.PLAIN && !isDark -> listOf(
            DeskLayer.Linear(listOf(ground.mixTo(WHITE, 0.3), ground, ground.mixTo(BLACK, 0.015)), listOf(0f, 0.5f, 1f), 0.8f, 1f),
        )
        desk == Desk.NIGHT -> listOf(
            DeskLayer.Fill(ground),
            DeskLayer.Cloud(0.12f, 0.12f, 0.62f, ground.mixTo(WHITE, 0.11)),
            DeskLayer.Cloud(0.92f, 0.88f, 0.55f, ground.mixTo(WHITE, 0.06)),
        )
        else -> listOf(DeskLayer.Fill(ground))
    }
}

/** Efnotes: how much of a [w] by [h] picture of a desk is seen, from its top left corner, once it covers [toW] by [toH] unstretched. */
fun deskPart(w: Int, h: Int, toW: Int, toH: Int): Pair<Int, Int> {
    val scale = maxOf(toW.toDouble() / w, toH.toDouble() / h)
    return Math.round(toW / scale).toInt().coerceIn(1, w) to Math.round(toH / scale).toInt().coerceIn(1, h)
}

/** Efnotes: the quiet wash behind the library and the windows, whatever the books lie on once open. */
val Palette.shelfLayers: List<DeskLayer> get() = if (isDark) listOf(
    DeskLayer.Fill(desk),
    DeskLayer.Cloud(0.15f, 0.2f, 0.6f, accent.mixTo(desk, 0.86)),
    DeskLayer.Cloud(0.85f, 0.3f, 0.55f, accent.mixTo(desk, 0.92)),
    DeskLayer.Cloud(0.5f, 1f, 0.6f, accent.mixTo(desk, 0.9)),
) else deskTints.let { t ->
    listOf(
        DeskLayer.Linear(listOf(t[0], t[1], t[2]), listOf(0f, 0.55f, 1f), 0.3f, 1f),
        DeskLayer.Cloud(0.18f, 0.3f, 0.55f, t[3], 0x90),
        DeskLayer.Cloud(0.85f, 0.72f, 0.5f, t[4], 0x80),
        DeskLayer.Cloud(0.9f, 0.08f, 0.4f, t[5], 0x90),
    )
}

/** Efnotes: these washes faded [t] of the way to white (light) or to the plain desk (dark), for a calmer library. */
fun List<DeskLayer>.paler(palette: Palette, t: Double): List<DeskLayer> {
    val to = if (palette.isDark) palette.desk else WHITE
    fun Rgba.f() = mixTo(to, t)
    return map { l ->
        when (l) {
            is DeskLayer.Fill -> DeskLayer.Fill(l.color.f())
            is DeskLayer.Linear -> l.copy(colors = l.colors.map { it.f() })
            is DeskLayer.Cloud -> l.copy(color = l.color.f())
        }
    }
}
