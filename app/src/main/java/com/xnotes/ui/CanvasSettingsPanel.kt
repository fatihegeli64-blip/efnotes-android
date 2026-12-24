package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.infinite.CanvasBackground
import com.xnotes.core.infinite.Waypoint
import com.xnotes.core.model.PagePattern
import com.xnotes.core.model.PageStyle
import com.xnotes.core.model.Rgba
import com.xnotes.settings.SwatchRole
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt

/*
 * The canvas bar's gear and its panel, built like the note's: its ground and its saved views as pictures
 * that open pages of their own, and under them the zoom, Fit all and the toggles.
 */

private enum class CanvasPage(val depth: Int) { HOME(0), STYLES(1), WAYPOINTS(1) }

@Composable
internal fun CanvasSettingsButton(editor: InfiniteEditor, fullscreen: Boolean, onToggleFullscreen: () -> Unit, tabs: OpenTabs? = null) {
    var open by remember { mutableStateOf(false) }
    SettingsButton(stringResource(R.string.canvas_settings), open, { open = it }, labelled = true) {
        var page by remember { mutableStateOf(CanvasPage.HOME) }
        PanelPages(page, { it.depth }) { p ->
            when (p) {
                CanvasPage.HOME -> CanvasHome(editor, fullscreen, onToggleFullscreen, tabs) { page = it }
                CanvasPage.STYLES -> CanvasStylesPage(editor) { page = CanvasPage.HOME }
                CanvasPage.WAYPOINTS -> WaypointsPage(editor, onJumped = { open = false }) { page = CanvasPage.HOME }
            }
        }
    }
}

@Composable
private fun CanvasHome(editor: InfiniteEditor, fullscreen: Boolean, onToggleFullscreen: () -> Unit, tabs: OpenTabs?, go: (CanvasPage) -> Unit) {
    PanelFrontTitle(stringResource(R.string.canvas_settings), editor.title)
    PanelCard(padding = PaddingValues(12.dp)) {
        val bg = editor.document.background
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            DoorTile(stringResource(R.string.canvas_ground), Modifier.weight(1f), onClick = { go(CanvasPage.STYLES) }) { GroundPicture(bg.pattern, bg, 96.dp, 66.dp) }
            DoorTile(stringResource(R.string.title_waypoints), Modifier.weight(1f), onClick = { go(CanvasPage.WAYPOINTS) }) { ViewsPicture(bg) }
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 12.dp)) {
        PanelLabel(stringResource(R.string.title_zoom), Modifier.padding(bottom = 6.dp))
        ZoomStepper(
            editor.zoomPercent,
            enabled = !editor.zoomLocked,
            onOut = { editor.zoomBy(1.0 / InfiniteEditor.ZOOM_STEP) },
            onIn = { editor.zoomBy(InfiniteEditor.ZOOM_STEP) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FitTile(stringResource(R.string.fit_all), XnotesIcons.fitAll, Modifier.weight(1f), enabled = !editor.zoomLocked, shortcut = Keys.FIT_ALL) { editor.zoomToFit() }
            ZoomLockTile(editor.zoomLocked, Modifier.weight(1f)) { editor.toggleZoomLock() }
        }
    }
    PanelGap()
    ToggleCards(
        buildList {
            add { m -> FullscreenToggle(fullscreen, m, onToggleFullscreen) }
            add { m -> ToggleCard(stringResource(R.string.toolbar_minimap), XnotesIcons.map, editor.minimapVisible, m) { editor.toggleMinimap() } }
            if (tabs != null && tabTileShown(tabs)) add { m -> HideTabsToggle(tabs, m) }
        },
    )
}

/** A piece of the canvas ruled with [p], in [bg]'s own colours; its lines stand out plainly, however faint the canvas has them. */
@Composable
private fun GroundPicture(p: PagePattern, bg: CanvasBackground, width: Dp, height: Dp) {
    val paper = (bg.paperColor ?: LocalPalette.current.paper).toComposeColor()
    val ink = bg.patternColor.copy(a = maxOf(bg.patternColor.a, 150)).toComposeColor()
    val shape = RoundedCornerShape(4.dp)
    Canvas(Modifier.paintedShade(3.dp, shape).clip(shape).size(width, height)) {
        drawRect(paper)
        pattern(p, ink, 9.dp.toPx())
    }
}

