package com.xnotes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.PhotoFrame
import com.xnotes.platform.FrameMaker
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Efnotes: what the frames' window works on: a picture of either canvas, picked by itself. */
interface FrameHost {
    /** The picture whose frame is being chosen and what it has, or null while none is. */
    val framing: FrameMaker.Job?

    /** True when the selection is a lone picture a frame can go round. */
    fun canFrameSelection(): Boolean

    /** Open the frames on that picture. */
    fun startFraming()

    /** Put it in [frame] with [words], or take it out of its frame with null, as one undo step; false when it could not be done. */
    suspend fun finishFraming(frame: PhotoFrame?, words: String): Boolean

    /** The window has gone. */
    fun closeFraming()
}

@Composable
private fun frameName(f: PhotoFrame?): String = stringResource(
    when (f) {
        null -> R.string.frame_none
        PhotoFrame.WHITE -> R.string.frame_white
        PhotoFrame.POLAROID -> R.string.frame_polaroid
        PhotoFrame.STAMP -> R.string.frame_stamp
        PhotoFrame.ROUND -> R.string.frame_round
        PhotoFrame.CORNERS -> R.string.frame_corners
        PhotoFrame.FILM -> R.string.frame_film
        PhotoFrame.OLD -> R.string.frame_old
    },
)

/** [photo] in [frame], as large as [w] by [h] lets it be; while a change is being drawn it stands as it was. */
@Composable
internal fun FramedPicture(photo: FrameMaker.Photo, frame: PhotoFrame?, words: String, w: Dp, h: Dp) {
    val px = thumbPx(maxOf(w, h))
    val picture by produceState<ImageBitmap?>(null, photo, frame, words, px) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                // Without one it is the photo alone, still turned and cut as it stands on its page.
                (if (frame == null) FrameMaker.bare(photo, px) else FrameMaker.picture(photo, frame, words, px)).asImageBitmap()
            }.getOrNull()
        } ?: value
    }
    Box(Modifier.size(w, h)) { picture?.let { Image(it, null, Modifier.size(w, h), contentScale = ContentScale.Fit) } }
}

/** Frames: the photo in the one chosen, the words on it where it has room for them, and all of them to choose from. */
@Composable
fun FrameWindow(editor: Editor, host: FrameHost) {
    val job = host.framing ?: return
    var busy by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    TaskWindow({ host.closeFraming() }, closeEnabled = !busy, inParts = true) { close ->
        LaunchedEffect(finished) { if (finished) close() }
        val had = job.recipe
        var frame by remember { mutableStateOf<PhotoFrame?>(if (had == null) PhotoFrame.POLAROID else had.frame) }
        // Each frame that takes words keeps its own: a stamp begins with the year, a polaroid with none.
        val written = remember {
            val year = Calendar.getInstance().get(Calendar.YEAR) % 100
            PhotoFrame.entries.filter { it.worded }.associateWith { f ->
                mutableStateOf(TextFieldValue(had?.takeIf { it.frame == f }?.words ?: if (f == PhotoFrame.STAMP) "%02d".format(year) else ""))
            }
        }
        fun words(f: PhotoFrame?) = f?.let { written[it]?.value?.text?.trim() }.orEmpty()

        fun done() {
            if (busy) return
            if (frame == had?.frame && words(frame) == had?.words.orEmpty()) return close()
            busy = true
            scope.launch {
                finished = host.finishFraming(frame, words(frame))
                busy = false
            }
        }

        val snackbar = rememberMessages(editor)
        CreatePage(
            title = stringResource(R.string.frame),
            onClose = close,
            action = { BarButton(stringResource(R.string.done), busy = busy) { done() } },
            over = { SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)) },
            picture = 88.dp,
            hero = {
                HeroCard { FramedPicture(job.photo, frame, words(frame), 300.dp, 226.dp) }
                written[frame]?.let { field ->
                    Spacer(Modifier.height(CARD_GAP))
                    MenuCard(listOf<MenuGroup>({ NameField(field.value, stringResource(R.string.none), label = stringResource(R.string.frame_words)) { field.value = it } }))
                }
            },
            options = {},
        ) { layout ->
            item("frames") { PrefCaption(stringResource(R.string.front_designs)) }
            item("frames/tiles") {
                TileRows((listOf<PhotoFrame?>(null) + PhotoFrame.entries).map { f ->
                    PageTile(f?.id ?: "none", frameName(f), on = frame == f, framed = false, onClick = { frame = f }) { w, h -> FramedPicture(job.photo, f, words(f), w, h) }
                }, 4, layout.picture, 1f)
            }
        }
    }
}
