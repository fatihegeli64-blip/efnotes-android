package com.xnotes.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val WORK = 1400
private val BLUE = Color(0xFF0A74D6)
private val SOFT = Color(0xFFE2EEFB)

/** The picture being cut out: its pixels, the keep mask (255 kept, 0 gone) and the undo steps. */
private class Cutout(val w: Int, val h: Int, val px: IntArray) {
    var mask = ByteArray(w * h) { -1 }
    val hist = ArrayDeque<ByteArray>()
    private val frame = IntArray(w * h)
    val shown: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val image: ImageBitmap = shown.asImageBitmap()

    fun kept(i: Int) = mask[i].toInt() and 0xFF

    fun push() {
        hist.addLast(mask.copyOf())
        while (hist.size > 12) hist.removeFirst()
    }

    fun render() {
        for (i in 0 until w * h) {
            val c = px[i]
            val a = ((c ushr 24) * kept(i) + 127) / 255
            frame[i] = (c and 0xFFFFFF) or (a shl 24)
        }
        shown.setPixels(frame, 0, w, 0, 0, w, h)
    }

    /** Clears the run of like colour that [sx], [sy] sits in; returns how many pixels went. */
    fun wand(sx0: Float, sy0: Float, tol: Float): Int {
        val sx = sx0.roundToInt().coerceIn(0, w - 1)
        val sy = sy0.roundToInt().coerceIn(0, h - 1)
        if (kept(sy * w + sx) != 255) return 0
        var r = 0f; var g = 0f; var b = 0f
        for (dy in -1..1) for (dx in -1..1) {
            val c = px[(sy + dy).coerceIn(0, h - 1) * w + (sx + dx).coerceIn(0, w - 1)]
            r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF
        }
        r /= 9f; g /= 9f; b /= 9f
        val thr = (tol * 4.4f) * (tol * 4.4f)
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        var sp = 0
        var cleared = 0
        fun tryPush(x: Int, y: Int) {
            if (x < 0 || y < 0 || x >= w || y >= h) return
            val i = y * w + x
            if (seen[i] || kept(i) != 255) return
            seen[i] = true
            val c = px[i]
            val dr = ((c shr 16) and 0xFF) - r; val dg = ((c shr 8) and 0xFF) - g; val db = (c and 0xFF) - b
            if ((c ushr 24) > 8 && dr * dr + dg * dg + db * db > thr) return
            stack[sp++] = i
        }
        tryPush(sx, sy)
        while (sp > 0) {
            val i = stack[--sp]
            mask[i] = 0
            cleared++
            val x = i % w; val y = i / w
            tryPush(x + 1, y); tryPush(x - 1, y); tryPush(x, y + 1); tryPush(x, y - 1)
        }
        return cleared
    }

    /** Clears like colour inward from points round the edge: a plain background goes at once. */
    fun auto(tol: Float): Int {
        var total = 0
        for (t in 0..4) {
            val x = ((w - 1) * t / 4f); val y = ((h - 1) * t / 4f)
            total += wand(x, 0f, tol) + wand(x, h - 1f, tol) + wand(0f, y, tol) + wand(w - 1f, y, tol)
        }
        return total
    }

    fun dab(cx: Float, cy: Float, rad: Float, keep: Boolean) {
        val v: Byte = if (keep) -1 else 0
        val x0 = max(0, (cx - rad).toInt()); val x1 = min(w - 1, ceil(cx + rad).toInt())
        val y0 = max(0, (cy - rad).toInt()); val y1 = min(h - 1, ceil(cy + rad).toInt())
        val r2 = rad * rad
        for (y in y0..y1) for (x in x0..x1) {
            val dx = x - cx; val dy = y - cy
            if (dx * dx + dy * dy <= r2) mask[y * w + x] = v
        }
    }

