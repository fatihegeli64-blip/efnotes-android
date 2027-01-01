package com.xnotes.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.sync.SyncPaths
import com.xnotes.platform.sync.SyncEngine
import com.xnotes.settings.PinnedFolder
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.sheet
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Efnotes: what the library shows in place of a folder: every favourite, or its folders alone. */
internal enum class LibraryShelf { FAVOURITES, FOLDERS }

/** What the left menu shows and does. */
internal class SidebarNav(
    val view: BackstageView,
    val homeSelected: Boolean,
    /** The place the explorer is showing, if it is one of the menu's own. */
    val shelf: LibraryShelf?,
    val onShelf: (LibraryShelf) -> Unit,
    /** Whether what was opened lately is showing; null leaves it out of the menu. */
    val recent: Boolean?,
    val onRecent: () -> Unit,
    val pins: List<PinnedFolder>,
    /** Index into [pins] of the folder the explorer is showing, or -1. */
    val activePin: Int,
    /** How many items wait in Trash, or -1 to leave Trash out of the menu. */
    val trashCount: Int,
    /** Whether Sync needs the user, its red dot; null leaves Sync out of the menu. */
    val sync: Boolean?,
    /** Whether the sync ring moves: not under an open note, where its steps would keep the window drawing. */
    val syncLive: () -> Boolean,
    val onHome: () -> Unit,
    val onSelectView: (BackstageView) -> Unit,
    val onOpenPin: (PinnedFolder) -> Unit,
    val onUnpin: (PinnedFolder) -> Unit,
    /** How many notebooks stand in the library itself; null while that is not known. */
    val books: Int? = null,
    /** A pinned folder's colour and how many it holds, once read. */
    val look: (PinnedFolder) -> PinLook? = { null },
)

/** How a pinned folder stands in the left menu. */
class PinLook(val color: Rgba?, val count: Int)

/** The left menu: a panel that floats over the library, its places first, then the pinned folders, and Settings at its foot. */
@Composable
internal fun LibrarySidebar(modifier: Modifier, nav: SidebarNav, onClose: () -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.extraLarge
    Column(modifier.fillMaxHeight().width(SIDEBAR_WIDTH).floats(shape).clip(shape).background(palette.sheet.toComposeColor()).solid().padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 12.dp)) {
        Row(Modifier.height(60.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            PanelText(stringResource(R.string.library_title), Modifier.weight(1f), size = 26f, weight = FontWeight.Bold)
            PillIcon(XnotesIcons.sidebar, stringResource(R.string.collapse_sidebar), onClick = onClose)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Command(XnotesIcons.home, stringResource(R.string.home), nav.homeSelected, nav.books?.toString(), filled = XnotesIcons.homeFilled, onClick = nav.onHome)
            if (nav.recent != null) Command(XnotesIcons.clock, stringResource(R.string.recent), nav.recent, onClick = nav.onRecent)
            Command(XnotesIcons.star, stringResource(R.string.favourites), nav.shelf == LibraryShelf.FAVOURITES, filled = XnotesIcons.starFilled) { nav.onShelf(LibraryShelf.FAVOURITES) }
            Command(XnotesIcons.folder, stringResource(R.string.folders), nav.shelf == LibraryShelf.FOLDERS, filled = XnotesIcons.folderFilled) { nav.onShelf(LibraryShelf.FOLDERS) }
            if (nav.trashCount >= 0) {
                Command(XnotesIcons.trash, stringResource(R.string.trash), nav.view == BackstageView.TRASH, nav.trashCount.takeIf { it > 0 }?.toString(), filled = XnotesIcons.trashFilled) { nav.onSelectView(BackstageView.TRASH) }
            }
            if (nav.sync != null) {
                val selected = nav.view == BackstageView.SYNC
                val label = stringResource(R.string.sync)
                Command(
                    XnotesIcons.cloud, label, selected,
                    mark = { tint -> SyncCloud(tint, label, nav.syncLive) },
                    trailing = { SyncCount(selected, nav.syncLive) },
                ) { nav.onSelectView(BackstageView.SYNC) }
            }
            if (nav.pins.isNotEmpty()) {
                PanelText(stringResource(R.string.pinned), Modifier.padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 8.dp), size = 15f, color = palette.textDim.toComposeColor(), weight = FontWeight.SemiBold)
                nav.pins.forEachIndexed { i, pin -> key(pin.uri) { PinnedCommand(pin, nav.look(pin), i == nav.activePin, { nav.onOpenPin(pin) }) { nav.onUnpin(pin) } } }
            }
        }
        Spacer(Modifier.height(6.dp))
        Command(XnotesIcons.settings, stringResource(R.string.preferences), nav.view == BackstageView.PREFERENCES) { nav.onSelectView(BackstageView.PREFERENCES) }
    }
}

/** The left menu's width, its room from the screen's edges included in [SIDEBAR_IN]. */
private val SIDEBAR_WIDTH = 300.dp
internal val SIDEBAR_IN = 10.dp

