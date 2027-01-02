package com.xnotes.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.R
import com.xnotes.core.sync.Answer
import com.xnotes.platform.Fingerprint
import com.xnotes.platform.LockStore
import com.xnotes.platform.PdfExports
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How wide the window of the passcode is, a key, and the cover over the keys. */
private val LOCK_WINDOW = 338.dp
private val KEY_WIDE = 76.dp
private val KEY_HIGH = 56.dp
private val LOCK_COVER = 100.dp

private enum class LockStep { ENTER, FIRST, AGAIN }

/**
 * Efnotes: the window the app asks for the passcode in, whenever [NoteLock.asking] has something: over a locked
 * notebook's cover and name, or under a title when it is about more than one or the passcode itself is being set.
 */
@Composable
internal fun LockWindow(editor: Editor) {
    val ask = editor.lock.asking ?: return
    key(ask) { LockCard(editor, editor.lock, ask) }
}

@Composable
private fun LockCard(editor: Editor, lock: NoteLock, ask: NoteLock.Ask) {
    val context = LocalContext.current
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(if (ask.want == NoteLock.Want.MAKE) LockStep.FIRST else LockStep.ENTER) }
    var typed by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    // What went wrong last, said in place of what to do; the dots are red while the wrong ones still stand.
    var trouble by remember { mutableStateOf<Int?>(null) }
    var wrong by remember { mutableStateOf(false) }
    var wait by remember { mutableIntStateOf(secondsOf(lock.waiting())) }
    val finger = remember { ask.want == NoteLock.Want.ENTER && lock.fingerprint && Fingerprint.ready(context) }

    fun done() = lock.answer(ask, true)
    fun close() = lock.answer(ask, false)
    fun makeNew() {
        step = LockStep.FIRST
        typed = ""; first = ""; trouble = null; wrong = false; wait = 0
    }

    LaunchedEffect(wait > 0) {
        while (wait > 0) {
            delay(250)
            wait = secondsOf(lock.waiting())
        }
    }
    LaunchedEffect(typed) {
        if (typed.length < LockStore.DIGITS) return@LaunchedEffect
        when (step) {
            LockStep.ENTER -> when (val said = withContext(Dispatchers.Default) { lock.check(typed) }) {
                LockStore.Answer.Right -> if (ask.want == NoteLock.Want.CHANGE) makeNew() else done()
                LockStore.Answer.Wrong -> { trouble = R.string.lock_wrong; wrong = true; delay(WRONG_STANDS); wrong = false; typed = "" }
                is LockStore.Answer.Wait -> { trouble = null; wait = secondsOf(said.ms); typed = "" }
            }
            // The last dot is seen filled before the row starts over.
            LockStep.FIRST -> { delay(LAST_DOT); first = typed; trouble = null; step = LockStep.AGAIN; typed = "" }
            LockStep.AGAIN -> if (typed == first) {
                withContext(Dispatchers.Default) { lock.make(typed) }
                done()
            } else {
                trouble = R.string.lock_differ; wrong = true; delay(WRONG_STANDS); wrong = false
                first = ""; step = LockStep.FIRST; typed = ""
            }
        }
    }

    val askTitle = stringResource(R.string.lock_enter)
    val useCode = stringResource(R.string.lock_use_code)
    var sheet by remember { mutableStateOf<android.os.CancellationSignal?>(null) }
    fun askFinger() {
        sheet?.cancel()
        sheet = Fingerprint.ask(context, askTitle, useCode) { done() }
    }
    // A finger is asked for at once; the keys wait under the system's sheet.
    LaunchedEffect(Unit) { if (finger) askFinger() }
    DisposableEffect(Unit) { onDispose { sheet?.cancel() } }

    // A forgotten passcode gives way to the device's own screen lock, then to a new one.
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == android.app.Activity.RESULT_OK) makeNew() }
    val confirmText = stringResource(R.string.lock_forgot_ask)
    fun forgot() {
        sheet?.cancel()
        @Suppress("DEPRECATION") // the one way in on every Android the app runs on
        val intent = context.getSystemService(android.app.KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(askTitle, confirmText)
        if (intent == null) trouble = R.string.lock_no_screen_lock else confirm.launch(intent)
    }

    Dialog(onDismissRequest = ::close, properties = DialogProperties(dismissOnClickOutside = !lock.covered, usePlatformDefaultWidth = false)) {
        SmallWindowMotion()
        val shape = MaterialTheme.shapes.extraLarge
        Box(Modifier.padding(24.dp).width(LOCK_WINDOW).floats(shape).clip(shape).background(palette.ground.toComposeColor())) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val about = ask.uri?.takeIf { step == LockStep.ENTER }
                if (about != null) LockedFront(editor, about) else WindowBar(
                    stringResource(if (ask.want == NoteLock.Want.CHANGE) R.string.lock_change else if (step == LockStep.ENTER) R.string.lock_enter else R.string.lock_new),
                )
                val said = when {
                    wait > 0 -> stringResource(R.string.lock_wait, wait)
                    trouble != null -> stringResource(trouble!!)
                    ask.want == NoteLock.Want.CHANGE && step == LockStep.ENTER -> stringResource(R.string.lock_old_hint)
                    ask.want == NoteLock.Want.CHANGE && step == LockStep.FIRST -> stringResource(R.string.lock_other_hint)
                    // The cover says what is asked for; only its trouble is put in words, in room kept for it.
                    about != null -> ""
                    step != LockStep.AGAIN -> stringResource(R.string.lock_new_hint)
                    else -> stringResource(R.string.lock_again)
                }
                PanelText(
                    said, Modifier.padding(horizontal = 20.dp).heightIn(min = 20.dp).semantics { liveRegion = LiveRegionMode.Polite }, size = 15f,
                    color = (if (wait > 0 || trouble != null) palette.danger else palette.textDim).toComposeColor(), align = TextAlign.Center, maxLines = 2,
                )
                Dots(typed.length, wrong)
                Keys(
                    enabled = wait == 0 && typed.length < LockStore.DIGITS,
                    onDigit = { d -> if (wait == 0 && typed.length < LockStore.DIGITS) { trouble = null; typed += d } },
                    onErase = { if (typed.length < LockStore.DIGITS) typed = typed.dropLast(1) },
                    onFinger = if (finger && step == LockStep.ENTER) ({ askFinger() }) else null,
                )
                // Its room is kept once there, or the window would change under the finger.
                if (ask.want != NoteLock.Want.MAKE) Box(Modifier.padding(top = 14.dp).height(40.dp)) {
                    if (step == LockStep.ENTER) AccentWord(stringResource(R.string.lock_forgot), size = 15f, onClick = ::forgot)
                }
            }
            Box(Modifier.padding(start = 16.dp, top = 14.dp)) { WindowClose(::close) }
        }
    }
}

