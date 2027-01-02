package com.xnotes.platform

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.annotation.DrawableRes
import com.xnotes.R
import com.xnotes.settings.Desk
import com.xnotes.settings.DeskDecor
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
        Desk.SAND -> R.drawable.desk_sand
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
        Desk.SAND -> R.drawable.desk_sand_small
    }

/**
 * One lot of what lies on a desk: its [picture], [wide] by [high] dp where the view is [DECOR_VIEW] dp across at its
 * narrowest, [aside] and [off] dp away from the corner it keeps to: the top right, or at the [foot] the bottom left.
 */
class DecorPiece(@DrawableRes val picture: Int, val wide: Float, val high: Float, val aside: Float, val off: Float, val foot: Boolean)

/** The narrow side, in dp, of the view the pieces were drawn for. */
const val DECOR_VIEW = 711f

/** What these ornaments are made of. */
val DeskDecor.pieces: List<DecorPiece>
    get() = when (this) {
        DeskDecor.NONE -> emptyList()
        DeskDecor.LEAVES -> LEAVES
        DeskDecor.COFFEE -> COFFEE
        DeskDecor.LAVENDER -> LAVENDER
        DeskDecor.AUTUMN -> AUTUMN
        DeskDecor.SEA -> SEA
        DeskDecor.WINTER -> WINTER
    }

private val LEAVES = listOf(DecorPiece(R.drawable.decor_leaves_top, 481f, 336f, 0f, 3f, false), DecorPiece(R.drawable.decor_leaves_foot, 335f, 378f, 0f, 0f, true))
private val COFFEE = listOf(DecorPiece(R.drawable.decor_coffee_top, 270f, 271f, 3f, 90f, false), DecorPiece(R.drawable.decor_coffee_foot, 177f, 139f, 99f, 16f, true))
private val LAVENDER = listOf(DecorPiece(R.drawable.decor_lavender_top, 290f, 249f, 4f, 125f, false), DecorPiece(R.drawable.decor_lavender_foot, 312f, 183f, 30f, 0f, true))
private val AUTUMN = listOf(DecorPiece(R.drawable.decor_autumn_top, 365f, 237f, 0f, 116f, false), DecorPiece(R.drawable.decor_autumn_foot, 382f, 165f, 50f, 18f, true))
private val SEA = listOf(DecorPiece(R.drawable.decor_sea_top, 305f, 216f, 2f, 132f, false), DecorPiece(R.drawable.decor_sea_foot, 275f, 140f, 86f, 25f, true))
private val WINTER = listOf(DecorPiece(R.drawable.decor_winter_top, 294f, 227f, 0f, 86f, false), DecorPiece(R.drawable.decor_winter_foot, 331f, 217f, 0f, 0f, true))

/** All of these ornaments in one small picture, as the settings show them. */
val DeskDecor.smallPicture: Int?
    @DrawableRes get() = when (this) {
        DeskDecor.NONE -> null
        DeskDecor.LEAVES -> R.drawable.decor_leaves_small
        DeskDecor.COFFEE -> R.drawable.decor_coffee_small
        DeskDecor.LAVENDER -> R.drawable.decor_lavender_small
        DeskDecor.AUTUMN -> R.drawable.decor_autumn_small
        DeskDecor.SEA -> R.drawable.decor_sea_small
        DeskDecor.WINTER -> R.drawable.decor_winter_small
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

    /** The ornaments at full size: a lot at the top and one at the foot for each. */
    private val ORNAMENTS = DeskDecor.entries.flatMap { it.pieces }.mapTo(HashSet()) { it.picture }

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
        held.keys.filter { it in ORNAMENTS }.dropLast(2 * KEPT).forEach { held.remove(it) }
    }
}
