package com.xnotes.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.sync.Answer
import com.xnotes.core.sync.Direction
import com.xnotes.core.sync.LogBlock
import com.xnotes.core.sync.LogEntry
import com.xnotes.core.sync.LogKind
import com.xnotes.core.sync.Mark
import com.xnotes.core.sync.Question
import com.xnotes.core.sync.Queued
import com.xnotes.core.sync.SyncIgnore
import com.xnotes.core.sync.SyncPaths
import com.xnotes.core.sync.SyncRecord
import com.xnotes.core.sync.WaitReason
import com.xnotes.core.sync.Waiting
import com.xnotes.core.util.DocumentKind
import com.xnotes.platform.sync.DriveCloud
import com.xnotes.platform.sync.SyncEngine
import com.xnotes.settings.Preferences
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Palette
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.min
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Opens Google's sign-in page in a Custom Tab where the browser offers one, else in the browser itself. */
internal fun openSignIn(context: Context, url: String): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        // The Custom Tabs protocol is these extras; no library is needed to ask for one.
        .putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
        .putExtra("android.support.customtabs.extra.SHARE_STATE", 2)
    return runCatching { context.startActivity(intent) }.isSuccess
}

/** A path's last part without its document extension, as the explorer names notes. */
private fun shownName(path: String): String = DocumentKind.stripSuffix(SyncPaths.name(path))

/** The folder holding [path], or the top folder's name for one there. */
@Composable
private fun shownFolder(path: String): String =
    SyncPaths.parent(path).ifEmpty { stringResource(R.string.sync_folder_top) }

/** Google's sign-in, opened in the browser. */
private fun connect(context: Context) = SyncEngine.connect { url -> if (!openSignIn(context, url)) SyncEngine.cancelSignIn() }

private fun busy(s: SyncEngine.State): Boolean = s.status == SyncEngine.Status.CHECKING || s.status == SyncEngine.Status.SIGNING_IN

/** What sync is doing; while the screen the page is on is covered it holds still, so nothing under it is drawn again. */
@Composable
private fun syncState(): SyncEngine.State {
    val live = LocalPageLive.current
    val s by remember(live) { if (live) SyncEngine.state else emptyFlow<SyncEngine.State>() }.collectAsState(SyncEngine.state.value)
    return s
}

/** When notebooks come down, how often Drive is asked and over what. Signed out, the way in, for the search to find. */
@Composable
internal fun driveGroups(s: PrefsState): List<PrefGroup> {
    val p = s.prefs
    val sync = SyncEngine.state.collectAsState()
    val connected by remember(sync) { derivedStateOf { sync.value.connected } }
    if (!connected) return listOf(PrefGroup(listOf(navItem(stringResource(R.string.sync_connect_drive)) { s.open(PrefCategory.SYNC, null) })))
    val downloads = listOf("open" to stringResource(R.string.sync_download_open), "auto" to stringResource(R.string.sync_download_auto))
    val intervals = Preferences.SYNC_INTERVALS.map { it to intervalLabel(it) }
    return listOf(
        PrefGroup(
            listOf(
                valueItem(stringResource(R.string.pref_drive_folder), DriveCloud.APP_FOLDER),
                choiceItem(stringResource(R.string.sync_download_label), downloads, p.syncDownloads) {
                    s.updateHome(p.copy(syncDownloads = it))
                    if (it == "auto") SyncEngine.check()
                },
                choiceItem(stringResource(R.string.sync_interval), intervals, p.syncInterval) { s.updateHome(p.copy(syncInterval = it)) },
                switchItem(stringResource(R.string.sync_wifi_only), p.syncWifiOnly) { s.updateHome(p.copy(syncWifiOnly = it)) },
            ),
        ),
    )
}

/** Google Drive: how the notebooks stand with it, where each is, when they move, and what Drive has room for. */
@Composable
internal fun DrivePage(p: PrefsState, onBack: (() -> Unit)?) {
    val editor = p.editor
    val s = syncState()
    val drive = stringResource(R.string.sync_drive)
    if (!s.connected) {
        PrefPage(drive, onBack) { NotConnected(s) }
        return
    }
    val rows = remember(s.queue, s.waiting, s.behind, s.transfers.keys) { queueRows(s) }
    val open = { to: PrefSub -> p.open(PrefCategory.SYNC, to) }
    var disconnecting by remember { mutableStateOf(false) }
    PrefPage(drive, onBack, trailing = { DriveMenu(editor, s.allIgnored) }) {
        DriveState(s)
        s.trouble?.let { Trouble(it) }
        if (s.syncthing) Warning(stringResource(R.string.sync_syncthing))
        if (s.upLeft > 0L) UploadLeft(s)
        val asked = s.questions.distinctBy { SyncPaths.key(it.path) }.size
        val changes = rows.count(s)
        PrefCard(
            listOfNotNull(
                if (asked > 0) countItem(stringResource(R.string.sync_state_needs_you), asked, alert = true) { open(PrefSub.DRIVE_QUESTIONS) } else null,
                // Checked by hand, one way or the other may be wanted alone.
                if (changes > 0 || p.prefs.syncInterval <= 0) countItem(stringResource(R.string.sync_changes), changes) { open(PrefSub.DRIVE_CHANGES) } else null,
                countItem(stringResource(R.string.sync_count_synced), s.synced.size) { open(PrefSub.DRIVE_SYNCED) },
                countItem(stringResource(R.string.sync_count_drive), s.driveOnly.size) { open(PrefSub.DRIVE_ONLY) },
                countItem(stringResource(R.string.sync_count_ignored), s.ignored.size) { open(PrefSub.DRIVE_IGNORED) },
                navItem(stringResource(R.string.sync_recent)) { open(PrefSub.DRIVE_LOG) },
            ),
        )
        Spacer(Modifier.height(DRIVE_GAP))
        PrefGroups(driveGroups(p))
        Spacer(Modifier.height(DRIVE_GAP))
        DriveSpace(s)
        PrefCard(listOf(actionItem(stringResource(R.string.sync_disconnect), danger = true) { disconnecting = true }))
    }
    if (disconnecting) SheetDialog(
        title = stringResource(R.string.sync_disconnect_title),
        onDismiss = { disconnecting = false },
        text = stringResource(R.string.sync_disconnect_body),
        foot = {
            ConfirmButtons(stringResource(R.string.sync_disconnect), { disconnecting = false }, ButtonKind.DESTROY) {
                disconnecting = false
                SyncEngine.disconnect()
            }
        },
    )
}

