package com.xnotes.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.xnotes.ui.glass.glass
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import com.xnotes.R
import com.xnotes.core.model.PageStyle
import com.xnotes.core.model.TapeMode
import com.xnotes.core.model.Rgba
import com.xnotes.core.pal.FontFace
import com.xnotes.core.tools.EraseMode
import com.xnotes.core.tools.MarkupMode
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolConfig
import com.xnotes.core.tools.ToolConversions
import com.xnotes.platform.FontCatalog
import com.xnotes.settings.SwatchRole
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt

/**
 * A stroke tool's menu (spec 10 §3): its colours, and behind Settings the rest in one card. The stroke: a
 * preview and WIDTH. How it answers the hand: PRESSURE / SENSITIVITY, the tool's signature control (MULTIPLIER for
 * calligraphy, THINNING / SMOOTHING / TOP SPEED for the speed pen, thinning towards the end for the
 * felt-tip) and STABILIZATION. How it sits on the page: OPACITY (hidden under neon), NEON, SCALE.
 */
@Composable
fun ToolConfigPopup(editor: ToolPopupHost, tool: Tool, onDismiss: () -> Unit) {
    val base = remember { editor.toolConfig(tool) }
    var pressure by remember { mutableStateOf(base.pressureEnabled) }
    var sensitivity by remember { mutableStateOf(ToolConversions.minFactorToSensitivity(base.pressureMinFactor).toFloat()) }
    var multiplier by remember { mutableStateOf(ToolConversions.directionStrengthToMultiplier(base.directionStrength).toFloat()) }
    var speed by remember { mutableStateOf(ToolConversions.strengthToSpeed(base.speedStrength).toFloat()) }
    var smoothing by remember { mutableStateOf(ToolConversions.blurToSmoothing(base.speedSmoothing).toFloat()) }
    var topSpeed by remember { mutableStateOf(ToolConversions.dpPerMsToTopSpeed(base.speedTop).toFloat()) }
    var taper by remember { mutableStateOf(base.taperEnabled) }
    var taperTip by remember { mutableStateOf((base.taperMinFactor * 100).toFloat()) }
    var width by remember { mutableStateOf(ToolConversions.snapWidth(tool, base.baseWidth).toFloat()) }
    var glow by remember { mutableStateOf(base.neon) }
    var glowIntensity by remember { mutableStateOf(ToolConversions.neonStrengthToIntensity(base.neonStrength).toFloat()) }
    var dashLen by remember { mutableStateOf(base.dashLength.toFloat()) }
    var gapLen by remember { mutableStateOf(base.dashGap.toFloat()) }
    var straight by remember { mutableStateOf(base.straightLine) }
    var scale by remember { mutableStateOf(base.scale) }
    var intensity by remember { mutableStateOf(ToolConversions.highlighterAlphaToIntensity(base.highlighterAlpha).toFloat()) }
    var inverse by remember { mutableStateOf(base.highlighterInverse) }
    var faded by remember { mutableStateOf(base.opacityEnabled) }
    var opacity by remember { mutableStateOf(ToolConversions.opacityToPercent(base.opacity).toFloat()) }
    var colorOverride by remember { mutableStateOf(base.colorOverride) }
    var steady by remember { mutableStateOf(base.stabilize) }
    var steadyStrength by remember { mutableStateOf(ToolConversions.trailToStrength(base.stabilizeTrail).toFloat()) }
    var crossover by remember { mutableStateOf(ToolConversions.dpPerSToCrossover(base.stabilizeCrossover).toFloat()) }

    fun current(): ToolConfig {
        val m = ToolConversions.sensitivityToMinFactor(sensitivity.toDouble())
        val ds = if (tool == Tool.CALLIGRAPHY) ToolConversions.multiplierToDirectionStrength(multiplier.toDouble()) else 0.0
        val sp = if (tool == Tool.SPEED) ToolConversions.speedToStrength(speed.toDouble()) else 0.0
        val blur = if (tool == Tool.SPEED) ToolConversions.smoothingToBlur(smoothing.toDouble()) else base.speedSmoothing
        val top = if (tool == Tool.SPEED) ToolConversions.topSpeedToDpPerMs(topSpeed.toDouble()) else base.speedTop
        val tmf = if (tool == Tool.TAPER) taperTip.toDouble() / 100.0 else base.taperMinFactor
        val ha = if (tool == Tool.HIGHLIGHTER) ToolConversions.intensityToHighlighterAlpha(intensity.toDouble()) else base.highlighterAlpha
        val op = if (tool != Tool.HIGHLIGHTER) ToolConversions.percentToOpacity(opacity.toDouble()) else base.opacity
        return base.copy(
            baseWidth = ToolConversions.snapWidth(tool, width.toDouble()),
            pressureEnabled = pressure,
            pressureMinFactor = m,
            directionStrength = ds,
            speedStrength = sp,
            speedSmoothing = blur,
            speedTop = top,
            taperEnabled = taper,
            taperMinFactor = tmf,
            neon = glow,
            neonStrength = ToolConversions.intensityToNeonStrength(glowIntensity.toDouble()),
            dashLength = dashLen.toDouble(),
            dashGap = gapLen.toDouble(),
            straightLine = straight,
            scale = scale,
            highlighterAlpha = ha,
            highlighterInverse = inverse,
            colorOverride = colorOverride,
            stabilize = steady,
            stabilizeTrail = ToolConversions.strengthToTrail(steadyStrength.toDouble()),
            stabilizeCrossover = ToolConversions.crossoverToDpPerS(crossover.toDouble()),
            opacityEnabled = faded,
            opacity = op,
        )
    }

    fun emit() = editor.updateToolConfig(tool, current())

    val active = editor.hostToolbarColors.getOrNull(editor.hostActiveColorIndex)
    val ink = colorOverride ?: active ?: LocalPalette.current.text
    val hasPressure = tool == Tool.PEN || tool == Tool.PENCIL || tool == Tool.CALLIGRAPHY || tool == Tool.SPEED || tool == Tool.TAPER
    // Glow is offered on every stroke tool except the highlighter (translucent), the pencil (graphite
    // does not shine) and the dashed pen (it draws a line, not a fillable ribbon, so a halo has nothing to hug).
    val hasGlow = tool.isStroke && tool != Tool.HIGHLIGHTER && tool != Tool.PENCIL && tool != Tool.DASHED
    val range = ToolConversions.widthRange(tool)

    // Efnotes: the menu opens on the pen's colours; the rest waits behind Settings.
    var showSettings by remember { mutableStateOf(false) }
    ToolMenu(stringResource(PEN_NAMES[tool] ?: tool.labelRes), onDismiss, action = { SettingsChip(showSettings) { showSettings = !showSettings } }) {
        PanelCard(padding = NO_ROOM) { EfnotesInkGrid(ink, editor.hostRecentColors, onKeep = editor::rememberColor) { colorOverride = it; emit() } }
        if (showSettings) MenuCard(buildList<MenuGroup> {
            // The stroke itself: how it comes out and its width.
            add {
                StrokePreview(tool, current().copy(rgba = ink), editor, Modifier.padding(horizontal = PLATE_IN, vertical = 6.dp))
            }
            add {
                WidthDots(stringResource(R.string.caption_width), width.toDouble(), ToolConversions.widthStops(range), 4.dp, 14.dp, ink.copy(a = 255).toComposeColor()) { width = it.toFloat(); emit() }
            }
            if (tool == Tool.HIGHLIGHTER) add { MenuSlider(stringResource(R.string.caption_intensity), intensity, 10f..100f) { intensity = it; emit() } }
            if (tool == Tool.DASHED) {
                add { MenuSlider(stringResource(R.string.caption_dash), dashLen, 2f..40f) { dashLen = it; emit() } }
                add { MenuSlider(stringResource(R.string.caption_gap), gapLen, 2f..40f) { gapLen = it; emit() } }
            }
            // How it answers the hand.
            if (hasPressure) add {
                MenuSwitch(stringResource(R.string.caption_pressure), pressure) { pressure = it; emit() }
                if (pressure) MenuSlider(stringResource(R.string.caption_sensitivity), sensitivity, 0f..100f, child = true) { sensitivity = it; emit() }
            }
            if (tool == Tool.CALLIGRAPHY) add { MenuSlider(stringResource(R.string.caption_multiplier), multiplier, 1f..5f) { multiplier = it; emit() } }
            if (tool == Tool.SPEED) {
                add { MenuSlider(stringResource(R.string.caption_thinning), speed, 0f..100f) { speed = it; emit() } }
                add { MenuSlider(stringResource(R.string.caption_smoothing), smoothing, 0f..100f) { smoothing = it; emit() } }
                add { MenuSlider(stringResource(R.string.caption_top_speed), topSpeed, 0f..100f) { topSpeed = it; emit() } }
            }
            if (tool == Tool.TAPER) add {
                MenuSwitch(stringResource(R.string.caption_taper), taper) { taper = it; emit() }
                if (taper) MenuSlider(stringResource(R.string.caption_tip_width), taperTip, 0f..100f, child = true) { taperTip = it; emit() }
            }
            // A straight-segment lock, for ruling and underlining.
            if (tool == Tool.HIGHLIGHTER) add { MenuSwitch(stringResource(R.string.caption_straight_line), straight) { straight = it; emit() } }
            // STABILIZATION steadies the path while drawing; a straight line has nothing to steady.
            if (tool.isStroke && !(tool == Tool.HIGHLIGHTER && straight)) add {
                MenuSwitch(stringResource(R.string.caption_stabilization), steady) { steady = it; emit() }
                if (steady) {
                    MenuSlider(stringResource(R.string.caption_strength), steadyStrength, 0f..100f, child = true) { steadyStrength = it; emit() }
                    MenuSlider(stringResource(R.string.caption_crossover), crossover, 0f..100f, child = true) { crossover = it; emit() }
                }
            }
            // How it sits on the page.
            // Neon paints at full strength whatever the opacity, so opacity hides under it.
            if (tool.isStroke && tool != Tool.HIGHLIGHTER && !(hasGlow && glow)) add {
                MenuSwitch(stringResource(R.string.caption_opacity), faded) { faded = it; emit() }
                if (faded) MenuSlider(stringResource(R.string.caption_intensity), opacity, 10f..100f, step = 1f, child = true) { opacity = it; emit() }
            }
            if (hasGlow) add {
                MenuSwitch(stringResource(R.string.caption_neon), glow) { glow = it; emit() }
                if (glow) MenuSlider(stringResource(R.string.caption_glow_intensity), glowIntensity, 0f..100f, child = true) { glowIntensity = it; emit() }
            }
            // INVERSE swaps the multiply blend for a screen one, so the marker lightens the
            // page instead of darkening it. A multiply has nothing to darken on a dark page.
            if (tool == Tool.HIGHLIGHTER) add { MenuSwitch(stringResource(R.string.caption_inverse), inverse) { inverse = it; emit() } }
            // SCALE off: ink keeps a constant on-screen thickness whatever zoom you draw at.
            add { MenuSwitch(stringResource(R.string.caption_scale), scale) { scale = it; emit() } }
        })
    }
}

