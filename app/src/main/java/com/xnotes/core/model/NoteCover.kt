package com.xnotes.core.model

import com.xnotes.core.history.AddPage
import com.xnotes.core.history.Command
import com.xnotes.core.history.DeletePage
import com.xnotes.core.history.DressPage
import com.xnotes.core.util.PlannerContents

/** Efnotes: what a note's cover is changed to. */
sealed class CoverChange {
    /** A cover design, set as [style] says. */
    class Wear(val style: PageStyle) : CoverChange()

    /** The one a ready-made planner or journal was made with. */
    data object Own : CoverChange()

    /** None at all. */
    data object None : CoverChange()
}

/** What a page shows behind its items: a page of the note's PDF, or paper of its own [style]. */
data class PageDress(val pdfPage: Int?, val pdfTurn: Int, val style: PageStyle, val margins: PageMargins, val markups: List<TextMarkup>) {
    fun put(page: Page) {
        page.pdfPage = pdfPage
        page.pdfTurn = pdfTurn
        page.style = style
        page.margins = margins
        page.markups = markups
    }

    companion object {
        /** A cover's design runs to the paper's edge, whatever margins the pages have. */
        private val NO_MARGINS = PageMargins(0.0, 0.0, 0.0, 0.0)

        fun of(page: Page) = PageDress(page.pdfPage, page.pdfTurn, page.style, page.margins, page.markups)

        fun design(style: PageStyle) = PageDress(null, 0, style, NO_MARGINS, emptyList())

        /** The first page of a planner's PDF is the cover it was made with. */
        fun own() = PageDress(OWN, 0, PageStyle(), PageMargins(), emptyList())

        const val OWN = 0
    }
}

/**
 * Efnotes: a note's cover is its first page, marked so. Changing it leaves whatever was written or stuck on
 * that page, and every page after it, as they are.
 */
object NoteCover {
    /** The cover of [doc], null without one. */
    fun of(doc: Document): Page? = doc.pages.firstOrNull()?.takeIf { it.cover }

    /** Whether [doc] is wearing the cover it was made with. */
    fun wearsOwn(doc: Document): Boolean = of(doc)?.pdfPage == PageDress.OWN

    /** Whether [doc] was made with a cover it can go back to, or still wears it. */
    fun hasOwn(doc: Document): Boolean {
        if (wearsOwn(doc)) return true
        val pdf = doc.pages.map { it.pdfPage }
        // A planner made without one has its first page's PDF page further in.
        if (pdf.all { it == null } || PageDress.OWN in pdf) return false
        return PlannerContents.of(doc.bookmarks.sortedBy { it.page }.map { it.label to it.page }, pdf) != null
    }

    /** What makes [change] to [doc], not done yet; null when there is nothing to change, or when only the cover would be left to take away. */
    fun command(doc: Document, change: CoverChange): Command? {
        val cover = of(doc)
        val dress = when (change) {
            is CoverChange.Wear -> PageDress.design(change.style)
            CoverChange.Own -> if (hasOwn(doc)) PageDress.own() else return null
            CoverChange.None -> return cover?.takeIf { doc.pages.size > 1 }?.let { DeletePage(doc, it, 0) }
        }
        if (cover != null) {
            val before = PageDress.of(cover)
            val same = if (change is CoverChange.Wear) before.pdfPage == null && before.style == change.style else before.pdfPage == PageDress.OWN
            return if (same) null else DressPage(cover, before, dress)
        }
        val first = doc.pages.firstOrNull()
        val (w, h) = first?.let { it.width to it.height } ?: PageSize.A4.pixels(Orientation.PORTRAIT, doc.dpi)
        val page = Page(w, h).also { it.cover = true }
        dress.put(page)
        return AddPage(doc, page, 0)
    }
}
