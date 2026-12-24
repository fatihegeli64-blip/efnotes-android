package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.settings.Preferences
import com.xnotes.settings.SwatchRole
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.nested
import com.xnotes.ui.theme.toComposeColor

/** The categories down the Preferences list, in its order. */
internal enum class PrefCategory(@StringRes val title: Int, @StringRes val subtitle: Int) {
    APPEARANCE(R.string.prefcat_appearance, R.string.prefcat_appearance_sub),
    TOOLBAR(R.string.prefcat_toolbar, R.string.prefcat_toolbar_sub),
    PEN(R.string.prefcat_pen, R.string.prefcat_pen_sub),
    TOUCH(R.string.prefcat_touch, R.string.prefcat_touch_sub),
    NOTES(R.string.prefcat_notes, R.string.prefcat_notes_sub),
    NEW_NOTES(R.string.prefcat_new_notes, R.string.prefcat_new_notes_sub),
    TEXT(R.string.prefcat_text, R.string.prefcat_text_sub),
    HOME(R.string.prefcat_home, R.string.prefcat_home_sub),
    SYNC(R.string.prefcat_sync, R.string.prefcat_sync_sub),
    DEVICE(R.string.prefcat_device, R.string.prefcat_device_sub),
}

internal val PrefCategory.icon: ImageVector
    get() = when (this) {
        PrefCategory.APPEARANCE -> XnotesIcons.theme
        PrefCategory.TOOLBAR -> XnotesIcons.toolbarPrefs
        PrefCategory.PEN -> XnotesIcons.stylus
        PrefCategory.TOUCH -> XnotesIcons.touch
        PrefCategory.NOTES -> XnotesIcons.bookOpen
        PrefCategory.NEW_NOTES -> XnotesIcons.filePlus
        PrefCategory.TEXT -> XnotesIcons.textCode
        PrefCategory.HOME -> XnotesIcons.folder
        PrefCategory.SYNC -> XnotesIcons.cloud
        PrefCategory.DEVICE -> XnotesIcons.tablet
    }

/** The list's three parts on a screen with room for only the list, each a card under its name. */
private val PREF_PARTS = listOf(
    R.string.prefs_look_tools to listOf(PrefCategory.APPEARANCE, PrefCategory.TOOLBAR, PrefCategory.PEN, PrefCategory.TOUCH),
    R.string.prefs_note to listOf(PrefCategory.NOTES, PrefCategory.NEW_NOTES, PrefCategory.TEXT),
    R.string.prefs_files_device to listOf(PrefCategory.HOME, PrefCategory.SYNC, PrefCategory.DEVICE),
)

/** A page a category's row opens, one level under the category's own. */
internal enum class PrefSub { NOTE_TOOLBAR, CANVAS_TOOLBAR, COLOUR_NAMES }

