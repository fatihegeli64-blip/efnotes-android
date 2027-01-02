package com.xnotes.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Efnotes: the picture of one's own the library stands before, kept in the app no larger than a screen needs. */
object LibraryPhoto {
    private const val EDGE = 1920

    /** The picture once it has been read, null while there is none. */
    var picture: ImageBitmap? by mutableStateOf(null)
        private set

    private fun file(context: Context) = File(context.filesDir, "library_ground.jpg")

    fun exists(context: Context): Boolean = file(context).isFile

    /** Reads the picture, unless it is at hand. */
    suspend fun read(context: Context) {
        if (picture != null) return
        picture = withContext(Dispatchers.IO) { open(file(context)) } ?: return
    }

    /** Puts the picture at [uri] in the place of the one there is; false, and nothing changed, when it cannot be read. */
    suspend fun take(context: Context, uri: Uri): Boolean {
        val made = withContext(Dispatchers.IO) {
            val given = File(context.cacheDir, "library_ground.in")
            val smaller = File(context.filesDir, "library_ground.new")
            runCatching {
                context.contentResolver.openInputStream(uri)!!.use { input -> given.outputStream().use { input.copyTo(it) } }
                var photo = ImageDecoder.decodeSampledFile(given.path, EDGE, EDGE)!!
                val turn = ImageDecoder.exifTurn(given.path)
                if (turn != 0) photo = Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
                smaller.outputStream().use { check(photo.compress(Bitmap.CompressFormat.JPEG, 88, it)) }
                check(smaller.renameTo(file(context)))
                open(file(context))
            }.getOrNull().also {
                given.delete()
                smaller.delete()
            }
        } ?: return false
        picture = made
        return true
    }

    private fun open(file: File): ImageBitmap? = try {
        fun read(config: Bitmap.Config) = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inPreferredConfig = config })
        (read(Bitmap.Config.HARDWARE) ?: read(Bitmap.Config.ARGB_8888))?.asImageBitmap()
    } catch (_: OutOfMemoryError) {
        null
    }
}
