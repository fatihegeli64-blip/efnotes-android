package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.FolderDress
import com.xnotes.core.model.FolderTrim
import com.xnotes.core.model.ItemLook
import com.xnotes.core.model.Motif
import com.xnotes.core.model.Rgba
import com.xnotes.platform.FolderPictures
import com.xnotes.ui.icons.XnotesIcons
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The colours a folder is offered in its own window: the theme's, then seven its patterns go well with. */
private val DRESS_COLORS: List<Rgba?> = listOf(null, 0x3F6DB5, 0xE28AA4, 0x7FA98F, 0xE0B24A, 0x8A6FD0, 0x4F9FC9, 0xB58F60)
    .map { c -> c?.let { Rgba(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) } }

/** Brown paper's own colour, which the paper comes in. */
private val KRAFT_BROWN = DRESS_COLORS.last()

/** A folder's front alone, in its units: what the tiles show of it. */
private const val FRONT_W = 184f
private const val FRONT_H = 150f

@Composable
internal fun motifName(m: Motif): String = stringResource(
    when (m) {
        Motif.PLAIN -> R.string.motif_plain
        Motif.STRIPES -> R.string.motif_stripes
        Motif.DOTS -> R.string.motif_dots
        Motif.CHECKS -> R.string.motif_checks
        Motif.FLOWERS -> R.string.motif_flowers
        Motif.LEAVES -> R.string.motif_leaves
        Motif.WAVES -> R.string.motif_waves
        Motif.STARS -> R.string.motif_stars
        Motif.LINEN -> R.string.motif_linen
        Motif.KRAFT -> R.string.motif_kraft
    },
)

@Composable
private fun trimName(t: FolderTrim): String = stringResource(
    when (t) {
        FolderTrim.NONE -> R.string.none
        FolderTrim.LABEL -> R.string.folder_label
        FolderTrim.TYPED -> R.string.folder_typed
        FolderTrim.RIBBON -> R.string.folder_ribbon
        FolderTrim.STICKER -> R.string.sticker
    },
)

/**
 * Efnotes: a folder's own window, on the page a cover has: the folder as it will stand, its name and its colour, and
 * under them the patterns, what stands in the middle of its front, and the stickers to put there. Nothing changes until
 * Done hands [onDone] the name and the look, and the window goes once that says it is done.
 */
