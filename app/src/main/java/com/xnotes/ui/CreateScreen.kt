package com.xnotes.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.xnotes.R
import com.xnotes.core.model.PageSize
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TemplateSettings
import com.xnotes.core.template.Template
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.ColorMath
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.LocalUiFamily
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.picture
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/*
 * Efnotes: the one page New notebook, New planner and New journal share, so making any of them looks
 * and works alike: a centred title with Create beside it; a card with the cover and the page as they will
 * be made; a card with the name and the cover's colour; cards of settings, a label and its choice on each
 * row; and a card of page pictures to pick from. Each screen only fills these in.
 */

/** The cover colours the web app offers. */
internal val COVER_COLORS: List<Rgba> = listOf(0x7A2A4E, 0x3D6FB6, 0x3E8E5A, 0xD9893A, 0x6A4FD8, 0x4A5160).map { Rgba.fromArgb(it or (0xFF shl 24)) }

/** How a [CreatePage] lies in its window: in two columns when [split]; [columns] page pictures in a row, each at most [picture] wide. */
internal class CreateLayout(val split: Boolean, val roomy: Boolean, val columns: Int, val picture: Dp, val gutter: Dp, val height: Dp)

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
 * last one a frame later, once that is drawn too, and only then shows it.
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
 * The page itself, inside a [TaskWindow] made in parts. The [hero] comes first, then the [pages] and the [options], or the
 * options before them with [optionsFirst]. A wide screen lying flat has a second column for the [pages], and for the
 * [options] too when those come first. A page's picture is [picture] wide, and [over] lies on top of it all.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreatePage(
    title: String,
    onClose: () -> Unit,
    action: @Composable () -> Unit,
    picture: Dp,
    list: LazyListState = rememberLazyListState(),
    optionsFirst: Boolean = false,
    over: @Composable BoxScope.(CreateLayout) -> Unit = {},
    hero: @Composable (CreateLayout) -> Unit,
    options: @Composable ColumnScope.(CreateLayout) -> Unit,
    pages: LazyListScope.(CreateLayout) -> Unit,
) {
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
    CompositionLocalProvider(LocalOnDesk provides true, LocalRoomy provides true, LocalTypingArea provides typing) {
        Surface(
            // Read before the insets' padding, a press shares the fields' root coordinates.
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (typing.fields.values.none { it.contains(down.position) }) focus.clearFocus()
                }
            }.windowInsetsPadding(WindowInsets.systemBars),
            color = LocalPalette.current.ground.toComposeColor(),
        ) {
            val laid = partsLaid()
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val split = maxWidth >= 960.dp && maxWidth > maxHeight
                val gutter = 16.dp
                val room = maxWidth - gutter * 2 - (if (split) CREATE_PANE + gutter else 0.dp) - TILE_CARD_EDGE * 2
                val layout = CreateLayout(split, maxWidth >= 560.dp, (room / (picture * 1.34f)).toInt().coerceIn(3, 8), picture, gutter, maxHeight)
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.padding(horizontal = gutter)) {
                        ScreenHeader(title, leading = { RoundPlate(XnotesIcons.close, stringResource(R.string.close_new_note), onClick = onClose) }, trailing = { action() })
                    }
                    if (split) {
                        Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = gutter), horizontalArrangement = Arrangement.spacedBy(gutter)) {
                            Column(Modifier.width(CREATE_PANE).fillMaxHeight().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                                if (laid > 1) hero(layout)
                                if (!optionsFirst && laid > 2) options(layout)
                            }
                            LazyColumn(Modifier.weight(1f).fillMaxHeight(), list, contentPadding = PaddingValues(bottom = 24.dp)) {
                                if (optionsFirst && laid > 2) item("options") { Column(Modifier.fillMaxWidth()) { options(layout) } }
                                if (laid > 3) pages(layout)
                            }
                        }
                    } else {
                        LazyColumn(
                            Modifier.weight(1f).fillMaxWidth().imePadding(), list,
                            contentPadding = PaddingValues(start = gutter, end = gutter, bottom = 24.dp),
                        ) {
                            if (laid > 1) item("hero") { hero(layout) }
                            if (optionsFirst && laid > 2) item("options") { Column(Modifier.fillMaxWidth()) { options(layout) } }
                            if (laid > 3) pages(layout)
                            if (!optionsFirst && laid > 2) item("options") { Column(Modifier.fillMaxWidth()) { options(layout) } }
                        }
                    }
                }
                over(layout)
            }
        }
    }
}

