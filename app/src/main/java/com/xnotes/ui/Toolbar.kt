package com.xnotes.ui

import com.xnotes.ui.glass.glassHere
import com.xnotes.ui.glass.drawGlassBead
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolbarItem
import com.xnotes.platform.ImageDecoder
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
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
    onImportTemplate: () -> Unit = {},
    onInsertAudio: () -> Unit = {},
    onRecordAudio: () -> Unit = {},
    onTakePhoto: () -> Unit = {},
) {
    // The five stroke tools use the designed vector drawables (res/drawable/ic_stroke_*),
    // tinted at the call site like every other icon; the rest use the built-in line set.
    val toolIcons: Map<Tool, ImageVector> = mapOf(
        Tool.PEN to ImageVector.vectorResource(R.drawable.ic_stroke_regular),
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
                    onAddStickers = onAddStickers,
                    onInsertAudio = onInsertAudio,
                    onRecordAudio = onRecordAudio,
                    onTakePhoto = onTakePhoto,
                )
            }
        }
        if (editor.toolbarLayout.visibleSections.isNotEmpty()) Separator()
        NoteSettingsButton(editor, fullscreen, onToggleFullscreen, onImportTemplate)
        // Efnotes: fold the bar away into a small pill at the top, like the web app's ^ button.
        ToolbarIcon(XnotesIcons.chevronUp, stringResource(R.string.fold_toolbar)) { editor.tray.barCollapsed = true }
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
    onAddStickers: () -> Unit,
    onInsertAudio: () -> Unit,
    onRecordAudio: () -> Unit,
    onTakePhoto: () -> Unit,
) {
    when (item) {
        ToolbarItem.HOME -> ToolbarIcon(XnotesIcons.prev, stringResource(R.string.toolbar_home), label = stringResource(R.string.lbl_home)) { onOpenBackstage() }
        ToolbarItem.SIDEBAR ->
            ToolbarIcon(XnotesIcons.sidebar, stringResource(R.string.side_panel), active = editor.sidebarVisible, shortcut = Keys.SIDEBAR, label = stringResource(R.string.lbl_sidebar)) { editor.toggleSidebar() }

        ToolbarItem.PEN, ToolbarItem.DASHED, ToolbarItem.CALLIGRAPHY, ToolbarItem.SPEED,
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

        ToolbarItem.IMAGE -> NoteInsertMenu(editor, onInsertImage, onTakePhoto, onAddStickers, onInsertAudio, onRecordAudio)

        ToolbarItem.UNDO -> ToolbarIcon(XnotesIcons.undo, stringResource(R.string.undo), enabled = editor.canUndo, shortcut = Keys.UNDO, label = stringResource(R.string.lbl_undo)) { editor.undo() }
        ToolbarItem.REDO -> ToolbarIcon(XnotesIcons.redo, stringResource(R.string.redo), enabled = editor.canRedo, shortcut = Keys.REDO, label = stringResource(R.string.lbl_redo)) { editor.redo() }
        ToolbarItem.STICKER -> {
            var open by remember { mutableStateOf(false) }
            Box {
                val pickSheet = rememberStickerSheetPicker(editor)
                val pickMaker = rememberStickerMakerPicker(editor)
                val pickAi = rememberAiStickerPicker(editor)
                ToolbarIcon(XnotesIcons.sticker, stringResource(R.string.stickers), active = open, label = stringResource(R.string.toolbar_sticker)) { open = true }
                if (open) StickersMenu(editor, pickSheet, pickMaker, pickAi) { open = false }
            }
        }
        ToolbarItem.SEARCH ->
            ToolbarIcon(XnotesIcons.search, stringResource(R.string.search), active = editor.searchOpen, shortcut = Keys.SEARCH, label = stringResource(R.string.lbl_search)) { editor.toggleSearch() }

        ToolbarItem.COLORS -> editor.toolbarColors.take(editor.toolbarColorCount).forEachIndexed { i, color ->
            Box {
                Swatch(
                    color = color.toComposeColor(),
                    active = i == editor.activeColorIndex,
                    drag = editor,
                    ink = color,
                    onClick = { if (i == editor.activeColorIndex) setSwitcherIndex(i) else editor.pickColor(i) },
                )
                if (switcherIndex == i) ColorSwitcherPopup(editor, i) { setSwitcherIndex(null) }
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
    Box {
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
                setConfigForTool(null)
            }
        }
        if (configForTool == tool) {
            when {
                tool == Tool.SHAPE -> ShapeConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.ERASER -> EraserConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.SELECT -> SelectConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.TEXT -> TextToolConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.TEXT_BOX -> TextBoxConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.MARKUP -> MarkupToolPopup(editor) { setConfigForTool(null) }
                tool == Tool.TAPE -> TapeConfigPopup(editor) { setConfigForTool(null) }
                tool == Tool.INSERT_SPACE -> InsertSpaceConfigPopup(editor) { setConfigForTool(null) }
                else -> ToolConfigPopup(editor, tool) { setConfigForTool(null) }
            }
        }
    }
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

private const val SELECT_FADE_MS = 150

/** One hop of the glide along the bar: where it set out from and is headed, and how far it may stretch. */
internal class GlideTrip {
    var from = 0f
    var to = 0f
    var stretch = 0f
    /** Stretch left over from a hop cut short, let go of over the new one. */
    var carry = 0f

    /** Where the circle's centre is at [t] of the way: eased in and out along a half cosine. */
    fun x(t: Float) = from + (to - from) * (1 - cos(PI * t).toFloat()) / 2

    /** How drawn out it is at [t]: in step with its speed, so it swells and settles smoothly. */
    fun drawnOut(t: Float) = stretch * sin(PI * t).toFloat() + carry * (1 + cos(PI * t).toFloat()) / 2
}

/** A mark gliding along one axis, read while drawing: how faded in, where its centre is and how drawn out. */
internal class Glide internal constructor(
    private val trip: GlideTrip,
    private val progress: Animatable<Float, *>,
    private val shown: Animatable<Float, *>,
) {
    val visible: Float get() = shown.value
    val center: Float get() = trip.x(progress.value)
    val stretch: Float get() = trip.drawnOut(progress.value)

    /** Where the mark starts along the axis, [length] long before stretching; the leading side takes most of the stretch, so the tail trails. */
    fun start(length: Float): Float {
        val ahead = if (trip.to >= trip.from) GLIDE_LEAD else 1 - GLIDE_LEAD
        return center - length / 2 - stretch * (1 - ahead)
    }
}

/**
 * Glides to [along] (px) whenever it changes, drawn out in proportion to its speed: the stretch
 * builds slowly, peaks midway and gathers back as it lands. Null fades the mark out.
 */
@Composable
internal fun rememberGlide(along: Float?): Glide {
    val density = LocalDensity.current
    val trip = remember { GlideTrip() }
    val progress = remember { Animatable(1f) }
    val shown = remember { Animatable(0f) }
    LaunchedEffect(along) {
        if (along == null) {
            shown.animateTo(0f, tween(SELECT_FADE_MS))
            return@LaunchedEffect
        }
        val t = progress.value
        trip.carry = if (shown.value == 0f) 0f else trip.drawnOut(t)
        trip.from = if (shown.value == 0f) along else trip.x(t)
        trip.to = along
        val hopDp = abs(trip.to - trip.from) / density.density
        // Longer hops stretch further, levelling off towards the cap rather than hitting it.
        trip.stretch = with(density) { GLIDE_MAX_STRETCH.toPx() } * (1 - exp(-hopDp / GLIDE_REACH_DP))
        launch { shown.animateTo(1f, tween(SELECT_FADE_MS)) }
        progress.snapTo(0f)
        progress.animateTo(1f, tween((GLIDE_BASE_MS + hopDp * GLIDE_MS_PER_DP).toInt().coerceAtMost(GLIDE_MAX_MS), easing = LinearEasing))
    }
    return remember { Glide(trip, progress, shown) }
}

/** How long a gliding mark's icon takes to turn, so it changes with the mark's arrival rather than ahead of it. */
internal const val GLIDE_TINT_MS = 2 * SELECT_FADE_MS

private val GLIDE_MAX_STRETCH = 48.dp
private const val GLIDE_REACH_DP = 120f
private const val GLIDE_LEAD = 0.65f
private const val GLIDE_MS_PER_DP = 0.6f
private const val GLIDE_BASE_MS = 80f
private const val GLIDE_MAX_MS = 300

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
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val bar = LocalBar.current
    val pen = tool?.let { PEN_IMAGES[it] }?.takeIf { !bar.vertical }
    if (pen != null) {
        PenPictureButton(pen, contentDescription, active, hint, shortcut, onClick)
        return
    }
    val shown = label ?: tool?.let { TOOL_SHORT_LABEL[it] }?.let { stringResource(it) }
    if (shown != null && !bar.vertical) {
        LabeledToolButton(icon, contentDescription, shown, active, enabled, hint, shortcut, onClick)
        return
    }
    val tint = when {
        !enabled -> palette.disabled.toComposeColor()
        active -> palette.selectionForeground.toComposeColor()
        else -> palette.textDim.toComposeColor()
    }
    val circle = palette.selectionBackground.toComposeColor()
    // As glass a button's own mark is the same bead the gliding one is.
    val bead = glassHere()
    // No ripple: the circle is the feedback, and a white flash over it reads as a glitch.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.85f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "toolPress")
    Tooltip(contentDescription, hint = hint, shortcut = shortcut) {
        Box(
            Modifier.size(bar.button).clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(bar.circle)
                    .drawBehind {
                        if (!active) return@drawBehind
                        if (bead) drawGlassBead(Offset.Zero, size, circle, palette.isDark) else drawCircle(circle)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(bar.icon).graphicsLayer { scaleX = press; scaleY = press })
            }
        }
    }
}

