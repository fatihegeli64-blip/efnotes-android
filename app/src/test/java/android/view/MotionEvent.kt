package android.view

/** The stub in android.jar throws, so the JVM tests bring their own touches; see [com.xnotes.canvas.Touches]. */
class MotionEvent(
    val actionMasked: Int,
    val actionIndex: Int,
    private val fingers: List<Finger>,
    val downTime: Long,
    val eventTime: Long,
    val flags: Int = 0,
    /** Where the fingers were since the last event, oldest first: what Android batches up while a frame is busy. */
    private val past: List<List<Finger>> = emptyList(),
) {
    class Finger(val id: Int, val x: Double, val y: Double, val toolType: Int)

    val action: Int get() = actionMasked or (actionIndex shl 8)
    val pointerCount: Int get() = fingers.size
    val buttonState: Int get() = 0
    val historySize: Int get() = past.size
    fun getHistoricalX(i: Int, h: Int): Float = past[h][i].x.toFloat()
    fun getHistoricalY(i: Int, h: Int): Float = past[h][i].y.toFloat()
    fun getHistoricalPressure(i: Int, h: Int): Float = 1f
    fun getHistoricalEventTime(h: Int): Long = eventTime - 8L * (past.size - h)
    val x: Float get() = getX(0)
    val y: Float get() = getY(0)
    fun getX(i: Int): Float = fingers[i].x.toFloat()
    fun getY(i: Int): Float = fingers[i].y.toFloat()
    fun getPointerId(i: Int): Int = fingers[i].id
    fun findPointerIndex(id: Int): Int = fingers.indexOfFirst { it.id == id }
    fun getToolType(i: Int): Int = fingers[i].toolType
    fun getPressure(i: Int): Float = 1f

    companion object {
        const val ACTION_DOWN = 0
        const val ACTION_UP = 1
        const val ACTION_MOVE = 2
        const val ACTION_CANCEL = 3
        const val ACTION_POINTER_DOWN = 5
        const val ACTION_POINTER_UP = 6
        const val FLAG_CANCELED = 0x20
        const val TOOL_TYPE_FINGER = 1
        const val TOOL_TYPE_STYLUS = 2
        const val BUTTON_PRIMARY = 1
        const val BUTTON_SECONDARY = 2
        const val BUTTON_TERTIARY = 4
        const val BUTTON_STYLUS_PRIMARY = 32
        const val BUTTON_STYLUS_SECONDARY = 64
    }
}