/** The room between two cards that no heading stands between. */
internal val CARD_GAP = 16.dp

// --- the first card ---

/** The first card, a stand of soft light: the [sheets] as they will be made, side by side, and what is [under] them. */
@Composable
internal fun HeroCard(under: @Composable ColumnScope.() -> Unit = {}, sheets: @Composable RowScope.() -> Unit) {
    val palette = LocalPalette.current
    val light = palette.plate.toComposeColor()
    val dusk = if (palette.isDark) lerp(light, palette.ground.toComposeColor(), 0.6f) else Color(0xFFECE8EE)
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(Brush.verticalGradient(listOf(light, dusk))).padding(top = 16.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically, content = sheets)
        under()
    }
}

/**
 * A picture on the [HeroCard], given the size its [aspect], its height to its width, leaves it in a room of [w] by [h], which stays the same whatever it is.
 * It may stand over its [label], ringed while it is the one being styled.
 */
@Composable
internal fun HeroSheet(
    w: Dp, h: Dp, aspect: Float, label: String? = null, selected: Boolean = false, corner: Dp = 9.dp, onClick: (() -> Unit)? = null, picture: @Composable (Dp, Dp) -> Unit,
) {
    Column(
        if (onClick == null) Modifier else Modifier.selectable(selected, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(w + HERO_RING * 2, h + HERO_RING * 2), contentAlignment = Alignment.Center) {
            val pw = minOf(w, h / aspect)
            Box(Modifier.ringed(selected, HERO_RING, corner)) { picture(pw, pw * aspect) }
        }
        if (label != null) PictureName(label, selected, size = 15f, top = 3.dp)
    }
}

/** The room round a picture of the [HeroCard], its ring in it. */
private val HERO_RING = 6.dp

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

/**
 * A card's row for the name to type: [label], and the name at its end, [hint] standing in while it is empty and [error]
 * under it. The first tap on a name already there selects all of it, so typing replaces it.
 */
@Composable
internal fun NameField(value: TextFieldValue, hint: String, error: String? = null, label: String = stringResource(R.string.create_name), onChange: (TextFieldValue) -> Unit) {
    val palette = LocalPalette.current
    val focus = LocalFocusManager.current
    val style = TextStyle(fontFamily = LocalUiFamily.current, color = palette.text.toComposeColor(), fontSize = ROW_TEXT, textAlign = TextAlign.End)
    // The tap itself moves the caret just after focusing, so for a moment a caret-only change keeps the whole name selected.
    var selectedOnce by remember { mutableStateOf(false) }
    var keepAllUntil by remember { mutableStateOf(0L) }
    Column(Modifier.typesHere("name")) {
        Row(Modifier.fillMaxWidth().heightIn(min = lineMin()).padding(horizontal = lineIn()), verticalAlignment = Alignment.CenterVertically) {
            PanelText(label, Modifier.padding(end = 14.dp))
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
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        if (value.text.isEmpty()) PanelText(hint, color = palette.textDim.toComposeColor())
                        field()
                    }
                },
                modifier = Modifier.weight(1f).semantics { contentDescription = label }.padding(vertical = 12.dp)
                    .onFocusChanged {
                        if (it.isFocused && !selectedOnce) {
                            selectedOnce = true
                            keepAllUntil = android.os.SystemClock.uptimeMillis() + 500
                            onChange(value.copy(selection = TextRange(0, value.text.length)))
                        }
                    },
            )
            if (value.text.isNotEmpty()) ClearMark { onChange(TextFieldValue("")) }
        }
        if (error != null) PanelText(
            error, Modifier.fillMaxWidth().padding(start = lineIn(), end = lineIn(), bottom = 10.dp), size = 13f, color = palette.danger.toComposeColor(), align = TextAlign.End, maxLines = 2,
        )
    }
}