/** A page behind one of Google Drive's rows. */
@Composable
internal fun DriveSubPage(p: PrefsState, sub: PrefSub, onBack: () -> Unit) {
    val s = syncState()
    LaunchedEffect(s.connected) { if (!s.connected) onBack() }
    when (sub) {
        PrefSub.DRIVE_CHANGES -> ChangesPage(s, p.prefs, onBack)
        PrefSub.DRIVE_QUESTIONS -> QuestionsPage(p, s, onBack)
        PrefSub.DRIVE_LOG -> LogPage(s, onBack)
        else -> ListPage(p.editor, s, sub, onBack)
    }
}

/** The air between two cards without a caption. */
private val DRIVE_GAP = 16.dp

/** A row for how many notebooks there are of something, over the page that lists them; red while it waits for the user. */
private fun countItem(title: String, count: Int, alert: Boolean = false, onClick: () -> Unit) = PrefItem(title) {
    PrefRow(onClick = onClick, role = Role.Button) {
        PrefLabel(title, Modifier.weight(1f))
        if (alert) {
            val palette = LocalPalette.current
            Box(Modifier.height(24.dp).widthIn(min = 24.dp).background(palette.danger.toComposeColor(), CircleShape).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
                PanelText("$count", size = 15f, color = palette.materialColors.onError.toComposeColor(), weight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(6.dp))
        } else PrefValue("$count", Modifier.padding(end = 6.dp))
        RowArrow()
    }
}

/** The page's ⋮: a look at Drive, reading all of it again, every notebook's Don't sync, and what sync does. */
@Composable
private fun DriveMenu(editor: Editor, allIgnored: Boolean) {
    var open by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    val ignoreAll = { on: Boolean ->
        SyncEngine.ignore("", folder = true, on = on) { ok -> if (!ok) editor.say(editor.string(R.string.sync_action_failed)) }
    }
    Box {
        HeaderButton(XnotesIcons.moreH, stringResource(R.string.more)) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MenuItem(stringResource(R.string.sync_fetch), XnotesIcons.fetch) { open = false; SyncEngine.run(Direction.FETCH) }
            MenuItem(stringResource(R.string.sync_read_all), XnotesIcons.cloud) { open = false; SyncEngine.check(full = true) }
            MenuItem(stringResource(R.string.sync_about), XnotesIcons.info) { open = false; about = true }
            MenuDivider()
            if (allIgnored) MenuItem(stringResource(R.string.sync_sync_all), XnotesIcons.sync) { open = false; ignoreAll(false) }
            else MenuItem(stringResource(R.string.sync_dont_sync_all), XnotesIcons.thisDevice, danger = true) { open = false; asking = true }
        }
    }
    if (about) AboutSync { about = false }
    if (asking) SheetDialog(
        title = stringResource(R.string.sync_dont_sync_all_title),
        onDismiss = { asking = false },
        text = stringResource(R.string.sync_dont_sync_all_body),
        foot = {
            ConfirmButtons(stringResource(R.string.sync_dont_sync), { asking = false }, ButtonKind.DESTROY) {
                asking = false
                ignoreAll(true)
            }
        },
    )
}

/** What sync does, for whoever wants to read it. */
@Composable
private fun AboutSync(onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    SheetDialog(stringResource(R.string.sync_about), onDismiss, width = 420.dp, text = stringResource(R.string.sync_intro)) {
        Column(Modifier.padding(horizontal = 10.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (point in listOf(R.string.sync_point_upload, R.string.sync_point_cloud, R.string.sync_point_conflict, R.string.sync_point_scope)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.padding(top = 7.dp).size(6.dp).background(palette.accent.toComposeColor(), CircleShape))
                    PanelText(stringResource(point), size = 15f, maxLines = Int.MAX_VALUE)
                }
            }
        }
    }
}

/** Before Drive is connected: its cloud, one line, and the button. */
@Composable
private fun NotConnected(s: SyncEngine.State) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    var about by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(XnotesIcons.cloud, null, tint = palette.accent.toComposeColor(), modifier = Modifier.size(CLOUD))
        PanelText(stringResource(R.string.sync_lead), Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 22.dp), align = TextAlign.Center, maxLines = 3)
        if (s.status == SyncEngine.Status.SIGNING_IN) Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.accent.toComposeColor())
            PanelText(stringResource(R.string.sync_signing_in), Modifier.padding(start = 12.dp), color = palette.textDim.toComposeColor())
            AccentWord(stringResource(R.string.cancel)) { SyncEngine.cancelSignIn() }
        } else BarButton(stringResource(R.string.sync_connect_drive), enabled = SyncEngine.configured) { connect(context) }
        val trouble = s.trouble?.takeIf { it == SyncEngine.Trouble.NOT_GRANTED || it == SyncEngine.Trouble.FAILED }
        PanelText(
            when {
                !SyncEngine.configured -> stringResource(R.string.sync_no_client)
                trouble != null -> troubleText(trouble)
                else -> stringResource(R.string.sync_connect_hint)
            },
            Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 20.dp), size = NOTE_TEXT.value,
            color = (if (trouble != null) palette.danger else palette.textDim).toComposeColor(), align = TextAlign.Center, maxLines = 4,
        )
        AccentWord(stringResource(R.string.sync_about)) { about = true }
    }
    if (about) AboutSync { about = false }
}

/** The state in a few words, its mark (none while a pass runs, for the spinner) and whether it is trouble. */
internal class StateView(val icon: ImageVector?, val tint: Color, val text: String, val danger: Boolean = false)

