package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: the frame every screen shares, so no page brings a header, a button or a coloured row of
 * its own. Pages of Home (the library, Trash, Cloud, Settings, About) wear a [ScreenHeader]; a task
 * that fills the screen (a new note, planner or sticker) wears a [TaskBar].
 *
 * The app's text comes in these sizes: 22 a screen's title, 18 a page's, 16 a dialog's, 15 a field or
 * a list to move by, 14 a row, 13 what goes under or beside one, 12 a caption, 11 the smallest print.
 */

/** Height of a home page's header; the library's is the same. */
internal val SCREEN_HEADER = EXPLORER_HEADER

/** Height of the bar over a task that fills the screen. */
internal val TASK_BAR = 72.dp

/** A narrower screen than this gives a [TaskBar] smaller type and margins. */
internal val TASK_WIDE = 720.dp

/** Whether what is drawn lies straight on the desk rather than on a sheet, which cards must stand apart from. */
internal val LocalOnDesk = staticCompositionLocalOf { false }

/** The fill of a card: white on the light desk, the panels' own card on a sheet. */
@Composable
internal fun cardFill(): Color {
    val palette = LocalPalette.current
    return if (LocalOnDesk.current && !palette.isDark) palette.menuBg.toComposeColor() else panelColors().card
}

/** The grey of a list's icons, whatever the theme colour. */
@Composable
internal fun navInk(): Color = if (LocalPalette.current.isDark) Color(0xFFC4C7CE) else Color(0xFF5C606A)

/** A screen's name. */
@Composable
internal fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, color = LocalPalette.current.text.toComposeColor(),
        fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** The button before a header's title: the menu, Back or Close. [backing] draws under its circle. */
@Composable
internal fun HeaderButton(icon: ImageVector, label: String, backing: Modifier = Modifier, onClick: () -> Unit) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Tooltip(label) {
            Box(
                Modifier.size(40.dp).then(backing).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, label, tint = LocalPalette.current.text.toComposeColor(), modifier = Modifier.size(24.dp)) }
        }
    }
}

/**
 * A home page's header: [title] in the middle of the screen, as the library's is, sliding aside when
 * [leading] or [trailing] needs the room and stepping out when they leave none. [beside] follows it.
 */
@Composable
internal fun ScreenHeader(
    title: String,
    leading: (@Composable () -> Unit)? = null,
    beside: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Layout(
        content = {
            Box { leading?.invoke() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle(title, Modifier.weight(1f, fill = false))
                beside?.invoke()
            }
            Row(verticalAlignment = Alignment.CenterVertically) { trailing?.invoke(this) }
        },
        modifier = Modifier.fillMaxWidth().height(SCREEN_HEADER),
    ) { parts, c ->
        val gap = 8.dp.roundToPx()
        val start = parts[0].measure(c.copy(minWidth = 0, minHeight = 0))
        val end = parts[2].measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = (c.maxWidth - start.width).coerceAtLeast(0)))
        val room = (c.maxWidth - start.width - end.width - 2 * gap).coerceAtLeast(0)
        val name = parts[1].measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = room))
        layout(c.maxWidth, c.maxHeight) {
            fun mid(h: Int) = (c.maxHeight - h) / 2
            start.placeRelative(0, mid(start.height))
            end.placeRelative(c.maxWidth - end.width, mid(end.height))
            if (room >= 72.dp.roundToPx()) {
                val first = start.width + gap
                val last = (c.maxWidth - end.width - gap - name.width).coerceAtLeast(first)
                name.placeRelative(((c.maxWidth - name.width) / 2).coerceIn(first, last), mid(name.height))
            }
        }
    }
}

/** A header's button: filled with the accent, or, [quiet], with a card's fill. [busy] turns its icon into a spinner. */
@Composable
internal fun BarButton(
    label: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    quiet: Boolean = false,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val live = enabled || busy
    val fill = if (quiet || !live) cardFill() else palette.accent.toComposeColor()
    val ink = (if (!live) palette.disabled else if (quiet) palette.text else palette.onAccent).toComposeColor()
    Row(
        modifier.height(40.dp).clip(MaterialTheme.shapes.medium).background(fill)
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = ink, strokeWidth = 2.dp)
        else if (icon != null) Icon(icon, null, tint = if (quiet && live) palette.accent.toComposeColor() else ink, modifier = Modifier.size(18.dp))
        Text(label, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** A task's window: the whole screen on a sheet, the system bars hidden when the app hides them. */
@Composable
internal fun TaskScreen(onDismiss: () -> Unit, content: @Composable ColumnScope.(wide: Boolean) -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        MatchActivityWindow()
        CompositionLocalProvider(LocalOnDesk provides false) {
            Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), color = panelColors().sheet) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val wide = maxWidth >= TASK_WIDE
                    Column(Modifier.fillMaxSize()) { content(wide) }
                }
            }
        }
    }
}