/** One side of a custom page in millimetres; only a value inside the settable range reaches [onChange]. */
@Composable
internal fun SideField(label: String, mm: Double, modifier: Modifier, onChange: (Double) -> Unit) {
    Column(modifier) {
        StyleCaption(label)
        Spacer(Modifier.size(4.dp))
        FieldFrame(Modifier.fillMaxWidth()) {
            NativeField(
                value = formatMm(mm),
                onText = { raw -> parseMm(raw)?.let(onChange) },
                modifier = Modifier.weight(1f),
                decimal = true,
                maxLen = 7,
                endAlign = true,
            )
        }
    }
}

/**
 * The cards that set [t] on a page-style level: its colours (the paper when [withPaper], the
 * template's ink and accent when [withInk], then its colour parameters), then its lengths and
 * numbers. Each falls back to [lower] (the level below, when its values apply) and then the template.
 * The colour called [set] is one already set elsewhere.
 */
@Composable
internal fun TemplateCards(
    t: com.xnotes.core.template.Template?,
    style: PageStyle,
    lower: PageStyle?,
    look: TemplateLook,
    dpi: Int,
    store: SwatchStore,
    withPaper: Boolean,
    withInk: Boolean,
    set: String? = null,
    apply: (PageStyle) -> Unit,
) {
    MenuCard(buildList<MenuGroup> {
        if (withPaper) add {
            ColourRow(stringResource(R.string.caption_paper), style.pageColor, look.paper, store, SwatchRole.PAPER) { apply(style.copy(pageColor = it)) }
        }
        if (t != null && withInk && t.usesInk) add {
            // The colour holds the hue at full strength; Opacity sets the alpha, so a pick keeps it.
            ColourRow(stringResource(R.string.caption_pattern_colour), style.patternColor?.copy(a = 255), look.ink.copy(a = 255), store, SwatchRole.LINES) {
                apply(style.copy(patternColor = it?.copy(a = look.ink.a)))
            }
            val pct = look.ink.a * 100f / 255f
            ParamSlider(stringResource(R.string.caption_opacity_level), percentText(pct.roundToInt()), pct, 0f..100f, own = style.patternColor != null, child = true) { v ->
                apply(style.copy(patternColor = look.ink.copy(a = (v / 100f * 255f).roundToInt().coerceIn(0, 255))))
            }
        }
        if (t != null && withInk && t.usesAccent) add {
            ColourRow(stringResource(R.string.caption_accent_colour), style.accentColor?.copy(a = 255), look.accent.copy(a = 255), store, SwatchRole.ACCENT) {
                apply(style.copy(accentColor = it?.copy(a = look.accent.a)))
            }
        }
        for (p in t?.params.orEmpty()) {
            if (p.type != com.xnotes.core.template.ParamType.COLOR || p.name == set) continue
            add {
                val suggested = lower?.colors?.get(p.name) ?: p.defaultColor ?: look.ink.copy(a = 255)
                ColourRow(paramName(p), style.colors?.get(p.name), suggested, store, SwatchRole.TEMPLATE) { c ->
                    val rest = style.colors?.minus(p.name)
                    apply(style.copy(colors = if (c == null) rest?.takeIf { it.isNotEmpty() } else (rest ?: emptyMap()) + (p.name to c)))
                }
            }
        }
    })
    if (t != null) MenuCard(templateValueGroups(t, style, lower, dpi, apply))
}

