package com.xnotes.ui

import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.tools.Tool
import com.xnotes.platform.DeskPictures
import com.xnotes.platform.picture
import com.xnotes.platform.smallPicture
import com.xnotes.settings.Desk
import com.xnotes.settings.Preferences
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.Palette
import com.xnotes.ui.theme.bookCover
import com.xnotes.ui.theme.deskLayers
import com.xnotes.ui.theme.deskLight
import com.xnotes.ui.theme.deskPart
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Efnotes: the desks as the settings show them: the writing screen in small over the page, and a tile
 * for each surface a book can lie on.
 */

/** Has the pictures of the appearance page read ahead of it: the tiles', the pens', and the desk [desk] whole. */
internal fun readDeskPictures(context: Context, desk: Desk) {
    val small = Desk.entries.mapNotNull { it.smallPicture } + LOOK_PENS.mapNotNull { PEN_IMAGES[it]?.res }
    for (id in small + R.drawable.desk_book_small + R.drawable.desk_book + listOfNotNull(desk.picture)) DeskPictures.fetch(context, id) {}
}

/** The pictures [ids], each null until it has been read away from the main thread. */
@Composable
internal fun picturesOf(ids: List<Int>): List<ImageBitmap?> {
    val context = LocalContext.current
    var pictures by remember(ids) { mutableStateOf(ids.map { DeskPictures.ready(it)?.asImageBitmap() }) }
    LaunchedEffect(ids) { if (null in pictures) pictures = ids.map { DeskPictures.await(context, it)?.asImageBitmap() } }
    return pictures
}

/** The surface of [desk] over this whole area, in the light it has under a book; its washes, or its plain colour, without its [picture]. */
private fun DrawScope.drawSurface(palette: Palette, desk: Desk, picture: ImageBitmap?) {
    if (picture == null) return drawEfnotesDesk(palette.deskLayers(desk))
    val to = IntSize(size.width.roundToInt(), size.height.roundToInt())
    val (w, h) = deskPart(picture.width, picture.height, to.width, to.height)
    val light = palette.deskLight(desk).toFloat()
    drawImage(
        picture, srcSize = IntSize(w, h), dstSize = to,
        colorFilter = if (light < 1f) ColorFilter.lighting(Color(light, light, light), Color.Black) else null,
    )
}

/** The planner lying open in the middle, [top] down and [width] across: its shade in [rings], its cover in the theme's colour, its [pages]. */
private fun DrawScope.drawOpenBook(palette: Palette, pages: ImageBitmap?, width: Float, top: Float, rings: Int) {
    val book = Size(width, width * BOOK_HIGH)
    val at = Offset((size.width - width) / 2f, top)
    val round = width * 0.014f
    val reach = width * 0.072f
    // As a painted shade: laid one over the other, each a little smaller, they fade out with no step to be seen.
    for (i in 0 until rings) {
        val out = reach * (1f - sqrt((i + 0.5f) / rings))
        drawRoundRect(
            Color.Black.copy(alpha = BOOK_SHADE / rings), Offset(at.x - out, at.y - out + width * 0.016f),
            Size(book.width + out * 2, book.height + out * 2), CornerRadius(round + out),
        )
    }
    drawRoundRect(palette.bookCover.toComposeColor(), at, book, CornerRadius(round))
    if (pages != null) drawImage(pages, dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()), dstSize = IntSize(book.width.roundToInt(), book.height.roundToInt()))
}

/** How high the open book is for its width, and how dark its shade is where it is darkest. */
private const val BOOK_HIGH = 385f / 480f
private const val BOOK_SHADE = 0.147f

/** The surface of [desk] over this whole area; another one fades in once it is ready. */
@Composable
private fun DeskSurface(desk: Desk, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val palette = LocalPalette.current
    val id = desk.picture
    var shown by remember { mutableStateOf(desk to id?.let { DeskPictures.ready(it) }?.asImageBitmap()) }
    LaunchedEffect(desk) {
        if (shown.first != desk || (id != null && shown.second == null)) shown = desk to id?.let { DeskPictures.await(context, it) }?.asImageBitmap()
    }
    Crossfade(shown, modifier, animationSpec = Motion.medium(), label = "desk") { (at, picture) ->
        Box(Modifier.fillMaxSize().drawBehind { drawSurface(palette, at, picture) })
    }
}

/** The writing screen as [p] has it, in small: the desk, the bar and an open book. */
@Composable
internal fun LookPreview(p: Preferences) {
    val narrow = LocalPrefNarrow.current
    val palette = LocalPalette.current
    val (pages) = picturesOf(LOOK_BOOK)
    // A picture of the screen: nothing in it can be pressed, so nothing in it is read out.
    Box(Modifier.fillMaxWidth().height(if (narrow) 194.dp else 190.dp).clip(MaterialTheme.shapes.large).clearAndSetSemantics {}) {
        DeskSurface(p.deskStyle, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().drawBehind { drawOpenBook(palette, pages, 158.dp.toPx(), 55.dp.toPx(), rings = 14) })
        Later(1, 60.dp) { LookBar(p, Modifier.align(Alignment.TopCenter).padding(top = 10.dp)) }
    }
}

private val LOOK_BOOK = listOf(R.drawable.desk_book)

/**
 * Room [height] high whose [content] is set up [frames] frames after the page it is on. That page is still coming
 * in and all but unseen by then, so a page of much to set up is not set up in one go, holding the screen still.
 */
@Composable
internal fun Later(frames: Int, height: Dp, content: @Composable BoxScope.() -> Unit) {
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        repeat(frames) { withFrameNanos { } }
        ready = true
    }
    Box(Modifier.fillMaxWidth().height(height)) { if (ready) content() }
}