/** The bar over a task that fills the screen: the way out, what is being made ([name]), and its [actions]. */
@Composable
internal fun TaskBar(
    wide: Boolean,
    closeLabel: String,
    onClose: () -> Unit,
    closeEnabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    name: @Composable ColumnScope.() -> Unit,
) {
    // A task lies on a sheet of its own, even when a page of the desk opened it.
    CompositionLocalProvider(LocalOnDesk provides false) { Row(
        Modifier.fillMaxWidth().height(TASK_BAR).padding(start = if (wide) 16.dp else 12.dp, end = if (wide) 24.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (wide) 16.dp else 10.dp),
    ) {
        RoundButton(XnotesIcons.prev, closeLabel, 40.dp, enabled = closeEnabled, onClick = onClose)
        Column(Modifier.weight(1f), content = name)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
    } }
}

/** The type of a [TaskBar]'s name. */
@Composable
internal fun taskNameStyle(wide: Boolean) = TextStyle(color = LocalPalette.current.text.toComposeColor(), fontSize = if (wide) 22.sp else 18.sp)

/** The line under a [TaskBar]'s name: what is being made. */
@Composable
internal fun TaskKind(text: String) {
    Text(text, color = LocalPalette.current.textDim.toComposeColor(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** A [TaskBar]'s name to type, [hint] standing in while it is empty, over the [kind] of thing being made. */
@Composable
internal fun TaskName(value: String, hint: String, kind: String, wide: Boolean, onChange: (String) -> Unit) {
    val palette = LocalPalette.current
    val focus = LocalFocusManager.current
    val style = taskNameStyle(wide)
    BasicTextField(
        value, onChange, singleLine = true, textStyle = style, cursorBrush = SolidColor(palette.accent.toComposeColor()),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        decorationBox = { field ->
            Box {
                if (value.isEmpty()) Text(hint, style = style.copy(color = palette.textDim.toComposeColor().copy(alpha = 0.5f)), maxLines = 1)
                field()
            }
        },
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(vertical = 4.dp),
    )
    TaskKind(kind)
}

/** The soft colours an icon's tile comes in; a tile keeps its hue in the dark and drops the glare. */
internal enum class TileTone(tile: Long, ink: Long) {
    MINT(0xFFDDF3E8, 0xFF2E8B57),
    ROSE(0xFFF8DDE6, 0xFF9C2F5A),
    BLUE(0xFFDDE7F8, 0xFF2F5A9C),
    AMBER(0xFFFBEBCB, 0xFF9C6A1E),
    LEAF(0xFFDDF3DD, 0xFF3C8A3C),
    VIOLET(0xFFE8E2F6, 0xFF5B47A6),
    TEAL(0xFFDDF0F3, 0xFF2A7C8A),
    GREY(0xFFEDEFF3, 0xFF5A6472),
    ;

    private val tile = Color(tile)
    private val ink = Color(ink)

    fun fill(dark: Boolean) = if (dark) lerp(ink, Color.White, 0.25f).copy(alpha = 0.26f) else tile
    fun mark(dark: Boolean) = if (dark) lerp(ink, Color.White, 0.55f) else ink
}

/** An icon on a soft coloured tile. */
@Composable
internal fun ToneTile(icon: ImageVector, tone: TileTone, size: Dp = 28.dp) {
    val dark = LocalPalette.current.isDark
    Box(Modifier.size(size).clip(MaterialTheme.shapes.small).background(tone.fill(dark)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tone.mark(dark), modifier = Modifier.size(size * 0.57f))
    }
}

/** A menu row led by a [ToneTile]; [more] marks one that opens further rows. */
@Composable
internal fun ToneMenuItem(label: String, icon: ImageVector, tone: TileTone, more: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        onClick = onClick,
        leadingIcon = { ToneTile(icon, tone) },
        trailingIcon = if (more) ({ Icon(XnotesIcons.next, contentDescription = null, modifier = Modifier.size(16.dp)) }) else null,
    )
}

/** The round mark at a card's corner: ticked in the accent while the card is chosen. */
@Composable
internal fun PickMark(on: Boolean) {
    val palette = LocalPalette.current
    Box(
        Modifier.size(20.dp).clip(CircleShape)
            .then(if (on) Modifier.background(palette.accent.toComposeColor()) else Modifier.border(1.5.dp, palette.textDim.toComposeColor().copy(alpha = 0.55f), CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(XnotesIcons.check, null, tint = palette.onAccent.toComposeColor(), modifier = Modifier.size(13.dp)) }
}

/** A tool over its name, one of a row of equal tiles; the one in hand is filled. */
@Composable
internal fun ToolChoice(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val ink = (if (!enabled) palette.disabled else if (selected) palette.selectionForeground else palette.text).toComposeColor()
    Column(
        modifier.height(60.dp).clip(MaterialTheme.shapes.medium)
            .background(if (selected) palette.selectionBackground.toComposeColor() else panelColors().card)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
        Text(label, color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
