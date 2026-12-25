package com.xnotes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.delay

/**
 * Efnotes' opening animation, as the notebook's web app plays it: the logo grows in, the gradient
 * feather is drawn on from its tip to its quill, then the EF letters rise into place, all of it within
 * [MIN_MS]. It holds until [ready], then fades out and calls [onDone].
 */
@Composable
internal fun EfnotesSplash(ready: Boolean, onDone: () -> Unit) {
    val palette = LocalPalette.current
    val ink = palette.text.toComposeColor()
    val time = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { time.animateTo(DRAWN, tween(MIN_MS, easing = LinearEasing)) }
    val held = time.value >= DRAWN
    LaunchedEffect(held && ready) {
        if (held && ready) { leaving = true; delay(LEAVE_MS + 20L); onDone() }
    }
    val fade by animateFloatAsState(if (leaving) 0f else 1f, tween(LEAVE_MS), label = "splashFade")
    val leaveScale by animateFloatAsState(if (leaving) 1.06f else 1f, tween(LEAVE_MS), label = "splashScale")
    val letters = remember { PathParser().parsePathString(LETTERS).toPath().apply { fillType = PathFillType.EvenOdd } }
    val feather = remember { PathParser().parsePathString(FEATHER).toPath().apply { fillType = PathFillType.EvenOdd } }
    val featherBrush = remember { Brush.linearGradient(*FEATHER_STOPS, start = GRAD_START, end = GRAD_END) }

    fun phase(t: Float, start: Float, dur: Float) = ((t - start) / dur).coerceIn(0f, 1f)
    val t = time.value
    val grow = 0.9f + 0.1f * GROW.transform(phase(t, 0f, 1300f))
    val draw = FastOutSlowInEasing.transform(phase(t, 120f, 850f))
    val rise = GROW.transform(phase(t, 550f, 550f))

    Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade }.background(if (palette.isDark) palette.bg.toComposeColor() else Color(0xFFECEEF5))) {
        Canvas(Modifier.size(128.dp).align(Alignment.Center).graphicsLayer { scaleX = grow * leaveScale; scaleY = grow * leaveScale }) {
            val f = size.width / 780f
            withTransform({ scale(f, f, pivot = Offset.Zero); translate(-40f, -40f) }) {
                // The letters: fade in while rising 18 css px (110 logo units at the web's 128 px).
                translate(0f, 110f * (1f - rise)) { drawPath(letters, ink, alpha = rise) }
                // The feather, revealed by a soft edge sweeping along its gradient.
                if (draw > 0f) drawIntoCanvas { c ->
                    c.saveLayer(Rect(0f, 0f, 837f, 837f), Paint())
                    drawPath(feather, featherBrush)
                    val a = -0.2f + 1.2f * draw
                    val b = 1.2f * draw
                    drawRect(
                        Brush.linearGradient(listOf(Color.White, Color.Transparent), start = along(a), end = along(b)),
                        topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(837f, 837f),
                        blendMode = BlendMode.DstIn,
                    )
                    c.restore()
                }
            }
        }
    }
}

/** Efnotes: the logo as it stands, [height] tall: the letters in the text's colour and the gradient feather. */
@Composable
internal fun EfnotesLogo(height: Dp, modifier: Modifier = Modifier) {
    val ink = LocalPalette.current.text.toComposeColor()
    val letters = remember { PathParser().parsePathString(LETTERS).toPath().apply { fillType = PathFillType.EvenOdd } }
    val feather = remember { PathParser().parsePathString(FEATHER).toPath().apply { fillType = PathFillType.EvenOdd } }
    val featherBrush = remember { Brush.linearGradient(*FEATHER_STOPS, start = GRAD_START, end = GRAD_END) }
    Canvas(modifier.size(height * (LOGO.width / LOGO.height), height)) {
        val f = size.height / LOGO.height
        withTransform({ scale(f, f, pivot = Offset.Zero); translate(-LOGO.left, -LOGO.top) }) {
            drawPath(letters, ink)
            drawPath(feather, featherBrush)
        }
    }
}

/** The logo's own bounds, in the units its paths are drawn in. */
private val LOGO = Rect(74.75f, 80.5f, 809f, 743f)

