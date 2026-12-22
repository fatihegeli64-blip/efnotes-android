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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/*
 * Efnotes: the frame every screen shares, so no page brings a header, a button or a coloured row of
 * its own. Pages of Home (the library, Trash, Cloud, Settings, About) wear a [ScreenHeader], and so do
 * the ones that make a notebook, planner or journal ([CreatePage]) and a sticker's ([TaskScreen]). A
 * control sits in the well with a hairline round it: [RowButton], a picker, a stepper or a field.
 *
 * The app's text comes in these sizes: 22 a screen's title, 18 a page's, 16 a dialog's, 15 a field or
 * a list to move by, 14 a row, 13 what goes under or beside one, 12 a caption, 11 the smallest print.
 */

/** Height of a home page's header; the library's is the same. */
internal val SCREEN_HEADER = EXPLORER_HEADER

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

/** The button before a header's title: the menu, Back or Close. On the desk it stands on a white circle unless [backing] draws another. */
@Composable
internal fun HeaderButton(
    icon: ImageVector,
    label: String,
    backing: Modifier = if (LocalOnDesk.current) Modifier.background(cardFill(), CircleShape) else Modifier,
    onClick: () -> Unit,
) {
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

/** A header's button: filled with the accent, or, [quiet], sunken as every second button is. [busy] turns its icon into a spinner. */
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
    val sunken = quiet || !live
    val shape = MaterialTheme.shapes.medium
    val ink = (if (!live) palette.disabled else if (quiet) palette.text else palette.onAccent).toComposeColor()
    Row(
        modifier.height(40.dp).clip(shape)
            .then(if (sunken) Modifier.background(panelColors().well).border(1.dp, palette.border.toComposeColor(), shape) else Modifier.background(palette.accent.toComposeColor()))
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = ink, strokeWidth = 2.dp)
        else if (icon != null) Icon(icon, null, tint = if (quiet && live) palette.accent.toComposeColor() else ink, modifier = Modifier.size(18.dp))
        Text(label, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** A task's window: the whole screen, the system bars hidden when the app hides them. */
@Composable
internal fun TaskWindow(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        MatchActivityWindow()
        content()
    }
}

/** A [TaskWindow] on the desk, under the header every such window has: Back, its [title] in the middle, its [actions]. */
@Composable
internal fun TaskScreen(
    title: String,
    onDismiss: () -> Unit,
    closeEnabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.(gutter: Dp) -> Unit,
) {
    TaskWindow(onDismiss) {
        CompositionLocalProvider(LocalOnDesk provides true) {
            Surface(Modifier.fillMaxSize(), color = LocalPalette.current.desk.toComposeColor()) {
                BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                    val gutter = if (maxWidth >= 600.dp) 24.dp else 16.dp
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.padding(start = gutter - 4.dp, end = gutter, top = 4.dp)) {
                            ScreenHeader(
                                title,
                                leading = { HeaderButton(XnotesIcons.prev, stringResource(R.string.cancel)) { if (closeEnabled) onDismiss() } },
                                trailing = { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = actions) },
                            )
                        }
                        content(gutter)
                    }
                }
            }
        }
    }
}

/** The box every search is typed in: a magnifier, then [content]; ringed in the accent while it is [active]. */
@Composable
internal fun SearchBox(active: Boolean, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier.fillMaxWidth().height(44.dp).clip(shape).background(cardFill())
            .border(1.5.dp, if (active) palette.accent.toComposeColor() else Color.Transparent, shape)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(XnotesIcons.search, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        content()
    }
}

/** A percentage as the language writes it. */
@Composable
internal fun percentText(n: Int): String = stringResource(R.string.pref_percent, n)

/** The round mark at a card's corner: ticked in the accent while the card is chosen. */
@Composable
internal fun PickMark(on: Boolean, size: Dp = 20.dp) {
    val palette = LocalPalette.current
    Box(
        Modifier.size(size).clip(CircleShape)
            .then(if (on) Modifier.background(palette.accent.toComposeColor()) else Modifier.border(1.5.dp, palette.textDim.toComposeColor().copy(alpha = 0.55f), CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(XnotesIcons.check, null, tint = palette.onAccent.toComposeColor(), modifier = Modifier.size(size * 0.65f)) }
}

/** A tool over its name, one of a row of equal tiles; the one in hand is filled. */
@Composable
internal fun ToolChoice(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val ink = (if (!enabled) palette.disabled else if (selected) palette.selectionForeground else palette.text).toComposeColor()
    Column(
        modifier.height(60.dp).clip(MaterialTheme.shapes.medium)
            .background(if (selected) palette.selectionBackground.toComposeColor() else panelColors().well)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(20.dp))
        Text(label, color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
