package com.xnotes.ui

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Orientation
import com.xnotes.core.model.PageSize
import com.xnotes.core.model.PageTemplates
import com.xnotes.core.model.withTemplate
import com.xnotes.core.tabs.TabBudget
import com.xnotes.core.tools.ToolbarLayout
import com.xnotes.core.util.NameTemplate
import com.xnotes.platform.Fingerprint
import com.xnotes.platform.FontCatalog
import com.xnotes.platform.TemplateLibrary
import com.xnotes.platform.sync.SyncEngine
import com.xnotes.platform.AppIcons
import com.xnotes.settings.CornerStyle
import com.xnotes.settings.Desk
import com.xnotes.settings.ExplorerLayout
import com.xnotes.settings.Look
import com.xnotes.settings.Preferences
import com.xnotes.settings.look
import com.xnotes.settings.own
import com.xnotes.settings.pick
import com.xnotes.settings.pickOwn
import com.xnotes.settings.worn
import com.xnotes.settings.SwatchRole
import com.xnotes.settings.ToolbarLook
import com.xnotes.settings.ToolbarPosition
import com.xnotes.settings.ToolbarSize
import com.xnotes.ui.glass.glass
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.Month
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/*
 * What each page of the settings holds. A page is a list of groups, each a card of rows, so the pane can draw it
 * whole or pull single rows out for the search.
 */

/** [c]'s cards. */
@Composable
internal fun prefGroups(s: PrefsState, c: PrefCategory): List<PrefGroup> = when (c) {
    PrefCategory.APPEARANCE -> appearanceGroups(s)
    PrefCategory.TOOLBAR -> toolbarGroups(s)
    PrefCategory.PEN -> penGroups(s)
    PrefCategory.TOUCH -> touchGroups(s)
    PrefCategory.NOTES -> notesGroups(s)
    PrefCategory.NEW_NOTES -> newNotesGroups(s)
    PrefCategory.TEXT -> textGroups(s)
    PrefCategory.LOCK -> lockGroups(s)
    PrefCategory.HOME -> homeGroups(s)
    PrefCategory.SYNC -> driveGroups(s)
    PrefCategory.DEVICE -> deviceGroups(s)
    PrefCategory.ABOUT -> aboutGroups(s)
}

/**
 * What a page's Reset puts back: the defaults of what it holds. Device has a card of its own for it, beside the
 * one for everything; where the library and its files are concerned the word would say more than it does.
 */
internal fun pageReset(s: PrefsState, c: PrefCategory): (() -> Unit)? = when (c) {
    PrefCategory.LOCK, PrefCategory.HOME, PrefCategory.SYNC, PrefCategory.DEVICE, PrefCategory.ABOUT -> null
    else -> ({ resetPage(s, c) })
}

/** A page a row opens. */
@Composable
internal fun SubPage(s: PrefsState, sub: PrefSub, onBack: () -> Unit) {
    when (sub) {
        PrefSub.NOTE_TOOLBAR -> ToolbarArrangePage(s.editor, canvas = false, onBack)
        PrefSub.CANVAS_TOOLBAR -> ToolbarArrangePage(s.editor, canvas = true, onBack)
        PrefSub.PAPER -> PaperPage(s.editor, onBack)
        PrefSub.APP_ICON -> AppIconPage(onBack)
        PrefSub.UI_FONT -> UiFontPage(s, onBack)
        PrefSub.LIBRARY_GROUND -> LibraryGroundPage(s, onBack)
        PrefSub.DESK_DECOR -> DeskDecorPage(s, onBack)
        PrefSub.BAR_SKIN -> BarSkinPage(s, onBack)
        PrefSub.PEN_LOOK -> PenLookPage(s, onBack)
        PrefSub.INK_SET -> InkSetPage(s, onBack)
        PrefSub.OWN_INKS -> OwnInksPage(s) { s.open(PrefCategory.PEN, PrefSub.INK_SET) }
        PrefSub.PRIVACY -> PrivacyPage(onBack)
        PrefSub.LICENCES -> LicencesPage(onBack)
        else -> DriveSubPage(s, sub, onBack)
    }
}

