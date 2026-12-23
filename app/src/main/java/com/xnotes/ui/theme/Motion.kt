package com.xnotes.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween

/**
 * Efnotes: how things move, everywhere the same. Three lengths, by how far a thing travels: a mark or a
 * press is [SMALL], a menu, a panel or a list [MEDIUM], a book or a whole screen [LARGE]. What leaves is
 * quicker than what comes, since nobody waits to watch it go. One curve for all: it starts at once and lands softly.
 */
internal object Motion {
    const val SMALL = 120
    const val MEDIUM = 260
    const val LARGE = 450
    const val SMALL_OUT = 90
    const val MEDIUM_OUT = 170
    const val LARGE_OUT = 340

    val curve: Easing = CubicBezierEasing(0.32f, 0f, 0.12f, 1f)

    fun <T> small(out: Boolean = false): TweenSpec<T> = tween(if (out) SMALL_OUT else SMALL, easing = curve)
    fun <T> medium(out: Boolean = false): TweenSpec<T> = tween(if (out) MEDIUM_OUT else MEDIUM, easing = curve)
    fun <T> large(out: Boolean = false): TweenSpec<T> = tween(if (out) LARGE_OUT else LARGE, easing = curve)
}