/** [t]'s lengths and numbers as sliders, the spacing one first and in mm like every other length. */
private fun templateValueGroups(
    t: com.xnotes.core.template.Template,
    style: PageStyle,
    lower: PageStyle?,
    dpi: Int,
    apply: (PageStyle) -> Unit,
): List<MenuGroup> = buildList<MenuGroup> {
    val k = dpi / 25.4
    t.spacingParam?.let { sp ->
        add {
            val lo = ((sp.min ?: (sp.default / 4)) * k).toFloat()
            val hi = ((sp.max ?: (sp.default * 4)) * k).toFloat().coerceAtLeast(lo + 1f)
            val spacing = style.spacing ?: lower?.spacing ?: (sp.default * k)
            ParamSlider(
                if (sp.label != null) paramName(sp) else stringResource(R.string.caption_spacing), "%.1f mm".format(spacing / k), spacing.toFloat(), lo..hi,
                own = style.spacing != null, onReset = { apply(style.copy(spacing = null)) },
            ) { apply(style.copy(spacing = it.toDouble())) }
        }
    }
    for (p in t.params) {
        if (p === t.spacingParam || p.type == com.xnotes.core.template.ParamType.COLOR) continue
        add {
            val own = style.params?.get(p.name)
            val value = p.clamp(own ?: lower?.params?.get(p.name) ?: p.default)
            val lo = p.min ?: if (p.default > 0) p.default / 4 else p.default - 10
            val hi = (p.max ?: if (p.default > 0) p.default * 4 else p.default + 10).coerceAtLeast(lo + 1e-6)
            val shown = when (p.type) {
                com.xnotes.core.template.ParamType.LENGTH -> "%.1f mm".format(value)
                com.xnotes.core.template.ParamType.INTEGER -> value.roundToInt().toString()
                else -> "%.2f".format(value).trimEnd('0').trimEnd('.', ',')
            }
            val integer = p.type == com.xnotes.core.template.ParamType.INTEGER
            ParamSlider(
                paramName(p), shown, value.toFloat(), lo.toFloat()..hi.toFloat(),
                own = own != null,
                steps = if (integer) ((hi - lo).roundToInt() - 1).coerceIn(0, 200) else 0,
                onReset = { apply(style.copy(params = style.params?.minus(p.name)?.takeIf { it.isNotEmpty() })) },
            ) { v -> apply(style.copy(params = (style.params ?: emptyMap()) + (p.name to p.clamp(v.toDouble())))) }
        }
    }
}