/** [c]'s settings back to their defaults; the rest stay as they are. */
private fun resetPage(s: PrefsState, c: PrefCategory) {
    val p = s.prefs
    val d = Preferences()
    when (c) {
        PrefCategory.APPEARANCE -> s.updateAll(
            p.copy(
                uiAppearance = d.uiAppearance,
                materialMode = d.materialMode,
                materialAccent = d.materialAccent,
                materialStyle = d.materialStyle,
                materialContrast = d.materialContrast,
                materialSurface = d.materialSurface,
                deskStyle = d.deskStyle,
                bookBoard = d.bookBoard,
                lightPages = d.lightPages,
                inks = p.inks.copy(set = if (p.look == null) p.inks.set else d.inks.set),
                ownLook = p.own,
                ownLookOn = d.ownLookOn,
                deskDecor = d.deskDecor,
                libraryGround = d.libraryGround,
                cornerStyle = d.cornerStyle,
                uiFont = d.uiFont,
                liquidGlass = d.liquidGlass,
                glassIntensity = d.glassIntensity,
            ),
        )
        // The pens in the bar are the pen page's.
        PrefCategory.TOOLBAR -> s.updateHome(p.copy(toolbarLook = d.toolbarLook.copy(pens = p.toolbarLook.pens)))
        PrefCategory.PEN -> s.updateAll(
            p.copy(
                toolbarLook = p.toolbarLook.copy(pens = d.toolbarLook.pens),
                inks = p.inks.copy(set = d.inks.set),
                penButtonTool = d.penButtonTool,
                penButton2Tool = d.penButton2Tool,
                stylusButtonTap = d.stylusButtonTap,
                stylusButton2Tap = d.stylusButton2Tap,
                penButtonHover = d.penButtonHover,
                stylusDoubleTap = d.stylusDoubleTap,
                detectShapes = d.detectShapes,
            ),
        )
        PrefCategory.TOUCH -> s.update(
            p.copy(
                fingerDraws = d.fingerDraws,
                scrollMomentum = d.scrollMomentum,
                zoomLockPan = d.zoomLockPan,
                twoFingerTap = d.twoFingerTap,
                threeFingerTap = d.threeFingerTap,
                fourFingerTap = d.fourFingerTap,
                volumeKeysTurnPages = d.volumeKeysTurnPages,
            ),
        )
        PrefCategory.NOTES -> s.update(
            p.copy(
                startFullscreen = d.startFullscreen,
                openInTabs = d.openInTabs,
                keepScreenOn = d.keepScreenOn,
                sideMargin = d.sideMargin,
                hidePageBorders = d.hidePageBorders,
                pageColor = d.pageColor,
                minZoomEnabled = d.minZoomEnabled,
                minZoomPercent = d.minZoomPercent,
                maxZoomEnabled = d.maxZoomEnabled,
                maxZoomPercent = d.maxZoomPercent,
                canvasMinZoomPercent = d.canvasMinZoomPercent,
                canvasMaxZoomPercent = d.canvasMaxZoomPercent,
            ),
        )
        PrefCategory.NEW_NOTES -> s.update(
            p.copy(
                newNoteNameTemplate = d.newNoteNameTemplate,
                defaultPageSize = d.defaultPageSize,
                defaultPageOrientation = d.defaultPageOrientation,
                customPageWidthMm = d.customPageWidthMm,
                customPageHeightMm = d.customPageHeightMm,
            ),
        )
        PrefCategory.TEXT -> {
            // These two keep their own state for the text tool's menu, so they go through their setters.
            s.editor.setMarkdownInputPref(d.markdownInput)
            s.editor.setSlashCommandsPref(d.slashCommands)
            s.update(s.editor.preferences.copy(defaultCodeLanguage = d.defaultCodeLanguage))
        }
        PrefCategory.DEVICE -> s.update(
            p.copy(
                cacheMemoryMb = d.cacheMemoryMb,
                tabMemoryMb = d.tabMemoryMb,
                disableFrontBuffering = d.disableFrontBuffering,
            ),
        )
        PrefCategory.LOCK, PrefCategory.HOME, PrefCategory.SYNC, PrefCategory.ABOUT -> Unit
    }
}

/** Every preference back to its default; an imported code theme stays, since its file does. */
private fun resetEverything(s: PrefsState) {
    val e = s.editor
    val d = Preferences()
    e.setMarkdownInputPref(d.markdownInput)
    e.setSlashCommandsPref(d.slashCommands)
    s.updateAll(d.copy(codeThemePath = e.preferences.codeThemePath, codeThemeName = e.preferences.codeThemeName))
}

/** Asks before [what] is put back to its defaults. */
@Composable
private fun AskReset(title: String, text: String, onDismiss: () -> Unit, onReset: () -> Unit) = SheetDialog(
    title = title, onDismiss = onDismiss, text = text,
    foot = { ConfirmButtons(stringResource(R.string.reset), onDismiss, ButtonKind.DESTROY) { onDismiss(); onReset() } },
)

// Appearance

/** How near the middle the glass slider holds at Default. */
private const val GLASS_DETENT = 3

/** The name of [desk]. */
private fun deskName(desk: Desk): Int = when (desk) {
    Desk.PLAIN -> R.string.look_desk_plain
    Desk.DAYLIGHT -> R.string.look_desk_daylight
    Desk.LINEN -> R.string.look_desk_linen
    Desk.FELT -> R.string.look_desk_felt
    Desk.OAK -> R.string.look_desk_oak
    Desk.WALNUT -> R.string.look_desk_walnut
    Desk.LEATHER -> R.string.look_desk_leather
    Desk.SAND -> R.string.look_desk_sand
    Desk.NIGHT -> R.string.look_desk_night
}

/** The air between two lines of desks. */
private val DESK_LINES = 12.dp

/** The looks made up beforehand, and after them one's own. */
@Composable
private fun looks(s: PrefsState): PrefItem {
    val p = s.prefs
    val names = Look.entries.map { stringResource(it.labelRes) } + stringResource(R.string.look_own)
    return PrefItem(stringResource(R.string.pref_looks), words = names.joinToString(" ")) {
        Box(Modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp, bottom = 12.dp).selectableGroup()) {
            Later(1, lookTileHeight() * 2 + LOOK_LINES) {
                TileGrid(names.size, 4, gap = 2.dp, rowGap = LOOK_LINES) { i, m ->
                    val look = Look.entries.getOrNull(i)
                    LookTile(look, look?.over(p.worn) ?: p.own, names[i], p.look == look, m) { s.updateAll(if (look != null) p.pick(look) else p.pickOwn()) }
                }
            }
        }
    }
}

private val LOOK_LINES = 8.dp

