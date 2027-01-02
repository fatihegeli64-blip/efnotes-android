package com.xnotes.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.text.TextPaint
import com.xnotes.core.geometry.Flip
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.FrameLayout
import com.xnotes.core.model.FrameRecipe
import com.xnotes.core.model.ImageData
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.PhotoFrame
import com.xnotes.core.model.PictureLook
import com.xnotes.core.pal.FontFace
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.max
import kotlin.math.min

/**
 * Efnotes: puts a photo in a [PhotoFrame]. What comes out is one picture, frame and shadow in it, which a page holds,
 * draws and saves as it does any other; the photo itself goes along behind it in the same file, where readers of
 * pictures do not look, so the frame can be changed or taken off again in any note it came to. Not for the main thread.
 */
object FrameMaker {

    /** A photo without a frame: its picture and the way that shows in the box it has. */
    class Photo(val image: ImageData, val turn: Int = 0, val flip: Flip = Flip.NONE, val part: Rect? = null) {
        /** As it stands, in its own px. */
        val w: Double get() = (if (turn % 180 != 0) image.height * (part?.h ?: 1.0) else image.width * (part?.w ?: 1.0)).coerceAtLeast(1.0)
        val h: Double get() = (if (turn % 180 != 0) image.width * (part?.w ?: 1.0) else image.height * (part?.h ?: 1.0)).coerceAtLeast(1.0)
    }

    /** What the frames of a picture on a page are chosen from: its [photo], and the [recipe] of the frame it has, null without one. */
    class Job(val item: ImageItem, val photo: Photo, val recipe: FrameRecipe?) {
        /** The picture as it was when its frames were opened. */
        val before: ImageData = item.image
    }

    private const val MARK = "EFFRAME1"
    private const val TAIL = 4 + 8 + MARK.length

    /** The longest side of a framed photo's picture at most, and what a small photo is drawn at so its frame stays sharp. */
    private const val MOST = 1900.0
    private const val LEAST = 800.0

    // --- the file ---

    private class Tail(val recipe: FrameRecipe, val from: Long, val length: Long)

    private fun tail(file: File): Tail? = runCatching {
        RandomAccessFile(file, "r").use { f ->
            val end = f.length() - TAIL
            if (end <= 0) return null
            f.seek(end)
            val words = f.readInt()
            val photo = f.readLong()
            val mark = ByteArray(MARK.length).also(f::readFully)
            if (String(mark, Charsets.US_ASCII) != MARK || words !in 1..4096 || photo <= 0 || photo + words >= end) return null
            val recipe = ByteArray(words)
            f.seek(end - words)
            f.readFully(recipe)
            FrameRecipe.read(String(recipe, Charsets.UTF_8))?.let { Tail(it, end - words - photo, photo) }
        }
    }.getOrNull()

    /** [item] without its frame, if it has one, the photo put in [dir]. Null when it cannot be read. IO. */
    fun open(item: ImageItem, dir: File): Job? = runCatching {
        // One cut since by the eraser or the room tool is a picture like any other.
        val t = if (item.part == null && item.orientation % 360 == 0) tail(item.image.file) else null
        if (t == null) return Job(item, Photo(item.image, ((item.orientation % 360) + 360) % 360, item.flip, item.part), null)
        val out = File.createTempFile("img", null, dir)
        item.image.file.inputStream().use { from ->
            var skip = t.from
            while (skip > 0) skip -= from.skip(skip).also { check(it > 0) }
            out.outputStream().use { to ->
                val some = ByteArray(64 * 1024)
                var left = t.length
                while (left > 0) {
                    val n = from.read(some, 0, min(left, some.size.toLong()).toInt())
                    check(n > 0)
                    to.write(some, 0, n)
                    left -= n
                }
            }
        }
        val size = ImageDecoder.probeFile(out.path) ?: return null.also { out.delete() }
        Job(item, Photo(ImageData(out, size.width, size.height), t.recipe.turn, t.recipe.flip.toggled(item.flip), t.recipe.part), t.recipe)
    }.getOrNull()

    /** [job]'s picture in [frame], or out of any with null, the photo staying the size and in the place it has; on [paper] where there is one. IO. */
    fun frame(job: Job, frame: PhotoFrame?, words: String, dir: File, paper: Rect?): PictureLook? = runCatching {
        val item = job.item
        val photo = job.photo
        val box = job.recipe?.let { FrameLayout(it.frame, photo.w, photo.h).within(item.rect, item.angle, item.flip) } ?: item.rect
        if (frame == null) return PictureLook(photo.image, box, photo.turn, photo.flip, photo.part)
        val layout = FrameLayout(frame, photo.w, photo.h)
        val recipe = FrameRecipe(frame, if (frame.worded) words.trim() else "", photo.turn, photo.flip, photo.part)
        val picture = picture(photo, frame, recipe.words, max(LEAST, min(MOST, max(layout.w, layout.h))).toInt())
        val out = File.createTempFile("img", null, dir)
        try {
            out.outputStream().buffered().use { to ->
                val kind = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                check(picture.compress(kind, 92, to))
                photo.image.file.inputStream().use { it.copyTo(to) }
                val text = recipe.write().toByteArray(Charsets.UTF_8)
                DataOutputStream(to).run {
                    write(text)
                    writeInt(text.size)
                    writeLong(photo.image.file.length())
                    write(MARK.toByteArray(Charsets.US_ASCII))
                    flush()
                }
            }
            val data = ImageData(out, picture.width, picture.height)
            val around = layout.around(box, item.angle)
            PictureLook(data, if (paper == null) around else FrameLayout.kept(around, item.angle, paper), 0, Flip.NONE, null)
        } catch (e: Exception) {
            out.delete()
            throw e
        } finally {
            picture.recycle()
        }
    }.getOrNull()

