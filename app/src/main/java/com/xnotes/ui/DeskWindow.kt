package com.xnotes.ui

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.ExperimentalTransitionApi
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.xnotes.R
import com.xnotes.ui.glass.GlassMenuLayer
import com.xnotes.ui.glass.GlassMenus
import com.xnotes.ui.glass.LocalGlassBackdrop
import com.xnotes.ui.glass.LocalGlassMenus
import com.xnotes.ui.glass.LocalOnGlass
import com.xnotes.ui.glass.LocalMenuMark
import com.xnotes.ui.glass.MenuHost
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.sqrt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/*
 * Efnotes: short business is done in a window in the middle of the screen, with the library or the note
 * still there behind it: Settings, Cloud, Trash and About in a small one as high as what it holds, making a
 * notebook, a planner or stickers in a large one. A tap beside it, its ✕ and Back all close it.
 */

/** The most room a small window takes. */
private val WINDOW_W = 540.dp
private val WINDOW_H = 956.dp

/** The room a [TaskWindow]'s sheet takes, wider on a screen lying flat for its two columns, and the width of a screen from which it is a window at all. */
private val SHEET_W = 640.dp
private val SHEET_WIDE = 1000.dp
private val SHEET_H = 1050.dp
private val SHEET_FROM = 600.dp

/** Whether the [TaskWindow] this is read in is done opening; true outside of one. */
internal val LocalWindowLanded = staticCompositionLocalOf<() -> Boolean> { { true } }

/** Waits for the window to be done opening ([LocalWindowLanded]), so what is drawn for it never competes with its motion. */
internal suspend fun awaitLanded(landed: () -> Boolean) { if (!landed()) snapshotFlow(landed).first { it } }

/**
 * How far a [TaskWindow] laid out in parts has come. It stays out of sight until [laid], so the work of making it
 * is over before anything moves and its motion never skips.
 */
internal class WindowParts(laid: Boolean) { var laid by mutableStateOf(laid) }

internal val LocalWindowParts = staticCompositionLocalOf { WindowParts(true) }

/** The longest a window waits for its parts, however slow the device. */
private const val PARTS_WAIT_MS = 500L

/** How faint a window is while it waits: too faint to be seen, yet drawn, so its letters and shapes are ready as it starts to move. */
private const val UNSEEN = 0.004f

/** How dark the screen behind a window goes. */
private const val SCRIM = 0.32f

/** What a window grows from as it opens. */
private const val GROWS_FROM = 0.94f

/** The desk's own wash, bounded and lifted: a window's surface, for cards to stand on. */
@Composable
private fun Modifier.windowSheet(): Modifier {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.extraLarge
    return shadow(18.dp, shape).clip(shape).background(palette.desk.toComposeColor()).efnotesDesk(palette)
        .border(1.dp, palette.border.toComposeColor(), shape)
}

/**
 * The soft shade under a picture lying in a window, [height] off it. It is painted with the picture rather
 * than cast by the system's own light, whose shade moves with the place on the screen: scrolled, and stretched
 * at an end, a picture there kept losing it and getting it back.
 */
internal fun Modifier.paintedShade(height: Dp, shape: Shape): Modifier = drawWithCache {
    val face = when (val o = shape.createOutline(size, layoutDirection, this)) {
        is Outline.Rounded -> o.roundRect
        is Outline.Rectangle -> RoundRect(o.rect)
        is Outline.Generic -> RoundRect(o.path.getBounds())
    }
    val reach = height.toPx() * 1.6f
    val fall = height.toPx() * 0.35f
    // Laid one over the other, each a little smaller, they fade out toward the edge with no step to be seen.
    val rings = List(SHADE_RINGS) { i ->
        val out = reach * (1f - sqrt((i + 0.5f) / SHADE_RINGS))
        fun round(r: CornerRadius) = CornerRadius(r.x + out, r.y + out)
        Path().apply {
            addRoundRect(
                RoundRect(
                    face.left - out, face.top - out + fall, face.right + out, face.bottom + out + fall,
                    round(face.topLeftCornerRadius), round(face.topRightCornerRadius), round(face.bottomRightCornerRadius), round(face.bottomLeftCornerRadius),
                ),
            )
        }
    }
    onDrawBehind { rings.forEach { drawPath(it, SHADE_RING) } }
}

/** How many rings a [paintedShade] is laid of, and what each adds to it. */
private const val SHADE_RINGS = 14
private val SHADE_RING = Color.Black.copy(alpha = 0.0105f)

/** Takes the taps meant for nothing on a surface laid over others, so they never reach what lies behind it. */
internal fun Modifier.solid(): Modifier = pointerInput(Unit) { detectTapGestures { } }

