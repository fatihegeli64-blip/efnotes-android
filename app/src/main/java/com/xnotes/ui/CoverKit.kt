package com.xnotes.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.CoverArt
import com.xnotes.core.model.CoverTag
import com.xnotes.core.model.Lettering
import com.xnotes.core.model.Motif
import com.xnotes.core.model.PhotoLayout
import com.xnotes.core.model.Rgba
import com.xnotes.platform.CoverMaker
import com.xnotes.platform.CoverPainter
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.toComposeColor
import java.io.File
import java.util.Calendar
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Efnotes: making a cover of one's own, in the cover's window and in New notebook: cloth with a pattern and a label, or
 * photos in a layout. What is made here is a CoverArt, drawn by the CoverPainter that draws the cover itself.
 */

/** Where a cover comes from: the ready-made ones, or one of the two kinds made here. */
internal enum class CoverWay { READY, PATTERN, PHOTO }

/** The colours a cover made here is offered, a rose before the ones every cover has. */
private val KIT_COLORS: List<Rgba?> = listOf(Rgba(0xC6, 0x5C, 0x83)) + COVER_COLORS

/** The patterns of a cover: a folder's, but for its papers. */
private val KIT_MOTIFS = Motif.entries.filter { it != Motif.LINEN && it != Motif.KRAFT }

/** The year a strip of photos has under it. */
private val YEAR: Int get() = Calendar.getInstance().get(Calendar.YEAR)

/** The cover being made in a window, begun from [start], the cover the note has if that was made here too. */
@Stable
internal class CoverKit(val start: CoverArt?) {
    var kind by mutableStateOf(if (start == null) CoverWay.READY else if (start.layout == null) CoverWay.PATTERN else CoverWay.PHOTO)

    /** What both kinds share, and each one's own, so going from one to the other loses nothing. */
    private var art by mutableStateOf(start?.copy(layout = null, photos = emptyList()) ?: CoverArt(KIT_COLORS[0]!!, motif = Motif.FLOWERS))
    private var layout by mutableStateOf(start?.layout ?: PhotoLayout.WINDOW)

    /** The photos there are to show, and which of them comes first. */
    var photos by mutableStateOf(start?.photos.orEmpty())
        private set
    var first by mutableIntStateOf(0)
        private set
    private var year by mutableIntStateOf(start?.year?.takeIf { it > 0 } ?: YEAR)

    /** Whether a colour was picked here; until then a cover in hand lends its own. */
    private var dyed = start != null

    var title: String
        get() = art.title
        set(v) { art = art.copy(title = v) }

    val color: Rgba get() = art.color

    /** The cover as it is now; null while a ready-made one is chosen. */
    val made: CoverArt?
        get() = when (kind) {
            CoverWay.READY -> null
            CoverWay.PATTERN -> art
            CoverWay.PHOTO -> art.copy(layout = layout, photos = photos.drop(first) + photos.take(first), year = if (layout == PhotoLayout.STRIP) year else 0)
        }

    fun dye(c: Rgba) { dyed = true; art = art.copy(color = c) }

    /** The cloth of the ready-made cover in hand, for a cover begun from it. */
    fun lend(c: Rgba?) { if (!dyed && c != null) art = art.copy(color = c) }

    fun set(change: (CoverArt) -> CoverArt) { art = change(art) }
    fun lay(l: PhotoLayout) { layout = l }
    fun show(i: Int) { first = i }
    fun take(files: List<File>) { photos = files; first = 0 }
}

/** A window's [CoverKit], begun from [start], which shows the app's pictures until there are photos of one's own. */
@Composable
internal fun rememberCoverKit(start: CoverArt?): CoverKit {
    val kit = remember(start) { CoverKit(start) }
    LaunchedEffect(kit, kit.kind) {
        if (kit.kind != CoverWay.PHOTO || kit.photos.isNotEmpty()) return@LaunchedEffect
        val examples = withContext(Dispatchers.IO) { CoverMaker.examples() }
        if (kit.photos.isEmpty()) kit.take(examples)
    }
    return kit
}

/** The pictures of covers, pieces of cloth and labels that were on screen lately. */
private val faces = object : android.util.LruCache<Triple<CoverArt, Pair<Int, Int>, CoverPainter.Cut>, ImageBitmap>(24 * 1024) {
    override fun sizeOf(key: Triple<CoverArt, Pair<Int, Int>, CoverPainter.Cut>, value: ImageBitmap) = (value.width * value.height * 4 / 1024).coerceAtLeast(1)
}

