package com.xnotes.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.R
import com.xnotes.core.model.PageSize
import com.xnotes.core.model.PageStyle
import com.xnotes.core.model.PageTemplates
import com.xnotes.core.model.Rgba
import com.xnotes.platform.TemplateLibrary
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.delay

/** Efnotes: the paper tabs of the New notebook sheet. */
internal enum class PaperGroup(@StringRes val label: Int) {
    BASIC(R.string.nb_paper_tab_basic),
    TWO(R.string.nb_paper_tab_two),
    THREE(R.string.nb_paper_tab_three),
    CORNELL(R.string.nb_paper_tab_cornell),
    PLANNING(R.string.nb_paper_tab_planning),
}

/**
 * Efnotes: a paper to start the notebook on. [key] is a built-in ruling, or [templateId] names a
 * bundled template; [spacingMm] sets its line spacing.
 */
internal enum class PaperKind(
    val group: PaperGroup,
    @StringRes val label: Int,
    val key: String? = null,
    val templateId: String? = null,
    val spacingMm: Double? = null,
) {
    BLANK(PaperGroup.BASIC, R.string.nb_paper_blank, key = PageTemplates.NONE),
    LINED(PaperGroup.BASIC, R.string.nb_paper_lined, key = "lines", spacingMm = 8.0),
    WIDE(PaperGroup.BASIC, R.string.nb_paper_wide, key = "lines", spacingMm = 11.0),
    NARROW(PaperGroup.BASIC, R.string.nb_paper_narrow, key = "lines", spacingMm = 6.0),
    DOTS(PaperGroup.BASIC, R.string.nb_paper_dots, key = "dots", spacingMm = 5.0),
    GRID(PaperGroup.BASIC, R.string.nb_paper_grid, key = "grid", spacingMm = 5.0),
    TWO_LINED(PaperGroup.TWO, R.string.nb_paper_lined, templateId = "efnotes.columns-2", spacingMm = 8.0),
    TWO_WIDE(PaperGroup.TWO, R.string.nb_paper_wide, templateId = "efnotes.columns-2", spacingMm = 11.0),
    THREE_LINED(PaperGroup.THREE, R.string.nb_paper_lined, templateId = "efnotes.columns-3", spacingMm = 8.0),
    THREE_WIDE(PaperGroup.THREE, R.string.nb_paper_wide, templateId = "efnotes.columns-3", spacingMm = 11.0),
    CORNELL(PaperGroup.CORNELL, R.string.nb_paper_cornell, templateId = "xtemplate.examples.cornell"),
    DAILY(PaperGroup.PLANNING, R.string.nb_paper_daily, templateId = "xtemplate.examples.daily-planner"),
    WEEKLY(PaperGroup.PLANNING, R.string.nb_paper_weekly, templateId = "xtemplate.examples.weekly-planner"),
    TODO(PaperGroup.PLANNING, R.string.nb_paper_todo, templateId = "xtemplate.examples.todo"),
}

/** Efnotes: the page sizes offered, smallest first. */
internal enum class NotebookSize(@StringRes val label: Int, val size: PageSize?, val shortMm: Double, val longMm: Double) {
    A6(R.string.nb_size_b5, null, 105.0, 148.0),
    A5(R.string.nb_size_a5, PageSize.A5, 148.0, 210.0),
    A4(R.string.nb_size_a4, PageSize.A4, 210.0, 297.0),
    LETTER(R.string.nb_size_letter, PageSize.LETTER, 215.9, 279.4),
}

/** The paper colours offered, then the extra ones behind the + swatch. */
private val PAPER_COLOURS = intArrayOf(
    0xFFFFFFFF.toInt(), 0xFFFAF6EC.toInt(), 0xFFF8EBEE.toInt(), 0xFFEEF4EE.toInt(),
    0xFFEAF0FA.toInt(), 0xFFF0EEF8.toInt(), 0xFF2B2F3A.toInt(), 0xFF151515.toInt(),
)
private val MORE_PAPER = intArrayOf(
    0xFFFFF4D6.toInt(), 0xFFFDE7DA.toInt(), 0xFFE3F1F4.toInt(), 0xFFEDE6DC.toInt(),
    0xFFE8E8E8.toInt(), 0xFFDCE8D5.toInt(), 0xFF3A2F2A.toInt(), 0xFF1F2A36.toInt(),
)

