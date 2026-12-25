package com.xnotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TemplateSettings
import com.xnotes.core.template.Template
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.ColorMath
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: the one page New notebook, New planner and New journal share, so making any of them looks
 * and works alike: a centred title with Create beside it; a card with the cover, the page, the name
 * and the cover's colour; cards of settings, a label and its choice on each row; and a card of page
 * pictures to pick from. Each screen only fills these in.
 */

/** The cover colours the web app offers. */
internal val COVER_COLORS: List<Rgba> = listOf(0x7A2A4E, 0x3D6FB6, 0x3E8E5A, 0xD9893A, 0x6A4FD8, 0x4A5160).map { Rgba.fromArgb(it or (0xFF shl 24)) }

/** How a [CreatePage] lies in its window: in two columns when [split]; [columns] page pictures in a row. [snug], the fields beside the pictures need part of their room. */
internal class CreateLayout(val split: Boolean, val roomy: Boolean, snug: Boolean, val columns: Int, val gutter: Dp, val height: Dp) {
    /** The most room one of the two pictures of the [HeroCard] takes. */
    val sheetW: Dp = if (snug) 112.dp else if (split || roomy) 142.dp else 108.dp
    val sheetH: Dp = if (snug) 159.dp else if (split || roomy) 201.dp else 153.dp
}

/** The settings' column beside the pictures on a wide screen lying flat. */
internal val CREATE_PANE = 420.dp

/** Where a page's text fields are, in root coordinates, so a press outside them all ends the typing. */
internal class TypingArea { val fields = HashMap<String, Rect>() }

internal val LocalTypingArea = staticCompositionLocalOf { TypingArea() }

/** Marks a text field, so a press on it goes on typing. */
@Composable
internal fun Modifier.typesHere(name: String): Modifier {
    val area = LocalTypingArea.current
    DisposableEffect(name) { onDispose { area.fields.remove(name) } }
    return onGloballyPositioned { area.fields[name] = it.boundsInRoot() }
}

/** The parts a [CreatePage] is laid out in as it opens, one more with each frame: its bar, the first card, the settings, the pictures. */
private const val PARTS = 4

/**
 * How many of the [PARTS] there are by now, so no single frame has to hold the whole page. Its window hears of the
 * last one a frame later, once that is drawn too, and only then starts to open.
 */
@Composable
private fun partsLaid(): Int {
    val window = LocalWindowParts.current
    var laid by remember { mutableIntStateOf(1) }
    LaunchedEffect(Unit) {
        while (laid < PARTS) withFrameNanos { laid++ }
        withFrameNanos { }
        window.laid = true
    }
    return laid
}

