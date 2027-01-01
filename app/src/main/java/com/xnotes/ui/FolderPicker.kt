package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The room its rows always have, so going from folder to folder keeps the window as it is. */
private val LIST_MIN = 340.dp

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
        if (editor.preferences.showFolderCounts) value = withContext(Dispatchers.IO) { folders.associate { it.documentUri to editor.folderItemCount(it) } }
    }
    PlateDialog(title, onDismiss, confirmLabel, { onPick(here) }, width = 489.dp, aheadEnabled = !blocked(here) && !stays(here)) {
        Column(Modifier.heightIn(min = LIST_MIN), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PanelText(
                    stringResource(R.string.where_label), Modifier.padding(start = ROW_IN), size = 15f,
                    color = LocalPalette.current.textDim.toComposeColor(), weight = FontWeight.SemiBold,
                )
                PanelCard(padding = NO_ROOM) {
                    // The way down, the last of it where things go, then the folders in that.
                    FolderRow(rootName, null, home = true, on = path.isEmpty()) { path.clear() }
                    path.forEachIndexed { i, step -> RowRule(); FolderRow(step.name, step.color, on = i == path.lastIndex) { while (path.size > i + 1) path.removeAt(path.lastIndex) } }
                    listed?.takeIf { it.first == here }?.second.orEmpty().forEach { f ->
                        val id = editor.browseDocId(f.documentUri)
                        RowRule()
                        FolderRow(f.name, f.color, count = counts[f.documentUri], enabled = !blocked(id)) { path.add(Step(id, f.name, f.color)) }
                    }
                }
            }
            PanelCard(padding = NO_ROOM) {
                PickerRow(onClick = { failed = null; naming = true }) {
                    val ink = LocalPalette.current.accentInk.toComposeColor()
                    Icon(XnotesIcons.newFolder, null, tint = ink, modifier = Modifier.size(23.dp))
                    PanelText(stringResource(R.string.new_folder_more), color = ink)
                }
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

/** A folder of the way or one below it: [on] is where things go; any other is a tap away. */
@Composable
private fun FolderRow(name: String, color: Rgba?, home: Boolean = false, on: Boolean = false, count: Int? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    PickerRow(Modifier.selectable(on, enabled = enabled, role = Role.RadioButton, onClick = onClick).alpha(if (enabled) 1f else 0.4f)) {
        if (home) Icon(XnotesIcons.home, null, tint = palette.text.toComposeColor(), modifier = Modifier.size(23.dp))
        else Icon(XnotesIcons.folderFilled, null, tint = folderTint(color), modifier = Modifier.size(23.dp))
        PanelText(name, Modifier.weight(1f))
        if (count != null && count > 0) PanelText("$count", color = palette.textDim.toComposeColor())
        if (on) ChosenTick(true, 20.dp) else RowArrow()
    }
}

@Composable
private fun PickerRow(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = ROW_MIN).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else modifier).padding(horizontal = ROW_IN),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), content = content,
)

@Composable
private fun RowRule() = Box(Modifier.padding(horizontal = ROW_IN).fillMaxWidth().height(1.dp).background(LocalPalette.current.rule.toComposeColor()))
