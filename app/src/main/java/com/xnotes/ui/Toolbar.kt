package com.xnotes.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.canvas.Fit
import com.xnotes.core.model.Rgba
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolbarItem
import com.xnotes.platform.ImageDecoder
import com.xnotes.settings.ToolbarPosition
import com.xnotes.ui.glass.LocalPopover
import com.xnotes.ui.glass.drawGlassBead
import com.xnotes.ui.glass.glassHere
import com.xnotes.ui.icons.BarGlyphs
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.barChosen
import com.xnotes.ui.theme.barTile
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import java.io.File
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun Toolbar(
    editor: Editor,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenBackstage: () -> Unit,
    onInsertImage: () -> Unit,
    onAddStickers: () -> Unit,
    onClosePane: (() -> Unit)? = null,
    onInsertPicturePages: (after: Int) -> Unit = {},
    onInsertPdf: (after: Int) -> Unit = {},
    onImportTemplate: () -> Unit = {},
    onInsertAudio: () -> Unit = {},
    onRecordAudio: () -> Unit = {},
    onTakePhoto: () -> Unit = {},
) {
    // The five stroke tools use the designed vector drawables (res/drawable/ic_stroke_*),
    // tinted at the call site like every other icon; the rest use the built-in line set.
    val toolIcons: Map<Tool, ImageVector> = mapOf(
        Tool.PEN to ImageVector.vectorResource(R.drawable.ic_stroke_regular),
        Tool.PENCIL to ImageVector.vectorResource(R.drawable.ic_stroke_regular),
        Tool.DASHED to ImageVector.vectorResource(R.drawable.ic_stroke_dashed),
        Tool.CALLIGRAPHY to ImageVector.vectorResource(R.drawable.ic_stroke_calligraphy),
        Tool.SPEED to ImageVector.vectorResource(R.drawable.ic_stroke_speed),
        Tool.TAPER to ImageVector.vectorResource(R.drawable.ic_stroke_taper),
        Tool.HIGHLIGHTER to ImageVector.vectorResource(R.drawable.ic_stroke_highlighter),
        Tool.ERASER to XnotesIcons.eraser,
        Tool.PAN to XnotesIcons.pan,
        Tool.SELECT to XnotesIcons.select,
        Tool.LASSO to XnotesIcons.lasso,
        Tool.SCREENSHOT to XnotesIcons.scissors,
        Tool.SHAPE to XnotesIcons.shape,
        Tool.TEXT to XnotesIcons.text,
        Tool.TEXT_BOX to XnotesIcons.textBox,
        Tool.MARKUP to XnotesIcons.markup,
        Tool.TAPE to XnotesIcons.tape,
        Tool.INSERT_SPACE to XnotesIcons.insertSpace,
    )
    var configForTool by remember { mutableStateOf<Tool?>(null) }
    var switcherIndex by remember { mutableStateOf<Int?>(null) }
    // Pinned outside the scrolling strip, so closing a split pane is always one tap away.
    ToolbarFrame(
        trailing = {
            onClosePane?.let {
                ClosePaneButton(it)
                BarEndGap()
            }
        },
    ) {
        // The bar is driven by the user-customisable layout; separators sit between non-empty
        // sections, and each item dispatches to its renderer (see ToolbarItemView).
        editor.toolbarLayout.visibleSections.forEachIndexed { si, section ->
            if (si > 0) Separator()
            section.visibleEntries.forEach { entry ->
                ToolbarItemView(
                    editor = editor,
                    item = entry.item,
                    toolIcons = toolIcons,
                    configForTool = configForTool,
                    setConfigForTool = { configForTool = it },
                    switcherIndex = switcherIndex,
                    setSwitcherIndex = { switcherIndex = it },
                    onOpenBackstage = onOpenBackstage,
                    onInsertImage = onInsertImage,
                    onInsertPicturePages = { onInsertPicturePages(editor.state.pageToFollow()) },
                    onAddStickers = onAddStickers,
                    onInsertAudio = onInsertAudio,
                    onRecordAudio = onRecordAudio,
                    onTakePhoto = onTakePhoto,
                )
            }
        }
        if (editor.toolbarLayout.visibleSections.isNotEmpty()) Separator()
        NoteSettingsButton(editor, fullscreen, onToggleFullscreen, onImportTemplate, labelled = true, onInsertPicturePages = onInsertPicturePages, onInsertPdf = onInsertPdf)
        // Efnotes: fold the bar away into a small pill on its edge, like the web app's ^ button.
        ToolbarIcon(chevronTo(LocalBar.current.edge), stringResource(R.string.fold_toolbar), label = stringResource(R.string.lbl_fold)) { editor.tray.barCollapsed = true }
    }
}

