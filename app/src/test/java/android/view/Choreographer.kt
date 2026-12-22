package android.view

/** The stub in android.jar throws; in the JVM tests no frame ever comes. */
class Choreographer {
    fun interface FrameCallback {
        fun doFrame(frameTimeNanos: Long)
    }

    fun postFrameCallback(callback: FrameCallback) = Unit
    fun removeFrameCallback(callback: FrameCallback) = Unit

    companion object {
        private val one = Choreographer()

        @JvmStatic fun getInstance(): Choreographer = one
    }
}