/**
 * Efnotes pen: the picture hangs in the bar tip down, its back hidden above the bar's edge; the
 * armed pen slides down so more of it shows. Each pen takes only its own width, so the gaps are even.
 */
@Composable
private fun PenPictureButton(pen: PenImage, contentDescription: String, active: Boolean, hint: String?, shortcut: String?, onClick: () -> Unit) {
    val bar = LocalBar.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // Efnotes: pens hang long like the web app's, more of the barrel showing below the bar's top edge.
    val h = bar.button * 1.9f
    val w = h * (pen.w.toFloat() / pen.h)
    val lift by androidx.compose.animation.core.animateDpAsState(
        if (active) 0.dp else -bar.button * 0.2f,
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "penLift",
    )
    Tooltip(contentDescription, hint = hint, shortcut = shortcut) {
        Box(
            Modifier
                .width(w + 6.dp)
                .height(bar.button * 1.45f)
                .clipToBounds()
                .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Image(
                androidx.compose.ui.res.painterResource(pen.res),
                contentDescription = contentDescription,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .offset(y = lift + if (pressed) 3.dp else 0.dp)
                    .wrapContentHeight(Alignment.Bottom, unbounded = true)
                    .size(w, h)
                    // The pictures are drawn tip up; Efnotes hangs its pens tip down from the bar.
                    .graphicsLayer { rotationZ = 180f },
            )
        }
    }
}

