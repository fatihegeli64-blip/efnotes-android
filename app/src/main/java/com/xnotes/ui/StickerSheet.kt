package com.xnotes.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.R
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Efnotes "Sticker sayfasından paket": one picture holding many stickers (a sticker sheet, a
 * Pinterest page…) is split into single stickers on the device. The background colour is read off
 * the edges and flooded inward; every part that stands apart from it becomes a sticker. Touching
 * stickers are pulled apart by eroding [R] pixels, then each grows back over its own pixels.
 * A port of the Efnotes notebook's sheet.js.
 */
internal object StickerSheet {
    const val MAX_SIDE = 1600

    class Part(val id: Int, var x0: Int, var y0: Int, var x1: Int, var y1: Int)

    private fun r(c: Int) = (c shr 16) and 255
    private fun g(c: Int) = (c shr 8) and 255
    private fun b(c: Int) = c and 255
    private fun a(c: Int) = (c ushr 24) and 255

    /** The background: the median of the edge pixels, per channel. */
    private fun bgColor(d: IntArray, w: Int, h: Int): IntArray {
        val rs = ArrayList<Int>(); val gs = ArrayList<Int>(); val bs = ArrayList<Int>(); val `as` = ArrayList<Int>()
        fun take(x: Int, y: Int) { val c = d[y * w + x]; rs += r(c); gs += g(c); bs += b(c); `as` += a(c) }
        val step = max(1, (w + h) / 600)
        var x = 0; while (x < w) { take(x, 0); take(x, h - 1); x += step }
        var y = 0; while (y < h) { take(0, y); take(w - 1, y); y += step }
        fun med(l: ArrayList<Int>) = l.sorted()[l.size / 2]
        return intArrayOf(med(rs), med(gs), med(bs), med(`as`))
    }

    fun detect(d: IntArray, w: Int, h: Int, rr: Int): Pair<IntArray, List<Part>> {
        val n = w * h
        val bg = bgColor(d, w, h)
        val transparentBg = bg[3] < 40
        val isBg = BooleanArray(n)
        val q = IntArray(n)
        var qh = 0; var qt = 0
        fun ok(i: Int, from: Int): Boolean {
            val c = d[i]
            if (a(c) < 40) return true
            if (transparentBg) return false
            val dr = r(c) - bg[0]; val dg = g(c) - bg[1]; val db = b(c) - bg[2]
            if (dr * dr + dg * dg + db * db > 35 * 35) return false
            if (from < 0) return true
            val f = d[from]
            return abs(r(c) - r(f)) <= 5 && abs(g(c) - g(f)) <= 5 && abs(b(c) - b(f)) <= 5
        }
        fun seed(i: Int) { if (!isBg[i] && ok(i, -1)) { isBg[i] = true; q[qt++] = i } }
        for (x in 0 until w) { seed(x); seed((h - 1) * w + x) }
        for (y in 0 until h) { seed(y * w); seed(y * w + w - 1) }
        while (qh < qt) {
            val i = q[qh++]; val x = i % w
            if (x > 0 && !isBg[i - 1] && ok(i - 1, i)) { isBg[i - 1] = true; q[qt++] = i - 1 }
            if (x < w - 1 && !isBg[i + 1] && ok(i + 1, i)) { isBg[i + 1] = true; q[qt++] = i + 1 }
            if (i >= w && !isBg[i - w] && ok(i - w, i)) { isBg[i - w] = true; q[qt++] = i - w }
            if (i < n - w && !isBg[i + w] && ok(i + w, i)) { isBg[i + w] = true; q[qt++] = i + w }
        }
        val fg = BooleanArray(n) { !isBg[it] }
        var cur = fg.copyOf()
        repeat(rr) {
            val nx = BooleanArray(n)
            for (y in 1 until h - 1) for (x in 1 until w - 1) {
                val i = y * w + x
                nx[i] = cur[i] && cur[i - 1] && cur[i + 1] && cur[i - w] && cur[i + w]
            }
            cur = nx
        }
        val lab = IntArray(n)
        var count = 0
        val areas = ArrayList<Int>().apply { add(0) }
        for (s in 0 until n) {
            if (!cur[s] || lab[s] != 0) continue
            count++; var area = 0; qh = 0; qt = 0; q[qt++] = s; lab[s] = count
            while (qh < qt) {
                val i = q[qh++]; val x = i % w; area++
                if (x > 0 && cur[i - 1] && lab[i - 1] == 0) { lab[i - 1] = count; q[qt++] = i - 1 }
                if (x < w - 1 && cur[i + 1] && lab[i + 1] == 0) { lab[i + 1] = count; q[qt++] = i + 1 }
                if (i >= w && cur[i - w] && lab[i - w] == 0) { lab[i - w] = count; q[qt++] = i - w }
                if (i < n - w && cur[i + w] && lab[i + w] == 0) { lab[i + w] = count; q[qt++] = i + w }
            }
            areas += area
        }
        val minA = max(40.0, n * 0.0002)
        for (i in 0 until n) if (lab[i] != 0 && areas[lab[i]] < minA) lab[i] = 0
        // Grow back onto the nearest part, over foreground pixels only.
        qh = 0; qt = 0
        val step = IntArray(n)
        for (i in 0 until n) if (lab[i] != 0) q[qt++] = i
        while (qh < qt) {
            val i = q[qh++]; val x = i % w; val s2 = step[i] + 1
            if (s2 > rr + 2) continue
            val nb = intArrayOf(if (x > 0) i - 1 else -1, if (x < w - 1) i + 1 else -1, if (i >= w) i - w else -1, if (i < n - w) i + w else -1)
            for (j in nb) if (j >= 0 && fg[j] && lab[j] == 0) { lab[j] = lab[i]; step[j] = s2; q[qt++] = j }
        }
        val boxes = HashMap<Int, Part>()
        for (i in 0 until n) {
            val l = lab[i]; if (l == 0) continue
            val x = i % w; val y = i / w
            val p = boxes.getOrPut(l) { Part(l, x, y, x, y) }
            if (x < p.x0) p.x0 = x; if (x > p.x1) p.x1 = x; if (y < p.y0) p.y0 = y; if (y > p.y1) p.y1 = y
        }
        // A part touching the picture's edge and covering most of it (a screenshot's frame) is not a sticker.
        val out = boxes.values.filter {
            !((it.x0 <= 0 || it.y0 <= 0 || it.x1 >= w - 1 || it.y1 >= h - 1) && (it.x1 - it.x0).toLong() * (it.y1 - it.y0) > n * 0.5)
        }.sortedWith(compareBy<Part>({ (it.y0 / (h / 14.0)).roundToInt() }, { it.x0 }))
        return lab to out
    }

