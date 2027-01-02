package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.platform.sync.SyncEngine
import com.xnotes.settings.Preferences
import com.xnotes.settings.SwatchRole
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.LocalUiFamily
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.side
import com.xnotes.ui.theme.toComposeColor

/** The pages of the settings. */
internal enum class PrefCategory(@StringRes val title: Int) {
    APPEARANCE(R.string.prefcat_appearance),
    TOOLBAR(R.string.prefcat_toolbar),
    PEN(R.string.prefcat_pen),
    TOUCH(R.string.prefcat_touch),
    NOTES(R.string.prefcat_notes),
    NEW_NOTES(R.string.prefcat_new_notes),
    TEXT(R.string.prefcat_text),
    LOCK(R.string.prefcat_lock),
    HOME(R.string.prefcat_home),
    SYNC(R.string.prefcat_sync),
    DEVICE(R.string.prefcat_device),
    ABOUT(R.string.about),
}

internal val PrefCategory.icon: ImageVector
    get() = when (this) {
        PrefCategory.APPEARANCE -> XnotesIcons.sun
        PrefCategory.TOOLBAR -> XnotesIcons.toolbarPrefs
        PrefCategory.PEN -> XnotesIcons.stylus
        PrefCategory.TOUCH -> XnotesIcons.touch
        PrefCategory.NOTES -> XnotesIcons.bookOpen
        PrefCategory.NEW_NOTES -> XnotesIcons.filePlus
        PrefCategory.TEXT -> XnotesIcons.textCode
        PrefCategory.LOCK -> XnotesIcons.lock
        PrefCategory.HOME -> XnotesIcons.folder
        PrefCategory.SYNC -> XnotesIcons.cloud
        PrefCategory.DEVICE -> XnotesIcons.tablet
        PrefCategory.ABOUT -> XnotesIcons.info
    }

/** The list's three parts: how it looks and draws, the notebooks, the files and the device. Google Drive has the account's own row over them. */
private val PREF_PARTS = listOf(
    listOf(PrefCategory.APPEARANCE, PrefCategory.TOOLBAR, PrefCategory.PEN, PrefCategory.TOUCH),
    listOf(PrefCategory.NOTES, PrefCategory.NEW_NOTES, PrefCategory.TEXT, PrefCategory.LOCK),
    listOf(PrefCategory.HOME, PrefCategory.DEVICE, PrefCategory.ABOUT),
)

/** A page a row opens, one level under its category's own. */
internal enum class PrefSub {
    NOTE_TOOLBAR, CANVAS_TOOLBAR, PAPER, PRIVACY, LICENCES,

    /** How things look: the app's icon and its words, the library's ground, the bar, its pens, the colours a pen's menu opens on, and the set of one's own. */
    APP_ICON, UI_FONT, LIBRARY_GROUND, DESK_DECOR, BAR_SKIN, PEN_LOOK, INK_SET, OWN_INKS,

    /** Google Drive's: what has still to move, what waits for an answer, its three lists, and what it did. */
    DRIVE_CHANGES, DRIVE_QUESTIONS, DRIVE_SYNCED, DRIVE_ONLY, DRIVE_IGNORED, DRIVE_LOG,
}

/** The preferences being edited, and how a page reaches the editor and the rest of the pane. */
@Stable
internal class PrefsState(
    val editor: Editor,
    val onImportCodeTheme: () -> Unit,
    val onImportFont: () -> Unit,
    val onBackup: (export: Boolean) -> Unit,
    /** Picks another folder for the library; null where it cannot be done. */
    val onPickRoot: (() -> Unit)?,
    /** What a page opening a note of its own does first. */
    val onLeave: () -> Unit,
    val open: (PrefCategory, PrefSub?) -> Unit,
) {
    var prefs by mutableStateOf(editor.preferences)

    /** Counts the changes; [show] is owed a frame after each, once the page has drawn the choice itself. */
    var changes by mutableIntStateOf(0)
        private set
    private var owesAll = false
    private var owesHome = false

    /** Apply [p] live, the open note refreshed with it. */
    fun update(p: Preferences) {
        prefs = p
        editor.keepPreferences(p)
        owesAll = true
        changes++
    }

    /** Apply [p] where only the chrome and Home read it, leaving the open note alone. */
    fun updateHome(p: Preferences) {
        prefs = p
        editor.keepHomePreferences(p)
        owesHome = true
        changes++
    }

    /** Apply [p] both ways, for a reset that spans the two. */
    fun updateAll(p: Preferences) {
        update(p)
        updateHome(p)
    }

    /**
     * The app's look follows the changes so far. A new colour, mode or corner sets the whole app up afresh, and on
     * the tap itself the choice would light up only after all that; so it is lit first, and this comes the next frame.
     */
    fun show() {
        val all = owesAll
        val home = owesHome
        owesAll = false
        owesHome = false
        if (all) editor.showPreferences()
        if (home) editor.showHomePreferences()
    }
}

