package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.LocalUiFamily
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.nested
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.max
import kotlinx.coroutines.flow.first

/*
 * The library's top row: what moves about the library at its start, its three places in the middle, and at its end
 * the search, the View menu and the button that makes something new. The page's own name lies under it, and scrolls
 * away with the files.
 */

/** Where the library's tabs lead. A folder lies under [LIBRARY]. */
internal enum class LibraryTab(val label: Int) { LIBRARY(R.string.library_title), FAVOURITES(R.string.favourites), FOLDERS(R.string.folders) }

/** How far in from the page's own edge the covers, and the words over them, stand. */
internal val LIBRARY_IN = 12.dp

/** The row itself: [middle] in the middle of the page, moving aside when [start] or [end] need the room. */
@Composable
internal fun LibraryBar(start: @Composable () -> Unit, end: @Composable RowScope.() -> Unit, modifier: Modifier = Modifier, middle: @Composable () -> Unit = {}) {
    Layout(
        content = {
            Box { start() }
            Box { middle() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = end)
        },
        modifier = modifier.fillMaxWidth().height(EXPLORER_HEADER),
    ) { parts, c ->
        val gap = 10.dp.roundToPx()
        val free = c.copy(minWidth = 0, minHeight = 0)
        val a = parts[0].measure(free)
        val b = parts[2].measure(free.copy(maxWidth = (c.maxWidth - a.width).coerceAtLeast(0)))
        val first = if (a.width > 0) a.width + gap else 0
        val last = c.maxWidth - if (b.width > 0) b.width + gap else 0
        val m = parts[1].measure(free.copy(maxWidth = (last - first).coerceAtLeast(0)))
        layout(c.maxWidth, c.maxHeight) {
            fun mid(h: Int) = (c.maxHeight - h) / 2
            a.placeRelative(0, mid(a.height))
            m.placeRelative(((c.maxWidth - m.width) / 2).coerceIn(first, (last - m.width).coerceAtLeast(first)), mid(m.height))
            b.placeRelative(c.maxWidth - b.width, mid(b.height))
        }
    }
}

/** A white capsule afloat over the files, holding what stands in it side by side, over what [under] draws. */
@Composable
internal fun FloatPill(modifier: Modifier = Modifier, height: Dp = 44.dp, pad: Dp = 0.dp, under: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = if (height > 46.dp) MaterialTheme.shapes.large else MaterialTheme.shapes.medium
    Row(
        modifier.height(height).softLift(shape).clip(shape).background(LocalPalette.current.plate.toComposeColor()).solid().padding(horizontal = pad).then(under),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

/** An icon in a [FloatPill]. */
@Composable
internal fun PillIcon(icon: ImageVector, label: String, tint: Color? = null, enabled: Boolean = true, onClick: () -> Unit) = Tooltip(label) {
    Box(Modifier.size(44.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        val palette = LocalPalette.current
        Icon(icon, label, tint = if (!enabled) palette.textFaint.toComposeColor() else tint ?: palette.text.toComposeColor(), modifier = Modifier.size(22.dp))
    }
}

/** A word in a [FloatPill] that does something. */
@Composable
internal fun PillWord(text: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(Modifier.fillMaxHeight().clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        PanelText(text, color = (if (!enabled) palette.textFaint else if (danger) palette.danger else palette.text).toComposeColor())
    }
}

/** The library's places, the one shown filled in. [wide], they share the whole row between them. */
@Composable
internal fun LibraryTabs(at: LibraryTab?, modifier: Modifier = Modifier, wide: Boolean = false, onPick: (LibraryTab) -> Unit) {
    val palette = LocalPalette.current
    val inner = MaterialTheme.shapes.medium.nested(4.dp, LocalDensity.current)
    val chosen = palette.fill.toComposeColor()
    val pill = remember { Slide() }
    pill.to(at?.ordinal ?: -1, moves = true)
    FloatPill(modifier.selectableGroup(), pad = 4.dp, under = with(pill) {
        Modifier.mark { whole ->
            val high = 36.dp.toPx()
            translate(top = (whole.height - high) / 2f) { drawOutline(inner.createOutline(Size(whole.width, high), layoutDirection, this), chosen) }
        }
    }) {
        LibraryTab.entries.forEach { tab ->
            val on = tab == at
            Box(
                (if (wide) Modifier.weight(1f) else Modifier).then(with(pill) { Modifier.spot(tab.ordinal) }).height(36.dp).clip(inner)
                    .selectable(on, role = Role.Tab) { onPick(tab) }.padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) { PanelText(stringResource(tab.label), size = 15f, weight = if (on) FontWeight.SemiBold else FontWeight.Medium) }
        }
    }
}

/** What is searched for: a field that takes the whole row, and its ✕, which ends the search. */
@Composable
internal fun LibrarySearch(query: String, onQuery: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier, hint: String = stringResource(R.string.search_notes)) {
    val palette = LocalPalette.current
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val close = { focusManager.clearFocus(); onClose() }
    LaunchedEffect(Unit) { if (query.isEmpty()) runCatching { focus.requestFocus() } }
    BackHandler(onBack = close)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        FloatPill(Modifier.weight(1f), pad = 0.dp) {
            Spacer(Modifier.width(14.dp))
            Icon(XnotesIcons.search, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(fontFamily = LocalUiFamily.current, color = palette.text.toComposeColor(), fontSize = ROW_TEXT),
                cursorBrush = SolidColor(palette.accent.toComposeColor()),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) PanelText(hint, color = palette.textFaint.toComposeColor())
                        field()
                    }
                },
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            if (query.isNotEmpty()) Box(
                Modifier.size(44.dp).clickable(role = Role.Button) { onQuery(""); runCatching { focus.requestFocus() } }, contentAlignment = Alignment.Center,
            ) { ClearMark(stringResource(R.string.clear_search)) }
            else Spacer(Modifier.width(14.dp))
        }
        RoundPlate(XnotesIcons.close, stringResource(R.string.end_search), onClick = close)
    }
}