    /** One part cut out with a soft one-pixel edge, at most 640 px on its long side. */
    fun cut(d: IntArray, w: Int, h: Int, lab: IntArray, c: Part): Bitmap {
        val pad = 3
        val x0 = max(0, c.x0 - pad); val y0 = max(0, c.y0 - pad)
        val cw = min(w, c.x1 + pad + 1) - x0; val ch = min(h, c.y1 + pad + 1) - y0
        val m = IntArray(cw * ch)
        for (y in 0 until ch) for (x in 0 until cw) m[y * cw + x] = if (lab[(y + y0) * w + x + x0] == c.id) 255 else 0
        val px = IntArray(cw * ch)
        for (y in 0 until ch) for (x in 0 until cw) {
            var t = 0; var k = 0
            for (dy in -1..1) for (dx in -1..1) {
                val yy = y + dy; val xx = x + dx
                if (yy in 0 until ch && xx in 0 until cw) { t += m[yy * cw + xx]; k++ }
            }
            val own = m[y * cw + x]
            val s = if (own != 0) max(own * 0.6, t.toDouble() / k) else t.toDouble() / k * 0.35
            val src = d[(y + y0) * w + x + x0]
            val alpha = min(a(src), s.roundToInt())
            px[y * cw + x] = (alpha shl 24) or (src and 0xFFFFFF)
        }
        val bmp = Bitmap.createBitmap(px, cw, ch, Bitmap.Config.ARGB_8888)
        val k = min(1.0, 640.0 / max(cw, ch))
        if (k >= 1.0) return bmp
        return Bitmap.createScaledBitmap(bmp, max(1, (cw * k).roundToInt()), max(1, (ch * k).roundToInt()), true).also { bmp.recycle() }
    }