/** The colours a cover may have, [picked] ringed; with [any] the last dot opens every other. */
@Composable
internal fun CoverColours(picked: Rgba?, label: String = stringResource(R.string.create_cover_colour), any: Boolean = false, enabled: Boolean = true, onPick: (Rgba) -> Unit) =
    ColourRow(label, COVER_COLORS, picked, any, enabled) { c -> c?.let(onPick) }

/** A row of [colours] after its [label], [picked] ringed; null among them is the theme's own, or with [bare] none at all, and with [any] the last dot opens every other. [names] are said for them instead of their hues. */
@Composable
internal fun ColourRow(label: String, colours: List<Rgba?>, picked: Rgba?, any: Boolean = false, enabled: Boolean = true, bare: Boolean = false, names: List<String>? = null, dot: Dp = 28.dp, onPick: (Rgba?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = lineMin()).padding(start = lineIn(), end = lineIn() - 8.dp), verticalAlignment = Alignment.CenterVertically) {
        PanelText(label, Modifier.padding(end = 14.dp))
        Row(Modifier.weight(1f).selectableGroup(), Arrangement.End, Alignment.CenterVertically) {
            @Composable
            fun place(name: String, on: Boolean, onClick: () -> Unit, dot: @Composable () -> Unit) = Box(
                Modifier.weight(1f, fill = false).widthIn(max = 44.dp).fillMaxWidth().height(44.dp).semantics { contentDescription = name }
                    .selectable(on, remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.RadioButton, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) { dot() }
            colours.forEachIndexed { i, c ->
                val name = names?.get(i) ?: if (c != null) colourWord(c) else stringResource(if (bare) R.string.none else R.string.theme_colour)
                place(name, picked == c, { onPick(c) }) { if (c == null && bare) NoDot(picked == null, dot) else ColourDot(folderTint(c), picked == c, dot) }
            }
            if (any) {
                val own = picked?.takeIf { it !in colours }
                place(stringResource(R.string.another_colour), own != null, { picking = true }) {
                    RainbowDot(own?.toComposeColor())
                    if (picking) CompositionLocalProvider(LocalEyedropper provides false) { ColorPickerPopup(picked, emptyList(), { picking = false }, onPick) }
                }
            }
        }
    }
}

// --- the settings' cards ---

