package com.xnotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.BoxDefaults
import com.xnotes.core.model.Rgba
import com.xnotes.core.pal.FontFace
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlin.math.roundToInt

/** What the Metin menu holds: the words, and the look they go on the page with. */
internal data class TextDraft(val text: String = "", val face: FontFace = FontFace.SANS, val color: Rgba = TEXT_INKS.first(), val size: Int = DEFAULT_SIZE) {
    /** The look alone, as the settings keep it. */
    val look: BoxDefaults get() = BoxDefaults(face, size.toDouble(), color)

    companion object {
        const val DEFAULT_SIZE = 22
        const val LEAST_SIZE = 12
        const val MOST_SIZE = 72

        /** An empty draft in [look], the one last written with; as it first comes when null. */
        fun of(look: BoxDefaults?): TextDraft = if (look == null) TextDraft() else TextDraft(
            face = look.face, color = look.color ?: TEXT_INKS.first(), size = look.sizePt.roundToInt().coerceIn(LEAST_SIZE, MOST_SIZE),
        )
    }
}

/** The nine writing styles of the first Efnotes, in its order, each under its own name. */
internal val TEXT_STYLES: List<Pair<FontFace, Int>> = listOf(
    FontFace.SANS to R.string.text_style_plain, FontFace("Caveat") to R.string.text_style_hand,
    FontFace("Dancing Script") to R.string.text_style_calligraphy, FontFace("Patrick Hand") to R.string.text_style_notebook,
    FontFace("Amatic SC") to R.string.text_style_title, FontFace("Pacifico") to R.string.text_style_retro,
    FontFace("Playfair Display") to R.string.text_style_elegant, FontFace("Comfortaa") to R.string.text_style_round,
    FontFace("Courier Prime") to R.string.text_style_typewriter,
)

/** The pens' inks, with white in place of the grey: words go on covers and photos too. */
internal val TEXT_INKS: List<Rgba> = EFNOTES_INKS.dropLast(1) + Rgba(255, 255, 255)

private const val STYLES_ACROSS = 5

/** The Metin button's popup: the menu that writes, and by its chip the page text's own settings in its place. */
@Composable
internal fun TextToolPopup(editor: Editor, onDismiss: () -> Unit) {
    var settings by remember { mutableStateOf(false) }
    if (settings) return TextToolConfigPopup(editor, onDismiss)
    TextAddMenu(
        editor.textDraft, editor.recentColors,
        onDraft = { editor.textDraft = it }, onSettings = { settings = true },
        onAdd = {
            onDismiss()
            editor.addDraftedText()
        },
        onDismiss = onDismiss,
    )
}

/** Metin, as in the first Efnotes: write, choose the hand, the ink and the size, and put it on the page. */
@Composable
internal fun TextAddMenu(draft: TextDraft, recents: List<Rgba>, onDraft: (TextDraft) -> Unit, onSettings: () -> Unit, onAdd: () -> Unit, onDismiss: () -> Unit) {
    ToolMenu(stringResource(R.string.tool_text), onDismiss, action = { SettingsChip(open = false, onSettings) }) {
        TextAddField(draft) { onDraft(draft.copy(text = it)) }
        PanelCard(padding = PaddingValues(start = 10.dp, top = 10.dp, end = 10.dp, bottom = 10.dp)) {
            PanelCaption(stringResource(R.string.font)) { CaptionValue(TEXT_STYLES.firstOrNull { it.first == draft.face }?.let { stringResource(it.second) } ?: fontLabel(draft.face)) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (TEXT_STYLES + null).chunked(STYLES_ACROSS).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { s ->
                            if (s != null) StyleTile(s, s.first == draft.face, Modifier.weight(1f)) { onDraft(draft.copy(face = s.first)) }
                            else AllFontsTile(draft.face, Modifier.weight(1f)) { onDraft(draft.copy(face = it)) }
                        }
                    }
                }
            }
        }
        MenuCard(buildList<MenuGroup> {
            add {
                Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 8.dp)) {
                    PanelCaption(stringResource(R.string.colour), Modifier.padding(horizontal = 6.dp))
                    EfnotesInkGrid(draft.color, recents, TEXT_INKS) { onDraft(draft.copy(color = it)) }
                }
            }
            add { MenuSlider(stringResource(R.string.caption_size), draft.size.toFloat(), TextDraft.LEAST_SIZE.toFloat()..TextDraft.MOST_SIZE.toFloat(), step = 1f) { onDraft(draft.copy(size = it.toInt())) } }
        })
        SheetButton(stringResource(R.string.text_add), Modifier.fillMaxWidth(), ButtonKind.CONFIRM, enabled = draft.text.isNotBlank(), onClick = onAdd)
    }
}

/** The words as they will look: their own hand and ink, at their own size up to what the field holds. */
@Composable
private fun TextAddField(draft: TextDraft, onText: (String) -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    val points = draft.size.coerceIn(16, 34).sp
    val family = draft.face.toComposeFamily()
    // Ink as light as the card would vanish while it is written, so the card goes dark under it.
    val pale = draft.color.r + draft.color.g + draft.color.b > 690
    BasicTextField(
        value = draft.text,
        onValueChange = onText,
        textStyle = TextStyle(color = draft.color.toComposeColor(), fontSize = points, lineHeight = points * 1.3f, fontFamily = family),
        minLines = 2,
        maxLines = 4,
        cursorBrush = SolidColor(palette.accent.toComposeColor()),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 84.dp)
                    .clip(shape)
                    .background(if (pale) Color(0xFF6B5B66) else cardFill())
                    .border(1.5.dp, palette.accent.toComposeColor(), shape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.TopStart,
            ) {
                if (draft.text.isEmpty()) Text(stringResource(R.string.text_add_hint), color = palette.textDim.toComposeColor(), fontSize = points, lineHeight = points * 1.3f, fontFamily = family, maxLines = 1)
                inner()
            }
        },
    )
}

/** The tile after the styles: every font there is, in a list out of it. It is the chosen one while [face] is none of the nine. */
@Composable
private fun AllFontsTile(face: FontFace, modifier: Modifier, onPick: (FontFace) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        StyleTile(null, TEXT_STYLES.none { it.first == face }, Modifier.fillMaxWidth()) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            FontMenuItems(current = face) {
                if (it != null) onPick(it)
                open = false
            }
        }
    }
}

/** One writing style, "Aa" in its own hand; none for the way to the others. */
@Composable
private fun StyleTile(style: Pair<FontFace, Int>?, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.small
    val name = stringResource(style?.second ?: R.string.text_all_fonts)
    Box(
        modifier
            .height(42.dp)
            .clip(shape)
            .background(if (on) palette.selectionBackground.toComposeColor() else panelColors().well)
            .semantics { contentDescription = name }
            .selectable(on, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val ink = (if (on) palette.selectionForeground else palette.text).toComposeColor()
        if (style != null) Text("Aa", color = ink, style = TextStyle(fontFamily = style.first.toComposeFamily(), fontSize = 21.sp), maxLines = 1)
        else Icon(XnotesIcons.moreH, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(20.dp))
    }
}