    /** The picture as pixels, its long side at most [MAX_SIDE]. */
    fun decode(bytes: ByteArray): Triple<IntArray, Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (max(o.outWidth, o.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val k = min(1.0, MAX_SIDE.toDouble() / max(raw.width, raw.height))
        val bmp = if (k < 1.0) Bitmap.createScaledBitmap(raw, max(1, (raw.width * k).roundToInt()), max(1, (raw.height * k).roundToInt()), true) else raw
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        if (bmp !== raw) bmp.recycle()
        raw.recycle()
        return Triple(px, w, h)
    }

    fun png(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

private class Found(val bmp: Bitmap) { var on by mutableStateOf(true) }

/**
 * The sheet screen: what was found, each tap toggling one sticker, a "separation" slider for
 * stickers that touch, and Save, which hands the chosen ones to [onSave] as PNG bytes.
 */
@Composable
internal fun StickerSheetDialog(bytes: ByteArray, defaultName: String, onDismiss: () -> Unit, onSave: (String, List<ByteArray>) -> Unit) {
    val palette = LocalPalette.current
    var packName by remember { mutableStateOf(defaultName) }
    val accent = palette.accent.toComposeColor()
    var tol by remember { mutableStateOf(3f) }
    var busy by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    val items = remember { mutableStateListOf<Found>() }
    val pixels = remember(bytes) { mutableStateOf<Triple<IntArray, Int, Int>?>(null) }
    LaunchedEffect(bytes) {
        pixels.value = withContext(Dispatchers.Default) { runCatching { StickerSheet.decode(bytes) }.getOrNull() }
        if (pixels.value == null) { failed = true; busy = false }
    }
    LaunchedEffect(pixels.value, tol.roundToInt()) {
        val p = pixels.value ?: return@LaunchedEffect
        busy = true
        val found = withContext(Dispatchers.Default) {
            runCatching {
                val (d, w, h) = p
                val (lab, parts) = StickerSheet.detect(d, w, h, tol.roundToInt())
                parts.take(300).map { StickerSheet.cut(d, w, h, lab, it) }
            }.getOrDefault(emptyList())
        }
        items.clear(); items.addAll(found.map { Found(it) })
        busy = false
    }
    val chosen = items.count { it.on }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(palette.bg.toComposeColor())) {
            Row(
                Modifier.fillMaxWidth().background(palette.panel.toComposeColor()).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Text(
                    stringResource(R.string.sticker_sheet_title),
                    color = palette.text.toComposeColor(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                TextButton(
                    enabled = chosen > 0 && !busy,
                    onClick = {
                        val picked = items.filter { it.on }.map { StickerSheet.png(it.bmp) }
                        onSave(packName, picked)
                    },
                ) { Text(if (chosen > 0) stringResource(R.string.sticker_sheet_save_n, chosen) else stringResource(R.string.save)) }
            }
            Column(Modifier.fillMaxWidth().background(palette.panel.toComposeColor()).padding(horizontal = 16.dp, vertical = 4.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = packName,
                    onValueChange = { packName = it.take(40) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.sticker_pack_name)) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.sticker_sheet_separation), color = palette.textDim.toComposeColor(), fontSize = 13.sp)
                    Spacer(Modifier.size(12.dp))
                    Slider(value = tol, onValueChange = { tol = it }, valueRange = 1f..7f, steps = 5, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            failed -> stringResource(R.string.err_read_image)
                            busy -> stringResource(R.string.sticker_sheet_searching)
                            items.isEmpty() -> stringResource(R.string.sticker_sheet_none)
                            else -> stringResource(R.string.sticker_sheet_found, items.size, chosen)
                        },
                        color = palette.textDim.toComposeColor(), fontSize = 13.sp, modifier = Modifier.weight(1f),
                    )
                    if (items.isNotEmpty()) TextButton(onClick = {
                        val on = items.any { !it.on }
                        items.forEach { it.on = on }
                    }) { Text(stringResource(if (items.any { !it.on }) R.string.sticker_sheet_select_all else R.string.sticker_sheet_clear_all)) }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(items) { _, it ->
                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .clip(shape)
                            .background(palette.panel.toComposeColor())
                            .border(2.dp, if (it.on) accent else Color.Transparent, shape)
                            .clickable { it.on = !it.on }
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val img = remember(it) { it.bmp.asImageBitmap() }
                        Image(img, contentDescription = null, modifier = Modifier.fillMaxSize())
                        Box(
                            Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape)
                                .background(if (it.on) accent else Color.Black.copy(alpha = 0.25f))
                                .border(2.dp, Color.White, CircleShape),
                        )
                    }
                }
            }
        }
    }
}