/** Renders one toolbar item by id, reusing the same controls/popups the bar has always used. */
@Composable
private fun ToolbarItemView(
    editor: Editor,
    item: ToolbarItem,
    toolIcons: Map<Tool, ImageVector>,
    configForTool: Tool?,
    setConfigForTool: (Tool?) -> Unit,
    switcherIndex: Int?,
    setSwitcherIndex: (Int?) -> Unit,
    onOpenBackstage: () -> Unit,
    onInsertImage: () -> Unit,
    onInsertPicturePages: () -> Unit,
    onAddStickers: () -> Unit,
    onInsertAudio: () -> Unit,
    onRecordAudio: () -> Unit,
    onTakePhoto: () -> Unit,
) {
    when (item) {
        ToolbarItem.HOME -> ToolbarIcon(XnotesIcons.prev, stringResource(R.string.toolbar_home), label = stringResource(R.string.lbl_home)) { onOpenBackstage() }
        ToolbarItem.SIDEBAR ->
            ToolbarIcon(XnotesIcons.sidebar, stringResource(R.string.side_panel), active = editor.sidebarVisible, shortcut = Keys.SIDEBAR, label = stringResource(R.string.lbl_sidebar)) { editor.toggleSidebar() }

        ToolbarItem.PEN, ToolbarItem.PENCIL, ToolbarItem.DASHED, ToolbarItem.CALLIGRAPHY, ToolbarItem.SPEED,
        ToolbarItem.TAPER, ToolbarItem.HIGHLIGHTER, ToolbarItem.ERASER, ToolbarItem.PAN,
        ToolbarItem.SELECT, ToolbarItem.LASSO, ToolbarItem.SCREENSHOT, ToolbarItem.SHAPE,
        ToolbarItem.TEXT, ToolbarItem.TEXT_BOX, ToolbarItem.TAPE, ToolbarItem.INSERT_SPACE -> {
            val tool = Tool.fromId(item.id)
            if (tool != null) ToolButton(editor, tool, toolIcons[tool], configForTool, setConfigForTool)
        }

        // Marks a PDF's text, so a note without a PDF has no use for it.
        ToolbarItem.MARKUP ->
            if (editor.hasPdf) ToolButton(editor, Tool.MARKUP, toolIcons[Tool.MARKUP], configForTool, setConfigForTool)

        ToolbarItem.WAND ->
            ToolbarIcon(XnotesIcons.magicWand, stringResource(R.string.tool_wand), active = editor.wandEnabled, label = stringResource(R.string.lbl_wand)) { editor.toggleWand() }
        ToolbarItem.RULER ->
            ToolbarIcon(XnotesIcons.ruler, stringResource(R.string.tool_ruler), active = editor.rulerVisible, label = stringResource(R.string.lbl_ruler)) { editor.toggleRuler() }

        ToolbarItem.IMAGE -> NoteInsertMenu(editor, onInsertImage, onInsertPicturePages, onTakePhoto, onAddStickers, onInsertAudio, onRecordAudio)

        ToolbarItem.UNDO -> ToolbarIcon(XnotesIcons.undo, stringResource(R.string.undo), enabled = editor.canUndo, shortcut = Keys.UNDO, label = stringResource(R.string.lbl_undo)) { editor.undo() }
        ToolbarItem.REDO -> ToolbarIcon(XnotesIcons.redo, stringResource(R.string.redo), enabled = editor.canRedo, shortcut = Keys.REDO, label = stringResource(R.string.lbl_redo)) { editor.redo() }
        ToolbarItem.STICKER -> {
            var open by remember { mutableStateOf(false) }
            Box {
                val pickSheet = rememberStickerSheetPicker(editor)
                val pickMaker = rememberStickerMakerPicker(editor)
                ToolbarIcon(XnotesIcons.sticker, stringResource(R.string.stickers), active = open, label = stringResource(R.string.toolbar_sticker)) { open = true }
                if (open) StickersMenu(editor, pickSheet, pickMaker) { open = false }
            }
            // Efnotes: always on the bar; closed, locked stickers stay put, open, those in view can be edited.
            val editing = editor.lockEditing
            // Only its icon tells the two apart: a name that changed would push the rest of the bar along.
            val lockState = stringResource(if (editing) R.string.lock_state_open else R.string.lock_state_locked)
            ToolbarIcon(if (editing) XnotesIcons.unlock else XnotesIcons.lock, lockState, label = stringResource(R.string.lbl_lock)) { editor.toggleLockEditing() }
        }
        ToolbarItem.NOTE -> {
            var open by remember { mutableStateOf(false) }
            Box {
                ToolbarIcon(XnotesIcons.stickyNote, stringResource(R.string.sticky_note), active = open, label = stringResource(R.string.lbl_note)) { open = true }
                if (open) NotePopup(editor) { open = false }
            }
        }
        ToolbarItem.PHOTO -> ToolbarIcon(XnotesIcons.image, stringResource(R.string.insert_image), label = stringResource(R.string.photo)) { onInsertImage() }
        ToolbarItem.SEARCH ->
            ToolbarIcon(XnotesIcons.search, stringResource(R.string.search), active = editor.searchOpen, shortcut = Keys.SEARCH, label = stringResource(R.string.lbl_search)) { editor.toggleSearch() }

        ToolbarItem.COLORS -> editor.toolbarColors.take(editor.toolbarColorCount).forEachIndexed { i, color ->
            Box(Modifier.acrossRail(), contentAlignment = Alignment.Center) {
                Swatch(
                    color = color.toComposeColor(),
                    active = i == editor.activeColorIndex,
                    drag = editor,
                    ink = color,
                    onClick = { if (i == editor.activeColorIndex) setSwitcherIndex(i) else editor.pickColor(i) },
                )
                if (switcherIndex == i) CompositionLocalProvider(LocalPopover provides true) { ColorSwitcherPopup(editor, i) { setSwitcherIndex(null) } }
            }
        }
    }
}

