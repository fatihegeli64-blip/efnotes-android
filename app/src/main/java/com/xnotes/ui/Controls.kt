package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.accentWash
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.fillHi
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: the controls every window, menu and panel uses. None has a line round it: a control is a grey fill, a
 * capsule unless the corners are sharp, the way ahead is filled with the accent, and what is chosen lies on the
 * accent's wash. They change at once; nothing in a window moves but what a finger drags.
 */

/** Words as every window sets them: 17 a row, 15 a caption, 13 what goes under either. */
internal val ROW_TEXT = 17.sp
internal val CAPTION_TEXT = 15.sp
internal val NOTE_TEXT = 13.sp

/** The least height of a row on a plate, and how far in its words start. */
internal val ROW_MIN = 52.dp
internal val ROW_IN = 20.dp

private val SWITCH_W = 62.dp
private val SWITCH_H = 28.dp
private val THUMB_W = 38.dp

/** The switch at the end of a row that [switches]: it shows how the row stands and takes no touch of its own. */
@Composable
internal fun RowSwitch(on: Boolean, enabled: Boolean = true) {
    val palette = LocalPalette.current
    val track = (if (on) palette.accent else palette.fillHi).toComposeColor().let { if (enabled) it else it.copy(alpha = it.alpha * 0.45f) }
    Canvas(Modifier.size(SWITCH_W, SWITCH_H)) {
        drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
        val in2 = 2.dp.toPx()
        val w = THUMB_W.toPx()
        val right = on != (layoutDirection == LayoutDirection.Rtl)
        pillThumb(Offset(if (right) size.width - in2 - w else in2, in2), Size(w, size.height - 2 * in2))
    }
}

/** A white pill lifted a little off what it slides on. */
private fun DrawScope.pillThumb(at: Offset, size: Size) {
    val px = 1.dp.toPx()
    fun ring(out: Float, drop: Float, alpha: Float) = drawRoundRect(
        Color.Black, Offset(at.x - out, at.y - out + drop), Size(size.width + 2 * out, size.height + 2 * out), CornerRadius(size.height / 2 + out), alpha = alpha,
    )
    ring(2.5f * px, 1.5f * px, 0.035f)
    ring(1.5f * px, 1f * px, 0.045f)
    ring(0.5f * px, 0.5f * px, 0.07f)
    drawRoundRect(Color.White, at, size, CornerRadius(size.height / 2))
}

private val SLIDE_THUMB_W = 36.dp
private val SLIDE_THUMB_H = 22.dp
private val SLIDE_TRACK = 6.dp

/** The app's slider: a white pill on a thin track, filled with the accent up to it. It lands on [steps] between the ends when given them. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val palette = LocalPalette.current
    val track = palette.fillHi.toComposeColor()
    val filled = palette.accent.toComposeColor().let { if (enabled) it else it.copy(alpha = 0.4f) }
    androidx.compose.material3.Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        steps = steps,
        valueRange = valueRange,
        thumb = { Canvas(Modifier.size(SLIDE_THUMB_W, SLIDE_THUMB_H)) { pillThumb(Offset.Zero, size) } },
        track = { state ->
            Canvas(Modifier.fillMaxWidth().height(SLIDE_TRACK)) {
                // Laid out between the middles of the thumb's two ends; it is drawn on to the thumb's own ends.
                val out = SLIDE_THUMB_W.toPx() / 2
                val span = valueRange.endInclusive - valueRange.start
                val at = if (span > 0f) ((state.value - valueRange.start) / span).coerceIn(0f, 1f) else 0f
                val r = CornerRadius(size.height / 2)
                drawRoundRect(track, Offset(-out, 0f), Size(size.width + 2 * out, size.height), r)
                val run = out + size.width * at
                val from = if (layoutDirection == LayoutDirection.Rtl) size.width + out - run else -out
                drawRoundRect(filled, Offset(from, 0f), Size(run, size.height), r)
            }
        },
    )
}

/** What a button says it does: a way among others, one of them in the accent, the way ahead, or one that takes something away. */
internal enum class CapsuleKind { QUIET, CHOICE, AHEAD, DANGER, PLATE }

/** The app's button: a capsule with a word on it, [icon] before the word where it has one. [busy] turns the icon into a spinner. */
@Composable
internal fun Capsule(
    label: String,
    modifier: Modifier = Modifier,
    kind: CapsuleKind = CapsuleKind.QUIET,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    height: Dp = 44.dp,
    size: Float = 17f,
    weight: FontWeight = FontWeight.SemiBold,
    pad: Dp = if (height < 40.dp) 16.dp else 20.dp,
    shape: Shape = MaterialTheme.shapes.medium,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val live = enabled || busy
    val ground = when {
        kind == CapsuleKind.PLATE -> palette.plate
        kind == CapsuleKind.AHEAD && live -> palette.accent
        else -> palette.fill
    }.toComposeColor()
    val ink = when {
        !live -> palette.textFaint
        kind == CapsuleKind.AHEAD -> palette.onAccent
        kind == CapsuleKind.CHOICE -> palette.accentInk
        kind == CapsuleKind.DANGER -> palette.danger
        else -> palette.text
    }.toComposeColor()
    Row(
        modifier.height(height).clip(shape).background(ground)
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick).padding(horizontal = pad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = ink, strokeWidth = 2.dp)
        else if (icon != null) Icon(icon, null, tint = ink, modifier = Modifier.size(if (height < 40.dp) 18.dp else 20.dp))
        Text(label, color = ink, fontSize = size.sp, letterSpacing = 0.sp, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A word in the accent that does something, such as Reset or Settings at a title's end. */
@Composable
internal fun AccentWord(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, size: Float = 17f, weight: FontWeight = FontWeight.Medium, color: Color? = null, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        modifier.height(40.dp).clip(MaterialTheme.shapes.medium).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = color ?: (if (enabled) palette.accentInk else palette.textFaint).toComposeColor(),
            fontSize = size.sp, letterSpacing = 0.sp, fontWeight = weight, maxLines = 1,
        )
    }
}

