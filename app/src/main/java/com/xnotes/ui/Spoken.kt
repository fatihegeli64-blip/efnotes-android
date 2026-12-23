package com.xnotes.ui

import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.xnotes.core.model.Rgba

/*
 * Efnotes: what a screen reader is told of the controls that only show themselves: a colour by its word, the
 * one in use as selected, and a row with a switch as one switch with the row's name.
 */

/** [c] in a word, as the library names the colours files are marked with. */
@Composable
internal fun colourWord(c: Rgba): String = hueName(rememberExplorerWords(), c)

/** A round of [colour] and nothing else: says which colour it is, and whether it is the one in use. */
@Composable
internal fun Modifier.saysColour(colour: Color, on: Boolean): Modifier {
    val word = colourWord(Rgba.fromArgb(colour.toArgb()))
    return semantics {
        contentDescription = word
        selected = on
    }
}

/** Says of a button that its tool is armed or its panel open; of one that is not, nothing. */
internal fun Modifier.marked(on: Boolean): Modifier = if (on) semantics { selected = true } else this

/** The whole row flips its [RowSwitch]. */
internal fun Modifier.switches(on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit): Modifier =
    toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange)

/** The switch at the end of a row that [switches]: it shows how the row stands and takes no touch of its own. */
@Composable
internal fun RowSwitch(on: Boolean, enabled: Boolean = true) =
    Switch(checked = on, onCheckedChange = null, enabled = enabled, modifier = Modifier.minimumInteractiveComponentSize())
