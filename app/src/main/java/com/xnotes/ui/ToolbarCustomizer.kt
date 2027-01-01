package com.xnotes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.tools.ToolbarItem
import com.xnotes.core.tools.ToolbarLayout
import com.xnotes.core.tools.ToolbarSection
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

/** What a row of the arranger is made of, from its edge: a round button, the tool's icon or pen, its name. Its line starts under the name. */
private val TOOL_IN = 16.dp
private val TOOL_GAP = 12.dp
private val TOOL_MARK = 22.dp
private val TOOL_ICON = 24.dp
private val TOOL_ROW = 44.dp
private val TOOL_LINE = TOOL_IN + TOOL_MARK + TOOL_GAP + TOOL_ICON + TOOL_GAP

/** The green a tool is put back on the bar with, as the plus of a list is everywhere. */
private val ADD_GREEN = Color(0xFF248A3D)

/** The tool being dragged: where the finger has it, and the slot it would land in, as (section, entry). Only drawing reads what moves. */
@Stable
private class ToolDrag {
    var item by mutableStateOf<ToolbarItem?>(null)
    var finger by mutableFloatStateOf(0f)
    var grab = 0f
    var to by mutableStateOf<Pair<Int, Int>?>(null)

    // Plain maps, read only while dragging.
    val rows = mutableMapOf<ToolbarItem, Rect>()
    val sections = mutableMapOf<Int, Rect>()

    fun aim(layout: ToolbarLayout) {
        if (item != null) to = toolbarDropTarget(layout, finger, rows, sections)
    }

    fun end() {
        item = null
        to = null
    }
}

/**
 * One bar's arranger, a page of the settings: a card for each section of the bar, a row for each tool on it. A
 * row's minus takes its tool off the bar, into the last card, whose plus puts it back; its handle drags it, in
 * its own card or to another; a press held on it opens what its section can do.
 */
@Composable
internal fun ToolbarArrangePage(editor: Editor, canvas: Boolean, onBack: () -> Unit) {
    fun current(): ToolbarLayout = if (canvas) editor.canvasToolbarLayout else editor.toolbarLayout
    fun apply(next: ToolbarLayout) {
        if (canvas) editor.applyCanvasToolbarLayout(next) else editor.applyToolbarLayout(next)
    }
    val layout = current()
    val scroll = rememberScrollState()
    val drag = remember { ToolDrag() }
    var page by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(Rect.Zero) }
    // A card a frame: thirty rows at once are more than one frame holds.
    var up by remember { mutableIntStateOf(2) }
    LaunchedEffect(Unit) { while (up <= current().sections.size) withFrameNanos { up++ } }

    Box(Modifier.fillMaxSize().onGloballyPositioned { page = it.boundsInRoot().topLeft }) {
        Column(Modifier.fillMaxSize()) {
            PrefPageTitle(
                stringResource(if (canvas) R.string.pref_canvas_toolbar else R.string.pref_note_toolbar), onBack,
                onReset = { apply(if (canvas) ToolbarLayout.CANVAS_DEFAULT else ToolbarLayout.DEFAULT) },
            )
            Column(
                Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { viewport = it.boundsInRoot() }.verticalScroll(scroll)
                    .padding(start = PAGE_IN, end = PAGE_IN, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                layout.sections.forEachIndexed { sec, section ->
                    if (sec < up) SectionCard(
                        sec, section, layout.sections.size, drag,
                        onHide = { i -> apply(current().toggleVisible(sec, i)) },
                        onRemove = { apply(current().removeSection(sec)) },
                        onMove = { to -> apply(current().moveSection(sec, to)) },
                        onLift = { item, at ->
                            drag.item = item
                            drag.grab = at
                            drag.finger = (drag.rows[item]?.top ?: 0f) + at
                            drag.aim(current())
                        },
                        onDrag = { drag.finger += it; drag.aim(current()) },
                        onDrop = {
                            val to = drag.to
                            val now = current()
                            val from = now.sections.indexOfFirst { s -> s.entries.any { it.item == drag.item } }
                            if (to != null && from >= 0) apply(now.moveItem(from, now.sections[from].entries.indexOfFirst { it.item == drag.item }, to.first, to.second))
                            drag.end()
                        },
                    )
                }
                if (up >= layout.sections.size) {
                    PanelCard(padding = PaddingValues(0.dp)) { actionItem(stringResource(R.string.add_section)) { apply(current().addSection()) }.row() }
                    HiddenCard(layout) { sec, i -> apply(current().toggleVisible(sec, i)) }
                    PrefFoot(stringResource(R.string.pref_arrange_hint))
                }
            }
        }
        val item = drag.item
        val width = item?.let { drag.rows[it]?.width }
        if (item != null && width != null) LiftedTool(
            item,
            Modifier.padding(start = PAGE_IN).width(with(LocalDensity.current) { width.toDp() }).graphicsLayer { translationY = drag.finger - drag.grab - page.y },
        )
    }

    // Near the top or bottom of the page while dragging, ease the page along so every slot can be reached.
    LaunchedEffect(drag.item != null) {
        while (drag.item != null) {
            val band = 90f
            val y = drag.finger
            val delta = when {
                y < viewport.top + band -> -((viewport.top + band - y) / band) * 14f
                y > viewport.bottom - band -> ((y - (viewport.bottom - band)) / band) * 14f
                else -> 0f
            }
            if (delta != 0f) {
                scroll.scrollBy(delta)
                drag.aim(current())
            }
            delay(16L)
        }
    }
}

