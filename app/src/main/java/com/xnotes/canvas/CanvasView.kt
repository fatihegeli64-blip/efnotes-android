package com.xnotes.canvas

import android.annotation.SuppressLint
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
import com.xnotes.core.model.Document
import com.xnotes.core.model.Page
import com.xnotes.core.model.Stroke
import com.xnotes.core.model.TapeItem
import com.xnotes.core.pal.BlendMode
import com.xnotes.platform.AndroidRenderer
import com.xnotes.platform.DECOR_VIEW
import com.xnotes.platform.DeskPictures
import com.xnotes.platform.MathRendering
import com.xnotes.platform.picture
import com.xnotes.platform.pieces
import com.xnotes.settings.Desk
import com.xnotes.settings.DeskDecor
import com.xnotes.ui.theme.bookCover
import com.xnotes.ui.theme.DeskLayer
import com.xnotes.ui.theme.decorLight
import com.xnotes.ui.theme.deskGround
import com.xnotes.ui.theme.deskLayers
import com.xnotes.ui.theme.deskLight
import com.xnotes.ui.theme.deskPart
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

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
        touched = event.actionMasked != MotionEvent.ACTION_UP && event.actionMasked != MotionEvent.ACTION_CANCEL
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
        if (asideExecutor?.isShutdown != false) {
            asideExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "xnotes-aside").apply { isDaemon = true } }
        }
        com.xnotes.platform.ImageDecoder.addListener(imageLanded)
        startDebugTick() // resume the HUD ticker if it was left enabled across a detach/reattach
    }

    private val imageLanded = com.xnotes.platform.ImageDecoder.Listener { invalidate() }

    override fun onDetachedFromWindow() {
        cacheExecutor?.shutdown()
        asideExecutor?.shutdown()
        com.xnotes.platform.ImageDecoder.removeListener(imageLanded)
        mainHandler.removeCallbacks(leavesAhead)
        faces.forget()
        state?.bookShown = null
        bookAwaited = null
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

    private var deskW = 0
    private var deskH = 0
    private var deskLayersUsed: List<DeskLayer>? = null
    private val deskPaints = ArrayList<Paint>()

    /** The desk whose picture has been asked for, and is on its way or cannot be had. */
    private var deskAsked: Desk? = null
    private val deskPicturePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var deskLightUsed = 1.0
    private var deskPictureUsed: android.graphics.Bitmap? = null
    private val deskFrom = android.graphics.Rect()
    private val deskTo = android.graphics.Rect()

    /** Efnotes: the desk behind the book, its picture laid over the view or, for a plain one, its washes. */
    private fun drawDesk(canvas: Canvas, st: CanvasState) {
        if (width <= 0 || height <= 0) {
            canvas.drawColor(st.palette.deskGround().toArgb())
            return
        }
        val desk = st.palette.deskStyle
        val id = desk.picture
        // A picture in the graphics card's memory only draws there.
        if (id != null && canvas.isHardwareAccelerated) {
            val picture = DeskPictures.ready(id)
            if (picture != null) {
                deskAsked = null
                drawDeskPicture(canvas, picture, st.palette.deskLight())
                return
            }
            if (deskAsked != desk) {
                deskAsked = desk
                DeskPictures.fetch(context, id) { if (it != null) invalidate() }
            }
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

    private var decorAsked: DeskDecor? = null
    private val decorPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var decorLightUsed = 1.0
    private val decorTo = android.graphics.RectF()

    /** What lies on the desk beside the book, each lot in its corner of the view whatever the book does. */
    private fun drawDecor(canvas: Canvas, st: CanvasState) {
        val decor = st.palette.deskDecor
        if (decor == DeskDecor.NONE || !canvas.isHardwareAccelerated) return
        val pieces = decor.pieces
        if (pieces.any { DeskPictures.ready(it.picture) == null }) {
            if (decorAsked != decor) {
                decorAsked = decor
                for (p in pieces) DeskPictures.fetch(context, p.picture) { if (it != null) invalidate() }
            }
            return
        }
        decorAsked = null
        val light = st.palette.decorLight
        if (light != decorLightUsed) {
            decorLightUsed = light
            val k = (light * 255).roundToInt()
            decorPaint.colorFilter = if (light >= 1.0) null else android.graphics.LightingColorFilter(android.graphics.Color.rgb(k, k, k), 0)
        }
        val unit = minOf(width, height) / DECOR_VIEW
        for (p in pieces) {
            val x = if (p.foot) p.aside * unit else width - (p.aside + p.wide) * unit
            val y = if (p.foot) height - (p.off + p.high) * unit else p.off * unit
            decorTo.set(x, y, x + p.wide * unit, y + p.high * unit)
            canvas.drawBitmap(DeskPictures.ready(p.picture) ?: continue, null, decorTo, decorPaint)
        }
    }

    /** Covers the view with [picture] from its top left corner, where its light comes from, dimmed to [light]. */
    private fun drawDeskPicture(canvas: Canvas, picture: android.graphics.Bitmap, light: Double) {
        if (light != deskLightUsed) {
            deskLightUsed = light
            val k = (light * 255).roundToInt()
            deskPicturePaint.colorFilter = if (light >= 1.0) null else android.graphics.LightingColorFilter(android.graphics.Color.rgb(k, k, k), 0)
        }
        if (deskTo.right != width || deskTo.bottom != height || picture !== deskPictureUsed) {
            deskPictureUsed = picture
            val (w, h) = deskPart(picture.width, picture.height, width, height)
            deskFrom.set(0, 0, w, h)
            deskTo.set(0, 0, width, height)
        }
        canvas.drawBitmap(picture, deskFrom, deskTo, deskPicturePaint)
    }

    override fun onDraw(canvas: Canvas) {
        hurried = canvas.isHardwareAccelerated
        try {
            drawFrame(canvas)
        } finally {
            hurried = false
        }
    }

    /** True while what is drawn is for the next frame on screen, which goes without what is not ready. */
    private var hurried = false

    private fun drawFrame(canvas: Canvas) {
        val st = state ?: return
        drawDesk(canvas, st)
        drawDecor(canvas, st)
        // Room made and its page's caches rebuilt to hold it: the page draws as any other again.
        st.roomView?.let { v -> if (!v.live && st.roomSettled(v.page)) st.roomView = null }
        val room = st.roomView

        // Efnotes: a paginated turn between two rows is drawn as a leaf turning on the book's spine.
        // A pinch's edge give also sets the pull, but a zoom is no turn: the book stays as it is.
        val pinching = st.zoomingInProgress
        val turnRow = if (room == null && !pinching && !st.verticalScroll && st.flipOffsetX != 0.0) st.linkedNeighbourRow() else null
        if (turnRow != null) {
            st.bookShown = st.document
            drawBookTurn(canvas, st, turnRow)
            drawScrollbar(canvas, st)
            st.prefetchAndPrune()
            return
        }
        // Another turn often follows the one just made: its leaves are wanted sooner than after a rest.
        val turned = turning != null
        turning = null
        // Efnotes: the book the row lies in. It stays put while a row is pulled at the note's ends, but
        // shut it goes with its cover.
        val pulled = !pinching && st.flipOffsetX != 0.0
        val lies = if (st.verticalScroll) null else lie(st, st.currentRow, st.origin())
        // Efnotes: all of it is gone through, so what it takes is asked for, but nothing shows.
        val held = awaitsCover(st, lies)
        if (held) {
            canvas.save()
            canvas.clipRect(0f, 0f, 0f, 0f)
        }
        if (lies != null) drawBook(canvas, st, if (pulled && !lies.shut) lies.at(lies.spine + st.flipOffsetX) else lies, pinching)

        // On a shut book's cover the print goes on round the page: the page's own soft edge would draw a line there.
        val onCover = lies?.takeIf { it.shut }?.let { beside(it, it.alone!!, it.turn) }
        if (onCover != null) {
            canvas.save()
            onCover.inset(BookArt.SOFT.toFloat(), BookArt.SOFT.toFloat())
            canvas.clipRect(onCover)
        }

        val r = AndroidRenderer(canvas).apply { mathPace = MathRendering.Pace.LIVE; live = true }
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
                blit.drawInk(r)
                mainHandler.removeCallbacks(sharpDebounce)
                // Off the exact rendered view (panned or zoomed): re-render for where we settle.
                val exact = blit.scale == 1.0 && blit.dx == 0.0 && blit.dy == 0.0 && !blit.standsIn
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

        if (onCover != null) canvas.restore()

        // Outlines go on last, over each page's soft edge and the sharp viewport alike.
        if (st.pageBorders && onCover == null) {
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
            if (lies != null) {
                if (!pulled) drawSinks(canvas, st, lies, pinching)
                drawJoint(canvas, lies)
            }
            neighbour?.let { (row, offset) -> drawSpineShade(canvas, st, st.rowRanges()[row], origin + offset) }
            if (lies != null) drawTrim(canvas, st, if (pulled && !lies.shut) lies.at(lies.spine + st.flipOffsetX) else lies, 1.0)
        }

        if (held) canvas.restore()

        drawOverlay?.invoke(r, canvas)

        // Elastic "pull past the end to add a page" affordance, on top of everything (viewport space).
        if (st.overscrollY > 1.0) {
            drawOverscrollIndicator(canvas, st)
        } else if (!st.readOnly && !st.verticalScroll && st.flipOffsetX > 1.0 && st.currentRow >= st.rowRanges().size - 1) {
            drawFlipAddPageIndicator(canvas, st)
        }

        drawScrollbar(canvas, st)

        st.prefetchAndPrune()

        if (lies != null && canvas.isHardwareAccelerated) {
            mainHandler.removeCallbacks(leavesAhead)
            mainHandler.postDelayed(leavesAhead, if (turned) 0L else LEAVES_AHEAD_MS)
        }

        // Debug HUD on top, reading the just-pruned cache state (viewport space).
        debugOverlay.sampleFrame(System.nanoTime())
        debugOverlay.draw(r, st)

        // A formula still being set shimmers in its place; keep the sweep moving until it lands.
        if (r.standIns > 0) postInvalidateDelayed(SHIMMER_FRAME_MS)
    }

    // ---- Efnotes book: the boards and leaves round a paginated row, the spine's shade, and the page turn ----

    private var bookAwaited: Document? = null
    private var awaitedFrom = 0L

    /**
     * Whether the shut book a note opens as is still being painted: it comes up with its cover on, not
     * as a bare sheet that turns into it. Past [COVER_WAIT_MS] it is shown as far as it is.
     */
    private fun awaitsCover(st: CanvasState, lie: Lie?): Boolean {
        val doc = st.document
        if (st.bookShown === doc) return false
        val half = lie?.takeIf { it.shut && hurried }?.alone
        if (half != null) {
            val now = android.os.SystemClock.uptimeMillis()
            if (bookAwaited !== doc) {
                bookAwaited = doc
                awaitedFrom = now
                postInvalidateDelayed(COVER_WAIT_MS)
            }
            val ready = coverBuilt(st, half) && st.highlightersBuilt(doc.pages[half.page]) && faces.last(coverRole(doc.pages[half.page], lie)) != null
            if (!ready && now - awaitedFrom < COVER_WAIT_MS) return true
        }
        st.bookShown = doc
        bookAwaited = null
        return false
    }

    /** Whether what shows of the page on a shut book's cover is drawn. */
    private fun coverBuilt(st: CanvasState, half: Half): Boolean {
        val pr = st.pageRects.getOrNull(half.page) ?: return true
        val page = st.document.pages[half.page]
        return st.shownBuilt(page, st.displayRectToPage(page, st.visibleContentRect().translate(-pr.left, -pr.top)))
    }

    private fun coverRole(page: Page, lie: Lie) = "cover|${page.uid}|${lie.turn}"

    private val shadePaint = Paint(Paint.DITHER_FLAG)
    private val bindingPaint = Paint()
    private val art = BookArt()
    private val block = BookBlock()

    /** A page of a row as it lies in its book, in book units: [y] down from the row's top, over [stack] of leaves. */
    private class Half(val page: Int, val w: Double, val h: Double, val y: Double, val stack: Double) {
        fun over(stack: Double, page: Int = this.page) = Half(page, w, h, y, stack)
    }

    /**
     * How a row lies in its book on screen: [spine] and [top] where it is bound (viewport px), [unit] a
     * book unit ([BookDepth]) in px, and its pages either side of the spine. [shut]: the book is closed,
     * the page alone its cover, on the side it lies when shut. [flat]: wire-bound, its pages do not go down into the spine.
     */
    private class Lie(val spine: Double, val top: Double, val unit: Double, val h: Double, val left: Half?, val right: Half?, val shut: Boolean, val flat: Boolean) {
        /** 1 for a book bound at the left of its page, or open; -1 for a page alone that is bound at its right. */
        val turn: Int get() = if (right == null) -1 else 1
        val alone: Half? get() = if (left == null) right else if (right == null) left else null
        val dip: Double get() = if (!flat && left != null && right != null) BookDepth.dip(left.stack, right.stack) else 0.0

        fun with(left: Half?, right: Half?) = Lie(spine, top, unit, h, left, right, shut, flat)
        fun at(spine: Double) = Lie(spine, top, unit, h, left, right, shut, flat)
    }

    private fun lie(st: CanvasState, row: Int, origin: Pt): Lie? {
        val pages = st.rowRanges().getOrNull(row) ?: return null
        val a = st.pageRects.getOrNull(pages.first) ?: return null
        val content = st.bookUnit(pages)
        if (content <= 0.0 || st.zoom <= 0.0) return null
        val n = st.document.pages.size
        val b = if (pages.first != pages.last) st.pageRects.getOrNull(pages.first + 1) ?: return null else null
        val top = if (b == null) a.top else minOf(a.top, b.top)
        val h = (if (b == null) a.h else maxOf(a.bottom, b.bottom) - top) / content
        fun half(i: Int, r: Rect, stack: Double) = Half(i, r.w / content, r.h / content, (r.top - top) / content, stack)
        fun x(at: Double) = origin.x + at * st.zoom
        val y = origin.y + top * st.zoom
        val unit = content * st.zoom
        if (b != null) {
            val stacks = BookDepth.open(n, pages.first, pages.first + 1)
            return Lie(x((a.right + b.left) / 2.0), y, unit, h, half(pages.first, a, stacks.left), half(pages.first + 1, b, stacks.right), false, st.document.make.spiral)
        }
        // A page alone is bound at its left, but the last of a book of spreads lies left of the spine.
        val bound = !st.paired || row == 0
        val it = half(pages.first, a, BookDepth.alone(n, pages.first, bound))
        return Lie(x(if (bound) a.left else a.right), y, unit, h, if (bound) null else it, if (bound) it else null, st.paired && st.isCover(pages.first), st.document.make.spiral)
    }

    /** Stand [canvas] in [lie]'s book units, the spine at x 0 and the pages' top at y 0; [turn] -1 with left and right changed over. */
    private fun toUnits(canvas: Canvas, lie: Lie, turn: Int = 1) {
        canvas.translate(lie.spine.toFloat(), lie.top.toFloat())
        canvas.scale((turn * lie.unit).toFloat(), lie.unit.toFloat())
    }

    /** The boards of [lie] at rest: under both its pages, or under a page alone. */
    private fun drawBoards(canvas: Canvas, st: CanvasState, lie: Lie, moving: Boolean) {
        art.ink(st.palette.bookCover, st.palette.isDark)
        val edge = BookDepth.SQUARE
        val fall = BookDepth.FALL
        val lying = lie.alone?.let {
            BookArt.Lying(-edge, it.w + it.stack + edge, lie.h, it.stack * fall, it.stack * fall, 0.0, it.w)
        } ?: BookArt.Lying(
            -(lie.left!!.w + lie.left.stack + edge), lie.right!!.w + lie.right.stack + edge, lie.h,
            lie.left.stack * fall, lie.right.stack * fall, -lie.left.w, lie.right.w,
        )
        canvas.save()
        toUnits(canvas, lie, lie.turn)
        val made = boardsFor(canvas, lying, lie.unit, moving)
        if (made != null) art.layBoards(canvas, made) else art.boards(canvas, lying)
        canvas.restore()
    }

    private var boards: BookArt.Boards? = null
    private var boardsAsked: String? = null

    /**
     * The picture there is of the boards of a book lying as [lying], or as good as: it is drawn again when the
     * book lies otherwise, or, unless [moving], at another size, and the one before serves until that is done.
     */
    private fun boardsFor(on: Canvas, lying: BookArt.Lying, px: Double, moving: Boolean): BookArt.Boards? {
        val has = boards
        val key = art.boardsKey(lying, px)
        if (has?.key == key) return has
        fun take(new: BookArt.Boards) { boards?.recycle(); boards = new }
        if (!on.isHardwareAccelerated) return if (moving && has != null && art.nearly(has, lying)) has else art.makeBoards(lying, px).also(::take)
        if (!moving && boardsAsked != key) {
            boardsAsked = key
            val board = state?.palette?.bookCover ?: return has
            val dark = state?.palette?.isDark == true
            aside {
                asideArt.ink(board, dark)
                val new = runCatching { asideArt.makeBoards(lying, px).also { it.ready() } }.getOrNull()
                mainHandler.post {
                    if (new != null && boardsAsked == key) { take(new); requestRender() } else new?.recycle()
                }
            }
        }
        return has?.takeIf { art.nearly(it, lying) }
    }

    /** The leaves of [lie] showing past its pages, in those pages' own colours. */
    private fun drawLeaves(canvas: Canvas, st: CanvasState, lie: Lie, moving: Boolean = false) {
        for (side in SIDES) {
            val half = (if (side > 0) lie.right else lie.left) ?: continue
            val leaves = leavesOf(st, half, side, lie.unit, moving) ?: continue
            val alone = lie.alone != null
            canvas.save()
            toUnits(canvas, lie)
            canvas.translate(0f, half.y.toFloat())
            art.stack(
                canvas, leaves, side, half.w, half.h, half.stack,
                (if (alone) half else lie.left!!).stack * BookDepth.FALL, (if (alone) half else lie.right!!).stack * BookDepth.FALL, lie.dip,
            )
            canvas.restore()
        }
    }

    /** The pages of [lie] going down into the binding: over the pages themselves, whose colours it carries on. */
    private fun drawSinks(canvas: Canvas, st: CanvasState, lie: Lie, moving: Boolean = false) {
        if (lie.dip <= 0.0) return
        for (side in SIDES) {
            val half = (if (side > 0) lie.right else lie.left) ?: continue
            canvas.save()
            toUnits(canvas, lie)
            canvas.translate(0f, half.y.toFloat())
            art.sink(canvas, leavesOf(st, half, side, lie.unit, moving), side, half.h, half.w, lie.dip, spineStrength(half, side), sinkEdge(st), sinkHair(st, lie))
            canvas.restore()
        }
    }

    /** A page's outline goes down into the binding with it, a pixel wide; without outlines a faint shade tells it from the leaves. */
    private fun sinkEdge(st: CanvasState): Int = if (st.pageBorders) st.palette.paperBorder.toArgb() else 0x2E000000
    private fun sinkHair(st: CanvasState, lie: Lie): Double = if (st.pageBorders) 1.0 / lie.unit else 0.6

    /** The shade in the middle of a spread, next to what it is at its darkest: less over fewer leaves, and on the side the light comes to. */
    private fun spineStrength(half: Half, side: Int): Double = BookDepth.shade(half.stack) * (if (side > 0) 0.86 else 1.0)

    private class SeenEdge(val edge: PageEdge, val built: Int, val paper: Int)

    private val seenEdges = object : LinkedHashMap<Long, SeenEdge>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, SeenEdge>) = size > 16
    }

    /** Pixels to a unit when the view last lay still: the leaves keep their lines while a pinch goes on. */
    private var stillPx = 0.0

    private fun leavesOf(st: CanvasState, half: Half, side: Int, unit: Double, moving: Boolean): BookArt.Leaves? {
        val edge = edgeOf(st, half, side, moving) ?: return null
        if (!moving || stillPx <= 0.0) stillPx = unit
        return art.leaves(edge, half.stack, half.h, stillPx)
    }

    /** The colours page [half] shows at its edges, taken from what is drawn of it and again as more of it is. */
    private fun edgeOf(st: CanvasState, half: Half, side: Int, moving: Boolean): PageEdge? {
        val page = st.document.pages.getOrNull(half.page) ?: return null
        val pr = st.pageRects.getOrNull(half.page) ?: return null
        val key = page.uid * 2 + (if (side > 0) 1 else 0)
        val paper = st.paperColor(page).toArgb()
        val built = st.bandsBuilt(page)
        val seen = seenEdges[key]
        val tint = st.document.make.edge
        if (seen != null && seen.edge.tint == tint && (moving || (seen.paper == paper && seen.built >= built))) return seen.edge
        val content = pr.w / half.w
        val outer = if (side > 0) pr.right else pr.left
        val bound = if (side > 0) pr.left else pr.right
        fun across(from: Double, to: Double) = Rect.ltrb(minOf(from, to), pr.top, maxOf(from, to), pr.bottom)
        val band = 2.5 * content
        val sides = sample(st, half.page, across(outer - side * 5 * content, outer), 3, PageEdge.OUTER)
        val foot = sample(st, half.page, across(bound, bound + side * PageEdge.FOOT_REACH * content).let { Rect.ltrb(it.left, pr.bottom - band, it.right, pr.bottom) }, PageEdge.FOOT, 3)
        val whole = sample(st, half.page, Rect.ltrb(pr.left, pr.bottom - band, pr.right, pr.bottom), 32, 2)
        val low = middle(whole)
        fun light(c: Int) = (c shr 16 and 0xFF) * 3 + (c shr 8 and 0xFF) * 6 + (c and 0xFF)
        val edge = PageEdge(
            IntArray(PageEdge.OUTER) { j -> middle(IntArray(3) { k -> sides[j * 3 + k] }) },
            IntArray(PageEdge.FOOT) { i ->
                val x = if (side > 0) i else PageEdge.FOOT - 1 - i
                middle(IntArray(9) { k -> foot[(k / 3) * PageEdge.FOOT + (x + k % 3 - 1).coerceIn(0, PageEdge.FOOT - 1)] })
            },
            // A page may be printed to its edges, or its paper be the PDF's and not the note's: the lightest there is.
            listOf(low, middle(sides), middle(foot)).maxBy(::light), low, tint,
        )
        seenEdges[key] = SeenEdge(edge, built, paper)
        return edge
    }

    /** The colours of [cols] by [rows] points spread evenly over the part [of] of page [i] (content space), as its layers hold it. */
    private fun sample(st: CanvasState, i: Int, of: Rect, cols: Int, rows: Int): IntArray {
        val page = st.document.pages[i]
        val at = List(cols * rows) { k -> st.toPageSpace(i, Pt(of.left + (k % cols + 0.5) * of.w / cols, of.top + (k / cols + 0.5) * of.h / rows)) }
        return st.colorsAt(page, at, st.paperColor(page).toArgb())
    }

    /** The middle colour of [of], channel by channel: a line or a word at the edge leaves it as it is. */
    private fun middle(of: IntArray): Int {
        fun channel(shift: Int) = IntArray(of.size) { of[it] shr shift and 0xFF }.apply { sort() }[of.size / 2]
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /**
     * The book under a row at rest: its boards on the desk and the leaves under its pages, or the whole
     * of it shut, for its cover to be drawn on.
     */
    private fun drawBook(canvas: Canvas, st: CanvasState, lie: Lie, moving: Boolean) {
        if (lie.shut) {
            drawShut(canvas, st, lie, moving)
            return
        }
        drawBoards(canvas, st, lie, moving)
        drawLeaves(canvas, st, lie, moving)
        // Pinched, the two pages of a spread may share a pixel at the spine: paper shows there, not the board.
        val left = lie.left ?: return
        if (lie.right == null) return
        bindingPaint.color = st.paperColor(st.document.pages[left.page]).toArgb()
        val spine = lie.spine.toFloat()
        canvas.drawRect(spine - 1f, lie.top.toFloat(), spine + 1f, (lie.top + lie.h * lie.unit).toFloat(), bindingPaint)
    }

    /** The soft valley down the middle of an open spread: [pages], with their row at [origin], darken toward the spine. */
    private fun drawSpineShade(canvas: Canvas, st: CanvasState, pages: Iterable<Int>, origin: Pt) {
        for (i in pages) {
            val row = st.rowOf(i)
            val edge = SpineShade.edge(row, i)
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
            // Fewer leaves under a page let it down less far, and the right one is turned to the light.
            val stacks = BookDepth.open(st.document.pages.size, row.first, row.last)
            val strength = if (edge > 0) BookDepth.shade(stacks.left) else BookDepth.shade(stacks.right) * 0.86
            shadePaint.alpha = (255 * strength).toInt()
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

    private fun drawPagesAt(canvas: Canvas, st: CanvasState, pages: List<Int>, origin: Pt, borders: Boolean = st.pageBorders) {
        if (pages.isEmpty()) return
        val r = AndroidRenderer(canvas).apply { mathPace = MathRendering.Pace.LIVE; live = true }
        r.save()
        r.translate(origin.x, origin.y)
        r.scale(st.zoom, st.zoom)
        for (i in pages) {
            val pr = st.pageRects.getOrNull(i) ?: continue
            val page = st.document.pages[i]
            drawPage(r, st, page, pr, pr)
            drawHighlighters(r, st, page, pr, st.displayRectToPage(page, pr.translate(-pr.left, -pr.top)))
            // At rest the overlay draws what is selected; on a page that turns it lies like the rest.
            r.withSave {
                r.clipRect(pr)
                r.translate(pr.left, pr.top)
                st.paintLiftedOverInk?.invoke(page, r)
            }
        }
        r.restore()
        if (borders) {
            borderPaint.color = st.palette.paperBorder.toArgb()
            for (i in pages) drawPageBorder(canvas, st, i, origin)
        }
        drawSpineShade(canvas, st, pages, origin)
    }

    /**
     * The turn: the row being left and the one arriving both rest where they lie in the book, and the
     * leaf between them goes over. A sheet of paper curls ([LeafCurl]) from the corner it was taken by,
     * its back coming into sight as the front goes; a cover swings over as the board it is, with every
     * leaf read so far ([BookBlock]). Either way the free edge keeps up with the finger
     * ([CanvasState.flipOffsetX] over the travel).
     */
    private fun drawBookTurn(canvas: Canvas, st: CanvasState, toRow: Int) {
        val sign = if (st.flipOffsetX > 0.0) 1.0 else -1.0
        val forward = sign > 0
        val t = turnTo(st, toRow, forward) ?: return
        val p = (kotlin.math.abs(st.flipOffsetX) / t.travel).coerceIn(0.0, 1.0)
        val from = t.from
        val to = t.to
        val restFrom = t.fromAt
        val restTo = t.toAt
        // Its leaf not painted yet, the book lies still a moment longer: no frame waits for a picture.
        val going = st.currentRow to toRow
        if (turning?.first != going) turning = going to false
        fun starts(ready: Boolean): Boolean {
            if (turning?.second == true) return true
            if (ready) turning = going to true else drawStill(canvas, st, from, restFrom)
            return ready
        }
        if (!st.paired) {
            val (front, back) = sheetFaces(canvas, st, t)
            if (starts(front.lifts && back?.bmp != null)) drawSheetTurn(canvas, st, from, restFrom, to, restTo, forward, p, front?.bmp ?: return, back?.bmp ?: return)
            return
        }

        // Where the leaves fold, at rest on each side of the turn. A closed book (a lone page) lies
        // in the middle of the desk and an open one has its spine there, so opening or closing the
        // book slides it over by half a page while the cover swings; between spreads it stays put.
        // An open spread comes to rest with its spine on a whole pixel, so the leaf lands on that very one.
        val lands = if (to.alone == null) Math.round(to.spine).toDouble() else to.spine
        val spine = from.spine + (lands - from.spine) * BookDepth.ease(p)
        val fromOrigin = restFrom + Pt(spine - from.spine, 0.0)
        val toOrigin = restTo + Pt(spine - to.spine, 0.0)
        val a = from.at(spine)
        val b = to.at(spine)
        if (a.shut || b.shut) {
            val (cover, inside) = coverFaces(canvas, st, t)
            if (!starts(if (a.shut) cover?.bmp != null else inside.lifts)) return
            if (a.shut) drawCoverTurn(canvas, st, a, fromOrigin, b, toOrigin, p, cover?.bmp, inside?.bmp)
            else drawCoverTurn(canvas, st, b, toOrigin, a, fromOrigin, 1.0 - p, cover?.bmp, inside?.bmp)
            // The band is off before the cover lifts, and the ribbon is found as it comes to lie; the wire goes round with it.
            val open = if (a.shut) p else 1.0 - p
            fun past(from: Double, over: Double) = BookDepth.ease((open - from) / over)
            drawTrim(canvas, st, if (a.shut) a else b, 1.0 - past(0.2, 0.25), band = 1.0 - past(0.0, 0.07), wire = 1.0 - past(0.45, 0.2))
            drawTrim(canvas, st, if (a.shut) b else a, past(0.6, 0.3), wire = past(0.38, 0.2))
            return
        }
        val (face, reverse) = leafFaces(canvas, st, t)
        if (!starts(face.lifts && reverse?.bmp != null)) return

        // What lies still: the near side of the row being left, the far side of the arriving one.
        val side = if (forward) 1 else -1
        fun half(l: Lie, right: Boolean) = if (right) l.right else l.left
        val front = half(a, forward)
        val back = half(b, !forward)
        val stillFrom = half(a, !forward)
        val stillTo = half(b, forward)
        val any = front ?: back ?: return
        val frontAt = beside(a, any, side)
        val backAt = beside(b, any, -side)

        // The leaves go from one side to the other with the leaf; their edges keep the colours of the
        // page that lay on them until the next one has come down on it.
        fun lying(x: Half?, y: Half?, late: Double): Half? {
            val stack = (x?.stack ?: 0.0).let { it + ((y?.stack ?: 0.0) - it) * p }
            val shown = (if (p < late) x ?: y else y ?: x) ?: return null
            return shown.over(stack)
        }
        val near = lying(stillFrom, back, 0.85)
        val far = lying(front, stillTo, 0.15)
        val lies = a.with(if (forward) near else far, if (forward) far else near)
        // A last page left alone has no board beside it: that one comes and goes with the leaf over it.
        val whole = a.alone == null && b.alone == null
        val gone = if (a.alone == null) p else 1.0 - p
        if (whole) drawBoards(canvas, st, a, moving = true) else drawPart(canvas, st, lies, gone)
        if (whole) drawLeaves(canvas, st, lies) else drawLeaves(canvas, st, lies.with(lies.left, null))
        drawPagesAt(canvas, st, listOfNotNull(stillFrom?.page), fromOrigin)
        drawPagesAt(canvas, st, listOfNotNull(stillTo?.page), toOrigin)
        if (whole) drawSinks(canvas, st, lies)

        val print = face?.bmp ?: return
        val under = reverse?.bmp ?: return
        val pages = RectF(frontAt).apply { union(backAt) }
        val colour = sheetColour(st, front ?: back, side)
        if (!whole) {
            // Its shade falls on the desk there, and fades on it.
            pages.inset(-pages.height() * 0.1f, -pages.height() * 0.1f)
            drawCurl(canvas, st, print, under, frontAt, side, p, pages, null, lies.unit.toFloat(), colour)
            drawTrim(canvas, st, a, 1.0 - p)
            drawTrim(canvas, st, b, p)
            return
        }
        val foot = (lies.top + (lies.h + maxOf(lies.left?.stack ?: 0.0, lies.right?.stack ?: 0.0) * BookDepth.FALL + BookDepth.SQUARE) * lies.unit).toFloat()
        val board = RectF(
            (spine - ((lies.left?.let { it.w + it.stack } ?: 0.0) + BookDepth.SQUARE) * lies.unit).toFloat(), pages.top,
            (spine + ((lies.right?.let { it.w + it.stack } ?: 0.0) + BookDepth.SQUARE) * lies.unit).toFloat(), foot,
        )
        drawCurl(canvas, st, print, under, frontAt, side, p, pages, board, lies.unit.toFloat(), colour)
        trimUnderLeaf(canvas, st, lies, p)
    }

    /** The colour of the paper [half] is printed on. */
    private fun sheetColour(st: CanvasState, half: Half?, side: Int): Int =
        half?.let { edgeOf(st, it, side, moving = true)?.paper } ?: st.palette.paper.toArgb()

    /** The place on screen of a leaf the size of [half], on [side] of [lie]'s spine: its own page's there, if it has one. */
    private fun beside(lie: Lie, half: Half, side: Int): RectF {
        val h = (if (side > 0) lie.right else lie.left) ?: half
        val out = lie.spine + side * h.w * lie.unit
        val top = lie.top + h.y * lie.unit
        return RectF(minOf(lie.spine, out).toFloat(), top.toFloat(), maxOf(lie.spine, out).toFloat(), (top + h.h * lie.unit).toFloat())
    }

    /** The boards of a book whose last leaf turns to lie alone, [gone] of the way: the right one is left as far as the leaf's bend. */
    private fun drawPart(canvas: Canvas, st: CanvasState, lie: Lie, gone: Double) {
        val left = lie.left ?: return
        val w = lie.right?.w ?: left.w
        val stack = lie.right?.stack ?: 0.0
        val reach = 1.0 - gone
        val r = (w + stack) * reach + BookDepth.SQUARE
        val low = left.stack * BookDepth.FALL
        // With little of it left there is no room for a slope: it comes to lie level with the other.
        val fall = low + (stack * BookDepth.FALL - low) * BookDepth.ease((r - 30.0) / 60.0)
        art.ink(st.palette.bookCover, st.palette.isDark)
        canvas.save()
        toUnits(canvas, lie)
        art.boards(canvas, -(left.w + left.stack + BookDepth.SQUARE), r, lie.h, low, fall, false, BookArt.ROUND, -left.w, w * reach)
        canvas.restore()
    }

    /**
     * The cover of a [shut] book, its page at [shutAt], going over to the spread it opens at, [open] with
     * its row at [openAt], [p] of the way; shutting it is the same played back. A back cover is the
     * front of the book looked at from behind.
     */
    private fun drawCoverTurn(
        canvas: Canvas, st: CanvasState, shut: Lie, shutAt: Pt, open: Lie, openAt: Pt, p: Double,
        cover: android.graphics.Bitmap?, inside: android.graphics.Bitmap?,
    ) {
        val turn = shut.turn
        val page = shut.alone ?: return
        val inner = (if (turn > 0) open.left else open.right) ?: open.alone ?: return
        val rest = (if (turn > 0) open.right else open.left)?.takeIf { it !== inner }
        val n = st.document.pages.size
        block.set(p, page.w, page.h, n, if (turn > 0) inner.page else n - 1 - inner.page)
        val still: ((Canvas) -> Unit)? = rest?.let { r ->
            { c ->
                c.save()
                c.scale((turn / open.unit).toFloat(), (1.0 / open.unit).toFloat())
                c.translate(-open.spine.toFloat(), -open.top.toFloat())
                drawPagesAt(c, st, listOf(r.page), openAt)
                c.restore()
            }
        }
        turnCover(canvas, st, shut, cover, inside, inner, rest ?: inner, still)
    }

    private fun turnCover(
        canvas: Canvas, st: CanvasState, shut: Lie, cover: android.graphics.Bitmap?, inside: android.graphics.Bitmap?, inner: Half, rest: Half, still: ((Canvas) -> Unit)?,
    ) {
        val turned = leavesOf(st, inner, -shut.turn, shut.unit, false) ?: return
        val left = leavesOf(st, rest, shut.turn, shut.unit, false) ?: return
        art.ink(st.palette.bookCover, st.palette.isDark)
        art.wired = shut.flat
        canvas.save()
        toUnits(canvas, shut, shut.turn)
        art.turn(canvas, block, cover, inside, turned, left, still, sinkEdge(st), sinkHair(st, shut))
        canvas.restore()
    }

    /** The book lying shut, the leaves it will open at already told apart from the rest: just as its cover begins to turn. */
    private fun drawShut(canvas: Canvas, st: CanvasState, lie: Lie, moving: Boolean) {
        val page = lie.alone ?: return
        val rows = st.rowRanges()
        val next = if (lie.turn > 0) st.openRow?.takeIf { it in rows.indices } ?: 1 else rows.lastIndex - 1
        val open = lie(st, next, Pt.ZERO) ?: return
        val inner = (if (lie.turn > 0) open.left else open.right) ?: open.alone ?: return
        val rest = (if (lie.turn > 0) open.right else open.left) ?: inner
        val n = st.document.pages.size
        block.set(0.0, page.w, page.h, n, if (lie.turn > 0) inner.page else n - 1 - inner.page)
        val origin = Pt(lie.spine - (st.pageRects[page.page].let { if (lie.turn > 0) it.left else it.right }) * st.zoom, lie.top - st.pageRects[page.page].top * st.zoom)
        // Of a page not drawn yet the print would go on round it as bare paper: the one there was serves till it is.
        val face = if (canvas.isHardwareAccelerated && !coverBuilt(st, page)) faces.last(coverRole(st.document.pages[page.page], lie))?.bmp
        else coverFace(canvas, st, page, origin, lie, moving)?.bmp
        turnCover(canvas, st, lie, face, null, inner, rest, null)
    }

    private val trim = BookTrim()

    /** [drawTrim] over [lie] while a leaf turns above it, [p] of the way over: hidden by what of it has gone over, and found again on it as it comes to lie. */
    private fun trimUnderLeaf(canvas: Canvas, st: CanvasState, lie: Lie, p: Double) {
        if (!trimmed(st)) return
        leafEdge.rewind()
        for (k in 0 until LeafCurl.EDGE_POINTS) {
            val x = curl.edge[k * 2]
            val y = curl.edge[k * 2 + 1]
            if (k == 0) leafEdge.moveTo(x, y) else leafEdge.lineTo(x, y)
        }
        leafEdge.close()
        canvas.save()
        canvas.clipOutPath(leafEdge)
        drawTrim(canvas, st, lie, 1.0)
        canvas.restore()
        drawTrim(canvas, st, lie, BookDepth.ease((p - 0.8) / 0.2))
    }

    /** Whether the notebook has anything to be drawn by [drawTrim]. */
    private fun trimmed(st: CanvasState): Boolean = st.document.make.let { it.ribbon != null || it.band != null || it.spiral }

    /**
     * What the notebook is made up with, over [lie] as it lies: open, the [ribbon] and the [wire] down its middle; a
     * page alone, the ribbon's end below it and the wire at its edge, and round it, shut, the [band]; so much of each.
     */
    private fun drawTrim(canvas: Canvas, st: CanvasState, lie: Lie, ribbon: Double, band: Double = ribbon, wire: Double = ribbon) {
        if (!trimmed(st)) return
        val make = st.document.make
        canvas.save()
        val alone = lie.alone
        if (alone != null) {
            toUnits(canvas, lie, lie.turn)
            val size = alone.w / BookDepth.PAGE
            val low = lie.h + (if (lie.shut) BookDepth.whole(st.document.pages.size) else alone.stack) * BookDepth.FALL
            val foot = low + BookDepth.SQUARE + BookDepth.BOARD
            make.ribbon?.let { trim.tail(canvas, it, alone.w * 0.64, if (lie.shut) (lie.h + BookDepth.SQUARE + low) / 2 else lie.h, foot, size, ribbon) }
            if (lie.shut) make.band?.let { trim.band(canvas, it, alone.w * 0.89, BookBlock.COVER_TOP, foot, size, band) }
            if (make.spiral) trim.wire(canvas, lie.h, size, open = false, wire)
        } else {
            toUnits(canvas, lie)
            val size = lie.left!!.w / BookDepth.PAGE
            val fall = BookDepth.fall(0.0, lie.left.stack, lie.right!!.stack)
            make.ribbon?.let { trim.ribbon(canvas, it, lie.h + fall + BookDepth.SQUARE + BookDepth.BOARD, size, ribbon) }
            if (make.spiral) trim.wire(canvas, lie.h, size, open = true, wire)
        }
        canvas.restore()
    }

    /** The fold of a shut book's cover, over the page printed on it. */
    private fun drawJoint(canvas: Canvas, lie: Lie) {
        if (!lie.shut || lie.flat) return
        canvas.save()
        toUnits(canvas, lie, lie.turn)
        art.joint(canvas, 0.0, lie.h)
        canvas.restore()
    }

    /**
     * A turn between two lone pages, bound at their left edge: going on, the page at hand goes over and
     * off the next one; going back, the page before comes over again onto this one. With no page of its
     * own beside it, the sheet's back shows its print through, and it fades as it leaves the desk.
     */
    private fun drawSheetTurn(
        canvas: Canvas, st: CanvasState, from: Lie, fromAt: Pt, to: Lie, toAt: Pt, forward: Boolean, p: Double,
        front: android.graphics.Bitmap, back: android.graphics.Bitmap,
    ) {
        val leaf = if (forward) from else to
        val under = if (forward) to else from
        val gone = if (forward) p else 1.0 - p
        val page = leaf.right ?: return
        val below = under.right ?: return
        val lr = beside(leaf, page, 1)
        val ur = beside(under, below, 1)
        val lies = under.with(null, below.over(page.stack + (below.stack - page.stack) * gone))
        drawBoards(canvas, st, lies, moving = true)
        drawLeaves(canvas, st, lies)
        drawPagesAt(canvas, st, listOf(below.page), if (forward) toAt else fromAt)
        val over = RectF(lr).apply { union(ur); left -= lr.width() }
        val stack = lies.right!!.stack
        val board = RectF(
            ur.left, ur.top, ur.right + ((stack + BookDepth.SQUARE) * lies.unit).toFloat(),
            ur.bottom + ((stack * BookDepth.FALL + BookDepth.SQUARE) * lies.unit).toFloat(),
        )
        drawCurl(
            canvas, st, front, back, lr, 1, gone, over, board, leaf.unit.toFloat(), sheetColour(st, page, 1),
            1f - BookDepth.ease((gone - 0.6) / 0.36).toFloat(),
        )
        trimUnderLeaf(canvas, st, lies, gone)
    }

    private val curl = LeafCurl()
    private val meshPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val leafEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val leafEdge = android.graphics.Path()
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val underBend = FloatArray((LeafCurl.RIM + 1) * 4)
    private val bendShadow = SoftShadow()
    private val leafShadow = SoftShadow()

    // ---- pictures of pages, for the leaves and covers that turn ----

    private var asideExecutor: ExecutorService? = null

    /** Runs what paints a picture off the main thread, whose wait would be a screen standing still. */
    internal var aside: (() -> Unit) -> Unit = { work -> asideExecutor?.takeIf { !it.isShutdown }?.execute(work) ?: work() }

    /** Draws for [aside] alone: a [BookArt] serves one thread. */
    private val asideArt = BookArt()

    /** The turn being drawn, from row to row, and whether its leaf has lifted; null at rest. */
    private var turning: Pair<Pair<Int, Int>, Boolean>? = null

    /** Whether a finger or the pen is on the page. */
    private var touched = false

    /** A picture to be painted: whose it is ([role]), what tells it from others of the same ([key]), and what is on it. */
    private class Told(val role: String, val key: String, val w: Int, val h: Int, val finish: ((android.graphics.Bitmap) -> Unit)? = null, val draw: (Canvas) -> Unit)

    /** What there is of a picture asked for: none if it could not be painted, and [now] false while a newer one is on its way. */
    private class Face(val bmp: android.graphics.Bitmap?, val now: Boolean)

    /** Whether a leaf may lift with it: it shows its page as that lies there. */
    private val Face?.lifts: Boolean get() = this != null && now && bmp != null

    private class Painted(val key: String, val bmp: android.graphics.Bitmap?) {
        var lent = false
            private set

        fun renamed(key: String) = Painted(key, bmp).also { it.lent = lent }

        /** The picture, to be kept by another for as long as it likes. */
        fun lend(): android.graphics.Bitmap? = bmp.also { lent = true }
    }

    /** The pictures painted lately, one of each role. */
    private inner class Faces {
        private val made = LinkedHashMap<String, Painted>(16, 0.75f, true)
        private val making = HashMap<String, String>()

        fun exact(t: Told): Painted? = made[t.role]?.takeIf { it.key == t.key && it.bmp != null }

        fun last(role: String): Painted? = made[role]

        /** The picture [t] tells of, or the last there was of its role while it is painted; null when there is none yet. */
        fun ask(t: Told): Face? {
            val has = made[t.role]
            if (has?.key != t.key && making[t.role] != t.key) {
                making[t.role] = t.key
                val told = android.graphics.Picture()
                val ok = runCatching { t.draw(told.beginRecording(t.w, t.h)); told.endRecording() }.isSuccess
                aside {
                    val b = if (ok) paint(told, t) else null
                    mainHandler.post {
                        if (making[t.role] == t.key) making.remove(t.role)
                        put(t.role, Painted(t.key, b))
                        requestRender()
                    }
                }
            }
            return has?.let { Face(it.bmp, it.key == t.key) }
        }

        private fun put(role: String, new: Painted) {
            // Where it could not be painted again, the one there was goes on.
            val old = made[role]
            made[role] = if (new.bmp == null && old?.bmp != null) old.renamed(new.key) else new.also { drop(old) }
            while (made.size > KEPT) drop(made.remove(made.keys.first()))
        }

        private fun drop(old: Painted?) {
            if (old != null && !old.lent) old.bmp?.recycle()
        }

        fun forget() {
            made.values.forEach(::drop)
            made.clear()
            making.clear()
        }
    }

    private val faces = Faces()

    /** Paint what [told] recorded: by the display's own processor where it can, on any thread. */
    private fun paint(told: android.graphics.Picture, t: Told): android.graphics.Bitmap? {
        if (t.finish == null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) runCatching {
            android.graphics.Bitmap.createBitmap(told, t.w, t.h, android.graphics.Bitmap.Config.HARDWARE)
        }.getOrNull()?.let { return it }
        return byHand(t) { it.drawPicture(told) }?.also { it.prepareToDraw() }
    }

    private fun byHand(t: Told, draw: (Canvas) -> Unit): android.graphics.Bitmap? = runCatching {
        android.graphics.Bitmap.createBitmap(t.w, t.h, android.graphics.Bitmap.Config.ARGB_8888).also { draw(Canvas(it)); t.finish?.invoke(it) }
    }.getOrNull()

    /** The picture [t] tells of for [on]: the screen is never kept waiting for it, any other canvas gets it at once. */
    private fun face(on: Canvas, t: Told): Face? = if (on.isHardwareAccelerated) faces.ask(t) else Face(byHand(t, t.draw), true)

    /** Tells what page [i] looks like from what it did: what its layers hold, and what goes over them live. */
    private fun look(st: CanvasState, i: Int): String {
        val page = st.document.pages[i]
        var h = st.paperColor(page).toArgb()
        fun add(v: Int) { h = h * 31 + v }
        for (layer in st.layersOf(page)) for (band in layer.bands) add((band?.surface as? com.xnotes.platform.AndroidRasterSurface)?.bitmap?.takeIf { !it.isRecycled }?.generationId ?: 0)
        for (item in page.items) if (item is Stroke && item.isHighlighterInk()) {
            add(System.identityHashCode(item)); add(st.highlighterStamp(item)); add(item.bounds().hashCode()); add(item.renderColor.hashCode()); add(if (st.isLiftedItem(item)) 1 else 0)
        }
        add(System.identityHashCode(st.fade))
        val lifted = st.liftedLook(page)
        add(lifted)
        if (lifted != 0) add(com.xnotes.platform.ImageDecoder.landings)
        return "$h|${st.zoom}|${st.pageBorders}|${st.flowLifted}|${page.items.size}"
    }

    /** One side of a leaf the size of [at]: the page of [half] as it lies there in [lie], its row at [origin], or plain paper. [flip] changes left and right over. */
    private fun leaf(st: CanvasState, half: Half?, origin: Pt, at: RectF, lie: Lie, flip: Boolean): Told {
        val k = minOf(1f, LEAF_MAX_PX / maxOf(at.width(), at.height(), 1f))
        // To the nearest pixel below, and never one less for a hair missing where the book lies elsewhere.
        val w = (at.width() * k + 0.01f).toInt().coerceAtLeast(1)
        val h = (at.height() * k + 0.01f).toInt().coerceAtLeast(1)
        val paper = st.palette.paper.toArgb()
        if (half == null) return Told("plain", "$w|$h|$paper", w, h) { it.drawColor(paper) }
        val right = half === lie.right
        return Told("leaf|${st.document.pages[half.page].uid}|$right|$flip", look(st, half.page) + "|${Math.round(lie.dip * 100)}", w, h) { c ->
            if (flip) c.scale(-1f, 1f, w / 2f, 0f)
            print(c, st, half, origin, at, lie, k)
        }
    }

    /** Draws the page of [half] as [leaf] pictures it, [k] times its size. */
    private fun print(c: Canvas, st: CanvasState, half: Half, origin: Pt, at: RectF, lie: Lie, k: Float) {
        c.drawColor(st.palette.paper.toArgb())
        c.scale(k, k)
        c.translate(-at.left, -at.top)
        drawPagesAt(c, st, listOf(half.page), origin)
        // At the spine its top goes down with the page into the binding.
        toUnits(c, lie)
        c.translate(0f, half.y.toFloat())
        art.cutTop(c, if (half === lie.right) 1 else -1, lie.dip)
    }

    /** The other side of a sheet printed on one side only, page [i]: its own paper, the print of [front] faint through it. */
    private fun through(front: Told, st: CanvasState, i: Int) = Told("through|" + front.role, front.key, front.w, front.h) { c ->
        c.drawColor(bare(st, i) or (0xFF shl 24))
        c.saveLayerAlpha(0f, 0f, front.w.toFloat(), front.h.toFloat(), 26)
        c.scale(-1f, 1f, front.w / 2f, 0f)
        front.draw(c)
        c.restore()
    }

    /**
     * The outside of the book's cover: the page of [half] printed on it and carried on round the edge
     * of its board, with that fold it opens at. It reads from the spine out, a back cover's too.
     */
    private fun coverFace(on: Canvas?, st: CanvasState, half: Half, origin: Pt, lie: Lie, moving: Boolean): Face? {
        val pr = st.pageRects.getOrNull(half.page) ?: return null
        val page = st.document.pages[half.page]
        val role = coverRole(page, lie)
        // A pinch draws the one there is larger or smaller.
        if (moving && on?.isHardwareAccelerated == true) faces.last(role)?.let { return Face(it.bmp, true) }
        val top = -BookBlock.COVER_TOP
        val wide = half.w + BookDepth.SQUARE
        val high = half.h + top + BookDepth.SQUARE - 0.4
        val px = minOf(lie.unit, LEAF_MAX_PX / maxOf(wide, high))
        val paper = st.paperColor(page).toArgb()
        val board = st.palette.bookCover
        val dark = st.palette.isDark
        val by = if (on?.isHardwareAccelerated == true) asideArt else art
        val told = Told(
            role, look(st, half.page), (wide * px).toInt().coerceAtLeast(2), (high * px).toInt().coerceAtLeast(2),
            finish = { b ->
                by.ink(board, dark)
                by.carryOn(b, Canvas(b), half.w * px, top * px, (top + half.h) * px, px)
            },
        ) { c ->
            c.drawColor(paper)
            c.save()
            c.translate(0f, (top * px).toFloat())
            c.scale((px / lie.unit * lie.turn).toFloat(), (px / lie.unit).toFloat())
            c.translate(-lie.spine.toFloat(), -(origin.y + pr.top * st.zoom).toFloat())
            drawPagesAt(c, st, listOf(half.page), origin, borders = false)
            c.restore()
        }
        return if (on == null) faces.exact(told)?.let { Face(it.lend(), true) } ?: Face(byHand(told, told.draw), true) else face(on, told)
    }

    /** A turn from the row at hand to another: both as they lie in the book at rest, and how far the finger goes. */
    private class Turn(val from: Lie, val fromAt: Pt, val to: Lie, val toAt: Pt, val forward: Boolean, val travel: Double)

    private fun turnTo(st: CanvasState, toRow: Int, forward: Boolean): Turn? {
        val travel = st.linkedPageTravel(toRow).coerceAtLeast(1.0)
        val fromAt = st.origin() + Pt(st.flipOffsetX, 0.0)
        val toAt = fromAt + st.linkedNeighbourOffset(toRow) - Pt(if (forward) travel else -travel, 0.0)
        return Turn(lie(st, st.currentRow, fromAt) ?: return null, fromAt, lie(st, toRow, toAt) ?: return null, toAt, forward, travel)
    }

    /** The two sides of the leaf [t] turns, for [on]. */
    private fun leafFaces(on: Canvas, st: CanvasState, t: Turn): Pair<Face?, Face?> {
        val side = if (t.forward) 1 else -1
        val front = if (t.forward) t.from.right else t.from.left
        val back = if (t.forward) t.to.left else t.to.right
        val any = front ?: back ?: return null to null
        return face(on, leaf(st, front, t.fromAt, beside(t.from, any, side), t.from, false)) to
            face(on, leaf(st, back, t.toAt, beside(t.to, any, -side), t.to, false))
    }

    /** The outside of the cover [t] turns and the page inside it, for [on]. */
    private fun coverFaces(on: Canvas, st: CanvasState, t: Turn): Pair<Face?, Face?> {
        val shut = if (t.from.shut) t.from else t.to
        val open = if (t.from.shut) t.to else t.from
        val page = shut.alone ?: return null to null
        val inner = (if (shut.turn > 0) open.left else open.right) ?: open.alone
        return coverFace(on, st, page, if (t.from.shut) t.fromAt else t.toAt, shut, moving = false) to
            inner?.let { face(on, leaf(st, it, if (t.from.shut) t.toAt else t.fromAt, beside(open, it, -shut.turn), open, shut.turn < 0)) }
    }

    /** The two sides of the lone sheet [t] turns, for [on]. */
    private fun sheetFaces(on: Canvas, st: CanvasState, t: Turn): Pair<Face?, Face?> {
        val lie = if (t.forward) t.from else t.to
        val page = lie.right ?: return null to null
        val front = leaf(st, page, if (t.forward) t.fromAt else t.toAt, beside(lie, page, 1), lie, false)
        return face(on, front) to face(on, through(front, st, page.page))
    }

    /** The colour of the paper page [i] is printed on, taken where a page is likeliest to be bare; the note's own where those differ. */
    private fun bare(st: CanvasState, i: Int): Int {
        val pr = st.pageRects[i]
        return BARE_SPOTS.map { (x, y) -> sample(st, i, Rect(pr.left + x * pr.w, pr.top + y * pr.h, 1.0, 1.0), 1, 1).first() }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.takeIf { it.value >= 3 }?.key ?: st.palette.paper.toArgb()
    }

    /** The book at hand as it lies, for the frames before a leaf of it lifts. */
    private fun drawStill(canvas: Canvas, st: CanvasState, lie: Lie, origin: Pt) {
        if (lie.shut) {
            drawShut(canvas, st, lie, moving = true)
            val page = lie.alone ?: return
            canvas.save()
            canvas.clipRect(beside(lie, page, lie.turn).apply { inset(BookArt.SOFT.toFloat(), BookArt.SOFT.toFloat()) })
            drawPagesAt(canvas, st, listOf(page.page), origin, borders = false)
            canvas.restore()
            drawJoint(canvas, lie)
            drawTrim(canvas, st, lie, 1.0)
            return
        }
        drawBoards(canvas, st, lie, moving = true)
        drawLeaves(canvas, st, lie, moving = true)
        drawPagesAt(canvas, st, listOfNotNull(lie.left?.page, lie.right?.page), origin)
        drawSinks(canvas, st, lie, moving = true)
        drawTrim(canvas, st, lie, 1.0)
    }

    /** Has the leaves painted that may turn next, on and back, once the book has lain still a while. */
    private val leavesAhead = Runnable {
        val st = state ?: return@Runnable
        if (touched || st.verticalScroll || st.zoomingInProgress || st.flipOffsetX != 0.0 || st.pageFlipAnimating || st.roomView != null) return@Runnable
        // Zoomed in no page turns under the finger, and its picture would be a large one.
        if (st.isPastResolutionCap()) return@Runnable
        hurried = true
        for (forward in booleanArrayOf(true, false)) {
            val t = st.rowTurnedTo(forward)?.let { turnTo(st, it, forward) } ?: continue
            when {
                !st.paired -> sheetFaces(screen, st, t)
                t.from.shut || t.to.shut -> coverFaces(screen, st, t)
                else -> leafFaces(screen, st, t)
            }
            // The leaves under those pages take their colours from them, too.
            if (!t.to.shut) for (side in SIDES) (if (side > 0) t.to.right else t.to.left)?.let { leavesOf(st, it, side, t.to.unit, moving = false) }
        }
        hurried = false
    }

    /** Stands for the screen where a picture is asked for ahead of the frame that shows it. */
    private val screen = object : Canvas() {
        override fun isHardwareAccelerated() = true
    }

    /**
     * The sheet [front]/[back] at [lr], [p] of the way over from its [side] of the spine, its shadows
     * kept to the pages, [over], and to the leaves and boards round them, [board], which lie lower.
     * [unit] is a book unit in px, and [paper] the sheet's own colour.
     */
    private fun drawCurl(
        canvas: Canvas, st: CanvasState, front: android.graphics.Bitmap, back: android.graphics.Bitmap,
        lr: RectF, side: Int, p: Double, over: RectF, board: RectF?, unit: Float, paper: Int, alpha: Float = 1f,
    ) {
        if (alpha <= 0f) return
        val grip = if (st.flipGripY.isNaN()) DEFAULT_GRIP else ((st.flipGripY - lr.top) / lr.height()).coerceIn(0.0, 1.0)
        curl.shape(lr.left, lr.top, lr.right, lr.bottom, side, p, grip, BookDepth.TILT, 0.6 * unit)
        // Its shadows go as it lands, into the spine's own shade, rather than stay to its last frame.
        val shadow = alpha * curl.lift
        val dark = if (st.palette.isDark) 1.5f else 1f
        val h = curl.height
        // The light comes from the left: a leaf going over to it throws its shade back on the page it
        // uncovers, one coming back throws it ahead, on the page it comes down on.
        val away = side > 0
        val area = RectF(over).apply { if (board != null) union(board) }

        // The page coming into sight lies in the bend's shade, deepest right under it.
        if (shadow > 0f && bendShadow.begin(area)) {
            val n = LeafCurl.RIM + 1
            for (k in 0 until n) {
                underBend[k * 2] = curl.rimGround[k * 2]
                underBend[k * 2 + 1] = curl.rimGround[k * 2 + 1]
                underBend[(2 * n - 1 - k) * 2] = curl.rimGround[k * 2] - side * h * 0.9f
                underBend[(2 * n - 1 - k) * 2 + 1] = curl.rimGround[k * 2 + 1]
            }
            bendShadow.add(underBend, 2 * n, side * h * (if (away) 0.30f else 0.07f), h * 0.04f, h * 0.22f + 0.8f * unit, if (away) 0.30f else 0.17f)
            bendShadow.add(underBend, 2 * n, side * h * (if (away) 0.10f else 0.02f), h * 0.03f, h * 0.07f + 0.5f * unit, if (away) 0.20f else 0.13f)
            lay(canvas, bendShadow, over, board, dark * shadow)
        }
        // Nothing of it shows between the two faces where they meet at the bend.
        strokeRim(canvas, paper, side * 0.7f * unit, 1.3f * unit, alpha)
        meshPaint.alpha = (alpha * 255).toInt()
        canvas.drawBitmapMesh(front, LeafCurl.COLS, LeafCurl.ROWS, curl.front, 0, curl.frontShade, 0, meshPaint)
        // The part gone over casts on what it hangs above.
        if (shadow > 0f && leafShadow.begin(area)) {
            leafShadow.add(curl.edgeGround, LeafCurl.EDGE_POINTS, h * (if (away) 0.03f else 0.27f), h * 0.05f, h * 0.17f + unit, if (away) 0.24f else 0.34f)
            leafShadow.add(curl.edgeGround, LeafCurl.EDGE_POINTS, h * (if (away) 0.01f else 0.09f), h * 0.02f, h * 0.05f + 0.5f * unit, 0.17f)
            lay(canvas, leafShadow, over, board, dark * shadow)
        }
        canvas.drawBitmapMesh(back, LeafCurl.COLS, LeafCurl.ROWS, curl.back, 0, curl.backShade, 0, meshPaint)
        strokeRim(canvas, paper, side * 0.25f * unit, 0.8f * unit, alpha * 0.38f)

        // The sheet's own edge, so white paper stands off white paper.
        leafEdge.rewind()
        for (k in 0 until LeafCurl.EDGE_POINTS) {
            val x = curl.edge[k * 2]
            val y = curl.edge[k * 2 + 1]
            if (k == 0) leafEdge.moveTo(x, y) else leafEdge.lineTo(x, y)
        }
        leafEdgePaint.strokeWidth = 0.8f * st.devicePxPerDp.toFloat()
        leafEdgePaint.color = if (st.palette.isDark) 0x33FFFFFF else 0x2E000000
        leafEdgePaint.alpha = (leafEdgePaint.alpha * shadow).toInt()
        canvas.drawPath(leafEdge, leafEdgePaint)
    }

    /** The bend's outermost line in the shade the [paper] has there, [back] from it. */
    private fun strokeRim(canvas: Canvas, paper: Int, back: Float, wide: Float, alpha: Float) {
        val light = 1f - 0.36f * curl.lift
        fun c(shift: Int, warm: Float) = ((paper shr shift and 0xFF) * light * warm).toInt().coerceIn(0, 255)
        rimPaint.color = android.graphics.Color.argb((alpha * 255).toInt(), c(16, 0.985f), c(8, 0.975f), c(0, 0.965f))
        rimPaint.strokeWidth = wide
        leafEdge.rewind()
        for (k in 0..LeafCurl.RIM) {
            val x = curl.rim[k * 2] - back
            val y = curl.rim[k * 2 + 1]
            if (k == 0) leafEdge.moveTo(x, y) else leafEdge.lineTo(x, y)
        }
        canvas.drawPath(leafEdge, rimPaint)
    }

    /** Lay [shadow] on the pages, within [over], and on [board] round them, a little further down. */
    private fun lay(canvas: Canvas, shadow: SoftShadow, over: RectF, board: RectF?, strength: Float) {
        canvas.save()
        canvas.clipRect(over)
        shadow.draw(canvas, strength)
        canvas.restore()
        if (board == null) return
        canvas.save()
        canvas.clipRect(board)
        canvas.clipOutRect(over)
        shadow.draw(canvas, strength * 0.85f, (board.bottom - over.bottom) * 0.5f)
        canvas.restore()
    }

    /**
     * One page as its caches hold it: paper, the background bands, what goes live under the ink, then
     * the ink bands. Bands missing where the page shows in [visible] (content space) are asked for.
     */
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
        if (page.items.none { it.isHighlighterInk() }) return
        val lastTape = page.items.indexOfLast { it is TapeItem && !it.peeled }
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
                    val hc = st.highlighterCacheFor(item, page, wait = !hurried) ?: continue
                    val faint = if (st.fade?.fades(item) == true) com.xnotes.core.audio.InkFade.ALPHA else 1.0
                    // Composited over the finished page, so tape laid over it has to be cut out by hand.
                    val covers = if (k < lastTape) coveringTapes(st, page.items, k, item.bounds()) else null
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
                val hc = st.highlighterCacheFor(item, page, wait = !hurried) ?: continue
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
    @SuppressLint("WrongConstant") // a source is what is asked for, as the call's own page says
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

private val BARE_SPOTS = listOf(0.03 to 0.02, 0.5 to 0.015, 0.97 to 0.02, 0.03 to 0.98, 0.5 to 0.985, 0.97 to 0.98, 0.5 to 0.5)

/** How many pictures of pages are kept: the two leaves that may turn next, the cover, and one to spare. */
private const val KEPT = 6

/** The longest a note's book is kept back for its cover to be painted (ms). */
private const val COVER_WAIT_MS = 600L

/** How long the book lies still before the leaves that may turn next are painted: longer than between two words. */
private const val LEAVES_AHEAD_MS = 600L

/** Efnotes: where down its free edge a leaf is taken when no finger holds it. */
private const val DEFAULT_GRIP = 0.85

/** Left and right of a book's spine. */
private val SIDES = intArrayOf(-1, 1)
