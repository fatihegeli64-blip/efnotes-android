package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.core.model.Arrange
import com.xnotes.core.model.TapeMode
import com.xnotes.core.model.TapePattern
import com.xnotes.core.tools.ToolConversions
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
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

/** Two lines and an eraser on the lower one: it takes the whole line ([area] off), or only what is under it. */
@Composable
internal fun EraserPicture(area: Boolean) {
    val ink = pictureBlue()
    val paper = cardFill()
    Canvas(Modifier.size(104.dp, 56.dp)) {
        val d = 1.dp.toPx()
        val x1 = size.width - 6 * d
        wave(6 * d, x1, 15 * d, 8 * d, ink, 3 * d)
        if (area) {
            wave(6 * d, x1, 42 * d, 8 * d, ink, 3 * d, to = 0.4f)
            wave(6 * d, x1, 42 * d, 8 * d, ink, 3 * d, from = 0.68f)
        } else {
            wave(6 * d, x1, 42 * d, 8 * d, ink.copy(alpha = 0.18f), 3 * d)
        }
        val at = Offset(56 * d, 43 * d)
        drawCircle(paper.copy(alpha = 0.85f), 12 * d, at)
        drawCircle(ERASER_PINK, 11 * d, at, style = Stroke(1.8f * d))
    }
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

/** Lines of writing with tape over them, laid the way [mode] lays it. */
@Composable
internal fun TapePicture(mode: TapeMode, tape: Color, pattern: TapePattern) {
    val writing = LocalPalette.current.textDim.toComposeColor().copy(alpha = 0.42f)
    Canvas(Modifier.size(70.dp, 48.dp)) {
        val d = 1.dp.toPx()
        val words = floatArrayOf(26f, 40f, 18f, 32f, 24f, 38f, 20f, 30f)
        for (row in 0..2) {
            var x = 3 * d
            var k = row * 3
            while (x < size.width - 3 * d) {
                val end = minOf(x + words[k++ % words.size] * d, size.width - 3 * d)
                drawLine(writing, Offset(x, (9 + row * 15) * d), Offset(end, (9 + row * 15) * d), 3 * d, StrokeCap.Round)
                x = end + 8 * d
            }
        }
        val over = patternOver(tape)
        when (mode) {
            TapeMode.STRAIGHT -> clipRect(8 * d, 17 * d, size.width - 8 * d, 31 * d) { drawRect(tape); tapePattern(pattern, over) }
            TapeMode.RECTANGLE -> clipRect(17 * d, 7 * d, 53 * d, 41 * d) { drawRect(tape); tapePattern(pattern, over) }
            TapeMode.FREEHAND -> {
                // The band's outline, so its pattern can be cut to it as well.
                val band = Path()
                val steps = 40
                fun mid(u: Float) = size.height / 2 + 9 * d * cos(u * 7.54f) * (1f - 0.2f * u)
                val x0 = 6 * d
                val x1 = size.width - 6 * d
                for (i in 0..steps) { val u = i / steps.toFloat(); val x = x0 + (x1 - x0) * u; if (i == 0) band.moveTo(x, mid(u) - 7 * d) else band.lineTo(x, mid(u) - 7 * d) }
                for (i in steps downTo 0) { val u = i / steps.toFloat(); band.lineTo(x0 + (x1 - x0) * u, mid(u) + 7 * d) }
                band.close()
                clipPath(band) { drawRect(tape); tapePattern(pattern, over) }
            }
        }
    }
}

/** The tape's patterns as four pieces of it. */
@Composable
internal fun TapePatterns(chosen: TapePattern, tape: Color, name: @Composable (TapePattern) -> String, onPick: (TapePattern) -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in TapePattern.entries) {
            val on = p == chosen
            val says = name(p)
            Box(
                Modifier.weight(1f).height(40.dp).clip(shape)
                    .border(if (on) 2.dp else 1.dp, (if (on) palette.accent else palette.border).toComposeColor(), shape)
                    .selectable(on, role = Role.RadioButton) { onPick(p) }
                    .semantics { contentDescription = says }
                    .padding(4.dp).clip(RoundedCornerShape(5.dp)),
            ) { Canvas(Modifier.fillMaxSize()) { drawRect(tape); clipRect { tapePattern(p, patternOver(tape)) } } }
        }
    }
}