/** A stroke/edit tool button: arms the tool, and re-clicking an armed config tool opens its popup. */
@Composable
private fun ToolButton(
    editor: Editor,
    tool: Tool,
    icon: ImageVector?,
    configForTool: Tool?,
    setConfigForTool: (Tool?) -> Unit,
) {
    if (icon == null) return
    val armed = editor.tool == tool
    val configurable = tool.isStroke || tool == Tool.SHAPE || tool == Tool.ERASER || tool == Tool.SELECT || tool == Tool.TEXT || tool == Tool.TEXT_BOX || tool == Tool.MARKUP || tool == Tool.TAPE || tool == Tool.INSERT_SPACE
    // Efnotes: words touched on the page to be corrected open the Metin menu too, out of its button all the same.
    var shown by remember { mutableStateOf(false) }
    val door = tool == Tool.TEXT && wordsDoor(editor, shown)
    Box(if (tool == Tool.TEXT) Modifier.onGloballyPositioned { shown = it.mostlyShown() } else Modifier) {
        ToolbarIcon(
            icon,
            stringResource(tool.labelRes),
            active = armed,
            hint = if (armed && configurable) stringResource(R.string.tip_tap_for_settings) else null,
            shortcut = PAGED_TOOL_KEYS[tool],
            tool = tool,
        ) {
            if (armed && configurable) {
                setConfigForTool(tool)
            } else {
                editor.selectTool(tool)
                // Efnotes: Metin opens what it writes with straight away.
                setConfigForTool(tool.takeIf { it == Tool.TEXT })
            }
        }
        if (configForTool == tool || door && editor.wordsOn != null) CompositionLocalProvider(LocalPopover provides true) {
            when {
                tool == Tool.SHAPE -> ShapeConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.ERASER -> EraserConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.SELECT -> SelectConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.TEXT -> TextToolPopup(editor) { setConfigForTool(null); editor.endWords() }
                tool == Tool.TEXT_BOX -> TextBoxConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.MARKUP -> MarkupToolPopup(editor) { setConfigForTool(null) }
                tool == Tool.TAPE -> TapeConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.INSERT_SPACE -> InsertSpaceConfigPopup(editor) { setConfigForTool(null) }
                else -> ToolConfigPopup(editor, tool) { setConfigForTool(null) }
            }
        }
    }
}

/** Whether it stands on the screen for the most part, and is not scrolled off the bar. */
private fun LayoutCoordinates.mostlyShown(): Boolean = isAttached && boundsInWindow().let { it.width * 2 > size.width && it.height * 2 > size.height }

/** Whether the Metin button this is called in, [shown] or scrolled away, is the one the menu comes out of. */
@Composable
private fun wordsDoor(editor: Editor, shown: Boolean): Boolean {
    val me = remember { Any() }
    DisposableEffect(editor, shown) {
        if (shown) editor.wordsDoors += me
        onDispose { editor.wordsDoors -= me }
    }
    return editor.wordsDoors.lastOrNull() === me
}

/** The single keys that arm a tool in a note (see [Editor.handleKeyDown]). */
private val PAGED_TOOL_KEYS = mapOf(
    Tool.PEN to "P",
    Tool.CALLIGRAPHY to "C",
    Tool.HIGHLIGHTER to "H",
    Tool.ERASER to "E",
    Tool.SELECT to "V",
    Tool.LASSO to "L",
    Tool.SHAPE to "S",
    Tool.TEXT to "T",
)

