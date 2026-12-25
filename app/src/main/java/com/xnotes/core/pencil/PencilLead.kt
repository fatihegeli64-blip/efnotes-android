package com.xnotes.core.pencil

import kotlin.math.pow

/**
 * Efnotes: how a pencil marks the paper. The engine turns pressure into width; this turns the width
 * back into pressure and works out how dark the lead leaves each spot: darker pressed, paler towards
 * its sides, and only where it reaches down into the [PencilGrain].
 *
 * The constants are shared with the ink shader, so ink under the pen and ink on the page look alike.
 */
data class PencilLead(private val baseWidth: Double, private val minFactor: Double, private val pressed: Boolean) {

    /** Whether it writes at one width, so that nothing can be read back from it. */
    private val even: Boolean get() = !pressed || baseWidth <= 0.0 || 1.0 - minFactor < 0.02

    /** Half the width at full pressure, and the share of it left at none: what the ink shader works the width out from. */
    val fullest: Double get() = baseWidth / 2
    val least: Double get() = if (even) 1.0 else minFactor

    /** The smallest half-width the engine gives it. */
    val thinnest: Double get() = baseWidth / 2 * (if (pressed) minFactor else 1.0)

    /** Pressure in 0..1, read back from a [halfWidth]; a pencil that ignores pressure writes at one middling weight. */
    fun press(halfWidth: Float): Float {
        if (even) return EVEN
        return ((halfWidth * 2.0 / baseWidth - minFactor) / (1.0 - minFactor)).coerceIn(0.0, 1.0).toFloat()
    }

    companion object {
        /** The share of paper the middle of a feather-light stroke reaches, and what full pressure adds to it. */
        const val REACH = 0.46f
        const val REACH_PRESSED = 0.50f

        /** How gradually a bump goes from bare to covered. */
        const val SOFTNESS = 0.80f

        /** The darkest a mark gets, and the share of it a feather-light one has. */
        const val DARKEST = 0.90f
        const val LIGHT_SHARE = 0.45f

        /** The share of its reach the lead keeps at its sides. */
        const val SIDE_REACH = 0.45f

        /** The fall towards the sides: `(1 - u^SIDE_POWER)^SIDE_ROUND` at `u` of the way out. */
        const val SIDE_POWER = 2.2f
        const val SIDE_ROUND = 0.8f

        /** How soon that fall starts to fade the mark itself. */
        const val SIDE_FADE = 2.2f

        const val EVEN = 0.55f

        /** The fall towards the sides, 1 in the middle to 0 at the rim, by the square of the way out. */
        fun side(u2: Float): Float =
            if (u2 >= 1f) 0f else (1f - u2.coerceAtLeast(0f).pow(SIDE_POWER / 2)).pow(SIDE_ROUND)

        /** The ink's alpha for a [side], a [press] and the paper's [height], all in 0..1. */
        fun mark(side: Float, press: Float, height: Float): Float {
            val reach = (REACH + REACH_PRESSED * press) * (SIDE_REACH + (1 - SIDE_REACH) * side)
            val d = ((reach + SOFTNESS / 2 - height) / SOFTNESS).coerceIn(0f, 1f)
            return d * d * (3 - 2 * d) * (LIGHT_SHARE + (1 - LIGHT_SHARE) * press) * DARKEST * (side * SIDE_FADE).coerceAtMost(1f)
        }
    }
}
