package com.xnotes.core.model

import com.xnotes.core.geometry.Pt
import com.xnotes.core.stroke.Sample
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.sin

/** A press is turned away by a stroke's box first; what it picks must stay what the ink itself says. */
class StrokeContainsTest {

    private fun wave(r: Random, width: Double): Stroke {
        val x = r.nextDouble() * 200
        val y = r.nextDouble() * 200
        return Stroke(
            Tool.PEN, ToolConfig(baseWidth = width),
            List(30) { i -> Sample(x + i * 3.0, y + 25 * sin(i * 0.5), 0.2 + 0.8 * r.nextDouble()) }.toMutableList(),
        )
    }

    /** The ink's own answer, asked of its shape with no box in the way. */
    private fun truth(s: Stroke, p: Pt): Boolean {
        val g = s.geometry()
        for (i in 0 until g.pointCount) {
            val dx = p.x - g.cx(i)
            val dy = p.y - g.cy(i)
            if (g.hw(i) > 0.0 && dx * dx + dy * dy <= g.hw(i) * g.hw(i)) return true
        }
        return g.bodyContains(p)
    }

    @Test fun boxNeverChangesTheAnswer() {
        val r = Random(11)
        var hits = 0
        for (width in listOf(0.6, 3.0, 18.0)) repeat(12) {
            val s = wave(r, width)
            val b = s.bounds()
            repeat(1500) {
                val p = Pt(b.left - 3 + r.nextDouble() * (b.w + 6), b.top - 3 + r.nextDouble() * (b.h + 6))
                val want = truth(s, p)
                if (want) hits++
                assertEquals("$width at $p", want, s.contains(p))
            }
        }
        assertTrue("the points should land on ink too: $hits", hits > 500)
    }

    @Test fun aStrokeNotDrawnYetAnswersTheSame() {
        val r = Random(23)
        var hits = 0
        for (tool in listOf(Tool.PEN, Tool.PENCIL, Tool.DASHED, Tool.CALLIGRAPHY, Tool.SPEED, Tool.TAPER, Tool.HIGHLIGHTER)) for (width in listOf(0.6, 4.0, 40.0)) repeat(4) {
            val cfg = com.xnotes.core.tools.ToolDefaults.configFor(tool).copy(baseWidth = width)
            val n = if (it == 0) 1 else 24
            val s = Stroke(tool, cfg, List(n) { i -> Sample(50 + i * 4.0, 60 + 30 * sin(i * 0.7), 0.2 + 0.8 * r.nextDouble(), i * 9.0) }.toMutableList())
            val b = s.bounds()
            repeat(300) {
                val p = Pt(b.left - 4 + r.nextDouble() * (b.w + 8), b.top - 4 + r.nextDouble() * (b.h + 8))
                val want = truth(s, p)
                if (want) hits++
                s.invalidate()
                assertEquals("$tool $width at $p", want, s.contains(p))
            }
        }
        assertTrue("the points should land on ink too: $hits", hits > 500)
    }

    @Test fun aPressFarFromAStrokeDoesNotShapeIt() {
        val s = wave(Random(5), 3.0)
        assertFalse(s.contains(Pt(s.xAt(29) + 60, s.yAt(29))))
        assertFalse("its ribbon was worked out for nothing", s.hasGeometry)
        assertTrue(s.contains(Pt(s.geometry().cx(10), s.geometry().cy(10))))
    }

    @Test fun boxFollowsAMovedStroke() {
        val s = wave(Random(3), 6.0)
        val on = Pt(s.xAt(10), s.yAt(10))
        assertTrue(s.contains(on))
        s.translate(500.0, -40.0)
        assertFalse(s.contains(on))
        assertTrue(s.contains(Pt(on.x + 500.0, on.y - 40.0)))
    }
}
