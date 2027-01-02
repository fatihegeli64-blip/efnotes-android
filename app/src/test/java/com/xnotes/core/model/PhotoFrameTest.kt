package com.xnotes.core.model

import com.xnotes.core.geometry.Flip
import com.xnotes.core.geometry.Rect
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoFrameTest {

    private val shapes = listOf(4000.0 to 3000.0, 3000.0 to 4000.0, 1000.0 to 1000.0, 3200.0 to 900.0, 700.0 to 2400.0)

    private fun near(a: Rect, b: Rect, slack: Double = 1e-6) =
        assertTrue("$a / $b", abs(a.x - b.x) < slack && abs(a.y - b.y) < slack && abs(a.w - b.w) < slack && abs(a.h - b.h) < slack)

    @Test
    fun theWindowLiesInThePlateAndTheShadowHasRoom() {
        for (f in PhotoFrame.entries) for ((w, h) in shapes) {
            val l = FrameLayout(f, w, h)
            val what = "${f.id} $w x $h"
            assertTrue(what, l.window.left >= l.plate.left && l.window.top >= l.plate.top && l.window.right <= l.plate.right + 1e-9 && l.window.bottom <= l.plate.bottom + 1e-9)
            assertTrue(what, l.plate.left > 0 && l.plate.top > 0 && l.plate.right < l.w && l.plate.bottom < l.h)
            assertTrue(what, l.across in 0.01..1.0 + 1e-9 && l.down in 0.01..1.0 + 1e-9)
        }
    }

    @Test
    fun aPhonesPhotoLosesNothingInAPolaroidAndLittleInAStamp() {
        for ((w, h) in shapes.take(3)) {
            val p = FrameLayout(PhotoFrame.POLAROID, w, h)
            assertEquals(1.0, p.across, 1e-9)
            assertEquals(1.0, p.down, 1e-9)
            val s = FrameLayout(PhotoFrame.STAMP, w, h)
            assertTrue(s.across > 0.9 && s.down > 0.9)
        }
        assertEquals(1000.0, FrameLayout(PhotoFrame.ROUND, 3000.0, 1000.0).window.w, 1e-9)
    }

    @Test
    fun aStampHasWholeHolesAllRound() {
        for ((w, h) in shapes) FrameLayout(PhotoFrame.STAMP, w, h).let {
            assertTrue(it.holesAcross >= 5 && it.holesDown >= 5)
            assertEquals(it.holesAcross * it.unit, it.plate.w, 1e-6)
            assertEquals(it.holesDown * it.unit, it.plate.h, 1e-6)
        }
    }

    @Test
    fun theFilmsHolesRunAlongThePhotosLongerSide() {
        FrameLayout(PhotoFrame.FILM, 4000.0, 3000.0).let { assertTrue(it.window.top - it.plate.top > it.window.left - it.plate.left) }
        FrameLayout(PhotoFrame.FILM, 3000.0, 4000.0).let { assertTrue(it.window.top - it.plate.top < it.window.left - it.plate.left) }
    }

    @Test
    fun aFrameTakenOffLeavesThePhotoWhereItWas() {
        val box = Rect(120.0, 340.0, 400.0, 300.0)
        for (f in PhotoFrame.entries) for (angle in listOf(0.0, 0.4, -2.1)) {
            val l = FrameLayout(f, 4000.0, 3000.0)
            near(box, l.within(l.around(box, angle), angle, Flip.NONE))
        }
        // The window's middle is the photo's.
        val p = FrameLayout(PhotoFrame.POLAROID, 4000.0, 3000.0)
        val a = p.around(box, 0.0)
        assertEquals(box.centerY, a.y + p.window.centerY * a.h / p.h, 1e-9)
        assertEquals(box.centerX, a.x + p.window.centerX * a.w / p.w, 1e-9)
    }

    @Test
    fun aFramedPhotoStaysOnItsPaper() {
        val paper = Rect(0.0, 0.0, 1000.0, 1400.0)
        near(Rect(0.0, 0.0, 1000.0, 1000.0), FrameLayout.kept(Rect(-100.0, -100.0, 1200.0, 1200.0), 0.0, paper))
        near(Rect(800.0, 0.0, 200.0, 200.0), FrameLayout.kept(Rect(900.0, -40.0, 200.0, 200.0), 0.0, paper))
        // One that stands on it is not moved.
        near(Rect(10.0, 20.0, 200.0, 300.0), FrameLayout.kept(Rect(10.0, 20.0, 200.0, 300.0), 0.0, paper))
        // On its end it is a hundred wide and three hundred high.
        val turned = FrameLayout.kept(Rect(0.0, 0.0, 300.0, 100.0), Math.PI / 2, paper)
        near(Rect(0.0, 100.0, 300.0, 100.0), turned)
    }

    @Test
    fun theRecipeComesBackAsItWas() {
        for (r in listOf(
            FrameRecipe(PhotoFrame.POLAROID, "Bahar 2027 · çiçek", 90, Flip.X, Rect(0.1, 0.2, 0.5, 0.25)),
            FrameRecipe(PhotoFrame.OLD, "", 0, Flip.NONE, null),
        )) assertEquals(r, FrameRecipe.read(r.write()))
        assertEquals("iki satır", FrameRecipe.read(FrameRecipe(PhotoFrame.STAMP, "iki\nsatır", 0, Flip.NONE, null).write())?.words)
        assertNull(FrameRecipe.read("gold\n0\n00\n\n"))
        assertNull(FrameRecipe.read(""))
    }

    @Test
    fun undoGivesBackThePhotoAsItStood() {
        val photo = ImageData(File("a"), 40, 30)
        val item = ImageItem(photo, Rect(1.0, 2.0, 30.0, 40.0), orientation = 90, angle = 0.3, flip = Flip.Y, part = Rect(0.0, 0.0, 0.5, 0.5))
        val framed = ImageData(File("b"), 60, 60)
        val cmd = com.xnotes.core.history.Reframe(item, PictureLook.of(item), PictureLook(framed, Rect(0.0, 0.0, 50.0, 50.0), 0, Flip.NONE, null))
        cmd.redo()
        assertSame(framed, item.image)
        assertEquals(0, item.orientation)
        assertNull(item.part)
        cmd.undo()
        assertSame(photo, item.image)
        assertEquals(Rect(1.0, 2.0, 30.0, 40.0), item.rect)
        assertEquals(90, item.orientation)
        assertEquals(Flip.Y, item.flip)
        assertEquals(Rect(0.0, 0.0, 0.5, 0.5), item.part)
        assertEquals(0.3, item.angle, 0.0)
    }
}
