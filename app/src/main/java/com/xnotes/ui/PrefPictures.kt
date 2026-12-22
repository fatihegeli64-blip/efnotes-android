package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.core.tools.ToolbarItem
import com.xnotes.settings.ToolbarLook
import com.xnotes.settings.ToolbarPosition
import com.xnotes.settings.ToolbarSize
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: the small pictures the settings explain their choices with. Each is drawn from the setting it
 * stands for, so a page shows what a choice does before it is made.
 */

/** The paper of a previewed page. */
internal val PREVIEW_PAPER = Color(0xFFFFFDF8)

/** The lines of a picture that is not chosen. */
@Composable
internal fun pictureInk(on: Boolean = false): Color = LocalPalette.current.let { if (on) it.accent else it.textDim }.toComposeColor().copy(alpha = if (on) 1f else 0.7f)

/** The line icon of a toolbar's tool; the pens, which are pictures of their own, have none. */
internal val ToolbarItem.glyph: ImageVector?
    get() = when (this) {
        ToolbarItem.PAN -> XnotesIcons.pan
        ToolbarItem.SELECT -> XnotesIcons.select
        ToolbarItem.LASSO -> XnotesIcons.lasso
        ToolbarItem.ERASER -> XnotesIcons.eraser
        ToolbarItem.STICKER -> XnotesIcons.sticker
        ToolbarItem.TAPE -> XnotesIcons.tape
        ToolbarItem.SHAPE -> XnotesIcons.shape
        ToolbarItem.RULER -> XnotesIcons.ruler
        ToolbarItem.TEXT -> XnotesIcons.text
        ToolbarItem.TEXT_BOX -> XnotesIcons.textBox
        ToolbarItem.UNDO -> XnotesIcons.undo
        ToolbarItem.REDO -> XnotesIcons.redo
        else -> null
    }

/** The first few [tools] of a bar in a row, after the name of the page that arranges it. */
@Composable
internal fun ToolStrip(tools: List<ToolbarItem>) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        tools.mapNotNull { it.glyph }.take(5).forEach { Icon(it, null, tint = LocalPalette.current.textDim.toComposeColor(), modifier = Modifier.size(18.dp)) }
    }
}

