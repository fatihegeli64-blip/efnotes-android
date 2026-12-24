package com.xnotes.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.PageStyle
import com.xnotes.core.model.PageTemplates
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TemplateSettings
import com.xnotes.core.template.Template
import com.xnotes.core.template.TemplatePage
import com.xnotes.core.template.TemplatePainter
import com.xnotes.core.template.TemplateValues
import com.xnotes.platform.AndroidRenderer
import com.xnotes.platform.TemplateLibrary
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.max

/** Bumped when the template library changes, so open pickers list it again. */
internal object TemplateLibraryUi {
    var version by mutableIntStateOf(0)
}


/** How wide a tile of [TemplateGrid] draws its page, how many go side by side, and how many show before the rest are asked for. */
private val GRID_THUMB_W = 66.dp
private const val GRID_COLUMNS = 4
private const val GRID_FIRST = 8

/** One tile of [TemplateGrid]. */
private sealed interface GridTile {
    data object Default : GridTile
    data object None : GridTile
    data class Library(val entry: TemplateLibrary.Entry) : GridTile
    data object Import : GridTile
}

/**
 * The templates four to a row: Default first on a page level (the document's template, as this page would
 * show it), then plain paper and the library. The first two rows show, with the one in use among them; the
 * rest, and Import at their end, open below. [selected] is the level's own template key, null for Default.
 * A long press on an imported template offers to remove it, and on one only this note carries, to add it to
 * the library.
 */
@Composable
internal fun TemplateGrid(
    entries: List<TemplateLibrary.Entry>,
    selected: String?,
    withDefault: Boolean,
    inheritedKey: String,
    paper: Rgba,
    pageMm: Pair<Double, Double>,
    drawing: (TemplateLibrary.Entry) -> TemplateDrawing,
    onSelect: (String?) -> Unit,
    onImport: () -> Unit,
    onRemove: (String) -> Unit,
    onKeep: (String) -> Unit,
) {
    val palette = LocalPalette.current
    val aspect = (pageMm.second / pageMm.first).coerceIn(0.5, 2.0)
    val thumbH = GRID_THUMB_W * aspect.toFloat()
    val wPx = thumbPx(GRID_THUMB_W)
    var all by remember { mutableStateOf(false) }
    val tiles = buildList {
        if (withDefault) add(GridTile.Default)
        add(GridTile.None)
        entries.sortedBy { templatePlace(it.template) }.forEach { add(GridTile.Library(it)) }
        add(GridTile.Import)
    }
    fun isSelected(t: GridTile) = when (t) {
        GridTile.Default -> selected == null
        GridTile.None -> selected == PageTemplates.NONE || (!withDefault && selected == null)
        is GridTile.Library -> t.entry.key == selected
        GridTile.Import -> false
    }
    // The one in use as the grid opens stands in the first rows, wherever the library has it.
    val first = remember(entries, withDefault) {
        val at = tiles.indexOfFirst(::isSelected)
        if (at < GRID_FIRST) tiles.take(GRID_FIRST) else tiles.take(GRID_FIRST - 1) + tiles[at]
    }
    val shown = if (all || tiles.size <= GRID_FIRST) tiles else first
    val inherited = entries.firstOrNull { it.key == inheritedKey }
    // Not a lazy grid: the menu measures its content's intrinsic size, which lazy layouts refuse.
    TileGrid(shown.size, GRID_COLUMNS, Modifier.selectableGroup(), gap = 9.dp) { i, m ->
        when (val t = shown[i]) {
            GridTile.Default -> GridCell(stringResource(R.string.margin_same), isSelected(t), m, onClick = { onSelect(null) }) {
                if (inherited != null) TemplateThumb(inherited, pageMm, drawing(inherited), wPx, thumbH)
                else Box(Modifier.size(GRID_THUMB_W, thumbH).background(paper.toComposeColor()))
            }
            GridTile.None -> GridCell(stringResource(R.string.paper_plain), isSelected(t), m, onClick = { onSelect(PageTemplates.NONE) }) {
                Box(Modifier.size(GRID_THUMB_W, thumbH).background(paper.toComposeColor()))
            }
            is GridTile.Library -> key(t.entry.key) {
                val e = t.entry
                var menu by remember { mutableStateOf(false) }
                val removable = e.source == TemplateLibrary.Source.IMPORTED || e.source == TemplateLibrary.Source.NOTE
                Box(m) {
                    GridCell(templateName(e.template), isSelected(t), Modifier.fillMaxWidth(), onClick = { onSelect(e.key) }, onLongClick = if (removable) ({ menu = true }) else null) {
                        TemplateThumb(e, pageMm, drawing(e), wPx, thumbH)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (e.source == TemplateLibrary.Source.IMPORTED) {
                            MenuItem(stringResource(R.string.remove_template), XnotesIcons.trash, danger = true, onClick = { menu = false; onRemove(e.key) })
                        } else {
                            MenuItem(stringResource(R.string.keep_template), XnotesIcons.download, onClick = { menu = false; onKeep(e.key) })
                        }
                    }
                }
            }
            GridTile.Import -> GridCell(stringResource(R.string.import_template), false, m, onClick = onImport) {
                Box(Modifier.size(GRID_THUMB_W, thumbH).background(panelColors().well), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(XnotesIcons.plus, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(22.dp))
                }
            }
        }
    }
    if (tiles.size > GRID_FIRST) {
        val accent = palette.accent.toComposeColor()
        Spacer(Modifier.height(6.dp))
        CardDivider(0.dp)
        Row(
            Modifier.fillMaxWidth().height(42.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) { all = !all },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelText(if (all) stringResource(R.string.paper_fewer_patterns) else stringResource(R.string.paper_all_patterns, tiles.size - 1), size = 13.5f, color = accent, weight = androidx.compose.ui.text.font.FontWeight.Medium)
            Spacer(Modifier.width(5.dp))
            androidx.compose.material3.Icon(XnotesIcons.chevronDown, null, tint = accent, modifier = Modifier.size(15.dp).graphicsLayer { rotationZ = if (all) 180f else 0f })
        }
    } else Spacer(Modifier.height(8.dp))
}

