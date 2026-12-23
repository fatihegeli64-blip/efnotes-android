package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.canvas.BookPose
import com.xnotes.canvas.LooseBook
import com.xnotes.core.util.DocumentKind
import com.xnotes.settings.ToolbarPosition
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Palette
import com.xnotes.ui.theme.bookCover
import com.xnotes.ui.theme.deskLayers
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How a book on its way between the shelf and the desk stands at a moment: [go] of the way to the desk,
 * [open] (0 shut, 1 lying open), [crop] of its cover still cut to the shelf's frame, [body] 0 as it stands on the
 * shelf to 1 as it lies on the desk, [high] off the ground, [press] under the finger, and [desk], how
 * much of the desk has come over the library.
 */
internal data class StageLook(
    val go: Float, val open: Float, val crop: Float, val body: Float, val high: Float, val press: Float, val desk: Float,
) {
    companion object {
        val SHELF = StageLook(0f, 0f, 1f, 0f, 0f, 1f, 0f)
        val DESK = StageLook(1f, 0f, 0f, 1f, 0f, 0f, 1f)
        val OPEN = StageLook(1f, 1f, 0f, 1f, 0f, 0f, 1f)
    }
}

/** The way from the shelf to the desk, and the cover opening there; times are milliseconds. */
internal const val FLIGHT_MS = 480f
private const val SHUT_MS = 360f
private const val RETURN_MS = 520f

/** How long the page and the book standing for it are seen through each other, a cover and a page. */
private const val HAND_COVER_MS = 110f
private const val HAND_PAGE_MS = 220f
private const val BAR_MS = 280f
private const val SETTLE_MS = 130f

/** After this long the wait for a note's pages is told. */
private const val PATIENCE_MS = 1000f

/** A book nothing is read for goes back after this long: a question asked first was answered with no. */
private const val IDLE_MS = 900f

/** The longest the book waits, once its note is on screen, for its pages to be drawn. */
private const val DRAWN_MS = 700f

private val FLY: Easing = CubicBezierEasing(0.32f, 0f, 0.12f, 1f)
private val SHUT: Easing = CubicBezierEasing(0.4f, 0f, 0.3f, 1f)
private val RETURN: Easing = CubicBezierEasing(0.42f, 0f, 0.12f, 1f)
private val SETTLE: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)

