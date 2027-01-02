package com.xnotes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.CoverArt
import com.xnotes.core.model.CoverChange
import com.xnotes.core.model.PageStyle
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TemplateSettings
import com.xnotes.core.template.ParamType
import com.xnotes.core.template.TemplateKind
import com.xnotes.platform.CoverMaker
import com.xnotes.platform.TemplateLibrary
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.picture
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What stands on a note's front, for [CoverScreen] to start from. */
internal class NoteFront(
    /** Its first page's size in mm, which a cover takes. */
    val pageMm: Pair<Double, Double>,
    /** The design it wears, null without a cover or with a cover that is no design. */
    val style: PageStyle?,
    /** Its cover as it is, when that is none of the library's designs. */
    val now: ImageBitmap?,
    /** What its cover is made of, when it was made in the app. */
    val art: CoverArt?,
    /** The cover a ready-made planner was made with. */
    val madeWith: ImageBitmap?,
    val wearsOwn: Boolean,
    /** Whether anything is written or stuck on its cover, which goes with it when that is taken away. */
    val written: Boolean,
)

/** What the note would wear. */
private sealed class Worn {
    data class Design(val style: PageStyle) : Worn()

    /** The cover it was made with. */
    data object Own : Worn()

    /** The cover it has, a design the library does not hold. */
    data object Kept : Worn()

    data object None : Worn()
}

/**
 * Edit cover, on the [CreatePage] New notebook has: the book and its name; whether its cover is one of the ready-made
 * ones, a planner's own the first, or cloth with a pattern or photos on it made here with a [CoverKit]; and under that what
 * the chosen kind is set with. Nothing changes until Done hands [onDone] the choice, and the window goes once that says it is done.
 * [front] is null while the note is read, when [picture], the book as the library shows it, stands for it.
 */
