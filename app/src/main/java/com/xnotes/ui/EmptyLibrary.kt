package com.xnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/** A place in the library with nothing in it yet. */
internal enum class EmptyPlace { LIBRARY, FOLDER, FAVOURITES, FOLDERS }

/** What can be started from an empty place. */
internal class Starts(
    val quick: () -> Unit, val planner: () -> Unit, val diary: () -> Unit, val note: () -> Unit,
    val importPdf: () -> Unit, val canvas: () -> Unit, val folder: () -> Unit,
)

private val GREEN = Color(0xFF3E8E5A)
private val BLUE = Color(0xFF3D6FB6)
private val AMBER = Color(0xFFD9893A)
private val GOLD = Color(0xFFF2B705)
private val PAPER = Color(0xFFFBF7EC)
private val PAPER_LINE = Color(0xBFCFC6B4)

/** An empty [place]: a picture of what belongs there and the ways to begin. */
@Composable
internal fun EmptyLibrary(place: EmptyPlace, starts: Starts) = CompositionLocalProvider(LocalOnGreySheet provides true) {
    val accent = LocalPalette.current.accent.toComposeColor()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On its side a tablet has room for the picture and the card only with the picture smaller.
        val low = maxHeight < 760.dp
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            when (place) {
                EmptyPlace.LIBRARY -> {
                    CoverFan(if (low) 76.dp else 132.dp, accent)
                    Heading(stringResource(R.string.welcome), if (low) 14.dp else 30.dp, 29f)
                    PanelText(stringResource(R.string.welcome_note), Modifier.padding(top = 6.dp), size = 15.5f, color = LocalPalette.current.textDim.toComposeColor())
                    StartCard(starts, if (low) 16.dp else 26.dp, if (low) 58.dp else 70.dp)
                }
                EmptyPlace.FOLDER -> {
                    OpenFolder(if (low) 96.dp else 150.dp)
                    Heading(stringResource(R.string.folder_empty), if (low) 14.dp else 24.dp, 23f)
                    StartCard(starts, if (low) 16.dp else 22.dp, if (low) 58.dp else 70.dp)
                }
                EmptyPlace.FAVOURITES -> {
                    Box {
                        Cover(128.dp, 182.dp, accent)
                        Box(
                            Modifier.align(Alignment.TopEnd).offset(17.dp, (-15).dp).size(50.dp).paintedShade(4.dp, CircleShape).clip(CircleShape).background(cardFill()),
                            contentAlignment = Alignment.Center,
                        ) { Icon(XnotesIcons.starFilled, null, tint = GOLD, modifier = Modifier.size(30.dp)) }
                    }
                    Heading(stringResource(R.string.favourites_empty), 28.dp, 23f)
                    PanelText(stringResource(R.string.favourites_how), Modifier.padding(top = 8.dp).widthIn(max = 420.dp), size = 15.5f, color = LocalPalette.current.textDim.toComposeColor(), align = TextAlign.Center, maxLines = 3)
                }
                EmptyPlace.FOLDERS -> {
                    OpenFolder(170.dp)
                    Heading(stringResource(R.string.folders_empty), 26.dp, 23f)
                    Spacer(Modifier.height(20.dp))
                    StartPill(XnotesIcons.newFolder, stringResource(R.string.new_folder_menu), filled = true, onClick = starts.folder)
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String, gap: Dp, size: Float) {
    PanelText(text, Modifier.padding(top = gap), size = size, weight = FontWeight.Bold)
}

/** The four things a book begins as, a line each, and under them the PDF and the canvas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.StartCard(starts: Starts, gap: Dp, line: Dp) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(24.dp)
    Spacer(Modifier.height(gap))
    Column(Modifier.widthIn(max = 470.dp).fillMaxWidth().paintedShade(3.dp, shape).clip(shape).background(cardFill()).padding(vertical = 6.dp)) {
        @Composable
        fun start(icon: ImageVector, tint: Color, label: String, first: Boolean = false, onClick: () -> Unit) {
            if (!first) Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(palette.border.toComposeColor().copy(alpha = 0.55f)))
            Row(Modifier.fillMaxWidth().height(line).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(lerp(cardFill(), tint, 0.17f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (palette.isDark) lerp(tint, Color.White, 0.3f) else lerp(tint, Color.Black, 0.12f), modifier = Modifier.size(23.dp))
                }
                PanelText(label, Modifier.padding(start = 16.dp).weight(1f), size = 17f, weight = FontWeight.SemiBold)
                Icon(XnotesIcons.next, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(18.dp))
            }
        }
        start(XnotesIcons.quickPen, GREEN, stringResource(R.string.quick_note), first = true, onClick = starts.quick)
        start(XnotesIcons.calendar, palette.accent.toComposeColor(), stringResource(R.string.planner_new), onClick = starts.planner)
        start(XnotesIcons.bookOpen, BLUE, stringResource(R.string.diary_new), onClick = starts.diary)
        start(XnotesIcons.notebook, AMBER, stringResource(R.string.new_note_menu), onClick = starts.note)
    }
    Spacer(Modifier.height(20.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StartPill(XnotesIcons.importDoc, stringResource(R.string.import_pdf), onClick = starts.importPdf)
        StartPill(XnotesIcons.canvas, stringResource(R.string.new_canvas_menu), onClick = starts.canvas)
    }
}

@Composable
private fun StartPill(icon: ImageVector, label: String, filled: Boolean = false, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val accent = palette.accent.toComposeColor()
    Row(
        Modifier.height(44.dp).clip(CircleShape).background(if (filled) accent else cardFill())
            .then(if (filled) Modifier else Modifier.border(1.dp, palette.border.toComposeColor(), CircleShape))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (filled) palette.onAccent.toComposeColor() else accent
        Icon(icon, null, tint = ink, modifier = Modifier.size(19.dp))
        PanelText(label, Modifier.padding(start = 9.dp), size = 14.5f, color = if (filled) ink else palette.text.toComposeColor(), weight = FontWeight.Medium)
    }
}

/** A planner, a notebook and a squared sheet spread like a hand of cards; the notebook [w] wide. */
@Composable
private fun CoverFan(w: Dp, accent: Color) {
    val h = w * 1.42f
    Box(Modifier.size(w * 2.75f, h * 1.2f)) {
        Cover(w, h, GREEN, Modifier.align(Alignment.CenterStart).offset(w * 0.10f, h * 0.06f).graphicsLayer { rotationZ = -10f }) { YearMark(w) }
        Box(
            Modifier.align(Alignment.CenterEnd).offset(-w * 0.10f, h * 0.06f).graphicsLayer { rotationZ = 10f }.size(w, h)
                .paintedShade(4.dp, SHEET).clip(SHEET).background(PAPER).drawWithCache {
                    val cell = size.width / 11
                    val line = 1.dp.toPx()
                    onDrawBehind {
                        for (i in 1..10) drawLine(PAPER_LINE, Offset(i * cell, 0f), Offset(i * cell, size.height), line)
                        for (i in 1..(size.height / cell).toInt()) drawLine(PAPER_LINE, Offset(0f, i * cell), Offset(size.width, i * cell), line)
                    }
                },
        )
        Cover(w * 1.06f, h * 1.06f, accent, Modifier.align(Alignment.Center).offset(0.dp, -h * 0.03f))
    }
}

private val SHEET = RoundedCornerShape(4.dp)

/** A cloth cover [w] x [h] in [color]. */
@Composable
private fun Cover(w: Dp, h: Dp, color: Color, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    Box(modifier) {
        BookCover(w, h) {
            Box(
                Modifier.fillMaxSize().drawWithCache {
                    val shade = Brush.linearGradient(
                        listOf(lerp(color, Color.Black, 0.16f), color, lerp(color, Color.White, 0.16f)), Offset.Zero, Offset(size.width, size.height),
                    )
                    onDrawBehind { drawRect(shade) }
                },
                content = content,
            )
        }
    }
}

/** The year a planner made now would be for, on a cover [w] wide. */
@Composable
private fun BoxScope.YearMark(w: Dp) {
    val year = remember { java.time.LocalDate.now().let { if (it.monthValue >= 10) it.year + 1 else it.year }.toString() }
    val m = w.value
    PanelText(
        stringResource(R.string.planner_new).uppercase(),
        Modifier.align(Alignment.TopStart).padding(start = w * 0.14f, top = w * 0.13f), size = m * 0.062f, color = Color.White.copy(alpha = 0.85f), weight = FontWeight.Medium,
    )
    androidx.compose.material3.Text(
        year.take(2) + "\n" + year.drop(2), color = Color.White, fontSize = (m * 0.235f).sp, lineHeight = (m * 0.235f).sp, letterSpacing = 0.sp, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = w * 0.14f, bottom = w * 0.12f),
    )
}

@Composable
private fun OpenFolder(w: Dp) {
    Canvas(Modifier.size(w, w * 0.92f)) { folder(BLUE, w.toPx() * 0.05f) }
}
