package com.xnotes.ui

import android.content.Context
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.viewinterop.AndroidView
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.ColorMath
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt

// --- The 13×13 swatch matrix --------------------------------------------------------------------
// 13 hues across; 12 hue×shade rows that ramp from a pale tint at the top, through the pure hue,
// down to near-black at the bottom; then a 13th greyscale row (white → black). The deep bottom
// rows are the ones the old 7-row grid lacked (it stopped at value 0.42).

private val SWATCH_HUES: List<Double> = (0 until 13).map { it * 360.0 / 13.0 }

/** (saturation, value) per row, top → bottom. */
private val SWATCH_SHADES: List<Pair<Double, Double>> = listOf(
    0.18 to 1.00, // pale tint
    0.34 to 1.00,
    0.52 to 1.00,
    0.72 to 1.00,
    0.88 to 1.00,
    1.00 to 1.00, // pure hue
    1.00 to 0.86,
    1.00 to 0.72,
    1.00 to 0.58,
    1.00 to 0.44,
    1.00 to 0.30,
    1.00 to 0.18, // near-black
)

private const val CELL = 18 // swatch cell size outside the picker, dp
private const val COLUMNS = 13

/** The matrix's colours row by row: the twelve shades of each hue, then the greys. */
private val SWATCHES: List<List<Rgba>> =
    SWATCH_SHADES.map { (s, v) -> SWATCH_HUES.map { ColorMath.hsvToRgb(it, s, v) } } +
        listOf((0 until COLUMNS).map { val g = ((1.0 - it / 12.0) * 255).roundToInt(); Rgba(g, g, g) })

private val DIALOG_WIDTH = 300.dp

/** How many recent colours the row over the spectrum holds, each a circle this wide. */
private const val RECENTS = 8
private val RECENT_SIZE = 26.dp

/** [recents] filled out with the [toolbar]'s colours it lacks, so a new user's row is not empty. */
internal fun recentsWith(recents: List<Rgba>, toolbar: List<Rgba>): List<Rgba> = (recents + toolbar).distinct()

/** How tall the field of shades stands. */
private val FIELD_HEIGHT = 196.dp

/**
 * The shared colour picker (spec 10 §4): the recent colours, then a saturation/value field over a hue bar,
 * dragged to pick. The footer shows the colour the picker opened with beside the one it holds, with its hex
 * and, once asked for, its red, green and blue.
 *
 * Colours are opaque (the picker never sets alpha; tools that need translucency, e.g. the
 * highlighter, own their own opacity control). [onPick] fires on every *commit* — a recent colour's tap, a
 * spectrum release, or a field edit — never on each drag sample, so it won't flood undo history or
 * re-rasterise a page background mid-drag. [recents] may be empty (the page/pattern picker keeps no
 * recents); the row shows its first [RECENTS]. The popup stays open across picks and closes only via [onDismiss] (a tap outside).
 */
