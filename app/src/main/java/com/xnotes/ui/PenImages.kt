package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.theme.toComposeColor
import com.xnotes.core.tools.Tool

/**
 * Efnotes: the stroke tools and the eraser are shown on a horizontal bar as real pen pictures
 * (res/drawable-nodpi/pen_*.png, tip up), not line icons. Value: picture, its pixel width and height.
 */
internal data class PenImage(val res: Int, val w: Int, val h: Int)

internal val PEN_IMAGES: Map<Tool, PenImage> = mapOf(
    Tool.PEN to PenImage(R.drawable.pen_ballpoint, 48, 240),
    Tool.CALLIGRAPHY to PenImage(R.drawable.pen_fountain, 55, 240),
    Tool.DASHED to PenImage(R.drawable.pen_pencil, 39, 240),
    Tool.SPEED to PenImage(R.drawable.pen_fine, 47, 240),
    Tool.TAPER to PenImage(R.drawable.pen_marker, 57, 240),
    Tool.HIGHLIGHTER to PenImage(R.drawable.pen_highlighter, 60, 240),
    Tool.ERASER to PenImage(R.drawable.pen_eraser, 67, 238),
)

/** Efnotes' names for the pens, shown as the pen menu's title. */
internal val PEN_NAMES: Map<Tool, Int> = mapOf(
    Tool.PEN to R.string.pen_name_ballpoint,
    Tool.CALLIGRAPHY to R.string.pen_name_fountain,
    Tool.DASHED to R.string.pen_name_pencil,
    Tool.SPEED to R.string.pen_name_fine,
    Tool.TAPER to R.string.pen_name_marker,
)

/** Efnotes' pen colours, in its palette's order: the grid a pen's menu opens on. */
internal val EFNOTES_INKS: List<com.xnotes.core.model.Rgba> = listOf(
    0x2B2B2E, 0x2742C4, 0xD9452F, 0x7A4A33, 0x7B3FE4, 0x3B8FD9,
    0x2E9E5B, 0xF2C522, 0xF28A2E, 0xE8436A, 0x6B7A8C,
).map { com.xnotes.core.model.Rgba((it shr 16) and 255, (it shr 8) and 255, it and 255, 255) }

/**
 * Efnotes: a pen's colours as round swatches, six to a row, the last one a rainbow that opens the
 * full picker. [selected] gets a ring; a pick goes to [onPick].
 */
@androidx.compose.runtime.Composable
internal fun EfnotesInkGrid(
    selected: com.xnotes.core.model.Rgba?,
    recents: List<com.xnotes.core.model.Rgba>,
    onPick: (com.xnotes.core.model.Rgba) -> Unit,
) {
    var pickerOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val ring = com.xnotes.ui.theme.LocalPalette.current.accent.toComposeColor()
    val cells = EFNOTES_INKS.map<com.xnotes.core.model.Rgba, com.xnotes.core.model.Rgba?> { it } + null
    androidx.compose.foundation.layout.Column(
        androidx.compose.ui.Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        cells.chunked(6).forEach { row ->
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                row.forEach { c ->
                    val on = c != null && selected != null && c.r == selected.r && c.g == selected.g && c.b == selected.b
                    val custom = c == null && selected != null && EFNOTES_INKS.none { it.r == selected.r && it.g == selected.g && it.b == selected.b }
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier
                            .size(36.dp)
                            .border(if (on || custom) 2.dp else 0.dp, if (on || custom) ring else androidx.compose.ui.graphics.Color.Transparent, androidx.compose.foundation.shape.CircleShape)
                            .padding(4.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(
                                if (c != null) androidx.compose.ui.graphics.SolidColor(c.toComposeColor())
                                else androidx.compose.ui.graphics.Brush.sweepGradient(
                                    listOf(
                                        androidx.compose.ui.graphics.Color.Red, androidx.compose.ui.graphics.Color.Yellow,
                                        androidx.compose.ui.graphics.Color.Green, androidx.compose.ui.graphics.Color.Cyan,
                                        androidx.compose.ui.graphics.Color.Blue, androidx.compose.ui.graphics.Color.Magenta,
                                        androidx.compose.ui.graphics.Color.Red,
                                    ),
                                ),
                            )
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { if (c != null) onPick(c) else pickerOpen = true },
                    )
                }
            }
        }
    }
    if (pickerOpen) ColorPickerPopup(initial = selected, recents = recents, onDismiss = { pickerOpen = false }, onPick = { onPick(it); pickerOpen = false })
}

/** The chip at a pen menu's title that shows or hides the rest of its settings, as in Efnotes. */
@androidx.compose.runtime.Composable
internal fun SettingsChip(open: Boolean, onClick: () -> Unit) {
    val palette = com.xnotes.ui.theme.LocalPalette.current
    val bg = if (open) palette.accent.toComposeColor() else palette.selectionBackground.toComposeColor().copy(alpha = 0.5f)
    val fg = if (open) androidx.compose.ui.graphics.Color.White else palette.accent.toComposeColor()
    androidx.compose.foundation.layout.Row(
        androidx.compose.ui.Modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
            .background(bg)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Text(
            androidx.compose.ui.res.stringResource(R.string.toolbar_settings_chip),
            color = fg,
            fontSize = 13.sp,
        )
    }
}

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

