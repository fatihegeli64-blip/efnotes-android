package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.R
import com.xnotes.core.util.DocumentKind
import com.xnotes.ui.glass.LocalOnGlass
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.LocalUiFamily
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.fillHi
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor

/*
 * The pieces of a dialog: the settings panel's sheet and cards, with buttons across the foot, so a
 * dialog reads as the panels and the tool menus do.
 */

/** How wide a dialog is unless it asks for more. */
private val SHEET_WIDTH = 320.dp

/** How a dialog's button reads: the one that goes ahead is filled, and one that destroys is red. */
internal enum class ButtonKind {
    PLAIN,

    /** The one way ahead. */
    CONFIRM,

    /** One of two ways ahead, neither the default. */
    CHOICE,

    /** The way ahead when it destroys something. */
    DESTROY,

    /** A destroying way out beside the way ahead. */
    DISCARD,
}

/**
 * The app's dialog: its [title] over an optional [text], with [action] at the title's end. The
 * cards of [content] scroll when the window is short; the buttons of [foot] stay put.
 */
@Composable
internal fun SheetDialog(
    title: String,
    onDismiss: () -> Unit,
    width: Dp = SHEET_WIDTH,
    text: String? = null,
    gap: Dp = 12.dp,
    properties: DialogProperties = DialogProperties(),
    action: (@Composable RowScope.() -> Unit)? = null,
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    // The eyedropper samples what is under a dialog, so the dialog steps aside while it is armed.
    if (Eyedropper.target != null) return
    val palette = LocalPalette.current
    Dialog(onDismissRequest = onDismiss, properties = properties) {
        SmallWindowMotion()
        DialogSheet(width, gap) {
            Column(Modifier.padding(start = 10.dp, end = if (action == null) 10.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        color = palette.text.toComposeColor(),
                        fontSize = ROW_TEXT,
                        letterSpacing = 0.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 22.sp,
                        modifier = Modifier.weight(1f),
                    )
                    action?.invoke(this)
                }
                if (text != null) Text(text, color = palette.textDim.toComposeColor(), fontSize = CAPTION_TEXT, letterSpacing = 0.sp, lineHeight = 20.sp)
            }
            if (content != null) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(gap),
                    content = content,
                )
            }
            if (foot != null) Column(Modifier.padding(top = (20.dp - gap).coerceAtLeast(0.dp)), verticalArrangement = Arrangement.spacedBy(10.dp), content = foot)
        }
    }
}

/**
 * A small window of cards, for something made or set up in one go: its ✕, its [title] in the middle and the
 * way [ahead] over them.
 */
@Composable
internal fun PlateDialog(
    title: String,
    onDismiss: () -> Unit,
    ahead: String,
    onAhead: () -> Unit,
    width: Dp = PLATE_DIALOG,
    aheadEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (Eyedropper.target != null) return
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SmallWindowMotion()
        val shape = MaterialTheme.shapes.extraLarge
        OnOwnSheet {
            CompositionLocalProvider(LocalOnGreySheet provides true, LocalRoomy provides true, LocalBarInk provides null, LocalDensity provides openedDensity()) {
                Column(Modifier.padding(24.dp).width(width).floats(shape).clip(shape).background(panelColors().sheet)) {
                    WindowBar(title, start = { WindowClose(onDismiss) }) { Capsule(ahead, kind = CapsuleKind.AHEAD, enabled = aheadEnabled, pad = 16.dp, onClick = onAhead) }
                    Column(
                        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        content = content,
                    )
                }
            }
        }
    }
}

/** How wide a [PlateDialog] stands. */
private val PLATE_DIALOG = 396.dp

/** What lies on a dialog's own sheet: not the desk, the grey sheet or the glass of whatever opened it. */
@Composable
private fun OnOwnSheet(content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalOnDesk provides false,
    LocalOnGreySheet provides false,
    LocalOnGlass provides false,
    LocalPlainMenu provides false,
    LocalRoomy provides false,
    // Sized text keeps material's 24sp line otherwise, which the fixed rows clip.
    LocalTextStyle provides LocalTextStyle.current.copy(lineHeight = 1.3.em),
    content = content,
)