/** A notebook page with the toolbar [look] describes along its edge, holding [colours]. */
@Composable
internal fun ToolbarPreview(look: ToolbarLook, colours: List<Color>) {
    val palette = LocalPalette.current
    val tools = listOf(XnotesIcons.pan, XnotesIcons.lasso, XnotesIcons.eraser, XnotesIcons.sticker, XnotesIcons.textBox, XnotesIcons.shape)
    // A bar without colours has more tools in their place.
    val more = listOf(XnotesIcons.image, XnotesIcons.undo, XnotesIcons.redo, XnotesIcons.search)
    val icon = when (look.size) { ToolbarSize.COMPACT -> 17.dp; ToolbarSize.REGULAR -> 20.dp; ToolbarSize.COMFORTABLE -> 24.dp }
    val gap = when (look.size) { ToolbarSize.COMPACT -> 13.dp; ToolbarSize.REGULAR -> 16.dp; ToolbarSize.COMFORTABLE -> 20.dp }
    val dot = icon + 2.dp
    val deep = icon + 28.dp
    val vertical = look.position.vertical
    BoxWithConstraints(Modifier.fillMaxWidth().height(164.dp).clipToBounds().background(previewWash())) {
        // The page the bar works on, reaching past the edges the bar is not on.
        val paper = Modifier.shadow(6.dp, RoundedCornerShape(5.dp)).background(PREVIEW_PAPER, RoundedCornerShape(5.dp)).ruled(15.dp)
        val pageWidth = minOf(330.dp, maxWidth - 40.dp)
        when (look.position) {
            ToolbarPosition.TOP -> Box(Modifier.align(Alignment.BottomCenter).offset(y = 8.dp).size(pageWidth, 164.dp - deep - 24.dp).then(paper))
            ToolbarPosition.BOTTOM -> Box(Modifier.align(Alignment.TopCenter).offset(y = (-8).dp).size(pageWidth, 164.dp - deep - 24.dp).then(paper))
            else -> Box(Modifier.align(Alignment.BottomCenter).offset(y = 8.dp).size(minOf(pageWidth, 230.dp), 150.dp).then(paper))
        }
        val length = if (vertical) 164.dp - (if (look.floating) 20.dp else 0.dp) else maxWidth - (if (look.floating) 32.dp else 0.dp)
        // As much of the bar as the preview has room for: some tools, then the colours.
        val shown = if (colours.isEmpty()) (tools + more).take(((length - 40.dp) / (icon + gap * 0.85f)).toInt().coerceAtLeast(3))
        else tools.take(if (vertical) 3 else if (length < 420.dp) 4 else 6)
        val left = length - 40.dp - (icon + gap) * shown.size
        val dots = colours.take((left / (dot + gap * 0.7f)).toInt().coerceIn(1, colours.size.coerceAtLeast(1)))
        val shape = if (look.floating) RoundedCornerShape(deep * 0.34f) else RoundedCornerShape(0.dp)
        val bar = Modifier
            .align(
                when (look.position) {
                    ToolbarPosition.TOP -> Alignment.TopCenter
                    ToolbarPosition.BOTTOM -> Alignment.BottomCenter
                    ToolbarPosition.LEFT -> Alignment.CenterStart
                    ToolbarPosition.RIGHT -> Alignment.CenterEnd
                },
            )
            .then(if (look.floating) Modifier.padding(if (vertical) 14.dp else 16.dp) else Modifier)
            .then(if (look.floating) Modifier else if (vertical) Modifier.fillMaxHeight() else Modifier.fillMaxWidth())
            .shadow(6.dp, shape)
            .background(palette.menuBg.toComposeColor(), shape)
        val ink = palette.text.toComposeColor().copy(alpha = 0.85f)
        @Composable
        fun inside() {
            shown.forEach { Icon(it, null, tint = ink, modifier = Modifier.size(icon)) }
            if (dots.isNotEmpty()) Box(Modifier.then(if (vertical) Modifier.size(icon, 1.dp) else Modifier.size(1.dp, icon)).background(palette.border.toComposeColor()))
            dots.forEachIndexed { i, c ->
                Box(Modifier.size(dot).then(if (i == 0) Modifier.border(2.dp, c, CircleShape).padding(4.dp) else Modifier.padding(1.dp)).background(c, CircleShape))
            }
        }
        if (vertical) Column(bar.width(deep).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap * 0.7f, Alignment.CenterVertically)) { inside() }
        else Row(bar.height(deep).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap * 0.85f, Alignment.CenterHorizontally)) { inside() }
    }
}

/** Faint writing lines, one every [step]. */
internal fun Modifier.ruled(step: Dp, color: Color = Color(0xFFE9E3D6)): Modifier = clip(RoundedCornerShape(3.dp)).drawBehind {
    var y = step.toPx()
    while (y < size.height) {
        drawRect(color, Offset(0f, y), Size(size.width, 1.dp.toPx()))
        y += step.toPx()
    }
}

/** A screen with the bar along its [edge], or, [docked], fixed to it from side to side. */
@Composable
internal fun BarEdgePicture(edge: ToolbarPosition, docked: Boolean = false) {
    val palette = LocalPalette.current
    val line = pictureInk().copy(alpha = 0.5f)
    val accent = palette.accent.toComposeColor()
    val fill = panelColors().well
    Canvas(Modifier.size(54.dp, 62.dp)) {
        val s = size.width / 54f
        fun r(x: Float, y: Float, w: Float, h: Float, c: Float) = drawRoundRect(accent, Offset(x * s, y * s), Size(w * s, h * s), CornerRadius(c * s))
        drawRoundRect(fill, Offset(2 * s, 2 * s), Size(50 * s, 58 * s), CornerRadius(8 * s))
        if (docked) {
            val top = Path().apply {
                moveTo(2 * s, 13 * s); lineTo(2 * s, 10 * s); quadraticTo(2 * s, 2 * s, 10 * s, 2 * s)
                lineTo(44 * s, 2 * s); quadraticTo(52 * s, 2 * s, 52 * s, 10 * s); lineTo(52 * s, 13 * s); close()
            }
            drawPath(top, accent)
        } else when (edge) {
            ToolbarPosition.TOP -> r(9f, 8f, 36f, 7f, 3.5f)
            ToolbarPosition.BOTTOM -> r(9f, 47f, 36f, 7f, 3.5f)
            ToolbarPosition.LEFT -> r(8f, 12f, 7f, 38f, 3.5f)
            ToolbarPosition.RIGHT -> r(39f, 12f, 7f, 38f, 3.5f)
        }
        drawRoundRect(line, Offset(2 * s, 2 * s), Size(50 * s, 58 * s), CornerRadius(8 * s), style = Stroke(1.5f * s))
    }
}

