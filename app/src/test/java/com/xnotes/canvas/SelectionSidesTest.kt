package com.xnotes.canvas

import com.xnotes.core.geometry.Obb
import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.infinite.OverlayTessellator
import com.xnotes.core.model.Rgba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The marks on the sides of a selection that stretch. */
class SelectionSidesTest {

    private fun marks(box: Obb, dp: Double = 1.0, handles: List<ResizeHandle> = ResizeMath.obbHandles(box)) = SelectionChrome.sides(box, handles, dp)

    @Test
    fun eachSideHasOneHalfwayAlongIt() {
        val box = Obb.fromAabb(Rect(100.0, 200.0, 300.0, 120.0))
        val long = SelectionChrome.SIDE_DP - SelectionChrome.SIDE_THICK_DP
        val at = marks(box).associate { (a, b) -> ((a + b) / 2.0).let { it.x.toInt() to it.y.toInt() } to (b - a) }
        assertEquals(setOf(250 to 200, 250 to 320, 100 to 260, 400 to 260), at.keys)
        for (k in listOf(250 to 200, 250 to 320)) assertEquals(Pt(long, 0.0), at[k])
        for (k in listOf(100 to 260, 400 to 260)) assertTrue(abs(at[k]!!.x) < 1e-9 && abs(at[k]!!.y - long) < 1e-9)
    }

    @Test
    fun theyTurnWithTheBox() {
        val box = Obb(Pt(500.0, 500.0), 150.0, 60.0, 0.7)
        val ends = marks(box).flatten().map(box::worldToLocal)
        assertEquals(8, ends.size)
        for (p in ends) assertTrue("$p", abs(abs(p.x) - 150.0) < 1e-6 || abs(abs(p.y) - 60.0) < 1e-6)
    }

    /** As wide as it is on screen, a small sticker's handles already touch. */
    @Test
    fun aSideTooShortForOneHasNone() {
        val room = SelectionChrome.SIDE_ROOM_DP
        assertEquals(0, marks(Obb.fromAabb(Rect(0.0, 0.0, room - 1.0, room - 1.0))).size)
        assertEquals("the two long ones", 2, marks(Obb.fromAabb(Rect(0.0, 0.0, room + 1.0, room - 1.0))).size)
        assertEquals("zoomed out, a dp is more of the page", 0, marks(Obb.fromAabb(Rect(0.0, 0.0, room + 1.0, room + 1.0)), dp = 2.0).size)
    }

    /** What keeps its shape shows nothing to stretch it by, and a text box has its own two round ones. */
    @Test
    fun noneWithoutAllEightHandles() {
        val box = Obb.fromAabb(Rect(0.0, 0.0, 400.0, 400.0))
        val all = ResizeMath.obbHandles(box)
        assertEquals(0, marks(box, handles = all.filter { it.id in setOf(HandleId.TL, HandleId.TR, HandleId.BL, HandleId.BR) }).size)
        assertEquals(0, marks(box, handles = all.filter { it.id != HandleId.T && it.id != HandleId.B }).size)
    }

    @Test
    fun theInfiniteCanvasDrawsThemInTheFramesColour() {
        val box = Obb.fromAabb(Rect(0.0, 0.0, 200.0, 200.0))
        val accent = Rgba(205, 54, 109, 255)
        fun frame(sides: List<List<Pt>>) = OverlayTessellator.selection(box, 1.0, accent, 0.25, sides = sides)
        val bare = frame(emptyList())
        val worn = frame(marks(box))
        assertEquals("no part more to draw", bare.size, worn.size)
        assertEquals(accent, worn[0].color)
        assertTrue(worn[0].mesh.positions.size > bare[0].mesh.positions.size)
    }
}
