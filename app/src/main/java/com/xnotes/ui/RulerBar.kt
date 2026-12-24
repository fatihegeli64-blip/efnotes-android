package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.geometry.Pt
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The bar on the ruler, lying along it: turn it a degree at a time (held, on and on), how far it leans, a tap of
 * which lays it level, and what keeps its place and its angle. Dragged by its bare parts it takes the ruler along.
 */
@Composable
fun RulerBar(editor: Editor) {
    if (!editor.rulerVisible || editor.readOnly || editor.rulerPose == null) return
    val palette = LocalPalette.current
    // The ruler moves at the finger's pace: only the placing follows it, and what is written once it changes.
    val lean by remember(editor) { derivedStateOf { editor.rulerPose?.lean ?: 0 } }
    val placeLocked by remember(editor) { derivedStateOf { editor.rulerPose?.lockPosition == true } }
    val angleLocked by remember(editor) { derivedStateOf { editor.rulerPose?.lockAngle == true } }
    Row(
        Modifier
            .layout { bar, limits ->
                val p = bar.measure(Constraints())
                layout(limits.maxWidth, limits.maxHeight) {
                    val at = editor.rulerPose ?: return@layout
                    // A little to the lower edge, clear of the numbers along the upper one.
                    val down = 6.5.dp.toPx()
                    p.place(
                        (at.bar.x - sin(at.angleRad) * down - p.width / 2.0).roundToInt(),
                        (at.bar.y + cos(at.angleRad) * down - p.height / 2.0).roundToInt(),
                    )
                }
            }
            .graphicsLayer { rotationZ = Math.toDegrees(editor.rulerPose?.angleRad ?: 0.0).toFloat() }
            .paintedShade(4.dp, CircleShape).clip(CircleShape).background(cardFill())
            .pointerInput(editor) {
                detectDragGestures { change, by ->
                    change.consume()
                    // Along the bar as it lies, back to the screen.
                    val a = editor.rulerPose?.angleRad ?: 0.0
                    editor.nudgeRuler(Pt(by.x * cos(a) - by.y * sin(a), by.x * sin(a) + by.y * cos(a)))
                }
            }
            .height(42.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TurnButton(XnotesIcons.rotateLeft, stringResource(R.string.turn_ruler_left), !angleLocked) { editor.turnRuler(-1) }
        val level = stringResource(R.string.lay_ruler_level)
        Box(
            Modifier.size(46.dp, 34.dp).clip(CircleShape).clickable(enabled = !angleLocked, onClickLabel = level, role = Role.Button) { editor.turnRuler(0) },
            contentAlignment = Alignment.Center,
        ) { PanelText("$lean°", size = 15f, color = palette.accent.toComposeColor(), weight = FontWeight.SemiBold) }
        TurnButton(XnotesIcons.rotateRight, stringResource(R.string.turn_ruler_right), !angleLocked) { editor.turnRuler(1) }
        Box(Modifier.padding(horizontal = 7.dp).size(1.dp, 20.dp).background(palette.border.toComposeColor()))
        LockPill(stringResource(R.string.ruler_place), placeLocked) { editor.toggleRulerPlaceLock() }
        Spacer(Modifier.width(4.dp))
        LockPill(stringResource(R.string.ruler_angle), angleLocked) { editor.toggleRulerAngleLock() }
    }
}

/** Turns once at a tap, and on for as long as it is held. */
@Composable
private fun TurnButton(icon: ImageVector, says: String, enabled: Boolean, onTurn: () -> Unit) {
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    val turn by rememberUpdatedState(onTurn)
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .semantics { contentDescription = says; role = Role.Button; onClick { if (enabled) turn(); enabled } }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown().consume()
                    turn()
                    val more: Job = scope.launch {
                        delay(HOLD_MS)
                        while (true) {
                            turn()
                            delay(AGAIN_MS)
                        }
                    }
                    try {
                        waitForUpOrCancellation()?.consume()
                    } finally {
                        more.cancel()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = (if (enabled) palette.text else palette.disabled).toComposeColor(), modifier = Modifier.size(17.dp)) }
}

private const val HOLD_MS = 380L
private const val AGAIN_MS = 45L

@Composable
private fun LockPill(label: String, on: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.height(32.dp).clip(CircleShape).background(if (on) softAccent() else Color.Transparent)
            .toggleable(on, role = Role.Switch) { onClick() }.padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (on) XnotesIcons.lock else XnotesIcons.unlock, null, tint = (if (on) palette.accent else palette.textDim).toComposeColor(), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        PanelText(label, size = 13f, color = (if (on) palette.accent else palette.text).toComposeColor(), weight = FontWeight.Medium)
    }
}