/** The clock its strokes are timed on, and how long that takes to run down. */
private const val DRAWN = 1500f
private const val MIN_MS = 900
private const val LEAVE_MS = 200
private val GROW = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val GRAD_START = Offset(88.5f, 81f)
private val GRAD_END = Offset(644.4f, 725.1f)
private fun along(o: Float) = Offset(GRAD_START.x + (GRAD_END.x - GRAD_START.x) * o, GRAD_START.y + (GRAD_END.y - GRAD_START.y) * o)

private val FEATHER_STOPS: Array<Pair<Float, Color>> = arrayOf(
    0.056f to Color(0xFF6AE4D9),
    0.167f to Color(0xFF6AE4DB),
    0.278f to Color(0xFF5AC4F1),
    0.389f to Color(0xFF469AF5),
    0.500f to Color(0xFF6567E3),
    0.611f to Color(0xFFC85993),
    0.722f to Color(0xFFEB7259),
    0.833f to Color(0xFFEF9F46),
    0.944f to Color(0xFFF1B747),
)

private const val LETTERS = "M484.00 590.50 483.25 591.75 480.00 616.75 473.50 649.75 463.00 697.00 463.25 698.75 465.00 699.75 587.00 699.50 587.50 698.25 578.75 685.00 573.00 678.25 570.25 673.50 564.00 667.25 560.75 661.50 548.75 649.00 544.75 642.75 540.75 638.25 536.00 635.00 532.25 631.25 530.00 627.00 526.50 624.50 522.00 619.50 518.50 618.00 511.25 610.00 504.25 604.75 500.50 603.00 497.50 599.75 491.00 595.25 487.75 592.00 485.25 590.50ZM807.75 182.00 612.75 181.75 558.25 182.00 549.25 182.75 534.50 186.25 522.75 191.75 518.25 194.50 512.50 199.00 503.75 207.50 496.50 217.25 492.25 225.00 488.25 234.75 485.00 246.00 483.75 253.50 482.75 266.25 482.25 402.00 483.50 405.00 490.50 415.25 508.50 445.50 522.00 469.25 542.00 508.25 554.50 536.25 569.25 572.50 582.00 607.00 584.75 616.00 591.00 632.00 598.50 654.75 599.75 656.25 600.75 655.25 600.50 632.25 596.25 510.00 596.00 484.00 598.00 482.50 754.00 482.50 760.75 480.75 765.25 477.50 767.25 475.00 768.75 471.50 772.75 451.75 776.75 437.50 781.75 414.00 786.75 394.00 788.00 386.25 786.25 384.50 594.75 384.50 593.50 384.00 592.25 382.00 590.75 298.75 591.00 280.00 593.25 278.25 777.50 278.00 781.75 276.75 784.50 275.25 787.25 272.75 789.50 268.25 808.50 188.25 809.00 183.00ZM293.50 182.75 294.50 184.75 310.75 198.75 341.50 228.00 367.00 254.25 384.00 273.00 385.75 273.75 441.50 273.50 445.75 272.50 449.75 270.25 453.50 265.25 461.75 235.25 467.50 219.25 476.50 200.00 486.00 184.25 486.00 182.50 484.75 181.75 294.50 181.75ZM101.25 183.50 95.25 188.50 90.00 194.00 85.75 200.00 81.25 208.25 78.00 217.50 76.25 224.50 74.75 239.25 74.75 643.00 75.75 653.00 77.50 660.75 82.50 673.25 87.00 679.50 93.00 685.75 101.25 691.75 106.75 694.50 113.75 697.00 119.75 698.50 127.75 699.50 399.00 699.75 419.75 699.50 425.75 698.00 429.00 696.25 433.25 692.25 435.50 687.75 439.25 669.75 444.25 651.25 446.50 639.75 454.25 607.75 456.00 598.50 455.75 596.50 454.75 595.50 448.50 595.00 195.25 595.25 186.50 595.00 184.50 593.50 184.00 590.00 184.00 504.00 185.50 502.00 330.75 501.50 331.25 501.00 331.00 500.25 329.00 498.75 327.50 496.25 324.50 494.25 322.75 490.50 319.75 489.00 318.50 486.00 316.50 484.75 319.75 480.75 323.25 481.00 327.50 482.75 330.00 485.75 333.00 484.75 335.25 485.00 340.25 487.25 347.00 487.50 354.50 490.00 360.00 491.00 363.25 492.75 369.25 493.50 373.75 495.00 381.50 495.50 383.00 493.75 383.25 492.50 382.50 491.50 376.00 487.75 372.00 487.00 367.00 484.50 356.25 481.00 352.75 478.75 346.50 476.50 343.75 474.25 340.00 473.50 317.50 463.00 312.00 461.50 306.25 457.00 300.75 454.75 297.75 452.50 292.00 450.00 282.75 443.75 276.75 441.00 269.50 435.25 261.50 430.00 258.50 427.00 254.75 424.75 239.75 410.75 238.00 410.00 235.50 407.25 186.75 407.25 184.50 406.00 184.00 404.75 183.75 353.50 184.00 334.00 184.75 332.75 188.00 331.50 192.75 332.25 195.00 334.50 199.25 336.25 202.00 338.50 204.00 339.00 207.75 341.25 213.75 343.25 217.75 345.50 221.50 346.00 225.00 348.50 231.25 350.00 236.50 352.50 239.25 353.00 243.25 351.00 250.25 356.00 252.00 356.00 252.50 355.50 252.50 353.50 248.00 349.75 244.50 348.50 232.00 341.00 228.25 339.50 215.50 330.25 212.00 328.75 203.25 321.50 198.00 318.50 183.50 304.75 181.25 303.75 174.75 297.25 173.50 294.75 171.00 292.50 168.50 288.75 165.75 286.50 162.50 281.75 161.50 279.25 159.00 276.50 157.00 272.75 152.50 267.00 151.25 263.50 149.25 261.50 144.75 252.25 141.50 248.75 140.25 246.75 139.50 243.75 136.75 240.25 135.50 236.50 133.25 232.75 130.75 226.25 127.50 220.00 126.50 215.00 120.75 203.50 119.75 199.00 114.25 186.00 114.00 182.75 112.75 179.25 111.75 178.25 110.50 178.25Z"