/** A dialog's frame: the panel's sheet, [width] across unless the window is narrower. */
@Composable
private fun DialogSheet(width: Dp, gap: Dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = MaterialTheme.shapes.extraLarge
    OnOwnSheet {
        Opened {
            Column(
                Modifier
                    .width(width)
                    .floats(shape)
                    .clip(shape)
                    .background(panelColors().sheet)
                    .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(gap),
                content = content,
            )
        }
    }
}

/** A button of a dialog's foot. */
@Composable
internal fun SheetButton(
    label: String,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.PLAIN,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = Capsule(
    label, modifier,
    when (kind) {
        ButtonKind.CONFIRM -> CapsuleKind.AHEAD
        ButtonKind.DESTROY, ButtonKind.DISCARD -> CapsuleKind.DANGER
        ButtonKind.PLAIN, ButtonKind.CHOICE -> CapsuleKind.QUIET
    },
    enabled = enabled, height = 48.dp, weight = if (kind == ButtonKind.PLAIN) FontWeight.Medium else FontWeight.SemiBold, pad = 8.dp, shape = MaterialTheme.shapes.large, onClick = onClick,
)

/** A row of a dialog's buttons, each as wide as the others. */
@Composable
internal fun DialogButtons(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/** One button of [DialogButtons]. */
@Composable
internal fun RowScope.DialogButton(label: String, kind: ButtonKind = ButtonKind.PLAIN, enabled: Boolean = true, onClick: () -> Unit) {
    SheetButton(label, Modifier.weight(1f), kind, enabled, onClick)
}

/** The usual foot: Cancel beside the button that goes ahead. */
@Composable
internal fun ConfirmButtons(
    confirm: String,
    onCancel: () -> Unit,
    kind: ButtonKind = ButtonKind.CONFIRM,
    enabled: Boolean = true,
    onConfirm: () -> Unit,
) {
    DialogButtons {
        DialogButton(stringResource(R.string.cancel), onClick = onCancel)
        DialogButton(confirm, kind, enabled, onConfirm)
    }
}

/**
 * A dialog's text field: a grey capsule under an optional [label], outlined in the danger colour over its [error],
 * [end] written at its far side. While it is typed in a cross empties it. More than one of [lines] makes it a box.
 */
@Composable
internal fun DialogField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String? = null,
    placeholder: String? = null,
    error: String? = null,
    lines: Int = 1,
    autoFocus: Boolean = false,
    end: String? = null,
    onDone: (() -> Unit)? = null,
    onEscape: (() -> Unit)? = null,
) {
    val palette = LocalPalette.current
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label != null) {
            Text(label, color = palette.textDim.toComposeColor(), fontSize = NOTE_TEXT, letterSpacing = 0.sp, modifier = Modifier.padding(horizontal = 18.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { ev ->
                    when {
                        ev.type != KeyEventType.KeyDown -> false
                        lines == 1 && onDone != null && (ev.key == Key.Enter || ev.key == Key.NumPadEnter) -> { onDone(); true }
                        onEscape != null && ev.key == Key.Escape -> { onEscape(); true }
                        else -> false
                    }
                },
            textStyle = TextStyle(fontFamily = LocalUiFamily.current, color = palette.text.toComposeColor(), fontSize = ROW_TEXT, lineHeight = 22.sp),
            singleLine = lines == 1,
            minLines = lines,
            maxLines = if (lines == 1) 1 else 10,
            keyboardOptions = if (lines == 1) KeyboardOptions(imeAction = ImeAction.Done) else KeyboardOptions.Default,
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            cursorBrush = SolidColor(palette.accent.toComposeColor()),
            decorationBox = { inner ->
                val shape = MaterialTheme.shapes.medium
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .clip(shape)
                        .background((if (LocalOnGreySheet.current) palette.plate else palette.fill).toComposeColor())
                        .then(if (error != null) Modifier.border(1.5.dp, palette.danger.toComposeColor(), shape) else Modifier)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = if (lines == 1) Alignment.CenterVertically else Alignment.Top,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (placeholder != null && value.text.isEmpty()) {
                            Text(placeholder, color = palette.textFaint.toComposeColor(), fontSize = ROW_TEXT, letterSpacing = 0.sp, lineHeight = 22.sp, maxLines = 1)
                        }
                        inner()
                    }
                    if (end != null) Text(end, color = palette.textDim.toComposeColor(), fontSize = NOTE_TEXT, letterSpacing = 0.sp, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
                    else if (lines == 1 && focused && value.text.isNotEmpty()) ClearMark { onValueChange(TextFieldValue("")) }
                }
            },
        )
        if (error != null) {
            Text(error, color = palette.danger.toComposeColor(), fontSize = NOTE_TEXT, letterSpacing = 0.sp, modifier = Modifier.padding(horizontal = 18.dp))
        }
    }
}

