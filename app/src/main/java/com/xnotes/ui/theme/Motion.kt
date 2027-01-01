package com.xnotes.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Efnotes: how things move. What comes does so on a [spring] that lands without a swing: a menu out of its button,
 * a window, a panel from its edge, a page beside the one before it. What goes is quicker and only [leave]s, for
 * nobody waits to watch it. Nothing on its way out takes a touch, and nothing here runs while the page is written
 * on, turned or zoomed. With the tablet's own animations off, all of it is simply there.
 *
 * What a finger holds, or lets go of, has its own pace: a press is [small], a carried page or notebook [medium].
 */
internal object Motion {
    private val curve: Easing = CubicBezierEasing(0.32f, 0f, 0.12f, 1f)
    private val off: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    fun <T> small(): TweenSpec<T> = tween(120, easing = curve)
    fun <T> medium(out: Boolean = false): TweenSpec<T> = tween(if (out) 170 else 260, easing = curve)

    /** A spring at rest, to the eye, after [ms]. Turned round on its way, it goes on from where it is at the pace it has. */
    fun spring(ms: Int): SpringSpec<Float> {
        val pace = AT_REST / (ms / 1000f)
        return spring(dampingRatio = 1f, stiffness = pace * pace, visibilityThreshold = 0.001f)
    }

    fun leave(ms: Int): TweenSpec<Float> = tween(ms, easing = off)

    fun fade(ms: Int): TweenSpec<Float> = tween(ms, easing = LinearEasing)

    /** How many of its own times a spring takes until nothing of its way is left to be seen. */
    private const val AT_REST = 7.2f
}

/** How one kind of thing comes and goes, in milliseconds: its way [into] place, the [fade] it comes up in, its way [off]. */
internal class Pace(val into: Int, val fade: Int, val off: Int) {
    companion object {
        val MENU = Pace(360, 130, 170)
        val POPOVER = Pace(280, 100, 130)
        val WINDOW = Pace(430, 110, 210)
        val PANEL = Pace(420, 0, 220)
        val PAGE = Pace(380, 130, 130)
    }
}

/** Something that comes and goes: how far it is [along] into its place, how well it is [seen], and whether any of it is still [there]. */
@Stable
internal class Coming(there: Boolean = false) {
    private val way = Animatable(if (there) 1f else 0f)
    private val light = Animatable(if (there) 1f else 0f)
    var there by mutableStateOf(there)
        private set

    /** Whether it is in its place, and whole. */
    val settled by derivedStateOf { way.value == 1f && light.value == 1f }

    val along: Float get() = way.value
    val seen: Float get() = light.value

    /** Comes, or goes if not [up]. Called anew on its way, it turns round from where it is. */
    suspend fun move(up: Boolean, pace: Pace) {
        if (up) {
            there = true
            coroutineScope {
                launch { if (pace.fade > 0) light.animateTo(1f, Motion.fade(pace.fade)) else light.snapTo(1f) }
                launch { way.animateTo(1f, Motion.spring(pace.into)) }
            }
        } else if (there) {
            coroutineScope {
                if (pace.fade > 0) launch { light.animateTo(0f, Motion.fade(pace.off)) }
                launch { way.animateTo(0f, Motion.leave(pace.off)) }
            }
            there = false
        }
    }
}

/**
 * What is [up] on its way in, and out again once it is not. It is to be drawn while it is up or still [Coming.there].
 * With [standing], one that is up from the start stands there already.
 */
@Composable
internal fun rememberComing(up: Boolean, pace: Pace, standing: Boolean = false): Coming {
    val c = remember { Coming(standing && up) }
    LaunchedEffect(up) { c.move(up, pace) }
    return c
}
