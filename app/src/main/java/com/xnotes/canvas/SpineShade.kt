package com.xnotes.canvas

/**
 * How an open spread darkens toward its spine, where the paper curves down into the binding. Only
 * numbers: the view lays them on each page as a gradient, on the pages at rest and on a turning leaf
 * alike, so a leaf lifts out of the shade and lands in it without a seam.
 */
internal object SpineShade {
    /** How far out from the spine the shade reaches, as a share of the page's width. */
    const val REACH = 0.16

    /** The light lost right at the spine: enough to round the paper into it, no line and no dark band. */
    private const val DEEPEST = 0.09

    /** Dark paper has little light to lose, so its shade is laid on thicker. */
    private const val ON_DARK = 1.6

    /** Where along the reach the gradient is given its [colors]. */
    val STOPS = floatArrayOf(0f, 0.07f, 0.14f, 0.21f, 0.29f, 0.37f, 0.47f, 0.58f, 0.7f, 0.84f, 1f)

    /** The share of light lost [t] of the way out from the spine to where the shade ends. */
    fun depth(t: Double): Double {
        val k = 1.0 - t.coerceIn(0.0, 1.0)
        return DEEPEST * k * k * (0.35 + 0.65 * k)
    }

    /** Black at the depth of each of [STOPS], for light paper or [dark]. */
    fun colors(dark: Boolean): IntArray = IntArray(STOPS.size) { i ->
        val a = depth(STOPS[i].toDouble()) * (if (dark) ON_DARK else 1.0)
        Math.round(a * 255).toInt().coerceIn(0, 255) shl 24
    }

    /** The edge of [page] that meets the spine in [row]: 1 its right, -1 its left, 0 when it lies alone. */
    fun edge(row: IntRange, page: Int): Int = when {
        row.first == row.last || page !in row -> 0
        page == row.first -> 1
        else -> -1
    }
}