@Composable
internal fun ColorPickerPopup(
    initial: Rgba?,
    recents: List<Rgba>,
    onDismiss: () -> Unit,
    onPick: (Rgba) -> Unit,
) {
    val was = remember { initial?.copy(a = 255) }
    var current by remember { mutableStateOf(was ?: Rgba(255, 255, 255)) }
    // Hue and saturation are kept explicitly, because a colour does not always carry them: black has
    // no defined hue *or* saturation, and any grey has no hue. Re-deriving them from [current] would
    // send the markers home the moment a drag reached the field's bottom edge or its grey side.
    val startHsv = remember { ColorMath.rgbToHsv(current) }
    var hue by remember { mutableStateOf(startHsv[0]) }
    var sat by remember { mutableStateOf(startHsv[1]) }
    var value by remember { mutableStateOf(startHsv[2]) }

    fun applyLive(c: Rgba) {
        current = c
        val hsv = ColorMath.rgbToHsv(c)
        if (hsv[1] > 1e-4 && hsv[2] > 1e-4) hue = hsv[0]
        if (hsv[2] > 1e-4) sat = hsv[1]
        value = hsv[2]
    }
    fun commit(c: Rgba) { applyLive(c); onPick(c) }

    DropdownMenu(expanded = true, onDismissRequest = onDismiss, shape = MaterialTheme.shapes.large, containerColor = menuSheet()) {
        // Sized text keeps material's 24sp line otherwise, which the fixed rows clip.
        CompositionLocalProvider(LocalOnGreySheet provides true, LocalTextStyle provides LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
            Column(Modifier.width(DIALOG_WIDTH).padding(horizontal = 10.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PanelCard(padding = PaddingValues(11.dp)) {
                    val dropper = LocalEyedropper.current
                    if (recents.isNotEmpty() || dropper) {
                        Row(Modifier.fillMaxWidth().height(if (dropper) 32.dp else 20.dp).padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { if (recents.isNotEmpty()) PanelLabel(stringResource(R.string.recent_colours)) }
                            if (dropper) EyedropperButton { Eyedropper.arm { commit(it) } }
                        }
                    }
                    if (recents.isNotEmpty()) {
                        RecentColours(recents, current) { commit(it) }
                        Spacer(Modifier.height(11.dp))
                    }
                    Spectrum(
                        hue, sat, value, current,
                        onShade = { s, v ->
                            sat = s
                            value = v
                            current = ColorMath.hsvToRgb(hue, s, v)
                        },
                        onHue = { h ->
                            hue = h
                            current = ColorMath.hsvToRgb(h, sat, value)
                        },
                        onCommit = { onPick(current) },
                    )
                }
                PanelCard(padding = PaddingValues(10.dp)) { ColorFooter(was, current) { commit(it) } }
            }
        }
    }
}

@Composable
private fun EyedropperButton(onClick: () -> Unit) {
    val label = stringResource(R.string.eyedropper)
    Tooltip(label) {
        Box(
            Modifier
                .size(36.dp, 28.dp)
                .clip(MaterialTheme.shapes.small)
                .background(panelColors().well)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(XnotesIcons.eyedropper, label, tint = LocalPalette.current.textDim.toComposeColor(), modifier = Modifier.size(18.dp))
        }
    }
}

/** The first of the [recents], a circle each. */
@Composable
private fun RecentColours(recents: List<Rgba>, current: Rgba, onPick: (Rgba) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        // A short row keeps its circles on the full row's slots, from the start.
        for (i in 0 until RECENTS) {
            Box(Modifier.size(RECENT_SIZE)) { recents.getOrNull(i)?.let { c -> RecentDot(c, c == current) { onPick(c) } } }
        }
    }
}

/** A recent colour; the one in use shrinks inside a ring. */
@Composable
private fun RecentDot(color: Rgba, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val base = Modifier.size(RECENT_SIZE).clip(CircleShape).saysColour(color.toComposeColor(), selected).clickable(role = Role.Button, onClick = onClick)
    Box(
        if (selected) base.border(2.dp, palette.text.toComposeColor(), CircleShape).padding(5.dp).background(color.toComposeColor(), CircleShape)
        else base.background(color.toComposeColor()).border(1.dp, palette.border.toComposeColor(), CircleShape),
    )
}

/** How far off the matrix a finger may slide before lifting it picks nothing. */
private val SLIDE_OFF = 24.dp

/** The colour of [SWATCHES] at [at] in a matrix [size] large, the nearest one to a point just off it; null further out. */
internal fun swatchAt(at: Offset, size: Size, off: Float): Rgba? {
    if (size.width <= 0f || size.height <= 0f) return null
    if (at.x < -off || at.y < -off || at.x > size.width + off || at.y > size.height + off) return null
    val col = (at.x * COLUMNS / size.width).toInt().coerceIn(0, COLUMNS - 1)
    val row = (at.y * SWATCHES.size / size.height).toInt().coerceIn(0, SWATCHES.size - 1)
    return SWATCHES[row][col]
}

/**
 * The matrix's cells are half a fingertip wide, so the finger need not land right: while it stays down the
 * colour under it stands large above it and follows as it slides, and lifting picks that one, or nothing off the matrix.
 */