/** One choice of a few on a card's row. */
@Composable
internal fun ChoiceRow(label: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    MenuRow(label) {
        Box(Modifier.width(if (options.size == 2) 190.dp else 90.dp * options.size)) { PanelSegmented(options, selected, onPick) }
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
            stringResource(R.string.decrease), stringResource(R.string.increase), Modifier.width(184.dp),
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
                textStyle = TextStyle(fontFamily = LocalUiFamily.current, color = (if (typed == null) palette.textDim else palette.text).toComposeColor(), fontSize = ROW_TEXT, textAlign = TextAlign.End),
                cursorBrush = SolidColor(palette.accent.toComposeColor()),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.weight(1f).semantics { contentDescription = label }.typesHere(label).padding(vertical = 8.dp).onFocusChanged {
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

/** A small button at the end of a card's row or on a window's ground; [open] while what it opened shows. */
@Composable
internal fun RowButton(modifier: Modifier = Modifier, open: Boolean = false, enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit, content: @Composable RowScope.(ink: Color) -> Unit) {
    val palette = LocalPalette.current
    val ink = if (!enabled) palette.textFaint.toComposeColor() else chosenInk(open)
    Row(
        modifier.height(36.dp).clip(MaterialTheme.shapes.small).background(if (open) chosenWash(true) else palette.fill.toComposeColor())
            .semantics { this.selected = open }
            .clickable(enabled = enabled, role = role, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content(ink) }
}

/** A section's name with its [tools] at the end of the line. */
@Composable
internal fun SectionTools(name: String, tools: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        PanelText(name, Modifier.padding(start = ROW_IN).weight(1f), size = 15f, color = LocalPalette.current.textDim.toComposeColor(), weight = FontWeight.SemiBold)
        tools()
    }
}

// --- the page pictures ---

internal val TILE_CARD_EDGE = 8.dp

/** A page to pick by its picture. [many] when more than one may be on, which a mark at its corner says. */
internal class PageTile(
    val key: String,
    val label: String,
    val sub: String? = null,
    val on: Boolean,
    val many: Boolean = false,
    val framed: Boolean = true,
    val cover: Boolean = false,
    val onRemove: (() -> Unit)? = null,
    val onClick: () -> Unit,
    val thumb: @Composable (Dp, Dp) -> Unit,
)

/** [tiles] under their [title], if they have one. */
internal class TileGroup(val title: String?, val tiles: List<PageTile>)

/**
 * One card of [groups], the pictures in [layout]'s columns, or in as many as there are of them with [whole], each [aspect] as wide as it is high. [foot] is
 * the card's last row. A row is an item of its own, so only those in sight are drawn.
 */
internal fun LazyListScope.tileCard(layout: CreateLayout, aspect: Float, groups: List<TileGroup>, whole: Boolean = false, foot: (@Composable () -> Unit)? = null) {
    val shown = groups.filter { it.tiles.isNotEmpty() }
    val columns = if (whole && layout.roomy) shown.maxOfOrNull { it.tiles.size } ?: 1 else layout.columns
    shown.forEachIndexed { g, group ->
        val rows = group.tiles.chunked(columns)
        rows.forEachIndexed { r, row ->
            item(key = "tiles/${group.title}/${row[0].key}", contentType = "tiles") {
                TileRow(row, columns, layout.picture, aspect, group.title.takeIf { r == 0 }, first = g == 0 && r == 0, last = foot == null && g == shown.lastIndex && r == rows.lastIndex)
            }
        }
    }
    if (foot != null) item(key = "tiles/foot") {
        Box(Modifier.fillMaxWidth().clip(tileShape(first = shown.isEmpty(), last = true)).background(cardFill()).padding(bottom = 8.dp), contentAlignment = Alignment.Center) { foot() }
    }
}

/** A card of a few [tiles] and no more, [columns] to a row, all laid at once. */
@Composable
internal fun TileRows(tiles: List<PageTile>, columns: Int, picture: Dp, aspect: Float) = Column(Modifier.fillMaxWidth()) {
    val rows = tiles.chunked(columns)
    rows.forEachIndexed { r, row -> TileRow(row, columns, picture, aspect, null, first = r == 0, last = r == rows.lastIndex) }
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

/** The corners of a card's piece: round where it is the card's [first] or [last]. */
@Composable
internal fun tileShape(first: Boolean, last: Boolean): CornerBasedShape {
    val flat = CornerSize(0.dp)
    return MaterialTheme.shapes.medium.let { s ->
        s.copy(
            topStart = if (first) s.topStart else flat, topEnd = if (first) s.topEnd else flat,
            bottomStart = if (last) s.bottomStart else flat, bottomEnd = if (last) s.bottomEnd else flat,
        )
    }
}

@Composable
private fun TileRow(row: List<PageTile>, columns: Int, picture: Dp, aspect: Float, title: String?, first: Boolean, last: Boolean) {
    Column(
        Modifier.fillMaxWidth().clip(tileShape(first, last)).background(cardFill())
            .padding(start = TILE_CARD_EDGE, end = TILE_CARD_EDGE, top = if (first) 12.dp else 4.dp, bottom = if (last) 14.dp else 4.dp),
    ) {
        if (title != null) PanelLabel(title, Modifier.padding(start = 12.dp, top = if (first) 2.dp else 10.dp, bottom = 8.dp))
        Row(Modifier.fillMaxWidth(), if (columns < 4) Arrangement.Center else Arrangement.Start) {
            // A few pictures alone in a wide card stand together in its middle.
            row.forEach { t -> key(t.key) { Tile(t, picture, aspect, if (columns < 4) Modifier.weight(1f, fill = false).widthIn(max = picture * 1.6f) else Modifier.weight(1f)) } }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The room round a tile's picture, its ring in it. */
private val TILE_RING = 6.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(t: PageTile, picture: Dp, aspect: Float, modifier: Modifier) {
    val palette = LocalPalette.current
    val edge = palette.border.toComposeColor()
    val shape = if (t.cover) COVER_SHAPE else RoundedCornerShape(3.dp)
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        val still = remember { MutableInteractionSource() }
        Column(
            Modifier.fillMaxWidth().then(
                if (t.many) Modifier.toggleable(t.on, still, indication = null, role = Role.Checkbox) { t.onClick() }
                else Modifier.semantics { selected = t.on }
                    .combinedClickable(still, indication = null, role = Role.RadioButton, onClick = t.onClick, onLongClick = t.onRemove?.let { { menu = true } }),
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The ring sits outside the picture, so the picture keeps one size and is never drawn again for a pick.
            // Its picture shows what the name under it says, so it is not read out as well.
            Box(Modifier.clearAndSetSemantics { }.widthIn(max = (if (aspect > 1f) picture * 1.25f else picture) + TILE_RING * 2).ringed(t.on && !t.many, TILE_RING, if (t.cover) 9.dp else 8.dp)) {
                BoxWithConstraints(
                    Modifier.fillMaxWidth().aspectRatio(aspect)
                        .then(if (t.framed) Modifier.paintedShade(1.5.dp, shape).clip(shape).border(Dp.Hairline, edge, shape) else Modifier)
                        .then(if (t.many && !t.on) Modifier.alpha(0.72f) else Modifier),
                ) { t.thumb(maxWidth, maxHeight) }
                if (t.many) Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).size(27.dp).background(Color.White.copy(alpha = if (t.on) 1f else 0.75f), CircleShape), contentAlignment = Alignment.Center) { PickMark(t.on) }
            }
            PictureName(t.label, t.on && !t.many, top = 2.dp)
            if (t.sub != null) PanelText(t.sub, size = 13f, color = palette.textDim.toComposeColor())
            Spacer(Modifier.height(6.dp))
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
            // Cropping, not fitting: a pixel of rounding between the bitmap and its box never shows as a band.
            if (bmp != null) Image(bmp, contentDescription = templateName(t), Modifier.size(w, h), contentScale = ContentScale.Crop)
        }
    }
}

/** The settings of the design in hand, over a [CreatePage] where its first card stays in view. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoxScope.CreateCustomize(layout: CreateLayout, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalOnDesk provides false, LocalOnGreySheet provides true) {
    val ground = LocalPalette.current.ground.toComposeColor()
    // Beside the first card on a screen lying flat; a tap elsewhere or Back puts it away.
    if (layout.split) {
        BackHandler(onBack = onClose)
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onClose() } })
        val shape = MaterialTheme.shapes.extraLarge
        ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
            Column(
                Modifier
                    .padding(start = layout.gutter + CREATE_PANE + layout.gutter, top = SCREEN_HEADER)
                    .width(CREATE_PANE)
                    .heightIn(max = layout.height - SCREEN_HEADER - 16.dp)
                    .floats(shape)
                    .clip(shape)
                    .background(ground)
                    .solid()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    } else {
        // Otherwise it rises from the bottom only as far as the first card, which stays in view above it, hardly dimmed.
        ModalBottomSheet(
            onDismissRequest = onClose,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0), bottomEnd = CornerSize(0)),
            containerColor = ground,
            scrimColor = Color.Black.copy(alpha = 0.12f),
            dragHandle = null,
        ) {
            ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.3.em)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = layout.height * 0.6f)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

/** What the [CreateCustomize] sheet sets, in its middle, and after it the way back to how it was, once there is one. */
@Composable
internal fun CustomizeTitle(title: String, onReset: (() -> Unit)?) = Box(Modifier.fillMaxWidth().height(48.dp)) {
    PanelText(title, Modifier.align(Alignment.Center).padding(horizontal = 84.dp), weight = FontWeight.SemiBold)
    if (onReset != null) AccentWord(stringResource(R.string.reset), Modifier.align(Alignment.CenterEnd), onClick = onReset)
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