/** A row to move by, chosen or not: a pill of its own, its ground the accent's wash while [selected]. */
@Composable
private fun Modifier.navRow(selected: Boolean, height: Dp): Modifier =
    fillMaxWidth().height(height).clip(MaterialTheme.shapes.medium).background(chosenWash(selected))

/** A row of a list to move by: the left menu's, and the Settings' categories. Chosen, its icon is the [filled] one. */
@Composable
internal fun Command(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    count: String? = null,
    filled: ImageVector? = null,
    height: Dp = 46.dp,
    mark: (@Composable (tint: Color) -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) = Row(
    Modifier.navRow(selected, height).selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    val ink = chosenInk(selected)
    if (mark != null) mark(ink) else Icon(if (selected && filled != null) filled else icon, null, tint = ink, modifier = Modifier.size(23.dp))
    PanelText(label, Modifier.weight(1f), color = ink, weight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    trailing?.invoke()
    if (count != null) CountText(count, selected)
}

@Composable
private fun CountText(count: String, selected: Boolean) =
    PanelText(count, color = if (selected) chosenInk(true) else LocalPalette.current.textDim.toComposeColor())

/** A pinned folder in the left menu; a held finger offers to unpin it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedCommand(pin: PinnedFolder, look: PinLook?, selected: Boolean, onClick: () -> Unit, onUnpin: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.navRow(selected, 46.dp).semantics { this.selected = selected }.combinedClickable(onClick = onClick, onLongClick = { menuOpen = true }).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(XnotesIcons.folderFilled, null, tint = folderTint(look?.color), modifier = Modifier.size(23.dp))
            PanelText(pin.name, Modifier.weight(1f), color = chosenInk(selected), weight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            if (look != null && look.count > 0) CountText("${look.count}", selected)
        }
        TileMenu(menuOpen, { menuOpen = false }, 220.dp) { CardRow(stringResource(R.string.unpin_from_sidebar), XnotesIcons.pin) { menuOpen = false; onUnpin() } }
    }
}

/** What the Sync entry tells: how many questions wait, whether sync stopped, and how many notes are left to move. */
private data class SyncTally(val asked: Int, val stopped: Boolean, val left: Int)

private fun tallyOf(s: com.xnotes.platform.sync.SyncEngine.State) = SyncTally(
    s.questions.distinctBy { com.xnotes.core.sync.SyncPaths.key(it.path) }.size,
    s.trouble != null,
    if (s.transfers.isEmpty()) 0 else maxOf(s.queue.size, s.transfers.size),
)

/** The engine's tally, read by the Sync entry's own pieces so a transfer redraws them and nothing around; still under a note. */
@Composable
private fun rememberSyncTally(live: () -> Boolean): SyncTally {
    val on = live()
    val tally by remember(on) {
        if (!on) emptyFlow() else com.xnotes.platform.sync.SyncEngine.state.map(::tallyOf).distinctUntilChanged().heldWhileMoving { it.left > 0 }.flowOn(Dispatchers.Default)
    }.collectAsState(tallyOf(com.xnotes.platform.sync.SyncEngine.state.value))
    return tally
}

/** The Sync entry's cloud, which breathes while notes move. */
@Composable
private fun SyncCloud(tint: Color, label: String, live: () -> Boolean) {
    val turning = live() && rememberSyncTally(live).left > 0
    val pulse = if (turning) {
        rememberInfiniteTransition(label = "syncTurn").animateFloat(1f, 0.35f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse), label = "syncAngle")
    } else null
    Icon(XnotesIcons.cloud, label, tint = tint, modifier = Modifier.size(23.dp).graphicsLayer { alpha = pulse?.value ?: 1f })
}

/** The Sync entry's badge: the questions waiting in red, a red ! when sync stopped, else the notes left while they move. */
@Composable
private fun SyncCount(selected: Boolean, live: () -> Boolean) {
    val t = rememberSyncTally(live)
    val palette = LocalPalette.current
    val danger = palette.danger.toComposeColor()
    val onDanger = palette.materialColors.onError.toComposeColor()
    val shown = { n: Int -> if (n > 99) "99+" else "$n" }
    val (text, said) = when {
        t.asked > 0 -> shown(t.asked) to pluralStringResource(R.plurals.sync_last_asked, t.asked, t.asked)
        t.stopped -> "!" to stringResource(R.string.sync_state_stopped)
        t.left > 0 -> shown(t.left) to pluralStringResource(R.plurals.sync_moving_left, t.left, t.left)
        else -> return
    }
    val red = t.asked > 0 || t.stopped
    if (!red) return CountText(text, selected)
    Box(
        Modifier.height(22.dp).widthIn(min = 22.dp).clip(CircleShape).background(danger).padding(horizontal = 6.dp).semantics { contentDescription = said },
        contentAlignment = Alignment.Center,
    ) { PanelText(text, size = 13f, color = onDanger, weight = FontWeight.SemiBold) }
}