@Composable
private fun Modifier.picksSwatches(onPick: (Rgba) -> Unit): Modifier {
    val pick = rememberUpdatedState(onPick)
    var at by remember { mutableStateOf<Offset?>(null) }
    var last by remember { mutableStateOf(Offset.Zero) }
    // Late enough that a quick tap never sees it.
    val shown = animateFloatAsState(if (at != null) 1f else 0f, if (at != null) tween(90, delayMillis = 110) else tween(70), label = "loupe")
    return pointerInput(Unit) {
        val whole = Size(size.width.toFloat(), size.height.toFloat())
        val off = SLIDE_OFF.toPx()
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            last = down.position
            at = last
            try {
                while (true) {
                    val now = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (now.isConsumed) break
                    now.consume()
                    if (!now.pressed) {
                        swatchAt(now.position, whole, off)?.let { pick.value(it) }
                        break
                    }
                    last = now.position
                    at = last
                }
            } finally {
                at = null
            }
        }
    }.drawWithContent {
        drawContent()
        val k = shown.value
        val c = if (k > 0f) swatchAt(last, size, SLIDE_OFF.toPx()) else null
        if (c != null) {
            val r = 19.dp.toPx() * (0.6f + 0.4f * k)
            val on = Offset(last.x.coerceIn(r, size.width - r), last.y - 40.dp.toPx())
            drawCircle(Color.Black.copy(alpha = 0.22f * k), r + 4.dp.toPx(), on)
            drawCircle(Color.White.copy(alpha = k), r + 3.dp.toPx(), on)
            drawCircle(c.toComposeColor().copy(alpha = k), r, on)
        }
    }
}

/** The full hue×shade matrix plus the greyscale row at fixed cell size, for menus outside the picker. */
@Composable
internal fun FullSwatchGrid(onPick: (Rgba) -> Unit) {
    val words = rememberExplorerWords()
    Column(Modifier.picksSwatches(onPick), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SWATCHES.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach { c -> SwatchCell(c, hueName(words, c), Modifier.size(CELL.dp)) { onPick(c) } }
            }
        }
    }
}

@Composable
private fun SwatchCell(color: Rgba, word: String, modifier: Modifier, pick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        modifier
            .clip(RoundedCornerShape(2.dp))
            .background(color.toComposeColor())
            .border(0.5.dp, palette.border.toComposeColor(), RoundedCornerShape(2.dp))
            // The whole matrix takes the touches ([picksSwatches]); this is for a screen reader's.
            .semantics {
                contentDescription = word
                role = Role.Button
                onClick { pick(); true }
            },
    )
}

// --- Spectrum: a saturation/value field over a hue bar ------------------------------------------

private val KNOB = 11.dp // the field knob's radius
private val HUE_KNOB = 12.dp // the hue knob's radius, and how far the bar's ends sit in from its edges

/**
 * The spectrum reports edits live through [onShade] and [onHue] (every touch sample) and once
 * through [onCommit] (on release), so the caller can paint a smooth preview without committing
 * each sample.
 */
@Composable
private fun Spectrum(
    hue: Double,
    sat: Double,
    value: Double,
    current: Rgba,
    onShade: (Double, Double) -> Unit,
    onHue: (Double) -> Unit,
    onCommit: () -> Unit,
) {
    val pure = ColorMath.hsvToRgb(hue, 1.0, 1.0).toComposeColor()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(FIELD_HEIGHT).pickByDrag(onCommit) { at, size ->
                onShade((at.x / size.width).coerceIn(0f, 1f).toDouble(), (1f - at.y / size.height).coerceIn(0f, 1f).toDouble())
            },
        ) {
            // White to the pure hue across, clear to black down.
            val corner = CornerRadius(10.dp.toPx())
            drawRoundRect(Brush.horizontalGradient(listOf(Color.White, pure)), cornerRadius = corner)
            drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), cornerRadius = corner)
            // Held just inside the field at its edges, so the card never cuts into the knob.
            val inset = 3.dp.toPx()
            val at = Offset(
                (sat.toFloat() * size.width).coerceIn(inset, size.width - inset),
                ((1f - value.toFloat()) * size.height).coerceIn(inset, size.height - inset),
            )
            drawKnob(at, KNOB.toPx(), 2.5.dp.toPx(), current.toComposeColor())
        }
        val ends = with(LocalDensity.current) { HUE_KNOB.toPx() }
        Canvas(
            Modifier.fillMaxWidth().height(28.dp).pickByDrag(onCommit) { at, size ->
                onHue(((at.x - ends) / (size.width - 2 * ends)).coerceIn(0f, 1f) * 360.0)
            },
        ) {
            // The rainbow runs between the knob's two end stops, so the knob always sits on its own hue.
            val hues = (0..12).map { ColorMath.hsvToRgb(it * 30.0, 1.0, 1.0).toComposeColor() }
            val thick = 14.dp.toPx()
            drawRoundRect(
                Brush.horizontalGradient(hues, startX = ends, endX = size.width - ends),
                topLeft = Offset(0f, (size.height - thick) / 2),
                size = Size(size.width, thick),
                cornerRadius = CornerRadius(thick / 2),
            )
            val x = ends + (hue / 360.0).toFloat().coerceIn(0f, 1f) * (size.width - 2 * ends)
            drawKnob(Offset(x, size.height / 2), HUE_KNOB.toPx(), 3.dp.toPx(), pure)
        }
    }
}

