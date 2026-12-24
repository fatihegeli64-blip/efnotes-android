package com.xnotes.ui

/**
 * One line of the Pages tab: the pages [first] to [last], two side by side as an open notebook shows them, or
 * one: a cover [alone] in the middle, or the last page with none beside it.
 */
internal data class PageLine(val first: Int, val last: Int, val alone: Boolean = false) {
    val pages: IntRange get() = first..last
    val paired: Boolean get() = last > first

    /** The gap nearest [x], a share of the line's width: the index of the page behind it, one past [last] for the line's end. */
    fun gapAt(x: Float): Int = when {
        alone -> if (x < 0.5f) first else first + 1
        x < 0.25f -> first
        !paired || x < 0.75f -> first + 1
        else -> first + 2
    }
}

/** [count] pages in lines of two; [coverAlone] has the first stand by itself, so 2-3, 4-5 lie side by side. */
internal fun pageLines(count: Int, coverAlone: Boolean): List<PageLine> = buildList {
    var at = 0
    if (coverAlone && count > 0) add(PageLine(at, at++, alone = true))
    while (at < count) {
        add(PageLine(at, minOf(at + 1, count - 1)))
        at += 2
    }
}

/** Which of [pageLines] page [index] lies on. */
internal fun pageLineOf(index: Int, coverAlone: Boolean): Int = if (coverAlone) (index + 1) / 2 else index / 2