@Composable
internal fun StyleCaption(text: String) {
    Text(
        text,
        color = LocalPalette.current.textDim.toComposeColor(),
        fontSize = 12.sp,
    )
}

/** Eraser configuration popup: a STROKE/AREA mode picker and a SIZE slider (the eraser radius). */
@Composable
fun EraserConfigPopup(editor: ToolPopupHost, onDismiss: () -> Unit) {
    val base = remember { editor.toolConfig(Tool.ERASER) }
    var area by remember { mutableStateOf(base.eraseMode == EraseMode.AREA) }
    var size by remember { mutableStateOf(base.baseWidth.toFloat()) }
    var switchBack by remember { mutableStateOf(base.switchBackAfterErase) }
    var scale by remember { mutableStateOf(base.scale) }
    var markups by remember { mutableStateOf(base.eraseMarkups) }
    var scribble by remember { mutableStateOf(base.scribbleErase) }

    fun emit() = editor.updateToolConfig(
        Tool.ERASER,
        base.copy(
            baseWidth = size.toDouble(),
            eraseMode = if (area) EraseMode.AREA else EraseMode.STROKE,
            switchBackAfterErase = switchBack,
            scale = scale,
            eraseMarkups = markups,
            scribbleErase = scribble,
        ),
    )

    ToolMenu(stringResource(R.string.title_eraser), onDismiss) {
        PanelSegmented(listOf(stringResource(R.string.eraser_stroke), stringResource(R.string.eraser_area)), if (area) 1 else 0, { area = it == 1; emit() })
        MenuCard(buildList<MenuGroup> {
            add {
                val r = ToolConversions.widthRange(Tool.ERASER)
                val lo = r.start.toFloat()
                val hi = r.endInclusive.toFloat()
                DotSlider(stringResource(R.string.caption_size), "${size.roundToInt()}", size, lo..hi, ((hi - lo).roundToInt() - 1).coerceAtLeast(0), 5.dp, 16.dp, ERASER_PINK) {
                    size = it.roundToInt().toFloat()
                    emit()
                }
            }
        })
        MenuCard(buildList<MenuGroup> {
            // Re-arm the previous pen/highlighter once an erase lifts, so a quick fix doesn't strand
            // you in the eraser.
            add { MenuSwitch(stringResource(R.string.caption_erase_back), switchBack) { switchBack = it; emit() } }
            // A pen scribbled over ink erases it without picking up the eraser.
            add { MenuSwitch(stringResource(R.string.caption_scribble_erase), scribble) { scribble = it; emit() } }
            if (editor.hostHasPdf) add { MenuSwitch(stringResource(R.string.caption_erase_markups), markups) { markups = it; emit() } }
            // Off: the eraser holds a constant on-screen size whatever zoom you are at.
            add { MenuSwitch(stringResource(R.string.caption_scale_size), scale) { scale = it; emit() } }
        })
    }
}