/** [DialogField] over plain text, the caret kept at its end when the text changes from outside. */
@Composable
internal fun DialogField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String? = null,
    placeholder: String? = null,
    error: String? = null,
    lines: Int = 1,
    autoFocus: Boolean = false,
    end: String? = null,
    onDone: (() -> Unit)? = null,
    onEscape: (() -> Unit)? = null,
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    DialogField(
        value = if (field.text == value) field else TextFieldValue(value, TextRange(value.length)),
        onValueChange = {
            field = it
            if (it.text != value) onValueChange(it.text)
        },
        label = label,
        placeholder = placeholder,
        error = error,
        lines = lines,
        autoFocus = autoFocus,
        end = end,
        onDone = onDone,
        onEscape = onEscape,
    )
}

/** The cross at a field's end that empties it. */
@Composable
internal fun ClearMark(onClear: () -> Unit) {
    val palette = LocalPalette.current
    val says = stringResource(R.string.clear)
    Box(
        Modifier.padding(start = 6.dp).size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(role = Role.Button, onClick = onClear).semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(20.dp).clip(androidx.compose.foundation.shape.CircleShape).background(palette.textFaint.toComposeColor()), contentAlignment = Alignment.Center) {
            Icon(XnotesIcons.close, null, tint = Color.White, modifier = Modifier.size(12.dp))
        }
    }
}

/** One answer of a dialog that asks which: what it does over what that costs, on a card that takes the tap. */
@Composable
internal fun DialogChoice(title: String, detail: String, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(panelColors().card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = ROW_IN, top = 13.dp, end = 14.dp, bottom = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = palette.text.toComposeColor(), fontSize = ROW_TEXT, letterSpacing = 0.sp)
            Text(detail, color = palette.textDim.toComposeColor(), fontSize = NOTE_TEXT, letterSpacing = 0.sp)
        }
        RowArrow()
    }
}

/**
 * Work under way: a ring, turning until there is a [fraction] to fill it to, around [inRing], over
 * what is being done and how far along it is. Without [onCancel] there is no way out of it.
 */
