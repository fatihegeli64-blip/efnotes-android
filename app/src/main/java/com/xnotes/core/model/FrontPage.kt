package com.xnotes.core.model

import com.xnotes.core.history.AddPage
import com.xnotes.core.history.Command
import com.xnotes.core.history.CompositeCommand
import com.xnotes.core.history.DeletePage
import com.xnotes.core.history.DressPage
import java.io.File

/** How a note's first page looks, the [paper] it is on, and the pattern its cover is lined with until another is picked. */
enum class FrontDesign(val id: String, val paper: Rgba, val motif: Motif, val color: Rgba) {
    WREATH("wreath", Rgba(0xFF, 0xFD, 0xF8), Motif.FLOWERS, Rgba(0xD9, 0x8A, 0xA3)),
    CLASSIC("classic", Rgba(0xFB, 0xF5, 0xE6), Motif.LEAVES, Rgba(0xB0, 0x6A, 0x84)),
    PHOTO("photo", Rgba(0xFF, 0xFF, 0xFF), Motif.WAVES, Rgba(0x7F, 0xA9, 0xCF)),
    NIGHT("night", Rgba(0x1B, 0x1E, 0x33), Motif.STARS, Rgba(0x8F, 0x93, 0xC9)),
    BARE("bare", Rgba(0xFF, 0xFF, 0xFF), Motif.PLAIN, Rgba(0xA9, 0xA4, 0xB2)),
    LABEL("label", Rgba(0xFB, 0xE9, 0xEE), Motif.CHECKS, Rgba(0xD9, 0x8A, 0xA3));

    companion object {
        fun fromId(id: String?): FrontDesign? = entries.find { it.id == id }
    }
}

/**
 * Efnotes: the first page of a note, saying whose it is, and the inside of its cover beside it, in [motif] of [color].
 * Both are kept as pictures; this is kept with the first page's, so that they can be changed later. [title], the note's
 * name, only stands under a [photo].
 */
data class FrontPage(
    val design: FrontDesign,
    val name: String = "",
    val year: String = "",
    val title: String = "",
    val photo: File? = null,
    val motif: Motif = design.motif,
    val color: Rgba = design.color,
) {
    /** As one line of text, its photo aside, which [read] makes the same of. */
    fun write(): String = buildList {
        add("design=${design.id}")
        if (name.isNotEmpty()) add("name=" + escape(name))
        if (year.isNotEmpty()) add("year=" + escape(year))
        if (title.isNotEmpty()) add("title=" + escape(title))
        add("motif=${motif.id}")
        add("color=" + "%06x".format(color.toArgb() and 0xFFFFFF))
    }.joinToString(";")

    companion object {
        private fun escape(s: String) = s.replace("%", "%25").replace(";", "%3B").replace('\n', ' ')
        private fun plain(s: String?) = s.orEmpty().replace("%3B", ";").replace("%25", "%")

        /** What [write] wrote, with its [photo]; null when it is not that. What a later version adds is left out. */
        fun read(text: String?, photo: File? = null): FrontPage? {
            if (text.isNullOrEmpty()) return null
            val set = text.split(';').mapNotNull { s -> s.indexOf('=').takeIf { it > 0 }?.let { s.substring(0, it) to s.substring(it + 1) } }.toMap()
            val design = FrontDesign.fromId(set["design"]) ?: return null
            return FrontPage(
                design, plain(set["name"]), plain(set["year"]), plain(set["title"]), photo,
                motif = set["motif"]?.let { Motif.fromId(it) } ?: design.motif,
                color = set["color"]?.toIntOrNull(16)?.let { Rgba.fromArgb(it or (0xFF shl 24)) } ?: design.color,
            )
        }
    }
}

/**
 * Where a note's first page and the lining of its cover are: two pages like any other, right behind the cover, told by
 * their templates' ids. Always both, so the pages after them stay on the side they were on.
 */
object FrontPages {
    const val PAGE = "com.efnotes.front-page"
    const val LINING = "com.efnotes.cover-lining"

    /** The two, as each is dressed. */
    class Dress(val lining: PageStyle, val page: PageStyle)

    /** The two in a note, either of which may have been deleted. */
    class Found(val lining: Page?, val page: Page?)

    /** A page as [style] has it: its design runs to the paper's edge, whatever margins the pages have. */
    fun dressed(w: Double, h: Double, style: PageStyle) = Page(w, h, style = style, margins = PageMargins(0.0, 0.0, 0.0, 0.0))

    private fun firstAt(doc: Document) = if (doc.pages.firstOrNull()?.cover == true) 1 else 0

    /** What [doc] has of them, [idOf] giving the id of a template by its key. */
    fun of(doc: Document, idOf: (String) -> String?): Found {
        fun id(i: Int) = doc.pages.getOrNull(i)?.takeIf { it.pdfPage == null }?.style?.template?.let(idOf)
        val at = firstAt(doc)
        val lining = if (id(at) == LINING) doc.pages[at] else null
        val page = (if (lining == null) at else at + 1).let { if (id(it) == PAGE) doc.pages[it] else null }
        return Found(lining, page)
    }

    /** How many pages come before the first that is for writing: the cover and these two. */
    fun before(doc: Document, idOf: (String) -> String?): Int {
        val found = of(doc, idOf)
        val n = firstAt(doc) + listOfNotNull(found.lining, found.page).size
        return if (n < doc.pages.size) n else if (doc.pages.size > 1) firstAt(doc) else 0
    }

    /** What puts [dress] on them, or adds them, in the size of the page they come before; not done yet. Null when nothing changes. */
    fun command(doc: Document, dress: Dress, idOf: (String) -> String?): Command? {
        val found = of(doc, idOf)
        val at = firstAt(doc)
        val like = doc.pages.getOrNull(at) ?: doc.pages.firstOrNull() ?: return null
        val (w, h) = like.width to like.height
        fun put(has: Page?, index: Int, style: PageStyle): Command? = when {
            has == null -> AddPage(doc, dressed(w, h, style), index)
            has.style == style -> null
            else -> DressPage(has, PageDress.of(has), PageDress.design(style))
        }
        val steps = listOfNotNull(put(found.lining, at, dress.lining), put(found.page, at + 1, dress.page))
        return if (steps.isEmpty()) null else CompositeCommand(steps)
    }

    /** What takes them away; null when there are none, or when nothing would be left. */
    fun removal(doc: Document, idOf: (String) -> String?): Command? {
        val found = of(doc, idOf)
        val gone = listOfNotNull(found.page, found.lining)
        if (gone.isEmpty() || doc.pages.size <= gone.size) return null
        return CompositeCommand(gone.map { DeletePage(doc, it, doc.pages.indexOfFirst { p -> p === it }) })
    }
}
