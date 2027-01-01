package com.xnotes.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.BoxStyle
import com.xnotes.core.model.Rgba
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/** The fill a box takes when one is first turned on: a sticky note's yellow. */
private val FIRST_FILL = Rgba(255, 241, 150, 255)

/** The thickness a border takes when its colour is picked while it has none. */
private const val FIRST_BORDER = 1.5

/**
 * A card of a text box's frame: fill and border, each a switch with its colour under it, then border
 * thickness and corner roundness. [onChange] hears every move; its flag is true while a slider is still dragged.
 */
@Composable
internal fun BoxStyleCard(style: BoxStyle, recents: List<Rgba>, onChange: (BoxStyle, preview: Boolean) -> Unit) {
    val ink = LocalPalette.current.text
    var keptFill by remember { mutableStateOf(style.fill ?: FIRST_FILL) }
    MenuCard(buildList<MenuGroup> {
        // Each is there or not, and has its colour below while it is.
        add { MenuSwitch(stringResource(R.string.box_fill), style.fill != null) { onChange(style.copy(fill = if (it) keptFill else null), false) } }
        style.fill?.let { fill ->
            add { BoxColourRow(stringResource(R.string.box_fill_colour), fill, recents) { keptFill = it; onChange(style.copy(fill = it), false) } }
        }
        add {
            MenuSwitch(stringResource(R.string.box_border), style.outlined) {
                onChange(if (it) style.copy(border = style.border ?: ink, borderWidth = if (style.borderWidth > 0.0) style.borderWidth else FIRST_BORDER) else style.copy(border = null), false)
            }
        }
        add {
            // A colour with no thickness would show nothing, so a pick brings a thin line.
            BoxColourRow(stringResource(R.string.box_border_colour), style.border ?: ink, recents) {
                onChange(style.copy(border = it, borderWidth = if (style.borderWidth > 0.0) style.borderWidth else FIRST_BORDER), false)
            }
        }
        add {
            MenuSlider(
                stringResource(R.string.box_thickness), style.borderWidth.toFloat(), 0f..BoxStyle.MAX_BORDER.toFloat(),
                onChangeFinished = { onChange(style, false) },
            ) { onChange(style.copy(borderWidth = it.toDouble()), true) }
        }
        add {
            MenuSlider(
                stringResource(R.string.box_corners), style.corner.toFloat(), 0f..BoxStyle.MAX_CORNER.toFloat(),
                step = 1f, onChangeFinished = { onChange(style, false) },
            ) { onChange(style.copy(corner = it.toDouble()), true) }
        }
    })
}

/** A [label] with its colour at the row's end, which opens every other. */
@Composable
private fun BoxColourRow(label: String, colour: Rgba, recents: List<Rgba>, onPick: (Rgba) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val says = stringResource(R.string.material_custom_colour)
    MenuRow(label) {
        Box {
            Box(Modifier.size(40.dp).clip(CircleShape).semantics { contentDescription = says }.clickable(role = Role.Button) { open = true }, contentAlignment = Alignment.Center) {
                ColourWell(colour.toComposeColor())
            }
            if (open) ColorPickerPopup(colour, recents, onDismiss = { open = false }, onPick = onPick)
        }
    }
}

/**
 * The Text box tool's popup (re-tap the armed tool): what a new box starts as. Font, size and
 * text colour (Auto follows the theme), then its frame, which is off until set. App-wide, and
 * never changed by styling a box.
 */
@Composable
internal fun TextBoxConfigPopup(editor: Editor, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    val d = editor.boxDefaults
    ToolMenu(
        stringResource(R.string.tool_text_box), onDismiss,
        action = { AccentWord(stringResource(R.string.reset)) { editor.saveBoxDefaults(editor.factoryBox) } },
    ) {
        MenuCard(buildList<MenuGroup> {
            add { MenuRow(stringResource(R.string.font)) { FaceDropdown(d.face) { editor.saveBoxDefaults(d.copy(face = it)) } } }
            add {
                MenuRow(stringResource(R.string.size_pt)) {
                    SpinField(d.sizePt, min = 6.0, max = 96.0, Modifier) { editor.saveBoxDefaults(d.copy(sizePt = it)) }
                }
            }
            add {
                MenuRow(stringResource(R.string.colour)) {
                    ColorOrNone(stringResource(R.string.auto), d.color, palette.text, onChange = { editor.saveBoxDefaults(d.copy(color = it)) }) { dismiss, pick ->
                        ColorPickerPopup(d.color ?: palette.text, editor.recentColors, dismiss, pick)
                    }
                }
            }
        })
        BoxStyleCard(d.box, editor.recentColors) { style, _ -> editor.saveBoxDefaults(d.copy(box = style)) }
        PanelText(
            stringResource(R.string.box_defaults_hint), Modifier.padding(start = PLATE_IN, end = PLATE_IN, bottom = 6.dp),
            size = 13f, color = palette.textDim.toComposeColor(), maxLines = 3,
        )
    }
}

/** "Box style" on a selected text box: the same frame controls, applied live to that box. */
@Composable
internal fun BoxStylePopup(host: SelectionMenuHost, onDismiss: () -> Unit) {
    val box = host.selectedTextBox() ?: return
    var style by remember { mutableStateOf(box.box) }
    // Closing settles whatever a slider left as a preview.
    val close = {
        host.setSelectedBoxStyle(style, preview = false)
        onDismiss()
    }
    ToolMenu(stringResource(R.string.box_style), close, focusable = false) {
        BoxStyleCard(style, host.hostRecentColors) { next, preview ->
            style = next
            host.setSelectedBoxStyle(next, preview)
        }
    }
}