/** The round ✕ in a field that empties it. */
@Composable
internal fun ClearMark(label: String, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Box(modifier.size(20.dp).background(palette.textFaint.toComposeColor(), CircleShape), contentAlignment = Alignment.Center) {
        Icon(XnotesIcons.close, label, tint = palette.plate.toComposeColor(), modifier = Modifier.size(12.dp))
    }
}

/** A page's name over its files: [text], with its [mark] before it. */
@Composable
internal fun LibraryHeading(text: String, modifier: Modifier = Modifier, size: Float = 34f, mark: (@Composable () -> Unit)? = null, end: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = LIBRARY_IN, end = LIBRARY_IN, top = if (size < 30f) 20.dp else 8.dp, bottom = 15.dp).height(if (size < 30f) 28.dp else 41.dp), verticalAlignment = Alignment.CenterVertically) {
        if (mark != null) { mark(); Spacer(Modifier.width(12.dp)) }
        PanelText(text, Modifier.weight(1f, fill = false), size = size, weight = FontWeight.Bold)
        if (end != null) end()
    }
}

/** The library's own name: the logo and the app's. */
@Composable
internal fun EfnotesHeading(modifier: Modifier = Modifier) = LibraryHeading("Efnotes", modifier, size = 32f, mark = { EfnotesLogo(29.dp) })

/** The pink + and its menu: everything that can be made or brought in here. */
@Composable
internal fun CreateButton(onCreateMode: (CreateMode) -> Unit, onImportPdf: () -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        RoundPlate(XnotesIcons.plus, stringResource(R.string.create_new), ahead = true) { open = true }
        TileMenu(open, { open = false }, 250.dp) {
            @Composable
            fun row(label: Int, icon: ImageVector, onPick: () -> Unit) = CardRow(stringResource(label), icon) { open = false; onPick() }
            row(R.string.quick_note, XnotesIcons.quickPen) { onCreateMode(CreateMode.QUICK) }
            Column {
                row(R.string.make_notebook, XnotesIcons.notebook) { onCreateMode(CreateMode.FILE) }
                row(R.string.make_planner, XnotesIcons.calendar) { onCreateMode(CreateMode.PLANNER) }
                row(R.string.make_diary, XnotesIcons.bookOpen) { onCreateMode(CreateMode.DIARY) }
                row(R.string.make_canvas, XnotesIcons.canvas) { onCreateMode(CreateMode.CANVAS) }
            }
            Column {
                row(R.string.make_folder, XnotesIcons.newFolder) { onCreateMode(CreateMode.FOLDER) }
                row(R.string.make_from_pdf, XnotesIcons.importDoc, onImportPdf)
            }
        }
    }
}

/** An empty place, or a search that finds nothing: what it is under its [icon], and [more] of what to do. */
@Composable
internal fun EmptyPane(text: String, icon: ImageVector? = null, more: String? = null, action: (@Composable () -> Unit)? = null) = Column(
    Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 140.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) {
    val palette = LocalPalette.current
    val dim = palette.textDim.toComposeColor()
    if (icon == null) PanelText(text, color = dim, align = TextAlign.Center, maxLines = 4) else {
        Icon(icon, null, tint = palette.textFaint.toComposeColor(), modifier = Modifier.padding(bottom = 16.dp).size(64.dp))
        PanelText(text, size = 22f, weight = FontWeight.Bold, align = TextAlign.Center, maxLines = 3)
        if (more != null) PanelText(more, Modifier.padding(top = 6.dp).widthIn(max = 360.dp), color = dim, align = TextAlign.Center, maxLines = 4)
    }
    action?.invoke()
}