@Composable
internal fun CoverScreen(
    editor: Editor,
    name: String,
    picture: ImageBitmap?,
    front: NoteFront?,
    onDone: suspend (CoverChange) -> Boolean,
    onClose: () -> Unit,
) {
    var busy by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val failed = stringResource(R.string.err_change_cover)
    TaskWindow(onClose, closeEnabled = !busy, inParts = true) { close ->
        LaunchedEffect(finished) { if (finished) close() }
        val palette = LocalPalette.current
        val version = TemplateLibraryUi.version
        val covers = remember(version) { TemplateLibrary.all().filter { it.template.kind == TemplateKind.COVER } }
        val start = remember(front) {
            when {
                front == null -> Worn.Kept
                front.wearsOwn -> Worn.Own
                // Made here, it is the kit's; a ready-made one in its place starts as the first there is.
                front.art != null -> covers.minByOrNull { templatePlace(it.template) }?.let { Worn.Design(PageStyle(template = it.key)) } ?: Worn.None
                front.now != null -> Worn.Kept
                front.style != null -> Worn.Design(front.style)
                else -> Worn.None
            }
        }
        var worn by remember(start) { mutableStateOf<Worn>(start) }
        val kit = rememberCoverKit(front?.art)
        // A cover with something written on it has its name there already: printing it as well would lay one over the other.
        val named = front?.written == true
        var title by remember(kit, named) { mutableStateOf(TextFieldValue(kit.start?.title ?: if (named) "" else name)) }
        if (kit.title != title.text) kit.title = title.text
        val made = kit.made
        var sticking by remember { mutableStateOf(false) }
        LaunchedEffect(kit.kind) { if (kit.kind == CoverWay.READY) sticking = false }
        var labelOpen by remember { mutableStateOf(false) }
        var asking by remember { mutableStateOf(false) }
        val pageMm = front?.pageMm ?: (210.0 to 297.0)
        val ready = front != null && !busy

        val style = (worn as? Worn.Design)?.style
        val design = style?.template?.let { key -> covers.firstOrNull { it.key == key } }
        val paper = style?.pageColor ?: palette.paper

        // Each design keeps what was set on it while the window is open, so trying another loses nothing.
        val tweaks = remember { HashMap<String, PageStyle>() }
        fun wear(key: String) {
            if (!ready || style?.template == key) return
            style?.let { s -> s.template?.let { tweaks[it] = s } }
            worn = Worn.Design(tweaks[key] ?: PageStyle(template = key))
        }

        // The colour dots dye the cover in hand when it is of cloth, and put the cloth one on when it is not.
        val cloth = design?.template?.param(CLOTH_DYE)?.takeIf { it.type == ParamType.COLOR }
        val clothKey = if (cloth != null) design.key else covers.firstOrNull { it.template.id == CLOTH_COVER }?.key
        val dyed = cloth?.let { style.colors?.get(CLOTH_DYE) ?: it.defaultColor }
        fun dye(c: Rgba) {
            wear(clothKey ?: return)
            val s = (worn as? Worn.Design)?.style ?: return
            if (ready) worn = Worn.Design(s.copy(colors = (s.colors ?: emptyMap()) + (CLOTH_DYE to c)))
        }

        // Its label stands on a cover as large as its size says, and not at all at nought.
        val shown = design?.template?.param(LABEL_SIZE)?.let { (style.params?.get(LABEL_SIZE) ?: it.default) > 0 } == true
        val labelled = design != null && design.template.params.any { it.name != CLOTH_DYE }
        LaunchedEffect(labelled, made == null) { if (!labelled || made != null) labelOpen = false }

        fun done() {
            val pick = worn
            if (!ready) return
            if (made != null) {
                // The photos are read first; a cover of none would be bare cloth.
                if (made == kit.start) return close()
                busy = true
                scope.launch {
                    val key = withContext(Dispatchers.Default) { runCatching { CoverMaker.make(context.applicationContext, made.copy(title = made.title.trim()), pageMm) }.getOrNull() }
                    val done = key != null && onDone(CoverChange.Wear(PageStyle(template = key)))
                    if (key == null) editor.message = failed
                    busy = false
                    finished = done
                }
                return
            }
            if (pick == start && front?.art == null) return close()
            val change = when (pick) {
                is Worn.Design -> CoverChange.Wear(pick.style)
                Worn.Own -> CoverChange.Own
                Worn.None -> CoverChange.None
                Worn.Kept -> return close()
            }
            busy = true
            scope.launch {
                val done = onDone(change)
                busy = false
                finished = done
            }
        }

        @Composable
        fun Face(w: Dp, h: Dp) {
            val image = when (worn) {
                Worn.Own -> front?.madeWith ?: picture
                Worn.Kept -> front?.now ?: picture
                else -> null
            }
            when {
                made != null -> BookCover(w, h) { MadeCover(made, w, h) }
                worn == Worn.None -> NoCover(w, h)
                design != null -> BookCover(w, h) { TemplateSheet(design.template, design.key, style.settings, paper, pageMm, w, h, keep = false) }
                else -> BookCover(w, h) { Picture(image, w, h) }
            }
        }

        val groups = if (front == null) emptyList() else tiles(front, covers, worn, tweaks, paper = palette.paper, editor, { wear(it) }) { if (ready) worn = it }
        val snackbar = rememberMessages(editor)
        CreatePage(
            title = stringResource(R.string.edit_cover),
            onClose = close,
            action = {
                BarButton(stringResource(R.string.done), enabled = front != null, busy = busy) {
                    if (made == null && worn == Worn.None && start != Worn.None && front?.written == true) asking = true else done()
                }
            },
            over = { layout ->
                if (labelOpen && design != null) CreateCustomize(layout, { labelOpen = false }) {
                    CustomizeTitle(stringResource(R.string.cover_label), null)
                    CompositionLocalProvider(LocalEyedropper provides false) {
                        TemplateCards(design.template, style, null, TemplateLook.of(style, null, paper), CREATE_DPI, editor, withPaper = false, withInk = false, set = CLOTH_DYE) { worn = Worn.Design(it) }
                    }
                }
                if (sticking && made != null) KitStickers(kit, editor, layout) { sticking = false }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            },
            picture = 108.dp,
            hero = {
                val aspect = (pageMm.second / pageMm.first).toFloat()
                HeroCard(under = { PanelText(name, Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp), size = 20f, weight = FontWeight.SemiBold) }) {
                    // With no cover on, the empty frame puts the first one on.
                    val add = covers.minByOrNull { templatePlace(it.template) }?.key?.takeIf { made == null && worn == Worn.None }
                    HeroSheet(164.dp, 230.dp, aspect, onClick = add?.let { key -> { wear(key) } }) { w, h -> Face(w, h) }
                }
                Spacer(Modifier.height(CARD_GAP))
                CoverKinds(kit, enabled = ready) { kind ->
                    kit.lend(dyed)
                    kit.kind = kind
                }
                Spacer(Modifier.height(CARD_GAP))
                val remove: MenuGroup = {
                    ActionLine(stringResource(R.string.remove_cover), enabled = ready && (made != null || worn != Worn.None), danger = true) {
                        kit.kind = CoverWay.READY
                        worn = Worn.None
                    }
                }
                MenuCard(
                    if (made != null) listOf<MenuGroup>(
                        { NameField(title, stringResource(R.string.none), label = stringResource(R.string.cover_title)) { title = it } },
                        { KitColours(kit) },
                        remove,
                    ) else listOf<MenuGroup>(
                        { CoverColours(dyed, stringResource(R.string.colour), any = true, enabled = clothKey != null) { dye(it) } },
                        { DoorLine(stringResource(R.string.cover_label), stringResource(if (shown) R.string.on else R.string.off), enabled = ready && labelled) { labelOpen = true } },
                        remove,
                    ),
                )
            },
            options = {},
        ) { layout ->
            val aspect = (pageMm.first / pageMm.second).toFloat()
            if (made != null) {
                coverKit(kit, editor, layout, aspect) { sticking = true }
            } else {
                item("tools") { PrefCaption(stringResource(R.string.covers)) }
                if (front == null) item("reading") { Reading() }
                tileCard(layout, aspect, groups)
            }
        }

        if (asking) SheetDialog(
            title = stringResource(R.string.remove_cover),
            onDismiss = { asking = false },
            text = stringResource(R.string.remove_written_cover),
            foot = { ConfirmButtons(stringResource(R.string.remove_cover), { asking = false }, ButtonKind.DESTROY) { asking = false; done() } },
        )
    }
}