/** Renames a note from its tab's menu: a small prefilled text field; the ".xnote" suffix is implicit. */
@Composable
internal fun RenameDialog(initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val rename = { if (text.isBlank()) onDismiss() else onConfirm(text) }
    SheetDialog(
        title = stringResource(R.string.rename_note),
        onDismiss = onDismiss,
        foot = { ConfirmButtons(stringResource(R.string.rename), onDismiss, onConfirm = rename) },
    ) {
        DialogField(text, { text = it }, autoFocus = true, onDone = rename, onEscape = onDismiss)
    }
}

/**
 * A toolbar button, named by a tooltip when the pen hovers it. While [active] it sits in a circle,
 * which comes and goes at once.
 */
@Composable
internal fun ToolbarIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    hint: String? = null,
    shortcut: String? = null,
    tool: Tool? = null,
    label: String? = null,
    spoken: String? = null,
    onClick: () -> Unit,
) {
    val ink = barInk()
    val bar = LocalBar.current
    val pen = tool?.let { penImage(it) }
    if (pen != null) {
        PenPictureButton(pen, contentDescription, active, hint, shortcut, onClick)
        return
    }
    val shown = label ?: tool?.let { TOOL_SHORT_LABEL[it] }?.let { stringResource(it) }
    if (shown != null) {
        if (bar.names) LabeledToolButton(icon, contentDescription, shown, active, enabled, hint, shortcut, spoken, onClick)
        else PlainToolButton(icon, contentDescription, active, enabled, hint, shortcut, spoken, onClick)
        return
    }
    val tint = when {
        !enabled -> ink.off
        active -> ink.chosen
        else -> ink.text
    }
    val circle = ink.tile
    val bead = glassHere() && LocalBarInk.current == null
    val dark = LocalPalette.current.isDark
    // No ripple: the circle is the feedback, and a white flash over it reads as a glitch.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press = if (pressed) 0.85f else 1f
    Tooltip(contentDescription, hint = hint, shortcut = shortcut, held = true) {
        Box(
            Modifier.size(bar.button).marked(active).clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(bar.circle)
                    .drawBehind {
                        if (!active) return@drawBehind
                        if (bead) drawGlassBead(Offset.Zero, size, circle, dark) else drawCircle(circle)
                    },
                contentAlignment = Alignment.Center,
            ) {
                BarGlyph(icon, contentDescription, active, tint, circle, bar.icon, Modifier.graphicsLayer { scaleX = press; scaleY = press })
            }
        }
    }
}

/** How far a pen, drawn tip up, turns so its tip points at the page from a bar on [edge]. */
internal fun penTurn(edge: ToolbarPosition): Float = when (edge) {
    ToolbarPosition.TOP -> 180f
    ToolbarPosition.BOTTOM -> 0f
    ToolbarPosition.LEFT -> 90f
    ToolbarPosition.RIGHT -> -90f
}

/** An icon as the bar draws it: a light line, and filled in once its button is [active], the gaps in it in the colour of the [tile] behind. */
@Composable
internal fun BarGlyph(icon: ImageVector, contentDescription: String?, active: Boolean, tint: Color, tile: Color, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    if (!active) {
        Icon(BarGlyphs.rest(icon), contentDescription, modifier.size(size), tint)
        return
    }
    val chosen = BarGlyphs.chosen(icon)
    Box(modifier.size(size)) {
        Icon(chosen.body, contentDescription, Modifier.size(size), tint)
        chosen.cut?.let { Icon(it, null, Modifier.size(size), tile) }
    }
}

/** The air between two pens, half of it either side. */
private val PEN_GAP = 10.dp

/** A pen [long], lying across a bar [across] on [edge] with its tip toward the page, [back] short of the bar's side there. */
@Composable
internal fun PenPicture(pen: PenImage, long: androidx.compose.ui.unit.Dp, across: androidx.compose.ui.unit.Dp, back: androidx.compose.ui.unit.Dp, edge: ToolbarPosition, contentDescription: String?, modifier: Modifier = Modifier) {
    Box(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        Image(
            androidx.compose.ui.res.painterResource(pen.res),
            contentDescription = contentDescription,
            contentScale = ContentScale.FillBounds,
            // Longer than the bar is across, it sits centred over it, then slides along its own length.
            modifier = Modifier
                .requiredSize(long * (pen.w.toFloat() / pen.h), long)
                .graphicsLayer {
                    rotationZ = penTurn(edge)
                    val out = ((across - long) / 2 - back).toPx()
                    when (edge) {
                        ToolbarPosition.TOP -> translationY = out
                        ToolbarPosition.BOTTOM -> translationY = -out
                        ToolbarPosition.LEFT -> translationX = out
                        ToolbarPosition.RIGHT -> translationX = -out
                    }
                },
        )
    }
}