private fun soft(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
private fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t
private fun part(t: Float, from: Float, long: Float): Float = ((t - from) / long).coerceIn(0f, 1f)

/** A book [t] ms after it was taken off the shelf. */
internal fun leavingShelf(t: Float): StageLook {
    val p = part(t, 0f, FLIGHT_MS)
    val go = if (p >= 1f) 1f else FLY.transform(p)
    return StageLook(
        go = go,
        open = 0f,
        crop = 1f - soft(go / 0.62f),
        body = soft((go - 0.12f) / 0.6f),
        high = if (p >= 1f) 0f else sin(PI * p.toDouble().pow(0.72)).coerceAtLeast(0.0).pow(1.15).toFloat(),
        press = 1f - part(t, 0f, 120f),
        desk = soft(part(t, 20f, 230f)),
    )
}

/** When a book that stood as [from] sets off back to the shelf: its cover is well on its way down by then. */
private fun setsOff(from: StageLook): Float = if (from.open <= 0f) 0f else max(60f, shutsIn(from) * 0.36f)
private fun shutsIn(from: StageLook): Float = SHUT_MS * sqrt(from.open)
private fun returnsIn(from: StageLook): Float = max(220f, RETURN_MS * sqrt(from.go))

/** How long it takes a book that stood as [from] to be back in its place. */
internal fun returnMs(from: StageLook): Float = setsOff(from) + returnsIn(from)

/** A book [t] ms on its way back, from where it stood as [from]: its cover shuts, and it flies home meanwhile. */
internal fun leavingDesk(t: Float, from: StageLook): StageLook {
    val shuts = shutsIn(from)
    val off = setsOff(from)
    val p = part(t, off, returnsIn(from))
    val bare = if (from.open > 0f) max(shuts, off) + 10f else 0f
    return StageLook(
        go = from.go * (1f - if (p >= 1f) 1f else RETURN.transform(p)),
        open = if (from.open <= 0f) 0f else from.open * (1f - SHUT.transform(part(t, 0f, shuts))),
        crop = mix(from.crop, 1f, soft(part(t, bare, 190f))),
        body = from.body * (1f - soft(part(t, bare + 10f, 200f))),
        high = max(from.high * (1f - p), if (p >= 1f) 0f else sin(PI * p.toDouble().pow(0.8)).coerceAtLeast(0.0).pow(1.1).toFloat() * from.go),
        press = 0f,
        desk = from.desk * (1f - soft(part(t, off + 10f, 250f))),
    )
}

/** What stands on the shelf for a file, and where in the window ([frame], null when it is out of sight or no cover). */
internal class ShelfSlot(
    val uri: String,
    val name: String,
    val frame: Rect?,
    val picture: ImageBitmap?,
    val kind: CoverKind,
    val pages: Int,
    val cloth: Color,
    /** The top of its first page in a square, with no leaves behind it. */
    val square: Boolean,
)

/** One book's way. [slot] is where it is from, or goes back to. */
@Stable
internal class Going(val slot: ShelfSlot, val opening: Boolean, val from: StageLook) {
    var look by mutableStateOf(from)
    /** Where its cover lies on the desk, in the window. */
    var place by mutableStateOf(Rect.Zero)
    /** Where it turned out its cover will lie, with it on its way already: [place] draws over to it. */
    var aim: Rect? = null
    /** Where its place on the shelf is now; it may move while the book is away. */
    var home by mutableStateOf<Rect?>(slot.frame)
    /** How much of all this is still seen, the page itself taking over. */
    var seen by mutableFloatStateOf(1f)
    /** How much of the toolbar has come. */
    var bar by mutableFloatStateOf(0f)
    /** The note itself is on screen, and has it from here. */
    var handed by mutableStateOf(false)
    /** The wait has gone on long enough to be told. */
    var waiting by mutableFloatStateOf(0f)
    /** Set down on its shelf again, only fading off what stands there. */
    var settling by mutableStateOf(false)
    var book by mutableStateOf<LooseBook?>(null)
    /** A note that is no book with a cover leaves as a picture of its pages. */
    var sheet: ImageBitmap? = null

    /** What of it is still to be made, off the main thread, once it is on its way; what comes back is done on it. */
    var making: (() -> (() -> Unit))? = null

    /** True once it lies on the desk, false when it was sent back before. */
    val landed = CompletableDeferred<Boolean>()

    var t = 0f
    var real = 0f
    var shown = -1f
    var frames = 0
    var since = 0f
    var idle = 0f
    var onCover = true
    val plain: Boolean by lazy { slot.kind != CoverKind.BOOK && slot.picture?.let(::isPlainPicture) != false }
}

/**
 * How well flights keep time. A device that comes late with one in five of the frames of two flights running has
 * better things to do: [keeps] is false from then on, until the app is started again.
 */
internal class FlightPace {
    private var frames = 0
    private var late = 0
    private var poor = 0

    val keeps: Boolean get() = poor < POOR_MOST

    /** A frame [ms] after the one before it. The first of a flight have the note or the library to put up, and do not count. */
    fun frame(ms: Float) {
        frames++
        if (frames > SKIP && ms > LATE_MS) late++
    }

    /** The flight is over. One too short to tell by leaves things as they were. */
    fun landed() {
        val told = frames - SKIP
        if (told >= FEWEST) poor = if (late * 5 > told) poor + 1 else 0
        frames = 0
        late = 0
    }

    private companion object {
        const val SKIP = 3
        const val FEWEST = 6
        const val POOR_MOST = 2

        /** More than two frames of the slowest screens. */
        const val LATE_MS = 40f
    }
}

/**
 * Efnotes: a note opens by its own book coming off the shelf: it flies to the desk, is laid just where the
 * canvas will have it, and opens there once its pages are drawn; left, it shuts and flies home. The note is
 * read meanwhile, and the work of showing it done while the book lies still, so its flight never stutters.
 */
@Stable
class BookStage internal constructor(private val app: Editor) {
    internal var going by mutableStateOf<Going?>(null)
        private set

    /** The library's answer to what stands on it for a file, now. */
    internal var shelf: ((String) -> ShelfSlot?)? = null

    /** The desk in the window, and what the toolbar will cover of it (left, top, right, bottom), in pixels. */
    internal var area by mutableStateOf(Rect.Zero)
    internal var bars: FloatArray = FloatArray(4)

    /** A book is on its way to be opened, or waits for its pages: nothing else need tell of the wait. */
    val opening: Boolean get() = going?.let { it.opening && !it.handed } == true

    /** Whether this device keeps up with books flying; where it does not, notes open and close with nothing moving. */
    private val pace = FlightPace()

    /** How much of the toolbar is up. */
    internal val bar: Float get() = going?.takeIf { it.opening }?.bar ?: 1f

    /** Whether the file at [uri] is off its shelf. */
    internal fun away(uri: String): Boolean = going?.let { !it.settling && it.slot.uri == uri && it.slot.frame != null } == true

    /** How far the library has grown toward the reader, and about which point of the window. */
    internal val nearness: Float get() = going?.look?.go ?: 0f
    internal val about: Offset get() = going?.slot?.frame?.center ?: area.center

    /** Take the book in [slot] off its shelf, to be opened; the note is asked for by whoever calls this. */
    internal fun lift(slot: ShelfSlot) {
        if (slot.frame == null || area.isEmpty || !pace.keeps) return
        val g = Going(slot, opening = true, StageLook.SHELF)
        val ratio = slot.picture?.let { it.width.toDouble() / it.height } ?: BOOK_RATIO.toDouble()
        g.place = middle(ratio.toFloat())
        // The finger is answered at once: where it will lie and its cover are made out in its first few frames.
        val lands = app.landingOf(slot.uri, ratio, slot.pages, slot.kind == CoverKind.BOOK, area.width.toInt(), area.height.toInt(), bars)
        val desk = area
        val near = g.place
        val palette = app.palette
        g.making = {
            val place = lands()?.translate(desk.left, desk.top) ?: near
            val book = looseOf(slot, ratio, place.width, palette);
            { g.aim = place; g.book = book }
        }
        going?.landed?.complete(false)
        going = g
    }

    private fun looseOf(slot: ShelfSlot, ratio: Double, width: Float, palette: Palette): LooseBook? {
        val picture = slot.picture?.takeIf { slot.kind == CoverKind.BOOK } ?: return null
        return LooseBook.shut(picture.asAndroidBitmap(), ratio, slot.pages, width.toDouble(), if (palette.isDark) 0xFFD9D3C7.toInt() else 0xFFFAF6EC.toInt(), palette.bookCover, palette.isDark)
    }

    /** Where a page of [ratio] lies when nothing better is known. */
    private fun middle(ratio: Float): Rect {
        val w = min(area.width * 0.48f, area.height * 0.7f * ratio)
        return Rect(Offset(area.center.x - w / 2f, area.center.y - w / ratio / 2f), Size(w, w / ratio))
    }

    /** Held by whoever puts a note on screen: comes back when the book it is opened from lies on the desk; false when it was sent back. */
    internal suspend fun landing(): Boolean {
        val g = going?.takeIf { it.opening } ?: return true
        return withTimeoutOrNull(2 * FLIGHT_MS.toLong()) { g.landed.await() } ?: (going === g)
    }

    /** The note asked for is on screen, or ([ok] false) would not open: its book goes back. */
    internal fun answered(ok: Boolean) {
        val g = going?.takeIf { it.opening && !it.handed } ?: return
        if (!ok) giveBack(g)
    }

    /** The reader thought better of it. */
    internal fun turnBack() {
        val g = going?.takeIf { it.opening && !it.handed } ?: return
        app.cancelOpenInProgress()
        giveBack(g)
        app.tabs.leave()
    }

    /**
     * Back was pressed on the library: true when a note was on its way out of it, which is called off
     * instead of leaving the app. The library hears of it for the moment between the tap and the
     * book, or the note, having the screen and a Back of its own.
     */
    internal fun backWhileOpening(): Boolean {
        if (opening) { turnBack(); return true }
        if (!app.opening && !app.tabs.settling && app.tabs.home) return false
        app.cancelOpenInProgress()
        app.tabs.leave()
        return true
    }

    private fun giveBack(g: Going) {
        val back = Going(g.slot, opening = false, g.look.copy(press = 0f))
        back.place = g.place
        back.book = g.book
        going = back
        g.landed.complete(false)
    }

    /** The note on screen is about to leave it for the library: its book as it lies goes home over it. */
    internal fun close() {
        if (area.isEmpty || !app.noteOpen || app.tabs.home || !pace.keeps) return
        if (going?.opening == false) return
        val split = app.secondary?.noteOpen == true
        val uri = app.shownUri
        val slot = uri?.let { shelf?.invoke(it) } ?: ShelfSlot(uri.orEmpty(), "", null, null, CoverKind.BOOK, 0, Color.Transparent, false)
        app.commitText()
        val at = IntArray(2)
        app.view.getLocationInWindow(at)
        val taken = if (split || app.canvasOpen) null else app.view.takeBook()
        val pages = if (split || app.canvasOpen || taken != null) null else app.view.takePages(PICTURE)
        val g = when {
            taken != null -> {
                val (book, pose) = taken
                Going(slot, opening = false, if (book.opens) StageLook.OPEN else StageLook.DESK).also {
                    it.book = book
                    // Its cover is not seen before it has half shut.
                    slot.picture?.asAndroidBitmap()?.let { face -> it.making = { book.dress(face, min(pose.unit, area.width / book.w)); { } } }
                    it.place = Rect(Offset(at[0] + pose.spine.toFloat(), at[1] + pose.top.toFloat()), Size((book.w * pose.unit).toFloat(), (book.h * pose.unit).toFloat()))
                }
            }
            pages != null -> Going(slot, opening = false, StageLook.DESK).also {
                val (picture, r) = pages
                it.sheet = picture.asImageBitmap()
                it.place = Rect(at[0] + r.left, at[1] + r.top, at[0] + r.right, at[1] + r.bottom)
            }
            // A canvas or two panes: only the desk goes.
            else -> Going(ShelfSlot(uri.orEmpty(), "", null, null, CoverKind.CANVAS, 0, Color.Transparent, false), opening = false, StageLook.DESK)
        }
        going?.landed?.complete(false)
        going = g
    }

    /** Runs [g]'s way to its end. */
    internal suspend fun play(g: Going) = coroutineScope {
        g.making?.let { make ->
            g.making = null
            launch {
                val done = withContext(Dispatchers.Default) { runCatching(make).getOrNull() }
                if (going === g) done?.invoke()
            }
        }
        val speed = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        var last = 0L
        var on = true
        while (on && going === g) {
            on = withFrameNanos { now ->
                val ms = if (last == 0L) 0f else (now - last) / 1e6f
                last = now
                g.real += ms
                if (!g.opening || g.t < FLIGHT_MS) pace.frame(ms)
                // A frame that came late slows the book rather than have it jump.
                val step = if (speed <= 0f) 1e6f else min(ms, 34f) / speed
                if (g.opening) open(g, step) else shut(g, step)
            }
        }
        pace.landed()
        if (going === g) going = null
    }

    /** A frame of a book being opened; false once it is over. */
    private fun open(g: Going, step: Float): Boolean {
        g.t += step
        g.look = leavingShelf(g.t)
        if (g.t >= FLIGHT_MS) g.landed.complete(true)
        g.aim?.let { g.place = if (g.look.go < 0.02f) it else nearer(g.place, it, step); if (g.place == it || g.handed) g.aim = null }
        if (!g.handed) {
            g.waiting = if (g.real < PATIENCE_MS) 0f else (g.waiting + step / 220f).coerceAtMost(1f)
            if (app.tabs.home && !app.opening && !app.tabs.settling) {
                g.idle += min(step, 34f)
                if (g.idle > IDLE_MS) { giveBack(g); return false }
            } else g.idle = 0f
            if (g.t < FLIGHT_MS || app.tabs.home || !app.noteOpen) return true
            // On screen under it: laid just where the canvas has it, and given over once its pages are drawn.
            if (g.shown < 0f) g.shown = g.real
            g.frames++
            val lies = truePlace(g)
            if (lies != null) g.aim = null
            if (lies != null) g.place = nearer(g.place, lies, step)
            val drawn = app.canvasOpen || app.view.bookDrawn()
            if (g.frames < 3 || (lies != null && g.place != lies) || (!drawn && g.real - g.shown < DRAWN_MS)) return true
            g.handed = true
            app.turnCover()
        }
        g.since += step
        g.waiting = (g.waiting - step / 160f).coerceAtLeast(0f)
        g.seen = 1f - part(g.since, 0f, if (g.onCover) HAND_COVER_MS else HAND_PAGE_MS)
        g.bar = SETTLE.transform(part(g.since, 0f, BAR_MS))
        return g.since < BAR_MS
    }

    /** Where the note on screen has what [g]'s book stands for: its cover, or else its pages. */
    private fun truePlace(g: Going): Rect? {
        val at = IntArray(2)
        if (app.canvasOpen || app.secondary?.noteOpen == true) { g.onCover = false; return null }
        app.view.getLocationInWindow(at)
        val st = app.state
        val pose = if (st.currentRow == 0) LooseBook.shutPose(st) else null
        g.onCover = pose != null && g.book != null
        if (pose != null) {
            val r = st.pageRects.firstOrNull() ?: return null
            return Rect(Offset(at[0] + pose.spine.toFloat(), at[1] + pose.top.toFloat()), Size((r.w * st.zoom).toFloat(), (r.h * st.zoom).toFloat()))
        }
        val r = app.view.pagesPlace() ?: return null
        return Rect(at[0] + r.left, at[1] + r.top, at[0] + r.right, at[1] + r.bottom)
    }

    /** A frame of a book going home; false once it stands there. */
    private fun shut(g: Going, step: Float): Boolean {
        g.t += step
        g.look = leavingDesk(g.t, g.from)
        val long = returnMs(g.from)
        // Its place may have moved, the last note written in going first; it is followed rather than jumped to.
        if (g.slot.frame != null) shelf?.invoke(g.slot.uri)?.frame?.let { now ->
            val was = g.home ?: now
            g.home = nearer(was, now, step)
        }
        if (g.slot.frame == null) {
            // No place in sight to go to: it draws back and fades.
            g.seen = 1f - soft(part(g.t, setsOff(g.from), 260f))
            return g.t < setsOff(g.from) + 260f
        }
        if (g.t >= long) {
            g.settling = true
            g.seen = 1f - part(g.t, long, SETTLE_MS)
        }
        return g.t < long + SETTLE_MS
    }

    /** [from] a frame closer to [to], and there once the rest is less than can be seen. */
    private fun nearer(from: Rect, to: Rect, step: Float): Rect {
        val k = (step / 45f).coerceIn(0f, 1f)
        val r = Rect(mix(from.left, to.left, k), mix(from.top, to.top, k), mix(from.right, to.right, k), mix(from.bottom, to.bottom, k))
        val off = maxOf(abs(r.left - to.left), abs(r.top - to.top), abs(r.right - to.right), abs(r.bottom - to.bottom))
        return if (off < 0.75f) to else r
    }

    private companion object {
        /** The size a note's pages are pictured at to leave: they shrink from the first moment. */
        const val PICTURE = 0.75f
    }
}

/** How much of a pane's toolbar is up, 0..1: it comes in as the book it belongs to is given over. Read while drawing. */
internal val LocalBarUp = compositionLocalOf<() -> Float> { { 1f } }

/** The book on its way, over the library and the note alike; it takes the whole desk. */
@Composable
internal fun BookStageLayer(editor: Editor) {
    val stage = editor.stage
    val palette = LocalPalette.current
    val density = LocalDensity.current
    val look = LocalToolbarLook.current
    val away = toolbarAway(editor)
    SideEffect {
        val px = with(density) { if (away) 0f else (barMetrics(look.size).thickness + if (look.floating) FLOAT_MARGIN else 0.dp).toPx() }
        val side = when (look.position) { ToolbarPosition.LEFT -> 0; ToolbarPosition.TOP -> 1; ToolbarPosition.RIGHT -> 2; ToolbarPosition.BOTTOM -> 3 }
        stage.bars = FloatArray(4) { if (it == side) px else 0f }
    }
    val g = stage.going
    if (g != null) LaunchedEffect(g) { stage.play(g) }
    val holds = stage.opening
    BackHandler(enabled = holds) { stage.turnBack() }
    Box(
        Modifier.fillMaxSize()
            .onGloballyPositioned { val at = it.positionInWindow(); stage.area = Rect(at, Size(it.size.width.toFloat(), it.size.height.toFloat())) }
            // While a book is on its way to open, the library under it is out of reach.
            .then(if (holds) Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } } else Modifier),
    ) {
        if (g == null) return@Box
        val layers = remember(palette) { palette.deskLayers() }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = g.look.desk * g.seen }.drawBehind { drawEfnotesDesk(layers) })
        val paper = palette.paper.toComposeColor()
        val ink = palette.text.toComposeColor()
        val face = remember(g, palette) { FaceInk(paper, ink, palette.isDark, g.slot.cloth, if (g.slot.kind == CoverKind.BOOK) g.slot.picture?.let(::boardColour) else null) }
        if (g.slot.picture != null || g.book != null || g.sheet != null || g.slot.frame != null) {
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = g.seen }) { drawGoing(g, face, stage.area.topLeft) }
        }
        if (g.opening && g.waiting > 0f) Waiting(g, stage.area.topLeft) { stage.turnBack() }
    }
}

