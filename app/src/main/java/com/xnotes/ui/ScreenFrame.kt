package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.fill
import com.xnotes.ui.theme.ground
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.flow.first

/*
 * Efnotes: the frame every screen shares, so no page brings a header, a button or a coloured row of
 * its own. The windows over the library (Settings, Trash, About: [FloatWindow]), the ones that
 * make a notebook, planner or journal ([CreatePage]) and a sticker's ([TaskScreen]) all wear a [ScreenHeader].
 * Its buttons are [HeaderButton]s and a [BarButton]; a control further down is in Controls.kt.
 *
 * The app's text comes in these sizes: 34 the library's name, 28 the settings', 17 a title, a row and a button,
 * 15 a caption over a card, 14 a segment or the name under a picture, 13 what goes under a row, 11 the smallest print.
 */

/** Height of a home page's header; the library's is the same. */
internal val SCREEN_HEADER = WINDOW_BAR

/** Whether what is drawn lies straight on the desk rather than on a sheet, which cards must stand apart from. */
internal val LocalOnDesk = staticCompositionLocalOf { false }

/** The fill of a card: white on the light desk, the panels' own card on a sheet. */
@Composable
internal fun cardFill(): Color {
    val palette = LocalPalette.current
    return if (LocalOnDesk.current) palette.plate.toComposeColor() else panelColors().card
}

/** The grey of a list's icons, whatever the theme colour. */
@Composable
internal fun navInk(): Color = if (LocalPalette.current.isDark) Color(0xFFE6E1E8) else Color(0xFF3A3A3E)

/** A window's name, or a page's. */
@Composable
internal fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, color = LocalPalette.current.text.toComposeColor(),
        fontSize = ROW_TEXT, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** The round button before a header's title: Back or Close. */
@Composable
internal fun HeaderButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) = RoundPlate(icon, label, modifier, onClick = onClick)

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

/** A header's button: filled with the accent as the way ahead, or, [quiet], white with its word. [busy] turns into a spinner. */
@Composable
internal fun BarButton(
    label: String,
    modifier: Modifier = Modifier,
    quiet: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val live = enabled || busy
    val shape = MaterialTheme.shapes.medium
    val fill = (if (quiet || !live) palette.plate else palette.accent).toComposeColor()
    val ink = (if (!live) palette.textFaint else if (danger) palette.danger else if (quiet) palette.text else palette.onAccent).toComposeColor()
    Box(
        modifier.height(44.dp).softLift(shape).clip(shape).background(fill)
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        // The word keeps its room while the spinner turns, so the button never changes its width.
        Text(label, Modifier.alpha(if (busy) 0f else 1f), color = ink, fontSize = ROW_TEXT, letterSpacing = 0.sp, fontWeight = if (quiet) FontWeight.Medium else FontWeight.SemiBold, maxLines = 1)
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = ink, strokeWidth = 2.dp)
    }
}

/** A [TaskWindow] on the desk, under the header every such window has: its ✕, its [title] in the middle, its [actions]. */
@Composable
internal fun TaskScreen(
    title: String,
    onDismiss: () -> Unit,
    closeEnabled: Boolean = true,
    closeBeside: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.(gutter: Dp) -> Unit,
) {
    TaskWindow(onDismiss, closeEnabled = closeEnabled, closeBeside = closeBeside) { close ->
        CompositionLocalProvider(LocalOnDesk provides true, LocalRoomy provides true) {
            Surface(Modifier.fillMaxSize(), color = LocalPalette.current.ground.toComposeColor()) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                    val gutter = 16.dp
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.padding(horizontal = gutter)) {
                            ScreenHeader(
                                title,
                                leading = { WindowClose(close) },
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

/** The box every search is typed in: a magnifier, then [content]. [lifted], it is a white capsule on the library's own ground. */
@Composable
internal fun SearchBox(modifier: Modifier = Modifier, lifted: Boolean = false, height: Dp = 44.dp, content: @Composable RowScope.() -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier.fillMaxWidth().height(height).then(if (lifted) Modifier.softLift(shape) else Modifier).clip(shape)
            .background((if (lifted) palette.plate else palette.fill).toComposeColor())
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(XnotesIcons.search, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        content()
    }
}

/** A percentage as the language writes it. */
@Composable
internal fun percentText(n: Int): String = stringResource(R.string.pref_percent, n)

/** The round mark at a card's corner: ticked in the accent while the card is chosen. */
@Composable
internal fun PickMark(on: Boolean, size: Dp = 24.dp) = RoundCheck(on, size = size)
