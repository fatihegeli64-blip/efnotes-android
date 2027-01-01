package com.xnotes.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.shapes.ConnectorPage
import com.xnotes.core.shapes.ConnectorPresets
import com.xnotes.core.shapes.Head
import com.xnotes.core.shapes.ShapePage
import com.xnotes.core.shapes.ShapePresets
import com.xnotes.core.tools.ShapeConfig
import com.xnotes.core.tools.ToolConversions
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.toComposeColor

/**
 * The shape tool's popup: the families of shapes and connectors as tabs over their chips, the line's
 * width, and under it only the looks the chosen chip has a use for. A closed
 * chip takes a fill with its own colour, an open one or a connector a head at either end, and a star or
 * polygon a minus/plus for its count.
 */
@Composable
fun ShapeConfigPopup(editor: ToolPopupHost, onDismiss: () -> Unit) {
    var config by remember { mutableStateOf(editor.hostShapeConfig) }
    fun emit(next: ShapeConfig) {
        config = next
        editor.updateShapeConfig(next)
    }
    val chip = config.chip
    val connecting = config.connector != null
    val closed = !connecting && chip.kind.isClosed
    val ink = editor.hostToolbarColors.getOrNull(editor.hostActiveColorIndex) ?: Rgba(0, 0, 0)
    val line = ink.withAlpha(255).toComposeColor()

    ToolMenu(stringResource(R.string.title_shape), onDismiss, width = MENU_WIDTH.dp) {
        ChipTabs(config) { emit(it) }
        MenuCard(buildList<MenuGroup> {
            add {
                WidthDots(stringResource(R.string.caption_width), config.strokeWidth, ToolConversions.widthStops(1.0..20.0), 3.dp, 12.dp, line) { emit(config.copy(strokeWidth = it)) }
            }
            if (closed) add { MenuSwitch(stringResource(R.string.shape_filled), config.fill) { emit(config.copy(fill = it)) } }
            add { MenuSwitch(stringResource(R.string.shape_dashed), config.dashed) { emit(config.copy(dashed = it)) } }
            if (config.dashed) add {
                MenuSlider(stringResource(R.string.caption_dash), config.dashLength.toFloat(), 2f..40f) { emit(config.copy(dashLength = it.toDouble())) }
                MenuSlider(stringResource(R.string.caption_gap), config.dashGap.toFloat(), 2f..40f, child = true) { emit(config.copy(dashGap = it.toDouble())) }
            }
            add { MenuSwitch(stringResource(R.string.caption_neon), config.neon) { emit(config.copy(neon = it)) } }
            if (config.neon) add {
                MenuSlider(stringResource(R.string.caption_intensity), ToolConversions.neonStrengthToIntensity(config.neonStrength).toFloat(), 0f..100f) {
                    emit(config.copy(neonStrength = ToolConversions.intensityToNeonStrength(it.toDouble())))
                }
            }
            if (!connecting && !config.placesCorners) {
                // A line has no sides: what holds true for it is its angle.
                val ends = chip.kind.isEndpointShape
                add { MenuSwitch(stringResource(if (ends) R.string.caption_perfect_line else R.string.caption_perfect), config.perfect) { emit(config.copy(perfect = it)) } }
                if (!ends) add { MenuSwitch(stringResource(R.string.caption_from_centre), config.fromCentre) { emit(config.copy(fromCentre = it)) } }
            }
            if (!connecting && chip.counted) add { CountRow(config) { emit(config.copy(n = it)) } }
            if (connecting || !chip.kind.isClosed) {
                add { HeadRow(stringResource(R.string.caption_head_start), config.headStart, atStart = true) { emit(config.copy(headStart = it)) } }
                add { HeadRow(stringResource(R.string.caption_head_end), config.headEnd, atStart = false) { emit(config.copy(headEnd = it)) } }
            }
        })
        if (closed && config.fill) {
            PanelCaption(stringResource(R.string.caption_fill_colour))
            PanelCard(padding = PaddingValues(top = 8.dp, bottom = 2.dp)) {
                FillColours(config.fillColor, ink, editor.hostRecentColors) { emit(config.copy(fillColor = it)) }
                MenuSlider(stringResource(R.string.caption_opacity_level), (config.fillAlpha * 100).toFloat(), (ShapeConfig.FILL_ALPHA_MIN * 100).toFloat()..100f) {
                    emit(config.copy(fillAlpha = (it / 100.0).coerceIn(ShapeConfig.FILL_ALPHA_MIN, ShapeConfig.FILL_ALPHA_MAX)))
                }
            }
        }
    }
}

/**
 * The families as tabs, shapes and then connectors, with the open one's chips under them; a swipe over the
 * chips goes to the family beside it. Opens on the family last looked at of the kind that is chosen.
 */
