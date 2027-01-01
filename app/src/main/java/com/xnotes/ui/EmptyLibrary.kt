package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.rule
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

/** A place in the library with nothing in it yet. */
internal enum class EmptyPlace { LIBRARY, FOLDER, FAVOURITES, FOLDERS }

/** What can be started from an empty place. */
internal class Starts(
    val quick: () -> Unit, val planner: () -> Unit, val diary: () -> Unit, val note: () -> Unit,
    val importPdf: () -> Unit, val folder: () -> Unit,
)

private val GREEN = Color(0xFF3E8E5A)
private val PAPER = Color(0xFFFBF7EC)
private val PAPER_LINE = Color(0xBFCFC6B4)

@Composable
internal fun EmptyLibrary(place: EmptyPlace, starts: Starts) = when (place) {
    EmptyPlace.LIBRARY -> StartPage(stringResource(R.string.welcome), stringResource(R.string.welcome_note), fan = true) { starts(starts) }
    EmptyPlace.FOLDER -> StartPage(stringResource(R.string.folder_empty), null, fan = false) { starts(starts) }
    EmptyPlace.FAVOURITES -> EmptyPane(stringResource(R.string.favourites_empty), XnotesIcons.star, stringResource(R.string.favourites_how))
    EmptyPlace.FOLDERS -> EmptyPane(stringResource(R.string.folders_empty), XnotesIcons.folder) {
        Capsule(stringResource(R.string.make_folder), Modifier.padding(top = 20.dp), CapsuleKind.AHEAD, onClick = starts.folder)
    }
}

/** The library before it has a folder to keep its notebooks in: the two ways to one. */
@Composable
internal fun NoLibrary(onPick: () -> Unit, onInternal: () -> Unit) = StartPage(stringResource(R.string.welcome), stringResource(R.string.choose_folder_hint), fan = true) {
    StartRow(XnotesIcons.folder, stringResource(R.string.choose_folder), first = true, onClick = onPick)
    StartRow(XnotesIcons.database, stringResource(R.string.use_app_storage), onClick = onInternal)
}

/** An empty place to begin from: its picture, its [title] and what it says, then a card of what can be made. */
@Composable
private fun StartPage(title: String, note: String?, fan: Boolean, rows: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalOnGreySheet provides true) {
    val palette = LocalPalette.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On its side a tablet has room for the picture and the card only with the picture smaller.
        val low = maxHeight < 760.dp
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            if (fan) CoverFan(if (low) 72.dp else 118.dp, palette.accent.toComposeColor())
            else Icon(XnotesIcons.folder, null, tint = palette.textFaint.toComposeColor(), modifier = Modifier.size(64.dp))
            PanelText(title, Modifier.padding(top = if (low) 12.dp else 24.dp), size = if (fan) 28f else 22f, weight = FontWeight.Bold, align = TextAlign.Center)
            if (note != null) PanelText(note, Modifier.padding(top = 6.dp).widthIn(max = 439.dp), color = palette.textDim.toComposeColor(), align = TextAlign.Center, maxLines = 5)
            PanelCard(Modifier.padding(top = if (low) 18.dp else 30.dp).widthIn(max = 439.dp), padding = NO_ROOM, content = rows)
        }
    }
}

/** What a book begins as, a line each, and a PDF. */
@Composable
private fun ColumnScope.starts(starts: Starts) {
    StartRow(XnotesIcons.quickPen, stringResource(R.string.quick_note), first = true, onClick = starts.quick)
    StartRow(XnotesIcons.notebook, stringResource(R.string.make_notebook_plain), onClick = starts.note)
    StartRow(XnotesIcons.calendar, stringResource(R.string.planner_new), onClick = starts.planner)
    StartRow(XnotesIcons.bookOpen, stringResource(R.string.diary_new), onClick = starts.diary)
    StartRow(XnotesIcons.importDoc, stringResource(R.string.import_pdf), onClick = starts.importPdf)
}

@Composable
private fun StartRow(icon: ImageVector, label: String, first: Boolean = false, onClick: () -> Unit) {
    val palette = LocalPalette.current
    if (!first) Box(Modifier.padding(horizontal = ROW_IN).fillMaxWidth().height(1.dp).background(palette.rule.toComposeColor()))
    Row(
        Modifier.fillMaxWidth().heightIn(min = ROW_MIN).clickable(role = Role.Button, onClick = onClick).padding(horizontal = ROW_IN),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = palette.text.toComposeColor(), modifier = Modifier.size(23.dp))
        PanelText(label, Modifier.weight(1f))
        RowArrow()
    }
}

/** A planner, a notebook and a squared sheet spread like a hand of cards; the notebook [w] wide. */
@Composable
private fun CoverFan(w: Dp, accent: Color) {
    val h = w * 1.42f
    Box(Modifier.size(w * 2.75f, h * 1.2f)) {
        Cover(w, h, GREEN, Modifier.align(Alignment.CenterStart).offset(w * 0.10f, h * 0.06f).graphicsLayer { rotationZ = -9f }) { YearMark(w) }
        Box(
            Modifier.align(Alignment.CenterEnd).offset(-w * 0.10f, h * 0.06f).graphicsLayer { rotationZ = 9f }.size(w, h)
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

