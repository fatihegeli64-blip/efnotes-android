package android.os

/** The stubs in android.jar throw; in the JVM tests nothing posted ever runs, but what is due later can be kept in [later] for a test to run. */
class Handler(looper: Looper) {
    fun post(r: Runnable): Boolean = true
    fun postDelayed(r: Runnable, delayMillis: Long): Boolean = true.also { later?.add(r) }
    fun removeCallbacks(r: Runnable) { later?.remove(r) }

    companion object {
        var later: ArrayList<Runnable>? = null
    }
}

class Looper private constructor() {
    /** Compose asks whose state it holds. */
    val thread: Thread = Thread.currentThread()

    companion object {
        private val main = Looper()

        @JvmStatic fun getMainLooper(): Looper = main
    }
}