    /** Everything outside the drawn loop goes. */
    fun lasso(pts: List<Offset>) {
        val m = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val path = android.graphics.Path()
        pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
        path.close()
        android.graphics.Canvas(m).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
        val row = IntArray(w)
        for (y in 0 until h) {
            m.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) if ((row[x] ushr 24) < 128) mask[y * w + x] = 0
        }
        m.recycle()
    }

    /** The sticker: soft edge, cropped to what is kept, then a white border and a shadow. */
    fun build(outline: Float, shadow: Boolean): Bitmap? {
        val n = w * h
        val a = IntArray(n) { ((px[it] ushr 24) * kept(it) + 127) / 255 }
        val t = IntArray(n)
        val s = IntArray(n)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            t[i] = (a[y * w + max(0, x - 1)] + 2 * a[i] + a[y * w + min(w - 1, x + 1)]) shr 2
        }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val v = (t[max(0, y - 1) * w + x] + 2 * t[i] + t[min(h - 1, y + 1) * w + x]) shr 2
            s[i] = ((v - 60) * 1.45f).toInt().coerceIn(0, 255)
        }
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) if (s[y * w + x] > 14) {
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        if (x1 < 0) return null
        val bw = x1 - x0 + 1; val bh = y1 - y0 + 1
        val cutPx = IntArray(bw * bh)
        for (y in 0 until bh) for (x in 0 until bw) {
            val si = (y + y0) * w + (x + x0)
            cutPx[y * bw + x] = (px[si] and 0xFFFFFF) or (s[si] shl 24)
        }
        val cut = Bitmap.createBitmap(cutPx, bw, bh, Bitmap.Config.ARGB_8888)
        val r = outline * max(bw, bh) / 300f
        if (r < 0.5f && !shadow) return cut
        val pad = ceil(r + (if (shadow) max(8f, r * 0.9f + 8f) * 1.6f else 0f) + 3f).toInt()
        val ow = bw + pad * 2; val oh = bh + pad * 2
        val sil = cut.extractAlpha()
        val union = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        val uc = android.graphics.Canvas(union)
        val white = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = android.graphics.Color.WHITE }
        if (r >= 0.5f) for (rr in floatArrayOf(r, r * 0.66f, r * 0.33f)) for (k in 0 until 24) {
            val an = k / 24.0 * Math.PI * 2
            uc.drawBitmap(sil, pad + cos(an).toFloat() * rr, pad + sin(an).toFloat() * rr, white)
        }
        uc.drawBitmap(sil, pad.toFloat(), pad.toFloat(), white)
        val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        val oc = android.graphics.Canvas(out)
        if (shadow) {
            val ua = union.extractAlpha()
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(97, 40, 25, 20)
                maskFilter = BlurMaskFilter(max(6f, r * 0.8f + 6f), BlurMaskFilter.Blur.NORMAL)
            }
            oc.drawBitmap(ua, 0f, max(2f, r * 0.35f + 2f), sp)
            ua.recycle()
        }
        oc.drawBitmap(union, 0f, 0f, null)
        oc.drawBitmap(cut, pad.toFloat(), pad.toFloat(), null)
        sil.recycle(); union.recycle(); cut.recycle()
        return out
    }
}

private enum class CutMode { WAND, LASSO, ERASE, RESTORE }

private fun decodeForCut(bytes: ByteArray): Cutout? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var sample = 1
    while (max(o.outWidth, o.outHeight) / (sample * 2) >= WORK) sample *= 2
    val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val k = min(1f, WORK.toFloat() / max(src.width, src.height))
    val bm = if (k < 1f) Bitmap.createScaledBitmap(src, max(1, (src.width * k).roundToInt()), max(1, (src.height * k).roundToInt()), true) else src
    val px = IntArray(bm.width * bm.height)
    bm.getPixels(px, 0, bm.width, 0, 0, bm.width, bm.height)
    Cutout(bm.width, bm.height, px).also { if (bm !== src) src.recycle(); bm.recycle(); it.render() }
}.getOrNull()

/**
 * Efnotes "Sticker yap": a photo is cut out into a sticker, as in the web app. Otomatik clears the
 * background from the edges, the wand clears a run of colour, the lasso keeps what it loops, Sil and
 * Geri getir paint it away or back; Kenar sets the white border, the shadow button a soft shadow.
 */
