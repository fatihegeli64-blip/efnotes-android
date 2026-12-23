package com.xnotes.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/** Settings over the note, from the tray: the same window as over the library, below the tabs ([top]), so the note stays as it was. */
@Composable
internal fun PreferencesSheet(
    editor: Editor,
    top: Dp,
    onImportCodeTheme: () -> Unit,
    onImportFont: () -> Unit,
    onBackup: (export: Boolean) -> Unit,
    onOpenSync: () -> Unit,
) {
    val tray = editor.tray
    val close = { tray.preferencesOpen = false }
    // Leaving for Home takes the window with it rather than leaving it to come back on its own.
    DisposableEffect(Unit) { onDispose { tray.preferencesOpen = false } }
    Box(Modifier.fillMaxSize().padding(top = top)) {
        FloatWindow(tray.preferencesOpen, close) {
            PreferencesPane(editor, close, onImportCodeTheme, onImportFont, onBackup, onOpenSync = { close(); onOpenSync() })
        }
    }
}