@Composable
internal fun stateView(s: SyncEngine.State): StateView {
    val palette = LocalPalette.current
    val danger = palette.danger.toComposeColor()
    val dim = palette.textDim.toComposeColor()
    val accent = palette.accent.toComposeColor()
    // What the next pass moves: a paused note waits on the user, not on sync.
    val send = s.waiting.size
    val fetch = s.behind.size
    return when {
        s.status == SyncEngine.Status.SIGNING_IN -> StateView(null, accent, stringResource(R.string.sync_state_signing_in))
        s.status == SyncEngine.Status.CHECKING && s.queueTotal > 0 ->
            StateView(null, accent, stringResource(R.string.sync_state_moving, (s.queueTotal - s.queue.size + 1).coerceIn(1, s.queueTotal), s.queueTotal))
        s.status == SyncEngine.Status.CHECKING -> StateView(null, accent, stringResource(R.string.sync_state_checking))
        s.trouble != null -> StateView(XnotesIcons.alert, danger, stringResource(R.string.sync_state_stopped), danger = true)
        s.questions.isNotEmpty() -> StateView(XnotesIcons.conflict, danger, stringResource(R.string.sync_state_needs_you), danger = true)
        s.status == SyncEngine.Status.NO_WIFI -> StateView(XnotesIcons.wifi, dim, stringResource(R.string.sync_state_no_wifi))
        s.status == SyncEngine.Status.OFFLINE -> StateView(XnotesIcons.wifi, dim, stringResource(R.string.sync_state_offline))
        fetch == 0 && send > 0 -> StateView(XnotesIcons.push, accent, pluralStringResource(R.plurals.sync_state_to_send, send, send))
        send == 0 && fetch > 0 -> StateView(XnotesIcons.pull, accent, pluralStringResource(R.plurals.sync_state_to_fetch, fetch, fetch))
        send > 0 -> StateView(
            XnotesIcons.sync, accent,
            stringResource(R.string.sync_state_send_fetch, pluralStringResource(R.plurals.sync_state_to_send, send, send), pluralStringResource(R.plurals.sync_state_to_fetch, fetch, fetch)),
        )
        else -> StateView(XnotesIcons.synced, accent, stringResource(R.string.sync_state_up_to_date))
    }
}

/** The cloud at the page's head. */
private val CLOUD = 66.dp

/** The state at the page's head: Drive's cloud with the state's mark on it, when sync last ran, and Sync now. */
@Composable
private fun DriveState(s: SyncEngine.State) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val state = stateView(s)
    val at = s.lastPass?.at ?: s.lastChecked
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Icon(XnotesIcons.cloud, null, tint = palette.accent.toComposeColor(), modifier = Modifier.size(CLOUD))
            StateBadge(state, Modifier.align(Alignment.BottomEnd).offset(x = 7.dp, y = 3.dp))
        }
        PanelText(
            state.text, Modifier.padding(horizontal = 24.dp).padding(top = 6.dp), size = 22f, weight = FontWeight.Bold, align = TextAlign.Center, maxLines = 2,
            color = if (state.danger) state.tint else palette.text.toComposeColor(),
        )
        PanelText(
            if (at > 0L) stringResource(R.string.sync_last_sync, clockOf(context, at)) else stringResource(R.string.sync_last_never),
            size = CAPTION_TEXT.value, color = palette.textDim.toComposeColor(),
        )
        BarButton(stringResource(R.string.sync_now_button), Modifier.padding(top = 14.dp), enabled = !busy(s)) { SyncEngine.run(Direction.SYNC) }
    }
}

/** The state's mark on the cloud's corner: green while all is well, turning while a pass runs; ringed in the page. */
@Composable
private fun StateBadge(state: StateView, modifier: Modifier) {
    val ground = LocalPalette.current.ground.toComposeColor()
    val good = state.icon == XnotesIcons.synced
    Box(modifier.size(32.dp).background(ground, CircleShape), contentAlignment = Alignment.Center) {
        if (state.icon != null) Box(Modifier.size(26.dp).background(if (good) goodGreen() else state.tint, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (good) XnotesIcons.check else if (state.icon == XnotesIcons.alert) XnotesIcons.exclaim else state.icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
        } else if (LocalPageLive.current) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = state.tint)
    }
}

/** A [name] at the start of a line in a card and its [value] at the end, over a bar. */
@Composable
private fun Measured(name: String, value: String, bar: @Composable () -> Unit) {
    PanelCard(padding = PaddingValues(start = ROW_IN, end = ROW_IN, top = 13.dp, bottom = 15.dp)) {
        Row(Modifier.padding(bottom = 10.dp)) {
            PanelText(name, Modifier.weight(1f))
            PrefValue(value)
        }
        bar()
    }
}

/** How much is left to upload, and one bar for all of it: what moves now, what this pass sends next and what waits. */
@Composable
private fun UploadLeft(s: SyncEngine.State) {
    val done = s.upDone
    val fraction = (done.toFloat() / (done + s.upLeft)).coerceIn(0f, 1f)
    val left = Formatter.formatShortFileSize(LocalContext.current, s.upLeft)
    Measured(stringResource(R.string.sync_up_left), left + " · " + percentText((fraction * 100).toInt())) { Bar { listOf(fraction to it.accent) } }
    Spacer(Modifier.height(DRIVE_GAP))
}

/** Drive's space: how much of its limit the account uses, the notebooks' part of it in the accent. */
@Composable
private fun DriveSpace(s: SyncEngine.State) {
    if (s.driveUsed < 0L || s.driveLimit <= 0L) return
    val context = LocalContext.current
    fun size(n: Long) = Formatter.formatShortFileSize(context, n)
    val notes = s.notesSize.coerceIn(0L, s.driveUsed).toFloat() / s.driveLimit
    val rest = s.driveUsed.toFloat() / s.driveLimit - notes
    Measured(stringResource(R.string.sync_space), "${size(s.driveUsed)} / ${size(s.driveLimit)}") {
        Bar { listOf((if (notes > 0f) notes.coerceAtLeast(0.012f) else 0f) to it.accent, rest to Rgba(0xa9, 0xa9, 0xb2)) }
    }
    Spacer(Modifier.height(DRIVE_GAP))
}