@Composable
internal fun FolderScreen(editor: Editor, e: BrowseEntry, count: Int?, onDone: suspend (String, ItemLook) -> Boolean, onClose: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    TaskWindow(onClose, closeEnabled = !busy, inParts = true) { close ->
        LaunchedEffect(finished) { if (finished) close() }
        var name by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(e.name)) }
        var failed by remember { mutableStateOf(false) }
        var look by remember { mutableStateOf(e.look) }
        // The colour brown paper took the place of, for a change of mind.
        var before by remember { mutableStateOf<Rgba?>(null) }
        val named = name.text.trim()
        val shown by rememberUpdatedState(named.ifEmpty { e.name })

        fun dress(d: FolderDress) { look = look.copy(dress = d) }
        fun pattern(m: Motif) {
            val was = look.dress.motif
            if (m == was) return
            var color = look.color
            if (m == Motif.KRAFT) { before = color; color = KRAFT_BROWN } else if (was == Motif.KRAFT && color == KRAFT_BROWN) color = before
            look = ItemLook(color, look.dress.copy(motif = m))
        }
        var chosen by remember { mutableStateOf<String?>(null) }
        fun stick(file: File) {
            chosen = file.path
            scope.launch {
                val picture = withContext(Dispatchers.IO) { FolderPictures.pack(file)?.also { FolderPictures.sticker(it) } }
                if (picture != null && chosen == file.path) dress(look.dress.copy(trim = FolderTrim.STICKER, sticker = picture))
            }
        }
        // Until one is picked the folder keeps its front as it was, and the tile alone says stickers are being looked at.
        var sticking by remember { mutableStateOf(e.dress.trim == FolderTrim.STICKER) }
        fun trim(t: FolderTrim) {
            sticking = t == FolderTrim.STICKER
            if (t != FolderTrim.STICKER || look.dress.sticker != null) dress(look.dress.copy(trim = t))
            else dress(look.dress.copy(trim = FolderTrim.NONE))
        }

        fun done() {
            val to = look.copy(dress = look.dress.copy(sticker = look.dress.sticker.takeIf { look.dress.trim == FolderTrim.STICKER }))
            if (named == e.name && to == e.look) return close()
            busy = true
            scope.launch {
                val ok = onDone(named, to)
                busy = false
                failed = !ok
                finished = ok
            }
        }

        val snackbar = rememberMessages(editor)
        val base = folderTint(look.color)
        val patterns = Motif.entries.map { m ->
            PageTile(m.id, motifName(m), on = look.dress.motif == m, framed = false, onClick = { pattern(m) }) { _, _ -> Front(FolderDress(m), "", base) }
        }
        val trims = FolderTrim.entries.map { t ->
            PageTile(t.id, trimName(t), on = if (sticking) t == FolderTrim.STICKER else look.dress.trim == t, framed = false, onClick = { trim(t) }) { _, _ ->
                Front(FolderDress(trim = t, sticker = look.dress.sticker), shown, base)
                if (t == FolderTrim.STICKER && look.dress.sticker == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(XnotesIcons.sticker, null, tint = countInk(rememberFolderArt(FolderDress(), "", base), base).second, modifier = Modifier.size(28.dp))
                }
            }
        }
        val stickers = remember(editor.stickers, editor.stickerPacks, editor.stickerRecents) {
            (editor.stickerRecents + editor.stickers + editor.stickerPacks.flatMap { it.files }).distinctBy { it.path }
        }
        CreatePage(
            title = stringResource(R.string.edit_folder),
            onClose = close,
            action = { BarButton(stringResource(R.string.done), enabled = named.isNotEmpty(), busy = busy, onClick = ::done) },
            over = { SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)) },
            picture = 104.dp,
            hero = {
                HeroCard {
                    HeroSheet(184.dp, 184.dp / BOOK_RATIO, 1f / BOOK_RATIO) { w, h ->
                        Box(Modifier.size(w, h)) {
                            FolderPocket(editor, e, false, Modifier.fillMaxSize(), look = look, name = shown)
                            if (count != null) FolderCount(count, look)
                        }
                    }
                }
                Spacer(Modifier.height(CARD_GAP))
                MenuCard(listOf<MenuGroup>(
                    { NameField(name, e.name, stringResource(R.string.err_rename_folder).takeIf { failed }) { name = it; failed = false } },
                    { ColourRow(stringResource(R.string.colour), DRESS_COLORS, look.color, any = true) { look = look.copy(color = it) } },
                ))
            },
            options = {},
        ) { layout ->
            item("patterns") { PrefCaption(stringResource(R.string.folder_pattern)) }
            tileCard(layout.five(), FRONT_W / FRONT_H, listOf(TileGroup(null, patterns)))
            item("trims") { PrefCaption(stringResource(R.string.folder_trim)) }
            tileCard(layout.five(), FRONT_W / FRONT_H, listOf(TileGroup(null, trims)))
            if (sticking) {
                item("stickers") { PrefCaption(stringResource(R.string.sticker)) }
                stickerCard(stickers, if (layout.roomy) 7 else 5, chosen, ::stick)
            }
        }
    }
}

/** This layout with five pictures to a row where there is room: both of the folder's lists come in fives. */
private fun CreateLayout.five() = CreateLayout(split, roomy, if (roomy) 5 else 4, picture, gutter, height)

/** A folder's front in [dress], filling its tile. */
@Composable
private fun Front(dress: FolderDress, name: String, base: Color) {
    val art = rememberFolderArt(dress, name, base)
    Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
        val k = size.width / FRONT_W
        scale(k, k, Offset.Zero) {
            val area = Size(FRONT_W, size.height / k)
            drawRect(Brush.verticalGradient(listOf(lerp(base, Color.White, 0.2f), base), endY = area.height), size = area)
            drawMotif(art, base, Offset.Zero, area)
            drawTrim(art, base, FRONT_W, (FRONT_H - 128f) / 2f)
        }
    }
}

/** Every sticker there is, [columns] to a row of one card; each row an item of its own, so only those in sight are read. */
internal fun LazyListScope.stickerCard(files: List<File>, columns: Int, chosen: String?, onPick: (File) -> Unit) {
    if (files.isEmpty()) {
        item("sticker/none") { PanelCard { NoStickers(XnotesIcons.sticker, stringResource(R.string.no_stickers)) } }
        return
    }
    val rows = files.chunked(columns)
    rows.forEachIndexed { r, row ->
        item("sticker/${row[0].path}", contentType = "stickers") {
            val (first, last) = (r == 0) to (r == rows.lastIndex)
            Row(
                Modifier.fillMaxWidth().clip(tileShape(first, last)).background(cardFill())
                    .padding(start = 10.dp, end = 10.dp, top = if (first) 12.dp else 3.dp, bottom = if (last) 12.dp else 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val label = stringResource(R.string.sticker)
                row.forEach { f ->
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).semantics { contentDescription = label }
                            .selectable(f.path == chosen, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onPick(f) }
                            .ringed(f.path == chosen, 6.dp),
                        contentAlignment = Alignment.Center,
                    ) { StickerThumb(f, 54.dp) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