@Composable
private fun ChipTabs(config: ShapeConfig, emit: (ShapeConfig) -> Unit) {
    val shapes = ShapePresets.pages
    val connectors = ConnectorPresets.pages
    val names = shapes.map { pageLabel(it) } + connectors.map { connectorPageLabel(it) }
    var open by remember {
        mutableIntStateOf(if (config.connector != null) shapes.size + config.connectorPage.coerceIn(0, connectors.lastIndex) else config.shapePage.coerceIn(0, shapes.lastIndex))
    }
    val now by rememberUpdatedState(config)
    fun go(to: Int) {
        if (to == open || to !in names.indices) return
        open = to
        emit(if (to < shapes.size) now.copy(shapePage = to) else now.copy(connectorPage = to - shapes.size))
    }
    val said = names.map { stringResource(it) }
    PanelSegmented(said.size, open, { go(it) }, height = 36.dp, weight = { said[it].length + 3f }) { i, on ->
        PanelText(said[i], size = 13f, weight = if (on) FontWeight.SemiBold else FontWeight.Medium)
    }
    var dragged by remember { mutableFloatStateOf(0f) }
    val far = with(LocalDensity.current) { SWIPE.dp.toPx() }
    PanelCard(
        Modifier.draggable(
            rememberDraggableState { dragged += it }, Orientation.Horizontal,
            onDragStarted = { dragged = 0f }, onDragStopped = { if (dragged < -far) go(open + 1) else if (dragged > far) go(open - 1) },
        ),
        padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (open < shapes.size) {
            for (row in shapes[open].presets.chunked(ShapePresets.COLUMNS)) Row(horizontalArrangement = Arrangement.spacedBy(GAP.dp)) {
                for (p in row) MenuTile(ShapeIcons.of(p), stringResource(presetLabel(p.key)), selected = p.key == config.preset, size = CHIP.dp) { emit(config.choose(p)) }
            }
        } else {
            for (row in connectors[open - shapes.size].presets.chunked(ConnectorPresets.COLUMNS)) Row(horizontalArrangement = Arrangement.spacedBy(GAP.dp)) {
                for (p in row) MenuTile(ShapeIcons.connector(p), stringResource(connectorLabel(p.key)), selected = p.key == config.preset, size = CHIP.dp) { emit(config.choose(p)) }
            }
        }
    }
}

/** Pale enough to be read through when a shape is filled with them. */
private val FILLS = listOf(Rgba(0xCF, 0xE4, 0xFB), Rgba(0xFF, 0xD6, 0xE0), Rgba(0xFF, 0xE9, 0xB8), Rgba(0xCF, 0xEF, 0xD9))

/** The fill's colour: the outline's own, a pale one at hand, or any other. */
@Composable
internal fun FillColours(chosen: Rgba?, ink: Rgba, recents: List<Rgba>, onPick: (Rgba?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val own = chosen != null && chosen !in FILLS
    @Composable
    fun one(says: String?, on: Boolean, onClick: () -> Unit, dot: @Composable () -> Unit) = Box(
        Modifier.size(42.dp).clip(CircleShape).selectable(on, role = Role.RadioButton, onClick = onClick)
            .then(if (says != null) Modifier.semantics { contentDescription = says } else Modifier),
        contentAlignment = Alignment.Center,
    ) { dot() }
    Box {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            one(stringResource(R.string.fill_match_outline), chosen == null, { onPick(null) }) {
                ColourDot(ink.withAlpha(255).toComposeColor(), chosen == null)
                Icon(XnotesIcons.link, null, tint = (if (ink.luminance() > 0.55) Rgba(0, 0, 0) else Rgba(255, 255, 255)).toComposeColor(), modifier = Modifier.size(14.dp))
            }
            for (c in FILLS) one(null, chosen == c, { onPick(c) }) { ColourDot(c.toComposeColor(), chosen == c, modifier = Modifier.saysColour(c.toComposeColor(), chosen == c)) }
            one(stringResource(R.string.colour_choose), own, { picking = true }) { RainbowDot(chosen?.takeIf { own }?.toComposeColor()) }
        }
        if (picking) ColorPickerPopup(initial = chosen ?: ink.withAlpha(255), recents = recents, onDismiss = { picking = false }, onPick = { onPick(it.withAlpha(255)) })
    }
}

