package com.xnotes.core.text

import com.xnotes.core.history.BoxBase
import com.xnotes.core.history.Command
import com.xnotes.core.history.CompositeCommand
import com.xnotes.core.history.RebaseBox
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TextItem
import com.xnotes.core.pal.FontFace

/**
 * Efnotes: a text box as the Metin menu writes it: plain lines in one hand and one ink. Put back, they change
 * no more of the box than was changed in the menu, so what a word or a line has of its own (bold, a list, a
 * heading) stays on it.
 */
object BoxWords {
    /** Whether plain lines can stand for all there is in [flow]. A table, code, a rule or a formula is written with the caret. */
    fun fit(flow: TextFlow): Boolean =
        flow.paragraphs.none { p -> p.table != null || p.codeLang != null || p.rule || p.runs.any { it.style.math } }

    fun of(box: TextItem): String = box.flow.plainText()

    /** The hand and the ink [box] begins in, which the menu shows as its own. */
    fun face(box: TextItem): FontFace = FlowEditor(box.flow).styleAtRangeStart(all(box)).face ?: box.flow.defaultFace
    fun color(box: TextItem): Rgba = FlowEditor(box.flow).styleAtRangeStart(all(box)).color ?: box.rgba

    /**
     * Write [words] in [box], in [face] and [color] where they are not what it has. Null when nothing is
     * different. The caller sets the box's text afresh.
     */
    fun rewrite(box: TextItem, words: String, face: FontFace, color: Rgba): Command? {
        val newFace = face.takeIf { it != face(box) }
        val newColor = color.takeIf { it != color(box) }
        val typed = retype(box.flow, words)
        if (newFace == null && newColor == null) return typed
        // What a run has of its own would hide the change.
        val bare = FlowEditor(box.flow).setCharStyle(all(box)) { it.copy(face = if (newFace != null) null else it.face, color = if (newColor != null) null else it.color) }
        val old = BoxBase.of(box)
        val new = old.copy(face = newFace ?: old.face, color = newColor ?: old.color)
        val base = if (new == old) null else RebaseBox(box, old, new).also { it.redo() }
        return listOfNotNull(typed, bare, base).let { if (it.isEmpty()) null else CompositeCommand(it) }
    }

    /** Only the words that are not the same are written again, the last of them first so the places before them hold. */
    private fun retype(flow: TextFlow, words: String): Command? {
        val was = flow.plainText()
        if (was == words) return null
        val steps = changes(was, words).asReversed().mapNotNull { (from, to, text) ->
            FlowEditor(flow).replaceRange(FlowRange(flow.posAtGlobal(from), flow.posAtGlobal(to)), text).first
        }
        return steps.singleOrNull() ?: CompositeCommand(steps)
    }

    /** From [was] to [now]: each stretch of [was] that goes, from its start to its end, and what comes in its place. */
    private fun changes(was: String, now: String): List<Triple<Int, Int, String>> {
        val head = was.commonPrefixWith(now).length
        val tail = was.substring(head).commonSuffixWith(now.substring(head)).length
        val a = WORD.findAll(was.substring(head, was.length - tail)).map { it.value }.toList()
        val b = WORD.findAll(now.substring(head, now.length - tail)).map { it.value }.toList()
        val whole = listOf(Triple(head, was.length - tail, now.substring(head, now.length - tail)))
        if (a.size.toLong() * b.size > MOST) return whole
        // How many words the rests of the two have in common, from each word on.
        val same = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed()) {
            same[i][j] = if (a[i] == b[j]) same[i + 1][j + 1] + 1 else maxOf(same[i + 1][j], same[i][j + 1])
        }
        val out = ArrayList<Triple<Int, Int, String>>()
        var i = 0
        var j = 0
        var at = head
        while (i < a.size || j < b.size) {
            val from = at
            val text = StringBuilder()
            while (i < a.size && j < b.size && a[i] != b[j] || (i < a.size) != (j < b.size)) {
                if (j >= b.size || i < a.size && same[i + 1][j] >= same[i][j + 1]) at += a[i++].length else text.append(b[j++])
            }
            if (at > from || text.isNotEmpty()) out += Triple(from, at, text.toString())
            while (i < a.size && j < b.size && a[i] == b[j]) {
                at += a[i++].length
                j++
            }
        }
        return out
    }

    /** A word, a stretch of blank or the end of a line. */
    private val WORD = Regex("\\n|[^\\S\\n]+|\\S+")
    private const val MOST = 4_000_000L

    private fun all(box: TextItem) = FlowRange(FlowPos.START, box.flow.endPos())
}