/**
 * Efnotes: an insert button with its name under the icon (Sticker, Ekle, Metin, Şekil), so the
 * things you put on a page read at a glance. Armed or open, a soft rounded tile sits behind it.
 */
@Composable
private fun LabeledToolButton(icon: ImageVector, contentDescription: String, label: String, active: Boolean, enabled: Boolean, hint: String?, shortcut: String?, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val bar = LocalBar.current
    val tint = when {
        !enabled -> palette.disabled.toComposeColor()
        active -> palette.selectionForeground.toComposeColor()
        else -> palette.text.toComposeColor()
    }
    val tile = palette.selectionBackground.toComposeColor()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "labelPress")
    Tooltip(contentDescription, hint = hint, shortcut = shortcut) {
        Box(
            Modifier
                .height(bar.button)
                .widthIn(min = bar.button)
                .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .graphicsLayer { scaleX = press; scaleY = press }
                    .drawBehind { if (active) drawRoundRect(tile, cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx())) }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(bar.icon * 0.82f))
                Text(label, color = tint, fontSize = (bar.label.value - 2f).sp, maxLines = 1, lineHeight = (bar.label.value - 1f).sp)
            }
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
            .clickable(onClick = onClick),
    )
}

@Composable
internal fun Label(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = LocalPalette.current.textDim.toComposeColor(),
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
            .background(LocalPalette.current.border.toComposeColor()),
    )
}

