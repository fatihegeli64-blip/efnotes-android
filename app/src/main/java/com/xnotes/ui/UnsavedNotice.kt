package com.xnotes.ui

import android.content.Context
import android.content.Intent
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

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
    UnsavedPill(unsaved.name, unsaved.full, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 76.dp)) {
        if (unsaved.full) freeUpSpace(context) else editor.retryUnsaved()
    }
}

@Composable
internal fun UnsavedPill(name: String, full: Boolean, modifier: Modifier = Modifier, onHelp: () -> Unit) {
    val palette = LocalPalette.current
    var folded by remember { mutableStateOf(false) }
    val danger = palette.danger.toComposeColor()
    Row(
        modifier
            .widthIn(max = 520.dp)
            .barPill()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .clickable { folded = !folded }
            .heightIn(min = 44.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(XnotesIcons.alert, contentDescription = null, tint = danger, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        if (folded) {
            Text(stringResource(R.string.unsaved_short), color = danger, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            return@Row
        }
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                stringResource(R.string.unsaved_named, name),
                color = palette.text.toComposeColor(), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(if (full) R.string.unsaved_full else R.string.unsaved_other),
                color = palette.textDim.toComposeColor(), fontSize = 12.5.sp, lineHeight = 17.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        SheetButton(stringResource(if (full) R.string.free_up_space else R.string.try_again), kind = ButtonKind.CONFIRM, onClick = onHelp)
    }
}

/** Android's own page for making room, or its storage settings where it has none. */
private fun freeUpSpace(context: Context) {
    for (action in listOf(StorageManager.ACTION_MANAGE_STORAGE, Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) {
        if (runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}