@Composable
internal fun StickerMakerDialog(bytes: ByteArray, onDismiss: () -> Unit, autoCut: Boolean = false, onSave: (ByteArray) -> Unit) {
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    var cut by remember { mutableStateOf<Cutout?>(null) }
    var failed by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var autoHint by remember { mutableStateOf<String?>(null) }
    val subjectHint = stringResource(R.string.sticker_hint_subject)
    val modelHint = stringResource(R.string.sticker_hint_model)
    LaunchedEffect(bytes) {
        val c = withContext(Dispatchers.Default) { decodeForCut(bytes) }
        if (c == null) { failed = true; return@LaunchedEffect }
        // Efnotes: the subject is lifted out at once, as the iPhone's Photos does. Where the model
        // can't run yet, the background is cleared from the edges instead, as Otomatik does.
        if (autoCut) {
            val photo = withContext(Dispatchers.Default) { Bitmap.createBitmap(c.px, c.w, c.h, Bitmap.Config.ARGB_8888) }
            val keep = SubjectCut.keepMask(ctx, photo)
            photo.recycle()
            withContext(Dispatchers.Default) {
                c.push()
                if (keep != null) c.mask = keep else if (c.auto(30f) == 0) c.hist.removeLastOrNull()
                c.render()
            }
            autoHint = if (keep != null) subjectHint else modelHint
        }
        cut = c
    }
    var version by remember { mutableIntStateOf(0) }
    var mode by remember { mutableStateOf(CutMode.WAND) }
    var tol by remember { mutableFloatStateOf(30f) }
    var brush by remember { mutableFloatStateOf(4f) }
    var outline by remember { mutableFloatStateOf(5f) }
    var shadow by remember { mutableStateOf(true) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    val hints = mapOf(
        CutMode.WAND to stringResource(R.string.sticker_hint_wand),
        CutMode.LASSO to stringResource(R.string.sticker_hint_lasso),
        CutMode.ERASE to stringResource(R.string.sticker_hint_erase),
        CutMode.RESTORE to stringResource(R.string.sticker_hint_restore),
    )
    var hint by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(autoHint) { autoHint?.let { hint = it } }
    val autoDone = stringResource(R.string.sticker_hint_auto)
    val autoNone = stringResource(R.string.sticker_hint_auto_none)
    val already = stringResource(R.string.sticker_hint_already)
    val empty = stringResource(R.string.sticker_hint_empty)
    val previewHint = stringResource(R.string.sticker_hint_preview)
    val lassoPts = remember { mutableStateListOf<Offset>() }
    fun pick(m: CutMode) { mode = m; preview = null; hint = null }
    fun changed() { cut?.render(); version++ }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(palette.bg.toComposeColor())) {
            // Vazgeç · Sticker yap · önizleme · Bitti
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.cancel), color = palette.text.toComposeColor(), fontSize = 15.sp,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(12.dp))
                        .clickable(enabled = !busy) { onDismiss() }.padding(horizontal = 14.dp, vertical = 9.dp),
                )
                Text(
                    stringResource(R.string.sticker_maker_title), color = palette.text.toComposeColor(), fontSize = 18.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (preview != null) SOFT else Color.Transparent)
                        .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(12.dp))
                        .clickable(enabled = cut != null && !busy) {
                            val c = cut ?: return@clickable
                            if (preview != null) { preview = null; hint = null; return@clickable }
                            busy = true
                            scope.launch {
                                val b = withContext(Dispatchers.Default) { c.build(outline, shadow) }
                                busy = false
                                if (b == null) hint = empty else { preview = b.asImageBitmap(); hint = previewHint }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(XnotesIcons.eye, null, tint = palette.text.toComposeColor(), modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(10.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(BLUE)
                        .clickable(enabled = cut != null && !busy) {
                            val c = cut ?: return@clickable
                            busy = true
                            scope.launch {
                                val png = withContext(Dispatchers.Default) {
                                    c.build(outline, shadow)?.let { b ->
                                        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it); b.recycle() }.toByteArray()
                                    }
                                }
                                busy = false
                                if (png == null) hint = empty else onSave(png)
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(XnotesIcons.check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sticker_maker_done), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border.toComposeColor()))
            // The picture over a checkerboard.
            Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                val c = cut
                when {
                    failed -> Text(stringResource(R.string.err_read_image), color = palette.textDim.toComposeColor())
                    c == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = BLUE)
                        if (autoCut) Text(stringResource(R.string.sticker_cutting), color = palette.textDim.toComposeColor(), fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                    else -> {
                        val shownImage = preview
                        val ratio = if (shownImage != null) shownImage.width.toFloat() / shownImage.height else c.w.toFloat() / c.h
                        Canvas(
                            Modifier.aspectRatio(ratio).fillMaxSize()
                                .pointerInput(c, mode, shownImage != null) {
                                    if (shownImage != null) return@pointerInput
                                    awaitEachGesture {
                                        val down = awaitFirstDown()
                                        down.consume()
                                        fun img(o: Offset) = Offset(o.x / size.width * c.w, o.y / size.height * c.h)
                                        val radius = brush / 100f * max(c.w, c.h) / 2f
                                        val start = down.position
                                        var last = img(start)
                                        var moved = false
                                        val pts = arrayListOf(last)
                                        if (mode == CutMode.ERASE || mode == CutMode.RESTORE) {
                                            c.push(); c.dab(last.x, last.y, radius, mode == CutMode.RESTORE); changed()
                                        }
                                        if (mode == CutMode.LASSO) { lassoPts.clear(); lassoPts.add(start) }
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!ch.pressed) break
                                            ch.consume()
                                            if ((ch.position - start).getDistance() > 6.dp.toPx()) moved = true
                                            val p = img(ch.position)
                                            when (mode) {
                                                CutMode.LASSO -> { pts.add(p); lassoPts.add(ch.position) }
                                                CutMode.ERASE, CutMode.RESTORE -> {
                                                    val d = hypot(p.x - last.x, p.y - last.y)
                                                    val steps = max(1, ceil(d / max(1f, radius / 3f)).toInt())
                                                    for (i in 1..steps) c.dab(last.x + (p.x - last.x) * i / steps, last.y + (p.y - last.y) * i / steps, radius, mode == CutMode.RESTORE)
                                                    changed()
                                                }
                                                CutMode.WAND -> {}
                                            }
                                            last = p
                                        }
                                        lassoPts.clear()
                                        if (mode == CutMode.WAND && !moved) {
                                            c.push()
                                            if (c.wand(last.x, last.y, tol) == 0) { c.hist.removeLastOrNull(); hint = already } else { hint = null; changed() }
                                        } else if (mode == CutMode.LASSO && pts.size > 5) {
                                            c.push(); c.lasso(pts); changed()
                                        }
                                    }
                                },
                        ) {
                            checkerboard(size)
                            if (shownImage != null) {
                                drawImage(shownImage, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                            } else {
                                version // redraw when the mask changes
                                drawImage(c.image, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                                if (lassoPts.size > 1) {
                                    val path = Path().apply { lassoPts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                                    drawPath(path, Color.White, style = Stroke(5f))
                                    drawPath(path, BLUE, style = Stroke(2.5f))
                                }
                            }
                        }
                    }
                }
                if (busy && cut != null) CircularProgressIndicator(color = BLUE)
            }
            // The tools.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(palette.surface.toComposeColor()).padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                Text(
                    hint ?: hints.getValue(mode), color = palette.textDim.toComposeColor(), fontSize = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolTile(XnotesIcons.idea, stringResource(R.string.sticker_tool_auto), gradient = true, on = false, modifier = Modifier.weight(1f)) {
                        val c = cut ?: return@ToolTile
                        preview = null
                        c.push()
                        val n = c.auto(tol)
                        if (n == 0) c.hist.removeLastOrNull() else changed()
                        hint = if (n > 0) autoDone else autoNone
                    }
                    ToolTile(XnotesIcons.magicWand, stringResource(R.string.sticker_tool_wand), on = mode == CutMode.WAND, modifier = Modifier.weight(1f)) { pick(CutMode.WAND) }
                    ToolTile(XnotesIcons.lasso, stringResource(R.string.sticker_tool_lasso), on = mode == CutMode.LASSO, modifier = Modifier.weight(1f)) { pick(CutMode.LASSO) }
                    ToolTile(XnotesIcons.eraser, stringResource(R.string.sticker_tool_erase), on = mode == CutMode.ERASE, modifier = Modifier.weight(1f)) { pick(CutMode.ERASE) }
                    ToolTile(XnotesIcons.restore, stringResource(R.string.sticker_tool_restore), on = mode == CutMode.RESTORE, modifier = Modifier.weight(1f)) { pick(CutMode.RESTORE) }
                }
                when (mode) {
                    CutMode.WAND -> SliderRow(stringResource(R.string.sticker_sensitivity), tol, 6f..90f) { tol = it }
                    CutMode.ERASE, CutMode.RESTORE -> SliderRow(stringResource(R.string.sticker_brush), brush, 1f..14f) { brush = it }
                    CutMode.LASSO -> Spacer(Modifier.height(12.dp))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border.toComposeColor()))
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SquareButton(XnotesIcons.undo, enabled = (cut?.hist?.isNotEmpty() ?: false) || version < 0) {
                        val c = cut ?: return@SquareButton
                        c.hist.removeLastOrNull()?.let { c.mask = it; preview = null; changed() }
                    }
                    Spacer(Modifier.width(10.dp))
                    SquareButton(XnotesIcons.rotateLeft) {
                        val c = cut ?: return@SquareButton
                        c.push(); c.mask.fill(-1); preview = null; changed()
                    }
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.sticker_outline), color = palette.textDim.toComposeColor(), fontSize = 14.sp)
                    Slider(
                        outline, { outline = it; preview = null }, valueRange = 0f..12f,
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = BLUE),
                        modifier = Modifier.width(130.dp).padding(horizontal = 8.dp),
                    )
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(if (shadow) BLUE else SOFT)
                            .clickable { shadow = !shadow; preview = null },
                        contentAlignment = Alignment.Center,
                    ) { Icon(XnotesIcons.layers, null, tint = if (shadow) Color.White else BLUE, modifier = Modifier.size(20.dp)) }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.checkerboard(s: Size) {
    val cell = 14.dp.toPx()
    drawRect(Color.White)
    val tint = Color(0xFFE3E6F0)
    var y = 0f
    var row = 0
    while (y < s.height) {
        var x = if (row % 2 == 0) 0f else cell
        while (x < s.width) {
            drawRect(tint, topLeft = Offset(x, y), size = Size(min(cell, s.width - x), min(cell, s.height - y)))
            x += cell * 2
        }
        y += cell
        row++
    }
}

@Composable
private fun ToolTile(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, gradient: Boolean = false, onClick: () -> Unit) {
    val bg = when {
        gradient -> Brush.linearGradient(listOf(Color(0xFF5B5FD6), Color(0xFFC0569A)))
        on -> Brush.linearGradient(listOf(BLUE, BLUE))
        else -> Brush.linearGradient(listOf(SOFT, SOFT))
    }
    val fg = if (gradient || on) Color.White else Color(0xFF1B2A3A)
    Column(
        modifier.height(72.dp).clip(RoundedCornerShape(16.dp)).background(bg).clickable { onClick() }.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = fg, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = LocalPalette.current.textDim.toComposeColor(), fontSize = 14.sp, modifier = Modifier.width(96.dp))
        Slider(value, onChange, valueRange = range, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = BLUE), modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SquareButton(icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = palette.text.toComposeColor().copy(alpha = if (enabled) 1f else 0.35f), modifier = Modifier.size(20.dp)) }
}
