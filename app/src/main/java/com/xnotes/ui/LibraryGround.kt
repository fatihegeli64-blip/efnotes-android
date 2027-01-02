package com.xnotes.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.platform.LibraryPhoto
import com.xnotes.settings.LibraryGround
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.Palette
import com.xnotes.ui.theme.deskPart
import com.xnotes.ui.theme.paler
import com.xnotes.ui.theme.plate
import com.xnotes.ui.theme.shelfLayers
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/*
 * Efnotes: what the library stands before: the theme's own wash, a paper, a cloth, or a picture of one's own, all of
 * them so pale that the books and the names under them are read as easily as before.
 */

internal val LibraryGround.labelRes: Int
    get() = when (this) {
        LibraryGround.PLAIN -> R.string.look_plain
        LibraryGround.PAPER -> R.string.ground_paper
        LibraryGround.LINEN -> R.string.look_desk_linen
        LibraryGround.GRID -> R.string.pattern_grid
        LibraryGround.WATER -> R.string.ground_water
        LibraryGround.PHOTO -> R.string.ground_photo
    }

/** The picture this ground is made with; the watercolour's is a mask, which the theme's colour dyes. */
private val LibraryGround.texture: Int?
    get() = when (this) {
        LibraryGround.PAPER -> R.drawable.library_paper
        LibraryGround.LINEN -> R.drawable.library_linen
        LibraryGround.WATER -> R.drawable.library_water
        else -> null
    }

/** The picture of [ground], null until it has been read and where it has none. */
@Composable
private fun groundPicture(ground: LibraryGround): ImageBitmap? {
    val context = LocalContext.current
    if (ground == LibraryGround.PHOTO) {
        LaunchedEffect(Unit) { LibraryPhoto.read(context.applicationContext) }
        return LibraryPhoto.picture
    }
    return picturesOf(remember(ground) { listOfNotNull(ground.texture) }).firstOrNull()
}

/** The library's backdrop: [ground] in the light of [palette]. */
@Composable
internal fun Modifier.libraryGround(ground: LibraryGround, palette: Palette): Modifier {
    val picture = groundPicture(ground)
    val squares = GRID_STEP
    return drawBehind { drawGround(ground, palette, picture, squares.toPx()) }
}

private val GRID_STEP = 30.dp

/** How much of a picture of one's own is seen through the veil over it. */
private const val PHOTO_LIGHT = 0.32f
private const val PHOTO_DARK = 0.28f

private fun DrawScope.drawGround(ground: LibraryGround, palette: Palette, picture: ImageBitmap?, step: Float) {
    val dark = palette.isDark
    val night = palette.desk.toComposeColor()
    when (ground) {
        LibraryGround.PLAIN -> drawEfnotesDesk(palette.shelfLayers.paler(palette, if (dark) 0.4 else 0.6))
        LibraryGround.PAPER, LibraryGround.LINEN -> {
            drawRect(if (dark) night else if (ground == LibraryGround.PAPER) Color(0xFFFAF8F0) else Color(0xFFF6F3EC))
            if (picture != null) drawWhole(picture, if (dark) weaveOn(night) else null)
        }
        LibraryGround.GRID -> {
            drawRect(if (dark) night else Color(0xFFFBF9FB))
            val line = if (dark) Color.White.copy(alpha = 0.055f) else Color(0xFFECE6EC)
            val thin = (step / 30f).coerceAtLeast(1f)
            var at = step
            while (at < maxOf(size.width, size.height)) {
                if (at < size.width) drawRect(line, Offset(at, 0f), Size(thin, size.height))
                if (at < size.height) drawRect(line, Offset(0f, at), Size(size.width, thin))
                at += step
            }
        }
        LibraryGround.WATER -> {
            drawRect(if (dark) night else Color(0xFFFCF9FB))
            if (picture != null) drawWhole(picture, ColorFilter.tint(palette.accent.toComposeColor()), if (dark) 0.13f else 0.2f)
        }
        LibraryGround.PHOTO -> {
            drawRect(if (dark) night else Color(0xFFFAF8FA))
            if (picture != null) drawWhole(picture, alpha = if (dark) PHOTO_DARK else PHOTO_LIGHT)
        }
    }
}

