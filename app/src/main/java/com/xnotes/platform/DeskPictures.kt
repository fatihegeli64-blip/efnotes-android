package com.xnotes.platform

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.xnotes.R
import com.xnotes.settings.Desk
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** The picture of this desk, or null for one that is painted. */
val Desk.picture: Int?
    get() = when (this) {
        Desk.PLAIN, Desk.NIGHT -> null
        Desk.DAYLIGHT -> R.drawable.desk_daylight
        Desk.LINEN -> R.drawable.desk_linen
        Desk.FELT -> R.drawable.desk_felt
        Desk.OAK -> R.drawable.desk_oak
        Desk.WALNUT -> R.drawable.desk_walnut
        Desk.LEATHER -> R.drawable.desk_leather
    }

/** A corner of [picture], as small as a settings tile shows it. */
val Desk.smallPicture: Int?
    get() = when (this) {
        Desk.PLAIN, Desk.NIGHT -> null
        Desk.DAYLIGHT -> R.drawable.desk_daylight_small
        Desk.LINEN -> R.drawable.desk_linen_small
        Desk.FELT -> R.drawable.desk_felt_small
        Desk.OAK -> R.drawable.desk_oak_small
        Desk.WALNUT -> R.drawable.desk_walnut_small
        Desk.LEATHER -> R.drawable.desk_leather_small
    }

/**
 * Efnotes: the pictures the desks are. Each is read once, away from the main thread, straight into the
 * graphics card's memory, so that drawing one is laying one picture down and the first time is no slower
 * than the next. Only the last [KEPT] full desks are held. Everything but the reading is on the main thread.
 */
object DeskPictures {
    /** The desk in use and the one before it, for a change of mind in the settings. */
    private const val KEPT = 2

    /** Wider than this, a picture is a whole desk and not a tile's. */
    private const val WHOLE = 1000

    private val main = Handler(Looper.getMainLooper())
    private val reader = Executors.newSingleThreadExecutor { work ->
        Thread({
            // Behind the screen's own work, yet not so far that the desk comes after the book.
            Process.setThreadPriority(Process.THREAD_PRIORITY_LESS_FAVORABLE)
            work.run()
        }, "desks").apply { isDaemon = true }
    }
    private val held = LinkedHashMap<Int, Bitmap>()
    private val awaited = HashMap<Int, MutableList<(Bitmap?) -> Unit>>()

    /** Picture [id] if it is at hand. */
    fun ready(id: Int): Bitmap? = held[id]

    /** Hands picture [id] to [onReady], at once if it is at hand; null where it cannot be read. */
    fun fetch(context: Context, id: Int, onReady: (Bitmap?) -> Unit) {
        held.remove(id)?.let {
            held[id] = it // the latest asked for is the last to go
            onReady(it)
            return
        }
        val first = id !in awaited
        awaited.getOrPut(id) { ArrayList() } += onReady
        if (!first) return
        val resources = context.applicationContext.resources
        reader.execute {
            // Where the card has no room for it, the picture is kept as any other; failing that too, the desk's plain colour stays.
            val picture = read(resources, id, Bitmap.Config.HARDWARE) ?: read(resources, id, Bitmap.Config.ARGB_8888)
            main.post {
                if (picture != null) hold(id, picture)
                awaited.remove(id)?.forEach { it(picture) }
            }
        }
    }

    /** Picture [id], waited for. */
    suspend fun await(context: Context, id: Int): Bitmap? = suspendCancellableCoroutine { waiting ->
        fetch(context, id) { if (waiting.isActive) waiting.resume(it) }
    }

    private fun read(resources: Resources, id: Int, config: Bitmap.Config): Bitmap? = try {
        BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = config
        })
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: RuntimeException) {
        null
    }

    private fun hold(id: Int, picture: Bitmap) {
        held[id] = picture
        // A dropped one may still be on screen for a frame, so it is left to the collector.
        val whole = held.filterValues { it.width > WHOLE }.keys.toList()
        whole.dropLast(KEPT).forEach { held.remove(it) }
    }
}