/** A canvas with a few things drawn on it, one of them in the frame a saved view goes back to. */
@Composable
private fun ViewsPicture(bg: CanvasBackground) {
    val palette = LocalPalette.current
    val paper = (bg.paperColor ?: palette.paper).toComposeColor()
    val rule = palette.textDim.toComposeColor().copy(alpha = 0.16f)
    val accent = palette.accent.toComposeColor()
    val shape = RoundedCornerShape(5.dp)
    Canvas(Modifier.paintedShade(3.dp, shape).clip(shape).size(96.dp, 66.dp)) {
        val d = 1.dp.toPx()
        fun at(x: Float, y: Float) = Offset(x * d, y * d)
        drawRect(paper)
        pattern(PagePattern.GRID, rule, 11 * d)
        val wave = Path().apply {
            moveTo(10 * d, 17 * d)
            cubicTo(16 * d, 5 * d, 23 * d, 5 * d, 28 * d, 12 * d)
            cubicTo(33 * d, 19 * d, 40 * d, 20 * d, 46 * d, 13 * d)
        }
        drawPath(wave, Color(0xFF2743C6), style = Stroke(2 * d, cap = StrokeCap.Round))
        drawRoundRect(Color(0xFF3F9A5B), at(58f, 12f), Size(24 * d, 15 * d), CornerRadius(3 * d), style = Stroke(1.8f * d))
        drawCircle(Color(0xFFF08A24), 7 * d, at(26f, 47f), style = Stroke(1.8f * d))
        drawRoundRect(accent.copy(alpha = 0.12f), at(49f, 6f), Size(41 * d, 28 * d), CornerRadius(3 * d))
        drawRoundRect(accent, at(49f, 6f), Size(41 * d, 28 * d), CornerRadius(3 * d), style = Stroke(1.6f * d))
    }
}

private fun patternLabel(p: PagePattern) = when (p) {
    PagePattern.NONE -> R.string.canvas_empty
    PagePattern.LINES -> R.string.pattern_lines
    PagePattern.DOTS -> R.string.pattern_dots
    PagePattern.GRID -> R.string.pattern_grid
}

/** [p] over the whole canvas at a period of [step] px. */
private fun DrawScope.pattern(p: PagePattern, ink: Color, step: Float) {
    val w = size.width
    val h = size.height
    val line = 1f.coerceAtLeast(step / 8)
    clipRect {
        when (p) {
            PagePattern.NONE -> Unit
            PagePattern.LINES -> {
                var y = step
                while (y < h) { drawLine(ink, Offset(0f, y), Offset(w, y), line); y += step }
            }
            PagePattern.GRID -> {
                var y = step
                while (y < h) { drawLine(ink, Offset(0f, y), Offset(w, y), line); y += step }
                var x = step
                while (x < w) { drawLine(ink, Offset(x, 0f), Offset(x, h), line); x += step }
            }
            PagePattern.DOTS -> {
                var y = step
                while (y < h) {
                    var x = step
                    while (x < w) { drawCircle(ink, line * 1.1f, Offset(x, y)); x += step }
                    y += step
                }
            }
        }
    }
}

/** The colours the ground's lines are most often given; the first is the one a canvas starts with. */
private val LINE_COLOURS = listOf(CanvasBackground.DEFAULT_PATTERN_COLOR.copy(a = 255), Rgba(0x8F, 0xA3, 0xC8), Rgba(0xE0, 0xA3, 0xB4), Rgba(0x9C, 0xC7, 0xA9), Rgba(0x55, 0x52, 0x5C))

/**
 * The canvas's ground: its pattern, how far apart and how strong its lines are, their colour and the
 * paper's. A canvas has no page level under it, so every control sets a real value; only "Start new
 * canvases like this" reaches further, stamping this ground onto every canvas made from then on.
 */
@Composable
private fun CanvasStylesPage(editor: InfiniteEditor, onBack: () -> Unit) {
    var background by remember { mutableStateOf(editor.document.background) }
    // As on the note's Paper page: shows once the ground differs from the saved default, then stays.
    var showNewCanvasRow by remember { mutableStateOf(editor.document.background != editor.newCanvasBackground) }
    fun apply(next: CanvasBackground) {
        background = next
        editor.setBackground(next)
        if (next != editor.newCanvasBackground) showNewCanvasRow = true
    }
    val patterned = background.pattern != PagePattern.NONE

    // A stock ground hides the switch, so Reset is also how the saved default is forgotten.
    PanelTitle(stringResource(R.string.canvas_ground), onBack, onReset = { apply(CanvasBackground()); editor.saveNewCanvasBackground(null) })
    PanelCard(padding = PaddingValues(12.dp)) {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            for (p in PagePattern.entries) {
                PictureChoice(stringResource(patternLabel(p)), p == background.pattern, Modifier.weight(1f), 66.dp, { apply(background.copy(pattern = p)) }) { GroundPicture(p, background, 54.dp, 42.dp) }
            }
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(vertical = 4.dp)) {
        val spacing = background.clampedSpacing.toFloat()
        SliderLine(stringResource(R.string.caption_spacing), "${spacing.roundToInt()}", spacing, PageStyle.MIN_SPACING.toFloat()..PageStyle.MAX_SPACING.toFloat(), 92.dp, enabled = patterned) {
            apply(background.copy(spacing = it.toDouble()))
        }
        val strength = background.patternColor.a / 255f * 100f
        SliderLine(stringResource(R.string.canvas_strength), percentText(strength.roundToInt()), strength, 5f..100f, 92.dp, enabled = patterned) { pct ->
            apply(background.copy(patternColor = background.patternColor.copy(a = (pct / 100f * 255f).roundToInt().coerceIn(0, 255))))
        }
        // The hue at full strength; how strong it is has a slider of its own.
        LineColours(background.patternColor.copy(a = 255), editor.swatchStore) { apply(background.copy(patternColor = it.copy(a = background.patternColor.a))) }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 10.dp)) {
        PanelLabel(stringResource(R.string.canvas_paper_colour), Modifier.padding(bottom = 6.dp))
        PaperColours(stringResource(R.string.paper_theme), LocalPalette.current.paper, background.paperColor, editor.swatchStore) { apply(background.copy(paperColor = it)) }
    }
    if (showNewCanvasRow && background != CanvasBackground()) {
        PanelGap()
        PanelCard(padding = PaddingValues(0.dp)) {
            SwitchLine(stringResource(R.string.default_for_new_canvases), background == editor.newCanvasBackground) { on ->
                editor.saveNewCanvasBackground(if (on) background else null)
            }
        }
    }
}

