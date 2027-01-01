package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.core.model.TapePattern
import com.xnotes.core.tools.ToolConversions
import com.xnotes.ui.theme.LocalPalette
import kotlin.math.cos
import kotlin.math.roundToInt

/*
 * What the tools' menus show instead of saying: the two ways an eraser takes ink off, the ways tape goes
 * down, its patterns, the looks a shape is drawn in, the order of the layers, and the size sliders between a
 * thin and a thick dot.
 */

/** The rim of an eraser, and the dots of its size slider. */
internal val ERASER_PINK = Color(0xFFD98A93)

/** The blue the menus' pictures are written in. */
@Composable
internal fun pictureBlue(): Color = if (LocalPalette.current.isDark) Color(0xFF8EA2FF) else Color(0xFF2742C4)

/** A wavy line of [n] steps from [x0] to [x1] about [y], drawn from its share [from] to [to]. */
private fun DrawScope.wave(x0: Float, x1: Float, y: Float, tall: Float, ink: Color, width: Float, from: Float = 0f, to: Float = 1f) {
    val path = Path()
    val steps = 48
    for (i in 0..steps) {
        val u = from + (to - from) * i / steps
        val x = x0 + (x1 - x0) * u
        val at = y + tall * cos(u * 7.54f) * (1f - 0.2f * u)
        if (i == 0) path.moveTo(x, at) else path.lineTo(x, at)
    }
    drawPath(path, ink, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** The [pattern] laid over tape of the size of the area drawn in, as the page shows it: paler than the tape. */
private fun DrawScope.tapePattern(pattern: TapePattern, over: Color) {
    val d = 1.dp.toPx()
    when (pattern) {
        TapePattern.SOLID -> Unit
        TapePattern.STRIPES -> {
            var x = -size.height
            while (x < size.width) { drawLine(over, Offset(x, size.height), Offset(x + size.height, 0f), 2.6f * d); x += 8.5f * d }
        }
        TapePattern.DOTS -> {
            var y = 4 * d
            var odd = false
            while (y < size.height) {
                var x = (if (odd) 8 else 4) * d
                while (x < size.width) { drawCircle(over, 1.5f * d, Offset(x, y)); x += 8 * d }
                y += 6 * d
                odd = !odd
            }
        }
        TapePattern.GRID -> {
            var x = 5 * d
            while (x < size.width) { drawLine(over, Offset(x, 0f), Offset(x, size.height), 1.6f * d); x += 7 * d }
            var y = 5 * d
            while (y < size.height) { drawLine(over, Offset(0f, y), Offset(size.width, y), 1.6f * d); y += 7 * d }
        }
    }
}

/** What shows on [tape]: white, or black where white would be lost on it. */
private fun patternOver(tape: Color): Color = if (tape.red * 0.3f + tape.green * 0.59f + tape.blue * 0.11f > 0.85f) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.55f)

/** The tape's patterns as four pieces of it, the chosen one ringed. */
@Composable
internal fun TapePatterns(chosen: TapePattern, tape: Color, name: @Composable (TapePattern) -> String, onPick: (TapePattern) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (p in TapePattern.entries) {
            val on = p == chosen
            val says = name(p)
            Box(
                Modifier.size(74.dp, 48.dp).ringed(on, corner = 14.dp).clip(MaterialTheme.shapes.extraSmall)
                    .selectable(on, role = Role.RadioButton) { onPick(p) }
                    .semantics { contentDescription = says },
            ) { Canvas(Modifier.fillMaxSize()) { drawRect(tape); clipRect { tapePattern(p, patternOver(tape)) } } }
        }
    }
}

/** A size slider under its name [says] and the [value] it stands at, between a [thin] and a [thick] dot of what it draws. */
@Composable
internal fun DotSlider(
    says: String, value: String, at: Float, range: ClosedFloatingPointRange<Float>, steps: Int,
    thin: Dp, thick: Dp, ink: Color, onFinished: (() -> Unit)? = null, onChange: (Float) -> Unit,
) {
    @Composable
    fun dot(d: Dp) = Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(d).background(ink, CircleShape)) }
    Column(Modifier.fillMaxWidth().padding(horizontal = PLATE_IN).padding(top = 11.dp, bottom = 9.dp)) {
        SliderHead(says, value)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            dot(thin)
            Slider(
                at.coerceIn(range.start, range.endInclusive), onChange, Modifier.weight(1f).padding(horizontal = 12.dp).height(SLIDE).semantics { contentDescription = says },
                valueRange = range, steps = steps, onValueChangeFinished = onFinished,
            )
            dot(thick)
        }
    }
}

/** A line width on a [DotSlider]: it lands only on [stops], spread evenly along the track. */
@Composable
internal fun WidthDots(says: String, value: Double, stops: DoubleArray, thin: Dp, thick: Dp, ink: Color, onFinished: (() -> Unit)? = null, onChange: (Double) -> Unit) {
    val at = ToolConversions.nearestStop(stops, value)
    DotSlider(says, "%.1f".format(stops[at]).trimEnd('0').trimEnd('.', ','), at.toFloat(), 0f..stops.lastIndex.toFloat(), (stops.size - 2).coerceAtLeast(0), thin, thick, ink, onFinished) { i ->
        val next = i.roundToInt().coerceIn(0, stops.lastIndex)
        if (next != at) onChange(stops[next])
    }
}