/** A round knob filled with the colour it stands on: a white rim, and a dark hairline to hold it on pale colours. */
private fun DrawScope.drawKnob(at: Offset, radius: Float, rim: Float, fill: Color) {
    drawCircle(Color.Black.copy(alpha = 0.5f), radius + 1.dp.toPx(), at)
    drawCircle(Color.White, radius, at)
    drawCircle(fill, radius - rim, at)
}

/** Every touch sample of a press or drag goes to [onMove] with the target's size; [onEnd] fires once at release. */
@Composable
private fun Modifier.pickByDrag(onEnd: () -> Unit, onMove: (Offset, IntSize) -> Unit): Modifier {
    // The gesture coroutine outlives recompositions, so read the latest callbacks via refs.
    val move = rememberUpdatedState(onMove)
    val end = rememberUpdatedState(onEnd)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            move.value(down.position, size)
            down.consume()
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) { change.consume(); break }
                move.value(change.position, size)
                change.consume()
            }
            end.value()
        }
    }
}

// --- Footer: the colour before and now, its hex, and its red, green and blue once asked for -------

@Composable
private fun ColorFooter(was: Rgba?, current: Rgba, onColor: (Rgba) -> Unit) {
    var channels by remember { mutableStateOf(false) }
    val palette = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            WasNow(was, current) { was?.let(onColor) }
            SunkenField(Modifier.weight(1f)) {
                PanelText("#", Modifier.padding(start = 12.dp, end = 3.dp), color = palette.textDim.toComposeColor())
                NativeField(
                    value = Rgba.toHex(current).removePrefix("#").uppercase(),
                    onText = { raw -> if (raw.length == 6) Rgba.fromHex("#$raw")?.let { onColor(it.copy(a = 255)) } },
                    modifier = Modifier.weight(1f),
                    maxLen = 6,
                    hexOnly = true,
                    textSp = 14f,
                )
            }
            val says = stringResource(R.string.rgb_fields)
            SunkenField(Modifier.clickable(role = Role.Button) { channels = !channels }.semantics { contentDescription = says }) {
                PanelText("RGB", Modifier.padding(start = 11.dp, end = 4.dp), size = 12.5f, color = palette.textDim.toComposeColor(), weight = FontWeight.Medium)
                Icon(XnotesIcons.chevronDown, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.padding(end = 8.dp).size(13.dp).graphicsLayer { rotationZ = if (channels) 180f else 0f })
            }
        }
        if (channels) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                ChannelField("R", current.r, Modifier.weight(1f)) { onColor(current.copy(r = it)) }
                ChannelField("G", current.g, Modifier.weight(1f)) { onColor(current.copy(g = it)) }
                ChannelField("B", current.b, Modifier.weight(1f)) { onColor(current.copy(b = it)) }
            }
        }
    }
}

/** The colour the picker opened with beside the one it holds now; a tap on the first goes back to it. */
@Composable
private fun WasNow(was: Rgba?, current: Rgba, onRevert: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    Row(Modifier.size(78.dp, 40.dp).clip(shape).border(1.dp, LocalPalette.current.border.toComposeColor(), shape)) {
        if (was != null) {
            Tooltip(stringResource(R.string.previous_colour), Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.fillMaxSize().background(was.toComposeColor()).clickable(role = Role.Button, onClick = onRevert))
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().background(current.toComposeColor()))
    }
}

