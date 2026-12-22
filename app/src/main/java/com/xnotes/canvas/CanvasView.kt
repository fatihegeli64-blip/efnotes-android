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
        frontFace.forget()
        backFace.forget()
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
                drawHighlighters(r, st, page, pr, visLocal)
            }
        }

        // Outlines go on last, over each page's soft edge and the sharp viewport alike.
        if (st.pageBorders) {
            borderPaint.color = st.palette.paperBorder.toArgb()
            for (i in drawable) {
                val pr = st.pageRects.getOrNull(i) ?: continue
                if (pr.intersects(visible)) drawPageBorder(canvas, st, i, origin)
            }
            neighbour?.let { (row, offset) ->
                for (i in st.rowRanges()[row]) drawPageBorder(canvas, st, i, origin + offset)
            }
        }

        if (!st.verticalScroll) {
            drawSpineShade(canvas, st, drawable, origin)
            neighbour?.let { (row, offset) -> drawSpineShade(canvas, st, st.rowRanges()[row], origin + offset) }
        }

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
    private val shadePaint = Paint(Paint.DITHER_FLAG)
    private val bindingPaint = Paint()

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
        // Pinched, the two pages of a spread may share a pixel at the spine: paper shows there, not the board.
        val pages = st.rowRanges()[row]
        if (pages.first == pages.last) return
        val left = st.pageRects.getOrNull(pages.first) ?: return
        val spine = (origin.x + left.right * st.zoom).toFloat()
        bindingPaint.color = st.paperColor(st.document.pages[pages.first]).toArgb()
        canvas.drawRect(spine - 1f, (origin.y + left.top * st.zoom).toFloat(), spine + 1f, (origin.y + left.bottom * st.zoom).toFloat(), bindingPaint)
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

    /** The soft valley down the middle of an open spread: [pages], with their row at [origin], darken toward the spine. */
    private fun drawSpineShade(canvas: Canvas, st: CanvasState, pages: Iterable<Int>, origin: Pt) {
        for (i in pages) {
            val edge = SpineShade.edge(st.rowOf(i), i)
            if (edge == 0) continue
            val pr = st.pageRects.getOrNull(i) ?: continue
            val page = st.document.pages.getOrNull(i) ?: continue
            val left = (origin.x + pr.left * st.zoom).toFloat()
            val right = (origin.x + pr.right * st.zoom).toFloat()
            val spine = if (edge > 0) right else left
            val out = -edge * (right - left) * SpineShade.REACH.toFloat()
            shadeAt.setScale(out, 1f)
            shadeAt.postTranslate(spine, 0f)
            val ramp = if (st.paperColor(page).luminance() < 0.4) shadeOnDark else shadeOnLight
            ramp.setLocalMatrix(shadeAt)
            shadePaint.shader = ramp
            canvas.drawRect(
                minOf(spine, spine + out), (origin.y + pr.top * st.zoom).toFloat(),
                maxOf(spine, spine + out), (origin.y + pr.bottom * st.zoom).toFloat(), shadePaint,
            )
        }
        shadePaint.shader = null
    }

    // The shade over a unit of width; the matrix lays it out from the spine.
    private val shadeAt = android.graphics.Matrix()
    private val shadeOnLight by lazy { spineRamp(dark = false) }
    private val shadeOnDark by lazy { spineRamp(dark = true) }

    private fun spineRamp(dark: Boolean) = android.graphics.LinearGradient(
        0f, 0f, 1f, 0f, SpineShade.colors(dark), SpineShade.STOPS, android.graphics.Shader.TileMode.CLAMP,
    )

    /** The pages of [row] lying on one side of [spine] (screen x), with the row drawn at [origin]. */
    private fun pagesBeside(st: CanvasState, row: Int, origin: Pt, spine: Float, right: Boolean): List<Int> {
        val rows = st.rowRanges()
        if (row !in rows.indices) return emptyList()
        return rows[row].filter { i ->
            val pr = st.pageRects.getOrNull(i) ?: return@filter false
            val cx = origin.x + pr.centerX * st.zoom
            if (right) cx > spine else cx < spine
        }
    }

    private fun drawPagesAt(canvas: Canvas, st: CanvasState, pages: List<Int>, origin: Pt) {
        if (pages.isEmpty()) return
        val r = AndroidRenderer(canvas).apply { mathPace = MathRendering.Pace.LIVE }
        r.save()
        r.translate(origin.x, origin.y)
        r.scale(st.zoom, st.zoom)
        for (i in pages) {
            val pr = st.pageRects.getOrNull(i) ?: continue
            val page = st.document.pages[i]
            drawPage(r, st, page, pr, pr)
            drawHighlighters(r, st, page, pr, st.displayRectToPage(page, pr.translate(-pr.left, -pr.top)))
        }
        r.restore()
        if (st.pageBorders) {
            borderPaint.color = st.palette.paperBorder.toArgb()
            for (i in pages) drawPageBorder(canvas, st, i, origin)
        }
        drawSpineShade(canvas, st, pages, origin)
    }

    /**
     * The turn: the row being left and the one arriving both rest where they lie in the book, and the
     * leaf between them goes over. A sheet of paper curls ([LeafCurl]) from the corner it was taken by,
     * its back coming into sight as the front goes; a cover swings over as the board it is. Either way
     * the free edge keeps up with the finger ([CanvasState.flipOffsetX] over the travel).
     */
    private fun drawBookTurn(canvas: Canvas, st: CanvasState, toRow: Int) {
        val sign = if (st.flipOffsetX > 0.0) 1.0 else -1.0
        val forward = sign > 0
        val travel = st.linkedPageTravel(toRow).coerceAtLeast(1.0)
        val p = (kotlin.math.abs(st.flipOffsetX) / travel).coerceIn(0.0, 1.0)
        val restFrom = st.origin() + Pt(st.flipOffsetX, 0.0)
        val restTo = st.origin() + st.linkedNeighbourOffset(toRow) + Pt(st.flipOffsetX - travel * sign, 0.0)
        val from = st.currentRow
        val rows = st.rowRanges()
        val spread = rows[from].count() >= 2 || rows.getOrNull(toRow)?.let { it.count() >= 2 } == true
        if (!spread) {
            drawSheetTurn(canvas, st, rows[from].toList(), restFrom, rows[toRow].toList(), restTo, forward, p)
            return
        }

        // Where the leaves fold, at rest on each side of the turn. A closed book (a lone page) lies
        // in the middle of the desk and an open one has its spine there, so opening or closing the
        // book slides it over by half a page while the cover swings; between spreads it stays put.
        val spineFrom = spineX(st, from, restFrom, forward) ?: return
        val spineTo = spineX(st, toRow, restTo, !forward) ?: spineFrom
        // An open spread comes to rest with its spine on a whole pixel, so the leaf lands on that very one.
        val lands = if (rows[toRow].count() >= 2) Math.round(spineTo).toFloat() else spineTo
        val spine = spineFrom + (lands - spineFrom) * smoothStep(p.toFloat())
        val fromOrigin = restFrom + Pt((spine - spineFrom).toDouble(), 0.0)
        val toOrigin = restTo + Pt((spine - spineTo).toDouble(), 0.0)

        // What lies still: the near side of the row being left, the far side of the arriving one.
        val stillFrom = pagesBeside(st, from, fromOrigin, spine, right = !forward)
        val stillTo = pagesBeside(st, toRow, toOrigin, spine, right = forward)
        val leafFront = pagesBeside(st, from, fromOrigin, spine, right = forward)
        val leafBack = pagesBeside(st, toRow, toOrigin, spine, right = !forward)

        val bounds = rowOnScreen(st, from, fromOrigin) ?: return
        val side = if (forward) 1 else -1
        val pageW = (leafRect(st, leafFront, fromOrigin) ?: leafRect(st, leafBack, toOrigin))?.width() ?: (bounds.width() / 2f)
        val frontAt = leafRect(st, leafFront, fromOrigin) ?: beside(spine, bounds, pageW, side)
        val backAt = leafRect(st, leafBack, toOrigin) ?: beside(spine, bounds, pageW, -side)
        val stiff = isCover(st, leafFront) || isCover(st, leafBack)

        // A cover's free edge half follows the finger across, half swings evenly, as a board is lifted.
        val angle = (0.5 * p + 0.5 * kotlin.math.acos(1.0 - 2.0 * p) / Math.PI) * Math.PI

        // The board grows and shrinks with the book: under every page lying still, and under the leaf
        // where it will lie (the inside of the cover as it opens), as far as the leaf reaches.
        var board: RectF? = null
        fun hold(r: RectF?) { if (r != null) board = board?.apply { union(r) } ?: RectF(r) }
        hold(leafRect(st, stillFrom, fromOrigin))
        hold(leafRect(st, stillTo, toOrigin))
        val reach = pageW * (if (stiff) kotlin.math.cos(angle) else 1.0 - 2.0 * p).toFloat() * side
        if ((if (reach * side > 0f) leafFront else leafBack).isNotEmpty()) {
            hold(RectF(minOf(spine, spine + reach), bounds.top, maxOf(spine, spine + reach), bounds.bottom))
        }
        board?.let { drawBoard(canvas, st, it) }

        drawPagesAt(canvas, st, stillFrom, fromOrigin)
        drawPagesAt(canvas, st, stillTo, toOrigin)

        if (stiff) {
            val showFront = angle < Math.PI / 2
            val at = if (showFront) frontAt else backAt
            val face = (if (showFront) frontFace.of(st, leafFront, fromOrigin, at) else backFace.of(st, leafBack, toOrigin, at)) ?: return
            val under = leafRect(st, if (showFront) stillTo else stillFrom, if (showFront) toOrigin else fromOrigin)
            drawBoardLeaf(canvas, st, face, at, if (showFront) side else -side, if (showFront) angle else Math.PI - angle, under)
            return
        }
        val front = frontFace.of(st, leafFront, fromOrigin, frontAt) ?: return
        val back = backFace.of(st, leafBack, toOrigin, backAt) ?: return
        val over = RectF(frontAt).apply { union(backAt) }
        drawCurl(canvas, st, front, back, frontAt, side, p, over, 1f)
    }

    /**
     * A turn between two lone pages, bound at their left edge: going on, the page at hand goes over and
     * off the next one; going back, the page before comes over again onto this one. With no page of its
     * own beside it, the sheet's back shows its print through, and it fades as it leaves the desk.
     */
    private fun drawSheetTurn(canvas: Canvas, st: CanvasState, from: List<Int>, fromAt: Pt, to: List<Int>, toAt: Pt, forward: Boolean, p: Double) {
        val leaf = if (forward) from else to
        val leafAt = if (forward) fromAt else toAt
        val under = if (forward) to else from
        val underAt = if (forward) toAt else fromAt
        val gone = if (forward) p else 1.0 - p
        val lr = leafRect(st, leaf, leafAt) ?: return
        val ur = leafRect(st, under, underAt) ?: return
        drawBoard(canvas, st, RectF(ur).apply { if (gone < 0.5) union(lr) })
        drawPagesAt(canvas, st, under, underAt)
        val front = frontFace.of(st, leaf, leafAt, lr) ?: return
        val back = backFace.reverseOf(front, st.palette.paper.toArgb()) ?: return
        val over = RectF(lr).apply { union(ur); left -= lr.width() }
        drawCurl(canvas, st, front, back, lr, 1, gone, over, 1f - smoothStep(((gone - 0.6) / 0.36).toFloat()))
    }

    private fun beside(spine: Float, bounds: RectF, width: Float, side: Int): RectF =
        if (side > 0) RectF(spine, bounds.top, spine + width, bounds.bottom) else RectF(spine - width, bounds.top, spine, bounds.bottom)

    /** Whether [leaf] is one of the book's covers: a page made as one, or in Cover view the page that stands alone at either end. */
    private fun isCover(st: CanvasState, leaf: List<Int>): Boolean {
        val pages = st.document.pages
        return leaf.any { i ->
            pages.getOrNull(i)?.cover == true || (st.viewingMode == ViewingMode.COVER &&
                (i == 0 || (i == pages.lastIndex && st.rowRanges().lastOrNull()?.count() == 1)))
        }
    }

    /** 0..1 eased in and out, so a slide starts and lands softly. */
    private fun smoothStep(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    private val frontFace = LeafFace()
    private val backFace = LeafFace()
    private val curl = LeafCurl()
    private val meshPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val castPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val leafEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val leafEdge = android.graphics.Path()
    private val rimCast = FloatArray((LeafCurl.RIM + 1) * 4)
    private val edgeCast = FloatArray(LeafCurl.EDGE_POINTS * 4)
    private val boardVerts = FloatArray((BOARD_CELLS + 1) * (BOARD_CELLS + 1) * 2)
    private val boardShade = IntArray((BOARD_CELLS + 1) * (BOARD_CELLS + 1))

    /** A shadow's falloff, dark at the left and gone at the right; meshes lay it along what casts it. */
    private val castRamp: android.graphics.Bitmap by lazy {
        val n = 64
        val px = IntArray(n * 2) { i ->
            val t = 1f - (i % n) / (n - 1f)
            (255 * t * t * (0.35f + 0.65f * t)).toInt() shl 24
        }
        android.graphics.Bitmap.createBitmap(px, n, 2, android.graphics.Bitmap.Config.ARGB_8888)
    }

    /**
     * One side of a turning leaf, drawn once into a bitmap and reused frame to frame while the same
     * pages turn at the same zoom: the mesh then only moves pixels. It is drawn again when a layer of
     * its pages that was still being built lands, and dropped with the turn.
     */
    private inner class LeafFace {
        private var bmp: android.graphics.Bitmap? = null
        private var key: String? = null

        fun forget() { key = null }

        private fun sized(w: Int, h: Int): android.graphics.Bitmap? {
            bmp?.let { if (!it.isRecycled && it.width == w && it.height == h) return it }
            bmp?.recycle()
            bmp = runCatching { android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888) }.getOrNull()
            key = null
            return bmp
        }

        /** [pages] as they lie at [at]; plain paper when nothing is printed there. */
        fun of(st: CanvasState, pages: List<Int>, origin: Pt, at: RectF): android.graphics.Bitmap? {
            if (at.width() < 2f || at.height() < 2f) return null
            val k = minOf(1f, LEAF_MAX_PX / maxOf(at.width(), at.height()))
            val w = (at.width() * k).toInt().coerceAtLeast(1)
            val h = (at.height() * k).toInt().coerceAtLeast(1)
            val built = pages.joinToString { i -> st.document.pages.getOrNull(i)?.let { "${st.hasInkBuilt(it)}${st.hasBackgroundBuilt(it)}" } ?: "" }
            val b = sized(w, h) ?: return null
            val now = "$pages|${st.zoom}|$built"
            if (key == now) return b
            val c = Canvas(b)
            c.drawColor(st.palette.paper.toArgb())
            c.scale(k, k)
            c.translate(-at.left, -at.top)
            if (runCatching { drawPagesAt(c, st, pages, origin) }.isFailure) return null
            key = now
            return b
        }

        /** The other side of a sheet printed on one side only: its own paper, the print faint through it. */
        fun reverseOf(front: android.graphics.Bitmap, paper: Int): android.graphics.Bitmap? {
            val b = sized(front.width, front.height) ?: return null
            val now = "reverse|${front.generationId}"
            if (key == now) return b
            // The sheet's own colour, taken where a page is likeliest to be bare.
            val spots = listOf(0.03f to 0.02f, 0.5f to 0.015f, 0.97f to 0.02f, 0.03f to 0.98f, 0.5f to 0.985f, 0.97f to 0.98f, 0.5f to 0.5f)
            val bare = spots.map { (x, y) -> front.getPixel((x * front.width).toInt(), (y * front.height).toInt()) }
                .groupingBy { it }.eachCount().maxByOrNull { it.value }?.takeIf { it.value >= 3 }?.key ?: paper
            val c = Canvas(b)
            c.drawColor(bare or (0xFF shl 24))
            c.scale(-1f, 1f, b.width / 2f, 0f)
            castPaint.alpha = 26
            c.drawBitmap(front, 0f, 0f, castPaint)
            key = now
            return b
        }
    }

    /** The sheet [front]/[back] at [lr], [p] of the way over from its [side] of the spine, its shadows kept to [over]. */
    private fun drawCurl(
        canvas: Canvas, st: CanvasState, front: android.graphics.Bitmap, back: android.graphics.Bitmap,
        lr: RectF, side: Int, p: Double, over: RectF, alpha: Float,
    ) {
        if (alpha <= 0f) return
        val dp = st.devicePxPerDp.toFloat()
        val grip = if (st.flipGripY.isNaN()) DEFAULT_GRIP else ((st.flipGripY - lr.top) / lr.height()).coerceIn(0.0, 1.0)
        curl.shape(lr.left, lr.top, lr.right, lr.bottom, side, p, grip)
        // Its shadows go as it lands, into the spine's own shade, rather than stay to its last frame.
        val shadow = alpha * curl.lift
        val dark = if (st.palette.isDark) 1.5f else 1f

        // The page coming into sight lies in the bend's shade, deepest right under it.
        curl.rimStrip(under = curl.height * 0.3f, reach = curl.height * 1.15f + 2f * dp, out = rimCast)
        cast(canvas, over, rimCast, LeafCurl.RIM, 0.40f * dark * shadow)
        meshPaint.alpha = (alpha * 255).toInt()
        canvas.drawBitmapMesh(front, LeafCurl.COLS, LeafCurl.ROWS, curl.front, 0, curl.frontShade, 0, meshPaint)
        // The part gone over casts on what it hangs above.
        curl.edgeStrip(under = 1f, reach = curl.height * 0.6f + 3f * dp, out = edgeCast)
        cast(canvas, over, edgeCast, LeafCurl.EDGE_POINTS - 1, 0.32f * dark * shadow)
        canvas.drawBitmapMesh(back, LeafCurl.COLS, LeafCurl.ROWS, curl.back, 0, curl.backShade, 0, meshPaint)

        // The sheet's own edge, so white paper stands off white paper.
        leafEdge.rewind()
        for (k in 0 until LeafCurl.EDGE_POINTS) {
            val x = curl.edge[k * 2]
            val y = curl.edge[k * 2 + 1]
            if (k == 0) leafEdge.moveTo(x, y) else leafEdge.lineTo(x, y)
        }
        strokeLeafEdge(canvas, st, shadow)
    }

    private fun strokeLeafEdge(canvas: Canvas, st: CanvasState, alpha: Float) {
        leafEdgePaint.strokeWidth = 0.8f * st.devicePxPerDp.toFloat()
        leafEdgePaint.color = if (st.palette.isDark) 0x33FFFFFF else 0x2E000000
        leafEdgePaint.alpha = (leafEdgePaint.alpha * alpha).toInt()
        canvas.drawPath(leafEdge, leafEdgePaint)
    }

    /** Lay the falloff along a strip of [cells] cells, within [over]. */
    private fun cast(canvas: Canvas, over: RectF, strip: FloatArray, cells: Int, alpha: Float) {
        castPaint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        canvas.save()
        canvas.clipRect(over)
        canvas.drawBitmapMesh(castRamp, 1, cells, strip, 0, null, 0, castPaint)
        canvas.restore()
    }

    /**
     * A cover: a stiff board standing [theta] (0..90°) up from where it lies on its [side] of the
     * spine, seen in perspective, darker as it turns from the light, its shadow on the page [under] it.
     */
    private fun drawBoardLeaf(canvas: Canvas, st: CanvasState, bmp: android.graphics.Bitmap, lr: RectF, side: Int, theta: Double, under: RectF?) {
        val dp = st.devicePxPerDp.toFloat()
        val spine = if (side > 0) lr.left else lr.right
        val cy = lr.centerY()
        val far = maxOf(lr.height(), lr.width()) * 3.2
        val cos = kotlin.math.cos(theta)
        val sin = kotlin.math.sin(theta)
        val light = (255 * (0.66 + 0.34 * cos)).toInt().coerceIn(0, 255)
        val shade = android.graphics.Color.rgb(light, light, light)
        val n = BOARD_CELLS
        fun put(into: FloatArray, at: Int, out: Double, v: Double) {
            val near = far / (far - out * sin)
            into[at * 2] = (spine + side * out * cos * near).toFloat()
            into[at * 2 + 1] = (cy + (lr.top + lr.height() * v - cy) * near).toFloat()
        }
        if (under != null) {
            // From the free edge outward, wider the higher the board stands.
            val reach = (lr.width() * sin * 0.34).toFloat() + 3f * dp
            for (k in 0..LeafCurl.RIM) {
                put(boardVerts, 0, lr.width().toDouble(), k.toDouble() / LeafCurl.RIM)
                val inside = (lr.width() * cos * 0.5).toFloat().coerceAtMost(reach * 0.4f)
                rimCast[k * 4] = boardVerts[0] - side * inside
                rimCast[k * 4 + 1] = boardVerts[1]
                rimCast[k * 4 + 2] = boardVerts[0] + side * reach
                rimCast[k * 4 + 3] = boardVerts[1]
            }
            cast(canvas, under, rimCast, LeafCurl.RIM, 0.42f)
        }
        for (j in 0..n) for (i in 0..n) {
            val at = j * (n + 1) + i
            val a = i.toDouble() / n
            put(boardVerts, at, (if (side > 0) a else 1.0 - a) * lr.width(), j.toDouble() / n)
            boardShade[at] = shade
        }
        meshPaint.alpha = 255
        canvas.drawBitmapMesh(bmp, n, n, boardVerts, 0, boardShade, 0, meshPaint)
        leafEdge.rewind()
        for ((k, at) in intArrayOf(0, n, (n + 1) * (n + 1) - 1, n * (n + 1)).withIndex()) {
            val x = boardVerts[at * 2]
            val y = boardVerts[at * 2 + 1]
            if (k == 0) leafEdge.moveTo(x, y) else leafEdge.lineTo(x, y)
        }
        leafEdge.close()
        // Its outline too goes as the board comes to lie.
        strokeLeafEdge(canvas, st, smoothStep((sin / 0.2).toFloat()))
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

    /** A page's highlights over the finished page, where they meet [seen] (page space). */
    private fun drawHighlighters(r: AndroidRenderer, st: CanvasState, page: Page, pr: Rect, seen: Rect) {
        r.withSave {
            r.clipRect(pr)
            r.translate(pr.left, pr.top)
            st.applyPageTransform(r, page)
            for ((k, item) in page.items.withIndex()) {
                if (item is Stroke && item.isHighlighterInk() && !st.isLiftedItem(item) &&
                    item.bounds().intersects(seen)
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

    /**
     * Outline page [i] in the device pixel row or column each edge falls in, so zooming never smears or
     * splits it. Efnotes: bound in an open book it has no edge at the spine, where a line would show at
     * rest and go the moment a leaf lifts.
     */
    private fun drawPageBorder(canvas: Canvas, st: CanvasState, i: Int, origin: Pt) {
        val pr = st.pageRects.getOrNull(i) ?: return
        val bound = if (st.verticalScroll) 0 else SpineShade.edge(st.rowOf(i), i)
        val zoom = st.zoom
        val l = if (bound < 0) Math.round(pr.left * zoom + origin.x).toFloat() else ceil(pr.left * zoom + origin.x).toFloat() - 1f
        val t = ceil(pr.top * zoom + origin.y).toFloat() - 1f
        val r = if (bound > 0) Math.round(pr.right * zoom + origin.x).toFloat() - 1f else floor(pr.right * zoom + origin.x).toFloat()
        val b = floor(pr.bottom * zoom + origin.y).toFloat()
        canvas.drawRect(l, t, r + 1f, t + 1f, borderPaint)
        canvas.drawRect(l, b, r + 1f, b + 1f, borderPaint)
        if (bound >= 0) canvas.drawRect(l, t + 1f, l + 1f, b, borderPaint)
        if (bound <= 0) canvas.drawRect(r, t + 1f, r + 1f, b, borderPaint)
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

/** Efnotes: a turning leaf's bitmap is at most this long (px). */
private const val LEAF_MAX_PX = 1800f

/** Efnotes: where down its free edge a leaf is taken when no finger holds it. */
private const val DEFAULT_GRIP = 0.85

/** Efnotes: a swinging cover's mesh, cells each way. */
private const val BOARD_CELLS = 12
