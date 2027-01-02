package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.util.DocumentKind
import com.xnotes.settings.Preferences
import com.xnotes.settings.TileSize
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Trash, in the library's place: what was deleted, each under how long it has left. A tap brings up what can be
 * done with one: back to its folder, or gone for good; picked, several go together.
 */
@Composable
internal fun TrashPane(editor: Editor, onShowSidebar: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val root = editor.browseRoot
    val prefs = remember(editor.prefsVersion) { editor.preferences }
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<List<TrashItem>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val picks = remember { mutableStateListOf<String>() }
    fun donePicking() { picking = false; picks.clear() }
    val items by produceState<List<TrashItem>?>(null, root, refresh) {
        value = if (root == null) emptyList() else withContext(Dispatchers.IO) {
            editor.purgeExpiredTrash(root, prefs.trashDays)
            editor.listTrash(root)
        }
    }
    val rootName by produceState(root?.let { editor.cachedRootName(it) }, root) {
        value = root?.let { r -> withContext(Dispatchers.IO) { editor.browseRootName(r) } }
    }
    val now = remember(items) { System.currentTimeMillis() }
    val shown = items.orEmpty().filter { query.isBlank() || it.entry.name.contains(query.trim(), ignoreCase = true) }
    val picked = shown.filter { it.wrapperDocId in picks }
    fun restore(what: List<TrashItem>) {
        if (root == null) return
        busy = true
        donePicking()
        scope.launch {
            val failed = withContext(Dispatchers.IO) { what.filterNot { editor.restoreTrash(root, it) } }
            busy = false
            refresh++
            val back = what.size - failed.size
            editor.say(
                when {
                    failed.size == 1 -> context.getString(R.string.err_restore_item, label(failed.first()))
                    failed.isNotEmpty() -> context.resources.getQuantityString(R.plurals.err_restore_items, failed.size, failed.size)
                    back == 1 -> context.getString(R.string.restored_item, label(what.first()))
                    else -> context.resources.getQuantityString(R.plurals.restored_items, back, back)
                },
            )
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val list = items
        val columns = galleryColumns(maxWidth, TileSize.M)
        val title: @Composable () -> Unit = { if (searchOpen) Spacer(Modifier.height(12.dp)) else LibraryHeading(stringResource(R.string.trash)) }
        Column(Modifier.fillMaxSize()) {
            if (shown.isEmpty()) Column(Modifier.weight(1f)) {
                Spacer(Modifier.height(EXPLORER_HEADER))
                title()
                when {
                    root == null -> EmptyPane(stringResource(R.string.trash_no_root), XnotesIcons.trash)
                    list == null -> EmptyPane(stringResource(R.string.loading))
                    list.isEmpty() -> EmptyPane(stringResource(R.string.trash_empty), XnotesIcons.trash)
                    else -> EmptyPane(stringResource(R.string.search_none, query.trim()), XnotesIcons.search, stringResource(R.string.search_none_how))
                }
            } else LazyVerticalGrid(
                GridCells.Fixed(columns), Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(GALLERY_GAP), verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(start = LIBRARY_IN, end = LIBRARY_IN, top = EXPLORER_HEADER, bottom = 24.dp),
            ) {
                item(key = "title", span = { GridItemSpan(maxLineSpan) }, contentType = "title") { Box(Modifier.reaching(LIBRARY_IN)) { title() } }
                items(shown, key = { it.wrapperDocId }, contentType = { "item" }) { item ->
                    val on = item.wrapperDocId in picks
                    TrashTile(
                        editor, item, rootName ?: stringResource(R.string.the_top_folder), now, prefs.trashDays, picking, on,
                        onPick = { if (on) picks.remove(item.wrapperDocId) else picks.add(item.wrapperDocId) },
                        onRestore = { if (!busy) restore(listOf(item)) },
                        onDelete = { confirmDelete = listOf(item) },
                    )
                }
            }
            if (!list.isNullOrEmpty() && !picking) PanelText(
                when (prefs.trashDays) {
                    0 -> stringResource(R.string.trash_off_hint)
                    Preferences.TRASH_FOREVER -> stringResource(R.string.trash_forever_hint)
                    else -> pluralStringResource(R.plurals.trash_deleted_after, prefs.trashDays, prefs.trashDays)
                },
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 26.dp),
                size = 13f, color = LocalPalette.current.textDim.toComposeColor(), align = TextAlign.Center, maxLines = 3,
            )
        }
        val sidebar: @Composable () -> Unit = { RoundPlate(XnotesIcons.sidebar, stringResource(R.string.show_sidebar), onClick = onShowSidebar) }
        when {
            picking -> {
                BackHandler { donePicking() }
                val all = picks.size >= shown.size && shown.isNotEmpty()
                SelectionHeader(picks.size, all, { donePicking() }, { picks.clear(); if (!all) shown.mapTo(picks) { it.wrapperDocId } })
            }
            searchOpen -> Row(Modifier.fillMaxWidth().height(EXPLORER_HEADER), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                sidebar()
                LibrarySearch(query, { query = it }, { searchOpen = false; query = "" }, Modifier.weight(1f))
            }
            else -> LibraryBar(start = sidebar, end = {
                val any = !busy && !items.isNullOrEmpty()
                RoundPlate(XnotesIcons.search, stringResource(R.string.search_notes), enabled = any) { searchOpen = true }
                FloatPill { PillWord(stringResource(R.string.pick_items), any) { picking = true } }
                FloatPill { PillWord(stringResource(R.string.empty_short), any, danger = true) { confirmEmpty = true } }
            })
        }
        if (picking) SelectionDock(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp),
            delete = { DockAction(XnotesIcons.trash, stringResource(R.string.delete), brief = false, picked.isNotEmpty(), danger = true) { confirmDelete = picked } },
        ) { DockAction(XnotesIcons.restore, stringResource(R.string.restore), brief = false, picked.isNotEmpty() && !busy) { restore(picked) } }
    }

    if (confirmEmpty && root != null) {
        SheetDialog(
            title = stringResource(R.string.empty_trash_confirm),
            onDismiss = { confirmEmpty = false },
            text = items.orEmpty().size.let { pluralStringResource(R.plurals.empty_trash_body, it, it) },
            foot = {
                ConfirmButtons(stringResource(R.string.empty_short), { confirmEmpty = false }, ButtonKind.DESTROY) {
                    confirmEmpty = false
                    busy = true
                    scope.launch {
                        withContext(Dispatchers.IO) { editor.emptyTrash(root) }
                        busy = false
                        refresh++
                    }
                }
            },
        )
    }
    confirmDelete?.let { gone ->
        if (root == null) return@let
        SheetDialog(
            title = stringResource(R.string.delete_permanently_confirm),
            onDismiss = { confirmDelete = null },
            text = if (gone.size == 1) stringResource(R.string.delete_permanently_body, label(gone.first())) else pluralStringResource(R.plurals.delete_items_permanently, gone.size, gone.size),
            foot = {
                ConfirmButtons(stringResource(R.string.delete), { confirmDelete = null }, ButtonKind.DESTROY) {
                    confirmDelete = null
                    donePicking()
                    scope.launch {
                        withContext(Dispatchers.IO) { gone.forEach { editor.deleteTrash(root, it) } }
                        refresh++
                    }
                }
            },
        )
    }
}

