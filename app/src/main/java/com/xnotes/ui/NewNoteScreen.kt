package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.xnotes.R
import com.xnotes.core.model.Document
import com.xnotes.core.model.Orientation
import com.xnotes.core.model.PageSize
import com.xnotes.core.model.PageStyle
import com.xnotes.core.model.PageTemplates
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TemplateSettings
import com.xnotes.core.model.withTemplate
import com.xnotes.core.template.ParamType
import com.xnotes.core.template.Template
import com.xnotes.core.template.TemplateKind
import com.xnotes.platform.TemplateLibrary
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/**
 * The dialog's own window, made to behave like the activity's: the system bars hidden when the app
 * hides them, and no resizing when the keyboard comes and goes, so neither flashes a bar or jumps.
 */
@Composable
internal fun MatchActivityWindow() {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            @Suppress("DEPRECATION")
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            var c: android.content.Context? = context
            while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
            val host = (c as? android.app.Activity)?.window?.decorView
            val barsHidden = host?.let { ViewCompat.getRootWindowInsets(it)?.isVisible(WindowInsetsCompat.Type.statusBars()) == false } ?: false
            if (barsHidden) {
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    hide(WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        }
        onDispose { }
    }
}

/** Which sheet the screen is styling. */
private enum class Face { PAGES, COVER }

/** New notes are made at the default resolution, so lengths turn into px at it. */
private const val DPI = PageSize.DEFAULT_DPI

/** A length in mm as it is typed: no ".0" on a whole number. */
private fun mmText(v: Double): String =
    if (v == Math.floor(v)) v.toInt().toString() else String.format(java.util.Locale.ROOT, "%.1f", v)

/** The screen's cover part alone, for a note that exists: its page size, its cover's style if any, and where the choice goes. */
internal class CoverEdit(val pageMm: Pair<Double, Double>, val current: PageStyle?, val onDone: (PageStyle) -> Unit)

/** Book Cloth's colour parameter, which the cover's colour dots set. */
private const val CLOTH = "cloth"