@Composable
private fun NoteInsertMenu(editor: Editor, onInsertImage: () -> Unit, onTakePhoto: () -> Unit, onAddStickers: () -> Unit, onInsertAudio: () -> Unit, onRecordAudio: () -> Unit) {
    var stickersOpen by remember { mutableStateOf(false) }
    val pickSheet = rememberStickerSheetPicker(editor)
    val pickMaker = rememberStickerMakerPicker(editor)
    val pickAi = rememberAiStickerPicker(editor)
    InsertButton(
        owner = editor,
        imageRows = listOf(
            InsertRow(XnotesIcons.image, stringResource(R.string.insert_image_ellipsis)) { onInsertImage() },
            InsertRow(XnotesIcons.camera, stringResource(R.string.take_photo)) { onTakePhoto() },
            InsertRow(XnotesIcons.paste, stringResource(R.string.paste_image)) { editor.pasteImage() },
            InsertRow(XnotesIcons.sticker, stringResource(R.string.stickers), more = true) { stickersOpen = true },
        ),
        onAudioFromFile = onInsertAudio,
        onRecord = onRecordAudio,
    ) {
        if (stickersOpen) StickersMenu(editor, pickSheet, pickMaker, pickAi) { stickersOpen = false }
    }
}

/**
 * The sticker library popup: a grid of saved images that insert with one tap, so a
 * recurring image never needs the gallery round trip. Stickers live on disk (see
 * [Editor.stickers]); each tile decodes its own small preview off the main thread.
 */
