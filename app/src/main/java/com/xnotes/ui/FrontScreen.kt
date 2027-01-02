package com.xnotes.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.FrontDesign
import com.xnotes.core.model.FrontPage
import com.xnotes.core.model.Motif
import com.xnotes.core.model.Rgba
import com.xnotes.platform.CoverMaker
import com.xnotes.platform.CoverPainter
import com.xnotes.platform.FrontMaker
import com.xnotes.platform.FrontPainter
import com.xnotes.ui.theme.toComposeColor
import java.util.Calendar
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Efnotes: a note's first page, which says whose it is, and the inside of its cover beside it. Chosen in a window of its
 * own, for a new notebook and for an open one alike.
 */

/** The patterns a cover can be lined with. */
private val LININGS = Motif.entries.filter { it != Motif.LINEN && it != Motif.KRAFT }

/** The colours offered for them. */
private val LINING_COLORS: List<Rgba?> = listOf(
    Rgba(0xD9, 0x8A, 0xA3), Rgba(0xB0, 0x6A, 0x84), Rgba(0x8F, 0x93, 0xC9), Rgba(0x7F, 0xA9, 0xCF), Rgba(0x86, 0xB0, 0x94), Rgba(0xE0, 0xB4, 0x5E), Rgba(0xA9, 0xA4, 0xB2),
)

@Composable
internal fun frontName(d: FrontDesign): String = stringResource(
    when (d) {
        FrontDesign.WREATH -> R.string.front_wreath
        FrontDesign.CLASSIC -> R.string.front_classic
        FrontDesign.PHOTO -> R.string.front_photo
        FrontDesign.NIGHT -> R.string.front_night
        FrontDesign.BARE -> R.string.front_bare
        FrontDesign.LABEL -> R.string.front_label
    },
)

/** The pictures of first pages and linings that were on screen lately. */
private val drawn = object : android.util.LruCache<Any, ImageBitmap>(16 * 1024) {
    override fun sizeOf(key: Any, value: ImageBitmap) = (value.width * value.height * 4 / 1024).coerceAtLeast(1)
}

/** What [draw] gives for [of], [w] by [h]; while a change is being drawn, which is no work of this thread's, it stands as it was. */
@Composable
private fun Drawn(of: Any, w: Dp, h: Dp, draw: (Int, Int) -> Bitmap) {
    val px = thumbPx(w).let { it to (it * (h / w)).roundToInt() }
    val key = of to px
    val picture by produceState(drawn.get(key), key) {
        value = drawn.get(key) ?: withContext(Dispatchers.Default) { runCatching { draw(px.first, px.second).asImageBitmap() }.getOrNull()?.also { drawn.put(key, it) } } ?: value
    }
    Box(Modifier.size(w, h)) { picture?.let { Image(it, null, Modifier.size(w, h), contentScale = ContentScale.Crop) } }
}

/** [front] as it will be. */
@Composable
internal fun FrontPicture(front: FrontPage, w: Dp, h: Dp) {
    val context = LocalContext.current
    val words = remember(context) { FrontMaker.words(context) }
    // The lining beside it is no part of this picture.
    val own = front.copy(motif = front.design.motif, color = front.design.color)
    Drawn(own, w, h) { x, y -> FrontPainter.picture(own, words, x, y) }
}

@Composable
private fun LiningPicture(motif: Motif, color: Rgba, w: Dp, h: Dp) = Drawn(motif to color, w, h) { x, y -> CoverPainter.lining(motif, color.toArgb(), x, y) }

/** The book opened at [front], the lining at its left; an empty pair of frames for null. */
@Composable
private fun Spread(front: FrontPage?, aspect: Float) {
    // A page no wider or higher than this.
    val w = minOf(164.dp, 226.dp / aspect)
    val h = w * aspect
    if (front == null) return Row(Modifier.height(h)) { Dashed(w, h); Spacer(Modifier.size(6.dp)); Dashed(w, h) }
    val shape = RoundedCornerShape(3.dp)
    Row(
        Modifier.paintedShade(4.dp, shape).clip(shape).drawWithContent {
            drawContent()
            // The pages go down to the spine, the left one into more shade.
            drawRect(
                Brush.horizontalGradient(
                    0.4f to Color.Transparent, 0.5f to Color.Black.copy(alpha = 0.16f), 0.5f to Color.Black.copy(alpha = 0.09f), 0.56f to Color.Transparent,
                ),
            )
        },
    ) {
        LiningPicture(front.motif, front.color, w, h)
        FrontPicture(front, w, h)
    }
}

/**
 * First page, on the [CreatePage] New notebook has: the opened book; the name, the year and the photo on it; the designs,
 * none the first; and the lining of the cover. It begins from [start], what the note has, or a first design when that is
 * null. Nothing changes until Done hands [onDone] the choice, null for none, and the window goes once that says it is done.
 * [written] when something on the pages would be lost with them.
 */