@Composable
private fun appearanceGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val modes = listOf("light" to R.string.look_mode_light, "dark" to R.string.look_mode_dark, "oled" to R.string.look_mode_black, "system" to R.string.look_mode_auto)
        .map { (id, name) -> id to stringResource(name) }
    val desks = Desk.entries.map { it to stringResource(deskName(it)) }
    val corners = listOf(CornerStyle.SHARP to R.string.corners_sharp, CornerStyle.ROUNDED to R.string.corners_rounded, CornerStyle.SOFT to R.string.corners_soft)
        .map { (id, name) -> id to stringResource(name) }
    val colour = stringResource(R.string.look_theme_colour)
    val desk = stringResource(R.string.look_desk)
    val context = LocalContext.current
    val icon = remember { AppIcons.current(context) }
    // Below Android 12 nothing can blur behind the chrome, so glass is not offered there.
    val glass = Build.VERSION.SDK_INT >= 31
    return listOf(
        PrefGroup(listOf(PrefItem("", searchable = false) { LookPreview(p) }), bare = true),
        PrefGroup(listOf(looks(s))),
        PrefGroup(
            listOf(
                PrefItem(colour, words = stringResource(R.string.pref_theme)) {
                    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 13.dp, bottom = 9.dp)) {
                        Row(Modifier.padding(horizontal = ROW_IN - 12.dp).padding(bottom = 7.dp)) {
                            PrefLabel(colour, Modifier.weight(1f))
                            PrefValue(themeColourName(p))
                        }
                        ThemeColours(p, s::update)
                    }
                },
            ),
        ),
        PrefGroup(
            listOf(
                PrefItem(desk, words = desks.joinToString(" ") { it.second }) {
                    Box(Modifier.padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 14.dp).selectableGroup()) {
                        Later(2, deskTileHeight() * 3 + DESK_LINES * 2) {
                            TileGrid(desks.size, 3, gap = 8.dp, rowGap = DESK_LINES) { i, m ->
                                val (id, name) = desks[i]
                                DeskTile(id, name, p.deskStyle == id, m) { s.update(p.copy(deskStyle = id)) }
                            }
                        }
                    }
                },
                navItem(stringResource(R.string.pref_desk_decor), stringResource(p.deskDecor.labelRes)) { s.open(PrefCategory.APPEARANCE, PrefSub.DESK_DECOR) },
            ),
            caption = desk,
        ),
        PrefGroup(
            listOf(
                navItem(stringResource(R.string.pref_library_ground), stringResource(p.libraryGround.labelRes)) { s.open(PrefCategory.APPEARANCE, PrefSub.LIBRARY_GROUND) },
                navItem(stringResource(R.string.pref_ui_font), stringResource(p.uiFont.labelRes)) { s.open(PrefCategory.APPEARANCE, PrefSub.UI_FONT) },
                navItem(stringResource(R.string.pref_app_icon), stringResource(icon.label)) { s.open(PrefCategory.APPEARANCE, PrefSub.APP_ICON) },
            ),
        ),
        PrefGroup(
            buildList {
                add(choiceItem(stringResource(R.string.look_mode), modes, p.uiAppearance, about = "OLED") { s.update(p.copy(uiAppearance = it, lightPages = false)) })
                add(choiceItem(stringResource(R.string.pref_corners), corners, p.cornerStyle) { s.updateHome(p.copy(cornerStyle = it)) })
                if (glass) add(switchItem(stringResource(R.string.pref_glass), p.liquidGlass) { s.updateHome(p.copy(liquidGlass = it)) })
                if (glass && p.liquidGlass) add(glassStrength(p) { s.updateHome(it) })
            },
            foot = if (glass && p.liquidGlass && Build.VERSION.SDK_INT < 33) stringResource(R.string.glass_blur_only) else null,
        ),
    )
}

/** How clear or tinted the glass is: one sweep from the one to the other, as iOS has it, held at Default near the middle. */
@Composable
private fun glassStrength(p: Preferences, update: (Preferences) -> Unit): PrefItem {
    val name = stringResource(
        when {
            p.glassIntensity == Preferences.GLASS_DEFAULT -> R.string.glass_default
            p.glassIntensity < Preferences.GLASS_DEFAULT -> R.string.glass_more_clear
            else -> R.string.glass_more_tinted
        },
    )
    return sliderItem(stringResource(R.string.pref_intensity), name, p.glassIntensity.toFloat(), 0f..100f) { v ->
        val at = Math.round(v)
        update(p.copy(glassIntensity = if (kotlin.math.abs(at - Preferences.GLASS_DEFAULT) <= GLASS_DETENT) Preferences.GLASS_DEFAULT else at))
    }
}

// Toolbar

@Composable
private fun toolbarGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    // The look is one setting for both bars.
    val look = p.toolbarLook
    val styles = listOf(true to stringResource(R.string.toolbar_floating), false to stringResource(R.string.toolbar_docked))
    val positions = listOf(
        ToolbarPosition.TOP to stringResource(R.string.edge_top),
        ToolbarPosition.BOTTOM to stringResource(R.string.edge_bottom),
        ToolbarPosition.LEFT to stringResource(R.string.edge_left),
        ToolbarPosition.RIGHT to stringResource(R.string.edge_right),
    )
    val sizes = listOf(
        ToolbarSize.COMPACT to stringResource(R.string.toolbar_size_compact),
        ToolbarSize.REGULAR to stringResource(R.string.toolbar_size_regular),
        ToolbarSize.COMFORTABLE to stringResource(R.string.toolbar_size_comfortable),
    )
    val setLook = { l: ToolbarLook -> s.updateHome(p.copy(toolbarLook = l)) }
    val place = stringResource(R.string.pref_toolbar_position)
    @Composable
    fun tools(l: ToolbarLayout) = l.sections.sumOf { it.visibleEntries.size }.let { pluralStringResource(R.plurals.pref_tools, it, it) }
    return listOf(
        PrefGroup(
            listOf(
                segmentItem(stringResource(R.string.pref_toolbar_style), styles, look.floating) { setLook(look.copy(floating = it)) },
                choiceItem(stringResource(R.string.pref_toolbar_size), sizes, look.size) { setLook(look.copy(size = it)) },
                switchItem(stringResource(R.string.pref_toolbar_names), look.names) { setLook(look.copy(names = it)) },
                navItem(stringResource(R.string.pref_bar_skin), stringResource(look.skin.labelRes)) { s.open(PrefCategory.TOOLBAR, PrefSub.BAR_SKIN) },
            ),
        ),
        PrefGroup(
            listOf(
                PrefItem(place, words = positions.joinToString(" ") { it.second }) {
                    TileGrid(positions.size, positions.size, Modifier.padding(horizontal = 6.dp, vertical = 14.dp).selectableGroup(), gap = 0.dp) { i, m ->
                        val (edge, name) = positions[i]
                        PictureChoice(name, look.position == edge, m, height = 114.dp, onClick = { setLook(look.copy(position = edge)) }) { EdgePicture(edge) }
                    }
                },
            ),
            caption = place,
        ),
        PrefGroup(
            listOf(
                navItem(stringResource(R.string.pref_note_toolbar), tools(e.toolbarLayout)) { s.open(PrefCategory.TOOLBAR, PrefSub.NOTE_TOOLBAR) },
                navItem(stringResource(R.string.pref_canvas_toolbar), tools(e.canvasToolbarLayout)) { s.open(PrefCategory.TOOLBAR, PrefSub.CANVAS_TOOLBAR) },
            ),
            caption = stringResource(R.string.pref_arrange_tools),
        ),
    )
}