/** [art] as it will be, [w] by [h]; while a change is being drawn, which is no work of this thread's, it stands as it was. */
@Composable
internal fun MadeCover(art: CoverArt, w: Dp, h: Dp, cut: CoverPainter.Cut = CoverPainter.Cut.COVER) {
    val px = thumbPx(w).let { it to (it * (h / w)).roundToInt() }
    val key = Triple(art, px, cut)
    val picture by produceState(faces.get(key), key) {
        value = faces.get(key) ?: withContext(Dispatchers.Default) {
            runCatching { CoverPainter.picture(art, px.first, px.second, cut).asImageBitmap() }.getOrNull()?.also { faces.put(key, it) }
        } ?: value
    }
    Box(Modifier.size(w, h)) { picture?.let { Image(it, null, Modifier.size(w, h), contentScale = ContentScale.Crop) } }
}

@Composable
private fun tagName(t: CoverTag): String = stringResource(
    when (t) {
        CoverTag.CLASSIC -> R.string.tag_classic
        CoverTag.OVAL -> R.string.tag_oval
        CoverTag.PLAIN -> R.string.tag_plain
        CoverTag.RIBBON -> R.string.tag_ribbon
        CoverTag.NONE -> R.string.tag_none
    },
)

@Composable
private fun letteringName(l: Lettering): String = stringResource(
    when (l) {
        Lettering.HAND -> R.string.letters_hand
        Lettering.ELEGANT -> R.string.letters_elegant
        Lettering.BOOK -> R.string.letters_book
        Lettering.PLAIN -> R.string.letters_plain
        Lettering.ROUND -> R.string.letters_round
        Lettering.NARROW -> R.string.letters_narrow
    },
)

@Composable
private fun layoutName(l: PhotoLayout): String = stringResource(
    when (l) {
        PhotoLayout.FULL -> R.string.photo_full
        PhotoLayout.WINDOW -> R.string.photo_window
        PhotoLayout.OVAL -> R.string.photo_oval
        PhotoLayout.POLAROID -> R.string.photo_polaroid
        PhotoLayout.HALF -> R.string.photo_half
        PhotoLayout.COLLAGE -> R.string.photo_collage
        PhotoLayout.STRIP -> R.string.photo_strip
        PhotoLayout.FRAME -> R.string.photo_frame
    },
)

/** The three ways to a cover. */
@Composable
internal fun CoverKinds(kit: CoverKit, enabled: Boolean = true, onPick: (CoverWay) -> Unit) = PanelSegmented(
    listOf(stringResource(R.string.cover_ready), stringResource(R.string.cover_patterned), stringResource(R.string.cover_photos)), kit.kind.ordinal,
    { if (enabled) onPick(CoverWay.entries[it]) }, height = 34.dp,
)

/** The colours of a cover made here. */
@Composable
internal fun KitColours(kit: CoverKit, label: String = stringResource(R.string.colour)) =
    ColourRow(label, KIT_COLORS, kit.color, any = true) { c -> c?.let { kit.dye(it) } }

/** The photos on the cover, a tap putting one of them first, and the way to choose others. */
@Composable
internal fun PhotoRow(kit: CoverKit, editor: Editor) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.err_cover_photo)
    var reading by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(PhotoLayout.COLLAGE.photos)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            reading = true
            val files = withContext(Dispatchers.IO) { uris.take(PhotoLayout.COLLAGE.photos).mapNotNull { CoverMaker.photo(context.applicationContext, it) } }
            reading = false
            if (files.isEmpty()) editor.message = failed else kit.take(files)
        }
    }
    PanelLine(stringResource(R.string.cover_photo)) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            kit.photos.forEachIndexed { i, f ->
                val name = stringResource(R.string.cover_photo) + " ${i + 1}"
                val on = i == kit.first
                Box(
                    Modifier.semantics { contentDescription = name }
                        .selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { kit.show(i) }
                        .ringed(on && kit.photos.size > 1, 4.dp, 8.dp),
                ) { Thumb(f) }
            }
            AccentWord(stringResource(R.string.cover_photo_change), enabled = !reading) { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
        }
    }
}

