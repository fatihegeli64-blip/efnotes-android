package com.xnotes.planner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A planner's design is its look alone: the pages, and so the links and the bookmarks between them, are the same in every one. */
class PlannerDesignTest {

    private fun spec(kind: PlannerPdf.Kind, design: PlannerDesign) =
        PlannerPdf.Spec(kind = kind, name = "", cover = 0, year = 2027, budget = true, reading = true, pixels = true, design = design)

    @Test
    fun everyDesignHasTheSamePages() {
        for (design in PlannerDesign.values()) {
            // The cover, the year, the pixels, the books, a month with its habits and budget twelve times, the days and ten for notes.
            assertEquals(4 + 12 * 3 + 365 + 10, PlannerPdf.pageCount(spec(PlannerPdf.Kind.PLANNER, design)))
            assertEquals(2 + 12 + 365, PlannerPdf.pageCount(spec(PlannerPdf.Kind.DIARY, design)))
        }
    }

    @Test
    fun aPlannerIsClassicUntilAnotherDesignIsPicked() {
        assertEquals(PlannerDesign.CLASSIC, PlannerPdf.Spec(PlannerPdf.Kind.PLANNER, "", 0, 2027).design)
        assertNull(PlannerLook.of(PlannerDesign.CLASSIC))
    }
}