// Pen

/** What a side button can arm while held. */
private val penButtonOptions = listOf("eraser" to R.string.tool_eraser, "pan" to R.string.tool_pan, "select" to R.string.tool_select, "none" to R.string.none)

/** What a click, a tap of fingers or a double-tap can run. */
private val tapGestureOptions = listOf(
    "none" to R.string.none,
    "undo" to R.string.undo,
    "redo" to R.string.redo,
    "toggle_pan" to R.string.toggle_pan,
    "toggle_eraser" to R.string.toggle_eraser,
    "toggle_lasso" to R.string.toggle_lasso,
    "toggle_previous" to R.string.toggle_previous,
    "hide_tabs" to R.string.hide_tabs,
    "debug" to R.string.tap_debug,
)

@Composable
private fun penGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val holds = penButtonOptions.map { (id, res) -> id to stringResource(res) }
    val clicks = tapGestureOptions.map { (id, res) -> id to stringResource(res) }
    val held = stringResource(R.string.pref_while_held)
    val clicked = stringResource(R.string.pref_on_a_click)
    val first = stringResource(R.string.pref_side_button_1)
    val second = stringResource(R.string.pref_side_button_2)
    return buildList {
        add(
            PrefGroup(
                listOf(
                    navItem(stringResource(R.string.pref_pen_look), stringResource(p.toolbarLook.pens.labelRes)) { s.open(PrefCategory.PEN, PrefSub.PEN_LOOK) },
                    navItem(stringResource(R.string.pref_ink_set), stringResource(p.inks.set.labelRes)) { s.open(PrefCategory.PEN, PrefSub.INK_SET) },
                ),
            ),
        )
        add(PrefGroup(listOf(PrefItem("", searchable = false) { StylusPicture() }), bare = true))
        // Each side button arms a tool while held, and runs an action on a click of it.
        add(
            PrefGroup(
                listOf(
                    choiceItem(held, holds, p.penButtonTool, about = first) { s.update(p.copy(penButtonTool = it)) },
                    choiceItem(clicked, clicks, p.stylusButtonTap, about = first) { s.update(p.copy(stylusButtonTap = it)) },
                ),
                caption = first,
            ),
        )
        add(
            PrefGroup(
                listOf(
                    choiceItem(held, holds, p.penButton2Tool, about = second) { s.update(p.copy(penButton2Tool = it)) },
                    choiceItem(clicked, clicks, p.stylusButton2Tap, about = second) { s.update(p.copy(stylusButton2Tap = it)) },
                ),
                caption = second,
            ),
        )
        // Only the eraser and pan work from a hover, so the switch shows once a button holds one.
        if (listOf(p.penButtonTool, p.penButton2Tool).any { it == "eraser" || it == "pan" }) add(
            PrefGroup(listOf(switchItem(stringResource(R.string.pref_hover), p.penButtonHover) { s.update(p.copy(penButtonHover = it)) })),
        )
        add(
            PrefGroup(
                listOf(
                    choiceItem(stringResource(R.string.pref_stylus_double_tap), clicks, p.stylusDoubleTap) { s.update(p.copy(stylusDoubleTap = it)) },
                    switchItem(stringResource(R.string.pref_snap_shapes), p.detectShapes) { s.update(p.copy(detectShapes = it)) },
                ),
                caption = stringResource(R.string.pref_pen_tip),
            ),
        )
    }
}

// Touch and keys

@Composable
private fun touchGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val taps = tapGestureOptions.map { (id, res) -> id to stringResource(res) }
    val pans = listOf("single" to R.string.pref_pan_one, "double" to R.string.pref_pan_two, "none" to R.string.off).map { (id, res) -> id to stringResource(res) }
    val shortcuts = stringResource(R.string.pref_taps)
    return listOf(
        PrefGroup(
            listOf(
                switchItem(stringResource(R.string.pref_draw_finger), p.fingerDraws) { s.update(p.copy(fingerDraws = it)) },
                switchItem(stringResource(R.string.pref_scroll_momentum), p.scrollMomentum) { s.update(p.copy(scrollMomentum = it)) },
                choiceItem(stringResource(R.string.pref_zoom_lock_pan), pans, p.zoomLockPan) { s.update(p.copy(zoomLockPan = it)) },
            ),
            caption = stringResource(R.string.pref_finger),
        ),
        PrefGroup(
            listOf(
                choiceItem(stringResource(R.string.pref_fingers_2), taps, p.twoFingerTap, about = shortcuts) { s.update(p.copy(twoFingerTap = it)) },
                choiceItem(stringResource(R.string.pref_fingers_3), taps, p.threeFingerTap, about = shortcuts) { s.update(p.copy(threeFingerTap = it)) },
                choiceItem(stringResource(R.string.pref_fingers_4), taps, p.fourFingerTap, about = shortcuts) { s.update(p.copy(fourFingerTap = it)) },
            ),
            caption = shortcuts,
        ),
        PrefGroup(
            listOf(switchItem(stringResource(R.string.pref_volume_keys_turn_pages), p.volumeKeysTurnPages) { s.update(p.copy(volumeKeysTurnPages = it)) }),
            caption = stringResource(R.string.pref_keys),
        ),
    )
}