/** What is going on, told quietly under a book whose pages take their time. */
@Composable
private fun Waiting(g: Going, origin: Offset, onCancel: () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val density = LocalDensity.current
    Column(
        Modifier
            .offset { IntOffset(0, (g.place.bottom - origin.y + 44.dp.toPx()).roundToInt()) }
            .graphicsLayer { alpha = g.waiting }
            .then(Modifier.width(with(density) { 320.dp }).offset { IntOffset((g.place.center.x - origin.x - 160.dp.toPx()).roundToInt(), 0) }),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            stringResource(R.string.opening_named, DocumentKind.stripSuffix(g.slot.name)),
            color = palette.text.toComposeColor(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        LinearProgressIndicator(Modifier.width(180.dp).height(4.dp), color = accent, trackColor = accent.copy(alpha = 0.2f), strokeCap = StrokeCap.Round)
        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel), color = accent, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
    }
}

/** Where [look] has a cover between its place on the shelf and the one on the desk, and its full height there. */
internal class StageFrame(val rect: Rect, val whole: Float)

/**
 * The cover's place at [look]: from [shelf] to [desk] by its middle, never pulled out of shape: only as much
 * of it shows as the shelf's frame has room for. [lift] is how far it rises at its highest, in pixels.
 */
internal fun stageFrame(look: StageLook, shelf: Rect, desk: Rect, lift: Float): StageFrame {
    val w = mix(shelf.width, desk.width, look.go) * (1f - (1f - PRESSED) * look.press)
    val whole = w * desk.height / desk.width
    val h = mix(whole, w * shelf.height / shelf.width, look.crop)
    val cx = mix(shelf.center.x, desk.center.x, look.go)
    val cy = mix(shelf.center.y, desk.center.y, look.go) - lift * look.high
    return StageFrame(Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f), whole)
}