/** Everything the sheet chose; also what a saved template keeps. */
private data class NotebookChoice(
    val design: CoverDesign = CoverDesign.GRADIENT,
    val colour: Int = NotebookCoverArt.COLOURS[0],
    val subtitle: String = "",
    val titleOnCover: Boolean = false,
    val paper: PaperKind = PaperKind.LINED,
    val paperColour: Int = PAPER_COLOURS[1],
    val size: NotebookSize = NotebookSize.A5,
    val landscape: Boolean = false,
    val pages: Int = 40,
) {
    fun toJson(name: String) = org.json.JSONObject().apply {
        put("name", name); put("design", design.name); put("colour", colour); put("subtitle", subtitle)
        put("titleOnCover", titleOnCover); put("paper", paper.name); put("paperColour", paperColour)
        put("size", size.name); put("landscape", landscape); put("pages", pages)
    }

    companion object {
        fun fromJson(o: org.json.JSONObject) = NotebookChoice(
            design = runCatching { CoverDesign.valueOf(o.getString("design")) }.getOrDefault(CoverDesign.GRADIENT),
            colour = o.optInt("colour", NotebookCoverArt.COLOURS[0]),
            subtitle = o.optString("subtitle"),
            titleOnCover = o.optBoolean("titleOnCover"),
            paper = runCatching { PaperKind.valueOf(o.getString("paper")) }.getOrDefault(PaperKind.LINED),
            paperColour = o.optInt("paperColour", PAPER_COLOURS[1]),
            size = runCatching { NotebookSize.valueOf(o.getString("size")) }.getOrDefault(NotebookSize.A5),
            landscape = o.optBoolean("landscape"),
            pages = o.optInt("pages", 40).coerceIn(1, MAX_NEW_PAGES),
        )
    }
}

private class Preset(val name: String, val choice: NotebookChoice)

private const val PRESETS_FILE = "efnotes_notebook_presets"
private const val PRESETS_KEY = "presets"

private fun loadPresets(ctx: android.content.Context): List<Preset> = runCatching {
    val arr = org.json.JSONArray(ctx.getSharedPreferences(PRESETS_FILE, 0).getString(PRESETS_KEY, "[]"))
    (0 until arr.length()).map { arr.getJSONObject(it) }.map { Preset(it.optString("name"), NotebookChoice.fromJson(it)) }
}.getOrDefault(emptyList())

private fun savePresets(ctx: android.content.Context, list: List<Preset>) {
    val arr = org.json.JSONArray()
    list.forEach { arr.put(it.choice.toJson(it.name)) }
    ctx.getSharedPreferences(PRESETS_FILE, 0).edit().putString(PRESETS_KEY, arr.toString()).apply()
}

/** A new note's page style for [choice]: its paper's ruling and the paper's colour. */
private fun pageStyleFor(choice: NotebookChoice): PageStyle {
    val kind = choice.paper
    val key = kind.key ?: kind.templateId?.let { id -> TemplateLibrary.all().firstOrNull { it.template.id == id }?.key } ?: "lines"
    val dark = NotebookCoverArt.luminance(choice.paperColour) < 0.4f
    return PageStyle(
        pageColor = Rgba.fromArgb(choice.paperColour),
        template = key,
        spacing = kind.spacingMm?.let { PageSize.mmToPx(it, PageSize.DEFAULT_DPI) },
        patternColor = if (dark && key != PageTemplates.NONE) Rgba(255, 255, 255, 64) else null,
    )
}