@Composable
private fun Thumb(file: File) {
    val px = thumbPx(34.dp)
    val picture by produceState<ImageBitmap?>(null, file, px) {
        value = withContext(Dispatchers.IO) { com.xnotes.platform.ImageDecoder.decodeSampledFile(file.path, px * 2, px * 2)?.asImageBitmap() }
    }
    Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(LocalPalette.current.fill.toComposeColor())) {
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** What a cover made here is made of, one card after another; [pageAspect] is its page's width to its height, and [openStickers] shows the stickers there are. */
internal fun LazyListScope.coverKit(kit: CoverKit, editor: Editor, layout: CreateLayout, pageAspect: Float, openStickers: () -> Unit) {
    val art = kit.made ?: return
    fun <T> pick(name: String, title: Int, all: List<T>, across: Int, few: Int, aspect: Float, id: (T) -> String, label: @Composable (T) -> String, on: T, onPick: (T) -> Unit, cover: Boolean = false, picture: @Composable (T, Dp, Dp) -> Unit) {
        item("kit/$name") {
            PrefCaption(stringResource(title))
        }
        item("kit/$name/tiles") {
            val tiles = all.map { t ->
                PageTile("$name/${id(t)}", label(t), on = t == on, framed = cover, cover = cover, onClick = { onPick(t) }) { w, h ->
                    if (cover) picture(t, w, h) else Box(Modifier.size(w, h).clip(RoundedCornerShape(12.dp))) { picture(t, w, h) }
                }
            }
            TileRows(tiles, if (layout.roomy) across else few, layout.picture, aspect)
        }
    }
    if (kit.kind == CoverWay.PATTERN) {
        pick("motif", R.string.folder_pattern, KIT_MOTIFS, 4, 4, 94f / 66f, { it.id }, { motifName(it) }, art.motif, { m -> kit.set { it.copy(motif = m) } }) { m, w, h ->
            MadeCover(CoverArt(art.color, motif = m, tag = CoverTag.NONE), w, h, CoverPainter.Cut.CLOTH)
        }
        pick("tag", R.string.folder_label, CoverTag.entries, 5, 3, 78f / 52f, { it.id }, { tagName(it) }, art.tag, { t -> kit.set { it.copy(tag = t) } }) { t, w, h ->
            // Without a label there are the letters alone, and they are the cover's.
            MadeCover(CoverArt(art.color, stringResource(R.string.create_name), if (t == CoverTag.NONE) art.lettering else Lettering.PLAIN, tag = t), w, h, CoverPainter.Cut.LABEL)
        }
    } else {
        item("kit/photos") { Spacer(Modifier.height(CARD_GAP)) }
        item("kit/photos/row") { MenuCard(listOf<MenuGroup>({ PhotoRow(kit, editor) })) }
        // A word of their own stands on these, or they would be drawn again at every letter of the name.
        pick("layout", R.string.cover_layout, PhotoLayout.entries, 4, 4, pageAspect, { it.id }, { layoutName(it) }, art.layout!!, { kit.lay(it) }, cover = true) { l, w, h ->
            MadeCover(art.copy(title = stringResource(R.string.create_name), layout = l, sticker = null, year = YEAR), w, h)
        }
    }
    pick("letters", R.string.cover_letters, Lettering.entries, 6, 3, 62f / 46f, { it.id }, { letteringName(it) }, art.lettering, { l -> kit.set { it.copy(lettering = l) } }) { l, w, h ->
        Box(Modifier.size(w, h).background(LocalPalette.current.fill.toComposeColor())) {
            MadeCover(CoverArt(LocalPalette.current.text, "Aa", l, tag = CoverTag.NONE), w, h, CoverPainter.Cut.LETTERS)
        }
    }
    item("kit/gap") { Spacer(Modifier.height(CARD_GAP)) }
    item("kit/sticker") {
        MenuCard(listOf<MenuGroup>({ DoorLine(stringResource(R.string.sticker), if (art.sticker == null) stringResource(R.string.none) else "1", onClick = openStickers) }))
    }
}

/** The stickers there are, one of them for the cover in [kit], over a [CreatePage] whose first card stays in view. */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.KitStickers(kit: CoverKit, editor: Editor, layout: CreateLayout, onClose: () -> Unit) {
    val stickers = remember(editor.stickers, editor.stickerPacks, editor.stickerRecents) {
        (editor.stickerRecents + editor.stickers + editor.stickerPacks.flatMap { it.files }).distinctBy { it.path }
    }
    var chosen by remember { mutableStateOf(kit.made?.sticker?.path) }
    CreateCustomize(layout, onClose) {
        CustomizeTitle(stringResource(R.string.sticker), if (kit.made?.sticker == null) null else ({ chosen = null; kit.set { it.copy(sticker = null) } }))
        LazyColumn(Modifier.fillMaxWidth().height((layout.height * 0.6f - 96.dp).coerceIn(200.dp, 420.dp))) {
            stickerCard(stickers, if (layout.roomy) 7 else 5, chosen) { f -> chosen = f.path; kit.set { it.copy(sticker = f) } }
        }
    }
}
