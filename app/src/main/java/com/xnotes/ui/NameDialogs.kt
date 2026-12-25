package com.xnotes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba

/**
 * A small modal that asks for a single name, used for new notes, new folders, renames, and
 * naming a pending import. Pre-fills [initial] (fully selected so typing replaces it), confirms
 * on the keyboard's Done action or hardware Enter, and dismisses on Cancel, the scrim, or Esc.
 * When [allowEmpty] is false the confirm button stays disabled until something is typed; a
 * non-null [error] shows under the field and keeps the dialog open after a failed operation.
 * What is being named stands beside the field as its [picture], and [below] holds what else is chosen.
 */
@Composable
internal fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    placeholder: String? = null,
    allowEmpty: Boolean,
    error: String? = null,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    /** A second way to confirm, beside [confirmLabel], for a name that can be put to two uses. */
    secondLabel: String? = null,
    onSecond: (String) -> Unit = {},
    picture: (@Composable () -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
) {
    var text by remember { mutableStateOf(TextFieldValue(initial, selection = TextRange(0, initial.length))) }
    val confirm = {
        val n = text.text.trim()
        // With two ways to confirm, the keyboard's Done picks neither: the choice is the user's to make.
        if (secondLabel == null && (allowEmpty || n.isNotEmpty())) onConfirm(n)
    }
    SheetDialog(
        title = title,
        onDismiss = onDismiss,
        foot = {
            val ready = allowEmpty || text.text.isNotBlank()
            if (secondLabel != null) {
                DialogButtons {
                    DialogButton(secondLabel, ButtonKind.CHOICE, ready) { onSecond(text.text.trim()) }
                    DialogButton(confirmLabel, ButtonKind.CHOICE, ready) { onConfirm(text.text.trim()) }
                }
                SheetButton(stringResource(R.string.cancel), Modifier.fillMaxWidth(), onClick = onDismiss)
            } else ConfirmButtons(confirmLabel, onDismiss, enabled = ready) { onConfirm(text.text.trim()) }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (picture != null) Box(Modifier.padding(start = 4.dp)) { picture() }
            Box(Modifier.weight(1f)) {
                DialogField(text, { text = it }, placeholder = placeholder, error = error, autoFocus = true, onDone = confirm, onEscape = onDismiss)
            }
        }
        below?.invoke(this)
    }
}

/** Names and colours a folder about to be made. */
@Composable
internal fun NewFolderDialog(error: String?, onConfirm: (name: String, color: Rgba?) -> Unit, onDismiss: () -> Unit) {
    var color by remember { mutableStateOf<Rgba?>(null) }
    NameDialog(
        title = stringResource(R.string.new_folder),
        initial = "",
        confirmLabel = stringResource(R.string.create),
        placeholder = stringResource(R.string.folder_name),
        allowEmpty = false,
        error = error,
        onConfirm = { onConfirm(it, color) },
        onDismiss = onDismiss,
        picture = { FolderPicture(color, 58.dp) },
    ) { PanelCard(padding = PaddingValues(6.dp)) { FolderColours(color, 6) { color = it } } }
}

/** Renames [e], shown beside its name as it stands on the shelf; [onConfirm] gets the name without a file's suffix. */
@Composable
internal fun RenameDialog(b: ExplorerBody, e: BrowseEntry, onConfirm: (String) -> Unit, onDismiss: () -> Unit) = NameDialog(
    title = stringResource(if (e.isDir) R.string.rename_folder else R.string.rename_note),
    initial = entryLabel(e),
    confirmLabel = stringResource(R.string.save),
    allowEmpty = false,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
    picture = { if (e.isDir) FolderPicture(e.color, 58.dp) else FileCover(b, e, Modifier.size(52.dp, 73.dp)) },
)
