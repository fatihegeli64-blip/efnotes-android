package com.xnotes.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.xnotes.settings.ToolbarPosition
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.toComposeColor

/**
 * Efnotes: the floating bar folding away. The bar itself draws in to its small arrow, its tools going first and
 * the arrow coming last, and opens out of the arrow by the same way. A bar that cannot, docked or of glass, only
 * fades, and the arrow comes once it has. [own] is whether this one can.
 */
@Stable
internal class BarFold(val folded: Boolean, val own: Boolean, private val drawn: State<Float>, private val tools: State<Float>, private val arrow: State<Float>) {
    /** On its way: the bar's sheet is drawn by the fold, not by the bar or the arrow. */
    val moving: Boolean by derivedStateOf { own && drawn.value > 0f && drawn.value < 1f }

    /** The bar is wholly in its arrow. */
    val away: Boolean by derivedStateOf { own && drawn.value >= 1f }

    /** The arrow shows, or still does. */
    val arrowUp: Boolean by derivedStateOf { arrow.value > 0f }

    fun arrowAlpha(): Float = arrow.value
    fun toolsAlpha(): Float = tools.value
    fun amount(): Float = drawn.value
}

@Composable
internal fun rememberBarFold(folded: Boolean, own: Boolean): BarFold {
    val drawn = animateFloatAsState(if (folded) 1f else 0f, tween(if (folded) 340 else 360, easing = Motion.curve), label = "barFold")
    val tools = animateFloatAsState(if (folded) 0f else 1f, tween(if (folded) 170 else 200, if (folded) 0 else 60, LinearEasing), label = "barTools")
    val arrow = animateFloatAsState(if (folded) 1f else 0f, tween(if (folded) 150 else 90, if (folded) 140 else 0, LinearEasing), label = "barArrow")
    return remember(folded, own) { BarFold(folded, own, drawn, tools, arrow) }
}

/** Whether the arrow's pill leaves its own sheet out, the fold drawing it. */
internal val LocalPillBare = compositionLocalOf { false }

/** The arrow's pill along a bar on an edge, and how much further in than the bar it sits. */
private val PILL_LONG = 68.dp
private val PILL_SHORT = 36.dp
private val PILL_IN = 2.dp

/** Where a bar of [size] on [position] ends up once [k] of it has folded: its middle, at its edge; [lift] raises it over what lies along the bottom. */
internal fun foldedRect(size: Size, position: ToolbarPosition, k: Float, long: Float, short: Float, inset: Float, lift: Float): Rect {
    val w = if (position.vertical) short else long
    val h = if (position.vertical) long else short
    val x = when (position) {
        ToolbarPosition.LEFT -> inset
        ToolbarPosition.RIGHT -> size.width - inset - w
        else -> (size.width - w) / 2f
    }
    val y = when (position) {
        ToolbarPosition.TOP -> inset
        ToolbarPosition.BOTTOM -> size.height - inset - h - lift
        else -> (size.height - h) / 2f
    }
    fun mix(a: Float, b: Float) = a + (b - a) * k
    return Rect(mix(0f, x), mix(0f, y), mix(size.width, x + w), mix(size.height, y + h))
}

/** The bar's outline as far as [fold] has drawn it in. */
private class FoldShape(private val fold: BarFold, private val position: ToolbarPosition, private val lift: Dp, private val shape: CornerBasedShape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val r = foldedRect(size, position, fold.amount(), PILL_LONG.toPx(), PILL_SHORT.toPx(), PILL_IN.toPx(), lift.toPx())
        when (val o = shape.createOutline(r.size, layoutDirection, density)) {
            is Outline.Rounded -> Outline.Rounded(o.roundRect.translate(Offset(r.left, r.top)))
            else -> Outline.Rectangle(r)
        }
    }
}

/** The [bar] in its [fold]: still, only itself; on its way, a sheet of its own drawing in, the bar's tools fading in it. */
@Composable
internal fun FoldingBar(fold: BarFold, position: ToolbarPosition, lift: Dp, bar: @Composable () -> Unit) {
    val palette = LocalPalette.current
    val large = MaterialTheme.shapes.large
    val moving = fold.moving
    Box {
        if (moving) {
            val line = palette.border.toComposeColor()
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer {
                        // Read here, so each step of the fold gives the sheet its outline anew.
                        fold.amount()
                        shape = FoldShape(fold, position, lift, large)
                        shadowElevation = 6.dp.toPx()
                    }
                    .drawWithContent {
                        val o = FoldShape(fold, position, lift, large).createOutline(size, layoutDirection, this)
                        drawOutline(o, palette.panel.toComposeColor())
                        drawOutline(o, line, style = Stroke(1.dp.toPx()))
                    },
            )
        }
        Box(
            if (!moving) Modifier else Modifier.graphicsLayer {
                fold.amount()
                shape = FoldShape(fold, position, lift, large)
                clip = true
                alpha = fold.toolsAlpha()
            },
        ) { bar() }
    }
}
