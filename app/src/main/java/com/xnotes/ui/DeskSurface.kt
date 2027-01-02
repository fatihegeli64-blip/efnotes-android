package com.xnotes.ui

import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.xnotes.settings.BarSkin
import com.xnotes.settings.Desk
import com.xnotes.settings.DeskDecor
import com.xnotes.settings.Look
import com.xnotes.settings.PenLook
import com.xnotes.settings.Preferences
import com.xnotes.settings.ToolbarLook
import com.xnotes.settings.Worn
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.MaterialColors
import com.xnotes.ui.theme.Palette
import com.xnotes.ui.theme.accentInk
import com.xnotes.ui.theme.bookCover
import com.xnotes.ui.theme.coverIn
import com.xnotes.ui.theme.decorLight
import com.xnotes.ui.theme.deskLayers
import com.xnotes.ui.theme.deskLight
import com.xnotes.ui.theme.deskPart
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/*
 * Efnotes: the desks as the settings show them: the writing screen in small over the page, and a tile
 * for each surface a book can lie on.
 */

/** Has the pictures of the appearance page read ahead of it: the tiles', the pens', and the desk [desk] whole. */
internal fun readDeskPictures(context: Context, desk: Desk, look: ToolbarLook) {
    readBarPicture(context, look)
    val small = Desk.entries.mapNotNull { it.smallPicture } + penPictures(look.pens)
    for (id in small + R.drawable.desk_book_small + R.drawable.desk_book + listOfNotNull(desk.picture)) DeskPictures.fetch(context, id) {}
}

internal val DeskDecor.labelRes: Int
    get() = when (this) {
        DeskDecor.NONE -> R.string.none
        DeskDecor.LEAVES -> R.string.decor_leaves
        DeskDecor.COFFEE -> R.string.decor_coffee
        DeskDecor.LAVENDER -> R.string.decor_lavender
        DeskDecor.AUTUMN -> R.string.decor_autumn
        DeskDecor.SEA -> R.string.decor_sea
        DeskDecor.WINTER -> R.string.decor_winter
    }

