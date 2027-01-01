package com.xnotes.ui

import android.content.Context
import android.content.Intent
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.max
import kotlin.math.min

/**
 * Efnotes: says that a document could not be saved, over the library and the page alike, for as long as
 * it is so. It never goes by itself while edits hang on it, but a tap on it folds it to a word, out of
 * the way of the pen.
 */
@Composable
internal fun BoxScope.UnsavedNotice(editor: Editor) {
    val unsaved = editor.unsaved.lastOrNull() ?: return
    val context = LocalContext.current
    // Clear of the messages, the zoom and a bar at the foot.
    UnsavedPill(unsaved.name, unsaved.full, Modifier.align(Alignment.BottomCenter).padding(start = 20.dp, end = 20.dp, bottom = 76.dp)) {
        if (unsaved.full) freeUpSpace(context) else editor.retryUnsaved()
    }
}

@Composable
internal fun UnsavedPill(name: String, full: Boolean, modifier: Modifier = Modifier, onHelp: () -> Unit) {
    val palette = LocalPalette.current
    var folded by remember { mutableStateOf(false) }
    val danger = palette.danger.toComposeColor()
    val shape = MaterialTheme.shapes.large
    Row(
        modifier
            .widthIn(max = 680.dp)
            .floats(shape, 12.dp)
            .clip(shape)
            .background(palette.sheet.toComposeColor())
            .semantics { liveRegion = LiveRegionMode.Polite }
            .clickable { folded = !folded }
            .heightIn(min = if (folded) 52.dp else 72.dp)
            .padding(start = 18.dp, end = if (folded) 18.dp else 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(XnotesIcons.alert, contentDescription = null, tint = danger, modifier = Modifier.size(26.dp))
        if (folded) {
            PanelText(stringResource(R.string.unsaved_short), color = danger, weight = FontWeight.SemiBold)
            return@Row
        }
        Column(Modifier.weight(1f)) {
            PanelText(stringResource(R.string.unsaved_named, name), weight = FontWeight.SemiBold)
            PanelText(stringResource(if (full) R.string.unsaved_full else R.string.unsaved_other), size = CAPTION_TEXT.value, color = palette.textDim.toComposeColor(), maxLines = 4)
        }
        Capsule(stringResource(if (full) R.string.free_up_space else R.string.try_again), kind = CapsuleKind.CHOICE, size = 16f, onClick = onHelp)
    }
}

/** Android's own page for making room, or its storage settings where it has none. */
private fun freeUpSpace(context: Context) {
    for (action in listOf(StorageManager.ACTION_MANAGE_STORAGE, Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) {
        if (runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}
