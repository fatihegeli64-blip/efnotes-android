package com.xnotes.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.Motion
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import com.xnotes.platform.sync.SyncEngine
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.xnotes.core.tools.ToolbarItem
import com.xnotes.core.tools.ToolbarLayout
import com.xnotes.settings.ToolbarLook
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import androidx.compose.ui.res.stringResource
import com.xnotes.R
import com.xnotes.core.model.Orientation
import com.xnotes.core.model.PageSize
import com.xnotes.core.util.NameTemplate
import com.xnotes.settings.SwatchRole
import com.xnotes.core.model.Rgba
import com.xnotes.settings.CornerStyle
import com.xnotes.settings.Desk
import com.xnotes.settings.ExplorerLayout
import com.xnotes.core.tools.InkPalette
import com.xnotes.settings.Preferences
import com.xnotes.settings.Settings
import com.xnotes.settings.ToolbarPosition
import com.xnotes.settings.ToolbarSize

/*
 * What each Preferences page holds. A page is a list of groups, each a card of rows, so the pane
 * can draw it whole or pull single rows out for search.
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
    PrefCategory.HOME -> homeGroups(s)
    PrefCategory.SYNC -> syncGroups(s)
    PrefCategory.DEVICE -> deviceGroups(s)
}

/** What a page's Reset puts back: the defaults of what it holds. Device has a card of its own for it, beside the one for everything. */
internal fun pageReset(s: PrefsState, c: PrefCategory): (() -> Unit)? = if (c == PrefCategory.DEVICE) null else ({ resetPage(s, c) })

/** A page a row opens. */
@Composable
internal fun SubPage(s: PrefsState, sub: PrefSub, onBack: () -> Unit) {
    when (sub) {
        PrefSub.NOTE_TOOLBAR -> ToolbarArrangePage(s.editor, canvas = false, onBack)
        PrefSub.CANVAS_TOOLBAR -> ToolbarArrangePage(s.editor, canvas = true, onBack)
        PrefSub.COLOUR_NAMES -> ColourNamesPage(s.editor, onBack)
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
                cornerStyle = d.cornerStyle,
                liquidGlass = d.liquidGlass,
                glassIntensity = d.glassIntensity,
            ),
        )
        PrefCategory.TOOLBAR -> {
            s.updateHome(p.copy(toolbarLook = d.toolbarLook))
            s.editor.applyToolbarColorCount(Settings().toolbarColorCount)
        }
        PrefCategory.PEN -> s.update(
            p.copy(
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
        PrefCategory.HOME -> s.updateHome(
            p.copy(
                homeOpensTo = d.homeOpensTo,
                sidebarRecent = d.sidebarRecent,
                sidebarPinned = d.sidebarPinned,
                sidebarColours = d.sidebarColours,
                sidebarTrash = d.sidebarTrash,
                sidebarSync = d.sidebarSync,
                switcherLayouts = d.switcherLayouts,
                tapPreviews = d.tapPreviews,
                dateStyle = d.dateStyle,
                showFolderCounts = d.showFolderCounts,
                showExtensions = d.showExtensions,
                trashDays = d.trashDays,
                importPdfAs = d.importPdfAs,
                pdfHeadingBookmarks = d.pdfHeadingBookmarks,
            ),
        )
        PrefCategory.SYNC -> s.updateHome(
            p.copy(syncDownloads = d.syncDownloads, syncInterval = d.syncInterval, syncWifiOnly = d.syncWifiOnly),
        )
        PrefCategory.DEVICE -> s.update(
            p.copy(
                cacheMemoryMb = d.cacheMemoryMb,
                tabMemoryMb = d.tabMemoryMb,
                disableFrontBuffering = d.disableFrontBuffering,
            ),
        )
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
    Desk.NIGHT -> R.string.look_desk_night
}

/** The space between the cards of a page meant to be seen whole. */
private val CLOSE_CARDS = 8.dp

/** The air within such a card. */
private val CLOSE_CARD = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp)

@Composable
private fun appearanceGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val modes = listOf("light" to R.string.look_mode_light, "dark" to R.string.look_mode_dark, "oled" to R.string.look_mode_black, "system" to R.string.look_mode_auto)
        .map { (id, name) -> id to stringResource(name) }
    val desks = Desk.entries.map { it to stringResource(deskName(it)) }
    val corners = listOf(
        Triple(CornerStyle.SHARP, stringResource(R.string.corners_sharp), 0.dp),
        Triple(CornerStyle.ROUNDED, stringResource(R.string.corners_rounded), 6.dp),
        Triple(CornerStyle.SOFT, stringResource(R.string.corners_soft), 14.dp),
    )
    val colour = stringResource(R.string.look_theme_colour)
    val mode = stringResource(R.string.look_mode)
    val desk = stringResource(R.string.look_desk)
    val corner = stringResource(R.string.pref_corners)
    @Composable
    fun modeChoice() = PictureSegments(modes.map { it.second }, modes.indexOfFirst { it.first == p.uiAppearance }, { s.update(p.copy(uiAppearance = modes[it].first)) }) { i, ink ->
        when (modes[i].first) {
            "light" -> Icon(XnotesIcons.sun, null, tint = ink, modifier = Modifier.size(17.dp))
            "dark" -> Icon(XnotesIcons.moon, null, tint = ink, modifier = Modifier.size(17.dp))
            "oled" -> Dot(ink, 14.dp)
            else -> Icon(XnotesIcons.contrast, null, tint = ink, modifier = Modifier.size(17.dp))
        }
    }
    @Composable
    fun deskChoice() = Later(2, deskTileHeight() * 2 + 8.dp) {
        TileGrid(desks.size, 4, gap = 8.dp) { i, m ->
            val (id, name) = desks[i]
            DeskTile(id, name, p.deskStyle == id, m) { s.update(p.copy(deskStyle = id)) }
        }
    }
    @Composable
    fun cornerChoice() = PictureSegments(corners.map { it.second }, corners.indexOfFirst { it.first == p.cornerStyle }, { s.updateHome(p.copy(cornerStyle = corners[it].first)) }) { i, ink ->
        CornerPicture(corners[i].third, ink)
    }
    // Below Android 12 nothing can blur behind the chrome, so glass is not offered there.
    val glass = if (Build.VERSION.SDK_INT >= 31) glassItem(p) { s.updateHome(it) } else null
    return listOf(
        PrefGroup(listOf(PrefItem("", searchable = false) { LookPreview(p) }), bare = true, part = 0, body = { LookPreview(p) }),
        PrefGroup(listOf(blockItem(colour, words = stringResource(R.string.pref_theme)) { ThemeColours(p, s::update) }), top = CLOSE_CARDS, part = 0) {
            Column(Modifier.padding(CLOSE_CARD)) {
                CardLabel(colour, end = themeColourName(p))
                ThemeColours(p, s::update)
            }
        },
        PrefGroup(listOf(blockItem(desk, words = desks.joinToString(" ") { it.second }) { deskChoice() }), top = CLOSE_CARDS, part = 0) {
            Column(Modifier.padding(CLOSE_CARD)) {
                CardLabel(desk, note = stringResource(R.string.look_desk_note))
                deskChoice()
            }
        },
        PrefGroup(listOf(blockItem(mode, words = modes.joinToString(" ") { it.second } + " OLED") { modeChoice() }), top = CLOSE_CARDS, part = 0) {
            Column(Modifier.padding(CLOSE_CARD)) {
                CardLabel(mode)
                modeChoice()
            }
        },
        PrefGroup(listOfNotNull(blockItem(corner, words = corners.joinToString(" ") { it.second }) { cornerChoice() }, glass), top = CLOSE_CARDS, part = 0) {
            Column(Modifier.padding(CLOSE_CARD)) {
                CardLabel(corner)
                cornerChoice()
            }
            glass?.row?.invoke()
        },
    )
}

