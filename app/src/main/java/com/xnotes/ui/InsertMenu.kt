package com.xnotes.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons

/** One of the Insert menu's ways to bring a picture in. */
class InsertRow(val icon: ImageVector, val label: String, val onPick: () -> Unit)

/**
 * The Insert button, the same on both bars: one menu, the ways to put a picture down as tiles, [page] in a card
 * where a picture can become one, and sound in another. A note offers more [tiles] than a canvas does.
 * While this pane records, or a recording's player is open in it, that chip sits beside the button,
 * which stays.
 */
@Composable
internal fun InsertButton(
    owner: AudioHost,
    tiles: List<InsertRow>,
    page: InsertRow? = null,
    onAudioFromFile: () -> Unit,
    onRecord: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val recording = AudioRecording.session
    Box {
        ToolbarIcon(XnotesIcons.paperclip, stringResource(R.string.insert), active = expanded, label = stringResource(R.string.insert)) { expanded = true }
        TileMenu(expanded, { expanded = false }, 252.dp) {
            TileRow { for (tile in tiles) IconTile(tile.label, tile.icon) { expanded = false; tile.onPick() } }
            if (page != null) PanelCard(padding = PaddingValues(0.dp)) { CardRow(page.label, page.icon) { expanded = false; page.onPick() } }
            PanelCard(padding = PaddingValues(0.dp)) {
                // One recording at a time, so while one runs, here or in the other pane, this says where.
                CardRow(
                    stringResource(R.string.record_audio), XnotesIcons.mic,
                    enabled = recording == null,
                    note = when {
                        recording == null -> null
                        recording.owner === owner -> stringResource(R.string.recording_in_progress)
                        else -> stringResource(R.string.recording_other_pane)
                    },
                ) { expanded = false; onRecord() }
                CardRow(stringResource(R.string.audio_from_file), XnotesIcons.music) { expanded = false; onAudioFromFile() }
            }
        }
    }
    val playback = AudioPlayback.session
    when {
        recording != null && recording.owner === owner -> RecordingChip(recording)
        playback != null && playback.owner === owner -> PlaybackChip(playback)
    }
}

/** A row of a sound chip's menu. */
@Composable
internal fun InsertMenuRow(icon: ImageVector, label: String, color: androidx.compose.ui.graphics.Color? = null, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, color = color ?: androidx.compose.ui.graphics.Color.Unspecified) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = color ?: androidx.compose.material3.LocalContentColor.current, modifier = Modifier.size(MENU_ICON)) },
        onClick = onClick,
    )
}