@Composable
private fun ChannelField(label: String, value: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    SunkenField(modifier) {
        PanelText(label, Modifier.padding(start = 12.dp, end = 4.dp), size = 12.5f, color = LocalPalette.current.textDim.toComposeColor(), weight = FontWeight.Medium)
        NativeField(
            value = value.toString(),
            onText = { raw -> raw.toIntOrNull()?.let { onChange(it.coerceIn(0, 255)) } },
            modifier = Modifier.weight(1f),
            numeric = true,
            maxLen = 3,
            textSp = 14f,
        )
    }
}

/** A field sunk into the card, its parts side by side. */
@Composable
private fun SunkenField(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = MaterialTheme.shapes.small
    Row(
        modifier.height(40.dp).clip(shape).background(panelColors().well).border(1.dp, LocalPalette.current.border.toComposeColor(), shape),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

/**
 * A platform [EditText] (not a Compose `BasicTextField`) for the footer fields. Compose text fields
 * inside a popup window fight the soft keyboard — the keyboard can flash shut and the menu is left
 * shoved out of place. A native view owns a stable input connection and, via [onKeyPreIme], lets us
 * blur it (clearing the caret) when the keyboard is dismissed by the back gesture, which Compose has
 * no clean hook for. [value] drives the field when it isn't focused; edits flow out through [onText].
 */
@Composable
internal fun NativeField(
    value: String,
    onText: (String) -> Unit,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
    decimal: Boolean = false,
    maxLen: Int = 6,
    hexOnly: Boolean = false,
    endAlign: Boolean = false,
    centered: Boolean = false,
    autoFocus: Boolean = false,
    textSp: Float = 13f,
    onDone: (() -> Unit)? = null,
    onBlur: (() -> Unit)? = null,
) {
    val textColor = LocalPalette.current.text.toArgb()
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PickerEditText(ctx).apply {
                background = null
                setPadding(0, 0, 0, 0)
                minHeight = 0
                minimumHeight = 0
                includeFontPadding = false
                isSingleLine = true
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, textSp)
                inputType = when {
                    decimal -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                    numeric -> InputType.TYPE_CLASS_NUMBER
                    else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                }
                imeOptions = EditorInfo.IME_ACTION_DONE
                gravity = when {
                    centered -> Gravity.CENTER
                    endAlign -> Gravity.END or Gravity.CENTER_VERTICAL
                    else -> Gravity.START or Gravity.CENTER_VERTICAL
                }
                val filterList = mutableListOf<InputFilter>(InputFilter.LengthFilter(maxLen))
                if (hexOnly) {
                    filterList.add(InputFilter { src, start, end, _, _, _ ->
                        val kept = StringBuilder()
                        for (i in start until end) {
                            val c = src[i]
                            if (c.isDigit() || c.lowercaseChar() in 'a'..'f') kept.append(c.uppercaseChar())
                        }
                        if (kept.toString() == src.subSequence(start, end).toString()) null else kept.toString()
                    })
                }
                filters = filterList.toTypedArray()
                onImeBack = { clearFocus() }
                if (onBlur != null) setOnFocusChangeListener { _, has -> if (!has) onBlur() }
                setOnEditorActionListener { _, actionId, _ ->
                    if (actionId == EditorInfo.IME_ACTION_DONE) { onDone?.invoke(); clearFocus(); true } else false
                }
                addTextChangedListener(object : TextWatcher {
                    override fun afterTextChanged(s: Editable?) { if (hasFocus()) onText(s?.toString().orEmpty()) }
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                })
                if (autoFocus) post {
                    requestFocus()
                    selectAll()
                    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.showSoftInput(this, 0)
                }
            }
        },
        update = { et ->
            et.setTextColor(textColor)
            // Mirror the live colour only while the user isn't typing, so an edit isn't clobbered.
            if (!et.hasFocus() && et.text?.toString() != value) {
                et.setText(value)
                et.setSelection(et.text.length)
            }
        },
    )
}

/** [EditText] that reports a keyboard-dismissing BACK press so the caller can blur it (the platform
 *  otherwise keeps the field focused — and its caret blinking — after the keyboard slides away). */
private class PickerEditText(context: Context) : EditText(context) {
    var onImeBack: (() -> Unit)? = null

    override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) onImeBack?.invoke()
        return super.onKeyPreIme(keyCode, event)
    }
}

@Composable
internal fun FieldFrame(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(palette.surface.toComposeColor())
            .border(1.dp, palette.border.toComposeColor(), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}