/**
 * The slot (section, entry) a finger at [y] would drop a tool in, in root coordinates: the section it is in, else
 * the nearest, before the first tool on the bar whose middle is below it. Null while no section has been measured.
 */
internal fun toolbarDropTarget(layout: ToolbarLayout, y: Float, rows: Map<ToolbarItem, Rect>, sections: Map<Int, Rect>): Pair<Int, Int>? {
    val sec = layout.sections.indices.filter { it in sections }.minByOrNull { i -> sections.getValue(i).let { maxOf(it.top - y, 0f, y - it.bottom) } } ?: return null
    val entries = layout.sections[sec].entries
    val before = entries.indexOfFirst { e -> e.visible && rows[e.item]?.let { y < it.center.y } == true }
    return sec to if (before >= 0) before else entries.size
}

/** One section's tools, or where its first would go. */
@Composable
private fun SectionCard(
    sec: Int,
    section: ToolbarSection,
    count: Int,
    drag: ToolDrag,
    onHide: (Int) -> Unit,
    onRemove: () -> Unit,
    onMove: (Int) -> Unit,
    onLift: (ToolbarItem, Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDrop: () -> Unit,
) {
    val line = LocalPalette.current.accent.toComposeColor()
    val shown = section.entries.withIndex().filter { it.value.visible }
    // A tool let go past the last of those on the bar lands behind the hidden ones too.
    val end = section.entries.size
    DisposableEffect(sec) { onDispose { drag.sections.remove(sec) } }
    Box(Modifier.onGloballyPositioned { drag.sections[sec] = it.boundsInRoot() }) {
        PanelCard(padding = PaddingValues(0.dp)) {
            if (shown.isEmpty()) EmptySection(Modifier.dropLine(line, { drag.to == sec to end }), onRemove.takeIf { count > 1 && section.entries.isEmpty() })
            shown.forEachIndexed { n, (i, entry) ->
                if (n > 0) CardDivider(TOOL_LINE)
                key(entry.item) {
                    ToolRow(
                        entry.item,
                        Modifier.dropLine(line, { drag.to == sec to i }, { n == shown.lastIndex && drag.to == sec to end }),
                        sec, count, drag,
                        onHide = { onHide(i) }, onRemove = onRemove, onMove = onMove, onLift = onLift, onDrag = onDrag, onDrop = onDrop,
                    )
                }
            }
        }
    }
}

/** Where a dragged tool would land: a bar of [colour] at the row's head or foot. */
private fun Modifier.dropLine(colour: Color, head: () -> Boolean, foot: () -> Boolean = { false }): Modifier = drawWithContent {
    drawContent()
    val thick = 3.dp.toPx()
    val from = TOOL_IN.toPx()
    fun line(y: Float) = drawRoundRect(colour, Offset(from, y), Size(size.width - 2 * from, thick), CornerRadius(thick / 2))
    if (head()) line(0f)
    if (foot()) line(size.height - thick)
}

@Composable
private fun EmptySection(modifier: Modifier, onRemove: (() -> Unit)?) {
    Row(modifier.fillMaxWidth().heightIn(min = TOOL_ROW).padding(horizontal = TOOL_IN), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TOOL_GAP)) {
        if (onRemove != null) ToolMark(stringResource(R.string.delete_section), LocalPalette.current.danger.toComposeColor(), XnotesIcons.minus, onRemove)
        PanelText(stringResource(R.string.drop_here), color = LocalPalette.current.textDim.toComposeColor())
    }
}

