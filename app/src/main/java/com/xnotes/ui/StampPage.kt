package com.xnotes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.R
import com.xnotes.platform.Stamp
import com.xnotes.platform.StampKind
import com.xnotes.platform.StampPainter
import com.xnotes.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The room the page takes until its stamps are there, a blink later, so the menu does not jump. */
private val PAGE_HIGH = 700.dp

/** Efnotes: the sticker menu's stamps: today's date four ways, words, wax seals and a planner's marks. A tap puts one on the page. */
@Composable
internal fun StampPage(editor: Editor, onStamp: (Stamp) -> Unit) {
    val made by produceState<List<Stamp>?>(null) { value = withContext(Dispatchers.Default) { editor.stamps() } }
    val stamps = made ?: return Spacer(Modifier.height(PAGE_HIGH))
    Column(Modifier.padding(bottom = 10.dp)) {
        MenuCaption(stringResource(R.string.stamp_dates))
        StampRows(stamps.filter { it.kind == StampKind.DATE }, 2, 92.dp, onStamp)
        MenuCaption(stringResource(R.string.stamp_words))
        StampRows(stamps.filter { it.kind == StampKind.WORD }, 2, 56.dp, onStamp)
        MenuCaption(stringResource(R.string.stamp_seals))
        StampRows(stamps.filter { it.kind == StampKind.SEAL }, 3, 84.dp, onStamp)
        MenuCaption(stringResource(R.string.stamp_marks))
        Column(Modifier.padding(horizontal = MENU_IN), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            stamps.filter { it.kind == StampKind.MARK }.chunked(StampPainter.STATES).forEach { states ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(STICKER_GAP), Alignment.CenterVertically) {
                    PanelText(states[0].says, Modifier.weight(1f), size = 16f)
                    states.forEach { s -> StampCell(s, Modifier.size(56.dp, 42.dp), 8.dp, plain = true, onStamp) }
                }
            }
        }
    }
}

@Composable
private fun StampRows(stamps: List<Stamp>, across: Int, high: Dp, onStamp: (Stamp) -> Unit) {
    Column(Modifier.padding(horizontal = MENU_IN).padding(top = 2.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(STICKER_GAP)) {
        stamps.chunked(across).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(STICKER_GAP)) {
                row.forEach { s -> StampCell(s, Modifier.weight(1f).height(high), if (s.kind == StampKind.WORD) 8.dp else 9.dp, plain = false, onStamp) }
            }
        }
    }
}

/** One of them as it will look on paper, which is what it lies on in the dark as well; [plain] ones have no card of their own. */
@Composable
private fun StampCell(stamp: Stamp, modifier: Modifier, edge: Dp, plain: Boolean, onStamp: (Stamp) -> Unit) {
    val dark = LocalPalette.current.isDark
    Box(
        modifier.clip(MaterialTheme.shapes.small)
            .background(if (dark) Color(0xFFF3F0EA) else if (plain) Color.Transparent else panelColors().card)
            .semantics { contentDescription = stamp.says }
            .clickable(role = Role.Button) { onStamp(stamp) }
            .padding(edge),
        contentAlignment = Alignment.Center,
    ) {
        val px = thumbPx(if (stamp.kind == StampKind.MARK) 40.dp else 150.dp)
        val picture by produceState<ImageBitmap?>(null, stamp.id, px) { value = withContext(Dispatchers.Default) { runCatching { StampPainter.picture(stamp, px).asImageBitmap() }.getOrNull() } }
        picture?.let { Image(it, null, Modifier.rotate(stamp.tilt).matchParentSize(), contentScale = ContentScale.Fit) }
    }
}