// Notebooks

/** A zoom limit's choices: none first when the limit can be off ([none]), then [stops] in [range], with [current] kept among them. */
@Composable
private fun zoomStops(none: Boolean, stops: List<Int>, range: IntRange, current: Int): List<Pair<Int, String>> {
    val off = if (none) listOf(0 to stringResource(R.string.pref_no_limit)) else emptyList()
    val shown = (stops.filter { it in range } + current.takeIf { it in range }).filterNotNull().distinct().sorted()
    return off + shown.map { it to stringResource(R.string.pref_percent, it) }
}

@Composable
private fun notesGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    val low = Preferences.ZOOM_LIMIT_MIN_PCT
    val high = Preferences.ZOOM_LIMIT_MAX_PCT
    // A limit that is off reads 0 here; each end offers only what keeps it on its side of the other.
    val noteMax = if (p.maxZoomEnabled) p.maxZoomPercent else high
    val noteMin = if (p.minZoomEnabled) p.minZoomPercent else low
    val noteSmallest = zoomStops(true, listOf(25, 50, 75, 100), low..noteMax, if (p.minZoomEnabled) p.minZoomPercent else -1)
    val noteLargest = zoomStops(true, listOf(200, 400, 800, 1600), noteMin..high, if (p.maxZoomEnabled) p.maxZoomPercent else -1)
    val canvasSmallest = zoomStops(false, listOf(1, 2, 5, 10, 25, 50, 100), 1..100, p.canvasMinZoomPercent)
    val canvasLargest = zoomStops(false, listOf(400, 800, 1600, 3200, 6400, 12800, 25600), 200..100000, p.canvasMaxZoomPercent)
    val notes = stringResource(R.string.pref_zoom_notes)
    val canvases = stringResource(R.string.pref_zoom_canvases)
    val smallest = stringResource(R.string.pref_smallest)
    val largest = stringResource(R.string.pref_largest)
    val paper = e.swatches(SwatchRole.PAPER).first()
    return listOf(
        PrefGroup(
            listOf(
                switchItem(stringResource(R.string.pref_start_fullscreen), e.fullscreen) { e.setFullscreenPref(it) },
                switchItem(stringResource(R.string.pref_open_in_tabs), p.openInTabs) { s.update(p.copy(openInTabs = it)) },
                switchItem(stringResource(R.string.pref_keep_screen_on_title), p.keepScreenOn) { s.update(p.copy(keepScreenOn = it)) },
            ),
        ),
        PrefGroup(
            listOf(
                sliderItem(stringResource(R.string.pref_page_margin), stringResource(R.string.pref_px, p.sideMargin.toInt()), p.sideMargin.toFloat(), 0f..64f) {
                    s.update(p.copy(sideMargin = Math.round(it).toDouble()))
                },
                switchItem(stringResource(R.string.pref_hide_page_borders), p.hidePageBorders) { s.update(p.copy(hidePageBorders = it)) },
                // Efnotes: it colours every notebook without a colour of its own, the old ones too, so it stands here and not under New notebooks.
                controlItem(stringResource(R.string.pref_page_colour)) {
                    ColorOrNone(stringResource(R.string.pref_follow_theme), p.pageColor, paper, { s.update(p.copy(pageColor = it)) }) { dismiss, pick ->
                        PageColorGridPopup(p.pageColor ?: paper, dismiss, pick)
                    }
                },
            ),
            caption = stringResource(R.string.pref_pages),
        ),
        PrefGroup(
            listOf(
                choiceItem(smallest, noteSmallest, if (p.minZoomEnabled) p.minZoomPercent else 0, about = notes) {
                    s.update(if (it == 0) p.copy(minZoomEnabled = false) else p.copy(minZoomEnabled = true, minZoomPercent = it))
                },
                choiceItem(largest, noteLargest, if (p.maxZoomEnabled) p.maxZoomPercent else 0, about = notes) {
                    s.update(if (it == 0) p.copy(maxZoomEnabled = false) else p.copy(maxZoomEnabled = true, maxZoomPercent = it))
                },
            ),
            caption = notes,
        ),
        PrefGroup(
            listOf(
                choiceItem(smallest, canvasSmallest, p.canvasMinZoomPercent, about = canvases) { s.update(p.copy(canvasMinZoomPercent = it)) },
                choiceItem(largest, canvasLargest, p.canvasMaxZoomPercent, about = canvases) { s.update(p.copy(canvasMaxZoomPercent = it)) },
            ),
            caption = canvases,
        ),
    )
}

// New notebooks

/** One-tap filename templates offered beside the typed one. */
private val NAME_PRESETS = listOf(NameTemplate.DEFAULT, "Defter YYYY-MM-DD", "Defter YYYY-MM-DD HH-mm")

/** The page sizes in the order they are offered: the usual ones first, your own last. */
private val PAGE_SIZES = PageSize.entries.filter { it != PageSize.CUSTOM } + PageSize.CUSTOM