/** Has [s] shown a frame after each change, or as the pane leaves. On its own, so a change composes only the page it is on. */
@Composable
private fun ShowChanges(s: PrefsState) {
    // Within the frame itself: a drag that changes something in every frame is still followed in each.
    LaunchedEffect(s.changes) { if (s.changes > 0) withFrameNanos { s.show() } }
    DisposableEffect(s) { onDispose { s.show() } }
}

/** How wide the list beside a page is, and how wide the window must be to have the two side by side. */
private val LIST_W = 252.dp
private val TWO_PANES = 600.dp

/** How far a page's cards stand in from its edges. */
internal val PAGE_IN = 16.dp

/**
 * The settings: their list, with a search over it, beside the chosen page. On a phone the list comes first and a
 * page takes its place. [start] is the page it opens on. Edits apply live, each pushed straight to the [Editor]
 * and saved. [live] is false while the screen it lies on is covered, when nothing in it need keep time.
 */
@Composable
internal fun PreferencesPane(
    editor: Editor,
    onClose: () -> Unit,
    onImportCodeTheme: () -> Unit,
    onImportFont: () -> Unit,
    onBackup: (export: Boolean) -> Unit,
    onPickRoot: (() -> Unit)? = null,
    onLeave: () -> Unit = {},
    live: Boolean = true,
    start: PrefCategory? = null,
) {
    val focusManager = LocalFocusManager.current
    var category by rememberSaveable(start) { mutableStateOf(start) }
    var sub by rememberSaveable(start) { mutableStateOf<PrefSub?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val s = remember(editor) {
        PrefsState(editor, onImportCodeTheme, onImportFont, onBackup, onPickRoot, onLeave) { c, p ->
            category = c
            sub = p
            query = ""
            focusManager.clearFocus()
        }
    }
    ShowChanges(s)
    // Follow changes made outside the pane too, such as the code theme a picker brings back.
    LaunchedEffect(editor.prefsVersion) { s.prefs = editor.preferences }
    // The desks' pictures are read while the list is looked at, so the page of them opens whole.
    val context = LocalContext.current
    LaunchedEffect(Unit) { readDeskPictures(context, editor.preferences.deskStyle, editor.preferences.toolbarLook) }
    // The list is found again where it was left.
    val listAt = rememberScrollState()

    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }) {
        val wide = maxWidth >= TWO_PANES
        // Beside the list a page always stands; without room for both, the list does until one is picked.
        val c = category ?: PrefCategory.APPEARANCE.takeIf { wide }
        val searching = query.isNotBlank()
        BackHandler(enabled = !wide && category != null) { category = null }
        BackHandler(enabled = sub != null) { sub = null }
        BackHandler(enabled = query.isNotEmpty()) { query = "" }
        @Composable
        fun page(c: PrefCategory, sub: PrefSub?) {
            val back = if (sub != null) ({ s.open(c, null) }) else if (wide) null else ({ category = null })
            CompositionLocalProvider(LocalPageLive provides live) { PageContent(s, c, sub, back) }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            val edge = LocalPalette.current.rule.toComposeColor()
            Column(Modifier.width(LIST_W).fillMaxHeight().background(LocalPalette.current.side.toComposeColor()).drawBehind { drawRect(edge, Offset(size.width - 1.dp.toPx(), 0f), Size(1.dp.toPx(), size.height)) }) {
                ListHead(query, { query = it }, onClose)
                Column(Modifier.weight(1f).verticalScroll(listAt)) { PageList(c.takeIf { !searching }, s.open) }
            }
            Turning(PrefPlace(c.takeIf { !searching }, sub), PrefPlace(c.takeIf { !searching }, sub), ::prefTurn, Modifier.weight(1f).fillMaxHeight().clipToBounds(), LocalPalette.current.ground.toComposeColor()) { at ->
                if (at.page != null) page(at.page, at.sub) else Found(s, query.trim())
            }
        } else Turning(PrefPlace(c.takeIf { !searching }, sub), PrefPlace(c.takeIf { !searching }, sub), ::prefTurn, Modifier.fillMaxSize().clipToBounds(), LocalPalette.current.ground.toComposeColor()) { at ->
            if (at.page != null) page(at.page, at.sub) else Column(Modifier.fillMaxSize()) {
                ListHead(query, { query = it }, onClose)
                if (searching) Found(s, query.trim()) else Column(Modifier.weight(1f).verticalScroll(listAt)) { PageList(null, s.open) }
            }
        }
    }
}

