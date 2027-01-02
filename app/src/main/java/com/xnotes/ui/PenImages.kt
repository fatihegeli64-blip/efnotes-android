package com.xnotes.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.tools.Tool
import com.xnotes.settings.InkSet
import com.xnotes.settings.PenLook
import com.xnotes.ui.theme.toComposeColor

/**
 * Efnotes: the stroke tools and the eraser are shown on a horizontal bar as real pen pictures
 * (res/drawable-nodpi/pen_*.png, tip up), not line icons. Value: picture, its pixel width and height.
 */
internal data class PenImage(val res: Int, val w: Int, val h: Int)

internal val PEN_IMAGES: Map<Tool, PenImage> = mapOf(
    Tool.PEN to PenImage(R.drawable.pen_ballpoint, 48, 240),
    Tool.CALLIGRAPHY to PenImage(R.drawable.pen_fountain, 55, 240),
    Tool.PENCIL to PenImage(R.drawable.pen_pencil, 39, 240),
    Tool.DASHED to PenImage(R.drawable.pen_dashed, 48, 240),
    Tool.SPEED to PenImage(R.drawable.pen_fine, 47, 240),
    Tool.TAPER to PenImage(R.drawable.pen_marker, 57, 240),
    Tool.HIGHLIGHTER to PenImage(R.drawable.pen_highlighter, 60, 240),
    Tool.ERASER to PenImage(R.drawable.pen_eraser, 66, 240),
)

/** The same pens in their other colours; each picture stands just as its own in [PEN_IMAGES] does. */
private val PEN_LOOKS: Map<PenLook, Map<Tool, Int>> = mapOf(
    PenLook.PASTEL to mapOf(
        Tool.PEN to R.drawable.pen_pastel_ballpoint,
        Tool.CALLIGRAPHY to R.drawable.pen_pastel_fountain,
        Tool.PENCIL to R.drawable.pen_pastel_pencil,
        Tool.DASHED to R.drawable.pen_pastel_dashed,
        Tool.SPEED to R.drawable.pen_pastel_fine,
        Tool.TAPER to R.drawable.pen_pastel_marker,
        Tool.HIGHLIGHTER to R.drawable.pen_pastel_highlighter,
        Tool.ERASER to R.drawable.pen_pastel_eraser,
    ),
    PenLook.ROSE to mapOf(
        Tool.PEN to R.drawable.pen_rose_ballpoint,
        Tool.CALLIGRAPHY to R.drawable.pen_rose_fountain,
        Tool.PENCIL to R.drawable.pen_rose_pencil,
        Tool.DASHED to R.drawable.pen_rose_dashed,
        Tool.SPEED to R.drawable.pen_rose_fine,
        Tool.TAPER to R.drawable.pen_rose_marker,
        Tool.HIGHLIGHTER to R.drawable.pen_rose_highlighter,
        Tool.ERASER to R.drawable.pen_rose_eraser,
    ),
    PenLook.SEA to mapOf(
        Tool.PEN to R.drawable.pen_sea_ballpoint,
        Tool.CALLIGRAPHY to R.drawable.pen_sea_fountain,
        Tool.PENCIL to R.drawable.pen_sea_pencil,
        Tool.DASHED to R.drawable.pen_sea_dashed,
        Tool.SPEED to R.drawable.pen_sea_fine,
        Tool.TAPER to R.drawable.pen_sea_marker,
        Tool.HIGHLIGHTER to R.drawable.pen_sea_highlighter,
        Tool.ERASER to R.drawable.pen_sea_eraser,
    ),
    PenLook.WOOD to mapOf(
        Tool.PEN to R.drawable.pen_wood_ballpoint,
        Tool.CALLIGRAPHY to R.drawable.pen_wood_fountain,
        Tool.PENCIL to R.drawable.pen_wood_pencil,
        Tool.DASHED to R.drawable.pen_wood_dashed,
        Tool.SPEED to R.drawable.pen_wood_fine,
        Tool.TAPER to R.drawable.pen_wood_marker,
        Tool.HIGHLIGHTER to R.drawable.pen_wood_highlighter,
        Tool.ERASER to R.drawable.pen_wood_eraser,
    ),
    PenLook.BLACK to mapOf(
        Tool.PEN to R.drawable.pen_black_ballpoint,
        Tool.CALLIGRAPHY to R.drawable.pen_black_fountain,
        Tool.PENCIL to R.drawable.pen_black_pencil,
        Tool.DASHED to R.drawable.pen_black_dashed,
        Tool.SPEED to R.drawable.pen_black_fine,
        Tool.TAPER to R.drawable.pen_black_marker,
        Tool.HIGHLIGHTER to R.drawable.pen_black_highlighter,
        Tool.ERASER to R.drawable.pen_black_eraser,
    ),
)