/**
 * The page itself, inside a [TaskWindow] that opens in parts. [hero] and [options] come first and [pages] after them. A
 * wide screen lying flat has a second column for the [pages], and for the [options] too with
 * [optionsBeside], where the pages are few. [over] lies on top of it all.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreatePage(
    title: String,
    onClose: () -> Unit,
    action: @Composable () -> Unit,
    list: LazyListState = rememberLazyListState(),
    optionsBeside: Boolean = false,
    over: @Composable BoxScope.(CreateLayout) -> Unit = {},
    hero: @Composable (CreateLayout) -> Unit,
    options: @Composable ColumnScope.(CreateLayout) -> Unit,
    pages: LazyListScope.(CreateLayout) -> Unit,
) {
    val palette = LocalPalette.current
    val focus = LocalFocusManager.current
    val typing = remember { TypingArea() }
    // Back closes the keyboard without telling the field, so the keyboard going away ends editing too.
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            imeWasVisible = true
        } else if (imeWasVisible) {
            imeWasVisible = false
            focus.clearFocus()
        }
    }
    CompositionLocalProvider(LocalOnDesk provides true, LocalTypingArea provides typing) {
        Surface(
            // Read before the insets' padding, a press shares the fields' root coordinates.
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (typing.fields.values.none { it.contains(down.position) }) focus.clearFocus()
                }
            }.windowInsetsPadding(WindowInsets.systemBars),
            color = palette.desk.toComposeColor(),
        ) {
            val laid = partsLaid()
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val split = maxWidth >= 960.dp && maxWidth > maxHeight
                val gutter = if (maxWidth >= 600.dp) 24.dp else 16.dp
                val room = maxWidth - gutter * 2 - (if (split) CREATE_PANE + gutter else 0.dp) - TILE_CARD_EDGE * 2
                val layout = CreateLayout(split, !split && maxWidth >= 600.dp, !split && maxWidth in 600.dp..720.dp, (room / 124.dp).toInt().coerceIn(3, 8), gutter, maxHeight)
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.padding(start = gutter - 4.dp, end = gutter, top = 4.dp)) {
                        ScreenHeader(
                            title,
                            leading = { HeaderButton(XnotesIcons.close, stringResource(R.string.close_new_note), onClick = onClose) },
                            trailing = { action() },
                        )
                    }
                    if (split) {
                        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = gutter), horizontalArrangement = Arrangement.spacedBy(gutter)) {
                            Column(Modifier.width(CREATE_PANE).fillMaxHeight().imePadding().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 32.dp)) {
                                if (laid > 1) hero(layout)
                                if (!optionsBeside && laid > 2) options(layout)
                            }
                            LazyColumn(Modifier.weight(1f).fillMaxHeight(), list, contentPadding = PaddingValues(bottom = 32.dp)) {
                                if (optionsBeside && laid > 2) item("options") { Column(Modifier.fillMaxWidth()) { options(layout) } }
                                if (laid > 3) pages(layout)
                            }
                        }
                    } else {
                        LazyColumn(
                            Modifier.weight(1f).fillMaxWidth().imePadding(), list,
                            contentPadding = PaddingValues(start = gutter, end = gutter, top = 8.dp, bottom = 32.dp),
                        ) {
                            if (laid > 1) item("hero") { hero(layout) }
                            if (laid > 2) item("options") { Column(Modifier.fillMaxWidth()) { options(layout) } }
                            if (laid > 3) pages(layout)
                        }
                    }
                }
                over(layout)
            }
        }
    }
}

// --- the first card ---

/** The first card: the two [sheets] side by side, and the [fields] beside them, or under them where it is narrow. */
@Composable
internal fun HeroCard(roomy: Boolean, sheets: @Composable RowScope.() -> Unit, fields: @Composable ColumnScope.() -> Unit) {
    val card = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(cardFill())
    if (roomy) {
        Row(card.padding(start = 16.dp, top = 16.dp, end = 24.dp, bottom = 12.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = sheets)
            Column(Modifier.weight(1f), content = fields)
        }
    } else {
        Column(card.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), content = sheets)
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), content = fields)
        }
    }
}

/** A picture on the [HeroCard] over its [label], if it has one, ringed while it is the one being styled. The room it takes stays the same whatever its shape. */
@Composable
internal fun HeroSheet(layout: CreateLayout, label: String?, selected: Boolean = false, onClick: (() -> Unit)? = null, picture: @Composable () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    Column(
        Modifier
            .clip(MaterialTheme.shapes.small)
            .then(if (onClick == null) Modifier else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick))
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(layout.sheetW + 12.dp, layout.sheetH + 12.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.border(2.dp, if (selected) accent else Color.Transparent, RoundedCornerShape(8.dp)).padding(6.dp)) { picture() }
        }
        if (label != null) Text(label, color = if (selected) accent else palette.textDim.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

private val COVER_SHAPE = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 8.dp, bottomEnd = 8.dp)

/** [content] as a book's cover: the fold along its spine and the shadow under it. */
@Composable
internal fun BookCover(w: Dp, h: Dp, content: @Composable () -> Unit) {
    Box(
        Modifier.size(w, h).paintedShade(4.dp, COVER_SHAPE).clip(COVER_SHAPE).drawWithContent {
            drawContent()
            drawRect(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.22f), 0.04f to Color.Transparent,
                    0.055f to Color.White.copy(alpha = 0.14f), 0.08f to Color.Transparent,
                ),
            )
        },
    ) { content() }
}

/** [content], given its size, as the first of a stack of pages on [paper]. */
@Composable
internal fun PageStack(w: Dp, h: Dp, paper: Rgba, content: @Composable (Dp, Dp) -> Unit) {
    // A hairline edge and a soft shadow keep a dark page apart from the dark screen.
    val edge = LocalPalette.current.paperBorder.toComposeColor().copy(alpha = 0.7f)
    val lift = 3.dp
    Box(Modifier.size(w, h)) {
        Box(Modifier.offset(lift, lift).size(w - lift, h - lift).background(ColorMath.darken(paper, 0.06).toComposeColor()).border(1.dp, edge))
        Box(Modifier.size(w - lift, h - lift).paintedShade(3.dp, RectangleShape).background(paper.toComposeColor()).border(1.dp, edge)) { content(w - lift, h - lift) }
    }
}