/**
 * Efnotes: the New notebook sheet, after the user's own design: a live preview of the cover and the
 * paper, the cover colour and the notebook's name under it, then the cover's designs by tab, a
 * subtitle and whether the title goes on the cover, the paper by tab, its colour, the size and the
 * number of pages, and Create at the foot. [onMoreTemplates] opens the full New note screen with
 * every imported template.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NewNotebookSheet(
    initialName: String,
    error: String?,
    busy: Boolean,
    onCreate: (String, Editor.NewNoteSetup) -> Unit,
    onMoreTemplates: () -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val palette = LocalPalette.current
        val text = palette.text.toComposeColor()
        val dim = palette.textDim.toComposeColor()
        val sheetBg = palette.menuBg.toComposeColor()
        val card = if (palette.isDark) palette.surfaceHi.toComposeColor() else Color.White
        val chipOff = if (palette.isDark) palette.surface.toComposeColor() else Color.White
        val ctx = LocalContext.current
        val focus = LocalFocusManager.current

        var name by remember { mutableStateOf(initialName) }
        var choice by remember { mutableStateOf(NotebookChoice()) }
        var coverTab by remember { mutableStateOf(choice.design.group) }
        var paperTab by remember { mutableStateOf(choice.paper.group) }
        var pagesText by remember { mutableStateOf(choice.pages.toString()) }
        var morePaper by remember { mutableStateOf(false) }
        var sizeMenu by remember { mutableStateOf(false) }
        var saved by remember { mutableStateOf(false) }
        val presets = remember { mutableStateListOf<Preset>().apply { addAll(loadPresets(ctx)) } }
        LaunchedEffect(saved) { if (saved) { delay(1600); saved = false } }

        val accent = Color(NotebookCoverArt.dark(choice.colour, 0.1f))
        val accentLight = Color(NotebookCoverArt.light(choice.colour, 0.12f))
        val pages = pagesText.toIntOrNull()?.coerceIn(1, MAX_NEW_PAGES) ?: choice.pages
        val pageMm = if (choice.landscape) choice.size.longMm to choice.size.shortMm else choice.size.shortMm to choice.size.longMm

        fun apply(c: NotebookChoice) {
            choice = c
            coverTab = c.design.group
            paperTab = c.paper.group
            pagesText = c.pages.toString()
        }

        fun create() {
            if (busy) return
            focus.clearFocus()
            val c = choice.copy(pages = pages)
            val hasCover = c.design != CoverDesign.NONE
            val title = name.trim()
            val art: ((android.graphics.Canvas, Int, Int) -> Unit)? = if (!hasCover) null else { canvas, w, h ->
                NotebookCoverArt.paint(canvas, w, h, c.design, c.colour, title.takeIf { c.titleOnCover }, c.subtitle.takeIf { it.isNotBlank() })
            }
            val coverStyle = if (hasCover) PageStyle(pageColor = Rgba.fromArgb(NotebookCoverArt.dark(c.colour, 0.12f)), template = PageTemplates.NONE) else null
            onCreate(title.ifEmpty { initialName }, Editor.NewNoteSetup(pageMm.first, pageMm.second, pageStyleFor(c), coverStyle, pages, art))
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.32f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
            contentAlignment = Alignment.BottomCenter,
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                val sheetH = maxHeight * 0.92f
                Column(
                    Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .heightIn(max = sheetH)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(sheetBg)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { focus.clearFocus() }
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .windowInsetsPadding(WindowInsets.ime),
                ) {
                    // The handle and the bar.
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(40.dp, 4.dp).clip(CircleShape).background(dim.copy(alpha = 0.35f)))
                    }
                    Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 20.dp)) {
                        Text(
                            stringResource(R.string.nb_cancel), color = dim, fontSize = 16.sp,
                            modifier = Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClose).padding(6.dp),
                        )
                        Text(stringResource(R.string.nb_title), color = text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
                    }

                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    ) {
                        // The preview: the cover and a page, the cover colours and the name.
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                                .background(Color(NotebookCoverArt.light(choice.colour, 0.9f)).copy(alpha = if (palette.isDark) 0.18f else 1f))
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                val ratio = (pageMm.first / pageMm.second).toFloat()
                                val coverH = 170.dp
                                if (choice.design != CoverDesign.NONE) {
                                    CoverPicture(choice, name, Modifier.height(coverH).aspectRatio(ratio).shadow(10.dp, RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp, topStart = 3.dp, bottomStart = 3.dp)))
                                }
                                PaperPicture(choice.paper, choice.paperColour, Modifier.height(coverH * 0.78f).aspectRatio(ratio).shadow(6.dp, RoundedCornerShape(6.dp)))
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for (c in NotebookCoverArt.COLOURS) {
                                    Swatch(
                                        Brush.linearGradient(listOf(Color(NotebookCoverArt.dark(c, 0.1f)), Color(NotebookCoverArt.light(c, 0.3f)))),
                                        selected = c == choice.colour, ring = text,
                                    ) { choice = choice.copy(colour = c) }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            BasicTextField(
                                value = name,
                                onValueChange = { name = it.take(80) },
                                singleLine = true,
                                textStyle = TextStyle(color = text, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                                cursorBrush = SolidColor(accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).dashedUnderline(dim),
                                decorationBox = { inner ->
                                    Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
                                        if (name.isEmpty()) Text(stringResource(R.string.nb_name_hint), color = dim, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                        inner()
                                    }
                                },
                            )
                        }

                        if (presets.isNotEmpty()) {
                            SectionLabel(stringResource(R.string.nb_my_presets), dim)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                presets.forEach { p ->
                                    Box(
                                        Modifier.clip(CircleShape).background(chipOff).border(1.dp, dim.copy(alpha = 0.25f), CircleShape)
                                            .combinedClickable(onClick = { apply(p.choice) }, onLongClick = {
                                                presets.remove(p)
                                                savePresets(ctx, presets)
                                            })
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                    ) { Text(p.name, color = text, fontSize = 14.sp, maxLines = 1) }
                                }
                            }
                            Text(stringResource(R.string.nb_preset_hint), color = dim, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                        }

                        // The cover.
                        SectionLabel(stringResource(R.string.nb_cover), dim)
                        Tabs(CoverGroup.entries.map { stringResource(it.label) }, CoverGroup.entries.indexOf(coverTab), text, dim, chipOff) { coverTab = CoverGroup.entries[it] }
                        Spacer(Modifier.height(10.dp))
                        TileRow {
                            for (d in CoverDesign.entries.filter { it.group == coverTab }) {
                                Tile(stringResource(d.label), d == choice.design, accent, text, card, { choice = choice.copy(design = d) }) {
                                    if (d == CoverDesign.NONE) {
                                        Box(
                                            Modifier.fillMaxSize().drawBehind {
                                                drawRoundRect(
                                                    dim.copy(alpha = 0.6f),
                                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()),
                                                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                                                )
                                            },
                                            contentAlignment = Alignment.Center,
                                        ) { Icon(XnotesIcons.close, null, tint = dim, modifier = Modifier.size(22.dp)) }
                                    } else {
                                        CoverPicture(choice.copy(design = d, titleOnCover = false, subtitle = ""), "", Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card)) {
                            Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.nb_subtitle), color = text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                BasicTextField(
                                    value = choice.subtitle,
                                    onValueChange = { choice = choice.copy(subtitle = it.take(40)) },
                                    singleLine = true,
                                    enabled = choice.design != CoverDesign.NONE,
                                    textStyle = TextStyle(color = text, fontSize = 16.sp, textAlign = TextAlign.End),
                                    cursorBrush = SolidColor(accent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                                    modifier = Modifier.width(170.dp),
                                    decorationBox = { inner ->
                                        Box(contentAlignment = Alignment.CenterEnd) {
                                            if (choice.subtitle.isEmpty()) Text(stringResource(R.string.nb_subtitle_hint), color = dim, fontSize = 16.sp)
                                            inner()
                                        }
                                    },
                                )
                            }
                            Divider(dim)
                            Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.nb_title_on_cover), color = text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = choice.titleOnCover,
                                    onCheckedChange = { choice = choice.copy(titleOnCover = it) },
                                    enabled = choice.design != CoverDesign.NONE,
                                    colors = SwitchDefaults.colors(checkedTrackColor = accent, checkedThumbColor = Color.White),
                                )
                            }
                        }

                        // The paper.
                        SectionLabel(stringResource(R.string.nb_paper), dim)
                        Tabs(PaperGroup.entries.map { stringResource(it.label) }, PaperGroup.entries.indexOf(paperTab), text, dim, chipOff) { paperTab = PaperGroup.entries[it] }
                        Spacer(Modifier.height(10.dp))
                        TileRow {
                            for (k in PaperKind.entries.filter { it.group == paperTab }) {
                                Tile(stringResource(k.label), k == choice.paper, accent, text, card, { choice = choice.copy(paper = k) }) {
                                    PaperPicture(k, choice.paperColour, Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).border(1.dp, dim.copy(alpha = 0.15f), RoundedCornerShape(6.dp)))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card)) {
                            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                                Text(stringResource(R.string.nb_paper_colour), color = text, fontSize = 16.sp)
                                Spacer(Modifier.height(10.dp))
                                val shown = if (morePaper) PAPER_COLOURS + MORE_PAPER else PAPER_COLOURS
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (c in shown) {
                                        Swatch(SolidColor(Color(c)), selected = c == choice.paperColour, ring = accent, edge = dim.copy(alpha = 0.3f)) {
                                            choice = choice.copy(paperColour = c)
                                        }
                                    }
                                    if (!morePaper) {
                                        Box(
                                            Modifier.size(36.dp).clip(CircleShape).background(dim.copy(alpha = 0.12f)).clickable { morePaper = true },
                                            contentAlignment = Alignment.Center,
                                        ) { Icon(XnotesIcons.plus, null, tint = dim, modifier = Modifier.size(18.dp)) }
                                    }
                                }
                            }
                            Divider(dim)
                            Box {
                                Row(
                                    Modifier.fillMaxWidth().height(54.dp).clickable { sizeMenu = true }.padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(stringResource(R.string.nb_size), color = text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                    Text(
                                        stringResource(choice.size.label) + ", " + stringResource(if (choice.landscape) R.string.nb_landscape else R.string.nb_portrait),
                                        color = dim, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(XnotesIcons.chevronRight, null, tint = dim, modifier = Modifier.padding(start = 4.dp).size(16.dp))
                                }
                                DropdownMenu(expanded = sizeMenu, onDismissRequest = { sizeMenu = false }, offset = androidx.compose.ui.unit.DpOffset(180.dp, 0.dp)) {
                                    for (sz in NotebookSize.entries) for (land in listOf(false, true)) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(sz.label) + ", " + stringResource(if (land) R.string.nb_landscape else R.string.nb_portrait), fontSize = 14.sp) },
                                            selected = sz == choice.size && land == choice.landscape,
                                            onClick = { choice = choice.copy(size = sz, landscape = land); sizeMenu = false },
                                        )
                                    }
                                }
                            }
                            Divider(dim)
                            Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.nb_pages), color = text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                BasicTextField(
                                    value = pagesText,
                                    onValueChange = { v -> pagesText = v.filter { it.isDigit() }.take(3) },
                                    singleLine = true,
                                    textStyle = TextStyle(color = text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                                    cursorBrush = SolidColor(accent),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); pagesText = pages.toString() }),
                                    modifier = Modifier.width(92.dp).height(42.dp).clip(RoundedCornerShape(12.dp)).background(dim.copy(alpha = 0.1f)),
                                    decorationBox = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { inner() } },
                                )
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth().padding(top = 14.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (saved) "✓ " + stringResource(R.string.nb_saved) else "+ " + stringResource(R.string.nb_save_preset),
                                color = dim, fontSize = 15.sp,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                    val label = name.trim().ifEmpty { initialName }
                                    presets.removeAll { it.name == label }
                                    presets.add(0, Preset(label, choice.copy(pages = pages)))
                                    savePresets(ctx, presets)
                                    saved = true
                                }.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                            Text("·", color = dim, fontSize = 15.sp)
                            Text(
                                stringResource(R.string.nb_more_templates), color = dim, fontSize = 15.sp,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onMoreTemplates).padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    // Create, always in reach.
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp)) {
                        if (error != null) {
                            Text(error, color = palette.danger.toComposeColor(), fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp, start = 4.dp))
                        }
                        Box(
                            Modifier.fillMaxWidth().height(58.dp).shadow(8.dp, RoundedCornerShape(29.dp)).clip(RoundedCornerShape(29.dp))
                                .background(Brush.horizontalGradient(listOf(accent, accentLight)))
                                .clickable(enabled = !busy) { create() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (busy) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(R.string.create), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                    Text(" · " + ctx.resources.getQuantityString(R.plurals.nb_page_count, pages, pages), color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(label: String, dim: Color) {
    Text(label, color = dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 10.dp))
}

@Composable
private fun Tabs(labels: List<String>, selected: Int, text: Color, dim: Color, chip: Color, onPick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, l ->
            val on = i == selected
            Box(
                Modifier.clip(CircleShape).background(if (on) text else chip).clickable { onPick(i) }.padding(horizontal = 18.dp, vertical = 9.dp),
            ) { Text(l, color = if (on) chip.takeIf { it.alpha > 0.5f } ?: Color.White else dim, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
        }
    }
}

@Composable
private fun TileRow(content: @Composable () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}

private val TILE_W = 104.dp

@Composable
private fun Tile(label: String, selected: Boolean, accent: Color, text: Color, card: Color, onClick: () -> Unit, picture: @Composable () -> Unit) {
    Column(
        Modifier.width(TILE_W).clip(RoundedCornerShape(18.dp)).background(card)
            .border(if (selected) 2.5.dp else 0.dp, if (selected) accent else Color.Transparent, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.7f)) {
            picture()
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(22.dp).clip(CircleShape).background(accent),
                    contentAlignment = Alignment.Center,
                ) { Icon(XnotesIcons.check, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Swatch(fill: Brush, selected: Boolean, ring: Color, edge: Color? = null, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .border(if (selected) 2.dp else 0.dp, if (selected) ring else Color.Transparent, CircleShape)
            .clickable(onClick = onClick).padding(if (selected) 4.dp else 2.dp),
    ) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(fill).let { if (edge != null) it.border(1.dp, edge, CircleShape) else it })
    }
}

@Composable
private fun Divider(dim: Color) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(dim.copy(alpha = 0.15f)))
}

private fun Modifier.dashedUnderline(c: Color) = drawBehind {
    val y = size.height - 1.dp.toPx()
    drawLine(c.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
}

/** The cover as it will be made, drawn by the same code that paints the real one. */
@Composable
private fun CoverPicture(choice: NotebookChoice, title: String, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp, topStart = 3.dp, bottomStart = 3.dp))) {
        drawIntoCanvas {
            NotebookCoverArt.paint(
                it.nativeCanvas, size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1),
                choice.design, choice.colour, title.takeIf { choice.titleOnCover }, choice.subtitle.takeIf { s -> s.isNotBlank() },
            )
        }
    }
}