@Composable
private fun TemplateThumb(e: TemplateLibrary.Entry, pageMm: Pair<Double, Double>, d: TemplateDrawing, wPx: Int, thumbH: Dp) {
    val bmp = rememberTemplateThumb(e.template, TemplateThumbs.spec(e.key, pageMm, d, wPx), keep = true)
    if (bmp != null) Image(bmp, contentDescription = templateName(e.template), Modifier.size(GRID_THUMB_W, thumbH))
    else Box(Modifier.size(GRID_THUMB_W, thumbH).background(d.look.paper.toComposeColor()))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridCell(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, thumb: @Composable () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val ring = RoundedCornerShape(8.dp)
    Column(
        modifier
            .semantics { this.selected = selected }
            .combinedClickable(
                remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null,
                role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick, onLongClick = onLongClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Box(Modifier.border(if (selected) 2.dp else 1.dp, if (selected) accent else palette.border.toComposeColor(), ring).padding(4.dp).clip(RoundedCornerShape(4.dp))) { thumb() }
            if (selected) ChosenBadge(Modifier.align(Alignment.TopEnd).offset(7.dp, (-7).dp), size = 17.dp)
        }
        Spacer(Modifier.height(5.dp))
        PanelText(
            label, size = 11.5f, color = if (selected) accent else palette.text.toComposeColor().copy(alpha = 0.8f),
            weight = if (selected) androidx.compose.ui.text.font.FontWeight.Medium else androidx.compose.ui.text.font.FontWeight.Normal,
            align = TextAlign.Center, maxLines = 2,
        )
    }
}

/** [t] with [values] set, as it lands on the whole page, [width] wide and outlined like a thumbnail. */
@Composable
internal fun TemplatePreview(
    t: Template,
    key: String,
    pageMm: Pair<Double, Double>,
    ink: Rgba,
    accent: Rgba,
    paper: Rgba,
    values: TemplateValues,
    width: Dp,
) {
    val h = width * (pageMm.second / pageMm.first).coerceIn(0.5, 2.0).toFloat()
    Box(Modifier.size(width, h).border(1.dp, LocalPalette.current.border.toComposeColor(), RoundedCornerShape(3.dp)).padding(1.dp)) {
        val bmp = rememberTemplateThumb(t, TemplateThumbs.spec(key, pageMm, ink, accent, paper, values, thumbPx(width)), keep = false)
        if (bmp != null) Image(bmp, contentDescription = templateName(t), Modifier.size(width, h))
    }
}

@Composable
internal fun thumbPx(width: Dp): Int = with(LocalDensity.current) { width.toPx() }.toInt().coerceAtLeast(8)

/** [spec] drawn off the main thread, straight from [TemplateThumbs] when it is there already. */
@Composable
internal fun rememberTemplateThumb(t: Template, spec: TemplateThumbs.Spec, keep: Boolean): ImageBitmap? {
    val landed = LocalWindowLanded.current
    val state = produceState(if (keep) TemplateThumbs.cached(spec) else null, spec) {
        value = (if (keep) TemplateThumbs.cached(spec) else null) ?: run {
            awaitLanded(landed)
            withContext(Dispatchers.Default) { TemplateThumbs.render(t, spec, keep) }
        }
    }
    return state.value
}

/** Grid thumbnails drawn ahead by [prewarm], so the Paper page opens with them in place. */
internal object TemplateThumbs {

    data class Spec(
        val key: String,
        val pageMm: Pair<Double, Double>,
        val ink: Rgba,
        val accent: Rgba,
        val paper: Rgba,
        val numbers: Map<String, Double>,
        val colors: Map<String, Rgba>,
        val wPx: Int,
    )

    private const val CAPACITY = 96

    private val cache = object : LinkedHashMap<Spec, ImageBitmap>(CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Spec, ImageBitmap>) = size > CAPACITY
    }

    /** Thumbnails show the ruling plainly, whatever opacity the page itself uses. */
    fun spec(key: String, pageMm: Pair<Double, Double>, ink: Rgba, accent: Rgba, paper: Rgba, values: TemplateValues, wPx: Int) =
        Spec(key, pageMm, ink.copy(a = max(ink.a, 170)), accent.copy(a = max(accent.a, 190)), paper, values.numbers, values.colors, wPx)

    fun spec(key: String, pageMm: Pair<Double, Double>, d: TemplateDrawing, wPx: Int) =
        spec(key, pageMm, d.look.ink, d.look.accent, d.look.paper, d.values, wPx)

    fun cached(s: Spec): ImageBitmap? = synchronized(cache) { cache[s] }

    fun render(t: Template, s: Spec, keep: Boolean): ImageBitmap? {
        if (keep) cached(s)?.let { return it }
        val (w, h) = s.pageMm
        val hPx = (s.wPx * h / w).toInt().coerceAtLeast(8)
        val img = runCatching {
            val bmp = Bitmap.createBitmap(s.wPx, hPx, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(s.paper.toArgb())
            val values = TemplateValues(s.numbers, s.colors)
            val out = TemplateLibrary.layouts.layout(t, TemplatePage(w, h, Rect(0.0, 0.0, w, h), s.ink, s.accent, values))
            TemplatePainter.paint(AndroidRenderer(c), out, s.wPx / w, Rect(0.0, 0.0, s.wPx.toDouble(), hPx.toDouble()), minLine = 1.0, picture = TemplateLibrary.pictures(null, s.key))
            bmp.asImageBitmap()
        }.getOrNull() ?: return null
        if (keep) synchronized(cache) { cache[s] = img }
        return img
    }

    /** Draw the grid's [tiles] that are not kept yet, one at a time. */
    suspend fun prewarm(tiles: List<Pair<TemplateLibrary.Entry, TemplateDrawing>>, pageMm: Pair<Double, Double>, wPx: Int) =
        withContext(Dispatchers.Default) {
            for ((e, d) in tiles) {
                ensureActive()
                render(e.template, spec(e.key, pageMm, d, wPx), keep = true)
            }
        }
}

/** The effective colours a style level draws its template with. */
internal data class TemplateLook(val ink: Rgba, val accent: Rgba, val paper: Rgba) {
    companion object {
        /** [own] colours over [lower]'s, on [paper]. */
        fun of(own: TemplateSettings, lower: TemplateSettings?, paper: Rgba) = TemplateLook(
            ink = own.patternColor ?: lower?.patternColor ?: PageStyle.DEFAULT_PATTERN_COLOR,
            accent = own.accentColor ?: lower?.accentColor ?: PageStyle.DEFAULT_ACCENT_COLOR,
            paper = paper,
        )

        /** [style]'s colours over [lower] (the document's style, when it shows the same template), its paper over [below]'s. */
        fun of(style: PageStyle, lower: PageStyle?, defaultPaper: Rgba, below: PageStyle? = lower) =
            of(style.settings, lower?.settings, style.pageColor ?: below?.pageColor ?: defaultPaper)
    }
}

/** How a style level draws one template: its colours and parameter values. */
internal class TemplateDrawing(val look: TemplateLook, val values: TemplateValues) {
    companion object {
        /** [t] with [own] settings over [lower]'s, on [paper]; a spacing in content px turns into mm at [dpi]. */
        fun of(t: Template, own: TemplateSettings, lower: TemplateSettings?, paper: Rgba, dpi: Int): TemplateDrawing {
            val numbers = HashMap<String, Double>()
            lower?.params?.let(numbers::putAll)
            own.params?.let(numbers::putAll)
            val spacing = own.spacing ?: lower?.spacing
            t.spacingParam?.let { sp -> if (spacing != null) numbers[sp.name] = spacing * 25.4 / dpi }
            val colors = (lower?.colors ?: emptyMap()) + (own.colors ?: emptyMap())
            return TemplateDrawing(TemplateLook.of(own, lower, paper), TemplateValues(numbers, colors))
        }

        /** How [style] draws [e] in the strip: as it shows it ([shownKey]), else as [kept]; over [below]'s if that shows [e]. */
        fun inStrip(e: TemplateLibrary.Entry, style: PageStyle, shownKey: String, kept: TemplateSettings?, below: PageStyle?, paper: Rgba, dpi: Int): TemplateDrawing {
            val own = if (e.key == shownKey) style.settings else kept ?: TemplateSettings()
            val lower = below?.takeIf { (it.template ?: PageTemplates.NONE) == e.key }?.settings
            return of(e.template, own, lower, paper, dpi)
        }
    }
}

/** Keeps the Paper page's thumbnails drawn for the open note, again after each close. */
@Composable
internal fun PrewarmTemplateThumbs(editor: Editor, popupOpen: Boolean) {
    val defaultPaper = LocalPalette.current.paper
    // As wide as the panel draws them, at its own smaller size.
    val d = LocalDensity.current
    val wPx = with(androidx.compose.ui.unit.Density(d.density * PANEL_SCALE, d.fontScale)) { GRID_THUMB_W.toPx() }.toInt().coerceAtLeast(8)
    val version = TemplateLibraryUi.version
    LaunchedEffect(popupOpen, editor.noteOpen, editor.title, editor.pageIndex, version, defaultPaper, wPx) {
        if (popupOpen || !editor.noteOpen) return@LaunchedEffect
        delay(PREWARM_DELAY_MS)
        val doc = editor.documentStyle
        val page = editor.currentPageStyle
        val docKey = doc.template ?: PageTemplates.NONE
        val docPaper = doc.pageColor ?: defaultPaper
        val pagePaper = page.pageColor ?: docPaper
        val dpi = editor.documentDpi
        // Both tabs' tiles as the popup opens on them, before it remembers anything.
        val tiles = editor.templateChoices().flatMap { e ->
            listOf(
                e to TemplateDrawing.inStrip(e, doc, docKey, null, null, docPaper, dpi),
                e to TemplateDrawing.inStrip(e, page, page.template ?: docKey, null, doc, pagePaper, dpi),
            )
        }
        TemplateThumbs.prewarm(tiles, editor.currentPageMm, wPx)
    }
}

/** Lets a just-opened note draw its first pages before thumbnails take the CPU. */
private const val PREWARM_DELAY_MS = 600L