/** [image] over the whole of the cover, or its paper until there is one. */
@Composable
private fun Picture(image: ImageBitmap?, w: Dp, h: Dp) = Box(Modifier.size(w, h).background(LocalPalette.current.paper.toComposeColor())) {
    if (image != null) Image(image, null, Modifier.size(w, h), contentScale = ContentScale.Crop)
}

/** Shown only by a note that takes a while to read. */
@Composable
private fun Reading() {
    var long by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(400); long = true }
    Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
        if (long) CircularProgressIndicator(color = LocalPalette.current.accent.toComposeColor())
    }
}

/** The setting of a cover that says how large its label is. */
private const val LABEL_SIZE = "labelSize"

/** The covers to pick from: the one the note was made with or has, the app's own, then the imported. */
@Composable
private fun tiles(
    front: NoteFront, covers: List<TemplateLibrary.Entry>, worn: Worn, tweaks: Map<String, PageStyle>, paper: Rgba, editor: Editor,
    wear: (String) -> Unit, put: (Worn) -> Unit,
): List<TileGroup> {
    val style = (worn as? Worn.Design)?.style
    val (theirs, ours) = covers.partition { it.source == TemplateLibrary.Source.IMPORTED }

    fun tile(e: TemplateLibrary.Entry, label: String, onRemove: (() -> Unit)? = null): PageTile {
        val on = style?.template == e.key
        return PageTile(e.key, label, on = on, cover = true, onRemove = onRemove, onClick = { wear(e.key) }) { w, h ->
            // The one in hand is drawn afresh, so a slider drag never fills the cache.
            val set = if (on) style else tweaks[e.key]
            TemplateSheet(e.template, e.key, set?.settings ?: TemplateSettings(), set?.pageColor ?: paper, front.pageMm, w, h, keep = !on, tile = true)
        }
    }

    val own = front.madeWith?.let { picture ->
        PageTile("own", stringResource(R.string.own_cover), on = worn == Worn.Own, cover = true, onClick = { put(Worn.Own) }) { w, h -> Picture(picture, w, h) }
    }
    val kept = front.now?.let { picture ->
        PageTile("kept", stringResource(R.string.current_cover), on = worn == Worn.Kept, cover = true, onClick = { put(Worn.Kept) }) { w, h -> Picture(picture, w, h) }
    }
    return listOf(
        TileGroup(null, listOfNotNull(own, kept) + ours.sortedBy { templatePlace(it.template) }.map { tile(it, templateName(it.template)) }),
        TileGroup(stringResource(R.string.templates_imported), theirs.map { e ->
            tile(e, templateName(e.template)) {
                editor.removeTemplate(e.key)
                if (style?.template == e.key) put(Worn.None)
            }
        }),
    )
}