/** The dashed outline that stands where there is no cover. */
@Composable
internal fun Dashed(w: Dp, h: Dp, content: @Composable ColumnScope.() -> Unit = {}) {
    val dim = LocalPalette.current.textDim.toComposeColor()
    Column(
        Modifier.size(w, h).drawBehind {
            drawRoundRect(
                color = dim.copy(alpha = 0.55f),
                cornerRadius = CornerRadius(3.dp.toPx()),
                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
            )
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content,
    )
}

/** [Dashed] with a plus: a tap on it adds the cover. */
@Composable
internal fun NoCover(w: Dp, h: Dp) = Dashed(w, h) {
    Icon(XnotesIcons.plus, null, tint = LocalPalette.current.textDim.toComposeColor(), modifier = Modifier.size(22.dp))
}

/** What a field of the [HeroCard] is for, above it. */
@Composable
internal fun FieldLabel(text: String, top: Dp = 0.dp) {
    Text(
        text, color = LocalPalette.current.textDim.toComposeColor(), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        modifier = Modifier.padding(top = top, bottom = 6.dp),
    )
}

/**
 * The name to type, [hint] standing in while it is empty and [error] under it. The first tap on a name
 * already there selects all of it, so typing replaces it.
 */
@Composable
internal fun NameField(value: TextFieldValue, hint: String, error: String? = null, label: String = stringResource(R.string.create_name), onChange: (TextFieldValue) -> Unit) {
    val palette = LocalPalette.current
    val focus = LocalFocusManager.current
    val shape = MaterialTheme.shapes.medium
    val style = TextStyle(color = palette.text.toComposeColor(), fontSize = 16.sp)
    // The tap itself moves the caret just after focusing, so for a moment a caret-only change keeps the whole name selected.
    var selectedOnce by remember { mutableStateOf(false) }
    var keepAllUntil by remember { mutableStateOf(0L) }
    var focused by remember { mutableStateOf(false) }
    FieldLabel(label)
    BasicTextField(
        value = value,
        onValueChange = { v ->
            val caretOnly = v.text == value.text
            onChange(if (caretOnly && android.os.SystemClock.uptimeMillis() < keepAllUntil) v.copy(selection = TextRange(0, v.text.length)) else v)
        },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(palette.accent.toComposeColor()),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        // Done only ends the typing, so the name can come first and the rest after.
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.text.isEmpty()) Text(hint, style = style.copy(color = palette.textDim.toComposeColor().copy(alpha = 0.6f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                field()
            }
        },
        modifier = Modifier.fillMaxWidth().height(48.dp).typesHere("name")
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused && !selectedOnce) {
                    selectedOnce = true
                    keepAllUntil = android.os.SystemClock.uptimeMillis() + 500
                    onChange(value.copy(selection = TextRange(0, value.text.length)))
                }
            }
            .background(panelColors().well, shape)
            .then(
                when {
                    error != null -> Modifier.border(1.dp, palette.danger.toComposeColor(), shape)
                    focused -> Modifier.border(2.dp, palette.accent.toComposeColor(), shape)
                    else -> Modifier.border(1.dp, palette.border.toComposeColor(), shape)
                },
            )
            .padding(horizontal = 14.dp),
    )
    if (error != null) Text(error, color = palette.danger.toComposeColor(), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
}

/** The cover's colours as dots, the [picked] one ringed. */
@Composable
internal fun CoverColours(picked: Rgba?, onPick: (Rgba) -> Unit) {
    FieldLabel(stringResource(R.string.create_cover_colour), top = 16.dp)
    // A dot's ring stands outside its fill, so the row starts that much earlier.
    Row(Modifier.offset(x = (-4).dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        COVER_COLORS.forEach { c -> ThemeDot(picked == c, LocalPalette.current.accent.toComposeColor(), c.toComposeColor()) { onPick(c) } }
    }
}

/** What will be made, in a line: the [main] fact and the [rest]. */
@Composable
internal fun HeroNote(main: String, rest: String) {
    val palette = LocalPalette.current
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = palette.text.toComposeColor(), fontWeight = FontWeight.Medium)) { append(main) }
            if (rest.isNotEmpty()) append(" · $rest")
        },
        color = palette.textDim.toComposeColor(), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 14.dp),
    )
}