/**
 * Efnotes pen: the picture lies across the bar with its tip toward the page, its back hidden past
 * the bar's own edge; the armed pen comes further out than the rest, all of it on the bar. Each pen takes only its own width, so
 * the gaps are even, but never less than a fingertip finds.
 */
@Composable
private fun PenPictureButton(pen: PenImage, contentDescription: String, active: Boolean, hint: String?, shortcut: String?, onClick: () -> Unit) {
    val bar = LocalBar.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val slot = maxOf(bar.pen * (pen.w.toFloat() / pen.h) + PEN_GAP, bar.thickness * 0.41f)
    Tooltip(contentDescription, hint = hint, shortcut = shortcut, held = true) {
        PenPicture(
            pen, bar.pen, bar.thickness, bar.penBack(active) - if (pressed) 3.dp else 0.dp, bar.edge, contentDescription,
            Modifier
                .then(if (bar.vertical) Modifier.size(bar.thickness, slot) else Modifier.size(slot, bar.thickness))
                .semantics { selected = active }
                .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        )
    }
}

/** On a side rail names keep to this much of a larger system font, so the longest still fits across it. */
private const val RAIL_FONT_SCALE = 1.1f

/**
 * Efnotes: a button with its name under the icon (Sticker, Ekle, Metin, Şekil), so the things you
 * put on a page read at a glance. Armed or open, its icon is filled in and a pale tile sits behind it:
 * as wide as the name along the top or bottom, and all alike down a side rail. [spoken] names it in
 * full where the word written is a shorter one.
 */
