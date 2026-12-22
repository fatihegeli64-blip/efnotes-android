package com.xnotes.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Efnotes "Sticker sayfası": one picture holding many stickers (a sticker sheet, a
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
    var typedName by remember { mutableStateOf(TextFieldValue(defaultName)) }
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
    TaskScreen(
        stringResource(R.string.sticker_sheet_title), onDismiss,
        actions = {
            BarButton(
                if (chosen > 0) stringResource(R.string.sticker_sheet_save_n, chosen) else stringResource(R.string.save),
                XnotesIcons.check, enabled = chosen > 0 && !busy,
            ) { onSave(packName, items.filter { it.on }.map { StickerSheet.png(it.bmp) }) }
        },
    ) { gutter ->
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val roomy = maxWidth >= 560.dp
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (roomy) 140.dp else 100.dp),
                contentPadding = PaddingValues(start = gutter, end = gutter, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "pack", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        PrefCaption(stringResource(R.string.sticker_pack), top = 6.dp)
                        PanelCard(padding = PaddingValues(0.dp)) {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                PackFan(items.filter { it.on }.take(3))
                                Column(Modifier.padding(start = 18.dp).weight(1f)) {
                                    NameField(typedName, stringResource(R.string.sticker_pack_name), label = stringResource(R.string.sticker_pack_name)) { v ->
                                        typedName = if (v.text.length <= 40) v else v.copy(text = v.text.take(40))
                                        packName = typedName.text
                                    }
                                }
                            }
                            CardDivider()
                            LabelSlider(stringResource(R.string.sticker_sheet_separation), tol, 1f..7f, step = 1f, note = stringResource(R.string.sticker_separation_desc)) { tol = it }
                        }
                    }
                }
                item(key = "head", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp).height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.stickers), color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(
                            when {
                                busy -> stringResource(R.string.sticker_sheet_searching)
                                items.isEmpty() -> ""
                                else -> stringResource(R.string.sticker_sheet_chosen, chosen, items.size)
                            },
                            color = palette.textDim.toComposeColor(), fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 10.dp).weight(1f),
                        )
                        if (items.isNotEmpty()) PanelChip(stringResource(if (items.any { !it.on }) R.string.sticker_sheet_select_all else R.string.sticker_sheet_clear_all)) {
                            val on = items.any { !it.on }
                            items.forEach { it.on = on }
                        }
                    }
                }
                if (items.isEmpty()) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                        if (busy) CircularProgressIndicator(color = accent)
                        else Text(stringResource(if (failed) R.string.err_read_image else R.string.sticker_sheet_none), color = palette.textDim.toComposeColor(), fontSize = 14.sp, textAlign = TextAlign.Center)
                    }
                }
                items(items) { FoundTile(it, if (roomy) 18.dp else 12.dp) }
            }
        }
    }
}

/** A sticker found on the sheet; one left out is faded into its tile. */
@Composable
private fun FoundTile(found: Found, inset: Dp) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.large
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(if (found.on) cardFill() else panelColors().well)
            .border(1.dp, palette.border.toComposeColor().copy(alpha = 0.6f), shape)
            .toggleable(found.on, role = Role.Checkbox) { found.on = it },
        contentAlignment = Alignment.Center,
    ) {
        val picture = remember(found) { found.bmp.asImageBitmap() }
        Image(picture, contentDescription = null, modifier = Modifier.fillMaxSize().padding(inset), alpha = if (found.on) 1f else 0.38f)
        Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).background(cardFill(), CircleShape).padding(1.5.dp)) { PickMark(found.on, 22.dp) }
    }
}

/** The pack as it will be: its first three stickers as a hand of cards, blank ones where it has fewer. */
@Composable
private fun PackFan(first: List<Found>) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    @Composable
    fun card(at: Int, turn: Float, x: Dp, y: Dp) = Box(
        Modifier.offset(x, y).rotate(turn).size(54.dp).shadow(1.5.dp, shape).background(cardFill(), shape).border(1.dp, palette.border.toComposeColor(), shape).padding(7.dp),
        contentAlignment = Alignment.Center,
    ) {
        val found = first.getOrNull(at)
        if (found != null) Image(remember(found) { found.bmp.asImageBitmap() }, null, Modifier.fillMaxSize())
        else if (at == 0) Icon(XnotesIcons.sticker, null, tint = palette.accent.toComposeColor(), modifier = Modifier.size(24.dp))
    }
    Box(Modifier.size(96.dp, 74.dp), contentAlignment = Alignment.Center) {
        card(1, -10f, (-18).dp, 5.dp)
        card(2, 10f, 18.dp, 5.dp)
        card(0, 0f, 0.dp, (-4).dp)
    }
}