private val SEGMENT_HIGH = 40.dp

/** A few short answers side by side, each a [picture] in the ink it is given beside its name; a narrow page leaves the pictures out. */
@Composable
private fun PictureSegments(names: List<String>, selected: Int, onSelect: (Int) -> Unit, picture: @Composable (index: Int, ink: Color) -> Unit) {
    val palette = LocalPalette.current
    val narrow = LocalPrefNarrow.current
    Later(3, SEGMENT_HIGH + 6.dp) {
        PanelSegmented(names.size, selected, onSelect, height = SEGMENT_HIGH, raised = true) { i, on ->
            val ink by animateColorAsState((if (on) palette.accent else palette.textDim).toComposeColor(), Motion.medium(), label = "segmentInk")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!narrow) picture(i, ink)
                Text(names[i], color = ink, fontSize = 13.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Liquid glass on one row: whether the bar and the menus are glass, and, while they are, how clear or tinted. */
@Composable
private fun glassItem(p: Preferences, update: (Preferences) -> Unit): PrefItem {
    val title = stringResource(R.string.pref_glass)
    val desc = stringResource(R.string.pref_glass_desc)
    val strength = stringResource(R.string.pref_intensity)
    val name = stringResource(
        when {
            p.glassIntensity == Preferences.GLASS_DEFAULT -> R.string.glass_default
            p.glassIntensity < Preferences.GLASS_DEFAULT -> R.string.glass_more_clear
            else -> R.string.glass_more_tinted
        },
    )
    return PrefItem(title, desc, words = strength) {
        val palette = LocalPalette.current
        val dim = palette.textDim.toComposeColor()
        PrefRow(onClick = { update(p.copy(liquidGlass = !p.liquidGlass)) }, checked = p.liquidGlass) {
            PrefLabel(title, desc, stringResource(R.string.pref_glass_info), modifier = Modifier.weight(1f))
            RowSwitch(p.liquidGlass)
        }
        if (p.liquidGlass) Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.glass_clear), color = dim, fontSize = 12.sp, maxLines = 1)
                Slider(
                    value = p.glassIntensity.toFloat(),
                    onValueChange = { v ->
                        // One sweep from more clear to more tinted, as iOS has it, held at Default near the middle.
                        val at = Math.round(v)
                        update(p.copy(glassIntensity = if (kotlin.math.abs(at - Preferences.GLASS_DEFAULT) <= GLASS_DETENT) Preferences.GLASS_DEFAULT else at))
                    },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f).height(36.dp).semanticsLabel(strength),
                )
                Text(stringResource(R.string.glass_tinted), color = dim, fontSize = 12.sp, maxLines = 1)
                Text(name, color = palette.accent.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(92.dp))
            }
            if (Build.VERSION.SDK_INT < 33) Text(stringResource(R.string.glass_blur_only), color = dim, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

// Toolbar

@Composable
private fun toolbarGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    // The look, like the colour count, is one setting for both bars.
    val look = p.toolbarLook
    val styles = listOf(false to stringResource(R.string.toolbar_docked), true to stringResource(R.string.toolbar_floating))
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
    val style = stringResource(R.string.pref_toolbar_style)
    val place = stringResource(R.string.pref_toolbar_position)
    val size = stringResource(R.string.pref_toolbar_size)
    val styleInfo = stringResource(R.string.pref_toolbar_style_desc)
    val placeInfo = stringResource(R.string.pref_toolbar_position_info)
    fun tools(l: ToolbarLayout) = l.sections.flatMap { sec -> sec.visibleEntries.map { it.item } }
    val sizeItem = segmentItem(size, sizes, look.size, width = 330.dp) { setLook(look.copy(size = it)) }
    // How many colours a bar shows only matters on a bar that shows them: the notes' keeps them in the pen menu unless asked for.
    val noteColours = ToolbarItem.COLORS in tools(e.toolbarLayout)
    val countItem = if (!noteColours && ToolbarItem.COLORS !in tools(e.canvasToolbarLayout)) null else sliderItem(
        stringResource(if (noteColours) R.string.pref_toolbar_colours else R.string.pref_toolbar_colours_canvas),
        "${e.toolbarColorCount}",
        e.toolbarColorCount.toFloat(),
        1f..InkPalette.MAX_SWATCHES.toFloat(),
        steps = InkPalette.MAX_SWATCHES - 2,
        label = 210.dp,
    ) { e.applyToolbarColorCount(Math.round(it)) }
    return listOf(
        PrefGroup(
            listOfNotNull(
                choiceItem(style, styles, look.floating, styleInfo) { setLook(look.copy(floating = it)) },
                choiceItem(place, positions, look.position, info = placeInfo) { setLook(look.copy(position = it)) },
                sizeItem,
                countItem,
            ),
            // The page shows the bar as it will stand, over a picture of every choice.
            body = {
                ToolbarPreview(look, if (noteColours) e.toolbarColors.take(e.toolbarColorCount).map { it.toComposeColor() } else emptyList())
                val narrow = LocalPrefNarrow.current
                @Composable
                fun stylePart(m: Modifier) = Column(m) {
                    CardLabel(style, info = styleInfo)
                    TileGrid(2, 2) { i, tile ->
                        val floating = i == 0
                        PictureTile(styles.first { it.first == floating }.second, look.floating == floating, tile, onClick = { setLook(look.copy(floating = floating)) }) { BarEdgePicture(ToolbarPosition.TOP, docked = !floating) }
                    }
                }
                @Composable
                fun placePart(m: Modifier) = Column(m) {
                    CardLabel(place, info = placeInfo)
                    TileGrid(positions.size, positions.size) { i, tile ->
                        val (edge, name) = positions[i]
                        PictureTile(name, look.position == edge, tile, onClick = { setLook(look.copy(position = edge)) }) { BarEdgePicture(edge) }
                    }
                }
                Part(1) {
                    if (narrow) Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        stylePart(Modifier.fillMaxWidth())
                        placePart(Modifier.fillMaxWidth())
                    } else Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        stylePart(Modifier.weight(1f))
                        placePart(Modifier.weight(2f))
                    }
                }
                Part(2) {
                    CardDivider()
                    sizeItem.row()
                    if (countItem != null) {
                        CardDivider()
                        countItem.row()
                    }
                }
            },
        ),
        PrefGroup(
            listOf(
                navItem(
                    stringResource(R.string.pref_note_toolbar), toolbarSummary(e.toolbarLayout), XnotesIcons.notebook,
                    trailing = { if (!LocalPrefNarrow.current) ToolStrip(tools(e.toolbarLayout)) },
                ) { s.open(PrefCategory.TOOLBAR, PrefSub.NOTE_TOOLBAR) },
                navItem(
                    stringResource(R.string.pref_canvas_toolbar), toolbarSummary(e.canvasToolbarLayout), XnotesIcons.canvas,
                    trailing = { if (!LocalPrefNarrow.current) ToolStrip(tools(e.canvasToolbarLayout)) },
                ) { s.open(PrefCategory.TOOLBAR, PrefSub.CANVAS_TOOLBAR) },
            ),
            caption = stringResource(R.string.pref_arrange_tools),
            part = 3,
        ),
    )
}

// Pen and stylus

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

