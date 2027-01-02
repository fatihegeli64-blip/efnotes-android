package com.xnotes.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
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
 * Efnotes: how things move: a little, and briefly. A menu and a window come up where they stand, all but their own
 * size from the start, a panel from just beside its place, one page over another without a step. What goes is
 * quicker still, for nobody waits to watch it. Nothing on its way out takes a touch, and nothing here runs while
 * the page is written on, turned or zoomed. With the tablet's own animations off, all of it is simply there.
 *
 * What a finger holds, or lets go of, has its own pace: a press is [small], a carried page or notebook [medium].
 */
internal object Motion {
    private val curve: Easing = CubicBezierEasing(0.32f, 0f, 0.12f, 1f)
    private val quick: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    private val along: Easing = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)
    private val light: Easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

    fun <T> small(): TweenSpec<T> = tween(120, easing = curve)
    fun <T> medium(out: Boolean = false): TweenSpec<T> = tween(if (out) 170 else 260, easing = curve)

    /** Into its place, or out of it: most of the way at once, the rest gently. */
    fun move(ms: Int): TweenSpec<Float> = tween(ms, easing = quick)

    /** From one place to another, both in sight. */
    fun glide(ms: Int): TweenSpec<Float> = tween(ms, easing = along)

    fun fade(ms: Int): TweenSpec<Float> = tween(ms, easing = light)
}

/**
 * How one kind of thing comes and goes, in milliseconds: its way [into] place, the [fade] it comes up in, its way
 * [off]; and how [small] it is as it starts.
 */
internal class Pace(val into: Int, val fade: Int, val off: Int, val small: Float = 1f) {
    companion object {
        val MENU = Pace(170, 130, 110, small = 0.95f)
        val POPOVER = Pace(90, 90, 80)
        val WINDOW = Pace(210, 100, 140, small = 0.96f)
        val PANEL = Pace(200, 90, 130)
        val PAGE = Pace(120, 120, 100)
    }
}

/**
 * Something that comes and goes: how far it is [along] into its place, how well it is [seen], how far the dark
 * behind it has [dimmed], and whether any of it is still [there].
 */
@Stable
internal class Coming(there: Boolean = false) {
    private val way = Animatable(if (there) 1f else 0f)
    private val light = Animatable(if (there) 1f else 0f)
    private val dark = Animatable(if (there) 1f else 0f)
    var there by mutableStateOf(there)
        private set

    /** Whether it is in its place, and whole. */
    val settled by derivedStateOf { way.value == 1f && light.value == 1f }

    val along: Float get() = way.value
    val seen: Float get() = light.value
    val dimmed: Float get() = dark.value

    /** Comes, or goes if not [up]. Called anew on its way, it turns round from where it is. */
    suspend fun move(up: Boolean, pace: Pace) {
        if (up) {
            there = true
            coroutineScope {
                launch { light.animateTo(1f, Motion.fade(pace.fade)) }
                launch { dark.animateTo(1f, Motion.fade(pace.into)) }
                launch { way.animateTo(1f, Motion.move(pace.into)) }
            }
        } else if (there) {
            coroutineScope {
                launch { light.animateTo(0f, Motion.fade(pace.off)) }
                launch { dark.animateTo(0f, Motion.fade(pace.off)) }
                launch { way.animateTo(0f, Motion.move(pace.off)) }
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