/** A bar filled from its start by [parts], each as much of it as it says. */
@Composable
private fun Bar(parts: (Palette) -> List<Pair<Float, Rgba>>) {
    val palette = LocalPalette.current
    Canvas(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)) {
        drawRect(palette.fill.toComposeColor())
        var x = 0f
        for ((share, colour) in parts(palette)) {
            if (share <= 0f) continue
            val to = (x + share * size.width).coerceAtMost(size.width)
            drawRect(colour.toComposeColor(), Offset(x, 0f), Size(to - x, size.height))
            x = to + 2.dp.toPx()
        }
    }
}

/** A time of day for today, a date before. */
private fun clockOf(context: Context, at: Long): String =
    DateUtils.formatDateTime(
        context, at,
        if (DateUtils.isToday(at)) DateUtils.FORMAT_SHOW_TIME else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR,
    )

@Composable
internal fun intervalLabel(minutes: Int): String =
    if (minutes <= 0) stringResource(R.string.sync_interval_manual) else pluralStringResource(R.plurals.sync_interval_minutes, minutes, minutes)

// --- the pages behind its rows ---

/** Below what moves now, each way: what this pass moves next, then what waits and why; each note once. */
private class QueueRows(val pushNext: List<Queued>, val pushWaits: List<Waiting>, val pullNext: List<Queued>, val pullWaits: List<Waiting>)

private fun queueRows(s: SyncEngine.State): QueueRows {
    val seen = HashSet(s.transfers.keys)
    val next = s.queue.filter { seen.add(SyncPaths.key(it.path)) }
    val pushWaits = s.waiting.filter { seen.add(SyncPaths.key(it.path)) }
    val pullWaits = s.behind.filter { seen.add(SyncPaths.key(it.path)) }
    return QueueRows(next.filter { it.up }, pushWaits, next.filter { !it.up }, pullWaits)
}

/** How many notes wait to move or are moving, each once. */
private fun QueueRows.count(s: SyncEngine.State): Int = s.transfers.size + pushNext.size + pushWaits.size + pullNext.size + pullWaits.size

/** A page of cards that may hold more rows than are set up at once. */
@Composable
private fun LongPage(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        PrefPageTitle(title, onBack, trailing = trailing)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = PAGE_IN, end = PAGE_IN, bottom = 24.dp), content = content)
    }
}

/** How far a listed notebook's words stand from its card's edge, its mark before them. */
private val NOTE_LINE = 52.dp

/** One row of a card that is listed a row at a time, the first and last of them with its corners. */
@Composable
private fun CardPart(first: Boolean, last: Boolean, line: Dp = NOTE_LINE, content: @Composable () -> Unit) {
    val whole = MaterialTheme.shapes.medium
    val none = CornerSize(0.dp)
    val shape = whole.copy(
        topStart = if (first) whole.topStart else none, topEnd = if (first) whole.topEnd else none,
        bottomStart = if (last) whole.bottomStart else none, bottomEnd = if (last) whole.bottomEnd else none,
    )
    Column(Modifier.fillMaxWidth().clip(shape).background(cardFill())) {
        if (!first) CardDivider(line)
        content()
    }
}

/** A card of one line that says there is nothing. */
private fun LazyListScope.nothing(key: String, text: @Composable () -> String) = item(key) {
    CardPart(first = true, last = true) { PrefRow { PanelText(text(), color = LocalPalette.current.textDim.toComposeColor(), maxLines = 2) } }
}

/** A notebook by its name, after its [icon] and over what is [said] of it, with what can be done to it at the [end] or [below]. */
@Composable
private fun NoteRow(path: String, icon: ImageVector, tint: Color, said: String, end: (@Composable RowScope.() -> Unit)? = null, below: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 16.dp, end = if (end != null) 8.dp else ROW_IN, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f).padding(start = NOTE_LINE - 36.dp, end = 4.dp)) {
            PanelText(shownName(path))
            PanelText(said, size = NOTE_TEXT.value, color = LocalPalette.current.textDim.toComposeColor(), maxLines = 3)
            below?.invoke()
        }
        if (end != null) end()
    }
}

/** [path]'s folder and then the [parts] there are. */
@Composable
private fun said(path: String, vararg parts: String?): String = (listOf(shownFolder(path)) + parts.filterNot { it.isNullOrEmpty() }).joinToString(" · ")

@Composable
private fun sizeText(bytes: Long): String? = bytes.takeIf { it > 0L }?.let { Formatter.formatShortFileSize(LocalContext.current, it) }

/** What the next Sync moves each way, and the passes that go one way only. */
@Composable
private fun ChangesPage(s: SyncEngine.State, prefs: Preferences, onBack: () -> Unit) {
    val rows = remember(s.queue, s.waiting, s.behind, s.transfers.keys) { queueRows(s) }
    val running = s.transfers.values.sortedBy { it.path.lowercase() }
    LongPage(stringResource(R.string.sync_changes), onBack) {
        for (up in listOf(true, false)) {
            val moving = running.filter { it.up == up }
            val next = if (up) rows.pushNext else rows.pullNext
            val waits = if (up) rows.pushWaits else rows.pullWaits
            val count = moving.size + next.size + waits.size
            val bytes = moving.sumOf { it.total.coerceAtLeast(0L) } + next.sumOf { it.size.coerceAtLeast(0L) } + waits.sumOf { it.size.coerceAtLeast(0L) }
            val tag = if (up) "u" else "d"
            item("$tag-head") {
                val words = listOfNotNull(stringResource(if (up) R.string.sync_to_push else R.string.sync_to_pull), count.takeIf { it > 0 }?.toString(), sizeText(bytes))
                PrefCaption(words.joinToString(" · "), top = if (up) 4.dp else 22.dp)
            }
            itemsIndexed(moving, key = { _, t -> "$tag-t:${SyncPaths.key(t.path)}" }) { i, t -> CardPart(i == 0, last = false) { TransferRow(t) } }
            itemsIndexed(next, key = { _, q -> "$tag-p:${SyncPaths.key(q.path)}" }) { i, q ->
                CardPart(moving.isEmpty() && i == 0, last = false) {
                    NoteRow(q.path, if (up) XnotesIcons.push else XnotesIcons.pull, LocalPalette.current.accent.toComposeColor(), said(q.path, sizeText(q.size), stringResource(R.string.sync_wait_queued)))
                }
            }
            itemsIndexed(waits, key = { _, w -> "$tag-w:${SyncPaths.key(w.path)}" }) { i, w -> CardPart(moving.isEmpty() && next.isEmpty() && i == 0, last = false) { WaitingRow(w, up, s.status, prefs) } }
            item("$tag-foot") {
                CardPart(first = count == 0, last = true, line = ROW_IN) {
                    if (count == 0) {
                        PrefRow { PanelText(stringResource(if (up) R.string.sync_push_empty else R.string.sync_pull_empty), color = LocalPalette.current.textDim.toComposeColor(), maxLines = 2) }
                        CardDivider(ROW_IN)
                    }
                    actionItem(stringResource(if (up) R.string.sync_push_only else R.string.sync_pull_only), enabled = !busy(s)) { SyncEngine.run(if (up) Direction.PUSH else Direction.PULL) }.row()
                }
            }
        }
        if (prefs.syncInterval <= 0) item("manual") { PrefFoot(stringResource(R.string.sync_manual_hint)) }
    }
}

