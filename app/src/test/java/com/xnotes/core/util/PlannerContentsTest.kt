package com.xnotes.core.util

import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlannerContentsTest {

    private fun name(m: Month, turkish: Boolean = true) = PlannerMarks.month(m, if (turkish) PlannerMarks.TURKISH else java.util.Locale.ENGLISH)

    /** A planner as PlannerPdf lays it out: cover, year, then each month with its [trackers] and days, then ten note pages. */
    private fun planner(leap: Boolean, trackers: Int, turkish: Boolean = true): Pair<List<Pair<String, Int>>, Int> {
        val marks = arrayListOf(PlannerMarks.year(turkish) to 1)
        var at = 2
        for (m in Month.entries) {
            marks += name(m, turkish) to at
            at += 1 + trackers + m.length(leap)
        }
        marks += (if (turkish) "Notlar" else "Notes") to at
        return marks to at + 10
    }

    @Test
    fun everyDayOfTheYearHasItsPage() {
        for (leap in listOf(false, true)) for (trackers in 0..2) for (turkish in listOf(true, false)) {
            val (marks, count) = planner(leap, trackers, turkish)
            val c = PlannerContents.of(marks, List(count) { it })!!
            assertEquals(14, c.entries.size)
            for (e in c.entries) {
                val m = e.month ?: continue
                assertEquals("$m leap $leap trackers $trackers", m.length(leap), e.days.size)
                assertEquals(e.page + 1 + trackers, e.days.first())
                assertEquals(e.days.first() + e.days.size - 1, e.days.last())
            }
            assertEquals(emptyList<Int>(), c.entries.first().days)
            assertEquals(emptyList<Int>(), c.entries.last().days)
        }
    }

    @Test
    fun aJournalOfOneMonthEndsWithItsPdf() {
        for (m in Month.entries) {
            val days = m.length(true)
            val c = PlannerContents.of(listOf(name(m) to 1), List(days + 2) { it })!!
            assertEquals(List(days) { 2 + it }, c.entries.single().days)
        }
    }

    @Test
    fun pagesPutInAndTakenOutMoveTheDays() {
        val (marks, count) = planner(leap = false, trackers = 1)
        // A blank page after 1 January (page 4), and 3 January gone.
        val pdf: List<Int?> = buildList { for (i in 0 until count) { if (i != 6) add(i); if (i == 4) add(null) } }
        val moved = marks.map { (label, page) -> label to page }
        val c = PlannerContents.of(moved, pdf)!!
        assertEquals(listOf(4, 6, -1, 7), c.entries[1].days.take(4))
    }

    @Test
    fun aMonthWhoseMarkIsGoneIsLeftOut() {
        val (marks, count) = planner(leap = false, trackers = 2)
        val c = PlannerContents.of(marks.filter { it.first != "Şubat" }, List(count) { it })!!
        assertEquals(listOf(Month.JANUARY, Month.MARCH), c.entries.mapNotNull { it.month }.take(2))
        assertEquals(31, c.entries[1].days.size)
        assertEquals(c.entries[1].page + 3, c.entries[1].days.first())
        assertEquals(c.entries[2].page + 3, c.entries[2].days.first())
    }

    @Test
    fun anotherNoteIsNoPlanner() {
        assertNull(PlannerContents.of(emptyList(), List(20) { it }))
        assertNull(PlannerContents.of(listOf("Sınav tarihleri" to 3, "Notlar" to 5), List(20) { it }))
        // A notebook's own bookmark that happens to be called after a month marks no page of a PDF.
        assertNull(PlannerContents.of(listOf("Mart" to 3), List(20) { null }))
        // A month too short of pages opens on none.
        val c = PlannerContents.of(listOf("Mart" to 3), List(20) { it })
        assertNotNull(c)
        assertEquals(emptyList<Int>(), c!!.entries.single().days)
    }

    @Test
    fun thePageBelongsToTheMonthBefore() {
        val (marks, count) = planner(leap = false, trackers = 0)
        val c = PlannerContents.of(marks, List(count) { it })!!
        assertEquals(-1, c.entryAt(0))
        assertEquals(0, c.entryAt(1))
        assertEquals(1, c.entryAt(c.entries[1].days.last()))
        assertEquals(2, c.entryAt(c.entries[2].page))
    }
}
