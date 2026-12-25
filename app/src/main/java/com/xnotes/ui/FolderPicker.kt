package com.xnotes.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Five folders are in view; more scroll. */
private val LIST_MAX = 270.dp

/** A folder on the way down from the library's own, which is no step but where they all start. */
private class Step(val id: String, val name: String, val color: Rgba?)

/**
 * Picks a folder in the tree under [root] to move things into, starting at [start] (a path of (document id,
 * name) below the top folder), or makes one there. [blocked] folders, the ones being moved, can't be opened
 * or picked, and where everything already is, [stays], there is nothing to move.
 */
@Composable
internal fun FolderPickerDialog(
    editor: Editor,
    root: String,
    rootName: String,
    title: String,
    confirmLabel: String,
    start: List<Pair<String, String>>,
    blocked: (docId: String) -> Boolean,
    stays: (docId: String) -> Boolean,
    onPick: (docId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val rootId = remember(root) { editor.browseRootDocId(root) }
    val path = remember { mutableStateListOf<Step>().apply { start.mapTo(this) { (id, name) -> Step(id, name, null) } } }
    val here = path.lastOrNull()?.id ?: rootId
    var made by remember { mutableIntStateOf(0) }
    var naming by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    // The folder before stays in view until the one opened is read, so it says whose it is: a tap then opens nothing in it.
    val listed by produceState(editor.cachedChildren(root, here)?.let { l -> here to l.filter { it.isDir } }, root, here, made) {
        value = here to withContext(Dispatchers.IO) { editor.browseChildren(root, here).filter { it.isDir } }
    }
    val counts by produceState(emptyMap<String, Int>(), listed) {
        val folders = listed?.second.orEmpty()
        if (editor.preferences.showFolderCounts) value = withContext(Dispatchers.IO) { folders.associate { it.documentUri to editor.folderItemCount(root, it) } }
    }
    val palette = LocalPalette.current
    val dim = palette.textDim.toComposeColor()
    val accent = palette.accent.toComposeColor()
    SheetDialog(
        title = title,
        onDismiss = onDismiss,
        width = 360.dp,
        foot = { ConfirmButtons(confirmLabel, onDismiss, enabled = !blocked(here) && !stays(here)) { onPick(here) } },
    ) {
        val way = rememberScrollState()
        LaunchedEffect(path.size) { way.animateScrollTo(way.maxValue) }
        Row(Modifier.fillMaxWidth().horizontalScroll(way), verticalAlignment = Alignment.CenterVertically) {
            PathChip(rootName, XnotesIcons.home, path.isEmpty()) { path.clear() }
            path.forEachIndexed { i, step ->
                Icon(XnotesIcons.chevronRight, null, tint = dim, modifier = Modifier.size(14.dp))
                PathChip(step.name, null, i == path.lastIndex) { while (path.size > i + 1) path.removeAt(path.lastIndex) }
            }
        }
        PanelCard(padding = NO_ROOM) {
            Column(Modifier.fillMaxWidth().animateContentSize(Motion.medium())) {
                val list = listed?.second
                if (list != null && list.isEmpty()) {
                    val color = path.lastOrNull()?.color
                    Column(
                        Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FolderPicture(color, 72.dp)
                        PanelText(stringResource(R.string.no_folders_here), size = 13.5f, color = dim)
                    }
                } else LazyColumn(Modifier.fillMaxWidth().heightIn(max = LIST_MAX)) {
                    items(list.orEmpty(), key = { it.documentUri }) { f ->
                        val id = editor.browseDocId(f.documentUri)
                        val off = blocked(id)
                        Row(
                            Modifier.fillMaxWidth().height(54.dp)
                                .clickable(enabled = !off, role = Role.Button) { if (listed?.first == here) path.add(Step(id, f.name, f.color)) }
                                .alpha(if (off) 0.4f else 1f)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FolderPicture(f.color)
                            PanelText(f.name, Modifier.weight(1f).padding(start = 14.dp, end = 8.dp), size = 14.5f)
                            counts[f.documentUri]?.let { PanelText("$it", Modifier.padding(end = 8.dp), size = 13f, color = dim) }
                            Icon(XnotesIcons.chevronRight, null, tint = dim, modifier = Modifier.size(15.dp))
                        }
                        CardDivider(58.dp)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().height(50.dp).clickable(role = Role.Button) { failed = null; naming = true }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) { Icon(XnotesIcons.newFolder, null, tint = accent, modifier = Modifier.size(21.dp)) }
                PanelText(stringResource(R.string.new_folder), Modifier.padding(start = 14.dp), size = 14.5f, color = accent, weight = FontWeight.Medium)
            }
        }
    }
    val wrong = stringResource(R.string.err_create_folder)
    if (naming) NewFolderDialog(
        error = failed,
        onConfirm = { name, color ->
            scope.launch {
                val folder = withContext(Dispatchers.IO) { editor.makeFolder(root, here, name, color) }
                if (folder == null) failed = wrong else {
                    naming = false
                    made++
                    // What is being moved goes into the folder just made for it.
                    path.add(Step(editor.browseDocId(folder), name, color))
                }
            }
        },
        onDismiss = { naming = false },
    )
}

/** A folder on the way: its [name] in a round chip, filled where the list stands. */
@Composable
private fun PathChip(name: String, icon: ImageVector?, on: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val ink = (if (on) palette.accent else palette.textDim).toComposeColor()
    Row(
        Modifier.height(30.dp).clip(CircleShape).background(if (on) softAccent() else Color.Transparent).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        PanelText(name, size = 13f, color = ink, weight = FontWeight.Medium)
    }
}