private fun label(item: TrashItem): String = if (item.entry.isDir) item.entry.name else DocumentKind.stripSuffix(item.entry.name)

/** Something in Trash as it stood on its shelf, its name and how long it has left under it. */
@Composable
private fun TrashTile(
    editor: Editor, item: TrashItem, rootName: String, now: Long, days: Int, picking: Boolean, picked: Boolean,
    onPick: () -> Unit, onRestore: () -> Unit, onDelete: () -> Unit,
) {
    val palette = LocalPalette.current
    val dim = palette.textDim.toComposeColor()
    val e = item.entry
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.marked(picked).clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { if (picking) onPick() else menu = true },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(BOOK_RATIO)) {
            if (e.isDir) FolderPocket(editor, e, picked, Modifier.fillMaxSize()) else {
                val meta = editor.cachedMeta(e)
                val kind = if (entryKind(e) == EntryKind.CANVAS) CoverKind.CANVAS else if (meta?.bare == true) CoverKind.BARE else CoverKind.BOOK
                BookCover(rememberThumb(editor, e, whole = true), kind, palette.accent.toComposeColor(), picked, meta?.pages ?: editor.knownPages(e), Modifier.fillMaxSize(), meta?.make ?: editor.knownMake(e)) {
                    if (!picking && editor.lock.isLocked(e.documentUri)) LockBadge(Modifier.align(Alignment.BottomEnd).padding(8.dp))
                }
            }
            if (picking) CheckRing(picked, Modifier.align(Alignment.BottomEnd).padding(9.dp))
            TileMenu(menu, { menu = false }, 250.dp) {
                // Where it goes back to, and when it was deleted.
                val words = rememberExplorerWords()
                val clock24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
                PanelText(
                    stringResource(R.string.trash_row_sub, kindLabel(entryKind(e)), item.path.lastOrNull() ?: rootName, formatWhen(words, item.deleted, now, "day", true, clock24, ZoneId.systemDefault())),
                    Modifier.padding(horizontal = MENU_IN, vertical = 6.dp), size = 13f, color = dim, maxLines = 3,
                )
                CardRow(stringResource(R.string.restore), XnotesIcons.restore) { menu = false; onRestore() }
                CardRow(stringResource(R.string.delete_permanently), XnotesIcons.trash, danger = true) { menu = false; onDelete() }
            }
        }
        PanelText(label(item), Modifier.padding(top = 13.dp), size = 15f, weight = FontWeight.Medium, align = TextAlign.Center)
        val left = if (days > 0) (days - ((now - item.deleted) / 86_400_000L).toInt()).coerceAtLeast(0) else null
        if (left != null) PanelText(if (left == 0) stringResource(R.string.last_day) else pluralStringResource(R.plurals.days_left, left, left), Modifier.padding(top = 1.dp), size = 13f, color = dim)
    }
}