/** What leaves of a pale picture its weave alone, faint on the desk of [night]. */
private fun weaveOn(night: Color): ColorFilter {
    val seen = 0.3f
    fun lift(c: Float) = c * 255f + 5f - seen * 244f
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                seen, 0f, 0f, 0f, lift(night.red),
                0f, seen, 0f, 0f, lift(night.green),
                0f, 0f, seen, 0f, lift(night.blue),
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

/** [picture] over the whole of this area, its middle where the sides have to be cut. */
private fun DrawScope.drawWhole(picture: ImageBitmap, filter: ColorFilter? = null, alpha: Float = 1f) {
    val to = IntSize(size.width.roundToInt(), size.height.roundToInt())
    if (to.width <= 0 || to.height <= 0) return
    val (w, h) = deskPart(picture.width, picture.height, to.width, to.height)
    drawImage(picture, IntOffset((picture.width - w) / 2, (picture.height - h) / 2), IntSize(w, h), dstSize = to, alpha = alpha, colorFilter = filter)
}

/** The settings' page of the grounds, each a small library; the last is a photo of one's own, picked when there is none. */
@Composable
internal fun LibraryGroundPage(s: PrefsState, onBack: () -> Unit) {
    val p = s.prefs
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val own = LibraryPhoto.picture != null
    LaunchedEffect(Unit) { LibraryPhoto.read(context.applicationContext) }
    val failed = stringResource(R.string.err_read_image)
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            if (LibraryPhoto.take(context.applicationContext, uri)) s.updateHome(s.prefs.copy(libraryGround = LibraryGround.PHOTO)) else s.editor.message = failed
        }
    }
    fun pick() = picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
    PrefPage(stringResource(R.string.pref_library_ground), onBack) {
        Box(Modifier.selectableGroup()) {
            TileGrid(LibraryGround.entries.size, 3, gap = 6.dp, rowGap = 12.dp) { i, m ->
                val g = LibraryGround.entries[i]
                GroundTile(g, p.libraryGround == g, m) { if (g == LibraryGround.PHOTO && !own) pick() else s.updateHome(p.copy(libraryGround = g)) }
            }
        }
        if (own) {
            Spacer(Modifier.height(14.dp))
            PrefGroups(listOf(PrefGroup(listOf(actionItem(stringResource(R.string.ground_photo_change)) { pick() }))))
        }
    }
}

private val TILE_SHAPE = RoundedCornerShape(12.dp)

/** A small library before [ground]: two folders, and books, over its name. */
@Composable
private fun GroundTile(ground: LibraryGround, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val picture = groundPicture(ground)
    val edge = (if (palette.isDark) Color.White else Color.Black).copy(alpha = 0.1f)
    val accent = palette.accent.toComposeColor()
    val plate = palette.plate.toComposeColor()
    Column(modifier.selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().ringed(on, gap = 5.dp, corner = 16.dp)) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(0.74f).border(1.dp, edge, TILE_SHAPE).clip(TILE_SHAPE).drawBehind {
                    drawGround(ground, palette, picture, size.width / 9f)
                    drawShelf(accent, plate)
                },
                contentAlignment = Alignment.Center,
            ) {
                if (ground == LibraryGround.PHOTO && picture == null) {
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(17.dp)).drawBehind { drawRect(plate) }, contentAlignment = Alignment.Center) { Icon(XnotesIcons.plus, null, tint = accent, modifier = Modifier.size(20.dp)) }
                }
            }
        }
        PictureName(stringResource(ground.labelRes), on, size = 13f, top = 1.dp)
    }
}

/** The books of a [GroundTile], colours that go with any ground. */
private val SHELF = listOf(Color(0xFF7A9683), Color(0xFFEDE3D0), Color(0xFF34486A), Color(0xFFE2A384), Color(0xFFCBD6E0), Color(0xFFE9BE5E))

private fun DrawScope.drawShelf(accent: Color, plate: Color) {
    val u = size.width / 100f
    val round = CornerRadius(4f * u)
    drawRoundRect(plate, Offset(32f * u, 6f * u), Size(36f * u, 8f * u), round)
    drawRoundRect(accent, Offset(86f * u, 6f * u), Size(8f * u, 8f * u), round)
    val (w, h) = 25f * u to 33f * u
    fun place(i: Int) = Offset((8f + 29.5f * (i % 3)) * u, (21f + 39f * (i / 3)) * u)
    // Two folders, and the books after them.
    for (i in 0 until 2) {
        val at = place(i)
        val c = if (i == 0) accent else Color(0xFF3F6DB5)
        val back = lerp(c, Color.Black, 0.25f)
        drawRoundRect(back, at, Size(w * 0.48f, h * 0.5f), CornerRadius(2.4f * u))
        drawRoundRect(back, at + Offset(0f, 2.6f * u), Size(w, h * 0.6f), CornerRadius(2.4f * u))
        drawRoundRect(lerp(c, Color.White, 0.16f), at + Offset(0f, h * 0.4f), Size(w, h * 0.6f), CornerRadius(2.4f * u))
    }
    for (i in 2 until 9) {
        val at = place(i)
        drawRoundRect(Color.Black.copy(alpha = 0.1f), at + Offset(0.5f * u, 0.9f * u), Size(w, h), CornerRadius(1.6f * u))
        drawRoundRect(SHELF[(i - 2) % SHELF.size], at, Size(w, h), CornerRadius(1.6f * u))
        drawRect(Color.Black.copy(alpha = 0.1f), at + Offset(1.4f * u, 0f), Size(0.9f * u, h))
    }
}