/** The icon a held or tapped choice is led by; None has none. */
private fun gestureIcon(id: String): ImageVector? = when (id) {
    "eraser", "toggle_eraser" -> XnotesIcons.eraser
    "pan", "toggle_pan" -> XnotesIcons.pan
    "select" -> XnotesIcons.select
    "undo" -> XnotesIcons.undo
    "redo" -> XnotesIcons.redo
    "toggle_lasso" -> XnotesIcons.lasso
    "toggle_previous" -> XnotesIcons.restore
    "hide_tabs" -> XnotesIcons.tabs
    "debug" -> XnotesIcons.bug
    else -> null
}

@Composable
private fun penGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val holds = penButtonOptions.map { (id, res) -> id to stringResource(res) }
    val clicks = tapGestureOptions.map { (id, res) -> id to stringResource(res) }
    val held = stringResource(R.string.pref_while_held)
    val clicked = stringResource(R.string.pref_on_a_click)
    @Composable
    fun hold(first: Boolean, m: Modifier = Modifier.width(prefFieldWidth())) = (if (first) p.penButtonTool else p.penButton2Tool).let { now ->
        ChoiceField(holds, now, m, icon = gestureIcon(now)) { s.update(if (first) p.copy(penButtonTool = it) else p.copy(penButton2Tool = it)) }
    }
    @Composable
    fun click(first: Boolean, m: Modifier = Modifier.width(prefFieldWidth())) = (if (first) p.stylusButtonTap else p.stylusButton2Tap).let { now ->
        ChoiceField(clicks, now, m, icon = gestureIcon(now)) { s.update(if (first) p.copy(stylusButtonTap = it) else p.copy(stylusButton2Tap = it)) }
    }
    // Each side button arms a tool while held, and runs an action on a click of it.
    val names = listOf(stringResource(R.string.pref_side_button_1), stringResource(R.string.pref_side_button_2))
    val buttons = listOf(true, false).mapIndexed { i, first -> pairItem(names[i], words = "$held $clicked", first = { hold(first) }, second = { click(first) }) }
    // Only the eraser and pan work from a hover, so the switch shows once a button holds one.
    val hover = if (listOf(p.penButtonTool, p.penButton2Tool).any { it == "eraser" || it == "pan" }) {
        switchItem(stringResource(R.string.pref_hover), p.penButtonHover, stringResource(R.string.pref_hover_desc), stringResource(R.string.pref_hover_info), XnotesIcons.penHover) {
            s.update(p.copy(penButtonHover = it))
        }
    } else null
    return listOf(
        PrefGroup(
            buttons + listOfNotNull(hover),
            caption = stringResource(R.string.pref_side_buttons),
            head = { TableHead(held, clicked) },
            body = {
                val accent = LocalPalette.current.accent.toComposeColor()
                val second = accent.copy(alpha = 0.55f).compositeOver(cardFill())
                Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) { StylusPicture(second) }
                Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    @Composable
                    fun button(n: Int, m: Modifier) = InsetCard(m) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            NumberDot(n, if (n == 1) accent else second)
                            Text(names[n - 1], color = LocalPalette.current.text.toComposeColor(), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                        FieldCaption(held, top = 12.dp)
                        hold(n == 1, Modifier.fillMaxWidth())
                        FieldCaption(clicked, top = 12.dp)
                        click(n == 1, Modifier.fillMaxWidth())
                    }
                    SideBySide(a = { button(1, it) }, b = { button(2, it) })
                }
                if (hover != null) {
                    CardDivider()
                    hover.row()
                }
            },
        ),
        PrefGroup(
            listOf(
                choiceItem(stringResource(R.string.pref_stylus_double_tap), clicks, p.stylusDoubleTap, stringResource(R.string.pref_double_tap_desc), icon = XnotesIcons.stylus, lead = gestureIcon(p.stylusDoubleTap)) {
                    s.update(p.copy(stylusDoubleTap = it))
                },
                switchItem(
                    stringResource(R.string.pref_snap_shapes), p.detectShapes, stringResource(R.string.pref_snap_shapes_desc), icon = XnotesIcons.shape,
                    picture = { if (!LocalPrefNarrow.current) SnapPicture() },
                ) { s.update(p.copy(detectShapes = it)) },
            ),
            caption = stringResource(R.string.pref_pen_tip),
        ),
    )
}

// Touch and keys

@Composable
private fun touchGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val taps = tapGestureOptions.map { (id, res) -> id to stringResource(res) }
    val pans = listOf(
        "single" to stringResource(R.string.pref_pan_one),
        "double" to stringResource(R.string.pref_pan_two),
        "none" to stringResource(R.string.off),
    )
    // The page names the fingers on their pictures; search has only the row to say it in.
    val names = listOf(stringResource(R.string.pref_two_finger_tap), stringResource(R.string.pref_three_finger_tap), stringResource(R.string.pref_four_finger_tap))
    val fingers = listOf(stringResource(R.string.pref_fingers_2), stringResource(R.string.pref_fingers_3), stringResource(R.string.pref_fingers_4))
    val now = listOf(p.twoFingerTap, p.threeFingerTap, p.fourFingerTap)
    fun set(i: Int, id: String) = s.update(when (i) { 0 -> p.copy(twoFingerTap = id); 1 -> p.copy(threeFingerTap = id); else -> p.copy(fourFingerTap = id) })
    return listOf(
        PrefGroup(
            listOf(
                switchItem(stringResource(R.string.pref_draw_finger), p.fingerDraws, stringResource(R.string.pref_draw_finger_desc), icon = XnotesIcons.touch) { s.update(p.copy(fingerDraws = it)) },
                switchItem(stringResource(R.string.pref_scroll_momentum), p.scrollMomentum, stringResource(R.string.pref_scroll_momentum_desc), icon = XnotesIcons.glide) { s.update(p.copy(scrollMomentum = it)) },
                segmentItem(stringResource(R.string.pref_zoom_lock_pan), pans, p.zoomLockPan, stringResource(R.string.pref_zoom_lock_pan_desc), icon = XnotesIcons.lock, width = 300.dp) { s.update(p.copy(zoomLockPan = it)) },
            ),
            caption = stringResource(R.string.pref_finger),
        ),
        PrefGroup(
            names.mapIndexed { i, name -> choiceItem(name, taps, now[i], lead = gestureIcon(now[i])) { set(i, it) } },
            caption = stringResource(R.string.pref_taps),
            hint = stringResource(R.string.pref_taps_hint),
            bare = true,
            body = {
                @Composable
                fun count(i: Int, modifier: Modifier) = Text(fingers[i], color = LocalPalette.current.text.toComposeColor(), fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = modifier)

                @Composable
                fun choice(i: Int, modifier: Modifier) = ChoiceField(taps, now[i], modifier, icon = gestureIcon(now[i])) { set(i, it) }
                // Beside each other the three are pictures over a field; one under the other they are rows.
                if (LocalPrefNarrow.current) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (i in names.indices) PanelCard(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FingersPicture(i + 2)
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                count(i, Modifier.padding(bottom = 8.dp))
                                choice(i, Modifier.fillMaxWidth())
                            }
                        }
                    }
                } else TileGrid(names.size, names.size, gap = 12.dp) { i, m ->
                    PanelCard(m, padding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 14.dp)) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            FingersPicture(i + 2)
                            count(i, Modifier.padding(top = 8.dp, bottom = 12.dp))
                            choice(i, Modifier.fillMaxWidth())
                        }
                    }
                }
            },
        ),
        PrefGroup(
            listOf(switchItem(stringResource(R.string.pref_volume_keys_turn_pages), p.volumeKeysTurnPages, stringResource(R.string.pref_volume_keys_desc), icon = XnotesIcons.volume) { s.update(p.copy(volumeKeysTurnPages = it)) }),
            caption = stringResource(R.string.pref_keys),
        ),
    )
}