private const val FEATHER = "M88.25 80.50 87.25 81.50 87.00 84.25 89.00 92.50 90.75 97.25 96.50 119.50 104.25 144.75 109.50 164.25 112.50 173.00 113.25 177.00 124.25 207.50 133.25 228.25 142.75 246.75 153.25 264.50 164.75 281.50 176.25 295.75 187.75 307.25 199.25 317.00 209.75 325.00 230.50 338.50 250.75 350.00 269.50 359.50 275.75 363.50 275.50 364.00 272.50 364.00 260.25 361.50 241.50 356.25 214.00 345.50 202.25 340.25 191.00 334.25 188.25 333.25 186.50 333.50 186.00 334.25 186.25 336.75 197.75 356.50 212.50 377.50 223.75 392.00 238.25 408.00 240.25 409.25 256.25 423.75 274.25 437.25 288.25 446.00 310.00 458.00 328.00 466.50 385.50 490.25 409.25 501.25 410.00 502.00 409.50 502.75 406.75 502.75 396.00 501.00 355.50 492.50 330.50 486.00 323.00 483.50 320.25 483.50 319.25 484.50 319.25 486.50 320.00 487.75 335.00 501.50 338.00 502.75 344.25 508.50 362.25 521.75 384.50 535.25 408.75 547.50 425.50 554.25 441.75 562.00 459.75 571.50 499.25 598.75 520.00 615.75 544.50 640.00 563.50 662.25 584.25 689.50 589.50 697.25 590.75 700.00 599.50 711.25 602.25 716.00 608.00 723.50 617.25 737.50 621.00 742.25 622.25 743.00 624.25 743.00 625.25 742.00 625.50 740.00 620.25 721.50 613.75 703.25 612.75 699.00 601.50 669.50 599.25 662.00 592.50 647.50 589.75 639.50 575.75 608.00 571.25 596.50 555.50 561.50 536.75 523.75 507.75 471.00 490.75 442.00 481.25 427.25 478.25 423.50 468.00 407.50 465.75 405.00 457.25 391.00 441.75 368.50 434.25 359.00 410.50 326.25 389.25 299.25 372.50 279.00 352.25 256.25 311.75 214.50 280.50 186.00 264.50 172.75 236.00 151.00 202.50 128.50 184.50 118.00 162.75 106.75 143.00 97.75 121.00 89.25 92.00 80.50Z"
