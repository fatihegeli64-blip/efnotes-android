package com.xnotes.core.model

import com.xnotes.core.geometry.Flip
import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Efnotes: what a photo on a page can stand in. [worded] ones have a place for a few words. */
enum class PhotoFrame(val id: String, val worded: Boolean = false) {
    WHITE("white"),
    POLAROID("polaroid", worded = true),
    STAMP("stamp", worded = true),
    ROUND("round"),
    CORNERS("corners"),
    FILM("film"),
    OLD("old");

    companion object {
        fun of(id: String?): PhotoFrame? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Efnotes: where a photo [photoW] by [photoH] lies in its frame, in the photo's own measure. The picture made of them
 * is [w] by [h], the frame's [plate] in it with room for its shadow, the photo in its [window]. Only the middle of the
 * photo shows where the frame is of another shape, [across] of its width and [down] of its height. [unit] is what the
 * frame's own parts are measured by, so they come out alike for a wide photo and a high one.
 */
class FrameLayout(val frame: PhotoFrame, val photoW: Double, val photoH: Double) {
    val unit: Double
    val window: Rect
    val plate: Rect
    val w: Double
    val h: Double
    val across: Double get() = window.w / photoW
    val down: Double get() = window.h / photoH

    /** A stamp's holes along its top and its side. */
    val holesAcross: Int
    val holesDown: Int

    init {
        var pw = photoW
        var ph = photoH
        when (frame) {
            // No photo of a phone's loses anything in it.
            PhotoFrame.POLAROID -> if (pw > ph * WIDEST) pw = ph * WIDEST else if (ph > pw * WIDEST) ph = pw * WIDEST
            PhotoFrame.ROUND -> min(pw, ph).let { pw = it; ph = it }
            else -> {}
        }
        var u = (pw + ph) / 2.0
        var l = 0.0
        var t = 0.0
        var r = 0.0
        var b = 0.0
        var nx = 0
        var ny = 0
        fun all(d: Double) { l = d; t = d; r = d; b = d }
        when (frame) {
            PhotoFrame.WHITE -> all(u * 0.067)
            PhotoFrame.POLAROID -> { all(u * 0.068); b = u * 0.27 }
            PhotoFrame.STAMP -> {
                // A whole number of holes each way: the photo gives up a little of its longer side for it.
                val edge = 2 * STAMP_EDGE
                val d = min(pw, ph) / (((min(pw, ph) / u) * 11.1 + edge).roundToInt().coerceAtLeast(6) - edge)
                nx = (pw / d + edge + 1e-6).toInt()
                ny = (ph / d + edge + 1e-6).toInt()
                pw = (nx - edge) * d
                ph = (ny - edge) * d
                u = d
                all(STAMP_EDGE * d)
            }
            PhotoFrame.ROUND -> all(u * 0.036)
            PhotoFrame.CORNERS -> all(u * 0.05)
            PhotoFrame.FILM -> {
                all(u * 0.037)
                if (ph > pw) { l = u * 0.169; r = l } else { t = u * 0.169; b = t }
            }
            PhotoFrame.OLD -> all(u * 0.06)
        }
        unit = u
        holesAcross = nx
        holesDown = ny
        val air = (pw + ph) / 2.0 * SHADE
        plate = Rect(air, air, l + pw + r, t + ph + b)
        window = Rect(air + l, air + t, pw, ph)
        w = plate.w + air * 2
        h = plate.h + air * 2.4
    }

    /** The box on the page of the framed photo whose own box was [photo], turned by [angle], so the photo stays where it was. */
    fun around(photo: Rect, angle: Double): Rect {
        val k = photo.w / photoW
        val c = photo.center + turned(k, Flip.NONE, angle)
        return Rect(c.x - w * k / 2.0, c.y - h * k / 2.0, w * k, h * k)
    }

    /** The photo's own box again, from that of the framed one. */
    fun within(framed: Rect, angle: Double, flip: Flip): Rect {
        val k = framed.w / w
        val c = framed.center - turned(k, flip, angle)
        return Rect(c.x - photoW * k / 2.0, c.y - photoH * k / 2.0, photoW * k, photoH * k)
    }

    /** From the window's middle to the whole picture's, [k] page px to one of the photo's. */
    private fun turned(k: Double, flip: Flip, angle: Double): Pt {
        val d = flip.direction(Pt(w / 2.0 - window.centerX, h / 2.0 - window.centerY))
        return Pt((d.x * cos(angle) - d.y * sin(angle)) * k, (d.x * sin(angle) + d.y * cos(angle)) * k)
    }

    companion object {
        /** From a stamp's edge to its photo, in holes. */
        private const val STAMP_EDGE = 0.95
        private const val WIDEST = 4.0 / 3.0

        /** The room round a frame for its shadow. */
        private const val SHADE = 0.055

        /** [box], turned by [angle], no larger than lets it stand on [paper], and moved onto it where it stuck out. */
        fun kept(box: Rect, angle: Double, paper: Rect): Rect {
            val c = abs(cos(angle))
            val s = abs(sin(angle))
            val k = min(1.0, min(paper.w / (box.w * c + box.h * s), paper.h / (box.w * s + box.h * c)))
            val w = box.w * k
            val h = box.h * k
            val halfW = (w * c + h * s) / 2.0
            val halfH = (w * s + h * c) / 2.0
            val x = box.centerX.coerceIn(paper.left + halfW, max(paper.left + halfW, paper.right - halfW))
            val y = box.centerY.coerceIn(paper.top + halfH, max(paper.top + halfH, paper.bottom - halfH))
            return Rect(x - w / 2.0, y - h / 2.0, w, h)
        }
    }
}

/**
 * Efnotes: how a framed photo was made, which lies in its file beside the photo as it was: its [frame] and [words], and
 * the way the photo stood before, [turn] and [flip] and the [part] of it that showed, to be had back without the frame.
 */
data class FrameRecipe(val frame: PhotoFrame, val words: String, val turn: Int, val flip: Flip, val part: Rect?) {
    fun write(): String = listOf(
        frame.id, turn.toString(), "${if (flip.x) 1 else 0}${if (flip.y) 1 else 0}",
        part?.let { "${it.left} ${it.top} ${it.w} ${it.h}" }.orEmpty(), words.replace('\n', ' '),
    ).joinToString("\n")

    companion object {
        fun read(text: String): FrameRecipe? {
            val lines = text.split('\n')
            if (lines.size < 5) return null
            val part = lines[3].split(' ').mapNotNull { it.toDoubleOrNull()?.takeIf(Double::isFinite) }.takeIf { it.size == 4 && it[2] > 0 && it[3] > 0 }
            return FrameRecipe(
                PhotoFrame.of(lines[0]) ?: return null, lines[4], lines[1].toIntOrNull() ?: 0,
                Flip.of(lines[2].getOrNull(0) == '1', lines[2].getOrNull(1) == '1'), part?.let { Rect(it[0], it[1], it[2], it[3]) },
            )
        }
    }
}

/** All that a frame changes of an [ImageItem]. */
class PictureLook(val image: ImageData, val rect: Rect, val orientation: Int, val flip: Flip, val part: Rect?) {
    fun putOn(item: ImageItem) {
        item.image = image
        item.rect = rect
        item.orientation = orientation
        item.flip = flip
        item.part = part
    }

    companion object {
        fun of(item: ImageItem) = PictureLook(item.image, item.rect, item.orientation, item.flip, item.part)
    }
}
