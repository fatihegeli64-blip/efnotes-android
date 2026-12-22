package android.os

/** The stubs in android.jar throw; in the JVM tests nothing posted ever runs. */
class Handler(looper: Looper) {
    fun post(r: Runnable): Boolean = true
    fun postDelayed(r: Runnable, delayMillis: Long): Boolean = true
    fun removeCallbacks(r: Runnable) = Unit
}

class Looper private constructor() {
    companion object {
        private val main = Looper()

        @JvmStatic fun getMainLooper(): Looper = main
    }
}
