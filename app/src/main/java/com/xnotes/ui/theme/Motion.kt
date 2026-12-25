package com.xnotes.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween

/**
 * Efnotes: how the few things that move do it. Menus, windows, panels and lists simply come and go; only what a
 * finger holds, or lets go of, travels. A press is [small], a carried page or notebook [medium], and what goes
 * back is quicker than what comes. One curve for all: it starts at once and lands softly.
 */
internal object Motion {
    private val curve: Easing = CubicBezierEasing(0.32f, 0f, 0.12f, 1f)

    fun <T> small(): TweenSpec<T> = tween(120, easing = curve)
    fun <T> medium(out: Boolean = false): TweenSpec<T> = tween(if (out) 170 else 260, easing = curve)
}