@Composable
private fun newNotesGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    val name = stringResource(R.string.pref_filename)
    val own = p.newNoteNameTemplate !in NAME_PRESETS
    val custom = p.defaultPageSize == PageSize.CUSTOM
    val sizes = PAGE_SIZES.map { it to pageSizeLabel(it) }
    val turns = listOf(Orientation.PORTRAIT to stringResource(R.string.orientation_portrait), Orientation.LANDSCAPE to stringResource(R.string.orientation_landscape))
    val width = stringResource(R.string.width_mm)
    val height = stringResource(R.string.height_mm)
    val paper = paperName(e)
    return listOf(
        PrefGroup(
            // Each as the next notebook would really be called.
            NAME_PRESETS.map { t -> tickItem(e.noteStem(t, emptySet()), t == p.newNoteNameTemplate) { s.update(p.copy(newNoteNameTemplate = t)) } } +
                controlItem(stringResource(R.string.page_size_custom), words = name) {
                    PrefTextInput(p.newNoteNameTemplate, { s.update(p.copy(newNoteNameTemplate = it)) }, Modifier.width(prefFieldWidth()).semantics { contentDescription = name }, placeholder = NameTemplate.DEFAULT)
                    if (own) ChosenTick(true)
                },
            caption = name,
            foot = if (own) stringResource(R.string.pref_filename_template_help) else null,
        ),
        PrefGroup(
            buildList {
                add(choiceItem(stringResource(R.string.pref_size), sizes, p.defaultPageSize) { s.update(p.copy(defaultPageSize = it)) })
                // A custom page is taken as typed, so its sides stand in for the orientation.
                if (custom) {
                    add(controlItem(width) { MmField(p.customPageWidthMm, width) { s.update(p.copy(customPageWidthMm = it)) } })
                    add(controlItem(height) { MmField(p.customPageHeightMm, height) { s.update(p.copy(customPageHeightMm = it)) } })
                } else add(segmentItem(stringResource(R.string.pref_orientation), turns, p.defaultPageOrientation) { s.update(p.copy(defaultPageOrientation = it)) })
                add(navItem(stringResource(R.string.title_paper), paper) { s.open(PrefCategory.NEW_NOTES, PrefSub.PAPER) })
            },
            caption = stringResource(R.string.pref_page),
        ),
    )
}

/** What the paper a new notebook starts with is called. */
@Composable
private fun paperName(e: Editor): String {
    val version = TemplateLibraryUi.version
    val key = e.newNoteStyle.template
    val entry = remember(version, key) { if (key == null || key == PageTemplates.NONE) null else e.templateChoices().firstOrNull { it.key == key } }
    return if (entry == null) stringResource(R.string.paper_plain) else templateName(entry.template)
}