/** Select-tool configuration popup: just a SWITCH BACK toggle, mirroring the eraser's. */
@Composable
fun SelectConfigPopup(editor: ToolPopupHost, onDismiss: () -> Unit) {
    val base = remember { editor.toolConfig(Tool.SELECT) }
    var switchBack by remember { mutableStateOf(base.switchBackAfterSelect) }

    fun emit() = editor.updateToolConfig(Tool.SELECT, base.copy(switchBackAfterSelect = switchBack))

    ToolMenu(stringResource(R.string.title_select), onDismiss) {
        // Re-arm the previous pen/highlighter once a selection action (move, resize, delete,
        // cut, copy, duplicate) finishes, so a quick edit doesn't strand you in select.
        MenuCard(buildList<MenuGroup> {
            add { MenuSwitch(stringResource(R.string.caption_switch_back), switchBack) { switchBack = it; emit() } }
        })
    }
}

/**
 * Tape popup: what a drag lays (a straight strip, a rectangle or a freehand band), its colour and
 * pattern, the width of a strip or band, and Reveal all / Cover all for every tape in the note or
 * canvas. Like the pens, tape follows the toolbar's ink colour unless a colour is picked here.
 */
@Composable
fun TapeConfigPopup(editor: ToolPopupHost, onDismiss: () -> Unit) {
    val base = remember { editor.toolConfig(Tool.TAPE) }
    var mode by remember { mutableStateOf(base.tapeMode) }
    var pattern by remember { mutableStateOf(base.tapePattern) }
    var width by remember { mutableStateOf(ToolConversions.snapWidth(Tool.TAPE, base.baseWidth).toFloat()) }
    var scale by remember { mutableStateOf(base.scale) }
    var colorOverride by remember { mutableStateOf(base.colorOverride) }

    fun emit() = editor.updateToolConfig(
        Tool.TAPE,
        base.copy(
            tapeMode = mode, tapePattern = pattern, baseWidth = ToolConversions.snapWidth(Tool.TAPE, width.toDouble()),
            scale = scale, colorOverride = colorOverride,
        ),
    )

    val active = editor.hostToolbarColors.getOrNull(editor.hostActiveColorIndex)
    val chosen = colorOverride ?: active ?: LocalPalette.current.text
    val tape = chosen.copy(a = 255).toComposeColor()
    ToolMenu(stringResource(R.string.tool_tape), onDismiss, width = 344.dp) {
        val modes = TapeMode.entries
        PanelSegmented(modes.map { stringResource(it.labelRes) }, modes.indexOf(mode), { mode = modes[it]; emit() })
        MenuCard(buildList<MenuGroup> {
            add { Box(Modifier.padding(horizontal = 11.dp, vertical = 10.dp)) { TapePatterns(pattern, tape, { stringResource(it.labelRes) }) { pattern = it; emit() } } }
            // A rectangle is as tall as it is dragged, so only a strip and a band take a width.
            if (mode != TapeMode.RECTANGLE) {
                add {
                    WidthDots(stringResource(R.string.caption_width), width.toDouble(), ToolConversions.widthStops(ToolConversions.widthRange(Tool.TAPE)), 4.dp, 14.dp, tape) { width = it.toFloat(); emit() }
                }
                add { MenuSwitch(stringResource(R.string.caption_scale_size), scale) { scale = it; emit() } }
            }
        })
        PanelCard(padding = NO_ROOM) { EfnotesInkGrid(chosen, editor.hostRecentColors, onKeep = editor::rememberColor) { colorOverride = it; emit() } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MenuAction(stringResource(R.string.tape_reveal_all), Modifier.weight(1f)) { editor.setAllTapePeeled(true) }
            MenuAction(stringResource(R.string.tape_cover_all), Modifier.weight(1f)) { editor.setAllTapePeeled(false) }
        }
    }
}