@Composable
private fun StickersMenu(editor: Editor, onSheet: () -> Unit, onMaker: () -> Unit, onAi: () -> Unit, onDismiss: () -> Unit) {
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
    DropdownMenu(expanded = true, onDismissRequest = onDismiss, modifier = Modifier.width(280.dp)) {
        when (at) {
            "root" -> {
                val recent = editor.stickerRecents.take(5)
                if (recent.isNotEmpty()) {
                    Text(stringResource(R.string.sticker_recent), color = palette.textDim.toComposeColor(), fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 8.dp))
                    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        recent.forEach { f -> StickerCell(editor, f, 44.dp, onInsert = { insert(f) }) }
                    }
                    Box(Modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth().height(1.dp).background(palette.border.toComposeColor()))
                }
                MenuLine(XnotesIcons.star, 0xFFF6E7C8, 0xFFB7811B, stringResource(R.string.sticker_favorites), more = true) { at = "favs" }
                MenuLine(XnotesIcons.sticker, 0xFFF9DDE6, 0xFFC2416F, stringResource(R.string.sticker_pack_mine), more = true) { at = "mine" }
                MenuLine(XnotesIcons.sparkles, 0xFFE8E1FA, 0xFF6A4FD8, stringResource(R.string.sticker_maker_menu)) { onDismiss(); onMaker() }
                MenuLine(XnotesIcons.gridPlus, 0xFFDDEBFB, 0xFF2F7BD8, stringResource(R.string.sticker_sheet_menu)) { onDismiss(); onSheet() }
                MenuLine(XnotesIcons.magicWand, 0xFFFBE3D6, 0xFFD9622B, stringResource(R.string.ai_sticker_menu)) { onDismiss(); onAi() }
                // Efnotes: locked stickers on these pages are let go again from here.
                if (editor.lockedInView > 0) {
                    MenuLine(XnotesIcons.unlock, 0xFFDDF3E3, 0xFF2E8B57, stringResource(R.string.unlock)) { onDismiss(); editor.unlockInView() }
                }
            }
            "favs" -> {
                MenuBackHeader(stringResource(R.string.sticker_favorites)) { at = "root" }
                StickerGrid(editor, editor.stickerFavorites, stringResource(R.string.sticker_favorites_empty), insert)
            }
            "mine" -> {
                MenuBackHeader(stringResource(R.string.sticker_pack_mine)) { at = "root" }
                if (packs.isEmpty()) {
                    Text(stringResource(R.string.no_stickers), color = palette.textDim.toComposeColor(), fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                } else {
                    val rows = ((packs.size + 1) / 2).coerceAtMost(3)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).width(PACK_TILE * 2 + 10.dp).height(PACK_TILE_H * rows + 10.dp * (rows - 1)),
                    ) {
                        items(packs, key = { it.name }) { pack ->
                            PackTile(pack, onOpen = { at = "pack:" + pack.name }, onRemove = { if (pack.name != loose) doomed = pack })
                        }
                    }
                }
            }
            else -> {
                val name = at.removePrefix("pack:")
                val pack = packs.firstOrNull { it.name == name }
                MenuBackHeader(name) { at = "mine" }
                StickerGrid(editor, pack?.files.orEmpty(), stringResource(R.string.no_stickers), insert)
            }
        }
    }
    doomed?.let { pack ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { doomed = null },
            title = { Text(stringResource(R.string.sticker_pack_delete, pack.name)) },
            confirmButton = { TextButton(onClick = { editor.removeStickerPack(pack); doomed = null }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { doomed = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** A row of the sticker menu: a soft coloured tile with its icon, the label, and › when it opens a list. */
@Composable
private fun MenuLine(icon: androidx.compose.ui.graphics.vector.ImageVector, tile: Long, tint: Long, label: String, more: Boolean = false, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(46.dp).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Color(tile)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color(tint), modifier = Modifier.size(17.dp))
        }
        Text(label, color = palette.text.toComposeColor(), fontSize = 14.5.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 12.dp))
        if (more) Icon(XnotesIcons.chevronRight, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun MenuBackHeader(title: String, onBack: () -> Unit) {
    val palette = LocalPalette.current
    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(38.dp).clip(androidx.compose.foundation.shape.CircleShape).background(palette.panel.toComposeColor()).clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { Icon(XnotesIcons.chevronLeft, stringResource(R.string.back), tint = palette.text.toComposeColor(), modifier = Modifier.size(20.dp)) }
        Text(title, color = palette.text.toComposeColor(), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp), maxLines = 1)
    }
}

/** Stickers four across; a tap drops one on the page, a long press offers Favoriler and Sil. */
@Composable
private fun StickerGrid(editor: Editor, files: List<java.io.File>, empty: String, onInsert: (java.io.File) -> Unit) {
    val palette = LocalPalette.current
    if (files.isEmpty()) {
        Text(empty, color = palette.textDim.toComposeColor(), fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        return
    }
    val rows = ((files.size + 3) / 4).coerceAtMost(4)
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).width(58.dp * 4 + 6.dp * 3).height(58.dp * rows + 6.dp * (rows - 1)),
    ) {
        items(files, key = { it.path }) { f -> StickerCell(editor, f, 58.dp, onInsert = { onInsert(f) }) }
    }
    Text(stringResource(R.string.stickers_hint), color = palette.textDim.toComposeColor(), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerCell(editor: Editor, file: java.io.File, size: androidx.compose.ui.unit.Dp, onInsert: () -> Unit) {
    val palette = LocalPalette.current
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(palette.panel.toComposeColor())
            .combinedClickable(onClick = onInsert, onLongClick = { menu = true }),
        contentAlignment = Alignment.Center,
    ) {
        StickerThumb(file, size - 10.dp)
        if (editor.isFavoriteSticker(file)) Icon(XnotesIcons.star, null, tint = Color(0xFFE0A21B), modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(12.dp))
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            val fav = editor.isFavoriteSticker(file)
            DropdownMenuItem(
                text = { Text(stringResource(if (fav) R.string.sticker_unfavorite else R.string.sticker_favorite)) },
                leadingIcon = { Icon(XnotesIcons.star, null, modifier = Modifier.size(18.dp)) },
                onClick = { menu = false; editor.toggleFavoriteSticker(file) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                leadingIcon = { Icon(XnotesIcons.trash, null, modifier = Modifier.size(18.dp)) },
                onClick = { menu = false; editor.removeSticker(file) },
            )
        }
    }
}

private val PACK_TILE = 118.dp
private val PACK_TILE_H = 128.dp

/** A pack's card: up to four of its stickers, its name and how many it holds. Long press removes it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PackTile(pack: Editor.StickerPack, onOpen: () -> Unit, onRemove: () -> Unit) {
    val palette = LocalPalette.current
    Column(
        Modifier
            .width(PACK_TILE)
            .height(PACK_TILE_H)
            .clip(MaterialTheme.shapes.medium)
            .background(palette.panel.toComposeColor())
            .combinedClickable(onClick = onOpen, onLongClick = onRemove)
            .padding(8.dp),
    ) {
        val shown = pack.files.take(4)
        Column(Modifier.fillMaxWidth().height(76.dp)) {
            for (r in 0 until 2) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    for (c in 0 until 2) {
                        val f = shown.getOrNull(r * 2 + c)
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            if (f != null) StickerThumb(f, 36.dp)
                        }
                    }
                }
            }
        }
        Text(pack.name, color = palette.text.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(stringResource(R.string.sticker_pack_count, pack.files.size), color = palette.textDim.toComposeColor(), fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun StickerThumb(file: java.io.File, size: androidx.compose.ui.unit.Dp) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val thumb by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { ImageDecoder.decodeSampledFile(file.path, px, px)?.asImageBitmap() }
    }
    thumb?.let { Image(bitmap = it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(size)) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerTile(file: java.io.File, size: androidx.compose.ui.unit.Dp = 72.dp, onInsert: () -> Unit, onRemove: () -> Unit) {
    val palette = LocalPalette.current
    val thumbPx = with(LocalDensity.current) { size.roundToPx() }
    val thumb by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            ImageDecoder.decodeSampledFile(file.path, thumbPx, thumbPx)?.asImageBitmap()
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(MaterialTheme.shapes.small)
            .border(1.dp, palette.border.toComposeColor(), MaterialTheme.shapes.small)
            .combinedClickable(onClick = onInsert, onLongClick = onRemove),
        contentAlignment = Alignment.Center,
    ) {
        thumb?.let {
            Image(
                bitmap = it,
                contentDescription = stringResource(R.string.sticker),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(3.dp),
            )
        }
    }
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
 * Efnotes "Fotoğraftan sticker yap": a photo is picked, cut out in [StickerMakerDialog], saved to the
 * library under Benimkiler and dropped on the page where the view is.
 */
@Composable
private fun rememberAiStickerPicker(editor: Editor): () -> Unit {
    // Efnotes: words in, a drawn picture out, then the sticker maker with its ground already cleared.
    var asking by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf<ByteArray?>(null) }
    if (asking) AiStickerDialog(onDismiss = { asking = false }) { bytes -> asking = false; picture = bytes }
    picture?.let { bytes ->
        StickerMakerDialog(bytes, onDismiss = { picture = null }, autoCut = true) { png ->
            picture = null
            editor.addSticker(png)?.let { editor.insertSticker(it) }
        }
    }
    return { asking = true }
}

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
        StickerMakerDialog(bytes, onDismiss = { photo = null }) { png ->
            photo = null
            editor.addSticker(png)?.let { editor.insertSticker(it) }
        }
    }
    return {
        launcher.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}