/** The settings' page of what lies on the desk. Each comes with the desk it is shown on, which may be changed after. */
@Composable
internal fun DeskDecorPage(s: PrefsState, onBack: () -> Unit) {
    val p = s.prefs
    PrefPage(stringResource(R.string.pref_desk_decor), onBack) {
        Box(Modifier.selectableGroup()) {
            val decors = DeskDecor.entries.drop(1)
            TileGrid(decors.size, 2, gap = 8.dp, rowGap = 12.dp) { i, m ->
                val d = decors[i]
                val on = p.deskDecor == d
                DeskTile(if (on) p.deskStyle else d.home, stringResource(d.labelRes), on, m, d, 94.dp) { if (!on) s.update(p.copy(deskDecor = d, deskStyle = d.home)) }
            }
        }
        if (p.deskDecor != DeskDecor.NONE) {
            Spacer(Modifier.height(14.dp))
            PrefGroups(listOf(PrefGroup(listOf(actionItem(stringResource(R.string.decor_remove)) { s.update(p.copy(deskDecor = DeskDecor.NONE)) }))))
        }
    }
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

/** What lies on a desk, its small [picture] over this whole area and its light [light]. */
private fun DrawScope.drawDecor(picture: ImageBitmap, light: Float) {
    val scale = max(size.width / picture.width, size.height / picture.height)
    val to = IntSize((picture.width * scale).roundToInt(), (picture.height * scale).roundToInt())
    drawImage(
        picture, dstOffset = IntOffset(((size.width - to.width) / 2).roundToInt(), ((size.height - to.height) / 2).roundToInt()), dstSize = to,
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

/** The surface of [desk] over this whole area; another one takes its place once it is ready. */
@Composable
private fun DeskSurface(desk: Desk, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val palette = LocalPalette.current
    val id = desk.picture
    var shown by remember { mutableStateOf(desk to id?.let { DeskPictures.ready(it) }?.asImageBitmap()) }
    LaunchedEffect(desk) {
        if (shown.first != desk || (id != null && shown.second == null)) shown = desk to id?.let { DeskPictures.await(context, it) }?.asImageBitmap()
    }
    val (at, picture) = shown
    Box(modifier.drawBehind { drawSurface(palette, at, picture) })
}

/** The writing screen as [p] has it, in small: the desk, the bar and an open book. */
@Composable
internal fun LookPreview(p: Preferences) {
    val palette = LocalPalette.current
    val (pages) = picturesOf(LOOK_BOOK)
    val (decor) = picturesOf(remember(p.deskDecor) { listOfNotNull(p.deskDecor.smallPicture) }).ifEmpty { listOf(null) }
    // A picture of the screen: nothing in it can be pressed, so nothing in it is read out.
    Box(Modifier.fillMaxWidth().height(200.dp).clip(MaterialTheme.shapes.large).clearAndSetSemantics {}) {
        DeskSurface(p.deskStyle, Modifier.matchParentSize())
        Box(
            Modifier.matchParentSize().drawBehind {
                if (decor != null) drawDecor(decor, palette.decorLight.toFloat())
                drawOpenBook(palette, pages, 176.dp.toPx(), 68.dp.toPx(), rings = 14)
            },
        )
        Later(1, 60.dp) { LookBar(p, modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).padding(horizontal = 16.dp)) }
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
private val LOOK_PENS = listOf(Tool.PEN, Tool.PENCIL, Tool.DASHED, Tool.CALLIGRAPHY, Tool.SPEED, Tool.TAPER, Tool.HIGHLIGHTER, Tool.ERASER)
private fun penPictures(look: PenLook) = LOOK_PENS.mapNotNull { penImage(it, look)?.res }

/** How long the pens in [LookBar] are, most of it above the bar's edge, and how far they stand apart. */
private val PEN_LONG = 66.dp
private val PEN_GAP = 4.dp

/** The writing screen's bar in small, as [look] has it, cut where it runs out of room as the real one is. */
@Composable
internal fun LookBar(p: Preferences, look: ToolbarLook = p.toolbarLook, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    val plain = look.skin == BarSkin.PLAIN
    val ink = remember(palette, look.skin) { palette.barInk(look.skin) }
    val shape = RoundedCornerShape((13.dp * p.cornerStyle.scale).coerceAtMost(20.dp))
    val fill = palette.menuBg.toComposeColor()
    val pens = picturesOf(remember(look.pens) { penPictures(look.pens) })
    val widths = remember { LOOK_PENS.mapNotNull { PEN_IMAGES[it] }.map { PEN_LONG * (it.w.toFloat() / it.h) } }
    val names = look.names
    @Composable
    fun button(icon: ImageVector, name: Int, on: Boolean = false) = LookButton(icon, if (names) stringResource(name) else null, ink, on)
    @Composable
    fun line() = Box(Modifier.padding(horizontal = 3.dp).size(1.dp, 17.dp).background(ink.rule))
    val ground = if (plain) Modifier.background(if (p.liquidGlass) fill.copy(alpha = 0.9f) else fill) else Modifier.barGround(look.skin, shape, vertical = false)
    Box(modifier.widthIn(max = 460.dp).height(40.dp).paintedShade(5.dp, shape).clip(shape).then(ground)) {
        Row(
            Modifier.wrapContentWidth(Alignment.Start, unbounded = true).fillMaxHeight().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            button(XnotesIcons.chevronLeft, R.string.lbl_home)
            line()
            button(XnotesIcons.sidebar, R.string.lbl_sidebar)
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
            button(XnotesIcons.sticker, R.string.toolbar_sticker)
            button(XnotesIcons.lock, R.string.lbl_lock)
            line()
            button(XnotesIcons.pan, R.string.lbl_pan, on = true)
            button(XnotesIcons.select, R.string.lbl_select)
            button(XnotesIcons.lasso, R.string.lbl_lasso)
            button(XnotesIcons.insertSpace, R.string.lbl_insert_space)
        }
    }
}

/** How high a [PenStrip] is, how long its pens are, and how far their tips stay off its edge: the first pen is the one in hand. */
private val STRIP_HIGH = 54.dp
private val STRIP_PEN = 92.dp
private val STRIP_BACK = 12.dp
private val STRIP_BACK_HELD = 5.dp

/** The pens as [look] has them, hanging side by side in a bar. */
@Composable
internal fun PenStrip(look: PenLook, modifier: Modifier = Modifier) {
    val pens = picturesOf(remember(look) { penPictures(look) })
    val shape = RoundedCornerShape(18.dp)
    val palette = LocalPalette.current
    Box(
        modifier.fillMaxWidth().height(STRIP_HIGH).paintedShade(4.dp, shape).clip(shape).background(palette.menuBg.toComposeColor()).drawBehind {
            val long = STRIP_PEN.toPx()
            val across = size.width - 24.dp.toPx()
            for ((i, pen) in pens.withIndex()) if (pen != null) {
                val wide = long * pen.width / pen.height
                val middle = 12.dp.toPx() + across * (i + 0.5f) / pens.size
                val low = size.height - (if (i == 0) STRIP_BACK_HELD else STRIP_BACK).toPx()
                rotate(180f, Offset(middle, low - long / 2f)) {
                    drawImage(pen, dstOffset = IntOffset((middle - wide / 2f).roundToInt(), (low - long).roundToInt()), dstSize = IntSize(wide.roundToInt(), long.roundToInt()))
                }
            }
        },
    )
}

/** A button of [LookBar], its [name] under its icon where the bar writes them; the tool in hand is [on]. */
@Composable
private fun LookButton(icon: ImageVector, name: String?, bar: BarInk, on: Boolean = false) {
    val ink = if (on) bar.chosen else bar.text
    // Part of a picture, so its letters do not grow with the system's.
    val letters = with(LocalDensity.current) { 6.5.dp.toSp() }
    Column(
        Modifier.then(if (on) Modifier.background(bar.tile, RoundedCornerShape(6.dp)) else Modifier)
            .padding(horizontal = if (name != null) 5.dp else 7.dp, vertical = if (name != null) 4.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(if (name != null) 11.dp else 13.dp))
        if (name != null) Text(name, color = ink, fontSize = letters, lineHeight = letters * 1.25f, letterSpacing = 0.sp, maxLines = 1)
    }
}

/** How high a [DeskTile] is: the picture in its ring, and the name under it. */
@Composable
internal fun deskTileHeight(): Dp = TILE_HIGH + 8.dp + 2.dp + with(LocalDensity.current) { TILE_LINE.toDp() }

private val TILE_HIGH = 56.dp
private val TILE_LINE = 17.sp
private val TILE_SHAPE = RoundedCornerShape(12.dp)

/** One surface to choose: a corner of it with a book on, and [decor] beside that, over its [name]. */
@Composable
internal fun DeskTile(desk: Desk, name: String, on: Boolean, modifier: Modifier = Modifier, decor: DeskDecor = DeskDecor.NONE, high: Dp = TILE_HIGH, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val touches = remember { MutableInteractionSource() }
    val pictures = picturesOf(remember(desk) { listOfNotNull(R.drawable.desk_book_small, desk.smallPicture) })
    val (ornaments) = picturesOf(remember(decor) { listOfNotNull(decor.smallPicture) }).ifEmpty { listOf(null) }
    val edge = (if (palette.isDark) Color.White else Color.Black).copy(alpha = 0.1f)
    Column(
        modifier.selectable(on, touches, indication = null, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // The ring stands off the picture, so it reads on a dark desk and a light one.
        Box(Modifier.fillMaxWidth().ringed(on, gap = 4.dp, corner = 15.dp)) {
            Box(
                Modifier.fillMaxWidth().height(high).border(1.dp, edge, TILE_SHAPE).clip(TILE_SHAPE).indication(touches, ripple())
                    .drawBehind {
                        drawSurface(palette, desk, pictures.getOrNull(1))
                        if (ornaments != null) drawDecor(ornaments, palette.decorLight.toFloat())
                        // Among ornaments the book is smaller, so that they are seen round it.
                        val book = minOf(82.dp.toPx(), size.width * (if (ornaments != null) 0.5f else 0.76f))
                        drawOpenBook(palette, pictures[0], book, if (ornaments != null) (size.height - book * BOOK_HIGH) / 2f else 15.dp.toPx(), rings = 6)
                    },
            )
        }
        PictureName(name, on, size = 13f, top = 0.dp)
    }
}

/** How high a [LookTile] is: the picture in its ring, and the one or two lines under it. */
@Composable
internal fun lookTileHeight(): Dp = LOOK_HIGH + 8.dp + 2.dp + with(LocalDensity.current) { LOOK_LINE.toDp() * 2 }

private val LOOK_HIGH = 46.dp
private val LOOK_LINE = 14.sp
private val LOOK_NAME = 74.dp

/**
 * One look to choose: the writing screen in [worn], in a few strokes, over its [name]. One's own, not [look], is a
 * plus in a dashed line for as long as there is none.
 */
@Composable
internal fun LookTile(look: Look?, worn: Worn?, name: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val touches = remember { MutableInteractionSource() }
    Column(
        modifier.selectable(on, touches, indication = null, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.fillMaxWidth().ringed(on, gap = 4.dp, corner = 14.dp)) {
            val face = Modifier.fillMaxWidth().height(LOOK_HIGH)
            if (worn == null) {
                val dim = palette.textDim.toComposeColor().copy(alpha = 0.55f)
                Box(
                    face.clip(LOOK_SHAPE).indication(touches, ripple()).drawBehind {
                        val w = 1.5.dp.toPx()
                        val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                        drawRoundRect(dim, Offset(w / 2f, w / 2f), Size(size.width - w, size.height - w), CornerRadius(10.dp.toPx()), style = Stroke(w, pathEffect = dash))
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon(XnotesIcons.plus, null, tint = palette.accentInk.toComposeColor(), modifier = Modifier.size(20.dp)) }
            } else {
                val dark = if (on) palette.isDark else worn.appearance == "dark" || worn.appearance == "oled"
                val accent = if (on) palette.accent else look?.shown ?: remember(worn.accent, dark) { MaterialColors.seeded(worn.accent, dark).primary }
                val cover = (worn.board ?: coverIn(accent, dark)).toComposeColor()
                val pictures = picturesOf(remember(worn.desk) { listOfNotNull(worn.desk.smallPicture) })
                val edge = (if (palette.isDark) Color.White else Color.Black).copy(alpha = 0.1f)
                Box(
                    face.border(1.dp, edge, LOOK_SHAPE).clip(LOOK_SHAPE).indication(touches, ripple())
                        .drawBehind { drawLook(worn.desk, pictures.firstOrNull(), dark, accent.toComposeColor(), cover, pages = if (dark && !worn.lightPages) Color(0xFF24222A) else Color.White) },
                )
            }
        }
        // A long name may stand a little over the picture at either side.
        PanelText(name, Modifier.requiredWidth(LOOK_NAME), size = 12f, weight = if (on) FontWeight.SemiBold else FontWeight.Normal, align = TextAlign.Center, maxLines = 2)
    }
}

private val LOOK_SHAPE = RoundedCornerShape(10.dp)
private val PLAIN_DAY = Brush.verticalGradient(listOf(Color(0xFFE9E8F0), Color(0xFFDCDCE7)))
private val PLAIN_NIGHT = Brush.verticalGradient(listOf(Color(0xFF2C2636), Color(0xFF15121C)))

/** The writing screen in a few strokes: the [desk], a bar with a thing in it chosen, and an open book in its [cover]. */
private fun DrawScope.drawLook(desk: Desk, picture: ImageBitmap?, dark: Boolean, accent: Color, cover: Color, pages: Color) {
    if (picture == null) drawRect(if (dark || desk == Desk.NIGHT) PLAIN_NIGHT else PLAIN_DAY)
    else {
        val to = IntSize(size.width.roundToInt(), size.height.roundToInt())
        val (w, h) = deskPart(picture.width, picture.height, to.width, to.height)
        val light = if (dark) desk.dusk.toFloat() else 1f
        drawImage(picture, srcSize = IntSize(w, h), dstSize = to, colorFilter = if (light < 1f) ColorFilter.lighting(Color(light, light, light), Color.Black) else null)
    }
    val u = size.width / 104f
    drawRoundRect(if (dark) Color(0xFF3A3644) else Color.White, Offset(8f * u, 7f * u), Size(size.width - 16f * u, 12f * u), CornerRadius(6f * u))
    drawRoundRect(accent, Offset(13f * u, 10f * u), Size(20f * u, 6f * u), CornerRadius(3f * u))
    val (left, top, rim) = Triple(21f * u, 27f * u, 3f * u)
    val wide = size.width - left * 2f
    drawRoundRect(cover, Offset(left, top), Size(wide, size.height), CornerRadius(3f * u))
    drawRect(pages, Offset(left + rim, top + rim), Size(wide - rim * 2f, size.height))
    drawRect(Color.Black.copy(alpha = 0.16f), Offset(size.width / 2f - 0.6f * u, top + rim), Size(1.2f * u, size.height))
}
