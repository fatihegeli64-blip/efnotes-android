package com.xnotes.core.text

import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Pt
import com.xnotes.core.model.Rgba
import com.xnotes.core.model.TextItem
import com.xnotes.core.pal.FontFace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A box's words put back from the Metin menu change no more of it than was changed there. */
class BoxWordsTest {

    private val ink = Rgba(200, 30, 90)
    private val hand = FontFace("Caveat")

    private fun box(text: String) = TextItem(Pt.ZERO, text = text, rgba = ink, pointSize = 20.0, face = hand, measurer = FakeTextMeasurer(), autoWidth = true)

    /** Every letter with the marks of its own, as "text{b}" runs, a line each. */
    private fun shape(b: TextItem) = b.flow.paragraphs.joinToString("/") { p -> p.runs.joinToString("") { r -> r.text + if (r.style.bold) "{b}" else "" } }

    private fun put(b: TextItem, words: String, face: FontFace = BoxWords.face(b), color: Rgba = BoxWords.color(b)) =
        BoxWords.rewrite(b, words, face, color).also { b.reflow() }

    @Test
    fun aBoldWordStaysBoldWhereTheRestIsCorrected() {
        val b = box("yarın saat dokuzda")
        FlowEditor(b.flow).setCharStyle(FlowRange(FlowPos(0, 6), FlowPos(0, 10))) { it.copy(bold = true) }
        val cmd = put(b, "bugün saat dokuzda buluşalım")
        assertEquals("bugün saat{b} dokuzda buluşalım", shape(b))
        cmd!!.undo()
        assertEquals("yarın saat{b} dokuzda", shape(b))
        cmd.redo()
        assertEquals("bugün saat{b} dokuzda buluşalım", shape(b))
    }

    /** Whatever is made of whatever, the box reads as the menu did, and one step brings it back. */
    @Test
    fun anythingBecomesAnything() {
        val parts = listOf("bir", "iki", "üç", " ", "  ", "\n", "\n\n", "😀", "bir iki", ".")
        val dice = java.util.Random(7)
        fun some() = (0 until dice.nextInt(12)).joinToString("") { parts[dice.nextInt(parts.size)] }
        repeat(600) {
            val was = some()
            val now = some()
            val b = box(was)
            val n = b.flow.endPos()
            if (was.isNotEmpty()) FlowEditor(b.flow).setCharStyle(FlowRange(FlowPos.START, n)) { s -> s.copy(italic = dice.nextBoolean()) }
            val look = shape(b)
            val cmd = put(b, now)
            assertEquals(now, b.flow.plainText())
            cmd?.undo()
            assertEquals(was, b.flow.plainText())
            assertEquals(look, shape(b))
            cmd?.redo()
            assertEquals(now, b.flow.plainText())
        }
    }

    @Test
    fun aListStaysAListAndGrowsByItsLines() {
        val b = box("süt\nekmek")
        FlowEditor(b.flow).setParaStyle(FlowRange(FlowPos.START, b.flow.endPos())) { it.list = ListKind.CHECK }
        FlowEditor(b.flow).toggleChecked(0)
        put(b, "süt\npeynir\nekmek")
        assertEquals(listOf("süt", "peynir", "ekmek"), b.flow.paragraphs.map { it.plainText() })
        assertTrue(b.flow.paragraphs.all { it.list == ListKind.CHECK })
        assertEquals(listOf(true, false, false), b.flow.paragraphs.map { it.checked })
    }

    @Test
    fun linesComeAndGo() {
        val b = box("bir\niki\nüç")
        val cmd = put(b, "bir üç")
        assertEquals("bir üç", b.flow.plainText())
        cmd!!.undo()
        b.reflow()
        assertEquals("bir\niki\nüç", b.text)
        put(b, "")
        assertEquals("", b.flow.plainText())
    }

    @Test
    fun aPictureLetterIsNeverCutInTwo() {
        val b = box("iyi geceler 😀")
        put(b, "iyi geceler 😁!")
        assertEquals("iyi geceler 😁!", b.flow.plainText())
        assertTrue(b.flow.paragraphs[0].runs.none { it.text.first().isLowSurrogate() || it.text.last().isHighSurrogate() })
    }

    @Test
    fun aNewHandAndInkReachTheWordsThatHadTheirOwn() {
        val b = box("mavi bir gün")
        FlowEditor(b.flow).setCharStyle(FlowRange(FlowPos(0, 0), FlowPos(0, 4))) { it.copy(color = Rgba(0, 0, 255), face = FontFace.MONO, bold = true) }
        assertEquals("the menu shows what they begin with", Rgba(0, 0, 255), BoxWords.color(b))
        assertEquals(FontFace.MONO, BoxWords.face(b))
        val cmd = put(b, b.flow.plainText(), FontFace("Pacifico"), ink)
        assertTrue(b.flow.paragraphs[0].runs.all { it.style.color == null && it.style.face == null })
        assertEquals(FontFace("Pacifico"), b.face)
        assertEquals(ink, b.rgba)
        assertEquals("mavi{b} bir gün", shape(b))
        cmd!!.undo()
        assertEquals(Rgba(0, 0, 255), BoxWords.color(b))
        assertEquals(hand, b.flow.defaultFace)
    }

    @Test
    fun anInkThatFollowsThePaperGoesOnDoingSo() {
        val b = box("not").also { it.color = null }
        put(b, "notlar")
        assertNull(b.color)
        assertNull(put(b, "notlar"))
    }

    @Test
    fun whatPlainLinesCannotHoldIsLeftToTheCaret() {
        assertTrue(BoxWords.fit(box("düz\nyazı").flow))
        val code = box("x = 1").also { it.flow.paragraphs[0].codeLang = "" }
        assertFalse(BoxWords.fit(code.flow))
        val rule = box("").also { it.flow.paragraphs[0].rule = true }
        assertFalse(BoxWords.fit(rule.flow))
        val sum = box("a+b")
        FlowEditor(sum.flow).setCharStyle(FlowRange(FlowPos.START, sum.flow.endPos())) { it.copy(math = true) }
        assertFalse(BoxWords.fit(sum.flow))
    }
}