/** A transfer moving now: how much of it, how fast. */
@Composable
private fun TransferRow(t: SyncEngine.Transfer) {
    val palette = LocalPalette.current
    val elapsed = SystemClock.elapsedRealtime() - t.since
    val speed = if (elapsed > 600L && t.done > 0L) stringResource(R.string.sync_speed, Formatter.formatShortFileSize(LocalContext.current, t.done * 1000L / elapsed)) else null
    NoteRow(t.path, if (t.up) XnotesIcons.push else XnotesIcons.pull, palette.accent.toComposeColor(), said(t.path, sizeText(t.total), percentText((t.fraction * 100).toInt()), speed)) {
        LinearProgressIndicator(progress = { t.fraction }, modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(CircleShape), color = palette.accent.toComposeColor(), trackColor = palette.fill.toComposeColor())
    }
}

/** A note that has not moved yet, either way, with why; a delete says so, with the trash for its mark. */
@Composable
private fun WaitingRow(w: Waiting, up: Boolean, status: SyncEngine.Status, prefs: Preferences) {
    val why = when {
        status == SyncEngine.Status.NO_WIFI -> stringResource(R.string.sync_wait_wifi)
        status == SyncEngine.Status.OFFLINE -> stringResource(R.string.sync_wait_offline)
        else -> stringResource(
            when (w.reason) {
                WaitReason.QUEUED -> R.string.sync_wait_queued
                WaitReason.OPEN -> R.string.sync_wait_open
                WaitReason.SAVING -> R.string.sync_wait_saving
                WaitReason.EXPORTING -> R.string.sync_wait_exporting
                WaitReason.NEXT_CHECK -> if (prefs.syncInterval <= 0) R.string.sync_wait_sync_now else R.string.sync_wait_next
            },
        )
    }
    val what = if (w.delete) stringResource(if (up) R.string.sync_wait_delete_there else R.string.sync_wait_trash_here) else null
    val icon = if (w.delete) XnotesIcons.trash else if (up) XnotesIcons.push else XnotesIcons.pull
    NoteRow(w.path, icon, navInk(), said(w.path, sizeText(w.size), what, why))
}

/** The notebooks changed in two places or deleted in one, each with its answers. */
@Composable
private fun QuestionsPage(p: PrefsState, s: SyncEngine.State, onBack: () -> Unit) {
    val asked = s.questions.distinctBy { SyncPaths.key(it.path) }
    LaunchedEffect(asked.isEmpty()) { if (asked.isEmpty()) onBack() }
    LongPage(stringResource(R.string.sync_state_needs_you), onBack) {
        itemsIndexed(asked, key = { _, r -> SyncPaths.key(r.path) }) { i, r ->
            CardPart(i == 0, i == asked.lastIndex) {
                NoteRow(r.path, XnotesIcons.conflict, LocalPalette.current.danger.toComposeColor(), said(r.path, questionTitle(r))) { Answers(p, r) }
            }
        }
    }
}