@Composable
internal fun FrontScreen(
    editor: Editor, title: String, pageMm: Pair<Double, Double>, start: FrontPage?, written: Boolean,
    onDone: suspend (FrontPage?) -> Boolean, onClose: () -> Unit,
) {
    var busy by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    TaskWindow(onClose, closeEnabled = !busy, inParts = true) { close ->
        LaunchedEffect(finished) { if (finished) close() }
        var design by remember { mutableStateOf<FrontDesign?>(start?.design ?: FrontDesign.WREATH) }
        var name by remember { mutableStateOf(TextFieldValue(start?.name ?: editor.preferences.ownerName)) }
        var year by remember { mutableStateOf(TextFieldValue(start?.year ?: Calendar.getInstance().get(Calendar.YEAR).toString())) }
        var photo by remember { mutableStateOf(start?.photo) }
        // Until one is picked, each design brings a lining of its own.
        var motif by remember { mutableStateOf(start?.motif?.takeIf { it != start.design.motif }) }
        var color by remember { mutableStateOf(start?.color?.takeIf { it != start.design.color }) }
        var asking by remember { mutableStateOf(false) }
        val example by produceState<java.io.File?>(null) { value = withContext(Dispatchers.IO) { runCatching { FrontMaker.example() }.getOrNull() } }
        fun made(d: FrontDesign) = (d == FrontDesign.PHOTO).let { pictured ->
            FrontPage(d, name.text, year.text, if (pictured) title else "", if (pictured) photo ?: example else null, motif ?: d.motif, color ?: d.color)
        }
        val front = design?.let { made(it) }

        fun done() {
            if (busy) return
            if (front == start) return close()
            busy = true
            scope.launch {
                val who = name.text.trim()
                if (front != null && who.isNotEmpty() && who != editor.preferences.ownerName) editor.applyHomePreferences(editor.preferences.copy(ownerName = who))
                val done = onDone(front)
                busy = false
                finished = done
            }
        }

        val failed = stringResource(R.string.err_cover_photo)
        val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
            if (uri != null) scope.launch {
                val file = withContext(Dispatchers.IO) { CoverMaker.photo(context.applicationContext, uri) }
                if (file == null) editor.message = failed else photo = file
            }
        }
        val snackbar = rememberMessages(editor)
        CreatePage(
            title = stringResource(R.string.front_page),
            onClose = close,
            action = { BarButton(stringResource(R.string.done), busy = busy) { if (front == null && written) asking = true else done() } },
            over = { SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)) },
            picture = 88.dp,
            hero = {
                HeroCard { Spread(front, (pageMm.second / pageMm.first).toFloat()) }
                Spacer(Modifier.height(CARD_GAP))
                MenuCard(buildList<MenuGroup> {
                    add { NameField(name, stringResource(R.string.front_name_hint)) { name = it } }
                    if (design != FrontDesign.NIGHT) add { NameField(year, stringResource(R.string.none), label = stringResource(R.string.front_year)) { year = it } }
                    if (design == FrontDesign.PHOTO) add { DoorLine(stringResource(R.string.cover_photo)) { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) } }
                })
            },
            options = {},
        ) { layout ->
            val aspect = (pageMm.first / pageMm.second).toFloat()
            item("designs") { PrefCaption(stringResource(R.string.front_designs)) }
            item("designs/tiles") {
                val none = PageTile("none", stringResource(R.string.none), on = design == null, framed = false, onClick = { design = null }) { w, h -> Dashed(w, h) }
                TileRows(listOf(none) + FrontDesign.entries.map { d ->
                    PageTile(d.id, frontName(d), on = design == d, onClick = { design = d }) { w, h -> FrontPicture(made(d), w, h) }
                }, if (layout.roomy) 4 else 3, layout.picture, aspect)
            }
            if (front == null) return@CreatePage
            item("lining") { PrefCaption(stringResource(R.string.front_lining)) }
            item("lining/tiles") {
                TileRows(LININGS.map { m ->
                    PageTile(m.id, motifName(m), on = front.motif == m, framed = false, onClick = { motif = m }) { w, h ->
                        Box(Modifier.size(w, h).clip(RoundedCornerShape(12.dp)).background(Rgba.fromArgb(CoverPainter.liningGround(front.color.toArgb())).toComposeColor())) { LiningPicture(m, front.color, w, h) }
                    }
                }, 4, layout.picture, 94f / 66f)
            }
            item("lining/gap") { Spacer(Modifier.fillMaxWidth().height(CARD_GAP)) }
            item("lining/colour") { MenuCard(listOf<MenuGroup>({ ColourRow(stringResource(R.string.colour), LINING_COLORS, front.color, any = true) { c -> c?.let { color = it } } })) }
        }

        if (asking) SheetDialog(
            title = stringResource(R.string.remove_first_page),
            onDismiss = { asking = false },
            text = stringResource(R.string.remove_written_first_page),
            foot = { ConfirmButtons(stringResource(R.string.remove_first_page), { asking = false }, ButtonKind.DESTROY) { asking = false; done() } },
        )
    }
}