@Composable
private fun LabeledToolButton(icon: ImageVector, contentDescription: String, label: String, active: Boolean, enabled: Boolean, hint: String?, shortcut: String?, spoken: String?, onClick: () -> Unit) {
    val ink = barInk()
    val bar = LocalBar.current
    val tint = when {
        !enabled -> ink.off
        active -> ink.chosen
        else -> ink.text
    }
    val tile = ink.tile
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press = if (pressed) 0.9f else 1f
    val fontScale = LocalDensity.current.fontScale
    val fit = if (bar.vertical && fontScale > RAIL_FONT_SCALE) RAIL_FONT_SCALE / fontScale else 1f
    val round = MaterialTheme.shapes.large
    Tooltip(contentDescription, hint = hint, shortcut = shortcut, held = true) {
        Box(
            Modifier
                // A rail has less length to spend than a bar has, so its buttons sit a little closer.
                .then(if (bar.vertical) Modifier.size(bar.thickness - 10.dp, bar.button - 2.dp) else Modifier.height(bar.thickness).widthIn(min = bar.button - 2.dp))
                .marked(active)
                .then(if (spoken != null) Modifier.semantics { this.contentDescription = spoken } else Modifier)
                .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .then(if (bar.vertical) Modifier.fillMaxSize() else Modifier.height(bar.thickness - 12.dp).widthIn(min = bar.button - 2.dp))
                    .graphicsLayer { scaleX = press; scaleY = press }
                    .drawBehind { if (active) drawOutline(round.createOutline(size, layoutDirection, this), tile) }
                    .padding(horizontal = if (bar.vertical) 0.dp else 4.dp),
                verticalArrangement = Arrangement.spacedBy(if (bar.vertical) 1.dp else 3.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BarGlyph(icon, null, active, tint, tile, bar.icon)
                Text(
                    label,
                    color = tint,
                    fontSize = ((bar.label.value - 2f) * fit).sp,
                    lineHeight = (bar.label.value * fit).sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = if (bar.vertical) 0.sp else TextUnit.Unspecified,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** How much larger an icon stands in a bar that leaves the names out. */
private val PLAIN_GROWS = 3.dp

/** Efnotes: the same button without its name: the icon alone, in the middle of a bar just as deep, on the same pale tile while it is armed or open. */
@Composable
private fun PlainToolButton(icon: ImageVector, contentDescription: String, active: Boolean, enabled: Boolean, hint: String?, shortcut: String?, spoken: String?, onClick: () -> Unit) {
    val ink = barInk()
    val bar = LocalBar.current
    val tint = when {
        !enabled -> ink.off
        active -> ink.chosen
        else -> ink.text
    }
    val tile = ink.tile
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press = if (pressed) 0.9f else 1f
    val round = MaterialTheme.shapes.large
    val long = bar.button - 4.dp
    Tooltip(contentDescription, hint = hint, shortcut = shortcut, held = true) {
        Box(
            Modifier
                .then(if (bar.vertical) Modifier.size(bar.thickness, long) else Modifier.size(long, bar.thickness))
                .marked(active)
                .semantics { this.contentDescription = spoken ?: contentDescription }
                .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .then(if (bar.vertical) Modifier.size(bar.button, long) else Modifier.size(long, bar.button))
                    .graphicsLayer { scaleX = press; scaleY = press }
                    .drawBehind { if (active) drawOutline(round.createOutline(size, layoutDirection, this), tile) },
                contentAlignment = Alignment.Center,
            ) { BarGlyph(icon, null, active, tint, tile, bar.icon + PLAIN_GROWS) }
        }
    }
}

/** What a pane's ✕ says it does: with tabs it takes the pane's tab out of the split, without it closes the pane. */
internal val LocalClosePaneLabel = androidx.compose.runtime.staticCompositionLocalOf { R.string.close_pane }

/** Closes this pane of a split, or takes its tab out of it, leaving the other to fill the window. Shown on both toolbars. */
@Composable
internal fun ClosePaneButton(onClose: () -> Unit) {
    Rule()
    ToolbarIcon(XnotesIcons.close, stringResource(LocalClosePaneLabel.current), label = stringResource(R.string.lbl_close), onClick = onClose)
}

/** The air after the pinned end of a bar, matching the scrolling strip's own. */
@Composable
internal fun BarEndGap() {
    androidx.compose.foundation.layout.Spacer(if (LocalBar.current.vertical) Modifier.height(4.dp) else Modifier.width(4.dp))
}

/** The whole width of a side rail, so the menu of a mark smaller than a button opens beside the rail all the same. */
@Composable
internal fun Modifier.acrossRail(): Modifier {
    val bar = LocalBar.current
    return if (bar.vertical) width(bar.thickness) else this
}

/** A toolbar ink swatch; given a [drag] host and its [ink], it can also be pulled off the bar onto the page to fill. */
@Composable
internal fun Swatch(
    color: androidx.compose.ui.graphics.Color,
    active: Boolean,
    drag: ColorDropHost? = null,
    ink: Rgba? = null,
    onClick: () -> Unit,
) {
    val bar = LocalBar.current
    Box(
        modifier = Modifier
            .then(if (bar.vertical) Modifier.padding(vertical = 3.dp) else Modifier.padding(horizontal = 3.dp))
            .size(bar.swatch)
            .then(if (drag != null && ink != null) Modifier.colorDragSource(drag, ink, bar.vertical) else Modifier)
            // The selection ring takes the swatch's own colour, not the theme accent.
            .then(if (active) Modifier.border(2.dp, color, CircleShape) else Modifier)
            .padding(4.dp)
            .clip(CircleShape)
            .background(color)
            .saysColour(color, active)
            .clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
internal fun Label(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = LocalBarInk.current?.text?.copy(alpha = 0.7f) ?: LocalPalette.current.textDim.toComposeColor(),
        fontSize = LocalBar.current.label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(horizontal = 4.dp),
    )
}

@Composable
internal fun Separator() {
    Box(Modifier.padding(if (LocalBar.current.vertical) PaddingValues(vertical = 4.dp) else PaddingValues(horizontal = 4.dp))) { Rule() }
}

/** A hairline across the bar. */
@Composable
internal fun Rule() {
    val bar = LocalBar.current
    Box(
        Modifier
            .then(if (bar.vertical) Modifier.height(1.dp).width(bar.rule) else Modifier.width(1.dp).height(bar.rule))
            .background(barInk().rule),
    )
}

@Composable
private fun NoteInsertMenu(editor: Editor, onInsertImage: () -> Unit, onInsertPicturePages: () -> Unit, onTakePhoto: () -> Unit, onAddStickers: () -> Unit, onInsertAudio: () -> Unit, onRecordAudio: () -> Unit) {
    // Efnotes: no stickers here, they have their own button on the bar.
    InsertButton(
        owner = editor,
        tiles = listOf(
            InsertRow(XnotesIcons.image, stringResource(R.string.insert_group_image)) { onInsertImage() },
            InsertRow(XnotesIcons.camera, stringResource(R.string.take_photo)) { onTakePhoto() },
            InsertRow(XnotesIcons.paste, stringResource(R.string.paste)) { editor.pasteImage() },
        ),
        page = InsertRow(XnotesIcons.picturePage, stringResource(R.string.insert_picture_page)) { onInsertPicturePages() },
        onAudioFromFile = onInsertAudio,
        onRecord = onRecordAudio,
    )
}

/**
 * The sticker library popup: a grid of saved images that insert with one tap, so a
 * recurring image never needs the gallery round trip. Stickers live on disk (see
 * [Editor.stickers]); each tile decodes its own small preview off the main thread.
 */
@Composable
private fun StickersMenu(editor: Editor, onSheet: () -> Unit, onMaker: () -> Unit, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    // Efnotes: the web app's sticker menu: lately used, then Favoriler and Benimkiler (the packs, as
    // folders), then the ways to make more. "root", "favs", "mine" or a pack's name.
    val loose = stringResource(R.string.sticker_loose)
    val packs = buildList {
        addAll(editor.stickerPacks)
        if (editor.stickers.isNotEmpty()) add(Editor.StickerPack(loose, java.io.File(""), editor.stickers))
    }
    var at by remember { mutableStateOf("root") }
    var doomed by remember { mutableStateOf<Editor.StickerPack?>(null) }
    val insert: (java.io.File) -> Unit = { editor.insertSticker(it); onDismiss() }
    DropdownMenu(expanded = true, onDismissRequest = onDismiss, modifier = Modifier.width(if (at == "root") 290.dp else STICKER_PAGE)) {
        when (at) {
            "root" -> {
                val recent = editor.stickerRecents.take(5)
                if (recent.isNotEmpty()) {
                    MenuCaption(stringResource(R.string.sticker_recent))
                    Row(Modifier.padding(horizontal = MENU_IN), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        recent.forEach { f -> StickerCell(editor, f, 45.dp, onInsert = { insert(f) }) }
                    }
                    MenuDivider()
                }
                MenuItem(stringResource(R.string.sticker_favorites), XnotesIcons.star, more = true) { at = "favs" }
                MenuItem(stringResource(R.string.sticker_pack_mine), XnotesIcons.sticker, more = true) { at = "mine" }
                MenuDivider()
                MenuItem(stringResource(R.string.sticker_maker_menu), XnotesIcons.stickerPhoto) { onDismiss(); onMaker() }
                MenuItem(stringResource(R.string.sticker_sheet_menu), XnotesIcons.stickerSheet) { onDismiss(); onSheet() }
            }
            "favs" -> {
                MenuBack(stringResource(R.string.sticker_favorites)) { at = "root" }
                MenuDivider()
                if (editor.stickerFavorites.isEmpty()) NoStickers(XnotesIcons.star, stringResource(R.string.sticker_favorites_none), stringResource(R.string.sticker_favorites_empty))
                else StickerGrid(editor, editor.stickerFavorites, insert)
            }
            "mine" -> {
                MenuBack(stringResource(R.string.sticker_pack_mine)) { at = "root" }
                MenuDivider()
                if (packs.isEmpty()) {
                    NoStickers(XnotesIcons.sticker, stringResource(R.string.no_stickers))
                } else {
                    // Efnotes: two compact cards a row, as tall as their names need; the menu scrolls past three rows.
                    Column(Modifier.padding(horizontal = MENU_IN, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(STICKER_GAP)) {
                        packs.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(STICKER_GAP)) {
                                pair.forEach { pack ->
                                    androidx.compose.runtime.key(pack.name) {
                                        PackTile(pack, onOpen = { at = "pack:" + pack.name }, onRemove = { if (pack.name != loose) doomed = pack })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                val name = at.removePrefix("pack:")
                val pack = packs.firstOrNull { it.name == name }
                MenuBack(name) { at = "mine" }
                MenuDivider()
                val files = pack?.files.orEmpty()
                if (files.isEmpty()) NoStickers(XnotesIcons.sticker, stringResource(R.string.no_stickers)) else StickerGrid(editor, files, insert)
            }
        }
    }
    doomed?.let { pack ->
        SheetDialog(
            title = stringResource(R.string.sticker_pack_delete, pack.name),
            onDismiss = { doomed = null },
            foot = { ConfirmButtons(stringResource(R.string.delete), { doomed = null }, ButtonKind.DESTROY) { editor.removeStickerPack(pack); doomed = null } },
        )
    }
}

/** How wide the sticker menu's pages are, the room between what lies on them, and a sticker's square, four across. */
private val STICKER_PAGE = 320.dp
private val STICKER_GAP = 8.dp
private val STICKER_CELL = (STICKER_PAGE - MENU_IN * 2 - STICKER_GAP * 3) / 4

/** A page of the sticker menu with nothing on it: what it is for under its [icon], and [more] of how to fill it. */
@Composable
internal fun NoStickers(icon: ImageVector, text: String, more: String? = null) = Column(
    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 30.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val palette = LocalPalette.current
    Icon(icon, null, tint = palette.textFaint.toComposeColor(), modifier = Modifier.padding(bottom = 12.dp).size(46.dp))
    PanelText(text, size = 20f, weight = FontWeight.SemiBold, align = TextAlign.Center, maxLines = 2)
    if (more != null) PanelText(more, Modifier.padding(top = 5.dp), size = 15f, color = palette.textDim.toComposeColor(), align = TextAlign.Center, maxLines = 4)
}

/** Stickers four across; a tap drops one on the page, a long press offers Favoriler and Sil. */
@Composable
private fun StickerGrid(editor: Editor, files: List<java.io.File>, onInsert: (java.io.File) -> Unit) {
    val rows = ((files.size + 3) / 4).coerceAtMost(4)
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        horizontalArrangement = Arrangement.spacedBy(STICKER_GAP),
        verticalArrangement = Arrangement.spacedBy(STICKER_GAP),
        modifier = Modifier.padding(horizontal = MENU_IN, vertical = 6.dp).width(STICKER_PAGE - MENU_IN * 2).height(STICKER_CELL * rows + STICKER_GAP * (rows - 1)),
    ) {
        items(files, key = { it.path }) { f -> StickerCell(editor, f, STICKER_CELL, onInsert = { onInsert(f) }) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerCell(editor: Editor, file: java.io.File, size: androidx.compose.ui.unit.Dp, onInsert: () -> Unit) {
    val palette = LocalPalette.current
    var menu by remember { mutableStateOf(false) }
    val name = stringResource(R.string.sticker)
    Box(
        Modifier.size(size).clip(MaterialTheme.shapes.small).background(panelColors().card)
            .semantics { contentDescription = name }
            .combinedClickable(role = Role.Button, onClick = onInsert, onLongClick = { menu = true }),
        contentAlignment = Alignment.Center,
    ) {
        StickerThumb(file, size - 10.dp)
        if (editor.isFavoriteSticker(file)) Icon(XnotesIcons.starFilled, null, tint = palette.accent.toComposeColor(), modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(12.dp))
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            val fav = editor.isFavoriteSticker(file)
            MenuItem(stringResource(if (fav) R.string.sticker_unfavorite else R.string.sticker_favorite), XnotesIcons.star) { menu = false; editor.toggleFavoriteSticker(file) }
            MenuItem(stringResource(R.string.delete), XnotesIcons.trash, danger = true) { menu = false; editor.removeSticker(file) }
        }
    }
}

private val PACK_TILE = (STICKER_PAGE - MENU_IN * 2 - STICKER_GAP) / 2

/** A pack's card: up to four of its stickers, its name and how many it holds. Long press removes it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PackTile(pack: Editor.StickerPack, onOpen: () -> Unit, onRemove: () -> Unit) {
    val palette = LocalPalette.current
    Column(
        Modifier
            .width(PACK_TILE)
            .clip(MaterialTheme.shapes.medium)
            .background(panelColors().card)
            .combinedClickable(onClick = onOpen, onLongClick = onRemove)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        val shown = pack.files.take(4)
        Column(Modifier.fillMaxWidth().height(76.dp)) {
            for (r in 0 until 2) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    for (c in 0 until 2) {
                        val f = shown.getOrNull(r * 2 + c)
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            if (f != null) StickerThumb(f, 34.dp)
                        }
                    }
                }
            }
        }
        PanelText(pack.name, Modifier.padding(top = 6.dp), size = 14f, weight = FontWeight.SemiBold)
        PanelText(stringResource(R.string.sticker_pack_count, pack.files.size), size = 13f, color = palette.textDim.toComposeColor())
    }
}

@Composable
internal fun StickerThumb(file: java.io.File, size: androidx.compose.ui.unit.Dp) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val thumb by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { ImageDecoder.decodeSampledFile(file.path, px, px)?.asImageBitmap() }
    }
    thumb?.let { Image(bitmap = it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(size)) }
}

/**
 * Efnotes: picks a sticker-sheet picture and opens [StickerSheetDialog] on it; what is saved goes
 * into the sticker library. Held by the toolbar button, not the menu, so the result outlives the menu.
 */
@Composable
private fun rememberStickerSheetPicker(editor: Editor): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    var sheet by remember { mutableStateOf<ByteArray?>(null) }
    // Efnotes: a sheet usually comes from the photos (a screenshot or a saved picture), so the photo picker opens.
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            sheet = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (sheet == null) editor.message = context.getString(R.string.err_read_image)
        }
    }
    sheet?.let { bytes ->
        val name = remember(bytes) { editor.nextPackName() }
        StickerSheetDialog(bytes, name, onDismiss = { sheet = null }) { packName, picked ->
            editor.addStickerPack(packName, picked)
            sheet = null
        }
    }
    return {
        launcher.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}

/**
 * Efnotes "Fotoğraftan sticker": a photo is picked, cut out in [StickerMakerDialog], saved to the
 * library under Benimkiler and dropped on the page where the view is.
 */
@Composable
private fun rememberStickerMakerPicker(editor: Editor): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            photo = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (photo == null) editor.message = context.getString(R.string.err_read_image)
        }
    }
    photo?.let { bytes ->
        // Efnotes: the subject is cut out at once, as the iPhone's Photos does; a touch-up is optional.
        StickerMakerDialog(bytes, onDismiss = { photo = null }, autoCut = true) { png ->
            photo = null
            editor.addSticker(png)?.let { editor.insertSticker(it) }
        }
    }
    return {
        launcher.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}