/** The colour of the ground's lines: a few at hand and, at the end, any other. */
@Composable
private fun LineColours(value: Rgba, store: SwatchStore, onPick: (Rgba) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val accent = LocalPalette.current.accent.toComposeColor()
    val own = value !in LINE_COLOURS
    @Composable
    fun one(name: String, on: Boolean, onClick: () -> Unit, dot: @Composable BoxScope.() -> Unit) = Box(
        Modifier.size(34.dp).clip(CircleShape).then(if (on) Modifier.border(2.dp, accent, CircleShape) else Modifier)
            .selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name }.padding(4.dp),
        contentAlignment = Alignment.Center, content = dot,
    )
    Row(Modifier.fillMaxWidth().height(50.dp).padding(start = 14.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        PanelText(stringResource(R.string.canvas_line_colour), Modifier.weight(1f), size = 13.5f)
        for (c in LINE_COLOURS) one(Rgba.toHex(c), value == c, { onPick(c) }) { Box(Modifier.fillMaxSize().clip(CircleShape).background(c.toComposeColor())) }
        Box {
            one(stringResource(R.string.colour_choose), own, { picking = true }) { OwnColourDot(value.takeIf { own }?.toComposeColor(), Modifier.fillMaxSize()) }
            if (picking) KeptColourPicker(value, store, SwatchRole.LINES, { picking = false }, onPick)
        }
    }
}

/**
 * Saved views. An infinite canvas has no pages to navigate by, so a named viewport is what stands
 * in for a bookmark: save where you are, jump back to it later.
 */
@Composable
private fun WaypointsPage(editor: InfiniteEditor, onJumped: () -> Unit, onBack: () -> Unit) {
    val palette = LocalPalette.current
    var name by remember { mutableStateOf("") }
    // A save starts a fresh field, since a focused one keeps what it holds.
    var saves by remember { mutableIntStateOf(0) }
    fun save() {
        if (name.isBlank()) return
        editor.saveWaypoint(name)
        name = ""
        saves++
    }

    PanelTitle(stringResource(R.string.title_waypoints), onBack)
    if (editor.waypoints.isEmpty()) {
        Text(stringResource(R.string.no_waypoints), color = palette.textDim.toComposeColor(), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
    } else {
        PanelCard(padding = PaddingValues(vertical = 2.dp)) {
            editor.waypoints.forEachIndexed { i, w ->
                if (i > 0) CardDivider(46.dp)
                WaypointRow(w, onJump = { editor.jumpTo(w); onJumped() }) { editor.removeWaypoint(w) }
            }
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 12.dp)) {
        PanelLabel(stringResource(R.string.caption_save_view), Modifier.padding(bottom = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val shape = MaterialTheme.shapes.small
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(shape)
                    .background(panelColors().well)
                    .border(1.dp, palette.border.toComposeColor(), shape)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                key(saves) {
                    NativeField(value = name, onText = { name = it }, modifier = Modifier.fillMaxWidth(), maxLen = Waypoint.MAX_NAME_LENGTH, textSp = 14f, onDone = ::save)
                }
            }
            PanelChip(stringResource(R.string.save), enabled = name.isNotBlank(), onClick = ::save)
        }
    }
}

@Composable
private fun WaypointRow(w: Waypoint, onJump: () -> Unit, onRemove: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(52.dp).clickable(role = Role.Button, onClick = onJump).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(XnotesIcons.bookmark, null, tint = palette.accent.toComposeColor(), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(12.dp))
        Text(w.name, color = palette.text.toComposeColor(), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(percentText(Math.round(w.zoom * 100).toInt()), color = palette.textDim.toComposeColor(), fontSize = 12.sp)
        val remove = stringResource(R.string.remove)
        Tooltip(remove) {
            Box(Modifier.size(40.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onRemove), contentAlignment = Alignment.Center) {
                Icon(XnotesIcons.close, remove, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(16.dp))
            }
        }
    }
}
