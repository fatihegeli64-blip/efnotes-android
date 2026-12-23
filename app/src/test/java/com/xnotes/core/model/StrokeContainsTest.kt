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

    @Test fun boxFollowsAMovedStroke() {
        val s = wave(Random(3), 6.0)
        val on = Pt(s.xAt(10), s.yAt(10))
        assertTrue(s.contains(on))
        s.translate(500.0, -40.0)
        assertFalse(s.contains(on))
        assertTrue(s.contains(Pt(on.x + 500.0, on.y - 40.0)))
    }
}
