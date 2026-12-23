package com.xnotes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.xnotes.ui.theme.Motion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * What lies under a row of tabs, on its way from one to another: what was [shown] goes a little away from the
 * tab picked, then what is under that one comes from its side. Only one of the two is ever there to be drawn.
 */
@Stable
internal class SideSwap(first: Int) {
    var shown by mutableIntStateOf(first)
        private set
    private val aside = Animatable(0f)
    private val seen = Animatable(1f)

    /** Slides and fades with the turn. */
    val slide = Modifier.graphicsLayer {
        translationX = aside.value.dp.toPx()
        alpha = seen.value
    }

    /** Goes to tab [to], or [atOnce] with nothing moving. */
    suspend fun turn(to: Int, atOnce: Boolean) {
        if (atOnce) {
            shown = to
            aside.snapTo(0f)
            seen.snapTo(1f)
            return
        }
        if (to != shown) {
            val way = if (to > shown) 1f else -1f
            coroutineScope {
                launch { seen.animateTo(FAINT, tween(GO, easing = LinearEasing)) }
                launch { aside.animateTo(-GONE * way, tween(GO, easing = LinearEasing)) }
            }
            shown = to
            aside.snapTo(COMES * way)
        }
        coroutineScope {
            launch { seen.animateTo(1f, tween(160, easing = LinearEasing)) }
            launch { aside.animateTo(0f, tween(COME, easing = Motion.curve)) }
        }
    }

    private companion object {
        const val GO = 70
        const val COME = 300
        const val GONE = 24f
        const val COMES = 60f

        /** How faint the one is as the other takes its place: never quite nothing, which would read as a blink. */
        const val FAINT = 0.12f
    }
}

/** The swap under tabs of which [picked] is on; [atOnce] skips the motion. */
@Composable
internal fun rememberSideSwap(picked: Int, atOnce: Boolean = false): SideSwap {
    val swap = remember { SideSwap(picked) }
    LaunchedEffect(picked) { swap.turn(picked, atOnce) }
    return swap
}