// Notes

/** A zoom limit's choices: [none] first when the limit can be off, then [stops] in [range], with [current] kept among them. */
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
    @Composable
    fun noteLow(m: Modifier = Modifier.width(prefFieldWidth())) = ChoiceField(noteSmallest, if (p.minZoomEnabled) p.minZoomPercent else 0, m) {
        s.update(if (it == 0) p.copy(minZoomEnabled = false) else p.copy(minZoomEnabled = true, minZoomPercent = it))
    }
    @Composable
    fun noteHigh(m: Modifier = Modifier.width(prefFieldWidth())) = ChoiceField(noteLargest, if (p.maxZoomEnabled) p.maxZoomPercent else 0, m) {
        s.update(if (it == 0) p.copy(maxZoomEnabled = false) else p.copy(maxZoomEnabled = true, maxZoomPercent = it))
    }
    @Composable
    fun canvasLow(m: Modifier = Modifier.width(prefFieldWidth())) = ChoiceField(canvasSmallest, p.canvasMinZoomPercent, m) { s.update(p.copy(canvasMinZoomPercent = it)) }
    @Composable
    fun canvasHigh(m: Modifier = Modifier.width(prefFieldWidth())) = ChoiceField(canvasLargest, p.canvasMaxZoomPercent, m) { s.update(p.copy(canvasMaxZoomPercent = it)) }

    val margin = stringResource(R.string.pref_page_margin)
    val marginInfo = stringResource(R.string.pref_page_margin_info)
    val marginText = stringResource(R.string.pref_px, p.sideMargin.toInt())
    fun setMargin(v: Float) = s.update(p.copy(sideMargin = Math.round(v).toDouble()))
    val borders = switchItem(stringResource(R.string.pref_hide_page_borders), p.hidePageBorders, stringResource(R.string.pref_hide_page_borders_desc)) { s.update(p.copy(hidePageBorders = it)) }
    // Efnotes: it colours every notebook without a colour of its own, the old ones too, so it stands here and not under New notebooks.
    val colour = stringResource(R.string.pref_page_colour)
    val colourDesc = stringResource(R.string.pref_page_colour_desc)
    val paper = PrefItem(colour, colourDesc) {
        PrefRow {
            PrefLabel(colour, colourDesc, modifier = Modifier.weight(1f))
            Box(Modifier.width(if (LocalPrefNarrow.current) 200.dp else 270.dp)) { PageColourSegments(p.pageColor, e.swatches(SwatchRole.PAPER).first()) { s.update(p.copy(pageColor = it)) } }
        }
    }
    return listOf(
        PrefGroup(
            listOf(
                switchItem(stringResource(R.string.pref_start_fullscreen), e.fullscreen, stringResource(R.string.pref_start_fullscreen_desc), icon = XnotesIcons.fullscreen) { e.setFullscreenPref(it) },
                switchItem(stringResource(R.string.pref_open_in_tabs), p.openInTabs, stringResource(R.string.pref_open_in_tabs_desc), icon = XnotesIcons.tabs) { s.update(p.copy(openInTabs = it)) },
                switchItem(stringResource(R.string.pref_keep_screen_on_title), p.keepScreenOn, stringResource(R.string.pref_keep_screen_on_desc), icon = XnotesIcons.eye) {
                    s.update(p.copy(keepScreenOn = it))
                },
            ),
            caption = stringResource(R.string.pref_when_opened),
        ),
        PrefGroup(
            listOf(sliderItem(margin, marginText, p.sideMargin.toFloat(), 0f..64f, info = marginInfo, onChange = ::setMargin), borders, paper),
            caption = stringResource(R.string.pref_pages),
            // The page shows the margin on an open book as it is dragged.
            body = {
                @Composable
                fun settings(m: Modifier) = Column(m) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PrefLabel(margin, info = marginInfo, modifier = Modifier.weight(1f))
                            Text(marginText, color = LocalPalette.current.accent.toComposeColor(), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        Slider(value = p.sideMargin.toFloat().coerceIn(0f, 64f), onValueChange = ::setMargin, valueRange = 0f..64f, modifier = Modifier.fillMaxWidth().height(36.dp).semanticsLabel(margin))
                    }
                    CardDivider()
                    borders.row()
                }
                @Composable
                fun picture(m: Modifier) = Box(m.background(previewWash()).padding(vertical = 16.dp), contentAlignment = Alignment.Center) { MarginPicture(p.sideMargin.toFloat(), !p.hidePageBorders) }
                if (LocalPrefNarrow.current) {
                    picture(Modifier.fillMaxWidth())
                    settings(Modifier.fillMaxWidth())
                } else Row(Modifier.height(IntrinsicSize.Min)) {
                    picture(Modifier.width(196.dp).fillMaxHeight())
                    settings(Modifier.weight(1f))
                }
                CardDivider()
                paper.row()
            },
        ),
        PrefGroup(
            listOf(
                pairItem(notes, words = "$smallest $largest", first = { noteLow() }, second = { noteHigh() }),
                pairItem(canvases, words = "$smallest $largest", first = { canvasLow() }, second = { canvasHigh() }),
            ),
            caption = stringResource(R.string.title_zoom_limits),
            info = stringResource(R.string.pref_zoom_limits_info),
            head = { TableHead(smallest, largest) },
            body = {
                @Composable
                fun limits(icon: ImageVector, name: String, m: Modifier, low: @Composable (Modifier) -> Unit, high: @Composable (Modifier) -> Unit) = InsetCard(m) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(icon, null, tint = LocalPalette.current.accent.toComposeColor(), modifier = Modifier.size(19.dp))
                        Text(name, color = LocalPalette.current.text.toComposeColor(), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) { FieldCaption(smallest); low(Modifier.fillMaxWidth()) }
                        Column(Modifier.weight(1f)) { FieldCaption(largest); high(Modifier.fillMaxWidth()) }
                    }
                }
                Box(Modifier.padding(14.dp)) {
                    SideBySide(
                        a = { m -> limits(XnotesIcons.notebook, notes, m, { noteLow(it) }, { noteHigh(it) }) },
                        b = { m -> limits(XnotesIcons.canvas, canvases, m, { canvasLow(it) }, { canvasHigh(it) }) },
                    )
                }
            },
        ),
    )
}

// New notes

/** One-tap filename templates offered beside the typed one. */
private val NAME_PRESETS = listOf(NameTemplate.DEFAULT, "Defter YYYY-MM-DD", "Defter YYYY-MM-DD HH-mm")

/** The page sizes in the order they are offered: the usual ones first, your own last. */
private val PAGE_SIZES = PageSize.entries.filter { it != PageSize.CUSTOM } + PageSize.CUSTOM

