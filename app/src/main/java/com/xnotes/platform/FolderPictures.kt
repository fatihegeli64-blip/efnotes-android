package com.xnotes.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.xnotes.R
import com.xnotes.core.model.FolderDress
import com.xnotes.core.model.Motif
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** The picture of this pattern, white to be dyed, or of this cloth or paper, grey to be laid over a colour; null for a plain one. */
val Motif.picture: Int?
    get() = when (this) {
        Motif.PLAIN -> null
        Motif.STRIPES -> R.drawable.motif_stripes
        Motif.DOTS -> R.drawable.motif_dots
        Motif.CHECKS -> R.drawable.motif_checks
        Motif.FLOWERS -> R.drawable.motif_flowers
        Motif.LEAVES -> R.drawable.motif_leaves
        Motif.WAVES -> R.drawable.motif_waves
        Motif.STARS -> R.drawable.motif_stars
        Motif.LINEN -> R.drawable.weave_linen
        Motif.KRAFT -> R.drawable.weave_kraft
    }

/**
 * Efnotes: what the folders' dresses are drawn with. All of it is small, and read with the list of the folders that
 * wear it, so a folder stands dressed from its first frame on.
 */
object FolderPictures {
    /** How large the sticker on a folder is kept, and how many of them are at hand. */
    private const val STICKER = 220
    private const val STICKERS = 40

    private val motifs = ConcurrentHashMap<Int, ImageBitmap>()
    private val stickers = LruCache<String, ImageBitmap>(STICKERS)

    /** Has what [dresses] need at hand. IO. */
    fun read(context: Context, dresses: Collection<FolderDress>) {
        for (d in dresses) {
            for (id in pictures(d.motif)) picture(context, id)
            d.sticker?.let { sticker(it) }
        }
    }

    /** The pictures [motif] is drawn with: its own, and the flowers' eyes. */
    fun pictures(motif: Motif): List<Int> = listOfNotNull(motif.picture, R.drawable.motif_flowers_eyes.takeIf { motif == Motif.FLOWERS })

    fun picture(context: Context, id: Int): ImageBitmap? = motifs[id] ?: runCatching {
        BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false })?.asImageBitmap()
    }.getOrNull()?.also { motifs[id] = it }

    /** The sticker a dress holds as [text]. */
    fun sticker(text: String): ImageBitmap? = stickers.get(text) ?: runCatching {
        val bytes = Base64.decode(text, Base64.NO_WRAP)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()?.also { stickers.put(text, it) }

    /** The sticker in [file] as a dress holds it, small enough to go with the folder's name; null if it cannot be read. IO. */
    fun pack(file: File): String? = runCatching {
        val picture = ImageDecoder.decodeSampledFile(file.path, STICKER, STICKER) ?: return null
        val out = ByteArrayOutputStream()
        @Suppress("DEPRECATION")
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        picture.compress(format, 88, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()
}