/** Insert space popup: the colour new room takes, the page's own unless one is picked. */
@Composable
fun InsertSpaceConfigPopup(editor: Editor, onDismiss: () -> Unit) {
    val base = remember { editor.toolConfig(Tool.INSERT_SPACE) }
    var color by remember { mutableStateOf(base.colorOverride) }

    fun pick(next: Rgba?) {
        color = next
        editor.updateToolConfig(Tool.INSERT_SPACE, base.copy(colorOverride = next))
    }

    ToolMenu(stringResource(R.string.tool_insert_space), onDismiss) {
        MenuCard(buildList<MenuGroup> {
            add { MenuSwitch(stringResource(R.string.auto_colour), color == null) { pick(if (it) null else editor.swatches(SwatchRole.PAPER).firstOrNull() ?: Rgba(255, 255, 255)) } }
            add {
                Row(Modifier.fillMaxWidth().padding(horizontal = PLATE_IN, vertical = 11.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SwatchCircles(editor, SwatchRole.PAPER, color) { pick(it) }
                }
            }
        })
    }
}

/**
 * Text markup tool popup: what a drag over PDF text does (select it, or one of the four marks) and,
 * in Highlight mode, how deep it goes. A mark takes the toolbar's active ink colour.
 */
@Composable
fun MarkupToolPopup(editor: ToolPopupHost, onDismiss: () -> Unit) {
    val base = remember { editor.toolConfig(Tool.MARKUP) }
    var mode by remember { mutableStateOf(base.markupMode) }
    var intensity by remember { mutableStateOf((base.markupIntensity * 100).toFloat()) }

    fun emit() = editor.updateToolConfig(Tool.MARKUP, base.copy(markupMode = mode, markupIntensity = intensity / 100.0))

    ToolMenu(stringResource(R.string.tool_markup), onDismiss) {
        val modes = MarkupMode.entries
        IconSegmented(modes.map { markupIcon(it) }, modes.map { stringResource(it.labelRes) }, modes.indexOf(mode), height = 40.dp) {
            mode = modes[it]
            emit()
        }
        if (mode == MarkupMode.HIGHLIGHT) MenuCard(buildList<MenuGroup> {
            val min = (ToolConfig.MARKUP_INTENSITY_MIN * 100).toFloat()
            add { MenuSlider(stringResource(R.string.caption_intensity), intensity, min..100f) { intensity = it; emit() } }
        })
    }
}

private fun markupIcon(mode: MarkupMode): ImageVector = when (mode) {
    MarkupMode.SELECT -> XnotesIcons.textSelect
    MarkupMode.HIGHLIGHT -> XnotesIcons.highlight
    MarkupMode.UNDERLINE -> XnotesIcons.underline
    MarkupMode.STRIKEOUT -> XnotesIcons.strikethrough
    MarkupMode.SQUIGGLY -> XnotesIcons.squiggly
}

/** Colour switcher (spec 10 §4): the toolbar swatch picker — opens the shared [ColorPickerPopup]
 *  and writes the chosen colour back to swatch [index]. Picks apply live; the final colour is
 *  remembered into recents when the popup closes. */
@Composable
fun ColorSwitcherPopup(host: ToolPopupHost, index: Int, onDismiss: () -> Unit) {
    ColorPickerPopup(
        initial = host.hostToolbarColors.getOrNull(index),
        recents = host.hostRecentColors,
        onDismiss = { host.rememberSwatchColor(index); onDismiss() },
        onPick = { host.setSwatchColor(index, it) },
    )
}

@Composable
internal fun PopupTitle(text: String) = PanelText(text, Modifier.padding(vertical = 4.dp), weight = FontWeight.SemiBold)

/** [value] moved to the nearest [step] from the start of [range], held at its ends. */
internal fun snapTo(value: Float, range: ClosedFloatingPointRange<Float>, step: Float): Float {
    return (range.start + ((value - range.start) / step).roundToInt() * step)
        .coerceIn(range.start, range.endInclusive)
}


@Composable
internal fun KindChip(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Tooltip(label) {
        Box(
            Modifier.size(44.dp, 40.dp).clip(MaterialTheme.shapes.extraSmall).background(chosenWash(selected))
                .semantics { this.selected = selected }.clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = chosenInk(selected), modifier = Modifier.size(22.dp)) }
    }
}