/** Where the settings are: on a [page] or the [sub] page one of its rows opened, or on none, at the list or what a search found. */
private data class PrefPlace(val page: PrefCategory?, val sub: PrefSub?)

/** A page's own sub page comes over it from a little aside, and another page of the list where it lies. */
private fun prefTurn(from: PrefPlace, to: PrefPlace): Turn {
    fun deep(p: PrefPlace) = if (p.page == null) 0 else if (p.sub == null) 1 else 2
    return when {
        from.page != null && to.page != null && from.page != to.page -> Turn.OVER
        deep(to) > deep(from) -> Turn.DEEPER
        deep(to) < deep(from) -> Turn.OUT
        else -> Turn.OVER
    }
}

/** Whether the page is in sight, so what it counts down need keep counting. */
internal val LocalPageLive = compositionLocalOf { true }

/** The window's ✕ over its name, and the search over the list. */
@Composable
private fun ListHead(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    Box(Modifier.padding(start = 14.dp, top = 14.dp)) { WindowClose(onClose) }
    PanelText(stringResource(R.string.preferences), Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp), size = 28f, weight = FontWeight.Bold)
    SearchField(query, onQuery)
}

/** The account the notebooks go to, then the pages' names in their three parts, the one that stands beside them [chosen]. */
@Composable
private fun PageList(chosen: PrefCategory?, open: (PrefCategory, PrefSub?) -> Unit) {
    AccountEntry(chosen == PrefCategory.SYNC) { open(PrefCategory.SYNC, null) }
    PREF_PARTS.forEach { part ->
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp).selectableGroup()) {
            part.forEach { c -> ListEntry(c.icon, stringResource(c.title), c == chosen) { open(c, null) } }
        }
    }
    Spacer(Modifier.height(16.dp))
}

/** What the chosen line of the list lies on, as one colour: an icon's gaps are drawn in it. */
@Composable
private fun chosenGround(): Color = chosenWash(true).compositeOver(LocalPalette.current.side.toComposeColor())

