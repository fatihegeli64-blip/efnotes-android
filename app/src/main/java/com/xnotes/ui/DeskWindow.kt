package com.xnotes.ui

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.xnotes.R
import com.xnotes.ui.arrives
import com.xnotes.ui.glass.GlassMenuLayer
import com.xnotes.ui.glass.GlassMenus
import com.xnotes.ui.glass.LocalGlassBackdrop
import com.xnotes.ui.glass.LocalGlassMenus
import com.xnotes.ui.glass.LocalMenuMark
import com.xnotes.ui.glass.LocalOnGlass
import com.xnotes.ui.glass.MenuHost
import com.xnotes.ui.glass.keepsake
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.Coming
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Pace
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.rememberComing
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.max
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/*
 * Efnotes: short business is done in a window in the middle of the screen, with the library or the note
 * still there behind it: the settings in one that keeps its size whatever it holds, making a notebook, a planner
 * or stickers in a large one. A tap beside it, its ✕ and Back all close it.
 */

/** The room the settings' window takes on the screen, less where the screen has less. What is in it is laid out as [Opened] does. */
private val WINDOW_W = 572.dp
private val WINDOW_H = 800.dp

/** The room a [TaskWindow]'s sheet takes, wider on a screen lying flat for its two columns, and the width of a screen from which it is a window at all. */
private val SHEET_W = 538.dp
private val SHEET_WIDE = 840.dp
private val SHEET_H = 896.dp
private val SHEET_FROM = 600.dp

/** How far a [TaskWindow] laid out in parts has come. It stays out of sight until [laid], so it is never seen half made. */
internal class WindowParts(laid: Boolean) {
    var laid by mutableStateOf(laid)

    /** Waits for the window to be up, so what is drawn for it never holds it back. */
    suspend fun up() { if (!laid) snapshotFlow { laid }.first { it } }
}

internal val LocalWindowParts = staticCompositionLocalOf { WindowParts(true) }

/** The longest a window waits for its parts, however slow the device. */
private const val PARTS_WAIT_MS = 500L

/** How faint a window is while it waits: too faint to be seen, yet drawn, so its letters and shapes are ready as it comes up. */
private const val UNSEEN = 0.004f

/** How dark the screen behind a window goes. */
private const val SCRIM = 0.26f

/**
 * The soft shade under a picture lying in a window, [height] off it. It is painted with the picture rather
 * than cast by the system's own light, whose shade moves with the place on the screen: scrolled, a picture
 * there kept losing it and getting it back.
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

/** A window's surface on its way: up from a little under its place, and a little smaller than it is. */
@Composable
private fun Modifier.comesUp(c: Coming, shape: Shape = MaterialTheme.shapes.extraLarge, height: Dp = 24.dp): Modifier =
    arrives(c, shape, height, small = 0.9f, under = 46.dp, least = UNSEEN).background(LocalPalette.current.ground.toComposeColor())

/** The dark a window or the library's menu lays over what is behind it, as far as that has come. */
internal fun Modifier.darkens(c: Coming): Modifier = drawBehind { drawRect(Color.Black, alpha = SCRIM * c.along.coerceIn(0f, 1f)) }

/**
 * The settings' window over everything in its box while [open]. It keeps one size, whatever its [content]. Closed,
 * it is out of the way at once, and only a picture of it goes.
 */
@Composable
internal fun FloatWindow(open: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    val coming = rememberComing(open, Pace.WINDOW)
    if (!open && !coming.there) return
    val beside = if (!open) Modifier.fillMaxSize() else Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
    Box(beside.darkens(coming))
    BackHandler(enabled = open, onBack = onClose)
    // Its menus open over it, not over what is behind it.
    val view = LocalView.current
    val menus = remember(view) { GlassMenus(view) }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.Center) {
        val margin = if (maxWidth >= SHEET_FROM) 16.dp else 12.dp
        // The layer its menus open in lies over all of this and lets a touch by only to what lies here
        // with it, so a tap beside the window is taken here as well.
        Box(beside.clearAndSetSemantics { })
        Box(
            Modifier.padding(horizontal = margin).widthIn(max = WINDOW_W).fillMaxWidth()
                .height(minOf(maxHeight - margin * 2, WINDOW_H))
                .comesUp(coming).then(if (open) Modifier.solid() else Modifier).keepsake(!open),
        ) { if (open) CompositionLocalProvider(LocalOnDesk provides true, LocalGlassMenus provides menus, LocalGlassBackdrop provides null, LocalOnGlass provides false, LocalMenuMark provides null, LocalDensity provides openedDensity(), content = content) }
        // Gone with the window's own touches: over a window on its way out it would hold up what lies behind it.
        if (open) GlassMenuLayer(menus)
    }
}

