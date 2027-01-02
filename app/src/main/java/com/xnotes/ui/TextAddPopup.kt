package com.xnotes.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.BoxDefaults
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TextItem
import com.xnotes.core.pal.FontFace
import com.xnotes.settings.ToolbarPosition
import com.xnotes.ui.glass.LocalPopover
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.textFaint
import com.xnotes.ui.theme.toComposeColor

/**
 * What the Metin menu holds: the words, and the look they go on the page with. They come as large as they are
 * written in the menu, [SIZE] on the screen, and are sized on the page, by two fingers or a corner.
 */
internal data class TextDraft(val text: String = "", val face: FontFace = FontFace.SANS, val color: Rgba = EFNOTES_INKS.first()) {
    /** The look alone, as the settings keep it. */
    val look: BoxDefaults get() = BoxDefaults(face, SIZE.toDouble(), color)

    companion object {
        const val SIZE = 28

        /** An empty draft in [look], the one last written with; as it first comes when null. */
        fun of(look: BoxDefaults?): TextDraft = if (look == null) TextDraft() else TextDraft(face = look.face, color = look.color ?: EFNOTES_INKS.first())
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
internal fun textInks(inks: List<Rgba>): List<Rgba> = inks.dropLast(1) + Rgba(255, 255, 255)

private const val STYLES_ACROSS = 5
private val WORDS_WIDTH = 360.dp

/** Words already on page [page], [item], the Metin menu was opened to correct, and what it makes of them in [draft]. */
internal class WordsOn(val page: Int, val item: TextItem, val was: TextDraft) {
    var draft by mutableStateOf(was)
}

/** The Metin button's popup: the menu that writes, and by its chip the page text's own settings in its place. */
@Composable
internal fun TextToolPopup(editor: Editor, onDismiss: () -> Unit) {
    var settings by remember { mutableStateOf(false) }
    if (settings) return TextToolConfigPopup(editor, onDismiss)
    val on = editor.wordsOn
    val paged = remember { editor.hasPageText }
    if (on != null) return TextAddMenu(
        on.draft, editor.recentColors, stringResource(R.string.done),
        typing = true, onDraft = { on.draft = it }, onDone = onDismiss, onDismiss = onDismiss,
    )
    TextAddMenu(
        editor.textDraft, editor.recentColors, stringResource(R.string.text_add),
        onDraft = { editor.textDraft = it },
        // Only a note with text of its own on its pages has a use for them.
        onSettings = if (paged) ({ settings = true }) else null,
        onDone = {
            onDismiss()
            editor.addDraftedText()
        },
        onDismiss = onDismiss,
    )
}

/**
 * The Metin menu that corrects words, over the page: only while the bar has no Metin button for it to come
 * out of, being folded away, scrolled off or arranged without one.
 */
@Composable
internal fun WordsHost(editor: Editor, modifier: Modifier) {
    if (editor.wordsOn == null || editor.wordsDoors.isNotEmpty()) return
    // As wide as the menu, which starts where this does. A folded bar's pill hangs from the middle of the top, over what else lies there.
    val pill = if (editor.tray.barCollapsed && LocalToolbarLook.current.position == ToolbarPosition.TOP) PILL_DEPTH else 0.dp
    Box(modifier.padding(top = pill + 8.dp).size(WORDS_WIDTH * OPENED_SCALE, 1.dp)) { CompositionLocalProvider(LocalPopover provides true) { TextToolPopup(editor, editor::endWords) } }
}

/**
 * Metin, as in the first Efnotes: write, choose the hand and the ink, and put it on the page with the button
 * named [done]. With [typing] the keys are up from the start.
 */
@Composable
internal fun TextAddMenu(
    draft: TextDraft, recents: List<Rgba>, done: String, typing: Boolean = false, onDraft: (TextDraft) -> Unit,
    onSettings: (() -> Unit)? = null, onDone: () -> Unit, onDismiss: () -> Unit,
) {
    ToolMenu(
        stringResource(R.string.tool_text), onDismiss, width = WORDS_WIDTH,
        action = { Capsule(done, kind = CapsuleKind.AHEAD, enabled = draft.text.isNotBlank(), height = 38.dp, onClick = onDone) },
    ) {
        TextAddField(draft, typing) { onDraft(draft.copy(text = it)) }
        PanelCaption(stringResource(R.string.font)) { CaptionValue(TEXT_STYLES.firstOrNull { it.first == draft.face }?.let { stringResource(it.second) } ?: fontLabel(draft.face)) }
        PanelCard(padding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
        PanelCaption(stringResource(R.string.colour))
        PanelCard(padding = NO_ROOM) { EfnotesInkGrid(draft.color, recents, textInks(LocalInks.current)) { onDraft(draft.copy(color = it)) } }
        if (onSettings != null) PanelCard(padding = NO_ROOM) { DoorLine(stringResource(R.string.text_settings), onClick = onSettings) }
    }
}

/** The words as they will look: in their own hand and ink, as large as they come on the page. */
@Composable
private fun TextAddField(draft: TextDraft, typing: Boolean, onText: (String) -> Unit) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    val points = TextDraft.SIZE.sp
    val family = draft.face.toComposeFamily()
    // Ink as light as the card would vanish while it is written, so the card goes dark under it.
    val pale = draft.color.r + draft.color.g + draft.color.b > 690
    val focus = remember { FocusRequester() }
    LaunchedEffect(typing) { if (typing) runCatching { focus.requestFocus() } }
    // What is typed is the field's own: a menu gets its words back a moment later, and a key pressed meanwhile would be
    // lost over them. The caret starts after what is there already.
    var field by remember { mutableStateOf(TextFieldValue(draft.text, TextRange(draft.text.length))) }
    BasicTextField(
        value = field,
        onValueChange = {
            val typed = it.text != field.text
            field = it
            if (typed) onText(it.text)
        },
        textStyle = TextStyle(color = draft.color.toComposeColor(), fontSize = points, lineHeight = points * 1.3f, fontFamily = family),
        minLines = 2,
        maxLines = 4,
        cursorBrush = SolidColor(palette.accent.toComposeColor()),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 92.dp)
                    .clip(shape)
                    .background(if (pale) Color(0xFF6B5B66) else cardFill())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                contentAlignment = Alignment.TopStart,
            ) {
                if (field.text.isEmpty()) Text(stringResource(R.string.text_add_hint), color = palette.textFaint.toComposeColor(), fontSize = points, lineHeight = points * 1.3f, fontFamily = family, maxLines = 2)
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
    val shape = MaterialTheme.shapes.extraSmall
    val name = stringResource(style?.second ?: R.string.text_all_fonts)
    Box(
        modifier
            .height(46.dp)
            .clip(shape)
            .background(chosenWash(on))
            .semantics { contentDescription = name }
            .selectable(on, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val ink = chosenInk(on)
        if (style != null) Text("Aa", color = ink, style = TextStyle(fontFamily = style.first.toComposeFamily(), fontSize = 23.sp), maxLines = 1)
        else Icon(XnotesIcons.moreH, null, tint = ink, modifier = Modifier.size(22.dp))
    }
}