@Composable
private fun ListEntry(icon: ImageVector, name: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(MaterialTheme.shapes.medium).background(if (on) chosenGround() else Color.Transparent)
            .selectable(on, role = Role.Tab, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        BarGlyph(icon, null, on, if (on) chosenInk(true) else navInk(), chosenGround(), 21.dp)
        PanelText(name, Modifier.weight(1f), size = 16f, color = chosenInk(on), weight = if (on) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** Google Drive's own line of the list: whose it is, and a red dot while it waits for an answer. */
@Composable
private fun AccountEntry(on: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val sync by SyncEngine.state.collectAsState()
    val drive = stringResource(R.string.sync_drive)
    val who = sync.email.takeIf { sync.connected && it.isNotEmpty() }
    Row(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(MaterialTheme.shapes.medium).background(chosenWash(on))
            .selectable(on, role = Role.Tab, onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background((if (sync.connected) palette.accent else palette.fill).toComposeColor()), contentAlignment = Alignment.Center) {
            if (who != null) PanelText(who.take(1).uppercase(), size = 18f, color = palette.onAccent.toComposeColor(), weight = FontWeight.SemiBold)
            else Icon(XnotesIcons.cloudFilled, null, tint = (if (sync.connected) palette.onAccent else palette.textDim).toComposeColor(), modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            PanelText(who ?: drive, size = 15f, weight = FontWeight.SemiBold)
            PanelText(if (who != null) drive else stringResource(if (sync.connected) R.string.sync_drive_on else R.string.sync_not_connected), size = 13f, color = palette.textDim.toComposeColor())
        }
        if (sync.needsYou) {
            val waits = stringResource(R.string.sync_needs_you)
            Box(Modifier.size(10.dp).background(palette.danger.toComposeColor(), CircleShape).semantics { contentDescription = waits })
        }
    }
}

/** Search over every setting. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val palette = LocalPalette.current
    SearchBox(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp), height = 40.dp) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) PanelText(stringResource(R.string.pref_search), color = palette.textDim.toComposeColor())
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = LocalUiFamily.current, color = palette.text.toComposeColor(), fontSize = ROW_TEXT, letterSpacing = 0.sp),
                cursorBrush = SolidColor(palette.accent.toComposeColor()),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) ClearMark { onChange("") }
    }
}

/** A page's scrolling column; [id] gives each page its own scroll. */
@Composable
internal fun PrefScroll(id: Any, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val narrow = maxWidth < 380.dp
        val scroll = key(id) { rememberScrollState() }
        CompositionLocalProvider(LocalPrefNarrow provides narrow) {
            // Ending at the keyboard's edge scrolls a focused field up out from under it.
            Column(Modifier.fillMaxWidth().imePadding().verticalScroll(scroll)) {
                Column(Modifier.fillMaxWidth().padding(start = PAGE_IN, end = PAGE_IN, bottom = 24.dp), content = content)
            }
        }
    }
}

/** A page's [title] in its head over its scrolling column. */
@Composable
internal fun PrefPage(title: String, onBack: (() -> Unit)?, onReset: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PrefPageTitle(title, onBack, onReset, trailing)
        PrefScroll(title, content)
    }
}

/** The page of [c], or of the [sub] page its row opened, set up in [Part]s. */
@Composable
private fun PageContent(s: PrefsState, c: PrefCategory, sub: PrefSub?, onBack: (() -> Unit)?) {
    if (sub != null) {
        SubPage(s, sub, onBack ?: {})
        return
    }
    when (c) {
        PrefCategory.SYNC -> return DrivePage(s, onBack)
        PrefCategory.ABOUT -> return AboutPage(s, onBack)
        else -> Unit
    }
    val groups = prefGroups(s, c)
    // One brought back with the app comes whole, or it would lose its place while it is still short.
    var stood by rememberSaveable { mutableStateOf(false) }
    val last = groups.lastPart
    // Nor does one that is light enough for a single frame wait: its rows stand where they stay from the first.
    val parts = remember { PageParts(whole = stood || last == 0) }
    LaunchedEffect(parts) {
        while (parts.up <= last) withFrameNanos { parts.up++ }
        parts.finish()
        stood = true
    }
    CompositionLocalProvider(LocalPageParts provides parts) {
        PrefPage(stringResource(c.title), onBack, pageReset(s, c)) { PrefGroups(groups) }
    }
}

/** Every setting whose name or choices match [query], under the page it is on. */
@Composable
private fun Found(s: PrefsState, query: String) {
    val hits = PrefCategory.entries.mapNotNull { c ->
        val items = prefGroups(s, c).flatMap { it.items }.filter { it.matches(query) }
        if (items.isEmpty()) null else c to items
    }
    val count = hits.sumOf { it.second.size }
    PrefPage(if (count == 0) stringResource(R.string.pref_no_matches) else pluralStringResource(R.plurals.pref_matches, count, count), onBack = null) {
        CompositionLocalProvider(LocalPrefQuery provides query) {
            hits.forEachIndexed { i, (c, items) ->
                PrefCaption(stringResource(c.title), top = if (i == 0) 4.dp else 22.dp, onClick = { s.open(c, null) })
                PrefCard(items)
            }
        }
    }
}

@Composable
internal fun ColorDot(color: Color, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            .saysColour(color, selected)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { ColourDot(color, selected, 32.dp) }
}

/**
 * "None, or a colour" at a row's end: what stands there while none is chosen ([noneLabel]: Off, Default, Auto), which
 * turns into the way back to it once one is, and the colour in a rainbow's rim, whose tap opens [picker].
 * While none is chosen the colour shows the one last used here, else [suggested].
 */
@Composable
internal fun ColorOrNone(
    noneLabel: String,
    value: Rgba?,
    suggested: Rgba,
    onChange: (Rgba?) -> Unit,
    picker: @Composable (onDismiss: () -> Unit, onPick: (Rgba) -> Unit) -> Unit,
) {
    val label = stringResource(R.string.material_custom_colour)
    var kept by remember { mutableStateOf<Rgba?>(null) }
    var open by remember { mutableStateOf(false) }
    val shown = value ?: kept ?: suggested
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (value == null) PanelText(noneLabel, Modifier.padding(horizontal = 8.dp), color = LocalPalette.current.textDim.toComposeColor())
        else AccentWord(noneLabel, weight = FontWeight.Normal) { kept = value; onChange(null) }
        Box {
            Tooltip(label) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).semantics { contentDescription = label }.clickable(role = Role.Button) { open = true },
                    contentAlignment = Alignment.Center,
                ) { ColourWell(shown.toComposeColor()) }
            }
            if (open) picker({ open = false }) { onChange(it) }
        }
    }
}

