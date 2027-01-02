package com.xnotes.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import com.xnotes.core.model.CoverArt
import com.xnotes.core.model.PhotoLayout
import com.xnotes.format.TemplatePackage
import java.io.File
import kotlin.math.roundToInt
import org.json.JSONObject

/**
 * Efnotes: turns a [CoverArt] into the cover a note wears, and back. The cover is a template package like any photo made
 * into one: a single picture over the whole page, so it turns, zooms and exports as those do and opens in versions that
 * know nothing of this. What it was made of lies in the package beside that picture, for changing it later.
 */
object CoverMaker {
    /** The line of `template.json` that holds [CoverArt.write]; readers that do not know it pass over it. */
    private const val RECIPE = "efnotesCover"
    private const val PICTURE = "images/cover.jpg"
    private const val PHOTO = "art/photo"
    private const val STICKER = "art/sticker"

    /** How wide the cover's picture is, and the longest side a photo and a sticker are kept at beside it. */
    private const val WIDTH = 1400
    private const val PHOTO_SIDE = 1400
    private const val STICKER_SIDE = 480

    /** A photo no larger than this goes with the cover as it is. */
    private const val LIGHT = 400_000L

    /** How large photos that share a cover are kept. */
    private const val SHARED_SIDE = 900

    private val EXAMPLES = listOf("almond-blossom", "floe", "bubble-net", "kanagawa")

    internal fun folder(context: Context) = File(context.cacheDir, "covers").apply { mkdirs() }

    /** The photos a cover shows until there are any of one's own: the app's pictures. IO. */
    fun examples(): List<File> = EXAMPLES.mapNotNull { TemplateLibrary.bundledPicture("xtemplate.examples.cover-$it", "images/$it.webp") }

    /** The photo at [uri], upright and no larger than a cover needs, in the cache; null when it cannot be read. IO. */
    fun photo(context: Context, uri: Uri): File? {
        val given = File.createTempFile("given", null, folder(context))
        return try {
            context.contentResolver.openInputStream(uri)!!.use { input -> given.outputStream().use { input.copyTo(it) } }
            shrink(given, File.createTempFile("photo", ".jpg", folder(context)))
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } finally {
            given.delete()
        }
    }

    internal fun shrink(from: File, to: File, side: Int = PHOTO_SIDE): File? {
        var photo = ImageDecoder.decodeSampledFile(from.path, side, side) ?: return null
        val turn = ImageDecoder.exifTurn(from.path)
        if (turn != 0) photo = Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
        if (photo.hasAlpha()) photo = Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888).also { flat ->
            android.graphics.Canvas(flat).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(photo, 0f, 0f, null) }
        }
        return to.takeIf { file -> file.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 87, it) } }
    }

    /**
     * Makes the cover [art] is of for a page of [pageMm] and has it at hand in [TemplateLibrary]: the key a note wears it
     * by. IO, and a fraction of a second's work.
     */
    fun make(context: Context, art: CoverArt, pageMm: Pair<Double, Double>): String {
        val dir = folder(context)
        val temps = ArrayList<File>()
        fun temp(name: String) = File.createTempFile(name, null, dir).also { temps += it }
        try {
            val picture = temp("cover")
            val whole = CoverPainter.picture(art, WIDTH, (WIDTH * pageMm.second / pageMm.first).roundToInt())
            check(picture.outputStream().use { whole.compress(Bitmap.CompressFormat.JPEG, 90, it) })
            whole.recycle()
            val parts = mutableListOf(PICTURE to picture)
            // Only what the cover shows goes with it.
            val layout = art.layout
            if (layout != null) art.photos.take(layout.photos).let { shown ->
                val (side, light) = if (shown.size > 1) SHARED_SIDE to LIGHT / 2 else PHOTO_SIDE to LIGHT
                shown.forEachIndexed { i, f -> parts += "$PHOTO$i" to (if (f.length() <= light) f else shrink(f, temp("photo"), side) ?: f) }
            }
            art.sticker?.let { f ->
                val small = ImageDecoder.decodeSampledFile(f.path, STICKER_SIDE, STICKER_SIDE) ?: return@let
                val to = temp("sticker")
                @Suppress("DEPRECATION")
                val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                if (to.outputStream().use { small.compress(format, 90, it) }) parts += STICKER to to
            }
            val json = JSONObject()
                .put("xtemplate", 1)
                .put("name", art.title.ifBlank { "Cover" })
                .put("kind", "cover")
                .put(RECIPE, art.write())
                .put("items", org.json.JSONArray().put(JSONObject().put("type", "image").put("src", PICTURE).put("fit", "cover")))
            val out = File.createTempFile("cover", ".xtemplate", dir)
            TemplatePackage.write(out, json.toString(1), parts)
            return TemplateLibrary.keep(out).key.also { out.delete() }
        } finally {
            temps.forEach { it.delete() }
        }
    }

    /** What the cover in [pkg] was made of, its pictures put in the cache; null when it is no cover made in the app. IO. */
    fun read(context: Context, pkg: File): CoverArt? = runCatching {
        val recipe = JSONObject(TemplatePackage.readJson(pkg)).optString(RECIPE)
        if (recipe.isEmpty()) return null
        val dir = File(folder(context), TemplateLibrary.keyOf(pkg)).apply { mkdirs() }
        fun part(name: String, src: String): File? = File(dir, name).let { f -> f.takeIf { it.length() > 0 || TemplatePackage.extract(pkg, src, it) } }
        val photos = (0 until PhotoLayout.COLLAGE.photos).mapNotNull { part("photo$it", "$PHOTO$it") }
        CoverArt.read(recipe, photos, part("sticker", STICKER))
    }.getOrNull()
}
