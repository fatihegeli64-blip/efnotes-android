package com.xnotes.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.core.model.BookMake
import com.xnotes.core.model.EdgeTint
import com.xnotes.core.model.Rgba
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

private val MADE_COVER = 104.dp

/** Six of them stand in a row beside its name. */
private val MADE_DOT = 22.dp

/** What each of the leaves' edges is picked by. */
private val EDGES = mapOf(
    EdgeTint.PLAIN to Rgba(255, 255, 255), EdgeTint.CREAM to Rgba(0xF3, 0xE6, 0xC8), EdgeTint.GOLD to Rgba(0xE3, 0xBC, 0x63),
    EdgeTint.PINK to Rgba(0xF3, 0xB6, 0xC4), EdgeTint.BLUE to Rgba(0xA9, 0xCB, 0xE8),
)

private fun EdgeTint.labelRes(): Int = when (this) {
    EdgeTint.PLAIN -> R.string.edge_plain
    EdgeTint.CREAM -> R.string.edge_cream
    EdgeTint.GOLD -> R.string.edge_gold
    EdgeTint.PINK -> R.string.edge_pink
    EdgeTint.BLUE -> R.string.edge_blue
}

/** Efnotes: what the open notebook is made up with besides its cover, over the book as the library shows it. */
@Composable
internal fun MakePage(editor: Editor, onBack: () -> Unit) {
    // The note holds it, so a change is read again with the note's own.
    editor.contentVersion
    val make = editor.bookMake
    PanelTitle(stringResource(R.string.book_make), onBack, onReset = if (make == BookMake.PLAIN) null else ({ editor.setBookMake(BookMake.PLAIN) }))
    val first = editor.state.document.pages.firstOrNull()
    val picture by produceState<ImageBitmap?>(null, first) { value = first?.let { editor.pageThumbnail(it, COVER_PX) } }
    Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp + RIBBON_HANG), contentAlignment = Alignment.Center) {
        BookCover(
            picture, if (first?.cover == true) CoverKind.BOOK else CoverKind.BARE, LocalPalette.current.accent.toComposeColor(), false, editor.state.document.pages.size,
            Modifier.size(MADE_COVER, MADE_COVER / BOOK_RATIO), make,
        )
    }
    PanelGap()
    PanelRows(
        listOf(
            { ColourRow(stringResource(R.string.book_ribbon), listOf(null) + BookMake.COLOURS, make.ribbon, bare = true, dot = MADE_DOT) { editor.setBookMake(editor.bookMake.copy(ribbon = it)) } },
            { ColourRow(stringResource(R.string.book_band), listOf(null) + BookMake.COLOURS, make.band, bare = true, dot = MADE_DOT) { editor.setBookMake(editor.bookMake.copy(band = it)) } },
            {
                ColourRow(stringResource(R.string.book_edge), EDGES.values.toList(), EDGES[make.edge], names = EDGES.keys.map { stringResource(it.labelRes()) }, dot = MADE_DOT) { c ->
                    EDGES.entries.find { it.value == c }?.let { editor.setBookMake(editor.bookMake.copy(edge = it.key)) }
                }
            },
            {
                ChoiceRow(stringResource(R.string.book_binding), listOf(stringResource(R.string.book_cloth), stringResource(R.string.book_spiral)), if (make.spiral) 1 else 0) {
                    editor.setBookMake(editor.bookMake.copy(spiral = it == 1))
                }
            },
        ),
    )
}

private const val COVER_PX = 360
