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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WORK = 1400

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

private enum class CutMode(val icon: ImageVector, val label: Int) {
    WAND(XnotesIcons.magicWand, R.string.sticker_tool_wand),
    LASSO(XnotesIcons.lasso, R.string.sticker_tool_lasso),
    ERASE(XnotesIcons.eraser, R.string.sticker_tool_erase),
    RESTORE(XnotesIcons.brush, R.string.sticker_tool_restore),
}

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
 * Geri getir paint it away or back; Kenar sets the white border, Gölge a soft shadow.
 */
@Composable
internal fun StickerMakerDialog(bytes: ByteArray, onDismiss: () -> Unit, autoCut: Boolean = false, onSave: (ByteArray) -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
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
    fun togglePreview() {
        val c = cut ?: return
        if (preview != null) { preview = null; hint = null; return }
        busy = true
        scope.launch {
            val b = withContext(Dispatchers.Default) { c.build(outline, shadow) }
            busy = false
            if (b == null) hint = empty else { preview = b.asImageBitmap(); hint = previewHint }
        }
    }
    val table = @Composable { modifier: Modifier ->
        val shape = MaterialTheme.shapes.large
        Column(modifier.clip(shape).checkerboard().border(1.dp, palette.border.toComposeColor(), shape), horizontalAlignment = Alignment.CenterHorizontally) {
            // The hint and the buttons keep their own room, so none of them covers the photo.
            Box(Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                if (cut != null) TablePill {
                    Icon(if (preview != null) XnotesIcons.eye else mode.icon, null, tint = accent, modifier = Modifier.size(18.dp))
                    Text(hint?.takeIf { preview != null || it != previewHint } ?: hints.getValue(mode), color = palette.text.toComposeColor(), fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                val c = cut
                when {
                    failed -> Text(stringResource(R.string.err_read_image), color = palette.textDim.toComposeColor())
                    c == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = accent)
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
                            if (shownImage != null) {
                                drawImage(shownImage, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                            } else {
                                version // redraw when the mask changes
                                drawImage(c.image, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                                if (lassoPts.size > 1) {
                                    val path = Path().apply { lassoPts.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                                    drawPath(path, Color.White, style = Stroke(5f))
                                    drawPath(path, accent, style = Stroke(2.5f))
                                }
                            }
                        }
                    }
                }
                if (busy && cut != null) CircularProgressIndicator(color = accent)
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val c = cut
                if (c != null) {
                    // A changed mask bumps the version, and with it what there is to undo.
                    val undoable = version >= 0 && c.hist.isNotEmpty()
                    TablePill(padding = 0.dp) {
                        PillButton(XnotesIcons.undo, stringResource(R.string.undo), enabled = undoable && !busy) {
                            c.hist.removeLastOrNull()?.let { c.mask = it; preview = null; hint = null; changed() }
                        }
                        Box(Modifier.width(1.dp).height(40.dp).background(palette.border.toComposeColor()))
                        PillButton(XnotesIcons.rotateLeft, stringResource(R.string.sticker_restart), enabled = !busy) { c.push(); c.mask.fill(-1); preview = null; hint = null; changed() }
                    }
                    Spacer(Modifier.weight(1f))
                    TablePill(padding = 0.dp, filled = preview != null) { PillButton(XnotesIcons.eye, stringResource(R.string.sticker_preview), enabled = !busy, ink = if (preview != null) palette.onAccent.toComposeColor() else accent) { togglePreview() } }
                }
            }
        }
    }
    val tools = @Composable {
        PrefCaption(stringResource(R.string.sticker_part_background), top = 12.dp)
        PanelCard(padding = PaddingValues(top = 12.dp, bottom = 6.dp)) {
            Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AutoTile(Modifier.weight(0.92f)) {
                    val c = cut ?: return@AutoTile
                    preview = null
                    c.push()
                    val n = c.auto(tol)
                    if (n == 0) c.hist.removeLastOrNull() else changed()
                    hint = if (n > 0) autoDone else autoNone
                }
                Box(Modifier.weight(4f)) {
                    PanelSegmented(CutMode.entries.size, mode.ordinal, { pick(CutMode.entries[it]) }, height = 54.dp) { i, on ->
                        val m = CutMode.entries[i]
                        ToolFace(m.icon, stringResource(m.label), (if (on) palette.selectionForeground else palette.text).toComposeColor())
                    }
                }
            }
            // The lasso has nothing of its own to set, so the sensitivity Otomatik also goes by stays.
            if (mode == CutMode.ERASE || mode == CutMode.RESTORE) LabelSlider(stringResource(R.string.sticker_brush), brush, 1f..14f) { brush = it }
            else LabelSlider(stringResource(R.string.sticker_sensitivity), tol, 6f..90f) { tol = it }
        }
        PrefCaption(stringResource(R.string.sticker_part_look), top = 12.dp)
        PanelCard(padding = PaddingValues(0.dp)) {
            LabelSlider(stringResource(R.string.sticker_outline), outline, 0f..12f) { outline = it; preview = null }
            CardDivider()
            PanelSwitch(stringResource(R.string.sticker_shadow), shadow, note = stringResource(R.string.sticker_shadow_desc)) { shadow = it; preview = null }
        }
    }

    TaskScreen(
        stringResource(R.string.sticker_maker_title), onDismiss = { if (!busy) onDismiss() }, closeEnabled = !busy,
        closeBeside = version == 0, // once something was cut by hand
        actions = {
            BarButton(stringResource(R.string.sticker_maker_done), XnotesIcons.check, enabled = cut != null && !busy) {
                val c = cut ?: return@BarButton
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
        },
    ) { gutter ->
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth > maxHeight && maxWidth >= 700.dp) {
                Row(Modifier.fillMaxSize().padding(start = gutter, end = gutter, top = 8.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    table(Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState())) { tools() }
                }
            } else {
                Column(Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxSize().padding(horizontal = gutter).padding(top = 8.dp)) {
                    table(Modifier.weight(1f).fillMaxWidth())
                    // On a short screen the tools give way first, and scroll.
                    Column(Modifier.heightIn(max = this@BoxWithConstraints.maxHeight * 0.55f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) { tools() }
                }
            }
        }
    }
}

/** A white plate over the photo's table, for a hint or a button or two; in the accent while [filled]. */
@Composable
private fun TablePill(padding: Dp = 14.dp, filled: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val palette = LocalPalette.current
    val shape = if (padding > 0.dp) RoundedCornerShape(20.dp) else MaterialTheme.shapes.medium
    Row(
        Modifier.paintedShade(2.dp, shape).background(if (filled) palette.accent.toComposeColor() else palette.menuBg.toComposeColor(), shape)
            .border(1.dp, if (filled) Color.Transparent else palette.border.toComposeColor(), shape).clip(shape).heightIn(min = 40.dp).padding(horizontal = padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (padding > 0.dp) 10.dp else 0.dp),
        content = content,
    )
}

/** One button of a [TablePill]. */
@Composable
private fun PillButton(icon: ImageVector, label: String, enabled: Boolean, ink: Color = LocalPalette.current.text.toComposeColor(), onClick: () -> Unit) {
    val tint = if (enabled) ink else LocalPalette.current.disabled.toComposeColor()
    Row(
        Modifier.height(40.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, color = tint, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Otomatik: a job done at once rather than a tool in hand, so it stands apart from them, tinted. */
@Composable
private fun AutoTile(modifier: Modifier, onClick: () -> Unit) {
    val accent = LocalPalette.current.accent.toComposeColor()
    val shape = MaterialTheme.shapes.small
    Box(
        modifier.height(60.dp).clip(shape).background(softAccent()).border(1.dp, accent.copy(alpha = 0.35f), shape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) { ToolFace(XnotesIcons.sparkles, stringResource(R.string.sticker_tool_auto), accent) }
}

/** A tool's icon over its name. */
@Composable
private fun ToolFace(icon: ImageVector, label: String, ink: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
        Text(label, color = ink, fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The checks that stand for nothing being there, tiled so a repaint costs one fill. */
@Composable
private fun Modifier.checkerboard(): Modifier {
    val dark = LocalPalette.current.isDark
    val base = if (dark) Color(0xFF34343B) else Color.White
    val tint = if (dark) Color(0xFF3F3F47) else Color(0xFFEEF0F7)
    return drawWithCache {
        val cell = 14.dp.toPx().roundToInt().coerceAtLeast(1)
        val tile = ImageBitmap(cell * 2, cell * 2)
        val paint = androidx.compose.ui.graphics.Paint()
        androidx.compose.ui.graphics.Canvas(tile).apply {
            val c = cell.toFloat()
            paint.color = base
            drawRect(0f, 0f, 2 * c, 2 * c, paint)
            paint.color = tint
            drawRect(c, 0f, 2 * c, c, paint)
            drawRect(0f, c, c, 2 * c, paint)
        }
        val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
        onDrawBehind { drawRect(brush) }
    }
}