/** The app in light, dark or black, or half and half where it follows the system. */
@Composable
internal fun ModePicture(mode: String) {
    val accent = LocalPalette.current.accent.toComposeColor()
    Canvas(Modifier.fillMaxWidth().height(62.dp)) {
        fun page(desk: Color, chrome: Color, dash: Color) {
            val k = 1.dp.toPx()
            drawRoundRect(desk, size = size, cornerRadius = CornerRadius(8 * k))
            val pad = 9 * k
            drawRoundRect(chrome, Offset(pad, pad), Size(size.width - 2 * pad, 9 * k), CornerRadius(4.5f * k))
            for (i in 0..2) drawRoundRect(if (i == 0) accent else dash, Offset(pad + (5 + i * 9) * k, pad + 3 * k), Size(6 * k, 3 * k), CornerRadius(1.5f * k))
            val w = (size.width - 2 * pad) * 0.62f
            drawRoundRect(chrome, Offset((size.width - w) / 2, pad + 17 * k), Size(w, 27 * k), CornerRadius(4 * k))
        }
        fun light() {
            page(Color(0xFFEFE9EE), Color.White, Color(0xFFC9C4CC))
            drawRoundRect(Color(0xFFE0DAE1), size = size, cornerRadius = CornerRadius(8.dp.toPx()), style = Stroke(1.dp.toPx()))
        }
        fun dark() = page(Color(0xFF26222B), Color(0xFF3A3541), Color(0xFF77717F))
        when (mode) {
            "dark" -> dark()
            "oled" -> page(Color.Black, Color(0xFF1D1B20), Color(0xFF5D5863))
            "light" -> light()
            else -> {
                light()
                val lean = size.height * 0.14f
                clipPath(Path().apply { moveTo(size.width / 2 + lean, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(size.width / 2 - lean, size.height); close() }) { dark() }
            }
        }
    }
}

/** A box's corner, [round] or square. */
@Composable
internal fun CornerPicture(round: Dp, ink: Color) {
    Canvas(Modifier.size(24.dp, 16.dp)) {
        val r = minOf(round.toPx(), size.height * 0.9f)
        val x = 1.dp.toPx()
        drawPath(
            Path().apply { moveTo(x, size.height); lineTo(x, x + r); quadraticTo(x, x, x + r, x); lineTo(size.width, x) },
            ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** The stylus with its two side buttons, each led to its number. */
@Composable
internal fun StylusPicture(second: Color) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val edge = pictureInk()
    val body = if (palette.isDark) listOf(Color(0xFF55525C), Color(0xFF45424C), Color(0xFF34313A)) else listOf(Color.White, Color(0xFFF3F0F4), Color(0xFFD9D4DC))
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(599f / 96f)) {
        val k = maxWidth / 599f
        Canvas(Modifier.matchParentSize()) {
            scale(size.width / 599f, size.width / 599f, Offset.Zero) {
                // Down eight from the drawing the shapes were measured on, where the numbers stood higher.
                val y = 6f
                val metal = Brush.verticalGradient(body, 44f - y, 76f - y)
                val line = Stroke(1.6f, join = StrokeJoin.Round)
                val cone = Path().apply { moveTo(92f, 44f - y); lineTo(28f, 58f - y); quadraticTo(20f, 60f - y, 28f, 62f - y); lineTo(92f, 76f - y); close() }
                drawPath(cone, metal); drawPath(cone, edge, style = line)
                drawPath(Path().apply { moveTo(42f, 55f - y); lineTo(24f, 60f - y); lineTo(42f, 65f - y); close() }, if (palette.isDark) Color(0xFF9A96A2) else Color(0xFF4D4951))
                val barrel = Path().apply { moveTo(92f, 44f - y); lineTo(556f, 44f - y); quadraticTo(570f, 44f - y, 570f, 60f - y); quadraticTo(570f, 76f - y, 556f, 76f - y); lineTo(92f, 76f - y); close() }
                drawPath(barrel, metal); drawPath(barrel, edge, style = line)
                drawLine(edge, Offset(536f, 44f - y), Offset(536f, 76f - y), 1.6f)
                drawRoundRect(accent, Offset(136f, 50f - y), Size(84f, 12f), CornerRadius(6f))
                drawRoundRect(second, Offset(232f, 50f - y), Size(84f, 12f), CornerRadius(6f))
                drawPath(Path().apply { moveTo(178f, 50f - y); lineTo(178f, 20f - y); lineTo(146f, 20f - y) }, accent, style = line)
                drawPath(Path().apply { moveTo(274f, 50f - y); lineTo(274f, 20f - y); lineTo(440f, 20f - y) }, second, style = line)
            }
        }
        Box(Modifier.offset(k * 134f - 11.dp, k * 14f - 11.dp)) { NumberDot(1, accent) }
        Box(Modifier.offset(k * 452f - 11.dp, k * 14f - 11.dp)) { NumberDot(2, second) }
    }
}

/** A number on a dot, naming one of the stylus's buttons. */
@Composable
internal fun NumberDot(n: Int, fill: Color) {
    Box(Modifier.size(22.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) {
        Text("$n", color = Color.White, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    }
}

/** [count] fingertips on the glass, each with the ring its tap leaves. */
@Composable
internal fun FingersPicture(count: Int) {
    val accent = LocalPalette.current.accent.toComposeColor()
    val at = when (count) {
        2 -> listOf(39f to 34f, 71f to 26f)
        3 -> listOf(27f to 38f, 55f to 24f, 83f to 32f)
        else -> listOf(17f to 44f, 43f to 26f, 69f to 22f, 94f to 34f)
    }
    Canvas(Modifier.size(110.dp, 62.dp)) {
        val s = size.width / 110f
        for ((x, y) in at) drawCircle(accent.copy(alpha = 0.13f), 15 * s, Offset(x * s, y * s))
        for ((x, y) in at) drawCircle(accent, 8.5f * s, Offset(x * s, y * s))
    }
}

/** A wobbly ring drawn by hand, and the circle it becomes. */
@Composable
internal fun SnapPicture() {
    val dim = pictureInk()
    val accent = LocalPalette.current.accent.toComposeColor()
    Canvas(Modifier.size(116.dp, 40.dp)) {
        val s = size.height / 44f
        val pen = Stroke(2.2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val hand = Path().apply {
            moveTo(12f, 24f); relativeCubicTo(-2f, -12f, 12f, -19f, 22f, -14f); relativeCubicTo(10f, 5f, 10f, 20f, -1f, 24f); relativeCubicTo(-10f, 4f, -19f, -1f, -20f, -8f)
        }
        scale(s, s, Offset.Zero) { drawPath(hand, dim, style = Stroke(2.2f, cap = StrokeCap.Round)) }
        val arrow = Path().apply { moveTo(54 * s, 22 * s); lineTo(68 * s, 22 * s); moveTo(63 * s, 17 * s); lineTo(68 * s, 22 * s); lineTo(63 * s, 27 * s) }
        drawPath(arrow, dim, style = Stroke(1.7f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(accent, 15 * s, Offset(98 * s, 22 * s), style = pen)
    }
}

/** An open book on a screen, [margin] of 64 away from its sides; its pages are [bordered] or not. */
@Composable
internal fun MarginPicture(margin: Float, bordered: Boolean) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val frame = palette.textDim.toComposeColor().copy(alpha = 0.5f)
    Canvas(Modifier.size(144.dp, 112.dp)) {
        val k = 1.dp.toPx()
        drawRoundRect(cardOf(palette.isDark), Offset(k, k), Size(size.width - 2 * k, size.height - 2 * k), CornerRadius(9 * k))
        drawRoundRect(frame, Offset(k, k), Size(size.width - 2 * k, size.height - 2 * k), CornerRadius(9 * k), style = Stroke(2 * k))
        val inset = (4 + margin / 64f * 26) * k
        val w = (size.width - 2 * inset) / 2
        // The page keeps its proportion, so the book grows lower as it grows wider.
        val h = minOf(w * 1.36f, size.height - 18 * k)
        val top = (size.height - h) / 2
        for (i in 0..1) {
            val at = Offset(inset + i * w, top)
            drawRoundRect(Color(0x22000000), at + Offset(0f, 1.5f * k), Size(w, h), CornerRadius(2 * k))
            drawRoundRect(PREVIEW_PAPER, at, Size(w, h), CornerRadius(2 * k))
            if (bordered) drawRoundRect(Color(0xFFCDC6BA), at, Size(w, h), CornerRadius(2 * k), style = Stroke(k))
        }
        drawLine(Color(0x26000000), Offset(size.width / 2, top), Offset(size.width / 2, top + h), k)
        val mid = size.height / 2
        if (inset > 5 * k) for (x in listOf(2 * k to inset, size.width - inset to size.width - 2 * k)) drawLine(accent, Offset(x.first, mid), Offset(x.second, mid), 2 * k)
    }
}

private fun cardOf(dark: Boolean) = if (dark) Color(0x1FFFFFFF) else Color(0x73FFFFFF)

/** A page [width] by [height] millimetres, drawn to the scale all the sizes share; [dashed] when its sides are yours to set. */
@Composable
internal fun PageShape(width: Double, height: Double, on: Boolean, dashed: Boolean = false, tallest: Double = 356.0, box: Dp = 44.dp) {
    val line = pictureInk(on)
    val fill = if (on) softAccent() else panelColors().well.copy(alpha = 0.6f)
    Canvas(Modifier.size(box)) {
        val k = size.height / tallest.toFloat()
        val w = (width.toFloat() * k).coerceAtMost(size.width)
        val h = (height.toFloat() * k).coerceAtMost(size.height)
        val at = Offset((size.width - w) / 2, (size.height - h) / 2)
        val round = CornerRadius(3.dp.toPx())
        drawRoundRect(fill, at, Size(w, h), round)
        val t = 1.6.dp.toPx()
        drawRoundRect(line, at + Offset(t / 2, t / 2), Size(w - t, h - t), round, style = Stroke(t, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null))
    }
}

/** How a note lays its pages out: one, two side by side, or a cover alone and then pairs. */
@Composable
internal fun SpreadPicture(pages: Int, cover: Boolean, on: Boolean) {
    val line = pictureInk(on)
    val paper = if (LocalPalette.current.isDark) panelColors().well else PREVIEW_PAPER
    val accent = LocalPalette.current.accent.toComposeColor()
    Canvas(Modifier.size(62.dp, 50.dp)) {
        val s = size.width / 62f
        fun sheet(x: Float, fill: Color?, dashed: Boolean = false) {
            val at = Offset(x * s, 2 * s)
            if (fill != null) drawRoundRect(fill, at, Size(28 * s, 46 * s), CornerRadius(4 * s))
            drawRoundRect(line, at, Size(28 * s, 46 * s), CornerRadius(4 * s), style = Stroke(1.6f * s, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(3 * s, 3 * s)) else null))
        }
        when {
            cover -> { sheet(2f, null, dashed = true); sheet(32f, accent.copy(alpha = 0.28f)) }
            pages == 2 -> { sheet(2f, paper); sheet(32f, paper) }
            else -> sheet(17f, paper)
        }
    }
}

/** A page with two lines of writing, turned by [degrees]. */
@Composable
internal fun TurnedPage(degrees: Int, on: Boolean) {
    val line = pictureInk(on)
    Canvas(Modifier.size(30.dp)) {
        val s = size.width / 30f
        rotate(degrees.toFloat()) {
            val t = Stroke(1.7f * s, cap = StrokeCap.Round)
            drawRoundRect(line, Offset(7 * s, 3 * s), Size(16 * s, 24 * s), CornerRadius(3 * s), style = t)
            drawLine(line, Offset(11 * s, 9 * s), Offset(19 * s, 9 * s), 1.7f * s, StrokeCap.Round)
            drawLine(line, Offset(11 * s, 13 * s), Offset(16 * s, 13 * s), 1.7f * s, StrokeCap.Round)
        }
    }
}
