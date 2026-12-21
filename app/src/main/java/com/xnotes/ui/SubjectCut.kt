package com.xnotes.ui

import android.content.Context
import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Efnotes: the photo's subject found on the device, as the iPhone's Photos lifts it, with ML Kit's
 * subject segmentation through Google Play services. Nothing leaves the device and nothing is paid.
 */
internal object SubjectCut {
    private var segmenter: SubjectSegmenter? = null

    private fun client(): SubjectSegmenter = segmenter ?: SubjectSegmentation.getClient(
        SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build(),
    ).also { segmenter = it }

    private suspend fun <T> Task<T>.result(): T? = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { if (cont.isActive) cont.resume(it) }
        addOnFailureListener { if (cont.isActive) cont.resume(null) }
        addOnCanceledListener { if (cont.isActive) cont.resume(null) }
    }

    /**
     * How much of each pixel of [photo] to keep (0..255), soft at the subject's edge; null when the
     * model can't run yet (still downloading, or no Play services), and then its download is asked for.
     */
    suspend fun keepMask(ctx: Context, photo: Bitmap): ByteArray? {
        val seg = runCatching { client() }.getOrNull() ?: return null
        val result = runCatching { seg.process(InputImage.fromBitmap(photo, 0)).result() }.getOrNull()
        val conf = result?.foregroundConfidenceMask
        if (conf == null) {
            requestModel(ctx, seg)
            return null
        }
        val n = photo.width * photo.height
        conf.rewind()
        if (conf.remaining() < n) return null
        var kept = 0
        val mask = ByteArray(n) {
            val k = (((conf.get() - 0.35f) / 0.3f).coerceIn(0f, 1f) * 255f).toInt()
            if (k > 127) kept++
            k.toByte()
        }
        // Nothing found: leave the photo whole rather than hand back an empty sticker.
        return if (kept < n / 400) null else mask
    }

    private fun requestModel(ctx: Context, seg: SubjectSegmenter) {
        runCatching {
            val api = seg as? com.google.android.gms.common.api.OptionalModuleApi ?: return
            val request = com.google.android.gms.common.moduleinstall.ModuleInstallRequest.newBuilder().addApi(api).build()
            com.google.android.gms.common.moduleinstall.ModuleInstall.getClient(ctx.applicationContext).installModules(request)
        }
    }
}