/** A colour in the rim of every other, which says that it can be changed for any. */
@Composable
internal fun ColourWell(colour: Color, size: Dp = 30.dp) {
    val face = LocalPalette.current.plate.toComposeColor()
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawCircle(RAINBOW)
        drawCircle(face, r - 3.5.dp.toPx())
        drawCircle(colour, r - 5.5.dp.toPx())
    }
}

/** Where each [SwatchRole]'s circles are kept: the settings file, shared by every row of that role. */
interface SwatchStore {
    fun swatches(role: SwatchRole): List<Rgba>
    fun setSwatch(role: SwatchRole, index: Int, color: Rgba)
}

/**
 * A role's five colour circles. A tap applies one; a tap on the one already [selected] opens the
 * picker and recolours that circle, as the toolbar's pen swatches do. Emits the circles straight
 * into the caller's row, so a Default chip can sit before them.
 */
@Composable
internal fun SwatchCircles(store: SwatchStore, role: SwatchRole, selected: Rgba?, onPick: (Rgba) -> Unit) {
    var swatches by remember(role) { mutableStateOf(store.swatches(role)) }
    var editing by remember { mutableStateOf<Int?>(null) }
    swatches.forEachIndexed { i, c ->
        Box {
            ColorDot(c.toComposeColor(), selected == c) { if (selected == c) editing = i else onPick(c) }
            if (editing == i) PageColorGridPopup(c, onDismiss = { editing = null }) { picked ->
                swatches = swatches.toMutableList().also { it[i] = picked }
                store.setSwatch(role, i, picked)
                onPick(picked)
            }
        }
    }
}

/**
 * Page/pattern colour picker: the shared [ColorPickerPopup] (Swatches + Spectrum tabs, full
 * 13×13 range from pale tint to near-black plus a greyscale row, and HEX/RGB fields), so paper-like
 * and muted page backgrounds are reachable, not just the saturated ones. It keeps no recents list.
 */
@Composable
internal fun PageColorGridPopup(initial: Rgba?, onDismiss: () -> Unit, onPick: (Rgba) -> Unit) {
    ColorPickerPopup(initial = initial, recents = emptyList(), onDismiss = onDismiss, onPick = onPick)
}
