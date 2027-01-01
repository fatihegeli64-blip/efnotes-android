package com.xnotes.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.pal.FontFace
import com.xnotes.core.text.FlowDefaults
import com.xnotes.core.text.FlowMargins
import kotlin.math.roundToInt

/**
 * The inline text tool's config popup (re-tap the armed tool): the flow's page
 * margins as millimetre spinfields, plus the document's default face, size and
 * colour (Auto = follow the theme). Changes apply immediately (live reflow) and
 * are not undoable, matching the page-style precedent. Like the styles popup,
 * the config can be saved as the default stamped onto new notes, or Reset.
 * Markdown shortcuts and Slash commands sit apart from all that: they are app
 * preferences, so neither Reset nor the new-note default touches them.
 */
@Composable
internal fun TextToolConfigPopup(editor: Editor, onDismiss: () -> Unit) {
    var config by remember { mutableStateOf(editor.flowConfigValue()) }
    // The new-note row shows once the config differs from the saved default and
    // stays for the popup session; an all-default config hides it (see StylesPopup).
    var showNewNoteRow by remember { mutableStateOf(editor.flowConfigValue() != editor.newNoteFlow) }

    fun apply(next: FlowDefaults) {
        config = next
        editor.setFlowConfig(next)
        if (next != editor.newNoteFlow) showNewNoteRow = true
    }

    ToolMenu(
        stringResource(R.string.tool_text), onDismiss,
        action = { AccentWord(stringResource(R.string.reset)) { apply(editor.factoryFlow) } },
    ) {
        MenuCard(buildList<MenuGroup> {
            add { MenuRow(stringResource(R.string.font)) { FaceDropdown(config.face) { apply(config.copy(face = it)) } } }
            add { MenuRow(stringResource(R.string.mono_font)) { FaceDropdown(config.monoFace, monoOnly = true) { apply(config.copy(monoFace = it)) } } }
            add {
                MenuRow(stringResource(R.string.size_pt)) {
                    SpinField(config.sizePt, min = 6.0, max = 96.0, Modifier) { apply(config.copy(sizePt = it)) }
                }
            }
            add {
                MenuRow(stringResource(R.string.colour)) {
                    ColorOrNone(stringResource(R.string.auto), config.color, editor.flowDefaultColor(), onChange = { apply(config.copy(color = it)) }) { d, p ->
                        ColorPickerPopup(config.color ?: editor.flowDefaultColor(), editor.recentColors, d, p)
                    }
                }
            }
        })
        PanelCaption(stringResource(R.string.margins_mm))
        val m = config.margins
        MenuCard(buildList<MenuGroup> {
            add { MenuRow(stringResource(R.string.edge_left)) { SpinField(m.leftMm, FlowMargins.MIN_MM, FlowMargins.MAX_MM) { apply(config.copy(margins = m.copy(leftMm = it))) } } }
            add { MenuRow(stringResource(R.string.edge_right)) { SpinField(m.rightMm, FlowMargins.MIN_MM, FlowMargins.MAX_MM) { apply(config.copy(margins = m.copy(rightMm = it))) } } }
            add { MenuRow(stringResource(R.string.edge_top)) { SpinField(m.topMm, FlowMargins.MIN_MM, FlowMargins.MAX_MM) { apply(config.copy(margins = m.copy(topMm = it))) } } }
            add { MenuRow(stringResource(R.string.edge_bottom)) { SpinField(m.bottomMm, FlowMargins.MIN_MM, FlowMargins.MAX_MM) { apply(config.copy(margins = m.copy(bottomMm = it))) } } }
        })
        if (showNewNoteRow && config != editor.factoryFlow) {
            MenuCard(buildList<MenuGroup> {
                add {
                    MenuSwitch(
                        stringResource(R.string.text_default_for_new_notes),
                        checked = editor.newNoteFlow != editor.factoryFlow && config == editor.newNoteFlow,
                    ) { on -> editor.saveNewNoteFlow(if (on) config else editor.factoryFlow) }
                }
            })
        }
    }
}

/** A row's font, which opens the list of them. */
@Composable
internal fun FaceDropdown(current: FontFace, monoOnly: Boolean = false, onPick: (FontFace) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.widthIn(max = 190.dp).height(40.dp).clip(MaterialTheme.shapes.small).clickable(role = Role.DropdownList) { open = true }.padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { PickedValue(fontLabel(current)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            FontMenuItems(current = current, monoOnly = monoOnly) {
                if (it != null) onPick(it)
                open = false
            }
        }
    }
}

/** A whole number stepped by 1 inside [min]..[max]. */
@Composable
internal fun SpinField(value: Double, min: Double, max: Double, modifier: Modifier = Modifier, onChange: (Double) -> Unit) {
    MenuStepper(
        value.roundToInt().toString(), stringResource(R.string.decrease), stringResource(R.string.increase), modifier,
        canLess = value > min, canMore = value < max,
        onLess = { onChange((value - 1.0).coerceIn(min, max)) }, onMore = { onChange((value + 1.0).coerceIn(min, max)) },
    )
}