/** The preferences being edited, and how a page reaches the editor and the rest of the pane. */
@Stable
internal class PrefsState(
    val editor: Editor,
    val onImportCodeTheme: () -> Unit,
    val onImportFont: () -> Unit,
    val onBackup: (export: Boolean) -> Unit,
    val onOpenSync: () -> Unit,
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

/** How wide a page's cards grow, so a row never stretches across a wide screen. */
private val PAGE_MAX = 720.dp

/**
 * Preferences: the categories, with search over them, beside the chosen category's page. Narrow
 * (the tray's sheet, a phone) shows the list first, and a category's page slides in over it.
 * Edits apply live, each pushed straight to the [Editor] and saved.
 */
@Composable
fun PreferencesPane(
    editor: Editor,
    onClose: () -> Unit,
    onImportCodeTheme: () -> Unit = {},
    onImportFont: () -> Unit = {},
    onBackup: (export: Boolean) -> Unit = {},
    onOpenSync: () -> Unit = {},
) {
    val focusManager = LocalFocusManager.current
    var category by rememberSaveable { mutableStateOf<PrefCategory?>(null) }
    var sub by rememberSaveable { mutableStateOf<PrefSub?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val s = remember(editor) {
        PrefsState(editor, onImportCodeTheme, onImportFont, onBackup, onOpenSync) { c, p ->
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
    LaunchedEffect(Unit) { readDeskPictures(context, editor.preferences.deskStyle) }

    val leading = @Composable { WindowClose(onClose) }
    val held = remember { PaneHeight() }

    Box(Modifier.fillMaxWidth().onSizeChanged { held.px = it.height }.pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }) {
        BackHandler(enabled = query.isNotEmpty()) { query = "" }
        BackHandler(enabled = query.isEmpty() && category != null) { if (sub != null) sub = null else category = null }
        // Each screen keeps the page it shows while it slides away, so the list never flashes into a leaving page.
        val screen = if (query.isNotBlank() || category == null) null to null else category to sub
        fun depth(at: Pair<PrefCategory?, PrefSub?>) = when { at.first == null -> 0; at.second == null -> 1; else -> 2 }
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                val dir = if (depth(targetState) >= depth(initialState)) 1 else -1
                // The window sizes itself to the page, so the pages take their own size at once.
                (slideInHorizontally(Motion.medium()) { w -> dir * w / 6 } + fadeIn(Motion.medium())) togetherWith
                    (slideOutHorizontally(Motion.medium()) { w -> -dir * w / 6 } + fadeOut(Motion.small())) using SizeTransform(clip = false) { _, _ -> snap() }
            },
            label = "prefsPage",
        ) { (c, p) ->
            if (c == null) {
                Column(Modifier.fillMaxWidth()) {
                    ScreenHeader(stringResource(R.string.preferences), leading)
                    SearchField(query) { query = it }
                    if (query.isNotBlank()) {
                        PrefScroll("search") { SearchResults(s, query.trim()) }
                    } else {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                            PREF_PARTS.forEachIndexed { i, (name, cats) ->
                                PrefCaption(stringResource(name), top = if (i == 0) 10.dp else 20.dp)
                                PrefCard(cats.map { cat -> navItem(stringResource(cat.title), stringResource(cat.subtitle), cat.icon) { s.open(cat, null) } })
                            }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            } else {
                PageContent(s, c, p, held, onBack = { if (sub != null) sub = null else category = null })
            }
        }
    }
}

/** Search over every setting; ringed in the accent while it holds a search. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val palette = LocalPalette.current
    SearchBox(query.isNotEmpty(), Modifier.padding(bottom = 10.dp)) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(stringResource(R.string.pref_search), color = palette.textDim.toComposeColor(), fontSize = 15.sp, maxLines = 1)
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.text.toComposeColor(), fontSize = 15.sp),
                cursorBrush = SolidColor(palette.accent.toComposeColor()),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            val clear = stringResource(R.string.pref_clear_search)
            IconButton(onClick = { onChange("") }, modifier = Modifier.size(40.dp)) {
                Icon(XnotesIcons.close, clear, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(18.dp))
            }
        } else {
            Spacer(Modifier.width(10.dp))
        }
    }
}

/** A page's scrolling column, its cards held to [PAGE_MAX]; [id] gives each page its own scroll. */
@Composable
private fun PrefScroll(id: Any, high: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val narrow = maxWidth < 520.dp
        val scroll = key(id) { rememberScrollState() }
        CompositionLocalProvider(LocalPrefNarrow provides narrow) {
            Column(
                // Ending at the keyboard's edge scrolls a focused field up out from under it.
                Modifier.fillMaxWidth().imePadding().then(high).verticalScroll(scroll),
            ) {
                Column(Modifier.widthIn(max = PAGE_MAX).fillMaxWidth().padding(bottom = 24.dp), content = content)
            }
        }
    }
}

/** How high the pane stands, in pixels. */
private class PaneHeight { var px = 0 }

/** The page of [c], or of the [sub] page its row opened, set up in [Part]s. */
@Composable
private fun PageContent(s: PrefsState, c: PrefCategory, sub: PrefSub?, held: PaneHeight = remember { PaneHeight() }, onBack: (() -> Unit)?) {
    if (sub != null) {
        SubPage(s, sub, onBack ?: {})
        return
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
    // Until it is whole the page stands as high as what was here before it, so the window over it keeps still.
    val high = Modifier.layout { page, room ->
        val low = if (parts.whole) room.minHeight else held.px.coerceIn(room.minHeight, room.maxHeight)
        val placed = page.measure(room.copy(minHeight = low))
        layout(placed.width, placed.height) { placed.place(0, 0) }
    }
    CompositionLocalProvider(LocalPageParts provides parts) {
        PrefScroll(c, high) {
            PrefPageTitle(stringResource(c.title), onBack, onReset = pageReset(s, c))
            PrefGroups(groups)
        }
    }
}

/** Every setting whose name or line matches [query], under the category it lives in. */
@Composable
private fun SearchResults(s: PrefsState, query: String) {
    val palette = LocalPalette.current
    val hits = PrefCategory.entries.mapNotNull { c ->
        val groups = prefGroups(s, c).mapNotNull { g ->
            val items = g.items.filter { it.matches(query) }
            if (items.isEmpty()) null else PrefGroup(items, head = g.head)
        }
        if (groups.isEmpty()) null else c to groups
    }
    val count = hits.sumOf { (_, groups) -> groups.sumOf { it.items.size } }
    PrefPageTitle(if (count == 0) stringResource(R.string.pref_no_matches) else pluralStringResource(R.plurals.pref_matches, count, count))
    CompositionLocalProvider(LocalPrefQuery provides query) {
        for ((c, groups) in hits) {
            PrefCaption(stringResource(c.title), onClick = { s.open(c, null) })
            groups.forEachIndexed { i, g ->
                if (i > 0) Spacer(Modifier.height(8.dp))
                PrefCard(g.items, g.head)
            }
        }
    }
    if (count > 0) {
        Text(
            stringResource(R.string.pref_search_hint),
            color = palette.textDim.toComposeColor(),
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp),
        )
    }
}

@Composable
internal fun ColorDot(color: Color, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        Modifier
            .size(30.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .saysColour(color, selected)
            .then(if (selected) Modifier.border(2.dp, palette.accent.toComposeColor(), CircleShape) else Modifier)
            .padding(4.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, palette.border.toComposeColor(), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
    )
}

/** A spectrum wheel signals that this dot opens the full picker. */
private val spectrumBrush = Brush.sweepGradient(
    listOf(
        Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
        Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
    ),
)

/**
 * A spectrum dot that opens [grid], a popup of colour swatches — shared by the accent and
 * page-colour rows. Until a colour outside the row's presets is chosen the dot shows the
 * spectrum wheel; once one is, it fills with that colour and reads as selected.
 */
@Composable
internal fun ColorPickerDot(
    current: Rgba?,
    custom: Boolean,
    onPick: (Rgba) -> Unit,
    dismissOnPick: Boolean = true,
    enabled: Boolean = true,
    grid: @Composable (onDismiss: () -> Unit, onPick: (Rgba) -> Unit) -> Unit,
) {
    val palette = LocalPalette.current
    val label = stringResource(R.string.material_custom_colour)
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .size(30.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .semantics { contentDescription = label }
                .then(if (custom) Modifier.border(2.dp, palette.accent.toComposeColor(), CircleShape) else Modifier)
                .padding(4.dp)
                .clip(CircleShape)
                .then(if (custom && current != null) Modifier.background(current.toComposeColor()) else Modifier.background(spectrumBrush))
                .border(1.dp, palette.border.toComposeColor(), CircleShape)
                .clickable(enabled = enabled) { open = true },
        )
        // A live picker (e.g. the page/ink popup) edits across several taps, so it stays open until a
        // tap outside; a one-shot grid (the accent swatches) closes the moment a colour is chosen.
        if (open) grid({ open = false }, { onPick(it); if (dismissOnPick) open = false })
    }
}

/**
 * "None, or a colour" as one control: [noneLabel] (Off, Default, Auto) beside the colour, each a
 * tap away. A tap on the colour while it is chosen opens [picker]. While none is chosen the colour
 * side shows the one last used here, else [suggested], and a tap brings that back.
 */
@Composable
internal fun ColorOrNone(
    noneLabel: String,
    value: Rgba?,
    suggested: Rgba,
    onChange: (Rgba?) -> Unit,
    picker: @Composable (onDismiss: () -> Unit, onPick: (Rgba) -> Unit) -> Unit,
) {
    val palette = LocalPalette.current
    val label = stringResource(R.string.material_custom_colour)
    var kept by remember { mutableStateOf<Rgba?>(null) }
    var open by remember { mutableStateOf(false) }
    val on = value != null
    val shown = value ?: kept ?: suggested
    val outer = MaterialTheme.shapes.small
    val inner = outer.nested(3.dp, LocalDensity.current)
    val chosen = palette.selectionBackground.toComposeColor()
    val onChosen = palette.selectionForeground.toComposeColor()
    Row(
        Modifier
            .height(36.dp)
            .clip(outer)
            .background(palette.bg.toComposeColor())
            .border(1.dp, palette.border.toComposeColor(), outer)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .clip(inner)
                .background(if (on) Color.Transparent else chosen)
                .semantics { selected = !on }
                .clickable(role = Role.RadioButton) {
                    kept = value ?: kept
                    onChange(null)
                }
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                noneLabel,
                color = if (on) palette.textDim.toComposeColor() else onChosen,
                fontSize = 13.sp,
                fontWeight = if (on) FontWeight.Normal else FontWeight.Medium,
                maxLines = 1,
            )
        }
        Box {
            Row(
                Modifier
                    .width(52.dp)
                    .fillMaxHeight()
                    .clip(inner)
                    .background(if (on) chosen else Color.Transparent)
                    .semantics {
                        selected = on
                        contentDescription = label
                    }
                    .clickable(role = Role.RadioButton) { if (on) open = true else onChange(shown) },
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(18.dp).clip(CircleShape).background(shown.toComposeColor()).border(1.dp, palette.border.toComposeColor(), CircleShape))
                if (on) Icon(XnotesIcons.chevronDown, null, tint = onChosen, modifier = Modifier.size(12.dp))
            }
            // The picker edits live across several taps, so it stays until a tap outside.
            if (open) picker({ open = false }, { onChange(it) })
        }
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

/** One tappable colour cell in a picker grid. */
/**
 * The colour-code picker shown inside a note/folder's overflow menu: a None row to clear the colour,
 * then the picker's full matrix (pale tints through near-black plus the greyscale row). [onPick] is
 * called with null for None. Rendered directly inside the menu's own dropdown column, under a row
 * leading back to the menu's own rows when it has them ([onBack]).
 */
@Composable
internal fun ColorCodeMenuContent(onBack: (() -> Unit)? = null, onPick: (Rgba?) -> Unit) {
    val palette = LocalPalette.current
    if (onBack != null) MenuBack(stringResource(R.string.colour_code), onBack)
    DropdownMenuItem(
        text = { Text(stringResource(R.string.none)) },
        onClick = { onPick(null) },
        leadingIcon = { Box(Modifier.size(18.dp).border(1.5.dp, palette.textDim.toComposeColor(), CircleShape)) },
    )
    Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)) { FullSwatchGrid { onPick(it) } }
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
