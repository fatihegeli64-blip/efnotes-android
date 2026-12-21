package com.xnotes.canvas

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.xnotes.R
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import com.xnotes.core.model.TapeItem
import com.xnotes.core.pal.BlendMode
import com.xnotes.platform.AndroidRenderer
import com.xnotes.platform.MathRendering
import com.xnotes.ui.theme.bookCover
import com.xnotes.ui.theme.DeskLayer
import com.xnotes.ui.theme.deskLayers
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The on-screen canvas. Draws the document in immediate mode each frame
 * (spec 05 §6): window background, then visible pages (paper + hairline border +
 * cached background layer + cached ink). Selection overlay, the live stroke and
 * the eraser cursor are layered on top by later interaction code.
 */
class CanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var state: CanvasState? = null
        set(value) {
            field = value
            value?.let { st ->
                st.devicePxPerDp = resources.displayMetrics.density.toDouble()
                // Rasterize newly visible pages off the UI thread so scrolling never
                // stalls while a page is built; publish the surface back on the main
                // thread and ask for a repaint.
                st.runAsync = { work ->
                    val ex = cacheExecutor
                    if (ex != null && !ex.isShutdown) ex.execute(work) else work()
                }
                st.postToMain = { work -> mainHandler.post(work) }
                st.onCacheReady = { requestRender() }
            }
            invalidate()
        }

    private val mainHandler = Handler(Looper.getMainLooper())

    /** Single background thread that builds page caches; lives while the view is attached. */
    private var cacheExecutor: ExecutorService? = null

    /** Hook for overlay drawing (selection/live-stroke/eraser), set by the interaction layer. */
    var drawOverlay: ((renderer: AndroidRenderer, canvas: Canvas) -> Unit)? = null

    /** Pointer handler installed by the interaction layer. */
    var input: ((MotionEvent) -> Boolean)? = null

    /** Clean two-finger tap (finger-only, brief, near-stationary), for the configurable gesture. */
    var onTwoFingerTap: (() -> Unit)? = null

    /** Clean three-finger tap (finger-only, brief, near-stationary), for the configurable gesture. */
    var onThreeFingerTap: (() -> Unit)? = null

    /** Clean four-finger tap, for the configurable gesture. */
    var onFourFingerTap: (() -> Unit)? = null

    /** Invoked after the viewport is (re)laid out and the initial fit applied. */
    var afterLayout: (() -> Unit)? = null

    /** Hover handler (stylus/mouse hover) for the eraser cursor. */
    var hover: ((MotionEvent) -> Boolean)? = null

    /** Stylus side-button presses (generic-motion stream), for pens that don't put it in the touch buttonState. */
    var genericMotion: ((MotionEvent) -> Unit)? = null

    /** The inline flow text input surface (IME mirror), installed by the Editor. */
    var flowInput: FlowInput? = null

    /** Hardware keys arriving while this view holds focus (flow text sessions), fed to the Editor. */
    var onKey: ((android.view.KeyEvent) -> Boolean)? = null

    override fun onCheckIsTextEditor(): Boolean = flowInput?.sessionActive == true

    override fun onCreateInputConnection(outAttrs: android.view.inputmethod.EditorInfo): android.view.inputmethod.InputConnection? {
        val input = flowInput
        if (input == null || !input.sessionActive) return null
        return input.createInputConnection(outAttrs)
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean =
        onKey?.invoke(event) == true || super.onKeyDown(keyCode, event)

    /** Transparent debug HUD (frame rate / cache / heap), toggled by a four-finger tap. */
    val debugOverlay = DebugOverlay()

    /** Whether the canvas scrollbar is shown (the View menu's per-note toggle). */
    var scrollbarEnabled = false

    /** Invoked after a scrollbar drag moved the view, so the host can refresh (page indicator). */
    var onScrollbarScrolled: (() -> Unit)? = null

    // Scrollbar drag state; the thumb is tracked as a fraction so fast drags don't drift.
    private var scrollbarDragging = false
    private var scrollbarFrac = 0.0
    private var scrollbarLastY = 0f
    private val scrollbarPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scrollbarText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val scrollbarLabelFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scrollbarLabelEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    /** The Corners preference's scale, so the page label beside the thumb curves like the chrome. */
    var cornerScale = 1f

    // The page outline sits on whole device pixels, so it needs no antialiasing.
    private val borderPaint = Paint()

    // Reused paints for the elastic "pull to add page" badge, so onDraw allocates nothing.
    private val overscrollStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val overscrollText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val pullLabel = context.getString(R.string.pull_to_add_page)
    private val releaseLabel = context.getString(R.string.release_to_add_page)
    private val overscrollArc = RectF()

    /**
     * Low-rate repaint while the HUD is visible. The canvas only repaints on interaction,
     * so without this the frame-rate line would freeze at its last value when idle instead
     * of falling to 0. Runs only while [DebugOverlay.enabled]; costs nothing otherwise.
     */
    private val debugTick = object : Runnable {
        override fun run() {
            if (!debugOverlay.enabled) return
            requestRender() // vsync-aligned repaint, like scroll/cache-ready; a plain invalidate() does
                            // not reliably repaint this Compose-hosted view while idle, which froze the HUD
            mainHandler.postDelayed(this, DEBUG_TICK_MS)
        }
    }

    /** (Re)start the HUD's idle repaint loop when it's showing; safe to call repeatedly. */
    /** Shows or hides the debug overlay. */
    fun toggleDebug() {
        debugOverlay.toggle()
        startDebugTick()
        requestRender()
    }

    private fun startDebugTick() {
        mainHandler.removeCallbacks(debugTick)
        if (debugOverlay.enabled) mainHandler.postDelayed(debugTick, DEBUG_TICK_MS)
    }

    // --- four-finger-tap recognition (toggles the debug HUD) ---
    private var gestureDownMs = 0L
    private var gestureMaxPointers = 0
    private var fourFingerActive = false
    private var fourCx = 0f
    private var fourCy = 0f
    private var fourMoved = false

    // --- two/three-finger-tap recognition (configurable gesture actions) ---
    private val fingerTaps = MultiFingerTap()

    init {
        isFocusableInTouchMode = true
        setWillNotDraw(false)
    }

    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (trackScrollbar(event)) return true
        if (trackFourFingerTap(event)) return true
        if (trackMultiFingerTap(event)) return true
        return input?.invoke(event) ?: super.onTouchEvent(event)
    }

    // --- canvas scrollbar (View menu toggle; drawn in [onDraw], dragged like the sidebar's) ---
    // Continuous mode: a vertical bar at the right edge mapping the scroll. Paginated mode: a
    // horizontal scrubber along the bottom whose thumb is the current row; dragging snaps per row.

    /** True when the scrollbar has anything to scroll for the current view. */
    private fun scrollbarActive(st: CanvasState): Boolean = scrollbarEnabled &&
        if (st.verticalScroll) st.maxScrollY() > st.minScrollY() else st.rowRanges().size > 1

    /** Thumb length (viewport px): the viewport's share of the content, floored for grabbability. */
    private fun scrollbarThumb(st: CanvasState): Float {
        val minThumb = SCROLLBAR_MIN_THUMB_DP * resources.displayMetrics.density
        if (!st.verticalScroll) {
            val track = st.clearW.toFloat()
            val rows = st.rowRanges().size.coerceAtLeast(1)
            return (track / rows).coerceAtLeast(minThumb).coerceAtMost(track)
        }
        val track = st.clearH.toFloat()
        val share = (st.clearH / (st.contentH * st.zoom)).toFloat().coerceAtMost(1f)
        return (track * share).coerceAtLeast(minThumb).coerceAtMost(track)
    }

    /** The thumb's 0..1 position for the current view. */
    private fun scrollbarFraction(st: CanvasState): Double =
        if (st.verticalScroll) {
            ((st.scrollY - st.minScrollY()) / (st.maxScrollY() - st.minScrollY())).coerceIn(0.0, 1.0)
        } else {
            val last = (st.rowRanges().size - 1).coerceAtLeast(1)
            st.currentRow.toDouble() / last
        }

    /**
     * Capture and drive a drag that starts on the scrollbar's thumb (right edge, or the bottom
     * edge in paginated mode); the rest of the edge goes to the page. Deltas accumulate into a locally tracked fraction (seeded from
     * the current position) and map back onto the scroll — or snap per row in paginated mode —
     * exactly like the side panel's scrollbar; once a drag is live every event is consumed
     * until the finger lifts so no ink is drawn under the bar.
     */
    private fun trackScrollbar(e: MotionEvent): Boolean {
        val st = state ?: return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!scrollbarActive(st)) return false
                val d = resources.displayMetrics.density
                val thumb = scrollbarThumb(st)
                val frac = scrollbarFraction(st).toFloat()
                val grabbed = if (st.verticalScroll) {
                    val start = ScrollbarMath.thumbStart(st.insetTop.toFloat(), st.clearH.toFloat(), thumb, frac)
                    ScrollbarMath.onThumb(e.y, (st.viewportW - st.insetRight).toFloat() - e.x, start, thumb, SCROLLBAR_TOUCH_DP * d, SCROLLBAR_SLOP_DP * d)
                } else {
                    val start = ScrollbarMath.thumbStart(st.insetLeft.toFloat(), st.clearW.toFloat(), thumb, frac)
                    ScrollbarMath.onThumb(e.x, (st.viewportH - st.insetBottom).toFloat() - e.y, start, thumb, SCROLLBAR_TOUCH_DP * d, SCROLLBAR_SLOP_DP * d)
                }
                if (!grabbed) return false
                scrollbarDragging = true
                scrollbarLastY = if (st.verticalScroll) e.y else e.x
                scrollbarFrac = scrollbarFraction(st)
                requestRender()
                return true
            }
            MotionEvent.ACTION_MOVE -> if (scrollbarDragging) {
                val pos = if (st.verticalScroll) e.y else e.x
                val delta = pos - scrollbarLastY
                scrollbarLastY = pos
                val track = if (st.verticalScroll) st.clearH.toFloat() else st.clearW.toFloat()
                val travel = track - scrollbarThumb(st)
                if (delta != 0f && travel > 0f) {
                    scrollbarFrac = (scrollbarFrac + delta / travel).coerceIn(0.0, 1.0)
                    if (st.verticalScroll) {
                        st.scrollY = st.minScrollY() + scrollbarFrac * (st.maxScrollY() - st.minScrollY())
                        st.clampScroll()
                        onScrollbarScrolled?.invoke()
                    } else {
                        val rows = st.rowRanges()
                        val target = (scrollbarFrac * (rows.size - 1)).toInt().coerceIn(0, rows.lastIndex)
                        if (target != st.currentRow) {
                            st.goToPage(rows[target].first)
                            onScrollbarScrolled?.invoke()
                        }
                    }
                    requestRender()
                }
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP ->
                if (scrollbarDragging) return true // extra fingers never reach the canvas mid-drag
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (scrollbarDragging) {
                scrollbarDragging = false
                requestRender()
                return true
            }
        }
        return false
    }

    /** Draw the scrollbar thumb (round-ended, dim; accent while dragged, with the page beside it). */
    private fun drawScrollbar(canvas: Canvas, st: CanvasState) {
        if (!scrollbarActive(st)) return
        val d = resources.displayMetrics.density
        val barW = SCROLLBAR_WIDTH_DP * d
        val thumb = scrollbarThumb(st)
        val frac = scrollbarFraction(st).toFloat()
        scrollbarPaint.color = (if (scrollbarDragging) st.palette.accent else st.palette.textDim).toArgb()
        // Inside the clear area, so a floating toolbar never sits on it.
        val right = (st.viewportW - st.insetRight).toFloat()
        val bottom = (st.viewportH - st.insetBottom).toFloat()
        val r = barW / 2f
        if (st.verticalScroll) {
            val top = ScrollbarMath.thumbStart(st.insetTop.toFloat(), st.clearH.toFloat(), thumb, frac)
            canvas.drawRoundRect(right - barW, top, right, top + thumb, r, r, scrollbarPaint)
            if (scrollbarDragging) drawScrollbarPage(canvas, st, right - barW, top + thumb / 2f, vertical = true)
        } else {
            val left = ScrollbarMath.thumbStart(st.insetLeft.toFloat(), st.clearW.toFloat(), thumb, frac)
            canvas.drawRoundRect(left, bottom - barW, left + thumb, bottom, r, r, scrollbarPaint)
            if (scrollbarDragging) drawScrollbarPage(canvas, st, left + thumb / 2f, bottom - barW, vertical = false)
        }
    }

    /** The page in view as "12 / 40": left of a vertical thumb whose inner edge is [x] and middle [y], or above a flat one. */
    private fun drawScrollbarPage(canvas: Canvas, st: CanvasState, x: Float, y: Float, vertical: Boolean) {
        val count = st.pageRects.size
        if (count == 0) return
        val d = resources.displayMetrics.density
        val label = "${st.currentPageIndex() + 1} / $count"
        scrollbarText.textSize = 13f * resources.configuration.fontScale * d
        scrollbarText.color = st.palette.text.toArgb()
        val w = scrollbarText.measureText(label) + 24f * d
        val h = 28f * d
        val gap = 8f * d
        val clearL = st.insetLeft.toFloat()
        val clearT = st.insetTop.toFloat()
        val left: Float
        val top: Float
        if (vertical) {
            left = x - gap - w
            top = (y - h / 2f).coerceIn(clearT, (clearT + st.clearH.toFloat() - h).coerceAtLeast(clearT))
        } else {
            left = (x - w / 2f).coerceIn(clearL, (clearL + st.clearW.toFloat() - w).coerceAtLeast(clearL))
            top = y - gap - h
        }
        val r = (16f * cornerScale * d).coerceAtMost(h / 2f)
        scrollbarLabelFill.color = st.palette.panel.toArgb()
        scrollbarLabelEdge.color = st.palette.border.toArgb()
        scrollbarLabelEdge.strokeWidth = d
        canvas.drawRoundRect(left, top, left + w, top + h, r, r, scrollbarLabelFill)
        canvas.drawRoundRect(left + d / 2f, top + d / 2f, left + w - d / 2f, top + h - d / 2f, r, r, scrollbarLabelEdge)
        val fm = scrollbarText.fontMetrics
        canvas.drawText(label, left + w / 2f, top + h / 2f - (fm.ascent + fm.descent) / 2f, scrollbarText)
    }

    /**
     * Watch the touch stream for a clean four-finger tap. Once a 4th finger lands we
     * cancel whatever gesture the interaction layer began (e.g. a pinch) and swallow the
     * rest of the gesture; on a quick, near-stationary release with exactly four fingers
     * we call [onFourFingerTap]. Returns true when the event was consumed here (so the
     * caller must not forward it to the interaction layer).
     */
    private fun trackFourFingerTap(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureDownMs = e.eventTime
                gestureMaxPointers = 1
                fourFingerActive = false
                fourMoved = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                gestureMaxPointers = maxOf(gestureMaxPointers, e.pointerCount)
                if (!fourFingerActive && e.pointerCount >= 4) {
                    fourFingerActive = true
                    val (cx, cy) = centroid(e)
                    fourCx = cx; fourCy = cy
                    cancelInteraction(e) // abort the pinch the controller already started
                }
                if (fourFingerActive) return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (fourFingerActive) {
                    val (cx, cy) = centroid(e)
                    if (kotlin.math.hypot((cx - fourCx).toDouble(), (cy - fourCy).toDouble()) > TAP_SLOP) {
                        fourMoved = true
                    }
                    return true
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (fourFingerActive) return true // wait for the last finger to lift
            }
            MotionEvent.ACTION_UP -> {
                if (fourFingerActive) {
                    fourFingerActive = false
                    val quick = e.eventTime - gestureDownMs <= TAP_TIMEOUT_MS
                    if (quick && !fourMoved && gestureMaxPointers == 4) onFourFingerTap?.invoke()
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                if (fourFingerActive) {
                    fourFingerActive = false
                    return true
                }
            }
        }
        return false
    }

    private fun centroid(e: MotionEvent): Pair<Float, Float> {
        var sx = 0f; var sy = 0f
        for (i in 0 until e.pointerCount) { sx += e.getX(i); sy += e.getY(i) }
        return sx / e.pointerCount to sy / e.pointerCount
    }

    /** Forward a synthetic CANCEL so the interaction layer abandons its in-flight gesture. */
    private fun cancelInteraction(e: MotionEvent) {
        val cancel = MotionEvent.obtain(e)
        cancel.action = MotionEvent.ACTION_CANCEL
        input?.invoke(cancel)
        cancel.recycle()
    }

    /** Fire the configured two/three-finger tap, cancelling the pinch it began; true when consumed. */
    private fun trackMultiFingerTap(e: MotionEvent): Boolean {
        val cb = when (fingerTaps.tapEndedBy(e)) {
            2 -> onTwoFingerTap
            3 -> onThreeFingerTap
            else -> null
        } ?: return false
        cancelInteraction(e)
        cb()
        return true
    }

    override fun onHoverEvent(event: MotionEvent): Boolean =
        hover?.invoke(event) ?: super.onHoverEvent(event)

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        genericMotion?.invoke(event)
        return super.onGenericMotionEvent(event)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (cacheExecutor?.isShutdown != false) {
            cacheExecutor = Executors.newSingleThreadExecutor { r ->
                Thread(r, "xnotes-cache").apply { isDaemon = true }
            }
        }
        startDebugTick() // resume the HUD ticker if it was left enabled across a detach/reattach
    }

    override fun onDetachedFromWindow() {
        cacheExecutor?.shutdown()
        mainHandler.removeCallbacks(debugTick)
        mainHandler.removeCallbacks(sharpDebounce)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val st = state ?: return
        st.viewportW = w
        st.viewportH = h
        st.relayout()
        st.followEdgeMove(oldw, oldh)
        if (!st.didInitialFit && w > 0 && h > 0) {
            st.establishInitialView()
        } else if (w != oldw && w > 0) {
            st.reflowFitWidthForResize() // sidebar opened/closed: re-fit to the new width
        }
        st.clampScroll()
        afterLayout?.invoke()
        invalidate()
    }

    // Efnotes: the desk behind the pages is a soft blue wash with light clouds, like the web app (light theme).
    private var deskW = 0
    private var deskH = 0
    private var deskLayersUsed: List<DeskLayer>? = null
    private val deskPaints = ArrayList<Paint>()

    /** Efnotes: the desk behind the book, washed in the theme colour as the desk style asks. */
    private fun drawDesk(canvas: Canvas, st: CanvasState) {
        if (width <= 0 || height <= 0) {
            canvas.drawColor(st.palette.desk.toArgb())
            return
        }
        val layers = st.palette.deskLayers()
        if (width != deskW || height != deskH || layers != deskLayersUsed) {
            deskW = width; deskH = height; deskLayersUsed = layers
            val w = width.toFloat(); val h = height.toFloat(); val m = maxOf(w, h)
            val tile = android.graphics.Shader.TileMode.CLAMP
            deskPaints.clear()
            for (l in layers) deskPaints += Paint(Paint.DITHER_FLAG).apply {
                when (l) {
                    is DeskLayer.Fill -> color = l.color.toArgb()
                    is DeskLayer.Linear -> shader = android.graphics.LinearGradient(
                        0f, 0f, w * l.toX, h * l.toY,
                        l.colors.map { it.toArgb() }.toIntArray(), l.stops.toFloatArray(), tile,
                    )
                    is DeskLayer.Cloud -> shader = android.graphics.RadialGradient(
                        w * l.x, h * l.y, m * l.radius, l.color.withAlpha(l.alpha).toArgb(), l.color.withAlpha(0).toArgb(), tile,
                    )
                }
            }
        }
        for (p in deskPaints) canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
    }

    override fun onDraw(canvas: Canvas) {
        val st = state ?: return
        drawDesk(canvas, st)
        // Room made and its page's caches rebuilt to hold it: the page draws as any other again.
        st.roomView?.let { v -> if (!v.live && st.roomSettled(v.page)) st.roomView = null }
        val room = st.roomView

        // Efnotes: a paginated turn between two rows is drawn as a leaf turning on the book's spine.
        // A pinch's edge give also sets the pull, but a zoom is no turn: the book stays as it is.
        val pinching = st.zoomingInProgress
        val turnRow = if (room == null && !pinching && !st.verticalScroll && st.flipOffsetX != 0.0) st.linkedNeighbourRow() else null
        if (turnRow != null) {
            drawBookTurn(canvas, st, turnRow)
            drawScrollbar(canvas, st)
            st.prefetchAndPrune()
            return
        }
        if (!st.verticalScroll) {
            // The cover stays put while a row is pulled at the note's ends: drawn where the row rests.
            drawBookCover(canvas, st, st.currentRow, if (pinching) st.origin() else st.origin() + Pt(st.flipOffsetX, 0.0))
        }

        val r = AndroidRenderer(canvas).apply { mathPace = MathRendering.Pace.LIVE }
        val origin = st.origin()
        r.save()
        r.translate(origin.x, origin.y)
        r.scale(st.zoom, st.zoom)

        val visible = st.visibleContentRect()
        // Paginated mode shows only the current row; neighbours never draw. Iterate the range
        // directly instead of scanning every page on every animation frame in a large document.
        val drawable = st.drawablePageRange()

        for (i in drawable) {
            val pr = st.pageRects.getOrNull(i) ?: continue
            if (!pr.intersects(visible)) continue
            val page = st.document.pages[i]
            if (room != null && room.page === page) {
                drawRoomPage(r, st, page, pr, room, visible)
                continue
            }

            drawPage(r, st, page, pr, visible)
        }
        r.restore()

        // Draw the adjacent spread throughout the gesture and settlement animation,
        // with clipping to the actual viewport and no stale sharp overlay.
        val neighbour = st.linkedNeighbourRow()?.let { it to st.linkedNeighbourOffset(it) }
        neighbour?.let { (neighbourRow, offset) ->
            // The neighbour is positioned relative to the current page and viewport;
            // clipping here avoids painting the offscreen part of the strip.
            canvas.save()
            canvas.clipRect(0f, 0f, st.viewportW.toFloat(), st.viewportH.toFloat())
            r.save()
                r.translate(origin.x + offset.x, origin.y + offset.y)
                r.scale(st.zoom, st.zoom)
                val neighbourOriginX = origin.x + offset.x
                val neighbourOriginY = origin.y + offset.y
                val neighbourVisible = Rect.fromPoints(
                    Pt(-neighbourOriginX / st.zoom, -neighbourOriginY / st.zoom),
                    Pt((st.viewportW - neighbourOriginX) / st.zoom, (st.viewportH - neighbourOriginY) / st.zoom),
                )
                for (i in st.rowRanges()[neighbourRow]) {
                    val pr = st.pageRects.getOrNull(i) ?: continue
                    if (!pr.intersects(neighbourVisible)) continue
                    drawPage(r, st, st.document.pages[i], pr, neighbourVisible)
                }
                r.restore()
                canvas.restore()
        }

        // Past the resolution cap, cover the (soft, capped) page caches with a razor-sharp,
        // full-resolution render of just the viewport. While panning we slide the previous sharp
        // render with the content (so short pans stay sharp) and let the soft cache show only in
        // the strip panning into view; once the view settles we re-render the sharp viewport for
        // the new area. A zoom change drops back to the soft caches until the settle re-render.
        // Room being drawn moves part of a page off what any sharp frame shows, so the soft caches serve until it settles.
        if (room == null && st.isPastResolutionCap() && !st.pageFlipAnimating && st.flipOffsetX == 0.0) {
            val blit = st.sharpViewportBlit()
            if (blit != null) {
                val dw = blit.base.width * blit.scale
                val dh = blit.base.height * blit.scale
                r.drawRaster(blit.base, Rect(blit.dx, blit.dy, dw, dh))
                // A lifted flow and the formulas are absent from the sharp ink layer
                // too: draw them live between the sharp base and sharp ink so the
                // stack order holds. Clipped to the blit's own rect: outside it the
                // page loop's live pass already painted them, and a second
                // (translucent) chip on top reads as a lighter band while the slid
                // sharp frame settles.
                if (st.flowLifted || st.paintMath != null || st.paintLiftedUnderText != null) {
                    r.withSave {
                        r.clipRect(Rect(blit.dx, blit.dy, dw, dh))
                        r.translate(origin.x, origin.y)
                        r.scale(st.zoom, st.zoom)
                        for (i in drawable) {
                            val pr = st.pageRects.getOrNull(i) ?: continue
                            if (!pr.intersects(visible)) continue
                            val page = st.document.pages[i]
                            r.withSave {
                                r.clipRect(pr)
                                r.translate(pr.left, pr.top)
                                paintUnderInk(r, st, page, st.displayRectToPage(page, visible.translate(-pr.left, -pr.top)))
                            }
                        }
                    }
                }
                r.drawRaster(blit.ink, Rect(blit.dx, blit.dy, dw, dh))
                mainHandler.removeCallbacks(sharpDebounce)
                // Off the exact rendered view (panned or zoomed): re-render for where we settle.
                val exact = blit.scale == 1.0 && blit.dx == 0.0 && blit.dy == 0.0
                if (!exact) mainHandler.postDelayed(sharpDebounce, SHARP_SETTLE_MS)
            } else {
                mainHandler.removeCallbacks(sharpDebounce)
                mainHandler.postDelayed(sharpDebounce, SHARP_SETTLE_MS)
            }
        } else if (!st.pageFlipAnimating && st.flipOffsetX == 0.0) {
            mainHandler.removeCallbacks(sharpDebounce)
            st.clearSharpViewport()
        }

        // Highlighters composite here, over the finished page (paper + background + ink), so
        // their MULTIPLY blend darkens against everything beneath instead of washing it out —
        // matching the live preview. They're few and drawn at screen resolution (so crisp at
        // any zoom); pen/calligraphy ink stays cached underneath.
        r.withSave {
            r.translate(origin.x, origin.y)
            r.scale(st.zoom, st.zoom)
            for (i in drawable) {
                val pr = st.pageRects.getOrNull(i) ?: continue
                if (!pr.intersects(visible)) continue
                val page = st.document.pages[i]
                // Page-space visible rect, so off-band highlighters on a tall page skip the composite.
                val visLocal = st.displayRectToPage(page, visible.translate(-pr.left, -pr.top))
                if (room != null && room.live && room.page === page) {
                    drawRoomHighlighters(r, st, page, pr, room)
                    continue
                }
                r.withSave {
                    r.clipRect(pr)
                    r.translate(pr.left, pr.top)
                    st.applyPageTransform(r, page)
                    for ((k, item) in page.items.withIndex()) {
                        if (item is Stroke && item.isHighlighterInk() && !st.isLiftedItem(item) &&
                            item.bounds().intersects(visLocal)
                        ) {
                            // Blit the pre-rendered opaque ribbon at the ink's alpha and blend,
                            // instead of re-tessellating the ribbon every frame.
                            val hc = st.highlighterCacheFor(item, page)
                            val faint = if (st.fade?.fades(item) == true) com.xnotes.core.audio.InkFade.ALPHA else 1.0
                            // Composited over the finished page, so tape laid over it has to be cut out by hand.
                            val covers = coveringTapes(st, page.items, k, item.bounds())
                            r.withSave {
                                if (covers != null) r.clipOutPolygons(covers)
                                r.drawRasterBlended(hc.surface, hc.cover, item.renderColor.a / 255.0 * faint, item.blendMode)
                            }
                        }
                    }
                }
            }
        }

        // Outlines go on last, over each page's soft edge and the sharp viewport alike.
        if (st.pageBorders) {
            borderPaint.color = st.palette.paperBorder.toArgb()
            for (i in drawable) {
                val pr = st.pageRects.getOrNull(i) ?: continue
                if (pr.intersects(visible)) drawPageBorder(canvas, pr, st.zoom, origin)
            }
            neighbour?.let { (row, offset) ->
                for (i in st.rowRanges()[row]) {
                    st.pageRects.getOrNull(i)?.let { drawPageBorder(canvas, it, st.zoom, origin + offset) }
                }
            }
        }

        if (!st.verticalScroll) drawSpineShade(canvas, st, st.currentRow, origin)

        drawOverlay?.invoke(r, canvas)

        // Elastic "pull past the end to add a page" affordance, on top of everything (viewport space).
        if (st.overscrollY > 1.0) {
            drawOverscrollIndicator(canvas, st)
        } else if (!st.readOnly && !st.verticalScroll && st.flipOffsetX > 1.0 && st.currentRow >= st.rowRanges().size - 1) {
            drawFlipAddPageIndicator(canvas, st)
        }

        drawScrollbar(canvas, st)

        st.prefetchAndPrune()

        // Debug HUD on top, reading the just-pruned cache state (viewport space).
        debugOverlay.sampleFrame(System.nanoTime())
        debugOverlay.draw(r, st)

        // A formula still being set shimmers in its place; keep the sweep moving until it lands.
        if (r.standIns > 0) postInvalidateDelayed(SHIMMER_FRAME_MS)
    }

    /**
     * One page as its caches hold it: paper, the background bands, what goes live under the ink, then
     * the ink bands. Bands missing where the page shows in [visible] (content space) are asked for.
     */
    // ---- Efnotes book: the cover behind a paginated row, the spine's shade, and the page turn ----

    private val coverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F3D68.toInt() }
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** A row's pages on screen (viewport px), with the row's content-space origin at [origin]. */
    private fun rowOnScreen(st: CanvasState, row: Int, origin: Pt): RectF? {
        val rows = st.rowRanges()
        if (row !in rows.indices) return null
        val b = st.rowBounds(rows[row])
        return RectF(
            (origin.x + b.left * st.zoom).toFloat(), (origin.y + b.top * st.zoom).toFloat(),
            (origin.x + b.right * st.zoom).toFloat(), (origin.y + b.bottom * st.zoom).toFloat(),
        )
    }

    /** The hard cover behind a row: a calm dark board, round cornered, showing a little past the pages. */
    private fun drawBookCover(canvas: Canvas, st: CanvasState, row: Int, origin: Pt) {
        drawBoard(canvas, st, bookOnScreen(st, row, origin) ?: return)
    }

    /** The board under [r] (the pages it holds, viewport px), lifted off the desk by a soft shadow. */
    private fun drawBoard(canvas: Canvas, st: CanvasState, r: RectF) {
        val dp = st.devicePxPerDp.toFloat()
        val padX = 6f * dp
        val padY = 9f * dp
        coverPaint.color = st.palette.bookCover.toArgb()
        coverPaint.setShadowLayer(14f * dp, 0f, 4f * dp, if (st.palette.isDark) 0x66000000 else 0x2E000000)
        canvas.drawRoundRect(r.left - padX, r.top - padY, r.right + padX, r.bottom + padY, 10f * dp, 10f * dp, coverPaint)
        coverPaint.clearShadowLayer()
    }

    /** The book around a row: the open spread, or a lone page alone, as a closed book lies (the cover
     *  in the middle of the desk). */
    private fun bookOnScreen(st: CanvasState, row: Int, origin: Pt): RectF? {
        val rows = st.rowRanges()
        if (row !in rows.indices) return null
        if (rows[row].count() >= 2) return rowOnScreen(st, row, origin)
        return leafRect(st, rows[row].toList(), origin)
    }

    /** Where a row's leaves fold: between its two pages, or [forward] the single page's left edge (else its right). */
    private fun spineX(st: CanvasState, row: Int, origin: Pt, forward: Boolean): Float? {
        val rows = st.rowRanges()
        if (row !in rows.indices) return null
        val range = rows[row]
        if (range.count() >= 2) {
            val a = st.pageRects.getOrNull(range.first) ?: return null
            val b = st.pageRects.getOrNull(range.first + 1) ?: return null
            return (origin.x + (a.right + b.left) / 2.0 * st.zoom).toFloat()
        }
        val pr = st.pageRects.getOrNull(range.first) ?: return null
        return (origin.x + (if (forward) pr.left else pr.right) * st.zoom).toFloat()
    }

    /** The soft valley down the middle of an open two-page spread. */
    private fun drawSpineShade(canvas: Canvas, st: CanvasState, row: Int, origin: Pt) {
        val rows = st.rowRanges()
        if (row !in rows.indices || rows[row].count() < 2) return
        val r = rowOnScreen(st, row, origin) ?: return
        val x = spineX(st, row, origin, true) ?: return
        val w = 22f * st.devicePxPerDp.toFloat()
        for (side in intArrayOf(-1, 1)) {
            val far = x + side * w
            shadePaint.shader = android.graphics.LinearGradient(x, 0f, far, 0f, 0x26000000, 0x00000000, android.graphics.Shader.TileMode.CLAMP)
            canvas.drawRect(minOf(x, far), r.top, maxOf(x, far), r.bottom, shadePaint)
        }
        shadePaint.shader = null
    }

    private fun drawPagesAt(canvas: Canvas, st: CanvasState, pages: List<Int>, origin: Pt) {
        if (pages.isEmpty()) return
        val r = AndroidRenderer(canvas).apply { mathPace = MathRendering.Pace.LIVE }
        r.save()
        r.translate(origin.x, origin.y)
        r.scale(st.zoom, st.zoom)
        for (i in pages) {
            val pr = st.pageRects.getOrNull(i) ?: continue
            drawPage(r, st, st.document.pages[i], pr, pr)
        }
        r.restore()
    }

    /**
     * The turn, like a paper page in the hand: the leaf folds along a slanting line as its outer
     * bottom corner is carried over the spine, its back showing on the flap that lies over it, with
     * soft shadows along the fold. The row being left and the one arriving rest where they lie in the
     * book; opening or closing the book slides it over to its spine and eases the zoom from the closed
     * book's fit to the open one's. How far it has turned follows the drag and the settle
     * ([CanvasState.flipOffsetX] over the travel).
     */
    private fun drawBookTurn(canvas: Canvas, st: CanvasState, toRow: Int) {
        val rows = st.rowRanges()
        val from = st.currentRow
        if (from !in rows.indices || toRow !in rows.indices) return
        val sign = if (st.flipOffsetX > 0.0) 1.0 else -1.0
        val forward = sign > 0
        val travel = st.linkedPageTravel(toRow).coerceAtLeast(1.0)
        val p = (kotlin.math.abs(st.flipOffsetX) / travel).coerceIn(0.0, 1.0).toFloat()
        val zF = st.zoom
        val zT = st.landingZoom(toRow)
        val sameZoom = kotlin.math.abs(zT - zF) < 1e-9
        val restFrom = st.origin() + Pt(st.flipOffsetX, 0.0)
        val restTo = if (sameZoom) {
            st.origin() + st.linkedNeighbourOffset(toRow) + Pt(st.flipOffsetX - travel * sign, 0.0)
        } else st.restOrigin(toRow, zT)

        // Where the leaves fold in each row (content x), and where that lies on screen at rest. A closed
        // book lies in the middle of the desk and an open one has its spine there, so opening or closing
        // slides the book; between spreads, or between single pages, the fold stays put.
        val cF = spineContent(st, from, forward) ?: return
        var cT = spineContent(st, toRow, !forward) ?: return
        val reshapes = rows[from].count() >= 2 || rows[toRow].count() >= 2 || !sameZoom
        val sF = restFrom.x + cF * zF
        if (!reshapes) cT = (sF - restTo.x) / zT
        val sT = restTo.x + cT * zT
        val topF = st.rowBounds(rows[from]).top
        val topT = st.rowBounds(rows[toRow]).top
        val yF = restFrom.y + topF * zF
        val yT = restTo.y + topT * zT
        val s = smoothStep(p).toDouble()
        val z = zF + (zT - zF) * s
        val spineD = sF + (sT - sF) * s
        val top = yF + (yT - yF) * s
        val oF = Pt(spineD - cF * z, top - topF * z)
        val oT = Pt(spineD - cT * z, top - topT * z)
        val spine = spineD.toFloat()

        // The leaf: the pages of the row being left past the fold; its back: the arriving pages before it.
        fun centre(i: Int) = st.pageRects.getOrNull(i)?.centerX
        val pagesF = rows[from].toList()
        val pagesT = rows[toRow].toList()
        val front = pagesF.filter { i -> centre(i)?.let { if (forward) it > cF else it < cF } == true }
        val back = pagesT.filter { i -> centre(i)?.let { if (forward) it < cT else it > cT } == true }
        val stillFrom = pagesF - front.toSet()
        val stillTo = pagesT - back.toSet()

        val dp = st.devicePxPerDp.toFloat()
        val frontR = pagesOnScreen(st, front, oF, z)
        val backR = pagesOnScreen(st, back, oT, z)

        // The board under the book grows and shrinks with it: under every page lying still, under the
        // leaf as it leaves its side, and under its back as it arrives on the other.
        var board: RectF? = null
        fun hold(r: RectF?) { if (r != null) board = board?.apply { union(r) } ?: RectF(r) }
        fun fromSpine(r: RectF?, g: Float): RectF? = r?.let {
            val far = if (it.centerX() < spine) it.left else it.right
            val x = spine + (far - spine) * g
            RectF(minOf(spine, x), it.top, maxOf(spine, x), it.bottom)
        }
        hold(pagesOnScreen(st, stillFrom, oF, z))
        hold(pagesOnScreen(st, stillTo, oT, z))
        hold(fromSpine(frontR, smoothStep(((1f - p) * 2.5f).coerceAtMost(1f))))
        hold(fromSpine(backR, smoothStep((p * 2.5f).coerceAtMost(1f))))
        val book = board
        if (book != null) drawBoard(canvas, st, book)

        drawPagesAtZoom(canvas, st, stillFrom, oF, z)
        drawPagesAtZoom(canvas, st, stillTo, oT, z)
        // The valley down the middle of the open book.
        if (book != null && (rows[from].count() >= 2 || rows[toRow].count() >= 2)) {
            val w = 22f * dp
            for (k in intArrayOf(-1, 1)) {
                val far = spine + k * w
                shadePaint.shader = android.graphics.LinearGradient(spine, 0f, far, 0f, 0x26000000, 0x00000000, android.graphics.Shader.TileMode.CLAMP)
                canvas.drawRect(minOf(spine, far), book.top, maxOf(spine, far), book.bottom, shadePaint)
            }
            shadePaint.shader = null
        }

        // The leaf turns about the spine like a sheet of paper in the hand: the front rises until it
        // stands edge on, then its back lays down on the other side. It turns a little askew, so the
        // free edge runs slanting (its top leftmost, either way), and the face darkens as it turns
        // from the light.
        val edge = (kotlin.math.acos((1.0 - 2.0 * p).coerceIn(-1.0, 1.0)) / Math.PI).toFloat()
        val angle = (0.5f * p + 0.5f * edge) * 180f
        val showFront = angle < 90f
        val face = if (showFront) front else back
        val faceOrigin = if (showFront) oF else oT
        // The side the face lies on at rest: the front where it starts, the back where it lands.
        val side = if (showFront == forward) 1f else -1f
        val pageW = (frontR ?: backR)?.width() ?: return
        val pageTop = (frontR ?: backR)!!.top
        val pageBottom = (frontR ?: backR)!!.bottom
        val lr = pagesOnScreen(st, face, faceOrigin, z)
            ?: if (side > 0) RectF(spine, pageTop, spine + pageW, pageBottom) else RectF(spine - pageW, pageTop, spine, pageBottom)
        if (lr.width() < 2f || lr.height() < 2f) return
        val bmp = leafBitmap(st, face) ?: return
        // How far this face has turned from flat on its own side, and how much further its bottom is.
        val theta = Math.toRadians((if (showFront) angle else 180f - angle).toDouble())
        val wave = kotlin.math.sin(Math.PI * p)
        val twist = -side * 0.5 * wave

        // The leaf's shadow down the spine over the page it uncovers, deepest while it stands up.
        val lift = kotlin.math.sin(Math.toRadians(angle.toDouble())).toFloat()
        val reach = (1f - kotlin.math.abs(kotlin.math.cos(Math.toRadians(angle.toDouble())).toFloat())) * 60f * dp + 8f * dp
        val dir = if (showFront == forward) 1f else -1f
        shadePaint.shader = android.graphics.LinearGradient(
            spine, 0f, spine + dir * reach, 0f,
            android.graphics.Color.argb((60 * lift).toInt(), 0, 0, 0), 0, android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawRect(minOf(spine, spine + dir * reach), lr.top, maxOf(spine, spine + dir * reach), lr.bottom, shadePaint)
        shadePaint.shader = null
        // The shadow it casts past its slanting free edge onto the page beneath.
        val lean = kotlin.math.sin(theta).toFloat()
        val freeTop = spine + side * lr.width() * kotlin.math.cos((theta - twist / 2).coerceIn(0.0, Math.PI)).toFloat()
        val freeBottom = spine + side * lr.width() * kotlin.math.cos((theta + twist / 2).coerceIn(0.0, Math.PI)).toFloat()
        val cast = lr.width() * (0.1f + 0.25f * lean)
        val mid = (freeTop + freeBottom) / 2f
        val castPath = android.graphics.Path().apply {
            moveTo(freeTop, lr.top); lineTo(freeTop + side * cast, lr.top)
            lineTo(freeBottom + side * cast, lr.bottom); lineTo(freeBottom, lr.bottom); close()
        }
        shadePaint.shader = android.graphics.LinearGradient(
            mid, 0f, mid + side * cast, 0f,
            android.graphics.Color.argb((70 * lean).toInt(), 0, 0, 0), 0, android.graphics.Shader.TileMode.CLAMP,
        )
        canvas.drawPath(castPath, shadePaint)
        shadePaint.shader = null

        drawCurledLeaf(canvas, bmp, lr, spine, side, theta, bend = if (showFront) 1.0 else -1.0, twist = twist)
    }

    private var leafBmp: android.graphics.Bitmap? = null
    private var leafKey: String? = null
    private val meshPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /**
     * The face of a turning leaf drawn once into a bitmap at the view's zoom, reused frame to frame
     * while the same pages turn: the mesh then only moves pixels, wherever and however large the leaf
     * is drawn. Plain paper when nothing is printed there.
     */
    private fun leafBitmap(st: CanvasState, pages: List<Int>): android.graphics.Bitmap? {
        var bounds: com.xnotes.core.geometry.Rect? = null
        for (i in pages) st.pageRects.getOrNull(i)?.let { bounds = bounds?.union(it) ?: it }
        val b0 = bounds
        val wPx = ((b0?.w ?: 1.0) * st.zoom).toFloat()
        val hPx = ((b0?.h ?: 1.414) * st.zoom).toFloat()
        if (wPx < 2f || hPx < 2f) return null
        val k = minOf(1f, 1800f / maxOf(wPx, hPx))
        val bw = (wPx * k).toInt().coerceAtLeast(1)
        val bh = (hPx * k).toInt().coerceAtLeast(1)
        val key = "$pages|${st.zoom}|${bw}x$bh|${st.document.pages.getOrNull(pages.firstOrNull() ?: -1)?.hashCode()}"
        var b = leafBmp
        if (b != null && key == leafKey && !b.isRecycled) return b
        if (b == null || b.width != bw || b.height != bh || b.isRecycled) {
            b?.recycle()
            b = runCatching { android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
            leafBmp = b
        }
        val c = Canvas(b)
        c.drawColor(st.palette.paper.toArgb())
        if (b0 != null) {
            c.scale(k, k)
            if (runCatching { drawPagesAt(c, st, pages, Pt(-b0.left * st.zoom, -b0.top * st.zoom)) }.isFailure) return null
        }
        leafKey = key
        return b
    }

    /**
     * A leaf bent like paper as it turns about the [spine]: it rises at [theta] from flat on its own
     * [side], its free edge leading on the way up ([bend] 1) and trailing on the way down (-1), its
     * bottom turned [twist] further than its top, seen in perspective, darker where it faces away
     * from the light.
     */
    private fun drawCurledLeaf(canvas: Canvas, bmp: android.graphics.Bitmap, lr: RectF, spine: Float, side: Float, theta: Double, bend: Double, twist: Double) {
        val cols = 24
        val rowsN = 14
        val w = lr.width().toDouble()
        val h = lr.height()
        val cy = lr.centerY()
        val dist = maxOf(lr.height(), lr.width()) * 9.0 // a faint perspective: the page stays its height
        val du = w / cols
        val verts = FloatArray((cols + 1) * (rowsN + 1) * 2)
        val colors = IntArray((cols + 1) * (rowsN + 1))
        for (j in 0..rowsN) {
            val v = j.toDouble() / rowsN
            val th = (theta + twist * (v - 0.5)).coerceIn(0.0, Math.PI / 2)
            val curl = 0.34 * kotlin.math.sin(th * 2.0).coerceAtLeast(0.0) + 0.16 * kotlin.math.sin(th)
            val y0 = lr.top + h * v
            var x = 0.0
            var zz = 0.0
            for (i in 0..cols) {
                val t = i.toDouble() / cols
                val phi = (th + bend * curl * t * t).coerceIn(0.0, Math.PI)
                val s = dist / (dist - zz)
                val idx = j * (cols + 1) + i
                verts[idx * 2] = (spine + side * x * s).toFloat()
                verts[idx * 2 + 1] = (cy + (y0 - cy) * s).toFloat()
                val l = ((0.52 + 0.48 * kotlin.math.abs(kotlin.math.cos(phi))) * 255).toInt().coerceIn(0, 255)
                colors[idx] = android.graphics.Color.argb(255, l, l, l)
                x += kotlin.math.cos(phi) * du
                zz += kotlin.math.sin(phi) * du
            }
        }
        // The bitmap runs left to right as the page reads: from the spine outward when the leaf lies
        // right of it, toward it when left. Mesh texture coords follow the bitmap, so flip each row.
        if (side < 0) {
            for (j in 0..rowsN) {
                var a = j * (cols + 1)
                var b = a + cols
                while (a < b) {
                    val ax = verts[a * 2]; val ay = verts[a * 2 + 1]; val ac = colors[a]
                    verts[a * 2] = verts[b * 2]; verts[a * 2 + 1] = verts[b * 2 + 1]; colors[a] = colors[b]
                    verts[b * 2] = ax; verts[b * 2 + 1] = ay; colors[b] = ac
                    a++; b--
                }
            }
        }
        canvas.drawBitmapMesh(bmp, cols, rowsN, verts, 0, colors, 0, meshPaint)
    }

    /** 0..1 eased in and out, so a slide starts and lands softly. */
    private fun smoothStep(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /** Where a row's leaves fold (content x): between its two pages, or [forward] a lone page's left edge (else its right). */
    private fun spineContent(st: CanvasState, row: Int, forward: Boolean): Double? {
        val rows = st.rowRanges()
        if (row !in rows.indices) return null
        val range = rows[row]
        if (range.count() >= 2) {
            val a = st.pageRects.getOrNull(range.first) ?: return null
            val b = st.pageRects.getOrNull(range.first + 1) ?: return null
            return (a.right + b.left) / 2.0
        }
        val pr = st.pageRects.getOrNull(range.first) ?: return null
        return if (forward) pr.left else pr.right
    }

    /** [pages] on screen (viewport px), drawn at [origin] and zoom [z]. */
    private fun pagesOnScreen(st: CanvasState, pages: List<Int>, origin: Pt, z: Double): RectF? {
        var acc: RectF? = null
        for (i in pages) {
            val pr = st.pageRects.getOrNull(i) ?: continue
            val r = RectF(
                (origin.x + pr.left * z).toFloat(), (origin.y + pr.top * z).toFloat(),
                (origin.x + pr.right * z).toFloat(), (origin.y + pr.bottom * z).toFloat(),
            )
            acc = acc?.apply { union(r) } ?: r
        }
        return acc
    }

    /** [pages] drawn at [origin] and zoom [z], from the caches the view's own zoom holds. */
    private fun drawPagesAtZoom(canvas: Canvas, st: CanvasState, pages: List<Int>, origin: Pt, z: Double) {
        if (pages.isEmpty()) return
        val k = (z / st.zoom).toFloat()
        if (kotlin.math.abs(k - 1f) < 1e-4f) {
            drawPagesAt(canvas, st, pages, origin)
            return
        }
        canvas.save()
        canvas.scale(k, k)
        drawPagesAt(canvas, st, pages, Pt(origin.x / k, origin.y / k))
        canvas.restore()
    }


    private fun leafRect(st: CanvasState, pages: List<Int>, origin: Pt): RectF? {
        var acc: RectF? = null
        for (i in pages) {
            val pr = st.pageRects.getOrNull(i) ?: continue
            val r = RectF(
                (origin.x + pr.left * st.zoom).toFloat(), (origin.y + pr.top * st.zoom).toFloat(),
                (origin.x + pr.right * st.zoom).toFloat(), (origin.y + pr.bottom * st.zoom).toFloat(),
            )
            acc = acc?.apply { union(r) } ?: r
        }
        return acc
    }

    private fun drawPage(r: AndroidRenderer, st: CanvasState, page: Page, pr: Rect, visible: Rect) {
        st.fillPaper(r, page, pr)
        val seen = st.displayRectToPage(page, visible.translate(-pr.left, -pr.top))
        r.withSave {
            r.clipRect(pr)
            r.translate(pr.left, pr.top)
            st.applyPageTransform(r, page)
            st.drawBackground(r, page, seen)
        }
        // A live caret session lifts the flow out of the ink cache; paint it
        // immediate-mode here (under the ink, over the background) so every
        // keystroke shows without waiting for a cache rebuild. Formulas are
        // never cached, so one that finishes setting shows on the next frame.
        r.withSave {
            r.clipRect(pr)
            r.translate(pr.left, pr.top)
            paintUnderInk(r, st, page, seen)
        }
        r.withSave {
            r.clipRect(pr)
            r.translate(pr.left, pr.top)
            st.applyPageTransform(r, page)
            st.drawInk(r, page, seen)
        }
    }

    /**
     * The page room is being drawn through ([CanvasState.roomView]): its old layers cut at the room,
     * the near part where it was and the far part moved on, with paper ruled where room opens. What
     * the cut cannot split is drawn live where it stays. A layer rebuilt since is drawn as it is.
     */
    private fun drawRoomPage(r: AndroidRenderer, st: CanvasState, page: Page, pr: Rect, v: RoomView, visible: Rect) {
        st.fillPaper(r, page, pr)
        val seen = st.displayRectToPage(page, visible.translate(-pr.left, -pr.top))
        // Asked for so a settled room's changed footprint schedules the rebuilds that end it.
        st.askFor(page, seen)
        val bg = st.roomBackground(page, v, seen)
        val ink = st.roomInk(page, v, seen)
        r.withSave {
            r.clipRect(pr)
            r.translate(pr.left, pr.top)
            st.applyPageTransform(r, page)
            when {
                bg == null -> st.drawBackground(r, page, seen)
                // A plain page's ruling is laid for the page, not carried by what is on it.
                page.pdfPage == null -> st.drawBands(r, bg)
                else -> drawCut(r, v) { st.drawBands(r, bg) }
            }
            if (bg != null || !st.hasBackgroundBuilt(page)) st.paintRoomPaper?.invoke(v, r)
        }
        r.withSave {
            r.clipRect(pr)
            r.translate(pr.left, pr.top)
            paintUnderInk(r, st, page, seen)
        }
        r.withSave {
            r.clipRect(pr)
            r.translate(pr.left, pr.top)
            st.applyPageTransform(r, page)
            // What stays put is out of the old ink layer, so it is drawn here until a layer that holds it lands.
            val old = ink != null || !st.hasInkBuilt(page)
            if (old) for (item in v.fills) st.paintItem(item, r)
            if (ink != null) drawCut(r, v) { st.drawBands(r, ink) } else st.drawInk(r, page, seen)
            if (old) for (item in v.over) st.paintItem(item, r)
        }
    }

    /** A page layer built before [v]'s room, drawn cut at it: what lay before the room in place, what lay past it moved on. */
    private fun drawCut(r: AndroidRenderer, v: RoomView, draw: () -> Unit) {
        val far = 1e9
        r.withSave {
            r.clipRect(if (v.sideways) Rect.ltrb(-far, -far, v.split, far) else Rect.ltrb(-far, -far, far, v.split))
            draw()
        }
        r.withSave {
            if (v.sideways) r.translate(v.shift, 0.0) else r.translate(0.0, v.shift)
            r.clipRect(if (v.sideways) Rect.ltrb(v.resume, -far, far, far) else Rect.ltrb(-far, v.resume, far, far))
            draw()
        }
    }

    /** The room page's highlights while the pen drags: each cut at the room like the layers under it. */
    private fun drawRoomHighlighters(r: AndroidRenderer, st: CanvasState, page: Page, pr: Rect, v: RoomView) {
        val far = 1e9
        r.withSave {
            r.clipRect(pr)
            r.translate(pr.left, pr.top)
            st.applyPageTransform(r, page)
            for (item in page.items) {
                if (item !is Stroke || !item.isHighlighterInk() || st.isLiftedItem(item)) continue
                val hc = st.highlighterCacheFor(item, page)
                val faint = if (st.fade?.fades(item) == true) com.xnotes.core.audio.InkFade.ALPHA else 1.0
                val alpha = item.renderColor.a / 255.0 * faint
                r.withSave {
                    r.clipRect(if (v.sideways) Rect.ltrb(-far, -far, v.split, far) else Rect.ltrb(-far, -far, far, v.split))
                    r.drawRasterBlended(hc.surface, hc.cover, alpha, item.blendMode)
                }
                r.withSave {
                    if (v.sideways) r.translate(v.shift, 0.0) else r.translate(0.0, v.shift)
                    r.clipRect(if (v.sideways) Rect.ltrb(v.resume, -far, far, far) else Rect.ltrb(-far, v.resume, far, far))
                    r.drawRasterBlended(hc.surface, hc.cover, alpha, item.blendMode)
                }
            }
        }
    }

    /**
     * The bodies of the covered tapes laid after item [index] of [items] over [bounds], or null for
     * none. A lifted tape is drawn over everything with the selection, so it needs no cut.
     */
    private fun coveringTapes(st: CanvasState, items: List<com.xnotes.core.model.CanvasItem>, index: Int, bounds: Rect): List<List<Pt>>? {
        var out: ArrayList<List<Pt>>? = null
        for (k in index + 1 until items.size) {
            val t = items[k] as? TapeItem ?: continue
            if (t.peeled || st.isLiftedItem(t) || !t.bounds().intersects(bounds)) continue
            (out ?: ArrayList<List<Pt>>().also { out = it }).addAll(t.shape.body)
        }
        return out
    }

    /**
     * What goes live between a page's background and its ink cache: the fills under its typed text
     * that the cache leaves out, a lifted flow, and the formulas. [r] stands at the page's display origin.
     */
    private fun paintUnderInk(r: AndroidRenderer, st: CanvasState, page: Page, region: Rect) {
        r.withSave {
            st.applyPageTransform(r, page)
            st.paintUnderText(page, r, region)
        }
        st.paintLiftedUnderText?.invoke(page, r)
        r.withSave {
            st.applyPageTransform(r, page)
            if (st.flowLifted) st.paintFlow?.invoke(page, r, region)
            st.paintMath?.invoke(page, r, region)
        }
    }

    /** Fires once the view has been still for [SHARP_SETTLE_MS], rendering the sharp viewport. */
    private val sharpDebounce = Runnable { state?.requestSharpViewport() }

    /** Outline [pr] in the device pixel row or column each edge falls in, so zooming never smears or splits it. */
    private fun drawPageBorder(canvas: Canvas, pr: Rect, zoom: Double, origin: Pt) {
        val l = ceil(pr.left * zoom + origin.x).toFloat() - 1f
        val t = ceil(pr.top * zoom + origin.y).toFloat() - 1f
        val r = floor(pr.right * zoom + origin.x).toFloat()
        val b = floor(pr.bottom * zoom + origin.y).toFloat()
        canvas.drawRect(l, t, r + 1f, t + 1f, borderPaint)
        canvas.drawRect(l, b, r + 1f, b + 1f, borderPaint)
        canvas.drawRect(l, t + 1f, l + 1f, b, borderPaint)
        canvas.drawRect(r, t + 1f, r + 1f, b, borderPaint)
    }

    /**
     * Draw the elastic add-page badge in the gap the pull opens below the last page: an accent
     * progress ring with a "+" that closes to a full circle once the pull is far enough to release.
     * Everything fades in with the stretch so a small accidental tug shows almost nothing.
     */
    private fun drawOverscrollIndicator(canvas: Canvas, st: CanvasState) {
        val over = st.overscrollY
        if (st.pageRects.isEmpty()) return
        val d = resources.displayMetrics.density
        val progress = (over / InteractionController.OVERSCROLL_TRIGGER).coerceIn(0.0, 1.0).toFloat()
        val radius = (16f * d) * (0.8f + 0.2f * progress)

        val last = st.pageRects.last()
        val anchor = st.contentToViewport(Pt(last.centerX, last.bottom))
        val cx = anchor.x.toFloat().coerceIn(0f, st.viewportW.toFloat())
        // Pin the badge just below the page's bottom edge so it rises into the gap, never over the page.
        val cy = anchor.y.toFloat() + 12f * d + radius
        drawAddPageBadge(canvas, st, cx, cy, radius, progress, over / (InteractionController.OVERSCROLL_TRIGGER * 0.4))
    }

    /**
     * The same badge for the paginated strip, in the gap the edge-pull opens past the last page.
     * Only the last row shows it — an earlier row's pull flips to the next page instead.
     */
    private fun drawFlipAddPageIndicator(canvas: Canvas, st: CanvasState) {
        val pull = st.flipOffsetX
        val rows = st.rowRanges()
        val lastPage = rows.lastOrNull()?.last ?: return
        val rect = st.pageRects.getOrNull(lastPage) ?: return
        val d = resources.displayMetrics.density
        val threshold = PaginatedFlipPolicy.addPageThreshold(st.viewportW, st.devicePxPerDp)
        val progress = (pull / threshold).coerceIn(0.0, 1.0).toFloat()
        val radius = (16f * d) * (0.8f + 0.2f * progress)

        val anchor = st.contentToViewport(Pt(rect.right, rect.centerY))
        val cx = anchor.x.toFloat() + 12f * d + radius
        val cy = anchor.y.toFloat().coerceIn(radius + 8f * d, st.viewportH.toFloat() - radius - 24f * d)
        drawAddPageBadge(canvas, st, cx, cy, radius, progress, pull / (threshold * 0.4))
    }

    /** The shared add-page badge: progress ring, "+", and the pull/release caption under it. */
    private fun drawAddPageBadge(
        canvas: Canvas,
        st: CanvasState,
        cx: Float,
        cy: Float,
        radius: Float,
        progress: Float,
        rawAlpha: Double,
    ) {
        val d = resources.displayMetrics.density
        val alpha = rawAlpha.coerceIn(0.0, 1.0).toFloat()
        val ready = progress >= 1f
        val accent = st.palette.accent.toArgb()
        val dim = st.palette.textDim.toArgb()

        // Faint full track behind the progress.
        overscrollStroke.color = dim
        overscrollStroke.alpha = (45 * alpha).toInt()
        overscrollStroke.strokeWidth = 2.5f * d
        canvas.drawCircle(cx, cy, radius, overscrollStroke)

        // Accent progress ring (closes to a full circle once armed) with a "+", never filled solid.
        overscrollStroke.color = accent
        overscrollStroke.alpha = (255 * alpha).toInt()
        overscrollStroke.strokeWidth = 2.8f * d
        overscrollArc.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(overscrollArc, -90f, 360f * progress, false, overscrollStroke)
        drawPlus(canvas, cx, cy, radius * 0.46f, accent, (255 * alpha).toInt(), 2.4f * d)

        overscrollText.color = if (ready) accent else dim
        overscrollText.alpha = (235 * alpha).toInt()
        overscrollText.textSize = 11f * d
        canvas.drawText(if (ready) releaseLabel else pullLabel, cx, cy + radius + 16f * d, overscrollText)
    }

    /** A centred "+" glyph (two rounded strokes) for the overscroll badge. */
    private fun drawPlus(canvas: Canvas, cx: Float, cy: Float, half: Float, color: Int, a: Int, w: Float) {
        overscrollStroke.color = color
        overscrollStroke.alpha = a
        overscrollStroke.strokeWidth = w
        canvas.drawLine(cx - half, cy, cx + half, cy, overscrollStroke)
        canvas.drawLine(cx, cy - half, cx, cy + half, overscrollStroke)
    }

    /** Request a vsync-aligned repaint (rides the display refresh while drawing). */
    fun requestRender() = postInvalidateOnAnimation()

    /**
     * Repaint, and run [action] once that frame has been handed to the compositor.
     *
     * The front buffer's handover needs it: the pad may only come down after the canvas has
     * actually put the committed stroke on screen, and a plain [requestRender] says nothing about
     * when that happened. A timer backs the callback up rather than replacing it, because a
     * handover that never finishes leaves the pad holding the last stroke forever.
     */
    fun publishThen(action: () -> Unit) {
        var done = false
        val once = Runnable {
            if (done) return@Runnable
            done = true
            action()
        }
        // A detached view has no live observer to register with, and the timer covers it.
        if (android.os.Build.VERSION.SDK_INT >= 29 && isAttachedToWindow) {
            runCatching { viewTreeObserver.registerFrameCommitCallback(once) }
        }
        mainHandler.postDelayed(once, FRAME_COMMIT_TIMEOUT_MS)
        requestRender()
    }

    /**
     * Take the pen's samples as the driver produces them rather than batched to the frame the view
     * tree is about to draw.
     *
     * Only while the front buffer has the stroke. There the canvas is not drawing the ink at all,
     * so a batch is pure delay; on the ordinary path it is doing a job, since one frame's samples
     * collapse into one repaint and a stroke re-filled per sample gets slower as it grows.
     */
    fun setUnbufferedStylus(on: Boolean) {
        if (android.os.Build.VERSION.SDK_INT < 30) return
        requestUnbufferedDispatch(
            if (on) android.view.InputDevice.SOURCE_STYLUS else android.view.InputDevice.SOURCE_CLASS_NONE,
        )
    }

    companion object {
        /** Max gesture duration (ms) still counted as a tap. */
        private const val TAP_TIMEOUT_MS = 500L

        /** Max centroid drift (viewport px) the four fingers may wander and still tap. */
        private const val TAP_SLOP = 40.0

        /** How long the view must be still before the sharp viewport is rendered (ms). */
        private const val SHARP_SETTLE_MS = 90L

        /** Repaint interval (ms) while a formula's stand-in shimmers. */
        private const val SHIMMER_FRAME_MS = 33L

        /** Idle repaint interval (ms) while the debug HUD is visible, so its FPS falls to 0. */
        private const val DEBUG_TICK_MS = 250L

        /** Drawn scrollbar thumb width (dp), matching the side panel's. */
        private const val SCROLLBAR_WIDTH_DP = 8f

        /** Touch band width (dp) that grabs the scrollbar — wider than the drawn bar for fingers. */
        private const val SCROLLBAR_TOUCH_DP = 16f

        /** How far past either end of the thumb (dp) a touch still grabs it. */
        private const val SCROLLBAR_SLOP_DP = 8f

        /** Minimum thumb length (dp), matching the side panel's. */
        private const val SCROLLBAR_MIN_THUMB_DP = 28f

        /** How long [publishThen] waits for a frame before running the action anyway (ms). */
        private const val FRAME_COMMIT_TIMEOUT_MS = 120L
    }
}