private const val WRONG_STANDS = 450L
private const val LAST_DOT = 120L

private fun secondsOf(ms: Long): Int = ((ms + 999) / 1000).toInt()

/** The locked notebook that is to be opened: its cover, the lock on its corner, and its name. */
@Composable
private fun LockedFront(editor: Editor, uri: String) {
    val face = remember(uri) { editor.lockedFace(uri) }
    val cover by produceState(if (face.hidden) null else editor.lastCover(uri), uri) { if (!face.hidden && value == null) value = editor.loadLastCover(uri) }
    Box(Modifier.padding(top = 26.dp)) {
        BookCover(cover, face.kind, LocalPalette.current.accent.toComposeColor(), false, face.pages, Modifier.size(LOCK_COVER, LOCK_COVER / BOOK_RATIO), face.make)
        LockBadge(Modifier.align(Alignment.BottomEnd).offset(10.dp, 8.dp))
    }
    PanelText(NoteLock.nameOf(com.xnotes.platform.PdfExports.keyOf(uri)), Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp), weight = FontWeight.SemiBold, align = TextAlign.Center)
}

/** A dot for each digit, filled as it is typed. */
@Composable
private fun Dots(typed: Int, wrong: Boolean) {
    val palette = LocalPalette.current
    val on = (if (wrong) palette.danger else palette.accent).toComposeColor()
    val rim = palette.textFaint.toComposeColor()
    val blank = palette.plate.toComposeColor()
    val said = stringResource(R.string.lock_typed, typed, LockStore.DIGITS)
    Row(Modifier.padding(top = 16.dp, bottom = 24.dp).clearAndSetSemantics { contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        repeat(LockStore.DIGITS) { i ->
            val dot = Modifier.size(15.dp)
            if (i < typed) Box(dot.background(on, CircleShape)) else Box(dot.background(blank, CircleShape).border(1.dp, rim, CircleShape))
        }
    }
}

/** The keys: the digits, a finger in the lower left when one will do ([onFinger]), and the last digit's undoing in the lower right. */
@Composable
private fun Keys(enabled: Boolean, onDigit: (Char) -> Unit, onErase: () -> Unit, onFinger: (() -> Unit)?) {
    val palette = LocalPalette.current
    val ink = (if (enabled) palette.text else palette.textFaint).toComposeColor()
    val shape = RoundedCornerShape(50)

    @Composable
    fun digit(d: Char) = Box(
        Modifier.size(KEY_WIDE, KEY_HIGH).clip(shape).background(palette.plate.toComposeColor()).clickable(enabled, role = Role.Button) { onDigit(d) },
        contentAlignment = Alignment.Center,
    ) { PanelText("$d", size = 26f, color = ink) }

    @Composable
    fun sign(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) = Box(
        Modifier.size(KEY_WIDE, KEY_HIGH).clip(shape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint, modifier = Modifier.size(28.dp)) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in listOf("123", "456", "789")) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { row.forEach { digit(it) } }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            if (onFinger != null) sign(XnotesIcons.fingerprint, stringResource(R.string.lock_fingerprint), palette.accentInk.toComposeColor(), onFinger) else Spacer(Modifier.size(KEY_WIDE, KEY_HIGH))
            digit('0')
            sign(XnotesIcons.backspace, stringResource(R.string.lock_erase), palette.text.toComposeColor(), onErase)
        }
    }
}

/** The mark of a notebook under the passcode: a small lock on white, on the corner of its cover. */
@Composable
internal fun LockBadge(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    val palette = LocalPalette.current
    Box(modifier.size(size).softLift(CircleShape).background(palette.plate.toComposeColor(), CircleShape), contentAlignment = Alignment.Center) {
        Icon(XnotesIcons.lock, stringResource(R.string.lock_locked), tint = palette.accentInk.toComposeColor(), modifier = Modifier.size(size * 0.56f))
    }
}