/** A sketch of [kind]'s ruling on [colour], to pick by. */
@Composable
private fun PaperPicture(kind: PaperKind, colour: Int, modifier: Modifier) {
    Canvas(modifier.background(Color(colour))) { drawPaper(kind, colour) }
}

private fun DrawScope.drawPaper(kind: PaperKind, colour: Int) {
    val dark = NotebookCoverArt.luminance(colour) < 0.4f
    val ink = if (dark) Color.White.copy(alpha = 0.28f) else Color(0xFF8C8C96).copy(alpha = 0.45f)
    val accent = if (dark) Color.White.copy(alpha = 0.45f) else Color(0xFF8E4A6B).copy(alpha = 0.55f)
    val w = size.width
    val h = size.height
    val mm = h / 210f
    val line = (0.6f * density).coerceAtLeast(1f)
    fun rules(left: Float, right: Float, top: Float, bottom: Float, gap: Float) {
        var y = top + gap
        while (y < bottom) { drawLine(ink, Offset(left, y), Offset(right, y), line); y += gap }
    }
    when (kind) {
        PaperKind.BLANK -> Unit
        PaperKind.LINED, PaperKind.WIDE, PaperKind.NARROW -> rules(w * 0.08f, w * 0.92f, h * 0.06f, h * 0.96f, (kind.spacingMm ?: 8.0).toFloat() * mm)
        PaperKind.DOTS -> {
            val g = 5f * mm * 1.6f
            var y = g
            while (y < h) { var x = g; while (x < w) { drawCircle(ink, line * 0.9f, Offset(x, y)); x += g }; y += g }
        }
        PaperKind.GRID -> {
            val g = 5f * mm * 1.6f
            var y = g
            while (y < h) { drawLine(ink, Offset(0f, y), Offset(w, y), line * 0.8f); y += g }
            var x = g
            while (x < w) { drawLine(ink, Offset(x, 0f), Offset(x, h), line * 0.8f); x += g }
        }
        PaperKind.TWO_LINED, PaperKind.TWO_WIDE, PaperKind.THREE_LINED, PaperKind.THREE_WIDE -> {
            val n = if (kind.group == PaperGroup.TWO) 2 else 3
            val left = w * 0.06f
            val right = w * 0.94f
            val col = (right - left) / n
            for (i in 0 until n) rules(left + col * i + w * 0.02f, left + col * (i + 1) - w * 0.02f, h * 0.06f, h * 0.95f, (kind.spacingMm ?: 8.0).toFloat() * mm)
            for (i in 1 until n) drawLine(accent, Offset(left + col * i, h * 0.07f), Offset(left + col * i, h * 0.95f), line)
        }
        PaperKind.CORNELL -> {
            drawLine(accent, Offset(0f, h * 0.1f), Offset(w, h * 0.1f), line * 1.4f)
            drawLine(accent, Offset(w * 0.3f, h * 0.1f), Offset(w * 0.3f, h * 0.76f), line * 1.4f)
            drawLine(accent, Offset(0f, h * 0.76f), Offset(w, h * 0.76f), line * 1.4f)
            rules(w * 0.3f, w, h * 0.1f, h * 0.76f, 8f * mm)
            rules(0f, w, h * 0.76f, h, 8f * mm)
        }
        PaperKind.DAILY -> {
            drawLine(accent, Offset(w * 0.06f, h * 0.1f), Offset(w * 0.94f, h * 0.1f), line * 1.4f)
            drawLine(ink, Offset(w * 0.18f, h * 0.13f), Offset(w * 0.18f, h * 0.94f), line)
            rules(w * 0.06f, w * 0.55f, h * 0.12f, h * 0.94f, 7f * mm)
            drawRoundRect(ink, Offset(w * 0.6f, h * 0.13f), androidx.compose.ui.geometry.Size(w * 0.34f, h * 0.38f), style = Stroke(line))
            drawRoundRect(ink, Offset(w * 0.6f, h * 0.55f), androidx.compose.ui.geometry.Size(w * 0.34f, h * 0.39f), style = Stroke(line))
        }
        PaperKind.WEEKLY -> {
            val bw = w * 0.42f
            val bh = h * 0.205f
            for (j in 0 until 4) for (i in 0 until 2) {
                drawRoundRect(ink, Offset(w * 0.06f + i * (bw + w * 0.04f), h * 0.06f + j * (bh + h * 0.02f)), androidx.compose.ui.geometry.Size(bw, bh), style = Stroke(line))
            }
        }
        PaperKind.TODO -> {
            val g = 9f * mm
            var y = h * 0.08f + g
            while (y < h * 0.95f) {
                drawRect(ink, Offset(w * 0.08f, y - g * 0.62f), androidx.compose.ui.geometry.Size(g * 0.5f, g * 0.5f), style = Stroke(line))
                drawLine(ink, Offset(w * 0.08f + g * 0.75f, y), Offset(w * 0.92f, y), line)
                y += g
            }
        }
    }
}
