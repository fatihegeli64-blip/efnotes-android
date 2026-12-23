package com.xnotes.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which way the library turns: into a folder, back out of it, or neither. */
class ShelfTurnTest {
    private val top = emptyList<String>()
    private val lessons = listOf("lessons")
    private val maths = listOf("lessons", "maths")

    @Test
    fun aFolderOpensOutOfItsOwnCover() {
        assertEquals(TurnWay.INTO, turnWay(top, lessons, covers = true))
        assertEquals(TurnWay.INTO, turnWay(lessons, maths, covers = true))
        // The drawer and Show in folder go down several at once.
        assertEquals(TurnWay.INTO, turnWay(top, maths, covers = true))
    }

    @Test
    fun goingBackPutsItsNotesIntoIt() {
        assertEquals(TurnWay.OUT_OF, turnWay(maths, lessons, covers = true))
        assertEquals(TurnWay.OUT_OF, turnWay(maths, top, covers = true))
    }

    @Test
    fun fromOneFolderToAnotherBesideItNothingComesOutOfAnything() {
        assertEquals(TurnWay.ASIDE, turnWay(maths, listOf("lessons", "physics"), covers = true))
        assertEquals(TurnWay.ASIDE, turnWay(lessons, listOf("recipes"), covers = true))
    }

    @Test
    fun placesThatAreNoFolderAndRowsOnlyFade() {
        assertEquals(TurnWay.ASIDE, turnWay(top, null, covers = true))
        assertEquals(TurnWay.ASIDE, turnWay(null, lessons, covers = true))
        assertEquals(TurnWay.ASIDE, turnWay(top, lessons, covers = false))
    }
}