/** The pens as they stand in the bar, left to right. */
private val LOOK_PENS = listOf(Tool.PEN, Tool.DASHED, Tool.CALLIGRAPHY, Tool.SPEED, Tool.TAPER, Tool.HIGHLIGHTER, Tool.ERASER)
private val LOOK_PEN_PICTURES = LOOK_PENS.mapNotNull { PEN_IMAGES[it]?.res }

/** How long the pens in [LookBar] are, most of it above the bar's edge, and how far they stand apart. */
private val PEN_LONG = 66.dp
private val PEN_GAP = 4.dp

/** The writing screen's bar in small, cut where it runs out of room as the real one is. */
@Composable
private fun LookBar(p: Preferences, modifier: Modifier) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape((13.dp * p.cornerStyle.scale).coerceAtMost(20.dp))
    val fill = palette.menuBg.toComposeColor()
    val pens = picturesOf(LOOK_PEN_PICTURES)
    val widths = remember { LOOK_PENS.mapNotNull { PEN_IMAGES[it] }.map { PEN_LONG * (it.w.toFloat() / it.h) } }
    @Composable
    fun line() = Box(Modifier.padding(horizontal = 3.dp).size(1.dp, 17.dp).background(palette.border.toComposeColor()))
    Box(modifier.padding(horizontal = 16.dp).widthIn(max = 460.dp).height(40.dp).paintedShade(5.dp, shape).clip(shape).background(if (p.liquidGlass) fill.copy(alpha = 0.9f) else fill)) {
        Row(
            Modifier.wrapContentWidth(Alignment.Start, unbounded = true).fillMaxHeight().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LookButton(XnotesIcons.chevronLeft, stringResource(R.string.lbl_home))
            line()
            LookButton(XnotesIcons.sidebar, stringResource(R.string.lbl_sidebar))
            line()
            Spacer(
                Modifier.width(widths.fold(0.dp) { all, w -> all + w + PEN_GAP }).fillMaxHeight().clipToBounds().drawBehind {
                    var x = PEN_GAP.toPx() / 2f
                    val low = PEN_LONG.toPx()
                    for ((i, pen) in pens.withIndex()) {
                        val w = widths[i].toPx()
                        // Drawn tip up, they hang in the bar tip down.
                        if (pen != null) rotate(180f, Offset(x + w / 2f, (size.height - 5.dp.toPx()) - low / 2f)) {
                            drawImage(pen, dstOffset = IntOffset(x.roundToInt(), (size.height - 5.dp.toPx() - low).roundToInt()), dstSize = IntSize(w.roundToInt(), low.roundToInt()))
                        }
                        x += w + PEN_GAP.toPx()
                    }
                },
            )
            line()
            LookButton(XnotesIcons.sticker, stringResource(R.string.toolbar_sticker))
            LookButton(XnotesIcons.lock, stringResource(R.string.lbl_lock))
            line()
            LookButton(XnotesIcons.pan, stringResource(R.string.lbl_pan), on = true)
            LookButton(XnotesIcons.select, stringResource(R.string.lbl_select))
            LookButton(XnotesIcons.lasso, stringResource(R.string.lbl_lasso))
            LookButton(XnotesIcons.insertSpace, stringResource(R.string.lbl_insert_space))
        }
    }
}

/** A button of [LookBar], its name under its icon; the tool in hand is [on]. */
@Composable
private fun LookButton(icon: ImageVector, name: String, on: Boolean = false) {
    val palette = LocalPalette.current
    val ink = (if (on) palette.selectionForeground else palette.text).toComposeColor()
    // Part of a picture, so its letters do not grow with the system's.
    val letters = with(LocalDensity.current) { 6.5.dp.toSp() }
    Column(
        Modifier.then(if (on) Modifier.background(palette.selectionBackground.toComposeColor(), RoundedCornerShape(6.dp)) else Modifier).padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(11.dp))
        Text(name, color = ink, fontSize = letters, lineHeight = letters * 1.25f, letterSpacing = 0.sp, maxLines = 1)
    }
}

/** How high a [DeskTile] is: the picture in its ring, and the name under it. */
@Composable
internal fun deskTileHeight(): Dp = TILE_HIGH + 8.dp + 2.dp + with(LocalDensity.current) { TILE_LINE.toDp() }

private val TILE_HIGH = 62.dp
private val TILE_LINE = 18.sp

/** One surface to choose: a corner of it with a book on, over its [name]. */
@Composable
internal fun DeskTile(desk: Desk, name: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val shape = MaterialTheme.shapes.medium
    val touches = remember { MutableInteractionSource() }
    val pictures = picturesOf(remember(desk) { listOfNotNull(R.drawable.desk_book_small, desk.smallPicture) })
    val edge = (if (palette.isDark) Color.White else Color.Black).copy(alpha = 0.1f)
    Column(
        modifier.selectable(on, touches, indication = null, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            // The ring stands off the picture, so it reads on a dark desk and a light one.
            Box(
                Modifier.fillMaxWidth().then(if (on) Modifier.border(2.dp, accent, shape) else Modifier).padding(4.dp).height(TILE_HIGH)
                    .border(1.dp, edge, shape).clip(shape).indication(touches, ripple())
                    .drawBehind {
                        drawSurface(palette, desk, pictures.getOrNull(1))
                        drawOpenBook(palette, pictures[0], minOf(82.dp.toPx(), size.width * 0.8f), 18.dp.toPx(), rings = 6)
                    },
            )
            if (on) ChosenBadge(Modifier.align(Alignment.TopEnd).offset(5.dp, (-5).dp))
        }
        Text(
            name, color = if (on) accent else palette.text.toComposeColor().copy(alpha = 0.8f),
            fontSize = 13.sp, lineHeight = TILE_LINE, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