/** What [tool] looks like in a bar whose pens have [look]; null for a tool that is an icon. */
internal fun penImage(tool: Tool, look: PenLook): PenImage? {
    val image = PEN_IMAGES[tool] ?: return null
    return PEN_LOOKS[look]?.get(tool)?.let { image.copy(res = it) } ?: image
}

/** The same in the bar as it is set up. */
@Composable
internal fun penImage(tool: Tool): PenImage? = penImage(tool, LocalToolbarLook.current.pens)

/** Efnotes' names for the pens, shown as the pen menu's title. */
internal val PEN_NAMES: Map<Tool, Int> = mapOf(
    Tool.PEN to R.string.pen_name_ballpoint,
    Tool.CALLIGRAPHY to R.string.pen_name_fountain,
    Tool.PENCIL to R.string.pen_name_pencil,
    Tool.DASHED to R.string.pen_name_dashed,
    Tool.SPEED to R.string.pen_name_fine,
    Tool.TAPER to R.string.pen_name_marker,
)

/** Efnotes' own pen colours, in its palette's order. */
internal val EFNOTES_INKS: List<Rgba> = InkSet.CLASSIC.colours

/** The colours a pen's menu opens on, as Preferences have them; provided once above both panes. */
internal val LocalInks = compositionLocalOf { EFNOTES_INKS }

/**
 * Efnotes: a pen's colours as round swatches, [across] to a row, the last one a rainbow that opens the
 * full picker, which stays up while the colour is tried out. [selected] wears a ring of itself; a pick goes to
 * [onPick], and the colour the picker is left on to [onKeep], for the recents.
 */
@Composable
internal fun EfnotesInkGrid(
    selected: Rgba?,
    recents: List<Rgba>,
    inks: List<Rgba> = LocalInks.current,
    onKeep: (Rgba) -> Unit = {},
    across: Int = 6,
    onPick: (Rgba) -> Unit,
) {
    var pickerOpen by remember { mutableStateOf(false) }
    val own = stringResource(R.string.material_custom_colour)
    fun same(c: Rgba) = selected != null && c.r == selected.r && c.g == selected.g && c.b == selected.b
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp)) {
        (inks.map<Rgba, Rgba?> { it } + null).chunked(across).forEach { row ->
            Row {
                row.forEach { c ->
                    val on = if (c != null) same(c) else selected != null && inks.none(::same)
                    Box(Modifier.weight(1f).height(42.dp), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .then(if (c != null) Modifier.saysColour(c.toComposeColor(), on) else Modifier.semantics { contentDescription = own; this.selected = on })
                                .clickable(role = Role.Button) { if (c != null) onPick(c) else pickerOpen = true },
                            contentAlignment = Alignment.Center,
                        ) { if (c != null) ColourDot(c.toComposeColor(), on) else RainbowDot(if (on) selected?.toComposeColor() else null) }
                    }
                }
            }
        }
    }
    if (pickerOpen) {
        var kept by remember { mutableStateOf<Rgba?>(null) }
        ColorPickerPopup(selected, recents, onDismiss = { pickerOpen = false; kept?.let(onKeep) }, onPick = { kept = it; onPick(it) })
    }
}

/** The word at a pen menu's title that shows or hides the rest of its settings, as in Efnotes. */
@Composable
internal fun SettingsChip(open: Boolean, onClick: () -> Unit) = AccentWord(stringResource(R.string.toolbar_settings_chip), Modifier.marked(open), onClick = onClick)

/** Efnotes: the short name written under a tool's icon on a horizontal bar. */
internal val TOOL_SHORT_LABEL: Map<Tool, Int> = mapOf(
    Tool.PAN to R.string.lbl_pan,
    Tool.SELECT to R.string.lbl_select,
    Tool.LASSO to R.string.lbl_lasso,
    Tool.SCREENSHOT to R.string.lbl_screenshot,
    Tool.TAPE to R.string.lbl_tape,
    Tool.INSERT_SPACE to R.string.lbl_insert_space,
    Tool.SHAPE to R.string.tool_shape,
    Tool.TEXT to R.string.tool_text,
    Tool.TEXT_BOX to R.string.lbl_text_box,
    Tool.MARKUP to R.string.lbl_markup,
)

