package com.xnotes.ui

import android.content.Context
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.xnotes.ui.theme.Motion
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.bookCover
import com.xnotes.ui.theme.deskLayers
import com.xnotes.ui.theme.deskLight
import com.xnotes.ui.theme.deskPart
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt

/*
 * Efnotes: the desks as the settings show them: the writing screen in small over the page, and a tile
 * for each surface a book can lie on.
 */

/** Has the pictures of the appearance page read ahead of it: the tiles', and the desk [desk] whole. */
internal fun readDeskPictures(context: Context, desk: Desk) {
    val tiles = Desk.entries.mapNotNull { it.smallPicture }
    for (id in tiles + R.drawable.desk_book_small + R.drawable.desk_book + listOfNotNull(desk.picture)) DeskPictures.fetch(context, id) {}
}

/** Picture [id], or nothing until it has been read away from the main thread. */
@Composable
private fun pictureOf(id: Int): ImageBitmap? {
    val context = LocalContext.current
    var picture by remember(id) { mutableStateOf(DeskPictures.ready(id)?.asImageBitmap()) }
    LaunchedEffect(id) { if (picture == null) picture = DeskPictures.await(context, id)?.asImageBitmap() }
    return picture
}

/** The surface of [desk] over this whole area, in the light it has under a book; another one fades in once it is ready. */
@Composable
private fun DeskSurface(desk: Desk, modifier: Modifier = Modifier, small: Boolean = false) {
    val context = LocalContext.current
    val palette = LocalPalette.current
    val id = if (small) desk.smallPicture else desk.picture
    var shown by remember { mutableStateOf(desk to id?.let { DeskPictures.ready(it) }?.asImageBitmap()) }
    LaunchedEffect(desk) {
        if (shown.first != desk || (id != null && shown.second == null)) shown = desk to id?.let { DeskPictures.await(context, it) }?.asImageBitmap()
    }
    Crossfade(shown, modifier, animationSpec = Motion.medium(), label = "desk") { (at, picture) ->
        Box(
            Modifier.fillMaxSize().drawBehind {
                if (picture == null) {
                    drawEfnotesDesk(palette.deskLayers(at))
                    return@drawBehind
                }
                val to = IntSize(size.width.roundToInt(), size.height.roundToInt())
                val (w, h) = deskPart(picture.width, picture.height, to.width, to.height)
                val light = palette.deskLight(at).toFloat()
                drawImage(
                    picture, srcSize = IntSize(w, h), dstSize = to,
                    colorFilter = if (light < 1f) ColorFilter.lighting(Color(light, light, light), Color.Black) else null,
                )
            },
        )
    }
}

/** The planner lying open, [width] across, its cover in the theme's colour. */
@Composable
private fun OpenBook(width: Dp, modifier: Modifier = Modifier, small: Boolean = false) {
    val cover = LocalPalette.current.bookCover.toComposeColor()
    val shape = RoundedCornerShape(width * 0.014f)
    val pages = pictureOf(if (small) R.drawable.desk_book_small else R.drawable.desk_book)
    Box(modifier.width(width).aspectRatio(480f / 385f).paintedShade(width * 0.045f, shape).background(cover, shape)) {
        if (pages != null) Image(pages, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
    }
}

/** The writing screen as [p] has it, in small: the desk, the bar and an open book. */
@Composable
internal fun LookPreview(p: Preferences) {
    BoxWithConstraints(
        // A picture of the screen: nothing in it can be pressed, so nothing in it is read out.
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clearAndSetSemantics {},
    ) {
        val narrow = maxWidth < 440.dp
        val book = if (narrow) 164.dp else 200.dp
        Box(Modifier.fillMaxWidth().height(if (narrow) 206.dp else 238.dp)) {
            DeskSurface(p.deskStyle, Modifier.matchParentSize())
            LookBar(p, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
            OpenBook(book, Modifier.align(Alignment.TopCenter).padding(top = 62.dp))
        }
    }
}

/** The pens as they stand in the bar, left to right. */
private val LOOK_PENS = listOf(Tool.PEN, Tool.DASHED, Tool.CALLIGRAPHY, Tool.SPEED, Tool.TAPER, Tool.HIGHLIGHTER, Tool.ERASER)

/** The writing screen's bar in small, cut where it runs out of room as the real one is. */
@Composable
private fun LookBar(p: Preferences, modifier: Modifier) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape((13.dp * p.cornerStyle.scale).coerceAtMost(20.dp))
    val fill = palette.menuBg.toComposeColor()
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
            for (tool in LOOK_PENS) {
                val pen = PEN_IMAGES[tool] ?: continue
                val long = 66.dp
                Box(Modifier.width(long * (pen.w.toFloat() / pen.h) + 4.dp).fillMaxHeight().clipToBounds(), contentAlignment = Alignment.BottomCenter) {
                    Image(
                        painterResource(pen.res), null, contentScale = ContentScale.FillBounds,
                        modifier = Modifier.wrapContentHeight(Alignment.Bottom, unbounded = true).offset(y = (-5).dp).width(long * (pen.w.toFloat() / pen.h)).height(long).graphicsLayer { rotationZ = 180f },
                    )
                }
            }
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

/** One surface to choose: a corner of it with a book on, over its [name]. */
@Composable
internal fun DeskTile(desk: Desk, name: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    val shape = MaterialTheme.shapes.medium
    val touches = remember { MutableInteractionSource() }
    Column(
        modifier.selectable(on, touches, indication = null, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            // The ring stands off the picture, so it reads on a dark desk and a light one.
            Box(Modifier.fillMaxWidth().then(if (on) Modifier.border(2.dp, accent, shape) else Modifier).padding(4.dp)) {
                BoxWithConstraints(Modifier.fillMaxWidth().height(70.dp).clip(shape).indication(touches, ripple())) {
                    DeskSurface(desk, Modifier.matchParentSize(), small = true)
                    OpenBook(minOf(82.dp, maxWidth * 0.8f), Modifier.align(Alignment.TopCenter).offset(y = 21.dp), small = true)
                    Box(Modifier.matchParentSize().border(1.dp, (if (palette.isDark) Color.White else Color.Black).copy(alpha = 0.1f), shape))
                }
            }
            if (on) ChosenBadge(Modifier.align(Alignment.TopEnd).offset(5.dp, (-5).dp))
        }
        Text(
            name, color = if (on) accent else palette.text.toComposeColor().copy(alpha = 0.8f),
            fontSize = 13.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
