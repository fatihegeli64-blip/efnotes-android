package com.xnotes.canvas

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The thickness of a book seen from a little below: how much of its leaves shows past the pages on
 * top, and how its boards lie under them. Everything is in book units, [PAGE] of them to a page's
 * width, so a book looks the same on every screen and grows with the zoom like the pages on it.
 *
 * Only numbers; [BookArt] draws them.
 */
internal object BookDepth {
    /** A page's width in units, when two show side by side. */
    const val PAGE = 338.0

    /** A page shown alone is larger on the same screen, so its book's edges are taken smaller by this. */
    private const val ALONE = 0.55

    /** How far a height shows below its page, for each unit it shows beside it. */
    const val FALL = 0.62

    /** How far the eye stands below straight above: a height lifts what is on it by this much. */
    const val TILT = 0.12

    /** How far the boards stand past the leaves, a board's thickness, and the binding of the closed book. */
    const val SQUARE = 3.6
    const val BOARD = 2.6
    const val SPINE = 6.0

    /** How far either side of the spine the boards slope from one side's height to the other's. */
    const val SLOPE = 17.0

    /** What shows of a year's leaves, and how many those are. */
    private const val FULL = 12.5
    private const val YEAR = 219.0
    private const val WHOLE = 1.09

    /** The units [leaves] lying in a stack show past the page on top of them. */
    fun reveal(leaves: Double): Double = if (leaves <= 0.0) 0.0 else min(FULL, FULL * (leaves / YEAR).pow(0.6))

    /** What shows of all the leaves of a book of [pages]: the same however it is opened, so its boards never grow. */
    fun whole(pages: Int): Double = WHOLE * reveal(pages / 2.0)

    /** What shows on either side of an open book. */
    class Stacks(val left: Double, val right: Double)

    /** The leaves either side of the spread whose pages are [left] and [right], of a book of [pages]. */
    fun open(pages: Int, left: Int, right: Int): Stacks {
        val l = reveal((left + 1) / 2.0)
        val r = reveal((pages - 1 - right) / 2.0)
        val all = whole(pages)
        return if (l + r <= 0.0) Stacks(all / 2, all / 2) else Stacks(all * l / (l + r), all * r / (l + r))
    }

    /** The leaves under a page lying alone: those after [page] when it is [bound] at its left, else those before it. */
    fun alone(pages: Int, page: Int, bound: Boolean): Double =
        WHOLE * reveal((if (bound) pages - 1 - page else page + 1) / 2.0)

    /** The room a book of [pages] takes beside its pages, whichever way its leaves lie, and below them. */
    fun side(pages: Int): Double = SQUARE + 0.2 + 0.985 * whole(pages)
    fun foot(pages: Int): Double = FALL * whole(pages) + SQUARE + BOARD + 2.0

    /** The length of a unit for a page of [w] by [h], one of [two] side by side or alone. */
    fun unit(w: Double, h: Double, two: Boolean): Double = min(w, h) / PAGE * (if (two) 1.0 else ALONE)

    /** 0..1 eased in and out. */
    fun ease(t: Double): Double = t.coerceIn(0.0, 1.0).let { it * it * (3.0 - 2.0 * it) }

    /** How far below the pages the boards lie, [x] from the spine, between stacks [left] and [right] of it. */
    fun fall(x: Double, left: Double, right: Double): Double =
        FALL * (left + (right - left) * ease(x / (2 * SLOPE) + 0.5))

    /** How deep the pages of a spread go into the binding, between stacks [left] and [right]. */
    fun dip(left: Double, right: Double): Double = 0.86 * FALL * min(left, right)

    /** How far a page sinks [x] from the spine, on its way [dip] deep into the binding. */
    fun sink(x: Double, dip: Double): Double = if (dip <= 0.0) 0.0 else dip * exp(-(abs(x) / (4.5 + 1.5 * dip)).pow(1.12))

    /** How strong the shade in the middle of a spread is over a stack of [stack], up to 1 for a thick one. */
    fun shade(stack: Double): Double = 0.42 + 0.58 * min(1.0, stack / 9.0)

    // The light stands up and to the left of the desk, for everything on it.

    /** The light on a cover's outside, turned [a] (0 lying shut, pi lying open). */
    fun outside(a: Double): Double = min(1.0, 0.5 + 0.5 * max(0.0, 0.35 * sin(a) + 0.94 * cos(a)) / 0.94)

    /** The light on its inside. */
    fun inside(a: Double): Double = 0.84 + 0.16 * max(0.0, -0.35 * sin(a) - 0.94 * cos(a)) / 0.94
}

/**
 * A cover turning with every leaf read so far: the book opening where it was left, or, with a single
 * leaf, at its beginning. The leaves go over as one block that is as thick as they are, and what is
 * still to read rises into the place they leave.
 *
 * In book units from the spine and the top of the page, [w] by [h] the page. Along the block, u runs
 * out from the spine and d down through it, from the page the book opens at (0) to the cover ([deep]).
 */
internal class BookBlock {
    var w = BookDepth.PAGE; private set
    var h = 540.0; private set

    /** How far it has turned: the angle, and its cosine and sine. */
    var angle = 0.0; private set
    var cos = 1.0; private set
    var sin = 0.0; private set