/** What a row is set to, beside the mark of a list that opens over it. */
@Composable
internal fun RowScope.PickedValue(value: String, enabled: Boolean = true, lead: (@Composable () -> Unit)? = null) {
    val palette = LocalPalette.current
    val ink = (if (enabled) palette.textDim else palette.textFaint).toComposeColor()
    lead?.invoke()
    Text(value, color = ink, fontSize = ROW_TEXT, letterSpacing = 0.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
    Icon(XnotesIcons.upDown, null, tint = ink, modifier = Modifier.padding(start = 6.dp).size(16.dp))
}

/** The arrow at the end of a row that opens another page. */
@Composable
internal fun RowArrow() {
    Icon(XnotesIcons.chevronRight, null, tint = LocalPalette.current.textFaint.toComposeColor(), modifier = Modifier.size(18.dp))
}

/** Less and more in one capsule, a hairline between them. */
@Composable
internal fun StepPair(
    less: String, more: String, onLess: () -> Unit, onMore: () -> Unit,
    modifier: Modifier = Modifier, canLess: Boolean = true, canMore: Boolean = true, lessKey: String? = null, moreKey: String? = null,
    lessIcon: ImageVector = XnotesIcons.minus, moreIcon: ImageVector = XnotesIcons.plus,
) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    val line = palette.rule.toComposeColor()
    @Composable
    fun half(icon: ImageVector, name: String, key: String?, can: Boolean, onClick: () -> Unit) = Tooltip(name, shortcut = key) {
        Box(Modifier.width(46.dp).fillMaxHeight().clickable(enabled = can, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, name, tint = (if (can) palette.text else palette.textFaint).toComposeColor(), modifier = Modifier.size(18.dp))
        }
    }
    Row(
        modifier.height(34.dp).clip(shape).background(palette.fill.toComposeColor()).drawBehind {
            val h = 18.dp.toPx()
            drawRect(line, Offset((size.width - 1.dp.toPx()) / 2, (size.height - h) / 2), Size(1.dp.toPx(), h))
        },
    ) {
        half(lessIcon, less, lessKey, canLess, onLess)
        half(moreIcon, more, moreKey, canMore, onMore)
    }
}

/** A round white button that floats: a window's ✕, Back, the library's own. */
@Composable
internal fun RoundPlate(
    icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 44.dp, picture: Dp = 22.dp,
    enabled: Boolean = true, ahead: Boolean = false, shortcut: String? = null, onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val press = remember { MutableInteractionSource() }
    Tooltip(label, shortcut = shortcut) {
        Box(
            modifier.size(size).gives(press).softLift(CircleShape).clip(CircleShape).background((if (ahead) palette.accent else palette.plate).toComposeColor())
                .clickable(press, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = (if (!enabled) palette.textFaint else if (ahead) palette.onAccent else palette.text).toComposeColor(), modifier = Modifier.size(picture))
        }
    }
}

/** The faint shade of a button that lies on a window's ground. */
@Composable
internal fun Modifier.softLift(shape: Shape, height: Dp = 3.dp): Modifier {
    val shade = Color.Black.copy(alpha = if (LocalPalette.current.isDark) 0.5f else 0.28f)
    return shadow(height, shape, clip = false, ambientColor = shade, spotColor = shade)
}

/** The colour of the shade [floats] casts. */
@Composable
internal fun floatShade(): Color = Color.Black.copy(alpha = if (LocalPalette.current.isDark) 1f else 0.55f)

/** The shade of a surface that floats over everything: a menu, a popover, a window. */
@Composable
internal fun Modifier.floats(shape: Shape, height: Dp = 16.dp): Modifier {
    val shade = floatShade()
    return shadow(height, shape, clip = false, ambientColor = shade, spotColor = shade)
}

/** A mark of several choices: filled and ticked, or an empty ring. */
@Composable
internal fun RoundCheck(on: Boolean, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val palette = LocalPalette.current
    val ring = palette.textFaint.toComposeColor()
    Box(
        modifier.size(size).then(
            if (on) Modifier.background(palette.accent.toComposeColor(), CircleShape)
            else Modifier.drawBehind { drawCircle(ring, this.size.minDimension / 2 - 0.8.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx())) },
        ),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(XnotesIcons.check, null, tint = palette.onAccent.toComposeColor(), modifier = Modifier.size(size * 0.62f)) }
}

/** The tick of the one chosen in a list. */
@Composable
internal fun ChosenTick(on: Boolean, size: Dp = 18.dp) {
    if (on) Icon(XnotesIcons.check, null, tint = LocalPalette.current.accentInk.toComposeColor(), modifier = Modifier.size(size)) else Spacer(Modifier.size(size))
}

/** The ground and ink of a tile that is one of a few, by whether it is [on]. */
@Composable
internal fun chosenInk(on: Boolean): Color = LocalPalette.current.let { if (on) it.accentInk else it.text }.toComposeColor()

@Composable
internal fun chosenWash(on: Boolean): Color = if (on) LocalPalette.current.accentWash.toComposeColor() else Color.Transparent