/** The paper a new notebook starts with, picked from every template there is. */
@Composable
private fun PaperPage(e: Editor, onBack: () -> Unit) {
    val version = TemplateLibraryUi.version
    val entries = remember(version) { e.templateChoices().filter { it.source != TemplateLibrary.Source.NOTE }.sortedBy { templatePlace(it.template) } }
    val style = e.newNoteStyle
    val p = e.preferences
    val paper = style.pageColor ?: p.pageColor ?: LocalPalette.current.paper
    val mm = p.defaultPageChoice.pixels(e.documentDpi).let { (w, h) -> PageSize.pxToMm(w, e.documentDpi) to PageSize.pxToMm(h, e.documentDpi) }
    val width = GRID_THUMB_W
    val tall = width * (mm.second / mm.first).coerceIn(0.5, 2.0).toFloat()
    val shown = style.template ?: PageTemplates.NONE
    fun pick(key: String?) = e.saveNewNoteStyle(style.withTemplate(key, PageTemplates.NONE))
    PrefPage(stringResource(R.string.title_paper), onBack) {
        PanelCard(padding = PaddingValues(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)) {
            TileGrid(entries.size + 1, 4, Modifier.selectableGroup(), gap = 0.dp, rowGap = 9.dp) { i, m ->
                val entry = entries.getOrNull(i - 1)
                SheetChoice(if (entry == null) stringResource(R.string.paper_plain) else templateName(entry.template), (entry?.key ?: PageTemplates.NONE) == shown, m, onClick = { pick(entry?.key) }) {
                    Box(Modifier.size(width, tall).background(paper.toComposeColor())) {
                        if (entry != null) {
                            val drawn = TemplateDrawing.inStrip(entry, style, shown, null, null, paper, e.documentDpi)
                            rememberTemplateThumb(entry.template, TemplateThumbs.spec(entry.key, mm, drawn, thumbPx(width)), keep = true)?.let { Image(it, null, Modifier.size(width, tall)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One side of a custom page, in millimetres. The field keeps whatever is typed so a number can be
 * cleared and retyped; only a value that parses inside the settable range reaches the preference.
 */
@Composable
private fun MmField(value: Double, label: String, onChange: (Double) -> Unit) {
    var text by remember { mutableStateOf(formatMm(value)) }
    // Adopt an outside change, such as a reset, without ever rewriting what is being typed.
    LaunchedEffect(value) { if (text.trim().toDoubleOrNull() != value) text = formatMm(value) }
    PrefTextInput(
        text,
        { raw ->
            text = raw
            parseMm(raw)?.let(onChange)
        },
        Modifier.width(110.dp).semantics { contentDescription = label },
        keyboardType = KeyboardType.Decimal,
    )
}

// Text and code

@Composable
private fun textGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    return buildList {
        add(
            PrefGroup(
                listOf(
                    switchItem(stringResource(R.string.markdown_shortcuts), e.markdownInput) {
                        e.setMarkdownInputPref(it)
                        s.prefs = e.preferences
                    },
                    switchItem(stringResource(R.string.slash_commands), e.slashCommands) {
                        e.setSlashCommandsPref(it)
                        s.prefs = e.preferences
                    },
                ),
                foot = stringResource(R.string.pref_markdown_foot),
            ),
        )
        add(
            PrefGroup(
                e.customFonts.map { font ->
                    PrefItem(font.label, searchable = false) { FontRow(font) { e.removeCustomFont(font.face) } }
                } + actionItem(stringResource(R.string.pref_import_font), onClick = s.onImportFont),
                caption = stringResource(R.string.pref_fonts),
            ),
        )
        if (e.treeSitterAvailable) {
            val languages = listOf("plain" to stringResource(R.string.pref_code_plain)) + e.scmLanguages().map { it to it }
            val themeName = if (e.hasCustomCodeTheme) p.codeThemeName ?: stringResource(R.string.custom_theme) else stringResource(R.string.pref_code_theme_default)
            add(
                PrefGroup(
                    listOf(
                        choiceItem(stringResource(R.string.pref_default_code_language), languages, p.defaultCodeLanguage) { s.update(p.copy(defaultCodeLanguage = it)) },
                        controlItem(stringResource(R.string.pref_code_theme)) {
                            PrefField(themeName) { close ->
                                ChoiceMenuItem(!e.hasCustomCodeTheme, onClick = { close(); if (e.hasCustomCodeTheme) e.resetCodeTheme() }) { fg ->
                                    Text(stringResource(R.string.pref_code_theme_default), color = fg)
                                }
                                if (e.hasCustomCodeTheme) ChoiceMenuItem(true, onClick = close) { fg -> Text(themeName, color = fg) }
                                MenuDivider()
                                DropdownMenuItem(text = { Text(stringResource(R.string.pref_import_theme)) }, onClick = { close(); s.onImportCodeTheme() })
                            }
                        },
                    ),
                    caption = stringResource(R.string.pref_code),
                ),
            )
        }
    }
}

/** An imported font: its name set in itself, and a way to remove it. */
@Composable
private fun FontRow(font: com.xnotes.platform.FontCatalog.Choice, onRemove: () -> Unit) {
    val palette = LocalPalette.current
    PrefRow {
        Text(
            font.label,
            color = palette.text.toComposeColor(),
            fontSize = ROW_TEXT,
            style = TextStyle(fontFamily = font.face.toComposeFamily()),
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (font.mono) PrefValue(stringResource(R.string.pref_mono), Modifier.padding(horizontal = 8.dp))
        val remove = stringResource(R.string.pref_remove_font, font.label)
        Tooltip(remove) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRemove), contentAlignment = Alignment.Center) {
                Icon(XnotesIcons.trash, remove, tint = navInk(), modifier = Modifier.size(20.dp))
            }
        }
    }
}

// Library and files

@Composable
private fun homeGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    val words = rememberExplorerWords()
    val opens = listOf("top" to R.string.top_folder, "last" to R.string.last_folder, "shelves" to R.string.recent_and_pinned).map { (id, res) -> id to stringResource(res) }
    val dates = listOf(
        "relative" to words.daysAgo(2),
        "day" to "${words.shortWeekday(java.time.DayOfWeek.WEDNESDAY)} ${clockText(words, java.time.LocalTime.of(17, 30), true)}",
        "date" to words.dayMonthYear(16, java.time.Month.SEPTEMBER, 2026),
    )
    val trash = listOf(
        0 to stringResource(R.string.off),
        7 to pluralStringResource(R.plurals.days_count, 7, 7),
        30 to pluralStringResource(R.plurals.days_count, 30, 30),
        Preferences.TRASH_FOREVER to stringResource(R.string.until_emptied),
    ).let { known -> if (known.any { it.first == p.trashDays }) known else known + (p.trashDays to pluralStringResource(R.plurals.days_count, p.trashDays, p.trashDays)) }
    val pdfs = listOf("ask" to R.string.import_ask_short, "pdf" to R.string.import_as_pdf, "note" to R.string.import_as_note).map { (id, res) -> id to stringResource(res) }
    // Efnotes: notebooks in the app's own storage go with the app, which nothing else says.
    val own = e.browseRoot?.let { e.inAppStorage(it) } == true
    return listOf(
        PrefGroup(
            listOfNotNull(
                e.browseRoot?.let { root -> placeItem(s, if (own) stringResource(R.string.app_storage) else e.cachedRootName(root).orEmpty()) },
                choiceItem(stringResource(R.string.pref_home_opens_to), opens, p.homeOpensTo) { s.updateHome(p.copy(homeOpensTo = it)) },
            ),
            foot = if (own) stringResource(R.string.pref_notes_place_app) else null,
        ),
        PrefGroup(
            listOf(
                switchItem(stringResource(R.string.pinned_folders), p.sidebarPinned) { s.updateHome(p.copy(sidebarPinned = it)) },
                switchItem(stringResource(R.string.sync), p.sidebarSync) { s.updateHome(p.copy(sidebarSync = it)) },
            ),
            caption = stringResource(R.string.pref_sidebar_sections),
        ),
        PrefGroup(
            ExplorerLayout.entries.map { l ->
                tickItem(stringResource(l.labelRes), l in p.switcherLayouts, layoutIcon(l), several = true) {
                    // The switcher keeps at least one layout.
                    val now = s.prefs.switcherLayouts
                    val next = if (l in now) now - l else now + l
                    if (next.isNotEmpty()) s.updateHome(s.prefs.copy(switcherLayouts = ExplorerLayout.entries.filter { it in next }))
                }
            },
            caption = stringResource(R.string.pref_switcher_layouts),
        ),
        PrefGroup(
            listOf(
                choiceItem(stringResource(R.string.pref_tapping_file), listOf(false to stringResource(R.string.tap_opens), true to stringResource(R.string.tap_previews)), p.tapPreviews) { s.updateHome(p.copy(tapPreviews = it)) },
                choiceItem(stringResource(R.string.pref_dates), dates, p.dateStyle) { s.updateHome(p.copy(dateStyle = it)) },
                switchItem(stringResource(R.string.pref_show_folder_counts), p.showFolderCounts) { s.updateHome(p.copy(showFolderCounts = it)) },
                switchItem(stringResource(R.string.pref_show_extensions_title), p.showExtensions) { s.updateHome(p.copy(showExtensions = it)) },
            ),
            caption = stringResource(R.string.pref_files),
            part = 1,
        ),
        PrefGroup(
            listOf(
                choiceItem(stringResource(R.string.pref_keep_deleted), trash, p.trashDays) { s.updateHome(p.copy(trashDays = it)) },
                choiceItem(stringResource(R.string.pref_import_pdfs), pdfs, p.importPdfAs) { s.updateHome(p.copy(importPdfAs = it)) },
                switchItem(stringResource(R.string.pref_pdf_heading_bookmarks), p.pdfHeadingBookmarks) { s.updateHome(p.copy(pdfHeadingBookmarks = it)) },
            ),
            caption = stringResource(R.string.pref_trash_pdfs),
            part = 1,
        ),
    )
}

/** Where the notebooks are, and, over the library, the way to another folder; Google Drive follows the folder, so it is asked first. */
@Composable
private fun placeItem(s: PrefsState, name: String): PrefItem {
    val title = stringResource(R.string.pref_notes_place)
    val pick = s.onPickRoot ?: return valueItem(title, name)
    return PrefItem(title, words = name) {
        val sync by SyncEngine.state.collectAsState()
        var asking by remember { mutableStateOf(false) }
        navItem(title, name) { if (sync.connected) asking = true else pick() }.row()
        if (asking) SheetDialog(
            title = stringResource(R.string.sync_change_folder_title),
            onDismiss = { asking = false },
            text = stringResource(R.string.sync_change_folder_body),
            foot = { ConfirmButtons(stringResource(R.string.sync_continue), { asking = false }) { asking = false; pick() } },
        )
    }
}

// Device

/** How much memory something may take: Automatic, or from [min] by doubling to [max] MB. [mb] is the setting, 0 for Automatic. */
@Composable
private fun memoryItem(title: String, mb: Int, min: Int, max: Int, onSet: (Int) -> Unit): PrefItem {
    val stops = generateSequence(min) { it * 2 }.takeWhile { it < max }.toList() + max + listOfNotNull(mb.takeIf { it > 0 })
    return choiceItem(title, listOf(0 to stringResource(R.string.pref_automatic)) + stops.distinct().sorted().map { it to stringResource(R.string.pref_mb, it) }, mb.coerceAtLeast(0), onSelect = onSet)
}

@Composable
private fun deviceGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    val page = stringResource(PrefCategory.DEVICE.title)
    return listOf(
        PrefGroup(
            listOfNotNull(
                memoryItem(stringResource(R.string.pref_cache_memory), p.cacheMemoryMb, com.xnotes.canvas.CacheBudget.MIN_MB, e.maxCacheMemoryMb()) { s.update(p.copy(cacheMemoryMb = it)) },
                // Without tabs nothing is kept off screen for it to bound.
                if (p.openInTabs) memoryItem(stringResource(R.string.pref_tab_memory), p.tabMemoryMb, com.xnotes.core.tabs.TabBudget.MIN_MB, e.maxTabMemoryMb()) { s.update(p.copy(tabMemoryMb = it)) } else null,
                switchItem(stringResource(R.string.pref_front_buffering), !p.disableFrontBuffering) { s.update(p.copy(disableFrontBuffering = !it)) },
            ),
            foot = stringResource(R.string.pref_front_buffering_foot),
        ),
        PrefGroup(
            listOf(
                actionItem(stringResource(R.string.pref_export_settings)) { s.onBackup(true) },
                actionItem(stringResource(R.string.pref_import_settings)) { s.onBackup(false) },
            ),
            caption = stringResource(R.string.pref_backup),
        ),
        PrefGroup(
            listOf(
                askedItem(stringResource(R.string.pref_reset_this_page), stringResource(R.string.pref_reset_ask, page), stringResource(R.string.pref_reset_ask_body), danger = false) { resetPage(s, PrefCategory.DEVICE) },
                askedItem(stringResource(R.string.pref_reset_everything), stringResource(R.string.pref_reset_everything_ask), stringResource(R.string.pref_reset_everything_body), danger = true) { resetEverything(s) },
            ),
            caption = stringResource(R.string.reset),
            foot = stringResource(R.string.pref_reset_everything_foot),
        ),
    )
}

/** Efnotes: the passcode of the notebooks that have one, and which those are; the ones in the trash are left out. */
@Composable
private fun lockGroups(s: PrefsState): List<PrefGroup> {
    val lock = s.editor.lock
    if (!lock.hasCode) return listOf(
        PrefGroup(listOf(actionItem(stringResource(R.string.lock_new_more)) { lock.withCode {} }), foot = stringResource(R.string.lock_foot)),
    )
    val context = androidx.compose.ui.platform.LocalContext.current
    val finger = remember { com.xnotes.platform.Fingerprint.ready(context) }
    val take = stringResource(R.string.lock_take)
    return listOfNotNull(
        PrefGroup(
            listOfNotNull(
                if (finger) switchItem(stringResource(R.string.lock_by_fingerprint), lock.fingerprint) { lock.fingerprint = it } else null,
                navItem(stringResource(R.string.lock_change)) { lock.changeCode() },
            ),
            foot = stringResource(R.string.lock_foot),
        ),
        lock.keys.filterNot(NoteLock::hidden).takeIf { it.isNotEmpty() }?.let { keys ->
            PrefGroup(
                keys.map { key -> controlItem(NoteLock.nameOf(key)) { AccentWord(take, Modifier.offset(x = 12.dp)) { lock.passKey(key) { lock.setLockedKey(key, false) } } } },
                caption = stringResource(R.string.lock_locked_notes),
            )
        },
    )
}

/** An [actionItem] that asks [title] before it does what it says. */
private fun askedItem(label: String, title: String, text: String, danger: Boolean, onReset: () -> Unit) = PrefItem(label) {
    var asking by remember { mutableStateOf(false) }
    actionItem(label, danger) { asking = true }.row()
    if (asking) AskReset(title, text, { asking = false }, onReset)
}

// About

@Composable
internal fun aboutGroups(s: PrefsState): List<PrefGroup> = listOf(
    PrefGroup(
        listOf(
            navItem(stringResource(R.string.privacy)) { s.open(PrefCategory.ABOUT, PrefSub.PRIVACY) },
            navItem(stringResource(R.string.licences)) { s.open(PrefCategory.ABOUT, PrefSub.LICENCES) },
        ),
    ),
)