/** The ✕ before a window's title. */
@Composable
internal fun WindowClose(onClose: () -> Unit) = RoundPlate(XnotesIcons.close, stringResource(R.string.lbl_close), onClick = onClose)

/**
 * The bar over a window: what is at its [start], its [title] in the middle of it whatever stands beside, and
 * what is at its [end].
 */
@Composable
internal fun WindowBar(title: String, modifier: Modifier = Modifier, start: @Composable () -> Unit = {}, end: @Composable RowScope.() -> Unit = {}) {
    Box(modifier.fillMaxWidth().height(WINDOW_BAR).padding(horizontal = 16.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { start() }
        ScreenTitle(title, Modifier.align(Alignment.Center).widthIn(max = 300.dp).padding(horizontal = 60.dp))
        Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = end)
    }
}

/** How high a [WindowBar] stands. */
internal val WINDOW_BAR = 72.dp

/**
 * A task's window: a large sheet over the screen, or, wherever the sheet would not fit, the screen itself, its
 * system bars hidden when the app hides them. [content] is handed what closes it.
 * Without [closeBeside] a tap beside the sheet does nothing, so what was made in it is not lost to a stray touch.
 * [inParts], it shows once its content says all of it is laid out ([LocalWindowParts]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TaskWindow(onDismiss: () -> Unit, closeEnabled: Boolean = true, closeBeside: Boolean = true, inParts: Boolean = false, content: @Composable (close: () -> Unit) -> Unit) {
    val parts = remember { WindowParts(!inParts) }
    val may by rememberUpdatedState(closeEnabled)
    val gone by rememberUpdatedState(onDismiss)
    var leaving by remember { mutableStateOf(false) }
    val leave = { if (may) leaving = true }
    LaunchedEffect(Unit) { delay(PARTS_WAIT_MS); parts.laid = true }
    // It starts on its way once all of it is there, so making it never holds the motion up.
    val coming = rememberComing(parts.laid && !leaving, Pace.WINDOW)
    LaunchedEffect(leaving) { if (leaving) { snapshotFlow { coming.there }.first { !it }; gone() } }
    Dialog(onDismissRequest = leave, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        MatchActivityWindow()
        OwnMotion(leaving)
        CompositionLocalProvider(LocalWindowParts provides parts) { MenuHost(Modifier.fillMaxSize()) { BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (maxWidth < SHEET_FROM) {
                Box(Modifier.fillMaxSize().comesUp(coming, RectangleShape, 0.dp)) { Opened { content(leave) } }
                return@BoxWithConstraints
            }
            // While something is being typed a tap beside the sheet only ends that.
            val typing by rememberUpdatedState(WindowInsets.isImeVisible)
            val focus = LocalFocusManager.current
            Box(
                Modifier.fillMaxSize().darkens(coming)
                    .clickable(remember { MutableInteractionSource() }, indication = null) { if (typing) focus.clearFocus() else if (closeBeside) leave() },
            )
            Box(
                Modifier.windowInsetsPadding(WindowInsets.systemBars).padding(24.dp)
                    .size(if (maxWidth > maxHeight) SHEET_WIDE else SHEET_W, SHEET_H)
                    .comesUp(coming).solid(),
            ) { Opened { content(leave) } }
        } } }
    }
}

/** The dialog's window neither dims what is behind it nor moves by itself: [TaskWindow] does both. [leaving], it takes no touch and no key any more. */
@Composable
private fun OwnMotion(leaving: Boolean) {
    val view = LocalView.current
    LaunchedEffect(view, leaving) {
        if (leaving) (view.parent as? DialogWindowProvider)?.window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
    }
    DisposableEffect(view) {
        (view.parent as? DialogWindowProvider)?.window?.apply {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setWindowAnimations(0)
        }
        onDispose { }
    }
}

/** Has a small dialog's own window come and go as the app's other windows do. The system moves it, so it holds nothing up. */
@Composable
internal fun SmallWindowMotion() {
    val view = LocalView.current
    DisposableEffect(view) {
        (view.parent as? DialogWindowProvider)?.window?.setWindowAnimations(R.style.SmallWindowMotion)
        onDispose { }
    }
}