/** A small window over everything in its box while [open], [content] in it as high as it is. */
@Composable
internal fun FloatWindow(open: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    val beside = Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
    AnimatedVisibility(open, enter = fadeIn(Motion.medium()), exit = fadeOut(Motion.medium(out = true))) {
        Box(beside.background(Color.Black.copy(alpha = SCRIM)))
    }
    AnimatedVisibility(
        open,
        enter = fadeIn(Motion.small()) + scaleIn(Motion.medium(), GROWS_FROM),
        exit = fadeOut(Motion.medium(out = true)) + scaleOut(Motion.medium(out = true), 0.97f),
    ) {
        BackHandler(enabled = open, onBack = onClose)
        // Its menus open over it, not over what is behind it.
        val view = LocalView.current
        val menus = remember(view) { GlassMenus(view) }
        BoxWithConstraints(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.Center) {
            val margin = if (maxWidth >= SHEET_FROM) 24.dp else 12.dp
            // The layer its menus open in lies over all of this and lets a touch by only to what lies here
            // with it, so a tap beside the window is taken here as well.
            Box(beside.clearAndSetSemantics { })
            Box(
                Modifier.padding(horizontal = margin).widthIn(max = WINDOW_W).fillMaxWidth()
                    .heightIn(max = minOf(maxHeight - margin * 2, WINDOW_H))
                    .windowSheet().solid()
                    .animateContentSize(Motion.medium())
                    .padding(horizontal = 16.dp),
            ) { CompositionLocalProvider(LocalOnDesk provides true, LocalGlassMenus provides menus, LocalGlassBackdrop provides null, LocalOnGlass provides false, LocalMenuMark provides null, content = content) }
            GlassMenuLayer(menus)
        }
    }
}

/** The ✕ before a window's title. */
@Composable
internal fun WindowClose(onClose: () -> Unit) = HeaderButton(XnotesIcons.close, stringResource(R.string.lbl_close), onClick = onClose)

/** How high a list with nothing in it to show leaves a window. */
internal val BARE_HEIGHT = 340.dp

/**
 * A task's window: a large sheet over the screen, or, wherever the sheet would not fit, the screen itself, its
 * system bars hidden when the app hides them. [content] is handed what closes it.
 * Without [closeBeside] a tap beside the sheet does nothing, so what was made in it is not lost to a stray touch.
 * [inParts], it opens once its content says all of it is laid out ([LocalWindowParts]).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalTransitionApi::class)
@Composable
internal fun TaskWindow(onDismiss: () -> Unit, closeEnabled: Boolean = true, closeBeside: Boolean = true, inParts: Boolean = false, content: @Composable (close: () -> Unit) -> Unit) {
    val parts = remember { WindowParts(!inParts) }
    val up = remember { MutableTransitionState(false).apply { targetState = parts.laid } }
    var leaving by remember { mutableStateOf(false) }
    val may by rememberUpdatedState(closeEnabled)
    val leave = { if (may) { leaving = true; up.targetState = false } }
    val gone by rememberUpdatedState(onDismiss)
    LaunchedEffect(Unit) {
        withTimeoutOrNull(PARTS_WAIT_MS) { snapshotFlow { parts.laid }.first { it } }
        if (!leaving) up.targetState = true
    }
    LaunchedEffect(leaving, up.isIdle, up.currentState) { if (leaving && up.isIdle && !up.currentState) gone() }
    val landed = remember { { up.isIdle && up.currentState } }
    val t = rememberTransition(up, label = "task")
    val seen by t.animateFloat({ if (targetState) Motion.small() else Motion.medium(out = true) }, label = "seen") { if (it) 1f else 0f }
    val grown by t.animateFloat({ Motion.medium(out = !targetState) }, label = "grown") { if (it) 1f else 0f }
    Dialog(onDismissRequest = leave, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        MatchActivityWindow()
        OwnMotion()
        CompositionLocalProvider(LocalWindowLanded provides landed, LocalWindowParts provides parts) { MenuHost(Modifier.fillMaxSize()) { BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (maxWidth < SHEET_FROM) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = seen.coerceAtLeast(UNSEEN); translationY = (1f - grown) * 24.dp.toPx() }) { content(leave) }
                return@BoxWithConstraints
            }
            // While something is being typed a tap beside the sheet only ends that.
            val typing by rememberUpdatedState(WindowInsets.isImeVisible)
            val focus = LocalFocusManager.current
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = seen }.background(Color.Black.copy(alpha = SCRIM))
                    .clickable(remember { MutableInteractionSource() }, indication = null) { if (typing) focus.clearFocus() else if (closeBeside) leave() },
            )
            Box(
                Modifier.windowInsetsPadding(WindowInsets.systemBars).padding(24.dp)
                    .size(if (maxWidth > maxHeight) SHEET_WIDE else SHEET_W, SHEET_H)
                    .graphicsLayer {
                        alpha = seen.coerceAtLeast(UNSEEN)
                        val s = GROWS_FROM + (1f - GROWS_FROM) * grown
                        scaleX = s
                        scaleY = s
                    }
                    .windowSheet().solid(),
            ) { content(leave) }
        } } }
    }
}

/** The dialog's window neither dims what is behind it nor moves by itself: [TaskWindow] does both. */
@Composable
private fun OwnMotion() {
    val view = LocalView.current
    DisposableEffect(view) {
        (view.parent as? DialogWindowProvider)?.window?.apply {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setWindowAnimations(0)
        }
        onDispose { }
    }
}