    /** How much of the block, and of the leaves left to read, shows now; and when open. */
    var shows = 0.0; private set
    var rest = 0.0; private set
    var openLeft = 0.0; private set

    /** The block's depth as it is seen from above, and its true thickness as it stands up. */
    var deep = 0.0; private set
    var thick = 0.0; private set

    /** 0 lying shut to 1 lying open, and how far the boards have come to slope into the spine. */
    var over = 0.0; private set
    var settled = 0.0; private set

    /** How far the page behind lies below the place it takes when open, and how much wider it seems. */
    var below = 0.0; private set
    var wider = 1.0; private set

    var x = 0.0; private set
    var y = 0.0; private set

    private var far = 1.0
    private var hinge = 0.0
    private var drop = 0.0
    private var flat = 0.0

    /** The block of the leaves before page [first] of [pages], [p] (0 shut .. 1 open) of the way over. */
    fun set(p: Double, w: Double, h: Double, pages: Int, first: Int) {
        val t = p.coerceIn(0.0, 1.0)
        this.w = w
        this.h = h
        val shut = BookDepth.whole(pages)
        val leaves = (first + 1) / 2.0
        val open = BookDepth.open(pages, first, first + 1)
        openLeft = open.left
        angle = turn(t)
        cos = cos(angle)
        sin = sin(angle)
        over = (1.0 - cos) / 2.0
        val part = min(1.0, leaves / max(1.0, pages / 2.0))
        shows = max(1e-3, mix(shut * part, open.left, over))
        rest = mix(shut * (1.0 - part), open.right, over)
        deep = shows * BookDepth.FALL / BookDepth.TILT
        thick = leaves * LEAF * w + BookDepth.BOARD
        far = 3.2 * max(w, h)
        below = deep * (1.0 - over) * BookDepth.TILT
        wider = 1.0 + shows * (1.0 - over) / w
        settled = BookDepth.ease((t - 0.15) / 0.36)
        hinge = 0.15 * (1.0 - BookDepth.ease((t - 0.30) / 0.18))
        drop = 0.0
        if (cos < 0.0) {
            // Down past upright, the cover's foot comes to meet the board that already lies at the spine.
            flat = BookDepth.ease(-cos)
            at(0.0, deep, coverFoot)
            drop = (spineFoot - y) * BookDepth.ease((t - 0.5) / 0.035)
        }
    }

    /** How far the leaves [d] deep in the block reach past its page. */
    fun past(d: Double): Double = shows * ((1.0 - d / deep) * (1.0 - over) + (d / deep) * over)

    /** The cover's free edge from the spine, its top and its foot. */
    val coverEdge: Double get() = w + past(deep) + BookDepth.SQUARE
    val coverTop: Double get() = COVER_TOP - (if (cos < 0.0) deep * BookDepth.TILT * BookDepth.ease(-cos) else 0.0)
    val coverFoot: Double get() = h + BookDepth.SQUARE - (if (cos < 0.0) 0.0 else 0.4)

    /** The foot of the board at the spine, under the leaves still to read. */
    val spineFoot: Double get() = h + below + BookDepth.SQUARE + boardFall(0.0)

    /** How far below its pages the board beside the block lies, [x] from the spine. */
    fun boardFall(x: Double): Double =
        BookDepth.fall(x, mix(rest, openLeft, settled), rest)

    /** How far the cover's foot bends down toward the spine, [u] along it. */
    fun bend(u: Double): Double {
        if (drop == 0.0) return 0.0
        val across = (1.0 - u / (w + shows + BookDepth.SQUARE)).coerceIn(0.0, 1.0)
        val near = (0.5 - u * (0.62 + 0.38 * -cos) / (2 * BookDepth.SLOPE)).coerceIn(0.0, 1.0)
        return drop * ((1.0 - flat) * across + flat * 2.0 * near * near * (3.0 - 2.0 * near))
    }

    /** Put the point [u] out along the block, [d] deep in it and [v] down it at ([x], [y]). */
    fun at(u: Double, d: Double, v: Double) {
        val out = u * cos - d * (thick / deep) * sin * (hinge + (1.0 - hinge) * (u / w).coerceIn(0.0, 1.0))
        val z = -deep * (1.0 - over) + u * sin + d * cos
        val near = far / (far - max(u, 0.0) * sin)
        x = out * near
        y = h / 2 + (v - h / 2 - z * BookDepth.TILT) * near
    }

    /** Whether the cover's outside still faces the eye. */
    val showsCover: Boolean get() = cos - thick * sin * (1.0 - hinge) / w >= 0.0

    companion object {
        /** A leaf's thickness as a share of its width: 0.1 mm of 148. */
        const val LEAF = 0.1 / 148

        const val COVER_TOP = -BookDepth.SQUARE - 0.6

        /** The angle of a cover [p] of the way over: half follows the finger across, half swings evenly. */
        fun turn(p: Double): Double = (0.5 * p + 0.5 * acos(1.0 - 2.0 * p.coerceIn(0.0, 1.0)) / PI) * PI

        private fun mix(a: Double, b: Double, t: Double) = a + (b - a) * t
    }
}