private fun DrawScope.drawGoing(g: Going, face: FaceInk, origin: Offset) {
    val look = g.look
    val slot = g.slot
    val depth = if (slot.square || slot.kind == CoverKind.CANVAS) 0f else bookDepth(slot.pages).dp.toPx()
    val desk = g.place.translate(-origin.x, -origin.y)
    if (desk.width < 1f || desk.height < 1f) return
    val shelf = g.home?.let { Rect(it.left - origin.x, it.top - origin.y, it.right - origin.x - depth, it.bottom - origin.y - depth) }
        // With no place to go to it only draws back a little.
        ?: Rect(desk.center - Offset(desk.width, desk.height) * 0.36f, Size(desk.width * 0.72f, desk.height * 0.72f))
    val f = stageFrame(look, shelf, desk, 9.dp.toPx())
    val r = f.rect
    val scale = r.width / shelf.width
    val book = g.book
    val out = 1f - look.body

    // Near its shadow lies close; the higher the further and the softer.
    drawFall(r, out * 0.30f * (1f - 0.5f * look.high), 7.dp.toPx(), 3.dp.toPx(), 5.dp.toPx())
    drawFall(r, 0.34f * look.high, mix(8f, 34f, look.high).dp.toPx(), mix(4f, 24f, look.high).dp.toPx(), 6.dp.toPx())

    if (book != null && look.open > 0f) {
        val unit = r.width / book.w
        drawLoose(book, BookPose(r.left.toDouble(), r.center.y - f.whole / 2.0, unit), look.open, desk.width / book.w)
        return
    }
    if (out > 0f && depth > 0f) drawShelfBlock(r, depth, scale, face, (out * 2.2f).coerceAtMost(1f), slot.kind)
    if (book != null && look.body > 0f) {
        val unit = r.width / book.w
        val room = 24.dp.toPx() + r.width * 0.08f
        asOne(r.inflate(room), look.body * 1.8f) {
            // Cut by the shelf's frame its boards are as tall as what shows of its cover.
            withTransform({ scale(1f, r.height / f.whole, Offset(0f, r.center.y)) }) {
                drawLoose(book, BookPose(r.left.toDouble(), r.center.y - f.whole / 2.0, unit), 0f, desk.width / book.w)
            }
        }
    }
    // The shelf's own face over it, until the cover on the desk has come through.
    val cover = if (book != null) 1f - soft((look.body - 0.7f) / 0.3f) else 1f
    val sheet = g.sheet
    if (sheet != null) {
        drawSheet(sheet, r, mix(12f, 2f, look.body).dp.toPx() * scale)
        drawShelfFace(slot, g.plain, r, scale, look.crop, face, soft((1f - look.go) / 0.7f), look.body)
    } else if (cover > 0f) {
        drawShelfFace(slot, g.plain, r, scale, look.crop, face, cover, look.body)
    }
}