    // --- the drawing ---

    private fun Rect.at(k: Float) = RectF((left * k).toFloat(), (top * k).toFloat(), (right * k).toFloat(), (bottom * k).toFloat())

    private val faded = ColorMatrixColorFilter(
        ColorMatrix().apply {
            // Three quarters of the way to sepia, a little flatter and lighter.
            fun mix(own: Float, other: Float) = own * 0.25f + other * 0.75f
            val k = 0.92f * 1.04f
            val up = 255f * (1f - 0.92f) / 2f * 1.04f
            set(
                floatArrayOf(
                    mix(1f, 0.393f) * k, mix(0f, 0.769f) * k, mix(0f, 0.189f) * k, 0f, up,
                    mix(0f, 0.349f) * k, mix(1f, 0.686f) * k, mix(0f, 0.168f) * k, 0f, up,
                    mix(0f, 0.272f) * k, mix(0f, 0.534f) * k, mix(1f, 0.131f) * k, 0f, up,
                    0f, 0f, 0f, 1f, 0f,
                ),
            )
        },
    )

    /** [photo] alone, as it stands, its longer side [long] px at most. */
    fun bare(photo: Photo, long: Int): Bitmap {
        val k = min(1.0, long / max(photo.w, photo.h))
        val out = Bitmap.createBitmap((photo.w * k).toInt().coerceAtLeast(1), (photo.h * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        AndroidRenderer(Canvas(out)).drawImage(photo.image, Rect(0.0, 0.0, out.width.toDouble(), out.height.toDouble()), photo.turn, 0.0, photo.flip, photo.part)
        return out
    }

    /** [photo] in [frame] with [words] on it, its longer side [long] px. */
    fun picture(photo: Photo, frame: PhotoFrame, words: String, long: Int): Bitmap {
        val at = FrameLayout(frame, photo.w, photo.h)
        val k = (long / max(at.w, at.h)).toFloat()
        val out = Bitmap.createBitmap((at.w * k).toInt().coerceAtLeast(1), (at.h * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val u = (at.unit * k).toFloat()
        val plate = at.plate.at(k)
        val window = at.window.at(k)
        // A stamp is measured by its holes, every other frame by the photo.
        val s = if (frame == PhotoFrame.STAMP) (window.width() + window.height()) / 2f else u
        val ground = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when (frame) {
                PhotoFrame.WHITE, PhotoFrame.ROUND -> 0xFFFFFFFF.toInt()
                PhotoFrame.POLAROID -> 0xFFFDFCF8.toInt()
                PhotoFrame.STAMP -> 0xFFFDFBF4.toInt()
                PhotoFrame.CORNERS -> 0xFFFFFDF8.toInt()
                PhotoFrame.FILM -> 0xFF1D1B1C.toInt()
                PhotoFrame.OLD -> 0xFFF1E4C8.toInt()
            }
            setShadowLayer(s * 0.034f, 0f, s * 0.018f, 0x52281914)
        }
        val shape = Path()
        when (frame) {
            PhotoFrame.ROUND -> shape.addOval(plate, Path.Direction.CW)
            PhotoFrame.STAMP -> {
                shape.addRect(plate, Path.Direction.CW)
                shape.op(holes(plate, at.holesAcross, at.holesDown, u * 0.29f), Path.Op.DIFFERENCE)
            }
            PhotoFrame.CORNERS -> RectF(window).let { it.inset(-s * 0.02f, -s * 0.02f); shape.addRect(it, Path.Direction.CW) }
            else -> (s * 0.012f).let { shape.addRoundRect(plate, it, it, Path.Direction.CW) }
        }
        c.drawPath(shape, ground)

        // The photo.
        val round = Path()
        when (frame) {
            PhotoFrame.ROUND -> round.addOval(window, Path.Direction.CW)
            PhotoFrame.FILM -> round.addRoundRect(window, s * 0.022f, s * 0.022f, Path.Direction.CW)
            else -> round.addRect(window, Path.Direction.CW)
        }
        val kept = c.save()
        c.clipPath(round)
        if (frame == PhotoFrame.FILM) c.drawColor(0xFFFFFFFF.toInt())
        val w = photo.w * k
        val h = photo.h * k
        if (frame == PhotoFrame.OLD) c.saveLayer(window, Paint().apply { colorFilter = faded })
        AndroidRenderer(c).drawImage(photo.image, Rect(at.window.centerX * k - w / 2.0, at.window.centerY * k - h / 2.0, w, h), photo.turn, 0.0, photo.flip, photo.part)
        c.restoreToCount(kept)

        // What lies over it.
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (frame) {
            PhotoFrame.POLAROID -> {
                // The photo lies a hair deeper than the card.
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = s * 0.012f
                paint.color = 0x2E000000
                c.drawRect(window.left + s * 0.006f, window.top + s * 0.006f, window.right - s * 0.006f, window.bottom - s * 0.006f, paint)
                say(c, words, window.centerX(), (window.bottom + plate.bottom) / 2f - s * 0.008f, "Caveat", s * 0.2f, 0xFF4A4450.toInt(), window.width() * 0.96f)
            }
            PhotoFrame.STAMP -> say(
                c, words, window.right - u * 0.5f, window.top + u * 1.0f, "Roboto", u * 1.15f, 0xFFFFFFFF.toInt(), window.width() - u, bold = true, right = true, shade = u * 0.16f,
            )
            PhotoFrame.CORNERS -> corners(c, plate, s * 0.19f, paint)
            PhotoFrame.FILM -> perforations(c, plate, window, s, paint)
            else -> {}
        }
        return out
    }

    /** The holes round a stamp, half of each in its edge. */
    private fun holes(plate: RectF, across: Int, down: Int, r: Float) = Path().apply {
        val dx = plate.width() / across
        val dy = plate.height() / down
        for (i in 0..across) for (y in floatArrayOf(plate.top, plate.bottom)) addCircle(plate.left + i * dx, y, r, Path.Direction.CW)
        for (i in 1 until down) for (x in floatArrayOf(plate.left, plate.right)) addCircle(x, plate.top + i * dy, r, Path.Direction.CW)
    }

    /** An album's four paper corners, [k] long, over those of [box]. */
    private fun corners(c: Canvas, box: RectF, k: Float, paint: Paint) {
        val flap = Path().apply { moveTo(0f, 0f); lineTo(k, 0f); lineTo(0f, k); close() }
        val seam = Path().apply { moveTo(k * 0.125f, k * 0.125f); lineTo(k * 0.75f, k * 0.125f); lineTo(k * 0.125f, k * 0.75f); close() }
        for ((x, y, turn) in listOf(Triple(box.left, box.top, 0f), Triple(box.right, box.top, 90f), Triple(box.right, box.bottom, 180f), Triple(box.left, box.bottom, 270f))) {
            c.save()
            c.translate(x, y)
            c.rotate(turn)
            paint.style = Paint.Style.FILL
            paint.color = 0xFF3B3330.toInt()
            c.drawPath(flap, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = k * 0.038f
            paint.color = 0xFF8D7F78.toInt()
            c.drawPath(seam, paint)
            c.restore()
        }
    }

    /** The holes along a strip of film: over and under a wide photo, at both sides of a high one. */
    private fun perforations(c: Canvas, plate: RectF, window: RectF, s: Float, paint: Paint) {
        val wide = window.top - plate.top > window.left - plate.left
        val along = if (wide) plate.width() else plate.height()
        val n = (along / (s * 0.143f)).toInt().coerceAtLeast(4)
        val half = s * 0.034f
        val r = s * 0.015f
        paint.color = 0xFFF6F4F8.toInt()
        for (i in 0 until n) {
            val at = (i + 0.5f) * along / n
            if (wide) for (y in floatArrayOf((plate.top + window.top) / 2f, (window.bottom + plate.bottom) / 2f)) {
                c.drawRoundRect(plate.left + at - half, y - half, plate.left + at + half, y + half, r, r, paint)
            } else for (x in floatArrayOf((plate.left + window.left) / 2f, (window.right + plate.right) / 2f)) {
                c.drawRoundRect(x - half, plate.top + at - half, x + half, plate.top + at + half, r, r, paint)
            }
        }
    }

    /** [text] with its middle at [y], about [x] or ending there ([right]), smaller where it would be wider than [room]. */
    private fun say(
        c: Canvas, text: String, x: Float, y: Float, font: String, size: Float, ink: Int, room: Float, bold: Boolean = false, right: Boolean = false, shade: Float = 0f,
    ) {
        if (text.isBlank()) return
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            val face = FontCatalog.resolve(FontFace(font), bold = bold, italic = false)
            typeface = face.typeface
            isFakeBoldText = face.fakeBold
            textSize = size
            color = ink
            textAlign = if (right) Paint.Align.RIGHT else Paint.Align.CENTER
            if (shade > 0f) setShadowLayer(shade, 0f, shade * 0.4f, 0x80000000.toInt())
        }
        val wide = p.measureText(text)
        if (wide > room) p.textSize = size * room / wide
        val m = p.fontMetrics
        c.drawText(text, x, y - (m.ascent + m.descent) / 2f, p)
    }
}