/** What can be answered for [r], in a line that starts under its name. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Answers(p: PrefsState, r: SyncRecord) {
    val editor = p.editor
    val danger = LocalPalette.current.danger.toComposeColor()
    @Composable
    fun word(name: Int, color: Color? = null, onClick: () -> Unit) = AccentWord(stringResource(name), size = 16f, color = color, onClick = onClick)
    FlowRow(Modifier.offset(x = (-12).dp)) {
        when (r.question) {
            Question.CONFLICT -> {
                word(R.string.sync_mine) { answer(editor, r.path, Answer.MINE) }
                word(R.string.sync_theirs) { answer(editor, r.path, Answer.THEIRS) }
                word(R.string.sync_both) { answer(editor, r.path, Answer.BOTH) }
                // It opens both as notes of their own, behind the window the page is in.
                word(R.string.sync_compare) { p.onLeave(); editor.compareSync(r.path) }
            }
            Question.DELETED_THERE, Question.EDITED_THERE -> {
                word(if (r.question == Question.DELETED_THERE) R.string.sync_keep else R.string.sync_keep_theirs) { answer(editor, r.path, Answer.KEEP) }
                word(R.string.delete, danger) { answer(editor, r.path, Answer.DELETE) }
            }
            null -> Unit
        }
    }
}

/** The notebooks one of the page's counts stands for, each with what can be done to it. */
@Composable
private fun ListPage(editor: Editor, s: SyncEngine.State, sub: PrefSub, onBack: () -> Unit) {
    val (title, listed) = when (sub) {
        PrefSub.DRIVE_ONLY -> R.string.sync_count_drive to s.driveOnly
        PrefSub.DRIVE_IGNORED -> R.string.sync_count_ignored to s.ignored
        else -> R.string.sync_count_synced to s.synced
    }
    val paths = remember(listed) { listed.distinctBy { SyncPaths.key(it) } }
    var deleting by remember { mutableStateOf<String?>(null) }
    val failed = { ok: Boolean -> if (!ok) editor.say(editor.string(R.string.sync_action_failed)) }
    LongPage(stringResource(title), onBack) {
        if (paths.isEmpty()) nothing("empty") { stringResource(R.string.sync_list_empty) }
        itemsIndexed(paths, key = { _, path -> SyncPaths.key(path) }) { i, path ->
            CardPart(i == 0, i == paths.lastIndex) {
                when (sub) {
                    PrefSub.DRIVE_ONLY -> NoteRow(path, XnotesIcons.cloud, navInk(), said(path), end = {
                        AccentWord(stringResource(R.string.sync_download), size = 16f) { SyncEngine.fetch(path) { uri -> if (uri == null) editor.say(editor.string(R.string.sync_fetch_failed)) } }
                        IconButton({ deleting = path }) { Icon(XnotesIcons.trash, stringResource(R.string.sync_delete_from_drive), tint = LocalPalette.current.danger.toComposeColor(), modifier = Modifier.size(20.dp)) }
                    })
                    // Only a note's own line can be taken out here; a folder's or a pattern's covers it still.
                    PrefSub.DRIVE_IGNORED -> NoteRow(path, XnotesIcons.thisDevice, navInk(), said(path), end = {
                        if (SyncIgnore.lineFor(path, false) in s.ignoreLines) AccentWord(stringResource(R.string.sync_do_sync), size = 16f) { SyncEngine.ignore(path, false, false, failed) }
                    })
                    else -> NoteRow(path, XnotesIcons.synced, navInk(), said(path), end = {
                        AccentWord(stringResource(R.string.sync_dont_sync), size = 16f) { SyncEngine.ignore(path, false, true, failed) }
                    })
                }
            }
        }
    }
    deleting?.let { DeleteFromDriveDialog(editor, it) { deleting = null } }
}

/** What sync did, newest first, a card a pass; the newest open, the rest a tap away. */
@Composable
private fun LogPage(s: SyncEngine.State, onBack: () -> Unit) {
    val blocks = remember(s.log) { LogBlock.of(s.log) }
    // Flipped from how each block starts: the newest open, the rest shut; keyed by when a block began.
    var flipped by remember { mutableStateOf(emptySet<Long>()) }
    var whole by remember { mutableStateOf(emptySet<Long>()) }
    LongPage(
        stringResource(R.string.sync_recent), onBack,
        trailing = if (s.log.isEmpty()) null else ({ Box(Modifier.offset(x = 8.dp)) { AccentWord(stringResource(R.string.sync_clear)) { SyncEngine.clearLog() } } }),
    ) {
        if (blocks.isEmpty()) nothing("empty") { stringResource(R.string.sync_log_empty) }
        blocks.forEachIndexed { i, b ->
            val id = b.startedAt
            val open = (i == 0) != (id in flipped)
            val rows = when {
                !open -> emptyList()
                id in whole -> b.entries
                else -> b.entries.take(BLOCK_ROWS)
            }
            val more = if (open) b.entries.size - rows.size else 0
            if (i > 0) item { Spacer(Modifier.height(DRIVE_GAP)) }
            item { CardPart(first = true, last = rows.isEmpty()) { BlockHead(b, open) { flipped = if (id in flipped) flipped - id else flipped + id } } }
            items(rows.size) { j -> CardPart(first = false, last = more == 0 && j == rows.lastIndex) { LogRow(rows[j]) } }
            if (more > 0) item { CardPart(first = false, last = true, line = ROW_IN) { actionItem(stringResource(R.string.sync_show_more, more)) { whole = whole + id }.row() } }
        }
    }
}

/** How many lines a pass shows before the rest are asked for. */
private const val BLOCK_ROWS = 8

/** A pass's head: what it was and when, over what it did, and the chevron that opens or shuts it. */
@Composable
private fun BlockHead(b: LogBlock, open: Boolean, onClick: () -> Unit) {
    val e = b.newest
    val at = clockOf(LocalContext.current, b.startedAt)
    val everything = e.path.isEmpty()
    val title = stringResource(
        when {
            !b.byUser -> R.string.sync_block_pass
            e.kind == LogKind.ANSWERED -> R.string.sync_block_answered
            e.kind == LogKind.IGNORED && everything -> R.string.sync_block_ignored_all
            e.kind == LogKind.IGNORED -> R.string.sync_block_ignored
            everything -> R.string.sync_block_synced_all
            else -> R.string.sync_block_synced
        },
        at,
    )
    val what = if (b.byUser) "" else blockSummary(b)
    PrefRow(onClick = onClick, role = Role.Button) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            PanelText(title, weight = FontWeight.SemiBold, maxLines = 2)
            if (what.isNotEmpty()) PanelText(what, size = NOTE_TEXT.value, color = LocalPalette.current.textDim.toComposeColor(), maxLines = 3)
        }
        Icon(if (open) XnotesIcons.chevronUp else XnotesIcons.chevronDown, null, tint = navInk(), modifier = Modifier.padding(start = 8.dp).size(20.dp))
    }
}

/** What a pass did, in a line: what it pushed, pulled, moved and deleted, and what it asked. */
@Composable
private fun blockSummary(b: LogBlock): String {
    val parts = ArrayList<String>()
    b.count(LogKind.UPLOADED).let { if (it > 0) parts += stringResource(R.string.sync_sum_pushed, it) }
    b.count(LogKind.DOWNLOADED).let { if (it > 0) parts += stringResource(R.string.sync_sum_pulled, it) }
    b.count(LogKind.MERGED).let { if (it > 0) parts += stringResource(R.string.sync_sum_merged, it) }
    b.count(LogKind.MOVED_HERE, LogKind.MOVED_THERE).let { if (it > 0) parts += stringResource(R.string.sync_sum_moved, it) }
    b.count(LogKind.DELETED_THERE).let { if (it > 0) parts += stringResource(R.string.sync_sum_deleted_there, it) }
    b.count(LogKind.DELETED_HERE).let { if (it > 0) parts += stringResource(R.string.sync_sum_deleted_here, it) }
    b.count(LogKind.TRASHED_HERE).let { if (it > 0) parts += stringResource(R.string.sync_sum_trashed_here, it) }
    b.count(LogKind.ASKED).let { if (it > 0) parts += pluralStringResource(R.plurals.sync_last_asked, it, it) }
    return parts.joinToString(" · ")
}