/**
 * The app's dropdown menu: a white sheet that floats, drawn in the window it opens from wherever it can be
 * ([com.xnotes.ui.glass.GlassMenu]) and material's popup elsewhere. Shadows material3's composable for every
 * same-package caller that doesn't import material's directly.
 */
@Composable
internal fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = LocalMenuOffset.current,
    properties: PopupProperties = PopupProperties(focusable = true),
    shape: Shape = MaterialTheme.shapes.large,
    containerColor: Color = LocalPalette.current.sheet.toComposeColor(),
    // A menu that does not take focus lets a touch outside it through, which only a popup can do.
    inWindow: Boolean = properties.focusable,
    // A pinned menu stays open while the page under it is used, until its caller closes it.
    pinned: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val opened = remember(expanded) { Eyedropper.ended }
    val ended = expanded && Eyedropper.ended != opened
    LaunchedEffect(ended) { if (ended) onDismissRequest() }
    // A menu that asks for it is drawn inside the pane's window, where glass can see the page.
    val menus = com.xnotes.ui.glass.reachableMenus()
    if (inWindow && menus != null) {
        com.xnotes.ui.glass.GlassMenu(expanded && Eyedropper.target == null && !ended, onDismissRequest, offset, menus, containerColor, pinned, modifier) {
            CompositionLocalProvider(LocalMenuOffset provides DpOffset.Zero, com.xnotes.ui.glass.LocalMenuPointer provides null, LocalTipSide provides TipSide.BELOW, LocalOnDesk provides false, com.xnotes.ui.glass.LocalMenuMark provides null) { content() }
        }
        return
    }
    // A popup without focus never hears Back, which would leave the document with the menu still up.
    if (expanded && !properties.focusable && !pinned) androidx.activity.compose.BackHandler(onBack = onDismissRequest)
    androidx.compose.material3.DropdownMenu(
        expanded = expanded && Eyedropper.target == null && !ended,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
        properties = if (pinned) PopupProperties(focusable = false, dismissOnClickOutside = false) else properties,
        shape = shape,
        containerColor = containerColor,
        shadowElevation = 16.dp,
    ) {
        // A menu or tip opened from inside this one hangs off its own row, not beside the rail.
        CompositionLocalProvider(LocalMenuOffset provides DpOffset.Zero, LocalTipSide provides TipSide.BELOW, LocalOnDesk provides false, LocalBarInk provides null, LocalDensity provides openedDensity()) { content() }
    }
}

/** A bar's icons sit this far in from its rounded ends. */
internal val BAR_END = 4.dp

/** The frame of a bar or card floating by what it acts on: the menus' surface and corners, lifted off the page. */
@Composable
internal fun Modifier.floatingBar(shape: Shape = MaterialTheme.shapes.large, fill: Color = LocalPalette.current.sheet.toComposeColor()): Modifier {
    if (com.xnotes.ui.glass.glassHere()) return glass(shape, sheet = true).clip(shape)
    return floats(shape, 10.dp).background(fill, shape).clip(shape)
}

/** How far in a menu's rows start and end, and the least height of one. */
internal val MENU_IN = 20.dp
internal val MENU_ROW = 44.dp