@Composable
private fun ToolRow(
    item: ToolbarItem,
    modifier: Modifier,
    sec: Int,
    count: Int,
    drag: ToolDrag,
    onHide: () -> Unit,
    onRemove: () -> Unit,
    onMove: (Int) -> Unit,
    onLift: (ToolbarItem, Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDrop: () -> Unit,
) {
    val name = stringResource(item.labelRes)
    val options = stringResource(R.string.pref_section_options)
    var menu by remember { mutableStateOf(false) }
    // The gestures below are set up once for a tool, so they ask for the latest of what they call.
    val lift by rememberUpdatedState(onLift)
    val move by rememberUpdatedState(onDrag)
    val drop by rememberUpdatedState(onDrop)
    DisposableEffect(item) { onDispose { drag.rows.remove(item) } }
    Box {
        ToolFace(
            item,
            modifier.onGloballyPositioned { drag.rows[item] = it.boundsInRoot() }
                .graphicsLayer { alpha = if (drag.item == item) 0.3f else 1f }
                .semantics { onLongClick(options) { menu = true; true } }
                .pointerInput(item) { detectTapGestures(onLongPress = { menu = true }) },
            mark = { ToolMark(stringResource(R.string.pref_hide_tool, name), LocalPalette.current.danger.toComposeColor(), XnotesIcons.minus, onHide) },
        ) {
            val says = stringResource(R.string.pref_move_tool, name)
            Box(
                Modifier.size(TOOL_ROW).offset(x = 12.dp).semantics { contentDescription = says }.pointerInput(item) {
                    // Measured where the row itself stands, whose top the handle's is.
                    detectDragGestures(onDragStart = { lift(item, it.y) }, onDragEnd = { drop() }, onDragCancel = { drag.end() }) { change, by ->
                        change.consume()
                        move(by.y)
                    }
                },
                contentAlignment = Alignment.Center,
            ) { Icon(XnotesIcons.dragHandle, null, tint = LocalPalette.current.textFaint.toComposeColor(), modifier = Modifier.size(20.dp)) }
        }
        DropdownMenu(menu, { menu = false }) {
            MenuItem(stringResource(R.string.section_up), XnotesIcons.arrowUp, enabled = sec > 0) { menu = false; onMove(sec - 1) }
            MenuItem(stringResource(R.string.section_down), XnotesIcons.arrowDown, enabled = sec < count - 1) { menu = false; onMove(sec + 1) }
            if (count > 1) {
                MenuDivider()
                MenuItem(stringResource(if (sec > 0) R.string.section_merge_up else R.string.section_merge_down), XnotesIcons.group) { menu = false; onRemove() }
            }
        }
    }
}

/** The tools that are off the bar, each with the plus that puts it back where it was. */
@Composable
private fun HiddenCard(layout: ToolbarLayout, onShow: (section: Int, entry: Int) -> Unit) {
    val hidden = layout.sections.flatMapIndexed { sec, s -> s.entries.mapIndexedNotNull { i, e -> if (e.visible) null else Triple(e.item, sec, i) } }
    if (hidden.isEmpty()) return
    Column {
        PrefCaption(stringResource(R.string.pref_hidden_tools), top = 8.dp)
        PanelCard(padding = PaddingValues(0.dp)) {
            hidden.forEachIndexed { n, (item, sec, i) ->
                if (n > 0) CardDivider(TOOL_LINE)
                ToolFace(item, mark = { ToolMark(stringResource(R.string.pref_show_tool, stringResource(item.labelRes)), ADD_GREEN, XnotesIcons.plus) { onShow(sec, i) } })
            }
        }
    }
}

/** A tool's row: its [mark], its icon or the pen it is, its name and the [end]. */
@Composable
private fun ToolFace(item: ToolbarItem, modifier: Modifier = Modifier, mark: @Composable () -> Unit = {}, end: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = TOOL_ROW).padding(horizontal = TOOL_IN),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TOOL_GAP),
    ) {
        Box(Modifier.size(TOOL_MARK)) { mark() }
        Box(Modifier.size(TOOL_ICON, 32.dp), contentAlignment = Alignment.Center) {
            val pen = CANVAS_TOOL_OF[item]?.let { PEN_IMAGES[it] }
            val icon = item.glyph
            if (pen != null) PenTip(pen) else if (icon != null) Icon(icon, null, tint = LocalPalette.current.text.toComposeColor(), modifier = Modifier.size(21.dp))
        }
        PanelText(stringResource(item.labelRes), Modifier.weight(1f))
        end()
    }
}

/** The upper third of a pen as it stands in the bar. */
@Composable
private fun PenTip(pen: PenImage) {
    val high = 96.dp
    Box(Modifier.size(TOOL_ICON, 32.dp).clipToBounds(), contentAlignment = Alignment.TopCenter) {
        Image(
            painterResource(pen.res), null, contentScale = ContentScale.FillBounds,
            modifier = Modifier.padding(top = 3.dp).wrapContentHeight(Alignment.Top, unbounded = true).size(high * (pen.w.toFloat() / pen.h), high),
        )
    }
}

/** A row's round button, a [sign] on [colour]; its touch is twice its size. */
@Composable
private fun ToolMark(says: String, colour: Color, sign: ImageVector, onClick: () -> Unit) {
    Box(
        Modifier.requiredSize(TOOL_ROW).clip(CircleShape).semantics { contentDescription = says }.clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(TOOL_MARK).background(colour, CircleShape), contentAlignment = Alignment.Center) {
            Icon(sign, null, tint = Color.White, modifier = Modifier.size(14.dp))
        }
    }
}

/** The dragged tool under the finger, as its row looks. */
@Composable
private fun LiftedTool(item: ToolbarItem, modifier: Modifier) {
    val shape = MaterialTheme.shapes.medium
    ToolFace(item, modifier.shadow(10.dp, shape).background(cardFill(), shape)) {
        Box(Modifier.size(TOOL_ROW).offset(x = 12.dp), contentAlignment = Alignment.Center) {
            Icon(XnotesIcons.dragHandle, null, tint = LocalPalette.current.textDim.toComposeColor(), modifier = Modifier.size(20.dp))
        }
    }
}