/** How a shape's line and inside can be drawn. */
internal enum class ShapeLook { FILLED, DASHED, NEON }

/** One [look] of a shape, on or off: a little shape drawn that way beside its [label]. */
@Composable
internal fun RowScope.LookToggle(look: ShapeLook, label: String, on: Boolean, line: Color, fill: Color, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    val accent = palette.accent.toComposeColor()
    val shown = if (enabled) 1f else 0.35f
    Row(
        Modifier.weight(1f).height(44.dp).clip(shape).background(if (on) softAccent() else panelColors().well)
            .then(if (on) Modifier.border(1.dp, accent, shape) else Modifier).switches(on, enabled, onChange),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(26.dp, 20.dp)) {
            val d = 1.dp.toPx()
            val at = Offset(3 * d, 3 * d)
            val box = Size(size.width - 6 * d, size.height - 6 * d)
            val round = CornerRadius(3 * d)
            if (look == ShapeLook.FILLED) drawRoundRect(fill.copy(alpha = fill.alpha * shown), at, box, round)
            if (look == ShapeLook.NEON) for (i in 4 downTo 1) drawRoundRect(line.copy(alpha = 0.1f * shown), at, box, round, Stroke((1.8f + i * 1.7f) * d))
            val dash = if (look == ShapeLook.DASHED) PathEffect.dashPathEffect(floatArrayOf(4 * d, 3 * d)) else null
            drawRoundRect(line.copy(alpha = shown), at, box, round, Stroke(1.8f * d, pathEffect = dash))
        }
        Spacer(Modifier.width(6.dp))
        PanelText(
            label, size = 13f, weight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            color = if (on) accent else (if (enabled) palette.text else palette.disabled).toComposeColor(),
        )
    }
}

/** A size slider between a [thin] and a [thick] dot of what it draws, the size it stands at after them. */
@Composable
internal fun DotSlider(
    says: String, value: String, at: Float, range: ClosedFloatingPointRange<Float>, steps: Int,
    thin: Dp, thick: Dp, ink: Color, onFinished: (() -> Unit)? = null, onChange: (Float) -> Unit,
) {
    @Composable
    fun dot(d: Dp) = Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(d).background(ink, CircleShape)) }
    Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        dot(thin)
        Slider(
            at.coerceIn(range.start, range.endInclusive), onChange, Modifier.weight(1f).padding(horizontal = 7.dp).height(34.dp).semantics { contentDescription = says },
            valueRange = range, steps = steps, onValueChangeFinished = onFinished, colors = NoTicks,
        )
        dot(thick)
        PanelText(value, Modifier.width(32.dp), size = 13.5f, color = LocalPalette.current.accent.toComposeColor(), weight = FontWeight.SemiBold, align = TextAlign.End)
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

/** Three sheets one over another, the accent one standing where [how] puts it. */
@Composable
internal fun LayerPicture(how: Arrange) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val sheet = if (palette.isDark) Color(0xFF55525C) else Color(0xFFD8D4DE)
    val edge = if (palette.isDark) Color(0xFF7A7684) else Color(0xFFB4AFBD)
    val card = cardFill()
    Canvas(Modifier.size(38.dp, 34.dp)) {
        val d = 1.dp.toPx()
        val place = when (how) { Arrange.FRONT -> 2; Arrange.BACK -> 0; else -> 1 }
        for (i in 0..2) {
            val at = Offset((1 + i * 7.5f) * d, (19 - i * 9) * d)
            val box = Size(20 * d, 14 * d)
            val round = CornerRadius(3 * d)
            drawRoundRect(if (i == place) accent else sheet, at, box, round)
            drawRoundRect(if (i == place) card else edge, at, box, round, Stroke(1.2f * d))
        }
        if (place == 1) {
            val up = how == Arrange.FORWARD
            val x = 34 * d
            val tip = (if (up) 20 else 32) * d
            val back = (if (up) 4 else -4) * d
            drawLine(accent, Offset(x, tip), Offset(x, (if (up) 32 else 20) * d), 1.8f * d, StrokeCap.Round)
            for (side in listOf(-3.5f, 3.5f)) drawLine(accent, Offset(x, tip), Offset(x + side * d, tip + back), 1.8f * d, StrokeCap.Round)
        }
    }
}