// --- the settings' cards ---

/** One choice of a few on a card's row. */
@Composable
internal fun ChoiceRow(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    MenuRow(label) {
        Box(Modifier.width(80.dp * options.size)) { PanelSegmented(options, selected, onPick, height = 30.dp) }
    }
}

/**
 * A row for how many: stepped one at a time, or typed after a tap on the number, which selects it whole
 * so typing replaces it. What was typed is held to what [read] makes of it once the typing ends.
 */
@Composable
internal fun CountRow(label: String, value: Int, range: IntRange, read: (String) -> Int, onChange: (Int) -> Unit) {
    val palette = LocalPalette.current
    val focus = LocalFocusManager.current
    // The text while it is typed; null shows [value].
    var typed by remember { mutableStateOf<TextFieldValue?>(null) }
    var keepAllUntil by remember { mutableStateOf(0L) }
    fun step(by: Int) {
        typed = null
        focus.clearFocus()
        onChange((value + by).coerceIn(range))
    }
    MenuRow(label) {
        StepperFrame(
            stringResource(R.string.decrease), stringResource(R.string.increase), Modifier.width(160.dp),
            canLess = value > range.first, canMore = value < range.last, onLess = { step(-1) }, onMore = { step(1) },
        ) {
            BasicTextField(
                value = typed ?: TextFieldValue(value.toString()),
                onValueChange = { v ->
                    if (typed == null) return@BasicTextField
                    val caretOnly = v.text == typed?.text
                    val digits = v.text.filter { it.isDigit() }.take(4)
                    typed = when {
                        caretOnly && android.os.SystemClock.uptimeMillis() < keepAllUntil -> v.copy(selection = TextRange(0, v.text.length))
                        digits == v.text -> v
                        else -> TextFieldValue(digits, TextRange(digits.length))
                    }
                    if (!caretOnly) onChange(read(digits))
                },
                singleLine = true,
                textStyle = TextStyle(color = palette.text.toComposeColor(), fontSize = 14.sp, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(palette.accent.toComposeColor()),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.weight(1f).semantics { contentDescription = label }.typesHere(label).onFocusChanged {
                    if (it.isFocused && typed == null) {
                        val now = value.toString()
                        keepAllUntil = android.os.SystemClock.uptimeMillis() + 500
                        typed = TextFieldValue(now, TextRange(0, now.length))
                    } else if (!it.isFocused) {
                        typed = null
                    }
                },
            )
        }
    }
}

/** The app's second button, at the end of a card's row or on the desk: sunken like the choices beside it; [open] while what it opened shows. */
@Composable
internal fun RowButton(modifier: Modifier = Modifier, open: Boolean = false, enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit, content: @Composable RowScope.(ink: Color) -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    val ink = (if (!enabled) palette.disabled else if (open) palette.selectionForeground else palette.text).toComposeColor()
    Row(
        modifier.height(36.dp).clip(shape).background(if (open) palette.selectionBackground.toComposeColor() else panelColors().well)
            .border(1.dp, palette.border.toComposeColor(), shape)
            .semantics { this.selected = open }
            .clickable(enabled = enabled, role = role, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content(ink) }
}

/** Something the page holds or doesn't: outlined in the accent while it does. */
@Composable
internal fun ToggleChip(icon: ImageVector, label: String, on: Boolean, enabled: Boolean = true, onToggle: () -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    val ink = (if (on) palette.accent else palette.textDim).toComposeColor()
    Row(
        Modifier.height(40.dp).alpha(if (enabled) 1f else 0.5f).clip(shape)
            .then(if (on) Modifier.border(2.dp, ink, shape) else Modifier.background(panelColors().well))
            .toggleable(on, enabled = enabled, role = Role.Checkbox) { onToggle() }.padding(start = 12.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(18.dp))
        Text(label, color = ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal, maxLines = 1)
    }
}

/** A section's name with its [tools] at the end of the line; without a name the tools have the line. */
@Composable
internal fun SectionTools(name: String?, tools: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (name != null) {
            Text(
                name, color = LocalPalette.current.accent.toComposeColor(), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, modifier = Modifier.padding(start = 8.dp),
            )
            Spacer(Modifier.weight(1f))
        }
        tools()
    }
}

// --- the page pictures ---

private val TILE_CARD_EDGE = 12.dp

/** A page to pick by its picture. [many] when more than one may be on, which a mark at its corner says. */
internal class PageTile(
    val key: String,
    val label: String,
    val sub: String? = null,
    val on: Boolean,
    val many: Boolean = false,
    val framed: Boolean = true,
    val onRemove: (() -> Unit)? = null,
    val onClick: () -> Unit,
    val thumb: @Composable (Dp, Dp) -> Unit,
)

/** [tiles] under their [title], if they have one. */
internal class TileGroup(val title: String?, val tiles: List<PageTile>)

/** One card of [groups], [columns] pictures a row, each [aspect] as wide as it is high. A row is an item of its own, so only those in sight are drawn. Its pictures move by [slide]. */
internal fun LazyListScope.tileCard(columns: Int, aspect: Float, groups: List<TileGroup>, slide: Modifier = Modifier) {
    val shown = groups.filter { it.tiles.isNotEmpty() }
    shown.forEachIndexed { g, group ->
        val rows = group.tiles.chunked(columns)
        rows.forEachIndexed { r, row ->
            item(key = "tiles/${group.title}/${row[0].key}", contentType = "tiles") {
                TileRow(row, columns, aspect, group.title.takeIf { r == 0 }, first = g == 0 && r == 0, last = g == shown.lastIndex && r == rows.lastIndex, slide)
            }
        }
    }
}

/** Which row of [tileCard] the first tile that is on stands in, or null when none is. */
internal fun tileRowOf(columns: Int, groups: List<TileGroup>): Int? {
    var before = 0
    for (group in groups) {
        val i = group.tiles.indexOfFirst { it.on }
        if (i >= 0) return before + i / columns
        before += (group.tiles.size + columns - 1) / columns
    }
    return null
}

@Composable
private fun TileRow(row: List<PageTile>, columns: Int, aspect: Float, title: String?, first: Boolean, last: Boolean, slide: Modifier) {
    val flat = CornerSize(0.dp)
    val shape = MaterialTheme.shapes.medium.let { s ->
        s.copy(
            topStart = if (first) s.topStart else flat, topEnd = if (first) s.topEnd else flat,
            bottomStart = if (last) s.bottomStart else flat, bottomEnd = if (last) s.bottomEnd else flat,
        )
    }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(cardFill())
            .padding(start = TILE_CARD_EDGE, end = TILE_CARD_EDGE, top = if (first) 16.dp else 6.dp, bottom = if (last) 16.dp else 6.dp),
    ) {
        if (title != null) {
            Text(
                title, color = LocalPalette.current.textDim.toComposeColor(), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp, top = if (first) 0.dp else 8.dp, bottom = 8.dp),
            )
        }
        Row(Modifier.fillMaxWidth().then(slide)) {
            row.forEach { t -> key(t.key) { Tile(t, aspect, Modifier.weight(1f).padding(horizontal = 4.dp)) } }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(t: PageTile, aspect: Float, modifier: Modifier) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val edge = palette.border.toComposeColor()
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .then(
                    if (t.many) Modifier.toggleable(t.on, role = Role.Checkbox) { t.onClick() }
                    else Modifier.semantics { selected = t.on }.combinedClickable(role = Role.RadioButton, onClick = t.onClick, onLongClick = t.onRemove?.let { { menu = true } }),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The ring sits outside the picture, so the picture keeps one size and is never drawn again for a pick.
            // Its picture shows what the name under it says, so it is not read out as well.
            Box(Modifier.clearAndSetSemantics { }.fillMaxWidth().border(2.dp, if (t.on) accent else Color.Transparent, RoundedCornerShape(8.dp)).padding(5.dp)) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect)
                        .clip(RoundedCornerShape(4.dp))
                        .then(if (t.framed) Modifier.border(1.dp, edge, RoundedCornerShape(4.dp)) else Modifier),
                ) { t.thumb(maxWidth, maxHeight) }
            }
            Text(
                t.label, color = if (t.on) accent else palette.text.toComposeColor(), fontSize = 13.sp, lineHeight = 17.sp,
                fontWeight = if (t.on) FontWeight.Medium else FontWeight.Normal, textAlign = TextAlign.Center,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            if (t.sub != null) {
                Text(t.sub, color = palette.textDim.toComposeColor(), fontSize = 12.sp, lineHeight = 15.sp, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(4.dp))
        }
        // Half over the corner, on a disc of the card, so it never lies on what the page shows.
        if (t.many) {
            Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(24.dp).background(cardFill(), CircleShape), contentAlignment = Alignment.Center) { PickMark(t.on) }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            MenuItem(stringResource(R.string.remove_template), XnotesIcons.trash, danger = true, onClick = { menu = false; t.onRemove?.invoke() })
        }
    }
}

