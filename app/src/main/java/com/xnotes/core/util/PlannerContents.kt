package com.xnotes.core.util

import java.time.Month

/**
 * The contents of a ready-made planner or journal: its year, its months with the page of every day, its notes.
 * Its bookmarks name the months; the days fill each month's last pages, as [com.xnotes.planner.PlannerPdf] lays
 * them out, after the month itself and whatever trackers every month was given.
 */
class PlannerContents private constructor(val entries: List<Entry>) {

    /** One part of the planner at note page [page]; a month has its [days], each the note page it is on or -1 once that page is gone. */
    class Entry(val label: String, val page: Int, val month: Month?, val days: List<Int>)

    /** The entry page [page] belongs to, or -1 before the first. */
    fun entryAt(page: Int): Int = entries.indexOfLast { it.page <= page }

    companion object {
        /** The most trackers a month is given between its own page and its first day. */
        private const val MAX_TRACKERS = 2

        /**
         * The contents of a note with these [marks] (label and note page, in page order), each of its pages showing
         * the page of its PDF in [pdfPages]; null when it is no planner of ours.
         */
        fun of(marks: List<Pair<String, Int>>, pdfPages: List<Int?>): PlannerContents? {
            val seen = HashSet<Month>()
            val parts = marks.filter { (label, page) ->
                pdfPages.getOrNull(page) != null && (PlannerMarks.isPart(label) || PlannerMarks.monthOf(label)?.let(seen::add) == true)
            }
            if (seen.isEmpty()) return null
            val at = HashMap<Int, Int>()
            pdfPages.forEachIndexed { i, p -> if (p != null) at.putIfAbsent(p, i) }
            val starts = parts.map { pdfPages[it.second]!! }
            val months = parts.map { PlannerMarks.monthOf(it.first) }
            val end = at.keys.max() + 1
            // How many pages lie between a part and the next.
            val room = starts.indices.map { i -> (starts.filter { it > starts[i] }.minOrNull() ?: end) - starts[i] - 1 }
            // Every month has the same trackers, so the months whose length is known say how many.
            val trackers = months.indices.firstNotNullOfOrNull { i ->
                months[i]?.takeIf { it != Month.FEBRUARY }?.let { room[i] - it.minLength() }?.takeIf { it in 0..MAX_TRACKERS }
            } ?: 0
            return PlannerContents(
                parts.mapIndexed { i, (label, page) ->
                    val month = months[i]
                    val length = when (month) {
                        null -> 0
                        Month.FEBRUARY -> (room[i] - trackers).coerceIn(28, 29)
                        else -> month.minLength()
                    }
                    val days = if (month == null || room[i] < trackers + length) emptyList() else List(length) { at[starts[i] + 1 + trackers + it] ?: -1 }
                    Entry(label, page, month, days)
                },
            )
        }
    }
}