@Composable
private fun newNotesGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    val filename = stringResource(R.string.pref_filename)
    val size = stringResource(R.string.pref_page_size)
    val turn = stringResource(R.string.pref_orientation)
    val landscape = p.defaultPageOrientation == Orientation.LANDSCAPE
    val custom = p.defaultPageSize == PageSize.CUSTOM
    val turns = listOf(
        Orientation.PORTRAIT to stringResource(R.string.orientation_portrait),
        Orientation.LANDSCAPE to stringResource(R.string.orientation_landscape),
    )

    @Composable
    fun sizeTiles() = Column {
        TileGrid(PAGE_SIZES.size, if (LocalPrefNarrow.current) 4 else PAGE_SIZES.size, gap = 8.dp) { i, m ->
            val it = PAGE_SIZES[i]
            // The slides go by their proportion here; the picture says the rest.
            val name = when (it) { PageSize.SLIDE_16_9 -> "16:9"; PageSize.SLIDE_4_3 -> "4:3"; else -> pageSizeLabel(it) }
            val on = p.defaultPageSize == it
            PictureTile(name, on, m, onClick = { s.update(p.copy(defaultPageSize = it)) }) {
                if (it == PageSize.CUSTOM) PageShape(228.0, 290.0, on, dashed = true)
                else PageShape(if (landscape) it.longMm else it.shortMm, if (landscape) it.shortMm else it.longMm, on)
            }
        }
        // A custom page is taken as typed, so its sides stand in for the orientation.
        if (custom) Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column {
                FieldCaption(stringResource(R.string.width_mm))
                MmField(p.customPageWidthMm, stringResource(R.string.width_mm)) { s.update(p.copy(customPageWidthMm = it)) }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                FieldCaption(stringResource(R.string.height_mm))
                MmField(p.customPageHeightMm, stringResource(R.string.height_mm)) { s.update(p.copy(customPageHeightMm = it)) }
            }
        }
    }
    val sizeItem = blockItem(size, words = PAGE_SIZES.joinToString(" ") { it.displayName }) { sizeTiles() }
    val rest = buildList {
        if (!custom) add(PrefItem(turn, words = turns.joinToString(" ") { it.second }) {
            PrefRow {
                PrefLabel(turn, modifier = Modifier.weight(1f))
                Box(Modifier.width(if (LocalPrefNarrow.current) 200.dp else 270.dp)) {
                    PanelSegmented(turns.size, turns.indexOfFirst { it.first == p.defaultPageOrientation }, { s.update(p.copy(defaultPageOrientation = turns[it].first)) }) { i, on ->
                        SegmentLabel(turns[i].second, on) { ink -> Icon(XnotesIcons.sheet, null, tint = ink, modifier = Modifier.size(16.dp).rotate(if (i == 1) 90f else 0f)) }
                    }
                }
            }
        })
    }

    @Composable
    fun nameFields(m: Modifier) = Column(m) {
        CardLabel(filename, info = stringResource(R.string.pref_filename_template_help))
        PrefTextInput(p.newNoteNameTemplate, { s.update(p.copy(newNoteNameTemplate = it)) }, Modifier.fillMaxWidth(), placeholder = NameTemplate.DEFAULT)
        Text(
            stringResource(R.string.pref_next_note, "${e.newNoteStem(emptySet())}${com.xnotes.core.util.DocumentKind.NOTE.suffix}"),
            color = LocalPalette.current.textDim.toComposeColor(), fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 16.dp),
        )
        CardLabel(stringResource(R.string.pref_presets))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NAME_PRESETS.forEach { t -> PresetName(e.noteStem(t, emptySet()), t == p.newNoteNameTemplate) { s.update(p.copy(newNoteNameTemplate = t)) } }
        }
    }
    val pageLine = if (custom) stringResource(R.string.page_size_mm, formatMm(p.customPageWidthMm), formatMm(p.customPageHeightMm))
    else stringResource(R.string.pref_page_look, pageSizeLabel(p.defaultPageSize), turns.first { it.first == p.defaultPageOrientation }.second.lowercase())
    return listOf(
        PrefGroup(
            listOf(PrefItem(filename, words = stringResource(R.string.pref_presets)) { nameFields(Modifier.fillMaxWidth().padding(16.dp)) }),
            // The page the next note opens on, beside its name.
            body = {
                @Composable
                fun preview(m: Modifier) = Column(
                    m.background(previewWash()).padding(vertical = 20.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    val (w, h) = when {
                        custom -> p.customPageWidthMm to p.customPageHeightMm
                        landscape -> p.defaultPageSize.longMm to p.defaultPageSize.shortMm
                        else -> p.defaultPageSize.shortMm to p.defaultPageSize.longMm
                    }
                    val k = minOf(168.0 / w.coerceAtLeast(1.0), 172.0 / h.coerceAtLeast(1.0))
                    val paper = p.pageColor?.toComposeColor() ?: LocalPalette.current.let { if (it.isDark) it.surface.toComposeColor() else PREVIEW_PAPER }
                    Box(Modifier.size((w * k).dp.coerceAtLeast(6.dp), (h * k).dp.coerceAtLeast(6.dp)).paintedShade(8.dp, RoundedCornerShape(4.dp)).background(paper, RoundedCornerShape(4.dp)))
                    Text(
                        e.newNoteStem(emptySet()), color = LocalPalette.current.text.toComposeColor(), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                    Text(pageLine, color = LocalPalette.current.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
                if (LocalPrefNarrow.current) {
                    preview(Modifier.fillMaxWidth())
                    nameFields(Modifier.fillMaxWidth().padding(16.dp))
                } else Row(Modifier.height(IntrinsicSize.Min)) {
                    preview(Modifier.width(236.dp).fillMaxHeight())
                    nameFields(Modifier.weight(1f).padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp))
                }
            },
        ),
        PrefGroup(
            listOf(sizeItem) + rest,
            caption = stringResource(R.string.pref_page),
            body = {
                Column(Modifier.padding(16.dp)) {
                    CardLabel(stringResource(R.string.pref_size))
                    sizeTiles()
                }
                rest.forEach { CardDivider(); it.row() }
                // The rest of what a new note starts with is set from a note, where it can be seen.
                CardDivider()
                Text(
                    stringResource(R.string.pref_new_notes_style_hint), color = LocalPalette.current.textDim.toComposeColor(), fontSize = 12.sp, lineHeight = 17.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            },
        ),
    )
}

/** A segment's words, its [icon] before them. */
@Composable
private fun SegmentLabel(text: String, on: Boolean, icon: @Composable (ink: Color) -> Unit) {
    val ink = LocalPalette.current.let { if (on) it.selectionForeground else it.textDim }.toComposeColor()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        icon(ink)
        Text(text, color = ink, fontSize = 13.sp, letterSpacing = 0.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A new page's colour: the theme's, or one of your own. The first tap on the colour takes the one last
 * used here, else [suggested]; a tap while it is chosen opens the picker.
 */
@Composable
private fun PageColourSegments(value: Rgba?, suggested: Rgba, onChange: (Rgba?) -> Unit) {
    var kept by remember { mutableStateOf<Rgba?>(null) }
    var picking by remember { mutableStateOf(false) }
    val shown = value ?: kept ?: suggested
    PanelSegmented(2, if (value == null) 0 else 1, { i ->
        when {
            i == 0 -> { kept = value ?: kept; onChange(null) }
            value == null -> onChange(shown)
            else -> picking = true
        }
    }) { i, on ->
        if (i == 0) SegmentLabel(stringResource(R.string.pref_follow_theme), on) {}
        else SegmentLabel(stringResource(R.string.pref_pick_colour), on) { ink ->
            Box(Modifier.size(16.dp).clip(CircleShape).background(shown.toComposeColor()).border(1.dp, ink.copy(alpha = 0.5f), CircleShape))
        }
    }
    // The picker edits live across several taps, so it stays until a tap outside.
    if (picking) PageColorGridPopup(value ?: shown, { picking = false }) { onChange(it) }
}

/** One of the ready-made names, as the next note would really be called. */
@Composable
private fun PresetName(name: String, on: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    val accent = palette.accent.toComposeColor()
    Row(
        Modifier.fillMaxWidth().height(38.dp).clip(shape)
            .then(if (on) Modifier.background(softAccent()) else Modifier)
            .border(1.dp, if (on) accent else palette.border.toComposeColor(), shape)
            .selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, color = if (on) accent else palette.text.toComposeColor().copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (on) Icon(XnotesIcons.check, null, tint = accent, modifier = Modifier.size(15.dp))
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
        Modifier.width(prefFieldWidth()).semanticsLabel(label),
        suffix = stringResource(R.string.pref_mm),
        keyboardType = KeyboardType.Decimal,
    )
}

private fun Modifier.semanticsLabel(label: String): Modifier =
    this.then(Modifier.semantics { contentDescription = label })

// Text and code

@Composable
private fun textGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    return buildList {
        add(
            PrefGroup(
                listOf(
                    switchItem(stringResource(R.string.markdown_shortcuts), e.markdownInput, stringResource(R.string.pref_markdown_desc), icon = XnotesIcons.fontFace) {
                        e.setMarkdownInputPref(it)
                        s.prefs = e.preferences
                    },
                    switchItem(stringResource(R.string.slash_commands), e.slashCommands, stringResource(R.string.pref_slash_desc), icon = XnotesIcons.list) {
                        e.setSlashCommandsPref(it)
                        s.prefs = e.preferences
                    },
                ),
            ),
        )
        if (e.treeSitterAvailable) {
            val languages = listOf("plain" to stringResource(R.string.pref_code_plain)) + e.scmLanguages().map { it to it }
            val themeName = if (e.hasCustomCodeTheme) p.codeThemeName ?: stringResource(R.string.custom_theme) else stringResource(R.string.pref_code_theme_default)
            add(
                PrefGroup(
                    listOf(
                        choiceItem(stringResource(R.string.pref_default_code_language), languages, p.defaultCodeLanguage, info = stringResource(R.string.pref_code_language_help), icon = XnotesIcons.code) {
                            s.update(p.copy(defaultCodeLanguage = it))
                        },
                        controlItem(stringResource(R.string.pref_code_theme), info = stringResource(R.string.pref_code_theme_help), icon = XnotesIcons.palette) {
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
        add(
            PrefGroup(
                e.customFonts.map { font ->
                    PrefItem(font.label, searchable = false) { FontRow(font) { e.removeCustomFont(font.face) } }
                } + PrefItem(stringResource(R.string.pref_import_font)) { AddRow(stringResource(R.string.pref_import_font), s.onImportFont) },
                caption = stringResource(R.string.pref_fonts),
                info = stringResource(R.string.pref_fonts_help),
            ),
        )
    }
}

/** An imported font: its name set in itself, a Mono tag on a monospaced one, and a way to remove it. */
@Composable
private fun FontRow(font: com.xnotes.platform.FontCatalog.Choice, onRemove: () -> Unit) {
    val palette = LocalPalette.current
    PrefRow {
        Text(
            font.label,
            color = palette.text.toComposeColor(),
            fontSize = 16.sp,
            style = TextStyle(fontFamily = font.face.toComposeFamily()),
            maxLines = 1,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (font.mono) {
            Box(
                Modifier.padding(start = 10.dp).clip(MaterialTheme.shapes.extraSmall).background(panelColors().raised).padding(horizontal = 6.dp, vertical = 2.dp),
            ) { Text(stringResource(R.string.pref_mono), color = palette.textDim.toComposeColor(), fontSize = 11.sp, fontWeight = FontWeight.Medium) }
        }
        Spacer(Modifier.weight(1f))
        val remove = stringResource(R.string.pref_remove_font, font.label)
        Tooltip(remove) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) { Icon(XnotesIcons.trash, remove, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(18.dp)) }
        }
    }
}

/** A card's last row that adds one more of what the card lists. */
@Composable
internal fun AddRow(label: String, onClick: () -> Unit) {
    val accent = LocalPalette.current.accent.toComposeColor()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(XnotesIcons.plus, null, tint = accent, modifier = Modifier.size(20.dp))
        Text(label, color = accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

// Home and files

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun homeGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    val words = rememberExplorerWords()
    val opens = listOf(
        "top" to stringResource(R.string.top_folder),
        "last" to stringResource(R.string.last_folder),
        "shelves" to stringResource(R.string.recent_and_pinned),
    )
    // The sidebar's sections. Efnotes: no Recent or Trash in the sidebar.
    val sections = buildList {
        add(Triple(stringResource(R.string.pinned), p.sidebarPinned) { q: Preferences -> q.copy(sidebarPinned = !q.sidebarPinned) })
        add(Triple(stringResource(R.string.toolbar_colours), p.sidebarColours) { q: Preferences -> q.copy(sidebarColours = !q.sidebarColours) })
        add(Triple(stringResource(R.string.sync), p.sidebarSync) { q: Preferences -> q.copy(sidebarSync = !q.sidebarSync) })
    }
    val layouts = ExplorerLayout.entries.map { it to stringResource(it.labelRes) }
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
    val pdfs = listOf(
        "ask" to stringResource(R.string.import_ask_short),
        "pdf" to stringResource(R.string.import_as_pdf),
        "note" to stringResource(R.string.import_as_note),
    )
    val icons = listOf(XnotesIcons.pin, XnotesIcons.palette, XnotesIcons.cloud)
    return listOf(
        PrefGroup(
            listOf(
                choiceItem(stringResource(R.string.pref_home_opens_to), opens, p.homeOpensTo, stringResource(R.string.pref_home_opens_to_desc), icon = XnotesIcons.home) { s.updateHome(p.copy(homeOpensTo = it)) },
                blockItem(stringResource(R.string.pref_sidebar_sections), icon = XnotesIcons.sidebar, words = sections.joinToString(" ") { it.first }, beside = true) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        sections.forEachIndexed { i, (label, on, flip) -> CheckPill(label, on, icons[i]) { s.updateHome(flip(s.prefs)) } }
                    }
                },
                blockItem(stringResource(R.string.pref_switcher_layouts), stringResource(R.string.pref_switcher_layouts_desc), icon = XnotesIcons.layoutGrid, words = layouts.joinToString(" ") { it.second }) {
                    TileGrid(layouts.size, layouts.size, gap = 8.dp) { i, m ->
                        val (l, label) = layouts[i]
                        LayoutToggle(layoutIcon(l), if (l == ExplorerLayout.TIMELINE) stringResource(R.string.layout_timeline_short) else label, l in p.switcherLayouts, m) {
                            // The switcher keeps at least one layout.
                            val now = s.prefs.switcherLayouts
                            val next = if (l in now) now - l else now + l
                            if (next.isNotEmpty()) s.updateHome(s.prefs.copy(switcherLayouts = ExplorerLayout.entries.filter { it in next }))
                        }
                    }
                },
            ),
            caption = stringResource(R.string.pref_library),
        ),
        PrefGroup(
            buildList {
                add(segmentItem(stringResource(R.string.pref_tapping_file), listOf(false to stringResource(R.string.tap_opens), true to stringResource(R.string.tap_previews)), p.tapPreviews, icon = XnotesIcons.touch, width = 220.dp) {
                    s.updateHome(p.copy(tapPreviews = it))
                })
                add(segmentItem(stringResource(R.string.pref_dates), dates, p.dateStyle, stringResource(R.string.pref_dates_desc), icon = XnotesIcons.calendar, width = 330.dp) { s.updateHome(p.copy(dateStyle = it)) })
                add(switchItem(stringResource(R.string.pref_show_folder_counts), p.showFolderCounts, icon = XnotesIcons.folder) { s.updateHome(p.copy(showFolderCounts = it)) })
                add(switchItem(stringResource(R.string.pref_show_extensions_title), p.showExtensions, stringResource(R.string.pref_show_extensions_desc), icon = XnotesIcons.file) {
                    s.updateHome(p.copy(showExtensions = it))
                })
                // Colour names live in the notes folder, so there are none to edit without one.
                if (e.browseRoot != null) {
                    val named = e.colorNames.keys.take(6)
                    add(
                        navItem(
                            stringResource(R.string.pref_colour_names),
                            stringResource(R.string.pref_colour_names_desc),
                            XnotesIcons.palette,
                            trailing = if (named.isEmpty()) null else ({ ColourDots(named) }),
                        ) { s.open(PrefCategory.HOME, PrefSub.COLOUR_NAMES) },
                    )
                }
            },
            caption = stringResource(R.string.pref_files),
        ),
        PrefGroup(
            listOf(
                choiceItem(stringResource(R.string.pref_keep_deleted), trash, p.trashDays, stringResource(R.string.pref_keep_deleted_desc), icon = XnotesIcons.trash) { s.updateHome(p.copy(trashDays = it)) },
                segmentItem(stringResource(R.string.pref_import_pdfs), pdfs, p.importPdfAs, stringResource(R.string.pref_import_pdfs_desc), icon = XnotesIcons.pdf) { s.updateHome(p.copy(importPdfAs = it)) },
                switchItem(stringResource(R.string.pref_pdf_heading_bookmarks), p.pdfHeadingBookmarks, stringResource(R.string.pref_bookmarks_desc), icon = XnotesIcons.bookmark) {
                    s.updateHome(p.copy(pdfHeadingBookmarks = it))
                },
            ),
            caption = stringResource(R.string.pref_trash_pdfs),
        ),
    )
}

/** One of the layouts the library's quick buttons can offer, washed in the accent while it is among them. */
@Composable
private fun LayoutToggle(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    val ink = (if (on) palette.accent else palette.textDim).toComposeColor()
    Column(
        modifier.clip(shape)
            .then(if (on) Modifier.background(softAccent()) else Modifier)
            .border(1.dp, if (on) palette.accent.toComposeColor().copy(alpha = 0.35f) else palette.border.toComposeColor(), shape)
            .toggleable(on, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = 4.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
        Text(label, color = ink, fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A few named colours in a row, as the Colour names row's preview. */
@Composable
private fun ColourDots(colours: List<Rgba>) {
    val palette = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        colours.forEach { c -> Box(Modifier.size(12.dp).clip(CircleShape).background(codeTint(c, palette))) }
    }
}

/** The colours files are marked with, each with its name; a tap renames or forgets one. */
@Composable
private fun ColourNamesPage(e: Editor, onBack: () -> Unit) {
    val palette = LocalPalette.current
    var naming by remember { mutableStateOf<Rgba?>(null) }
    naming?.let { c -> ColorNameDialog(e, c) { naming = null } }
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(bottom = 48.dp)) {
            PrefPageTitle(stringResource(R.string.pref_colour_names), onBack)
            val rows = e.colorNames.entries.sortedBy { it.value.lowercase() }.map { (c, name) ->
                PrefItem(name) {
                    PrefRow(onClick = { naming = c }, role = Role.Button) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(codeTint(c, palette)))
                        Spacer(Modifier.width(14.dp))
                        PrefLabel(name, modifier = Modifier.weight(1f))
                        Icon(XnotesIcons.edit, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(18.dp))
                    }
                }
            } + PrefItem(stringResource(R.string.name_a_colour)) {
                Box {
                    AddRow(stringResource(R.string.name_a_colour)) { picking = true }
                    DropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                        ColorCodeMenuContent { c -> picking = false; if (c != null) naming = c }
                    }
                }
            }
            PrefCard(rows)
            Text(
                stringResource(R.string.pref_colour_names_hint),
                color = palette.textDim.toComposeColor(),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
        }
    }
}

// Device

/**
 * A memory slider: Automatic first, then from [min] by [step] to [max] MB. [mb] is the setting, 0
 * for Automatic, and [auto] what Automatic comes to on this device.
 */
@Composable
private fun memoryItem(title: String, info: String, mb: Int, min: Int, step: Int, max: Int, auto: Long, icon: ImageVector, onSet: (Int) -> Unit): PrefItem {
    val stops = (max - min) / step + 1
    val stop = if (mb <= 0) 0 else ((mb - min) / step + 1).coerceIn(1, stops)
    return sliderItem(
        title,
        if (stop == 0) stringResource(R.string.pref_automatic) else stringResource(R.string.pref_mb, min + (stop - 1) * step),
        stop.toFloat(),
        0f..stops.toFloat(),
        steps = (stops - 1).coerceAtLeast(0),
        desc = stringResource(R.string.pref_automatic_is, (auto shr 20).toInt()),
        info = info,
        icon = icon,
        label = 250.dp,
    ) {
        val at = Math.round(it)
        onSet(if (at == 0) 0 else min + (at - 1) * step)
    }
}

@Composable
private fun deviceGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val e = s.editor
    val danger = LocalPalette.current.danger.toComposeColor()
    return listOf(
        PrefGroup(
            listOfNotNull(
                memoryItem(
                    stringResource(R.string.pref_cache_memory),
                    stringResource(R.string.pref_cache_help),
                    p.cacheMemoryMb,
                    com.xnotes.canvas.CacheBudget.MIN_MB,
                    com.xnotes.canvas.CacheBudget.STEP_MB,
                    e.maxCacheMemoryMb(),
                    e.automaticCacheBudget(),
                    XnotesIcons.layers,
                ) { s.update(p.copy(cacheMemoryMb = it)) },
                // Without tabs nothing is kept off screen for it to bound.
                if (p.openInTabs) memoryItem(
                    stringResource(R.string.pref_tab_memory),
                    stringResource(R.string.pref_tab_memory_help),
                    p.tabMemoryMb,
                    com.xnotes.core.tabs.TabBudget.MIN_MB,
                    com.xnotes.core.tabs.TabBudget.STEP_MB,
                    e.maxTabMemoryMb(),
                    e.automaticTabBudget(),
                    XnotesIcons.tabs,
                ) { s.update(p.copy(tabMemoryMb = it)) } else null,
            ),
        ),
        PrefGroup(
            listOf(
                switchItem(
                    stringResource(R.string.pref_front_buffering),
                    !p.disableFrontBuffering,
                    stringResource(R.string.pref_front_buffering_desc),
                    stringResource(R.string.pref_front_buffering_help),
                    XnotesIcons.stylus,
                ) { s.update(p.copy(disableFrontBuffering = !it)) },
            ),
            caption = stringResource(R.string.pref_drawing),
        ),
        PrefGroup(
            listOf(
                navItem(stringResource(R.string.pref_export_settings), stringResource(R.string.pref_export_settings_desc), XnotesIcons.exportDoc) { s.onBackup(true) },
                navItem(stringResource(R.string.pref_import_settings), stringResource(R.string.pref_import_settings_desc), XnotesIcons.importDoc) { s.onBackup(false) },
            ),
            caption = stringResource(R.string.pref_backup),
            info = stringResource(R.string.pref_backup_help),
        ),
        PrefGroup(
            listOf(
                controlItem(stringResource(R.string.pref_reset_this_page), stringResource(R.string.pref_reset_this_page_desc), icon = XnotesIcons.restore) {
                    PrefTextButton(stringResource(R.string.reset)) { resetPage(s, PrefCategory.DEVICE) }
                },
                controlItem(stringResource(R.string.pref_reset_everything_row), stringResource(R.string.pref_reset_everything_desc), icon = XnotesIcons.alert) {
                    PrefTextButton(stringResource(R.string.pref_reset_everything), color = danger) { resetEverything(s) }
                },
            ),
            caption = stringResource(R.string.reset),
        ),
    )
}

// Sync

@Composable
private fun syncGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val sync by SyncEngine.state.collectAsState()
    val dim = LocalPalette.current.textDim.toComposeColor()
    val downloads = listOf(
        "open" to stringResource(R.string.sync_download_open),
        "auto" to stringResource(R.string.sync_download_auto),
    )
    val intervals = Preferences.SYNC_INTERVALS.map { it to intervalLabel(it) }
    val state = stateView(sync)
    val intervalTitle = stringResource(R.string.sync_interval)
    val intervalDesc = stringResource(R.string.sync_interval_desc)
    fun setInterval(m: Int) = s.updateHome(p.copy(syncInterval = m))
    val good = goodGreen()
    return listOf(
        PrefGroup(
            listOf(PrefItem(stringResource(R.string.sync_account), stringResource(R.string.sync_drive), words = stringResource(R.string.pref_drive_folder)) { AccountRow(sync) }),
            body = { AccountCard(sync) },
        ),
        PrefGroup(
            listOf(
                segmentItem(
                    stringResource(R.string.sync_download_label), downloads, p.syncDownloads, stringResource(R.string.sync_download_desc), stringResource(R.string.pref_sync_download_info),
                    XnotesIcons.fromDrive, width = 250.dp,
                ) {
                    s.updateHome(p.copy(syncDownloads = it))
                    if (it == "auto") SyncEngine.check()
                },
                if (LocalPrefNarrow.current) choiceItem(intervalTitle, intervals, p.syncInterval, intervalDesc, icon = XnotesIcons.clock) { setInterval(it) }
                else blockItem(intervalTitle, intervalDesc, icon = XnotesIcons.clock, words = intervals.joinToString(" ") { it.second }) {
                    val stops = Preferences.SYNC_INTERVALS
                    PanelSegmented(
                        stops.map { if (it <= 0) stringResource(R.string.sync_interval_manual) else stringResource(R.string.pref_minutes_short, it) },
                        stops.indexOf(p.syncInterval), { setInterval(stops[it]) }, weight = { if (stops[it] <= 0) 1.7f else 1f },
                    )
                },
                switchItem(stringResource(R.string.sync_wifi_only), p.syncWifiOnly, stringResource(R.string.pref_wifi_only_desc), icon = XnotesIcons.wifi) {
                    s.updateHome(p.copy(syncWifiOnly = it))
                },
            ),
            caption = stringResource(R.string.pref_on_this_device),
            info = stringResource(R.string.pref_on_this_device_info),
        ),
        PrefGroup(
            listOf(
                PrefItem(stringResource(R.string.pref_sync_page), stringResource(R.string.pref_status_desc), inset = ICON_ROW_INSET) {
                    val fresh = sync.connected && state.icon == XnotesIcons.synced
                    val accent = LocalPalette.current.accent.toComposeColor()
                    val ink = if (fresh) good else if (state.danger) state.tint else accent
                    PrefRow(onClick = s.onOpenSync, role = Role.Button) {
                        IconTile((if (sync.connected) state.icon else null) ?: XnotesIcons.sync, fill = ink.copy(alpha = 0.13f), ink = ink)
                        Spacer(Modifier.width(14.dp))
                        // Signed out, the Sync page's state would read Up to date over nothing.
                        PrefLabel(if (sync.connected) state.text else stringResource(R.string.sync_lead), if (sync.connected) stringResource(R.string.pref_status_desc) else null, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.pref_open_sync_page), color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        Icon(XnotesIcons.next, null, tint = accent, modifier = Modifier.padding(start = 4.dp).size(16.dp))
                    }
                },
            ),
            caption = stringResource(R.string.pref_status),
        ),
    )
}

/** The account the notes go to, over the folder there they are kept in; signed out, the way in. */
@Composable
private fun AccountCard(sync: SyncEngine.State) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    Column(Modifier.fillMaxWidth().background(heroWash())) {
        AccountRow(sync, hero = true)
        if (sync.connected) {
            CardDivider(20.dp)
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 13.dp, bottom = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(XnotesIcons.folder, null, tint = accent, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.drive_my), color = palette.textDim.toComposeColor(), fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 10.dp, end = 8.dp))
                Icon(XnotesIcons.next, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(12.dp))
                Text(com.xnotes.platform.sync.DriveCloud.APP_FOLDER, color = palette.text.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
                Text(
                    if (LocalPrefNarrow.current) "" else stringResource(R.string.pref_drive_folder_desc), color = palette.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
            }
        }
    }
}

/** The Google account sync uses, with a way out; signed out, a way in, as the Sync page offers. */
@Composable
private fun AccountRow(sync: SyncEngine.State, hero: Boolean = false) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val accent = palette.accent.toComposeColor()
    var confirm by remember { mutableStateOf(false) }
    Row(
        if (hero) Modifier.fillMaxWidth().padding(start = 20.dp, end = 18.dp, top = 18.dp, bottom = 18.dp) else Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(start = 16.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val letter = sync.email.firstOrNull()?.uppercaseChar()
        val signed = sync.connected && letter != null
        Box {
            Box(
                Modifier.size(if (hero) 54.dp else 40.dp).clip(CircleShape).background(if (signed) accent else softAccent()),
                contentAlignment = Alignment.Center,
            ) {
                if (signed) Text(letter.toString(), color = palette.onAccent.toComposeColor(), fontSize = if (hero) 22.sp else 16.sp, fontWeight = FontWeight.Medium)
                else Icon(XnotesIcons.cloud, null, tint = accent, modifier = Modifier.size(if (hero) 26.dp else 20.dp))
            }
            if (hero && sync.connected) ChosenBadge(Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp), fill = goodGreen())
        }
        Spacer(Modifier.width(16.dp))
        if (sync.connected) {
            val email = sync.email.ifEmpty { null }
            val on = stringResource(R.string.sync_drive_on)
            PrefLabel(email ?: on, if (email != null) on else null, modifier = Modifier.weight(1f))
            PrefTextButton(stringResource(R.string.sync_disconnect), color = palette.danger.toComposeColor()) { confirm = true }
        } else {
            val trouble = sync.trouble?.takeIf { it == SyncEngine.Trouble.NOT_GRANTED || it == SyncEngine.Trouble.FAILED }
            val desc = when {
                !SyncEngine.configured -> stringResource(R.string.sync_no_client)
                sync.status == SyncEngine.Status.SIGNING_IN -> stringResource(R.string.sync_signing_in)
                trouble != null -> troubleText(trouble)
                else -> stringResource(R.string.sync_connect_hint)
            }
            PrefLabel(stringResource(R.string.sync_drive), desc, modifier = Modifier.weight(1f))
            when {
                sync.status == SyncEngine.Status.SIGNING_IN -> PrefTextButton(stringResource(R.string.cancel)) { SyncEngine.cancelSignIn() }
                SyncEngine.configured -> PrefTextButton(stringResource(R.string.pref_connect)) {
                    SyncEngine.connect { url -> if (!openSignIn(context, url)) SyncEngine.cancelSignIn() }
                }
            }
        }
    }
    if (confirm) {
        SheetDialog(
            title = stringResource(R.string.sync_disconnect_title),
            onDismiss = { confirm = false },
            text = stringResource(R.string.sync_disconnect_body),
            foot = {
                ConfirmButtons(stringResource(R.string.sync_disconnect), { confirm = false }, ButtonKind.DESTROY) {
                    confirm = false
                    SyncEngine.disconnect()
                }
            },
        )
    }
}