// --- cover and page designs ---

/** Book Cloth's colour parameter, which the cover's colour dots set. */
internal const val CLOTH_DYE = "cloth"

/** New notes are made at the default resolution, so lengths turn into px at it. */
internal const val CREATE_DPI = com.xnotes.core.model.PageSize.DEFAULT_DPI

/**
 * [t] drawn with [own] settings on [paper], for a page of [pageMm]. A [tile] shows the ruling plainly;
 * [keep] holds on to the picture.
 */
@Composable
internal fun TemplateSheet(t: Template?, key: String, own: TemplateSettings, paper: Rgba, pageMm: Pair<Double, Double>, w: Dp, h: Dp, keep: Boolean, tile: Boolean = keep) {
    Box(Modifier.size(w, h).background(paper.toComposeColor())) {
        if (t != null) {
            val d = TemplateDrawing.of(t, own, null, paper, CREATE_DPI)
            val spec = if (tile) {
                TemplateThumbs.spec(key, pageMm, d, thumbPx(w))
            } else {
                TemplateThumbs.Spec(key, pageMm, d.look.ink, d.look.accent, paper, d.values.numbers, d.values.colors, thumbPx(w))
            }
            val bmp = rememberTemplateThumb(t, spec, keep)
            // A picture drawn just now fades in; one drawn before shows at once.
            val shown by animateFloatAsState(if (bmp != null) 1f else 0f, tween(180), label = "thumb")
            // Cropping, not fitting: a pixel of rounding between the bitmap and its box never shows as a band.
            if (bmp != null) Image(bmp, contentDescription = templateName(t), Modifier.size(w, h), contentScale = ContentScale.Crop, alpha = shown)
        }
    }
}