@Composable
internal fun ProgressDialog(
    title: String,
    detail: String,
    fraction: Float? = null,
    inRing: String? = null,
    dismissOnClickOutside: Boolean = true,
    keepScreenOn: Boolean = false,
    onCancel: (() -> Unit)?,
) = WorkDialog(title, detail, dismissOnClickOutside, keepScreenOn, onCancel) {
    val palette = LocalPalette.current
    Box(Modifier.padding(top = 6.dp).size(68.dp), contentAlignment = Alignment.Center) {
        val track = palette.fillHi.toComposeColor()
        if (fraction == null) {
            CircularProgressIndicator(Modifier.fillMaxSize(), color = palette.accent.toComposeColor(), trackColor = track, strokeWidth = 5.dp)
        } else {
            CircularProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxSize(),
                color = palette.accent.toComposeColor(),
                trackColor = track,
                strokeWidth = 5.dp,
            )
            if (inRing != null) Text(inRing, color = palette.text.toComposeColor(), fontSize = 15.sp, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Efnotes: when the dialog of a note being opened comes and goes (ms). It is for a note that takes a while, never for its own sake. */
internal object OpeningPace {
    /** A note read sooner than this opens with no dialog at all. */
    const val COMES_AFTER_MS = 160L

    /** The longest it waits for the book to show once the note is read. */
    private const val MOST_MS = 1200L

    /** The bar stands still at first: a short opening is over before anything moves, or stops moving, in it. */
    const val MOVES_AFTER_MS = 900L

    /** Whether it stands on, the note read [read] ago: only until its book is on screen, [up]. */
    fun stays(read: Long, up: Boolean): Boolean = !up && read < MOST_MS
}

/** Efnotes: a note being read by [editor], shown as the book it stands as in the library. */
@Composable
internal fun OpeningDialog(editor: Editor, onCancel: () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val note = editor.openingNote
    val title = note?.let { stringResource(R.string.opening_named, DocumentKind.stripSuffix(it.name)) } ?: stringResource(R.string.opening_note)
    // The book waits for its picture, so a bound one never shows first as a bare one.
    val book by produceState<Editor.ShelfBook?>(null, note) { value = note?.let { editor.shelfPicture(it) } ?: Editor.ShelfBook(null, true, 0, com.xnotes.core.model.BookMake.PLAIN) }
    val since = remember { android.os.SystemClock.uptimeMillis() }
    val moves by produceState(false) { kotlinx.coroutines.delay(OpeningPace.MOVES_AFTER_MS); value = true }
    // It comes up under the finger that tapped the book: a second tap of it is not the way out.
    val cancel = { if (android.os.SystemClock.uptimeMillis() - since > TAPPED_TWICE_MS) onCancel() }
    WorkDialog(title, null, dismissOnClickOutside = false, onCancel = onCancel, onCancelButton = cancel, foot = {
        val bar = Modifier.padding(start = 20.dp, top = 14.dp, end = 20.dp).fillMaxWidth().height(6.dp)
        val track = palette.fillHi.toComposeColor()
        if (moves) LinearProgressIndicator(bar, color = accent, trackColor = track, strokeCap = StrokeCap.Round)
        else Box(bar.clip(androidx.compose.foundation.shape.CircleShape).background(track))
    }) {
        Box(Modifier.padding(top = 4.dp).size(BOOK_WIDTH, BOOK_WIDTH / BOOK_RATIO)) {
            book?.let { BookCover(it.picture, if (it.bare) CoverKind.BARE else CoverKind.BOOK, accent, false, it.pages, Modifier.matchParentSize(), it.make) }
        }
    }
}

private val BOOK_WIDTH = 120.dp
private const val TAPPED_TWICE_MS = 450L

/** The one card every wait is told on: its [picture], what is going on, how it goes at the [foot], and the way out. */
@Composable
private fun WorkDialog(
    title: String,
    detail: String?,
    dismissOnClickOutside: Boolean = true,
    keepScreenOn: Boolean = false,
    onCancel: (() -> Unit)?,
    onCancelButton: (() -> Unit)? = onCancel,
    foot: (@Composable () -> Unit)? = null,
    picture: @Composable () -> Unit,
) {
    val palette = LocalPalette.current
    Dialog(
        onDismissRequest = { onCancel?.invoke() },
        properties = DialogProperties(dismissOnBackPress = onCancel != null, dismissOnClickOutside = onCancel != null && dismissOnClickOutside),
    ) {
        if (keepScreenOn) {
            val view = LocalView.current
            DisposableEffect(view) {
                view.keepScreenOn = true
                onDispose { view.keepScreenOn = false }
            }
        }
        val shape = MaterialTheme.shapes.extraLarge
        OnOwnSheet {
            Column(
                Modifier.width(WORK_WIDTH).floats(shape).clip(shape).background(panelColors().sheet).padding(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                picture()
                Text(
                    title, color = palette.text.toComposeColor(), fontSize = ROW_TEXT, letterSpacing = 0.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 20.dp),
                )
                if (detail != null) Text(
                    detail, color = palette.textDim.toComposeColor(), fontSize = CAPTION_TEXT, letterSpacing = 0.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                foot?.invoke()
                if (onCancelButton != null) SheetButton(stringResource(R.string.cancel), Modifier.fillMaxWidth().padding(top = 22.dp), onClick = onCancelButton)
                else Spacer(Modifier.height(10.dp))
            }
        }
    }
}

/** How wide the card of a wait stands. */
private val WORK_WIDTH = 281.dp