/** The size of every menu row's icon. */
internal val MENU_ICON = 21.dp

/**
 * The app's menu row: as wide as the menu, its icon before its label. [selected] marks the one in use with a tick
 * and [danger] colours a destructive action. Shadows material3's composable like [DropdownMenu] does.
 */
@Composable
internal fun DropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    danger: Boolean = false,
) {
    val palette = LocalPalette.current
    val fg = (if (!enabled) palette.textFaint else if (danger) palette.danger else palette.text).toComposeColor()
    Row(
        modifier
            .fillMaxWidth()
            .sizeIn(minWidth = 112.dp, maxWidth = 340.dp, minHeight = MENU_ROW)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = MENU_IN, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides fg) {
            if (leadingIcon != null) Box(Modifier.padding(end = 12.dp).widthIn(min = MENU_ICON), contentAlignment = Alignment.Center) { leadingIcon() }
            ProvideTextStyle(TextStyle(fontSize = ROW_TEXT, lineHeight = 22.sp, letterSpacing = 0.sp)) { Box(Modifier.weight(1f)) { text() } }
            if (trailingIcon != null) Box(Modifier.padding(start = 12.dp)) { trailingIcon() } else if (selected) Box(Modifier.padding(start = 12.dp)) { ChosenTick(true) }
        }
    }
}

/** A menu action: its [icon] and [label]; [more] marks one that opens further rows. */
@Composable
internal fun MenuItem(
    label: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    more: Boolean = false,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(MENU_ICON)) } },
        trailingIcon = if (more) ({ RowArrow() }) else null,
        enabled = enabled,
        danger = danger,
    )
}

/** The first row of a menu's sub-page: its [label], and the way back to the rows it came from. */
@Composable
internal fun MenuBack(label: String, onBack: () -> Unit) {
    PageBack(onBack)
    DropdownMenuItem(
        text = { Text(label, fontWeight = FontWeight.SemiBold) },
        onClick = onBack,
        leadingIcon = { Icon(XnotesIcons.chevronLeft, contentDescription = stringResource(R.string.back), modifier = Modifier.size(MENU_ICON)) },
    )
}

/** The hairline between a menu's groups. */
@Composable
internal fun MenuDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = MENU_IN, vertical = 7.dp).height(1.dp).background(LocalPalette.current.rule.toComposeColor()))
}

/** A small heading over a group of a menu's rows. */
@Composable
internal fun MenuCaption(text: String) {
    Text(
        text,
        color = LocalPalette.current.textDim.toComposeColor(),
        fontSize = CAPTION_TEXT,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier.padding(start = MENU_IN, end = MENU_IN, top = 8.dp, bottom = 4.dp),
    )
}

/** A menu row for one of several choices, the one in use ticked before its words. */
@Composable
internal fun ChoiceMenuItem(
    selected: Boolean,
    onClick: () -> Unit,
    trailingIcon: (@Composable (Color) -> Unit)? = null,
    text: @Composable (Color) -> Unit,
) {
    val fg = LocalPalette.current.text.toComposeColor()
    DropdownMenuItem(
        text = { text(fg) },
        onClick = onClick,
        modifier = Modifier.semantics { this.selected = selected },
        leadingIcon = { ChosenTick(selected) },
        trailingIcon = trailingIcon?.let { icon -> { icon(fg) } },
    )
}

@Composable
internal fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) = PanelChip(label, selected, onClick = onClick)

/**
 * The items of a font dropdown, shared by the flow format bar, the text tool
 * config popup and the text box style bar. Each entry previews in its own
 * family; [monoOnly] restricts the list to monospace families. A null pick
 * (offered when [withDefault]) means "inherit the document default".
 */
@Composable
fun FontMenuItems(
    current: FontFace?,
    monoOnly: Boolean = false,
    withDefault: Boolean = false,
    onPick: (FontFace?) -> Unit,
) {
    if (withDefault) {
        ChoiceMenuItem(current == null, onClick = { onPick(null) }) { fg ->
            Text(stringResource(R.string.default_choice), color = fg)
        }
    }
    for (choice in FontCatalog.choices()) {
        if (monoOnly && !choice.mono) continue
        ChoiceMenuItem(choice.face == current, onClick = { onPick(choice.face) }) { fg ->
            Text(fontLabel(choice.face), color = fg, style = TextStyle(fontFamily = choice.face.toComposeFamily(), fontSize = ROW_TEXT))
        }
    }
}