/** The settings of the design in hand, over a [CreatePage] where its first card stays in view. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoxScope.CreateCustomize(layout: CreateLayout, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalOnDesk provides false) {
    val palette = LocalPalette.current
    val panel = panelColors()
    // Beside the first card on a screen lying flat; a tap elsewhere or Back puts it away.
    if (layout.split) {
        BackHandler(onBack = onClose)
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onClose() } })
        val shape = MaterialTheme.shapes.large
        val top = SCREEN_HEADER + 12.dp
        ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
            Column(
                Modifier
                    .padding(start = layout.gutter + CREATE_PANE + layout.gutter, top = top)
                    .width(PANEL_WIDTH + 24.dp)
                    .heightIn(max = layout.height - top - 16.dp)
                    .shadow(6.dp, shape)
                    .background(panel.sheet, shape)
                    .border(1.dp, palette.border.toComposeColor(), shape)
                    .clip(shape)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    } else {
        // Otherwise it rises from the bottom only as far as the first card, which stays in view above it, hardly dimmed.
        ModalBottomSheet(
            onDismissRequest = onClose,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = MaterialTheme.shapes.large.copy(bottomStart = CornerSize(0), bottomEnd = CornerSize(0)),
            containerColor = panel.sheet,
            scrimColor = Color.Black.copy(alpha = 0.12f),
            dragHandle = { BottomSheetDefaults.DragHandle(color = palette.textDim.toComposeColor().copy(alpha = 0.4f)) },
        ) {
            ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = layout.height * 0.6f)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content,
                )
            }
        }
    }
}

/** The editor's messages while a [CreatePage] is up: the main screen's snackbar would lie beneath it. */
@Composable
internal fun rememberMessages(editor: Editor): SnackbarHostState {
    val snackbar = remember { SnackbarHostState() }
    DisposableEffect(editor) {
        editor.messageHosts++
        onDispose { editor.messageHosts-- }
    }
    LaunchedEffect(editor.message) { editor.showMessage(snackbar) }
    return snackbar
}
