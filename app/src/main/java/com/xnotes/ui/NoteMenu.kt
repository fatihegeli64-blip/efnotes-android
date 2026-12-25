package com.xnotes.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.note.NoteLook
import com.xnotes.core.note.NoteShape
import com.xnotes.core.note.NoteSheet
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@get:StringRes
internal val NoteShape.labelRes: Int
    get() = when (this) {
        NoteShape.CLASSIC -> R.string.note_classic
        NoteShape.CURL -> R.string.note_curl
        NoteShape.TAPED -> R.string.note_taped
        NoteShape.PINNED -> R.string.note_pinned
        NoteShape.CLIPPED -> R.string.note_clipped
        NoteShape.TORN -> R.string.note_torn
        NoteShape.BUBBLE -> R.string.note_bubble
        NoteShape.TAG -> R.string.note_tag
    }

@get:StringRes
internal val NoteSheet.labelRes: Int
    get() = when (this) {
        NoteSheet.PLAIN -> R.string.note_plain
        NoteSheet.LINES -> R.string.tpl_lines
        NoteSheet.GRID -> R.string.tpl_grid
        NoteSheet.DOTS -> R.string.tpl_dots
        NoteSheet.CHECKLIST -> R.string.tpl_todo
    }

private val NOTE_INKS: List<Rgba> = NoteLook.COLOURS.map(::rgbaOf)

private fun rgbaOf(rgb: Int) = Rgba((rgb shr 16) and 255, (rgb shr 8) and 255, rgb and 255, 255)

/** The Not button's popup, on the look last chosen. */
@Composable
internal fun NotePopup(editor: Editor, onDismiss: () -> Unit) {
    var look by remember { mutableStateOf(editor.noteLook) }
    NoteMenu(look, editor.recentColors, { look = it }, onAdd = { onDismiss(); editor.insertNote(look) }, onDismiss)
}

/** Yapışkan not: the paper's cut, what is printed on it and its colour, each shown as it will be on the page. */
@Composable
internal fun NoteMenu(look: NoteLook, recents: List<Rgba>, onLook: (NoteLook) -> Unit, onAdd: () -> Unit, onDismiss: () -> Unit) {
    ToolMenu(stringResource(R.string.sticky_note), onDismiss) {
        PanelCard(padding = PaddingValues(10.dp)) {
            PanelCaption(stringResource(R.string.pref_shape))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                NoteShape.entries.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { s -> NoteTile(look.copy(shape = s), stringResource(s.labelRes), s == look.shape, 62.dp) { onLook(look.copy(shape = s)) } }
                    }
                }
            }
        }
        PanelCard(padding = PaddingValues(10.dp)) {
            PanelCaption(stringResource(R.string.caption_paper))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NoteSheet.entries.forEach { s -> NoteTile(NoteLook(NoteShape.CLASSIC, s, look.rgb), stringResource(s.labelRes), s == look.sheet, 50.dp) { onLook(look.copy(sheet = s)) } }
            }
        }
        PanelCard(padding = PaddingValues(start = 4.dp, top = 10.dp, end = 4.dp, bottom = 8.dp)) {
            PanelCaption(stringResource(R.string.colour), Modifier.padding(horizontal = 6.dp))
            EfnotesInkGrid(rgbaOf(look.rgb), recents, NOTE_INKS, across = NOTE_INKS.size + 1, cell = 30.dp, gap = 3.dp) { onLook(look.copy(rgb = (it.r shl 16) or (it.g shl 8) or it.b)) }
        }
        SheetButton(stringResource(R.string.text_add), Modifier.fillMaxWidth(), ButtonKind.CONFIRM, onClick = onAdd)
    }
}

/** One choice, as the note it makes. */
@Composable
private fun RowScope.NoteTile(look: NoteLook, name: String, on: Boolean, height: Dp, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.small
    Box(
        Modifier
            .weight(1f)
            .height(height)
            .clip(shape)
            .background(panelColors().well)
            .then(if (on) Modifier.border(2.dp, LocalPalette.current.accent.toComposeColor(), shape) else Modifier)
            .semantics { contentDescription = name }
            .selectable(on, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        noteTile(look, height)?.let { Image(it, null, Modifier.fillMaxSize().padding(1.dp), contentScale = ContentScale.Fit) }
    }
}

/** [look] small enough for a tile [side] high, drawn off the main thread once; until a new one is there the last one stays. */
@Composable
private fun noteTile(look: NoteLook, side: Dp): ImageBitmap? {
    val scale = with(LocalDensity.current) { side.toPx() } / (NoteShape.CLASSIC.h + 2 * NOTE_PAD)
    var shown by remember { mutableStateOf(NoteTiles[look, scale]) }
    LaunchedEffect(look, scale) { shown = NoteTiles[look, scale] ?: withContext(Dispatchers.Default) { NoteTiles.make(look, scale) } }
    return shown
}

/** The menu's last tiles, so it opens as it was closed. */
private object NoteTiles {
    private const val MOST = 60
    private val kept = object : LinkedHashMap<Pair<NoteLook, Float>, ImageBitmap>(MOST, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Pair<NoteLook, Float>, ImageBitmap>) = size > MOST
    }

    operator fun get(look: NoteLook, scale: Float): ImageBitmap? = synchronized(kept) { kept[look to scale] }

    fun make(look: NoteLook, scale: Float): ImageBitmap = noteBitmap(look, scale, fine = false).also { synchronized(kept) { kept[look to scale] = it } }
}
