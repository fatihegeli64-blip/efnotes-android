package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
 * The canvas bar's gear and its panel, built like the note's: its ground and its saved views as cards
 * that open pages of their own, and under them the zoom, Fit all and the switches.
 */

private enum class CanvasPage { HOME, STYLES, WAYPOINTS }

@Composable
internal fun CanvasSettingsButton(editor: InfiniteEditor, fullscreen: Boolean, onToggleFullscreen: () -> Unit, tabs: OpenTabs? = null) {
    var open by remember { mutableStateOf(false) }
    SettingsButton(stringResource(R.string.canvas_settings), open, { open = it }, labelled = true) {
        var page by remember { mutableStateOf(CanvasPage.HOME) }
        PanelPages(page, { if (it == CanvasPage.HOME) 0 else 1 }) { p ->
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
    PanelFrontTitle(editor.title)
    val bg = editor.document.background
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DoorTile(stringResource(R.string.canvas_ground), Modifier.weight(1f), onClick = { go(CanvasPage.STYLES) }) { GroundPicture(bg.pattern, bg, 50.dp, 50.dp) }
        DoorTile(stringResource(R.string.title_waypoints), Modifier.weight(1f), onClick = { go(CanvasPage.WAYPOINTS) }) { ViewsPicture(bg) }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(0.dp)) {
        ZoomLine(
            editor.zoomPercent,
            enabled = !editor.zoomLocked,
            onOut = { editor.zoomBy(1.0 / InfiniteEditor.ZOOM_STEP) },
            onIn = { editor.zoomBy(InfiniteEditor.ZOOM_STEP) },
        )
        CardDivider()
        SwitchLine(stringResource(R.string.zoom_hold), editor.zoomLocked) { editor.toggleZoomLock() }
        CardDivider()
        ActionLine(stringResource(R.string.fit_all), enabled = !editor.zoomLocked, accent = true) { editor.zoomToFit() }
    }
    PanelGap()
    PanelRows(
        buildList {
            add { FullscreenLine(fullscreen, onToggleFullscreen) }
            add { SwitchLine(stringResource(R.string.toolbar_minimap), editor.minimapVisible) { editor.toggleMinimap() } }
            if (tabs != null && tabTileShown(tabs)) add { HideTabsLine(tabs) }
        },
    )
}

private val GROUND_SHAPE = RoundedCornerShape(8.dp)

/** A piece of the canvas ruled with [p], in [bg]'s own colours; its lines stand out plainly, however faint the canvas has them. */
@Composable
private fun GroundPicture(p: PagePattern, bg: CanvasBackground, width: Dp, height: Dp) {
    val paper = (bg.paperColor ?: LocalPalette.current.paper).toComposeColor()
    val ink = bg.patternColor.copy(a = maxOf(bg.patternColor.a, 150)).toComposeColor()
    Canvas(Modifier.paintedShade(2.dp, GROUND_SHAPE).clip(GROUND_SHAPE).size(width, height)) {
        drawRect(paper)
        pattern(p, ink, 9.dp.toPx())
    }
}

/** A canvas with a frame on it, as a saved view goes back to. */
@Composable
private fun ViewsPicture(bg: CanvasBackground) {
    val palette = LocalPalette.current
    val paper = (bg.paperColor ?: palette.paper).toComposeColor()
    val rule = palette.textDim.toComposeColor().copy(alpha = 0.4f)
    val accent = palette.accent.toComposeColor()
    Canvas(Modifier.paintedShade(2.dp, GROUND_SHAPE).clip(GROUND_SHAPE).size(50.dp)) {
        val d = 1.dp.toPx()
        drawRect(paper)
        pattern(PagePattern.DOTS, rule, 9 * d)
        val at = Offset(11 * d, 13 * d)
        val frame = Size(28 * d, 22 * d)
        drawRoundRect(accent.copy(alpha = 0.12f), at, frame, CornerRadius(4 * d))
        drawRoundRect(accent, at, frame, CornerRadius(4 * d), style = Stroke(2 * d))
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
    PanelCard(padding = PaddingValues(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            for (p in PagePattern.entries) {
                PictureChoice(stringResource(patternLabel(p)), p == background.pattern, Modifier.weight(1f), 64.dp, { apply(background.copy(pattern = p)) }) { GroundPicture(p, background, 70.dp, 54.dp) }
            }
        }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(0.dp)) {
        val spacing = background.clampedSpacing.toFloat()
        SliderLine(stringResource(R.string.caption_spacing), "${spacing.roundToInt()}", spacing, PageStyle.MIN_SPACING.toFloat()..PageStyle.MAX_SPACING.toFloat(), enabled = patterned) {
            apply(background.copy(spacing = it.toDouble()))
        }
        CardDivider()
        val strength = background.patternColor.a / 255f * 100f
        SliderLine(stringResource(R.string.canvas_strength), percentText(strength.roundToInt()), strength, 5f..100f, enabled = patterned) { pct ->
            apply(background.copy(patternColor = background.patternColor.copy(a = (pct / 100f * 255f).roundToInt().coerceIn(0, 255))))
        }
        CardDivider()
        // The hue at full strength; how strong it is has a slider of its own.
        LineColours(background.patternColor.copy(a = 255), editor.swatchStore) { apply(background.copy(patternColor = it.copy(a = background.patternColor.a))) }
    }
    PanelGap()
    PanelCard(padding = PaddingValues(0.dp)) {
        PaperColours(stringResource(R.string.canvas_paper_colour), stringResource(R.string.paper_theme), LocalPalette.current.paper, background.paperColor, editor.swatchStore) { apply(background.copy(paperColor = it)) }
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
    val own = value !in LINE_COLOURS
    DotsLine(stringResource(R.string.canvas_line_colour)) {
        for (c in LINE_COLOURS) DotChoice(Rgba.toHex(c), value == c, { onPick(c) }, ring = c.toComposeColor()) { ColourDot(c.toComposeColor(), on = false, 30.dp) }
        Box {
            DotChoice(stringResource(R.string.colour_choose), own, { picking = true }, ring = value.toComposeColor()) { OwnColourDot(value.takeIf { own }?.toComposeColor(), Modifier.size(30.dp)) }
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
    if (editor.waypoints.isEmpty()) Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(XnotesIcons.bookmark, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(44.dp))
        PanelText(stringResource(R.string.no_waypoints), Modifier.padding(top = 10.dp), size = 20f, weight = FontWeight.Bold)
        PanelText(stringResource(R.string.no_waypoints_how), Modifier.padding(top = 4.dp), size = 15f, color = palette.textDim.toComposeColor(), align = TextAlign.Center, maxLines = 2)
    } else {
        PanelRows(editor.waypoints.map { w -> { WaypointRow(w, onJump = { editor.jumpTo(w); onJumped() }) { editor.removeWaypoint(w) } } })
        PanelGap()
    }
    PanelCard(padding = PaddingValues(0.dp)) {
        Row(Modifier.fillMaxWidth().height(50.dp).padding(start = PLATE_IN, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                // The field shows its own words, so what it asks for stands under it until there are some.
                if (name.isEmpty()) PanelText(stringResource(R.string.caption_save_view), color = palette.textDim.toComposeColor())
                key(saves) {
                    NativeField(value = name, onText = { name = it }, modifier = Modifier.fillMaxWidth(), maxLen = Waypoint.MAX_NAME_LENGTH, textSp = 17f, onDone = { save() })
                }
            }
            AccentWord(stringResource(R.string.save), enabled = name.isNotBlank(), weight = FontWeight.SemiBold) { save() }
        }
    }
}

@Composable
private fun WaypointRow(w: Waypoint, onJump: () -> Unit, onRemove: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(50.dp).clickable(role = Role.Button, onClick = onJump).padding(start = PLATE_IN, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PanelText(w.name, Modifier.weight(1f).padding(end = 8.dp))
        LineValue(percentText(Math.round(w.zoom * 100).toInt()))
        val remove = stringResource(R.string.remove)
        Tooltip(remove) {
            Box(Modifier.size(40.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onRemove), contentAlignment = Alignment.Center) {
                Icon(XnotesIcons.close, remove, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(16.dp))
            }
        }
    }
}
