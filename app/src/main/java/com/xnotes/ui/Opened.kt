package com.xnotes.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.xnotes.ui.theme.LocalUiFont

/**
 * Efnotes: how large what opens over a note or the library is drawn, of the size it is laid out at. Menus, the
 * bar's popovers, the side panel and the windows all go by it, their words, rows and pictures alike, so none of
 * them covers more of the screen than it has to.
 */
internal const val OPENED_SCALE = 0.84f

/** The screen's own density, [OPENED_SCALE] of it: always of the screen's, so one thing opened from another is no smaller still. */
@Composable
internal fun openedDensity(): Density {
    val set = LocalConfiguration.current
    val words = set.fontScale * LocalUiFont.current.scale
    return remember(set.densityDpi, words) { Density(set.densityDpi / 160f * OPENED_SCALE, words) }
}

/** Lays [content] out at [OPENED_SCALE], in the theme's own ink whatever the bar it opened from is made of. */
@Composable
internal fun Opened(content: @Composable () -> Unit) = CompositionLocalProvider(LocalDensity provides openedDensity(), LocalBarInk provides null, content = content)