/** One end's head: its [caption], and a segment for each head, drawn on a short line. */
@Composable
private fun HeadRow(caption: String, chosen: Head, atStart: Boolean, onPick: (Head) -> Unit) {
    val heads = Head.entries
    Row(Modifier.fillMaxWidth().height(50.dp).padding(start = PLATE_IN, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        PanelText(caption, Modifier.widthIn(min = 64.dp).padding(end = 10.dp))
        Box(Modifier.weight(1f)) { IconSegmented(heads.map { ShapeIcons.head(it, atStart) }, heads.map { stringResource(headLabel(it)) }, heads.indexOf(chosen)) { onPick(heads[it]) } }
    }
}

/** A star's points or a polygon's sides, a step at a time within what the kind can draw. */
@Composable
private fun CountRow(config: ShapeConfig, onChange: (Int) -> Unit) {
    val range = config.chip.kind.nRange ?: return
    val count = config.count.coerceIn(range.first, range.last)
    MenuRow(stringResource(countLabel(config.chip.kind.countKind))) {
        MenuStepper(
            "$count", stringResource(R.string.count_fewer), stringResource(R.string.count_more),
            canLess = count > range.first, canMore = count < range.last,
            onLess = { onChange(count - 1) }, onMore = { onChange(count + 1) },
        )
    }
}

@StringRes
private fun connectorPageLabel(page: ConnectorPage): Int =
    if (page.key == "uml") R.string.conn_page_uml else R.string.conn_page_connectors

@StringRes
internal fun connectorLabel(key: String): Int = when (key) {
    "conn_straight" -> R.string.conn_straight
    "conn_straight_arrow" -> R.string.conn_straight_arrow
    "conn_straight_both" -> R.string.conn_straight_both
    "conn_elbow" -> R.string.conn_elbow
    "conn_elbow_arrow" -> R.string.conn_elbow_arrow
    "conn_elbow_both" -> R.string.conn_elbow_both
    "conn_curved" -> R.string.conn_curved
    "conn_curved_arrow" -> R.string.conn_curved_arrow
    "conn_curved_both" -> R.string.conn_curved_both
    "conn_rounded" -> R.string.conn_rounded
    "conn_rounded_arrow" -> R.string.conn_rounded_arrow
    "conn_rounded_both" -> R.string.conn_rounded_both
    "uml_association" -> R.string.uml_association
    "uml_inheritance" -> R.string.uml_inheritance
    "uml_realization" -> R.string.uml_realization
    "uml_dependency" -> R.string.uml_dependency
    "uml_aggregation" -> R.string.uml_aggregation
    "uml_composition" -> R.string.uml_composition
    "uml_association_elbow" -> R.string.uml_association_elbow
    "uml_inheritance_elbow" -> R.string.uml_inheritance_elbow
    "uml_realization_elbow" -> R.string.uml_realization_elbow
    "uml_dependency_elbow" -> R.string.uml_dependency_elbow
    "uml_aggregation_elbow" -> R.string.uml_aggregation_elbow
    else -> R.string.uml_composition_elbow
}

@StringRes
private fun pageLabel(page: ShapePage): Int = when (page.key) {
    "flowchart" -> R.string.shape_page_flowchart
    "arrows" -> R.string.shape_page_arrows
    "solids_math" -> R.string.shape_page_solids_math
    else -> R.string.shape_page_basic
}

@StringRes
internal fun presetLabel(key: String): Int = when (key) {
    "line" -> R.string.shape_line
    "arrow" -> R.string.shape_arrow
    "rectangle" -> R.string.shape_rectangle
    "rounded_rect" -> R.string.shape_rounded_rect
    "square" -> R.string.shape_square
    "capsule" -> R.string.shape_capsule
    "ellipse" -> R.string.shape_ellipse
    "circle" -> R.string.shape_circle
    "triangle" -> R.string.shape_triangle
    "right_triangle" -> R.string.shape_right_triangle
    "diamond" -> R.string.shape_diamond
    "parallelogram" -> R.string.shape_parallelogram
    "trapezoid" -> R.string.shape_trapezoid
    "pentagon" -> R.string.shape_pentagon
    "hexagon" -> R.string.shape_hexagon
    "octagon" -> R.string.shape_octagon
    "star" -> R.string.shape_star
    "cross" -> R.string.shape_cross
    "heart" -> R.string.shape_heart
    "cloud" -> R.string.shape_cloud
    "ring" -> R.string.shape_ring
    "pie" -> R.string.shape_pie
    "arc" -> R.string.shape_arc
    ShapePresets.FREE_POLYGON -> R.string.shape_free_polygon
    "flow_process" -> R.string.shape_flow_process
    "flow_alt_process" -> R.string.shape_flow_alt_process
    "flow_decision" -> R.string.shape_flow_decision
    "flow_data" -> R.string.shape_flow_data
    "flow_terminator" -> R.string.shape_flow_terminator
    "flow_preparation" -> R.string.shape_flow_preparation
    "flow_predefined" -> R.string.shape_flow_predefined
    "flow_internal_storage" -> R.string.shape_flow_internal_storage
    "flow_document" -> R.string.shape_flow_document
    "flow_multidocument" -> R.string.shape_flow_multidocument
    "flow_manual_input" -> R.string.shape_flow_manual_input
    "flow_manual_operation" -> R.string.shape_flow_manual_operation
    "flow_connector" -> R.string.shape_flow_connector
    "flow_off_page" -> R.string.shape_flow_off_page
    "flow_database" -> R.string.shape_flow_database
    "flow_direct_access" -> R.string.shape_flow_direct_access
    "flow_display" -> R.string.shape_flow_display
    "flow_delay" -> R.string.shape_flow_delay
    "flow_stored_data" -> R.string.shape_flow_stored_data
    "flow_sort" -> R.string.shape_flow_sort
    "flow_merge" -> R.string.shape_flow_merge
    "flow_extract" -> R.string.shape_flow_extract
    "flow_summing" -> R.string.shape_flow_summing
    "flow_or" -> R.string.shape_flow_or
    "arrow_right" -> R.string.shape_arrow_right
    "arrow_left" -> R.string.shape_arrow_left
    "arrow_up" -> R.string.shape_arrow_up
    "arrow_down" -> R.string.shape_arrow_down
    "arrow_left_right" -> R.string.shape_arrow_left_right
    "arrow_up_down" -> R.string.shape_arrow_up_down
    "arrow_quad" -> R.string.shape_arrow_quad
    "arrow_bent" -> R.string.shape_arrow_bent
    "arrow_u_turn" -> R.string.shape_arrow_u_turn
    "arrow_chevron" -> R.string.shape_arrow_chevron
    "arrow_pentagon" -> R.string.shape_arrow_pentagon
    "arrow_notched" -> R.string.shape_arrow_notched
    "arrow_curved_right" -> R.string.shape_arrow_curved_right
    "arrow_curved_left" -> R.string.shape_arrow_curved_left
    "arrow_circular" -> R.string.shape_arrow_circular
    "arrow_striped" -> R.string.shape_arrow_striped
    "arrow_bent_up" -> R.string.shape_arrow_bent_up
    "arrow_left_up" -> R.string.shape_arrow_left_up
    "callout_rect" -> R.string.shape_callout_rect
    "callout_round" -> R.string.shape_callout_round
    "callout_oval" -> R.string.shape_callout_oval
    "callout_thought" -> R.string.shape_callout_thought
    "callout_line" -> R.string.shape_callout_line
    "burst" -> R.string.shape_burst
    "solid_cube" -> R.string.shape_solid_cube
    "solid_cylinder" -> R.string.shape_solid_cylinder
    "solid_cone" -> R.string.shape_solid_cone
    "solid_sphere" -> R.string.shape_solid_sphere
    "solid_pyramid" -> R.string.shape_solid_pyramid
    "solid_tetrahedron" -> R.string.shape_solid_tetrahedron
    "solid_tri_prism" -> R.string.shape_solid_tri_prism
    "solid_hex_prism" -> R.string.shape_solid_hex_prism
    "solid_frustum" -> R.string.shape_solid_frustum
    "solid_hemisphere" -> R.string.shape_solid_hemisphere
    "math_axes_2d" -> R.string.shape_math_axes_2d
    "math_axes_3d" -> R.string.shape_math_axes_3d
    "math_number_line" -> R.string.shape_math_number_line
    "math_grid" -> R.string.shape_math_grid
    "math_angle" -> R.string.shape_math_angle
    "math_right_angle" -> R.string.shape_math_right_angle
    "math_curly_brace" -> R.string.shape_math_curly_brace
    "math_square_bracket" -> R.string.shape_math_square_bracket
    "math_round_bracket" -> R.string.shape_math_round_bracket
    else -> R.string.shape_polygon
}

@StringRes
internal fun countLabel(kind: com.xnotes.core.shapes.CountKind): Int = when (kind) {
    com.xnotes.core.shapes.CountKind.SIDES -> R.string.caption_sides
    com.xnotes.core.shapes.CountKind.POINTS -> R.string.caption_points
    com.xnotes.core.shapes.CountKind.TICKS -> R.string.caption_ticks
    com.xnotes.core.shapes.CountKind.CELLS -> R.string.caption_cells
}

@StringRes
private fun headLabel(head: Head): Int = when (head) {
    Head.NONE -> R.string.head_none
    Head.OPEN -> R.string.head_open
    Head.FILLED -> R.string.head_filled
    Head.HOLLOW_TRIANGLE -> R.string.head_hollow_triangle
    Head.FILLED_DIAMOND -> R.string.head_filled_diamond
    Head.HOLLOW_DIAMOND -> R.string.head_hollow_diamond
}

private const val MENU_WIDTH = 368

/** A chip, and the gap between two: six of them and their gaps fill the plate. */
private const val CHIP = 46
private const val GAP = 8

/** How far a swipe over the chips has to go to turn to the next family, in dp. */
private const val SWIPE = 40