/** One line of the log: what happened to which note. */
@Composable
private fun LogRow(e: LogEntry) {
    val palette = LocalPalette.current
    val icon = when (e.kind) {
        LogKind.UPLOADED -> XnotesIcons.push
        LogKind.DOWNLOADED -> XnotesIcons.pull
        LogKind.MOVED_HERE, LogKind.MOVED_THERE -> XnotesIcons.moveToFolder
        LogKind.TRASHED_HERE, LogKind.DELETED_HERE, LogKind.DELETED_THERE -> XnotesIcons.trash
        LogKind.ASKED, LogKind.ANSWERED -> XnotesIcons.conflict
        LogKind.MERGED, LogKind.SYNCED_AGAIN -> XnotesIcons.sync
        LogKind.IGNORED -> XnotesIcons.thisDevice
    }
    if (e.path.isEmpty()) PrefRow { PanelText(logText(e), maxLines = 2) }
    else NoteRow(e.path, icon, if (e.kind == LogKind.ASKED) palette.danger.toComposeColor() else navInk(), said(e.path, logText(e)))
}

/** What a log line says happened. */
@Composable
private fun logText(e: LogEntry): String {
    val context = LocalContext.current
    return when (e.kind) {
        LogKind.UPLOADED -> e.detail.toLongOrNull()?.takeIf { it >= 0L }?.let { stringResource(R.string.sync_log_uploaded_size, Formatter.formatShortFileSize(context, it)) }
            ?: stringResource(R.string.sync_log_uploaded)
        LogKind.DOWNLOADED -> if (e.device.isNotEmpty()) stringResource(R.string.sync_log_downloaded_from, e.device) else stringResource(R.string.sync_log_downloaded)
        LogKind.MOVED_HERE, LogKind.MOVED_THERE -> {
            val renamed = SyncPaths.parent(e.detail).equals(SyncPaths.parent(e.path), ignoreCase = true)
            val from = if (renamed) shownName(e.detail) else SyncPaths.parent(e.detail).ifEmpty { stringResource(R.string.sync_folder_top) }
            val here = e.kind == LogKind.MOVED_HERE
            stringResource(
                when {
                    renamed && here -> R.string.sync_log_renamed_here
                    renamed -> R.string.sync_log_renamed_there
                    here -> R.string.sync_log_moved_here
                    else -> R.string.sync_log_moved_there
                },
                from,
            )
        }
        LogKind.TRASHED_HERE -> stringResource(R.string.sync_log_trashed_here)
        LogKind.DELETED_HERE -> stringResource(R.string.sync_log_deleted_here)
        LogKind.ASKED -> when (e.detail) {
            Question.DELETED_THERE.name -> stringResource(R.string.sync_log_asked_deleted)
            Question.EDITED_THERE.name -> stringResource(R.string.sync_log_asked_edited)
            else -> if (e.device.isNotEmpty()) stringResource(R.string.sync_log_asked_conflict_on, e.device) else stringResource(R.string.sync_log_asked_conflict)
        }
        LogKind.MERGED -> stringResource(R.string.sync_log_merged)
        LogKind.ANSWERED -> stringResource(
            when (e.detail) {
                Answer.MINE.name -> R.string.sync_log_kept_mine
                Answer.THEIRS.name -> R.string.sync_log_kept_theirs
                Answer.BOTH.name -> R.string.sync_log_kept_both
                Answer.DELETE.name -> R.string.sync_log_deleted
                else -> R.string.sync_log_kept
            },
        )
        LogKind.DELETED_THERE -> stringResource(R.string.sync_log_deleted_there)
        LogKind.SYNCED_AGAIN -> stringResource(R.string.sync_log_synced_again)
        LogKind.IGNORED -> stringResource(R.string.sync_log_ignored)
    }
}

@Composable
internal fun troubleText(t: SyncEngine.Trouble): String = stringResource(
    when (t) {
        SyncEngine.Trouble.SIGNED_OUT -> R.string.sync_trouble_signed_out
        SyncEngine.Trouble.FULL -> R.string.sync_trouble_full
        SyncEngine.Trouble.NOT_GRANTED -> R.string.sync_trouble_not_granted
        SyncEngine.Trouble.OTHER_FOLDER -> R.string.sync_trouble_other_folder
        SyncEngine.Trouble.NO_FOLDER -> R.string.sync_trouble_no_folder
        SyncEngine.Trouble.NO_CLIENT -> R.string.sync_no_client
        SyncEngine.Trouble.FAILED -> R.string.sync_trouble_failed
        SyncEngine.Trouble.UNREADABLE -> R.string.sync_trouble_unreadable
    },
)

/** What stands in sync's way, over what puts it right. */
@Composable
private fun Trouble(t: SyncEngine.Trouble) {
    val context = LocalContext.current
    Warning(troubleText(t)) {
        when (t) {
            SyncEngine.Trouble.SIGNED_OUT, SyncEngine.Trouble.NOT_GRANTED -> listOf(actionItem(stringResource(R.string.sync_sign_in_again)) { connect(context) })
            SyncEngine.Trouble.OTHER_FOLDER -> listOf(actionItem(stringResource(R.string.sync_follow_folder)) { SyncEngine.followRoot() })
            else -> emptyList()
        }
    }
}