/**
 * New notebook, on the [CreatePage] New planner and New journal have too. The first card shows the
 * cover and the pages (a tap picks which one to style), the name and the cover's colour; under it
 * the pages' size, their orientation, how many and Customize, whose colours and settings open where the first
 * card stays in view; then the templates: Cover or Pages, a filter by tag, and an add menu that
 * imports a template, makes one from an image or opens Generate using AI ([AiTemplateTab]). Nothing
 * is written until Create. Given a [coverEdit], it is that note's cover picker instead: the cover
 * alone, and Done.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewNoteScreen(
    editor: Editor,
    initialName: String,
    error: String?,
    busy: Boolean,
    onImportTemplate: () -> Unit,
    onTemplateFromImage: (TemplateKind) -> Unit,
    onCreate: (String, Editor.NewNoteSetup) -> Unit,
    onClose: () -> Unit,
    coverEdit: CoverEdit? = null,
) {
    TaskWindow(onClose) {
        val palette = LocalPalette.current
        val panel = panelColors()
        val text = palette.text.toComposeColor()
        val dim = palette.textDim.toComposeColor()
        val accent = palette.accent.toComposeColor()
        val prefs = editor.preferences

        var name by remember { mutableStateOf(TextFieldValue(initialName, TextRange(initialName.length))) }
        val focusManager = LocalFocusManager.current
        var size by remember { mutableStateOf(prefs.defaultPageSize) }
        var orientation by remember { mutableStateOf(prefs.defaultPageOrientation) }
        var customW by remember { mutableStateOf(mmText(prefs.customPageWidthMm)) }
        var customH by remember { mutableStateOf(mmText(prefs.customPageHeightMm)) }
        var style by remember { mutableStateOf(editor.newNoteStyle) }
        // Each page template keeps what was set on it while the screen is open, as each cover design does.
        val pageTweaks = remember { HashMap<String, TemplateSettings>() }
        val version = TemplateLibraryUi.version
        val all = remember(version) { TemplateLibrary.all() }
        val pages = remember(all) { all.filter { it.template.kind == TemplateKind.PAGE } }
        val covers = remember(all) { all.filter { it.template.kind == TemplateKind.COVER } }
        val coverOnly = coverEdit != null
        // Efnotes: a new notebook starts bound in cloth, the first of the covers; No cover takes it off.
        var coverOn by remember { mutableStateOf(true) }
        var pageCount by remember { mutableStateOf(Document.DEFAULT_NOTEBOOK_PAGES) }
        val firstCover = covers.minByOrNull { templatePlace(it.template) }?.key
        var coverStyle by remember { mutableStateOf(coverEdit?.current ?: PageStyle(template = firstCover)) }
        // Opened before the covers were read, just after the app started: it is put on as soon as they are.
        LaunchedEffect(firstCover) { if (coverStyle.template == null && firstCover != null) coverStyle = PageStyle(template = firstCover) }
        var face by remember { mutableStateOf(if (coverOnly) Face.COVER else Face.PAGES) }
        // Generate using AI takes the templates' place; the first card keeps showing the face it styles.
        var aiOpen by remember { mutableStateOf(false) }
        var customOpen by remember { mutableStateOf(false) }
        var tag by remember { mutableStateOf<String?>(null) }

        // A template the library gains while this is open was imported from here: select it.
        var handled by remember { mutableStateOf(editor.adoptedTemplate) }
        val adopted = editor.adoptedTemplate
        LaunchedEffect(adopted, all) {
            if (adopted == null || adopted == handled) return@LaunchedEffect
            val e = all.firstOrNull { it.key == adopted } ?: return@LaunchedEffect
            handled = adopted
            when {
                e.template.kind == TemplateKind.COVER -> {
                    coverStyle = PageStyle(template = e.key)
                    coverOn = true
                    face = Face.COVER
                    aiOpen = false
                }
                // The cover picker of an open note has no pages to put it on; it just joins the library.
                !coverOnly -> {
                    style = style.withTemplate(e.key, PageTemplates.NONE, pageTweaks)
                    face = Face.PAGES
                    aiOpen = false
                }
            }
        }

        val custom = size == PageSize.CUSTOM
        val range = PageSize.CUSTOM_MIN_MM..PageSize.CUSTOM_MAX_MM
        val cw = customW.toDoubleOrNull()?.takeIf { it in range }
        val ch = customH.toDoubleOrNull()?.takeIf { it in range }
        val pageMm = when {
            coverEdit != null -> coverEdit.pageMm
            custom -> (cw ?: prefs.customPageWidthMm) to (ch ?: prefs.customPageHeightMm)
            orientation == Orientation.PORTRAIT -> size.shortMm to size.longMm
            else -> size.longMm to size.shortMm
        }
        val portrait = pageMm.first <= pageMm.second
        val sizeOk = !custom || (cw != null && ch != null)
        val canCreate = !busy && sizeOk

        val look = TemplateLook.of(style, null, palette.paper)
        // A cover draws in its own colours, on the pages' paper unless it has its own.
        val coverPaper = coverStyle.pageColor ?: look.paper
        val pageKey = style.template ?: PageTemplates.NONE
        val pageT = pages.firstOrNull { it.key == pageKey }?.template
        val coverKey = coverStyle.template
        val coverT = covers.firstOrNull { it.key == coverKey }?.template
        val hasCover = coverOn && coverT != null
        val canCustomize = face == Face.PAGES || hasCover
        LaunchedEffect(canCustomize) { if (!canCustomize) customOpen = false }
        val faceTitle = when {
            face == Face.PAGES -> pageT?.let { templateName(it) } ?: stringResource(R.string.plain_paper)
            hasCover -> templateName(coverT!!)
            else -> stringResource(R.string.no_cover)
        }

        fun create() {
            if (coverEdit != null) {
                if (hasCover) coverEdit.onDone(coverStyle)
                return
            }
            if (!canCreate) return
            onCreate(name.text, Editor.NewNoteSetup(pageMm.first, pageMm.second, style, coverStyle.takeIf { hasCover }, pageCount))
        }

        fun setOrientation(o: Orientation) {
            if (custom && (o == Orientation.PORTRAIT) != portrait) {
                val w = customW
                customW = customH
                customH = w
            }
            orientation = o
        }

        fun pickPage(key: String) {
            style = style.withTemplate(key, PageTemplates.NONE, pageTweaks)
            face = Face.PAGES
        }

        // Each design keeps what was set on it while the screen is open, so trying another loses nothing.
        val coverTweaks = remember { HashMap<String, PageStyle>() }
        fun wearCover(key: String) {
            if (coverKey != key) {
                coverKey?.let { coverTweaks[it] = coverStyle }
                coverStyle = coverTweaks[key] ?: PageStyle(template = key)
            }
            coverOn = true
        }

        // The colour dots dye the cover in hand when it is of cloth, and put the cloth one on when it is not.
        val clothOwn = coverT?.param(CLOTH)?.takeIf { hasCover && it.type == ParamType.COLOR }
        val clothKey = if (clothOwn != null) coverKey else covers.firstOrNull { it.template.id == CLOTH_COVER }?.key
        val dyed = clothOwn?.let { coverStyle.colors?.get(CLOTH) ?: it.defaultColor }
        fun dye(c: Rgba) {
            wearCover(clothKey ?: return)
            coverStyle = coverStyle.copy(colors = (coverStyle.colors ?: emptyMap()) + (CLOTH to c))
        }

        // [t] drawn with [own] settings on [paper]. A [tile] shows the ruling plainly; [keep] holds on to the picture.
        @Composable
        fun Thumb(t: Template?, key: String, own: TemplateSettings, paper: Rgba, w: Dp, h: Dp, keep: Boolean, tile: Boolean = keep) {
            Box(Modifier.size(w, h).background(paper.toComposeColor())) {
                if (t != null) {
                    val d = TemplateDrawing.of(t, own, null, paper, DPI)
                    val spec = if (tile) {
                        TemplateThumbs.spec(key, pageMm, d, thumbPx(w))
                    } else {
                        TemplateThumbs.Spec(key, pageMm, d.look.ink, d.look.accent, paper, d.values.numbers, d.values.colors, thumbPx(w))
                    }
                    val bmp = rememberTemplateThumb(t, spec, keep)
                    // A picture drawn just now fades in; one drawn before shows at once.
                    val shown by animateFloatAsState(if (bmp != null) 1f else 0f, tween(180), label = "thumb")
                    // Cropping, not fitting: a pixel of rounding between the bitmap and its box never shows as a band.
                    if (bmp != null) Image(bmp, contentDescription = templateName(t), Modifier.size(w, h), contentScale = ContentScale.Crop, alpha = shown)
                }
            }
        }

        // A tile shows its template as set here; the picked one is drawn afresh, so a slider drag never fills the cache.
        @Composable
        fun PageThumb(e: TemplateLibrary.Entry, w: Dp, h: Dp) {
            val picked = e.key == pageKey
            Thumb(e.template, e.key, if (picked) style.settings else pageTweaks[e.key] ?: TemplateSettings(), look.paper, w, h, keep = !picked, tile = true)
        }

        @Composable
        fun CoverThumb(e: TemplateLibrary.Entry, w: Dp, h: Dp) {
            val picked = hasCover && e.key == coverKey
            val set = if (picked) coverStyle else coverTweaks[e.key]
            Thumb(e.template, e.key, set?.settings ?: TemplateSettings(), set?.pageColor ?: look.paper, w, h, keep = !picked, tile = true)
        }

        @Composable
        fun MmField(value: String, label: String, onChange: (String) -> Unit) {
            val ok = value.toDoubleOrNull()?.let { it in range } == true
            var focused by remember { mutableStateOf(false) }
            val shape = MaterialTheme.shapes.small
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = text, fontSize = 14.sp, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier
                    .width(72.dp)
                    .height(36.dp)
                    .semantics { contentDescription = label }
                    .typesHere(label)
                    .onFocusChanged { focused = it.isFocused }
                    .background(panelColors().well, shape)
                    .then(
                        when {
                            !ok -> Modifier.border(1.dp, palette.danger.toComposeColor(), shape)
                            focused -> Modifier.border(2.dp, accent, shape)
                            else -> Modifier.border(1.dp, palette.border.toComposeColor(), shape)
                        },
                    )
                    .padding(vertical = 8.dp),
            )
        }

        @Composable
        fun mmLabel(w: Double, h: Double) = stringResource(R.string.page_size_mm, mmText(w.roundToInt().toDouble()), mmText(h.roundToInt().toDouble()))

        @Composable
        fun SizeRow() = MenuRow(stringResource(R.string.create_paper_size)) {
            Box {
                var open by remember { mutableStateOf(false) }
                RowButton(role = Role.DropdownList, onClick = { open = true }) { ink ->
                    Text(pageSizeLabel(size), color = ink, fontSize = 14.sp)
                    if (!custom) Text(mmLabel(pageMm.first, pageMm.second), color = dim, fontSize = 13.sp)
                    Icon(XnotesIcons.chevronDown, null, tint = dim, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    for (s in PageSize.entries.filter { it != PageSize.CUSTOM } + PageSize.CUSTOM) {
                        val dims = if (s == PageSize.CUSTOM) "" else if (portrait) mmLabel(s.shortMm, s.longMm) else mmLabel(s.longMm, s.shortMm)
                        ChoiceMenuItem(s == size, onClick = {
                            if (s == PageSize.CUSTOM && !custom) {
                                customW = mmText(pageMm.first)
                                customH = mmText(pageMm.second)
                            }
                            size = s
                            open = false
                        }) { fg ->
                            Row(Modifier.widthIn(min = 220.dp)) {
                                Text(pageSizeLabel(s), color = fg, modifier = Modifier.weight(1f))
                                Text(dims, color = if (s == size) fg else dim)
                            }
                        }
                    }
                }
            }
        }

        @Composable
        fun CustomRow() = Column {
            MenuRow(pageSizeLabel(PageSize.CUSTOM)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MmField(customW, stringResource(R.string.width_mm)) { customW = it }
                    Text("×", color = dim, fontSize = 13.sp)
                    MmField(customH, stringResource(R.string.height_mm)) { customH = it }
                    Text("mm", color = dim, fontSize = 13.sp)
                }
            }
            // Create waits for a size that fits; this says why.
            if (!sizeOk) {
                Text(
                    stringResource(R.string.custom_size_range, mmText(range.start), mmText(range.endInclusive)),
                    color = palette.danger.toComposeColor(), fontSize = 12.sp, modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                )
            }
        }

        @Composable
        fun CustomizeRow() = MenuRow(stringResource(if (face == Face.PAGES) R.string.create_page_look else R.string.create_cover_look)) {
            RowButton(open = customOpen, enabled = canCustomize, onClick = { customOpen = true }) { ink ->
                Icon(XnotesIcons.sliders, null, tint = if (canCustomize && !customOpen) accent else ink, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.customize), color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }

        @Composable
        fun Hero(layout: CreateLayout) {
            val aspect = (pageMm.second / pageMm.first).toFloat()
            var w = layout.sheetW
            var h = w * aspect
            if (h > layout.sheetH) {
                h = layout.sheetH
                w = h / aspect
            }
            HeroCard(
                layout.roomy,
                sheets = {
                    HeroSheet(layout, stringResource(if (hasCover) R.string.cover else R.string.add_cover), face == Face.COVER, {
                        face = Face.COVER
                        aiOpen = false
                        if (!coverOn && coverT != null) coverOn = true
                    }) {
                        if (hasCover) BookCover(w, h) { Thumb(coverT, coverKey!!, coverStyle.settings, coverPaper, w, h, keep = false) }
                        else NoCover(w, h)
                    }
                    if (!coverOnly) {
                        HeroSheet(layout, stringResource(R.string.create_page), face == Face.PAGES, { face = Face.PAGES; aiOpen = false }) {
                            PageStack(w, h, look.paper) { pw, ph -> Thumb(pageT, pageKey, style.settings, look.paper, pw, ph, keep = false) }
                        }
                    }
                },
                fields = {
                    if (!coverOnly) NameField(name, initialName, error) { name = it }
                    if (clothKey != null) CoverColours(dyed) { dye(it) }
                    if (coverOnly) {
                        HeroNote(faceTitle, "")
                    } else {
                        val shape = stringResource(if (portrait) R.string.orientation_portrait else R.string.orientation_landscape)
                        HeroNote(pageSizeLabel(size), shape + " · " + (pageT?.let { templateName(it) } ?: stringResource(R.string.plain_paper)))
                    }
                },
            )
        }

        // The tags at least two page templates share, most shared first.
        val tags = remember(pages) {
            pages.flatMap { it.template.tags }.groupingBy { it }.eachCount().filter { it.value >= 2 }
                .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }
        }

        // Which page templates to show; the covers are too few to need it.
        @Composable
        fun TagFilter() {
            if (face != Face.PAGES || tags.isEmpty()) return
            Box {
                var open by remember { mutableStateOf(false) }
                Row(
                    Modifier
                        .height(40.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(cardFill())
                        .clickable(role = Role.DropdownList) { open = true }
                        .padding(start = 14.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(tag?.let { tagName(it) } ?: stringResource(R.string.tag_all), color = text, fontSize = 13.sp, maxLines = 1)
                    Icon(XnotesIcons.chevronDown, null, tint = dim, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    ChoiceMenuItem(tag == null, onClick = { tag = null; open = false }) { fg -> Text(stringResource(R.string.all_templates), color = fg) }
                    for (t in tags) ChoiceMenuItem(tag == t, onClick = { tag = t; open = false }) { fg -> Text(tagName(t), color = fg) }
                }
            }
        }

        @Composable
        fun Tools(layout: CreateLayout) {
            // The cover picker of an open note styles its cover alone, so it has no Pages to switch to.
            val named = coverOnly || layout.split || layout.roomy
            SectionTools(if (named) stringResource(R.string.caption_template) else null) {
                // Before the switch, so the switch stays put when the covers show without it.
                if (named) TagFilter()
                if (!coverOnly) {
                    Box(Modifier.width(if (named) 184.dp else 168.dp)) {
                        PanelSegmented(
                            // In the first card's order.
                            listOf(stringResource(R.string.cover), stringResource(R.string.pages)),
                            if (face == Face.COVER) 0 else 1,
                            { face = if (it == 0) Face.COVER else Face.PAGES },
                            height = 34.dp,
                            sunken = false,
                        )
                    }
                }
                if (!named) Spacer(Modifier.weight(1f))
                if (!named) TagFilter()
                Box {
                    var open by remember { mutableStateOf(false) }
                    HeaderButton(XnotesIcons.plus, stringResource(R.string.add_template), Modifier.background(cardFill(), CircleShape)) { open = true }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        val kind = if (face == Face.COVER) TemplateKind.COVER else TemplateKind.PAGE
                        MenuItem(stringResource(R.string.import_template_file), XnotesIcons.importDoc) { open = false; onImportTemplate() }
                        MenuItem(stringResource(if (kind == TemplateKind.COVER) R.string.cover_from_image else R.string.page_from_image), XnotesIcons.image) {
                            open = false
                            onTemplateFromImage(kind)
                        }
                        MenuItem(stringResource(R.string.tab_generate_ai), XnotesIcons.magicWand) { open = false; aiOpen = true }
                    }
                }
            }
        }

        @Composable
        fun AiHeader() {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeaderButton(XnotesIcons.prev, stringResource(R.string.back), Modifier.background(cardFill(), CircleShape)) { aiOpen = false }
                Text(stringResource(R.string.tab_generate_ai), color = text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
        }

        // The templates to pick from: none, the app's own in the order they are used most, then the imported.
        val imports = stringResource(R.string.templates_imported)
        val groups = if (face == Face.PAGES) {
            fun shown(e: TemplateLibrary.Entry) = tag == null || tag in e.template.tags
            val (theirs, ours) = pages.filter { shown(it) }.partition { it.source == TemplateLibrary.Source.IMPORTED }
            val plain = PageTile("none", stringResource(R.string.plain_paper), on = pageKey == PageTemplates.NONE, onClick = { pickPage(PageTemplates.NONE) }) { w, h ->
                Thumb(null, PageTemplates.NONE, TemplateSettings(), look.paper, w, h, keep = true)
            }
            listOf(
                TileGroup(null, listOfNotNull(plain.takeIf { tag == null }) + ours.sortedBy { templatePlace(it.template) }.map { e ->
                    PageTile(e.key, templateName(e.template), on = pageKey == e.key, onClick = { pickPage(e.key) }) { w, h -> PageThumb(e, w, h) }
                }),
                TileGroup(imports, theirs.map { e ->
                    PageTile(e.key, templateName(e.template), on = pageKey == e.key, onClick = { pickPage(e.key) }, onRemove = {
                        editor.removeTemplate(e.key)
                        if (pageKey == e.key) pickPage(PageTemplates.NONE)
                    }) { w, h -> PageThumb(e, w, h) }
                }),
            )
        } else {
            val (theirs, ours) = covers.partition { it.source == TemplateLibrary.Source.IMPORTED }
            // None is the note without a cover, drawn as the empty frame the first card shows; picking a design turns one
            // on. A cover being changed has no None here: the pages panel's Remove cover does that.
            val none = PageTile("none", stringResource(R.string.no_cover), on = !hasCover, framed = false, onClick = { coverOn = false; face = Face.COVER }) { w, h -> Dashed(w, h) }
            listOf(
                TileGroup(null, listOfNotNull(none.takeIf { !coverOnly }) + ours.sortedBy { templatePlace(it.template) }.map { e ->
                    PageTile(e.key, templateName(e.template), on = hasCover && coverKey == e.key, onClick = { wearCover(e.key) }) { w, h -> CoverThumb(e, w, h) }
                }),
                TileGroup(imports, theirs.map { e ->
                    PageTile(e.key, templateName(e.template), on = hasCover && coverKey == e.key, onClick = { wearCover(e.key) }, onRemove = {
                        editor.removeTemplate(e.key)
                        if (coverKey == e.key) coverOn = false
                    }) { w, h -> CoverThumb(e, w, h) }
                }),
            )
        }

        // Customize: the picked face's name with Reset once it differs from how the screen began, then its cards.
        @Composable
        fun CustomizeContent() {
            val start = if (face == Face.PAGES) editor.newNoteStyle.withTemplate(style.template, PageTemplates.NONE) else PageStyle(template = coverStyle.template)
            val changed = if (face == Face.PAGES) style != start else hasCover && coverStyle != start
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(faceTitle, color = text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
                if (changed) PanelChip(stringResource(R.string.reset)) { if (face == Face.PAGES) style = start else coverStyle = start }
            }
            val about = (if (face == Face.PAGES) pageT else coverT?.takeIf { hasCover })?.let { templateAbout(it) }
            if (!about.isNullOrBlank()) {
                Text(about, color = dim, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp))
            }
            // The screen is a window of its own, so there is no note under it to sample a colour from.
            CompositionLocalProvider(LocalEyedropper provides false) {
                if (face == Face.PAGES) {
                    TemplateCards(pageT, style, null, look, DPI, editor, withPaper = true, withInk = true) { style = it }
                } else if (hasCover) {
                    TemplateCards(coverT, coverStyle, null, TemplateLook.of(coverStyle, null, look.paper), DPI, editor, withPaper = false, withInk = false) { coverStyle = it }
                }
            }
        }

        // Messages show here while the screen is open: the main screen's snackbar would sit beneath it.
        val snackbar = remember { SnackbarHostState() }
        DisposableEffect(editor) {
            editor.messageHosts++
            onDispose { editor.messageHosts-- }
        }
        LaunchedEffect(editor.message) { editor.showMessage(snackbar) }

        // Back steps out of Generate using AI before it leaves the screen.
        BackHandler(enabled = aiOpen && !customOpen) { aiOpen = false }

        val list = rememberLazyListState()
        CreatePage(
            title = stringResource(if (!coverOnly) R.string.new_note_menu else if (coverEdit?.current == null) R.string.add_cover else R.string.change_cover_title),
            onClose = onClose,
            action = {
                // While the note is written the button spins; create() ignores another tap.
                BarButton(
                    stringResource(if (coverOnly) R.string.done else R.string.create), XnotesIcons.check,
                    enabled = if (coverOnly) hasCover else sizeOk, busy = busy,
                ) { create() }
            },
            list = list,
            over = { layout ->
                // With the templates in a column of their own, the first time a face shows, its picked one comes into view.
                val revealed = remember { HashSet<Face>() }
                LaunchedEffect(layout.split, face) {
                    if (!layout.split || !revealed.add(face)) return@LaunchedEffect
                    val index = 1 + (tileRowOf(layout.columns, groups) ?: return@LaunchedEffect)
                    val info = snapshotFlow { list.layoutInfo }.first { it.totalItemsCount > index }
                    val seen = info.visibleItemsInfo.firstOrNull { it.index == index }
                    if (seen == null || seen.offset + seen.size > info.viewportEndOffset) {
                        list.scrollToItem(index)
                        list.scrollBy(-info.viewportSize.height / 3f)
                    }
                }
                // Customize shows each change on the first card, so that comes back into view for it.
                LaunchedEffect(customOpen) { if (customOpen && !layout.split) list.animateScrollToItem(0) }
                if (customOpen) {
                    CompositionLocalProvider(LocalOnDesk provides false) {
                        // Beside the first card on a screen lying flat; a tap elsewhere or Back puts it away.
                        if (layout.split) {
                            BackHandler { customOpen = false }
                            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { customOpen = false } })
                            val shape = MaterialTheme.shapes.large
                            val top = SCREEN_HEADER + 12.dp
                            ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
                                Column(
                                    Modifier
                                        .padding(start = layout.gutter + CREATE_PANE + layout.gutter, top = top)
                                        .width(PANEL_WIDTH + 24.dp)
                                        .heightIn(max = layout.height - top - 16.dp)
                                        .shadow(6.dp, shape)
                                        .background(panel.sheet, shape)
                                        .border(1.dp, palette.border.toComposeColor(), shape)
                                        .clip(shape)
                                        .pointerInput(Unit) { detectTapGestures { } }
                                        .verticalScroll(rememberScrollState())
                                        .padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) { CustomizeContent() }
                            }
                        } else {
                            // Otherwise it rises from the bottom only as far as the first card, which stays in view above it, hardly dimmed.
                            ModalBottomSheet(
                                onDismissRequest = { customOpen = false },
                                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                                shape = MaterialTheme.shapes.large.copy(bottomStart = CornerSize(0), bottomEnd = CornerSize(0)),
                                containerColor = panel.sheet,
                                scrimColor = Color.Black.copy(alpha = 0.12f),
                                dragHandle = { BottomSheetDefaults.DragHandle(color = dim.copy(alpha = 0.4f)) },
                            ) {
                                ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = layout.height * 0.6f)
                                            .verticalScroll(rememberScrollState())
                                            .padding(start = 12.dp, end = 12.dp, bottom = 24.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) { CustomizeContent() }
                                }
                            }
                        }
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            },
            hero = { layout -> Hero(layout) },
            options = {
                PrefCaption(stringResource(if (coverOnly) R.string.cover else R.string.create_page))
                MenuCard(buildList<MenuGroup> {
                    if (!coverOnly) {
                        add { SizeRow() }
                        if (custom) add { CustomRow() }
                        add {
                            ChoiceRow(
                                stringResource(R.string.create_orientation),
                                listOf(stringResource(R.string.orientation_portrait), stringResource(R.string.orientation_landscape)), if (portrait) 0 else 1,
                            ) { setOrientation(if (it == 0) Orientation.PORTRAIT else Orientation.LANDSCAPE) }
                        }
                        add { CountRow(stringResource(R.string.create_page_count), pageCount, 1..Document.MAX_NEW_PAGES, Document::newPages) { pageCount = it } }
                    }
                    add { CustomizeRow() }
                })
            },
        ) { layout ->
            if (aiOpen) {
                item("ai-head") { AiHeader() }
                item("ai") { AiTemplateTab(coverOnly, wide = layout.split || layout.roomy, onImport = onImportTemplate, modifier = Modifier.padding(top = 12.dp)) }
            } else {
                item("tools") { Tools(layout) }
                tileCard(layout.columns, (pageMm.first / pageMm.second).toFloat(), groups)
            }
        }
    }
}