/** A card with a warning in it and the rows that answer it. */
@Composable
private fun Warning(text: String, actions: @Composable () -> List<PrefItem> = { emptyList() }) {
    val palette = LocalPalette.current
    PanelCard(padding = PaddingValues(0.dp)) {
        Row(Modifier.padding(start = 16.dp, end = ROW_IN, top = 14.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(XnotesIcons.alert, null, tint = palette.danger.toComposeColor(), modifier = Modifier.size(24.dp))
            PanelText(text, size = 16f, maxLines = Int.MAX_VALUE)
        }
        for (a in actions()) {
            CardDivider(ROW_IN)
            a.row()
        }
    }
    Spacer(Modifier.height(DRIVE_GAP))
}

@Composable
private fun questionTitle(r: SyncRecord): String = when (r.question) {
    Question.CONFLICT -> if (r.theirDevice.isNotEmpty()) stringResource(R.string.sync_q_conflict, r.theirDevice) else stringResource(R.string.sync_q_conflict_other)
    Question.DELETED_THERE -> stringResource(R.string.sync_q_deleted_there)
    Question.EDITED_THERE -> stringResource(R.string.sync_q_edited_there)
    null -> ""
}

private fun answer(editor: Editor, path: String, a: Answer) {
    SyncEngine.answer(path, a) { ok -> if (!ok) editor.say(editor.string(R.string.sync_action_failed)) }
}

/** The question waiting on the note at [path], put as the user opens or leaves it; Later keeps the red mark for the Sync page. */
@Composable
internal fun SyncQuestionSheet(editor: Editor, path: String, onDismiss: () -> Unit) {
    val s by SyncEngine.state.collectAsState()
    val r = s.questions.firstOrNull { SyncPaths.key(it.path) == SyncPaths.key(path) }
    if (r == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val name = shownName(r.path)
    val text = when (r.question) {
        Question.CONFLICT -> stringResource(if (r.revision.isEmpty()) R.string.sync_q_first_body else R.string.sync_q_conflict_body, name)
        Question.DELETED_THERE -> stringResource(R.string.sync_q_deleted_there_body, name)
        Question.EDITED_THERE -> stringResource(R.string.sync_q_edited_there_body, name)
        null -> ""
    }
    SheetDialog(
        title = questionTitle(r),
        onDismiss = onDismiss,
        text = text,
        foot = {
            when (r.question) {
                Question.CONFLICT -> {
                    DialogButtons {
                        DialogButton(stringResource(R.string.sync_mine), ButtonKind.CHOICE) { onDismiss(); answer(editor, r.path, Answer.MINE) }
                        DialogButton(stringResource(R.string.sync_theirs), ButtonKind.CHOICE) { onDismiss(); answer(editor, r.path, Answer.THEIRS) }
                    }
                    DialogButtons {
                        DialogButton(stringResource(R.string.sync_both)) { onDismiss(); answer(editor, r.path, Answer.BOTH) }
                        DialogButton(stringResource(R.string.sync_compare)) { onDismiss(); editor.compareSync(r.path) }
                    }
                }
                Question.DELETED_THERE -> DialogButtons {
                    DialogButton(stringResource(R.string.delete), ButtonKind.DISCARD) { onDismiss(); answer(editor, r.path, Answer.DELETE) }
                    DialogButton(stringResource(R.string.sync_keep), ButtonKind.CONFIRM) { onDismiss(); answer(editor, r.path, Answer.KEEP) }
                }
                Question.EDITED_THERE -> DialogButtons {
                    DialogButton(stringResource(R.string.delete), ButtonKind.DISCARD) { onDismiss(); answer(editor, r.path, Answer.DELETE) }
                    DialogButton(stringResource(R.string.sync_keep_theirs), ButtonKind.CONFIRM) { onDismiss(); answer(editor, r.path, Answer.KEEP) }
                }
                null -> Unit
            }
            SheetButton(stringResource(R.string.sync_later), Modifier.fillMaxWidth(), onClick = onDismiss)
        },
    ) {
        if (r.question == Question.CONFLICT) {
            Text(stringResource(R.string.sync_both_hint), color = LocalPalette.current.textDim.toComposeColor(), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp))
        }
    }
}

/** Asks before a note that is only on Drive is deleted from it, on every device; a copy goes to this device's Trash. */
@Composable
internal fun DeleteFromDriveDialog(editor: Editor, path: String, onDone: () -> Unit) {
    SheetDialog(
        title = stringResource(R.string.sync_delete_from_drive),
        onDismiss = onDone,
        text = stringResource(R.string.sync_delete_from_drive_body, shownName(path)),
        foot = {
            ConfirmButtons(stringResource(R.string.sync_delete_from_drive), onDone, ButtonKind.DESTROY) {
                onDone()
                SyncEngine.deleteCloudOnly(path) { ok -> if (!ok) editor.say(editor.string(R.string.sync_action_failed)) }
            }
        },
    )
}

// --- marks ---

/** The colour a sync mark is drawn in. */
@Composable
internal fun syncMarkTint(mark: Mark): Color {
    val palette = LocalPalette.current
    return when (mark) {
        Mark.PROBLEM -> palette.danger.toComposeColor()
        Mark.SENDING, Mark.FETCHING, Mark.WAITING, Mark.BEHIND -> palette.accent.toComposeColor()
        else -> palette.textDim.toComposeColor()
    }
}

/** The icon and the words for a sync mark; null for none. */
@Composable
internal fun syncMarkIcon(mark: Mark): Pair<ImageVector, String>? = when (mark) {
    Mark.NONE -> null
    Mark.SYNCED -> null
    Mark.CLOUD -> XnotesIcons.fromDrive to stringResource(R.string.sync_mark_cloud)
    Mark.WAITING -> XnotesIcons.arrowUp to stringResource(R.string.sync_mark_waiting)
    Mark.BEHIND -> XnotesIcons.arrowDown to stringResource(R.string.sync_mark_behind)
    Mark.SENDING -> XnotesIcons.arrowUp to stringResource(R.string.sync_mark_sending)
    Mark.FETCHING -> XnotesIcons.arrowDown to stringResource(R.string.sync_mark_fetching)
    Mark.IGNORED -> XnotesIcons.thisDevice to stringResource(R.string.sync_mark_ignored)
    Mark.PROBLEM -> XnotesIcons.exclaim to stringResource(R.string.sync_mark_problem)
}
