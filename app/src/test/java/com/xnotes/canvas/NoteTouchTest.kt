package com.xnotes.canvas

import com.xnotes.core.note.StickyNotes
import com.xnotes.core.FakeSurfaceFactory
import com.xnotes.core.FakeTextMeasurer
import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.history.History
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.Document
import com.xnotes.core.model.ImageData
import com.xnotes.core.model.ImageItem
import com.xnotes.core.model.Page
import com.xnotes.core.stroke.Sample
import com.xnotes.core.model.Stroke
import com.xnotes.core.tools.ToolConfig
import com.xnotes.core.note.NoteLook
import com.xnotes.core.note.NotePng
import com.xnotes.core.tools.Tool
import com.xnotes.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.cos
import kotlin.math.sin

/** A sticky note under fingers: it goes, grows, turns and leaves with all that lies on it. */
class NoteTouchTest {

    private val png = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB), "png", it) }.toByteArray()
    private val page = Page(1000.0, 1400.0, mutableListOf())
    private val next = Page(1000.0, 1400.0, mutableListOf())
    private val st = CanvasState(Document(mutableListOf(page, next)), FakeSurfaceFactory(), Palette.DEFAULT).apply {
        viewportW = 1000
        viewportH = 1200
        devicePxPerDp = 1.0
        relayout()
        zoom = 1.0
        scrollY = 200.0
        clampScroll()
    }
    private val history = History()
    private val ctrl = InteractionController(st, history, FakeTextMeasurer(), requestRender = {}, onSelectionMenu = {}).apply { setTool(Tool.PAN) }
    private val touch = Touches(ctrl)

    private val note = image(NotePng.marked(png, NoteLook()), Rect(400.0, 500.0, 200.0, 200.0))
    private val word = ink(430.0, 560.0, 520.0, 575.0)
    private val beside = ink(700.0, 560.0, 760.0, 575.0)

    init {
        page.items.addAll(listOf(note, word, beside))
    }

    private fun image(bytes: ByteArray, r: Rect) = ImageItem(ImageData(File.createTempFile("not", ".png").apply { deleteOnExit(); writeBytes(bytes) }, 40, 40), r)

    private fun ink(x0: Double, y0: Double, x1: Double, y1: Double) = Stroke(Tool.PEN, ToolConfig(baseWidth = 2.0)).apply {
        for (i in 0..6) addSample(Sample(x0 + (x1 - x0) * i / 6, y0 + (y1 - y0) * i / 6, 1.0, i * 8.0))
        finished = true
    }

    private fun at(p: Pt, on: Int = 0): Pt = st.contentToViewport(st.fromPageSpace(on, p))

    /** [word]'s first point as the note sees it, from its middle, in its own turn and size. */
    private fun place(): Pt {
        val c = note.rect.center
        val dx = word.xAt(0) - c.x
        val dy = word.yAt(0) - c.y
        val k = note.rect.w / 200.0
        return Pt((dx * cos(note.angle) + dy * sin(note.angle)) / k, (-dx * sin(note.angle) + dy * cos(note.angle)) / k)
    }

    private fun assertSelected(vararg items: CanvasItem) = assertEquals(items.toList(), ctrl.selectedItems())

    @Test
    fun movedByItsPaperItTakesTheWritingAlong() {
        ctrl.selectPlaced(0, listOf(note))
        assertSelected(note, word)
        val was = place()
        touch.press(0, at(Pt(580.0, 680.0))).drag(0 to at(Pt(480.0, 780.0))).lift(0)
        assertEquals(Rect(300.0, 600.0, 200.0, 200.0), note.rect)
        assertEquals(was.x, place().x, 1e-6)
        assertEquals(was.y, place().y, 1e-6)
        assertEquals("what is beside it stays", 700.0, beside.xAt(0), 0.0)
        history.undo()
        assertEquals(400.0, note.rect.left, 1e-9)
        assertEquals(430.0, word.xAt(0), 1e-6)
    }

    @Test
    fun letGoOnAnotherNoteItLiesOnTopOfItWithItsWriting() {
        val other = image(NotePng.marked(png, NoteLook()), Rect(700.0, 900.0, 200.0, 200.0))
        val others = ink(740.0, 1000.0, 860.0, 1015.0)
        page.items.addAll(listOf(other, others))
        ctrl.selectPlaced(0, listOf(note))
        touch.press(0, at(Pt(580.0, 680.0))).drag(0 to at(Pt(850.0, 1050.0))).lift(0)
        ctrl.clearSelection()
        assertEquals(listOf(beside, other, others, note, word), page.items.toList())
        // Each still has its own writing, though they lie over one another now.
        ctrl.selectPlaced(0, listOf(note))
        assertSelected(note, word)
        ctrl.clearSelection()
        history.undo()
        assertEquals(listOf(note, word, beside, other, others), page.items.toList())
        assertEquals(400.0, note.rect.left, 1e-9)
        assertEquals(430.0, word.xAt(0), 1e-6)
        history.redo()
        assertEquals(listOf(beside, other, others, note, word), page.items.toList())
    }

    @Test
    fun letGoOnThePagesWritingItCoversItAndDoesNotTakeIt() {
        ctrl.selectPlaced(0, listOf(note))
        touch.press(0, at(Pt(580.0, 680.0))).drag(0 to at(Pt(820.0, 680.0))).lift(0)
        ctrl.clearSelection()
        assertEquals(listOf(beside, note, word), page.items.toList())
        ctrl.selectPlaced(0, listOf(note))
        assertSelected(note, word)
    }

    @Test
    fun grownOverItsNeighbourItCoversItToo() {
        ctrl.selectPlaced(0, listOf(note))
        val mid = at(note.rect.center)
        touch.press(0, mid - Pt(80.0, 0.0)).press(1, mid + Pt(80.0, 0.0))
        touch.drag(0 to mid - Pt(200.0, 0.0), 1 to mid + Pt(200.0, 0.0), steps = 20).lift(1).lift(0)
        assertTrue("over its neighbour, to ${note.rect.right}", note.rect.right > beside.xAt(0) + 10.0)
        ctrl.clearSelection()
        assertEquals(listOf(beside, note, word), page.items.toList())
        history.undo()
        assertEquals(listOf(note, word, beside), page.items.toList())
    }

    @Test
    fun aStickerThereBeforeTheNoteLiesOnTopOfItWhenLetGoOnIt() {
        val sticker = image(png, Rect(700.0, 900.0, 80.0, 80.0))
        page.items.add(0, sticker)
        ctrl.selectPlaced(0, listOf(sticker))
        touch.press(0, at(Pt(740.0, 940.0))).drag(0 to at(Pt(540.0, 640.0))).lift(0)
        ctrl.clearSelection()
        assertEquals(listOf(note, word, beside, sticker), page.items.toList())
        // It is the note's from now on.
        ctrl.selectPlaced(0, listOf(note))
        assertSelected(note, word, sticker)
        ctrl.clearSelection()
        history.undo()
        assertEquals(listOf(sticker, note, word, beside), page.items.toList())
        assertEquals(700.0, sticker.rect.left, 1e-9)
    }

    @Test
    fun aStickerLargerThanTheNoteOrOverItsCornerLiesOnTopToo() {
        for (size in listOf(80.0, 320.0)) {
            val sticker = image(png, Rect(700.0, 900.0, size, size))
            page.items.clear()
            page.items.addAll(listOf(sticker, note, word))
            ctrl.selectPlaced(0, listOf(sticker))
            // Its top left corner ends up inside the note's lower right one.
            touch.press(0, at(Pt(720.0, 920.0))).drag(0 to at(Pt(600.0, 700.0))).lift(0)
            ctrl.clearSelection()
            assertEquals("$size", listOf(note, word, sticker), page.items.toList())
        }
    }

    @Test
    fun aPhotoMovedUnderTheNoteStuckOnItStaysUnderIt() {
        val photo = image(png, Rect(200.0, 300.0, 600.0, 600.0))
        page.items.add(0, photo)
        ctrl.selectPlaced(0, listOf(photo))
        touch.press(0, at(Pt(260.0, 360.0))).drag(0 to at(Pt(300.0, 400.0))).lift(0)
        ctrl.clearSelection()
        assertEquals(240.0, photo.rect.left, 1e-9)
        assertEquals(listOf(photo, note, word, beside), page.items.toList())
    }

    @Test
    fun aPhotoTheNoteOnlyLapsOverTheEdgeOfStaysUnderItToo() {
        val photo = image(png, Rect(550.0, 300.0, 600.0, 600.0))
        page.items.add(0, photo)
        ctrl.selectPlaced(0, listOf(photo))
        touch.press(0, at(Pt(1000.0, 800.0))).drag(0 to at(Pt(1020.0, 820.0))).lift(0)
        ctrl.clearSelection()
        assertEquals(570.0, photo.rect.left, 1e-9)
        assertEquals(listOf(photo, note, word, beside), page.items.toList())
    }

    @Test
    fun aStickerLeftHalfUnderTheNoteComesUpOnItAsSoonAsItIsMoved() {
        val sticker = image(png, Rect(560.0, 660.0, 80.0, 80.0))
        page.items.add(0, sticker)
        ctrl.selectPlaced(0, listOf(sticker))
        touch.press(0, at(Pt(620.0, 720.0))).drag(0 to at(Pt(640.0, 720.0))).lift(0)
        ctrl.clearSelection()
        assertEquals(listOf(note, word, beside, sticker), page.items.toList())
    }

    @Test
    fun aStickerLetGoAwayFromEveryNoteKeepsItsPlaceInTheOrder() {
        val sticker = image(png, Rect(700.0, 900.0, 80.0, 80.0))
        page.items.add(0, sticker)
        ctrl.selectPlaced(0, listOf(sticker))
        touch.press(0, at(Pt(740.0, 940.0))).drag(0 to at(Pt(640.0, 960.0))).lift(0)
        ctrl.clearSelection()
        assertEquals(listOf(sticker, note, word, beside), page.items.toList())
    }

    @Test
    fun itsBarOffersNoInkColourThoughTheWritingAloneDoes() {
        ctrl.selectPlaced(0, listOf(note))
        assertTrue(ctrl.noteAlone() && ctrl.selectionStyles().isEmpty())
        ctrl.selectPlaced(0, listOf(word))
        assertTrue(!ctrl.noteAlone())
        assertEquals(1, ctrl.selectionStyles().size)
    }

    @Test
    fun movedWhereNothingLiesHigherThePagesOrderStays() {
        ctrl.selectPlaced(0, listOf(note))
        touch.press(0, at(Pt(580.0, 680.0))).drag(0 to at(Pt(480.0, 780.0))).lift(0)
        ctrl.clearSelection()
        assertEquals(listOf(note, word, beside), page.items.toList())
    }

    @Test
    fun aPressOnTheWritingIsTheNotes() {
        ctrl.setTool(Tool.SELECT)
        touch.press(0, at(Pt(475.0, 567.5)), pen = true).lift(0)
        assertSelected(note, word)
        touch.wait(2_000).press(0, at(Pt(730.0, 567.5)), pen = true).lift(0)
        assertSelected(beside)
    }

    @Test
    fun twoFingersSizeAndTurnThemTogether() {
        ctrl.selectPlaced(0, listOf(note))
        val was = place()
        val mid = at(note.rect.center)
        fun to(gap: Double, deg: Double): Pair<Pt, Pt> = Math.toRadians(deg).let { r -> Pt(cos(r), sin(r)) * (gap / 2) }.let { mid - it to mid + it }
        to(160.0, 0.0).let { (a, b) -> touch.press(0, a).press(1, b) }
        for (d in 5..60 step 5) to(160.0 + d, d.toDouble()).let { (a, b) -> touch.drag(0 to a, 1 to b, steps = 3) }
        touch.lift(1).lift(0)
        assertTrue("turned ${note.angle}", note.angle > 0.6)
        assertTrue("grown ${note.rect.w}", note.rect.w > 220.0)
        assertEquals(was.x, place().x, 1e-3)
        assertEquals(was.y, place().y, 1e-3)
        assertEquals("the page kept still", 1.0, st.zoom, 1e-9)
    }

    @Test
    fun itCrossesToTheNextPageWithEverythingOrNotAtAll() {
        ctrl.selectPlaced(0, listOf(note))
        // Down until most of the note is on the next page, its first line still over the gap.
        val from = Pt(580.0, 680.0)
        val way = st.pageRects[1].top - st.pageRects[0].top - 600.0 + 30.0
        st.scrollY = 700.0
        touch.press(0, at(from)).drag(0 to at(from) + Pt(0.0, way)).lift(0)
        ctrl.clearSelection()
        assertEquals(listOf<CanvasItem>(beside), page.items.toList())
        assertEquals(listOf<CanvasItem>(note, word), next.items.toList())
        history.undo()
        assertEquals(setOf<CanvasItem>(note, word, beside), page.items.toSet())
        assertTrue(next.items.isEmpty())
    }

    @Test
    fun thrownAwayItGoesWithItsWritingAndUndoBringsBothBackInTheirPlaces() {
        ctrl.selectPlaced(0, listOf(note))
        ctrl.deleteSelection()
        assertEquals(listOf<CanvasItem>(beside), page.items.toList())
        history.undo()
        assertEquals(listOf<CanvasItem>(note, word, beside), page.items.toList())
    }

    @Test
    fun aStickerOnItIsPickedAloneAndDraggedOffIsNoLongerItsOwn() {
        val sticker = image(png, Rect(520.0, 620.0, 40.0, 40.0))
        page.items.add(sticker)
        ctrl.setTool(Tool.SELECT)
        touch.press(0, at(Pt(540.0, 640.0)), pen = true).drag(0 to at(Pt(840.0, 640.0))).lift(0)
        assertSelected(sticker)
        assertEquals(400.0, note.rect.left, 0.0)
        ctrl.selectPlaced(0, listOf(note))
        assertSelected(note, word)
    }

    @Test
    fun aLassoStillTakesTheWritingAlone() {
        ctrl.setTool(Tool.LASSO)
        val ring = listOf(Pt(420.0, 545.0), Pt(530.0, 545.0), Pt(530.0, 590.0), Pt(420.0, 590.0), Pt(420.0, 546.0))
        touch.press(0, at(ring[0]), pen = true)
        for (p in ring.drop(1)) touch.drag(0 to at(p), steps = 6)
        touch.lift(0)
        assertSelected(word)
    }

    @Test
    fun aLockedNoteAndItsWritingStayPut() {
        ctrl.selectPlaced(0, listOf(note))
        ctrl.lockSelection()
        assertTrue(note.locked && word.locked && !beside.locked)
        ctrl.setTool(Tool.SELECT)
        touch.press(0, at(Pt(475.0, 567.5)), pen = true).lift(0)
        assertTrue(ctrl.selectedItems().isEmpty())
        // Let go again, by the note alone, it takes its writing along as before.
        ctrl.unlockItem(note)
        assertTrue(!note.locked && !word.locked)
        ctrl.selectPlaced(0, listOf(note))
        assertSelected(note, word)
        history.undo()
        assertTrue(note.locked && word.locked)
    }

    /** A page full of notes and handwriting: picking a note up is one frame's work, whatever else is on the page. */
    @Test
    fun onACrowdedPagePickingANoteIsQuick() {
        val notes = (0 until 60).map { i -> image(NotePng.marked(png, NoteLook()), Rect(20.0 + i % 8 * 120.0, 20.0 + i / 8 * 160.0, 110.0, 110.0)) }
        page.items.clear()
        page.items.addAll(notes)
        for (k in 0 until 6_000) {
            val r = notes[k % 60].rect
            page.items.add(ink(r.left + 10.0 + k / 60 % 8 * 11.0, r.top + 10.0 + k / 480 * 7.0, r.left + 18.0 + k / 60 % 8 * 11.0, r.top + 14.0 + k / 480 * 7.0))
        }
        ctrl.selectPlaced(0, listOf(notes[0]))
        assertEquals(101, ctrl.selectedItems().size)
        val took = (1..9).map { n -> System.nanoTime().let { t -> ctrl.selectPlaced(0, listOf(notes[n])); (System.nanoTime() - t) / 1e6 } }.sorted()[4]
        println("60 not, 6000 çizgi: nota dokunmak ${"%.1f".format(took)} ms")
        assertTrue("took $took ms", took < 60.0)
        // Everything on it picked and moved: what lies on what is asked at the press and at the lift, once each.
        ctrl.selectAll()
        val moved = (1..9).map { n ->
            val from = at(Pt(500.0, 400.0))
            System.nanoTime().let { t -> touch.wait(2_000).press(0, from).drag(0 to from + Pt(if (n % 2 == 0) 6.0 else -6.0, 9.0), steps = 2).lift(0); (System.nanoTime() - t) / 1e6 }
        }.sorted()[4]
        println("60 not, 6000 çizgi: hepsini taşımak ${"%.1f".format(moved)} ms")
        assertTrue("took $moved ms", moved < 120.0)
        // The writing alone, among notes that stay: each line is held against each note, at the press and at the lift.
        val lines = page.items.filterTo(HashSet<CanvasItem>()) { it is Stroke }
        val asked = (1..9).map {
            System.nanoTime().let { t -> StickyNotes.raised(lines, page.items, StickyNotes.bearing(lines, page.items)); (System.nanoTime() - t) / 1e6 }
        }.sorted()[4]
        println("60 not, 6000 çizgi: yalnız yazıyı taşırken sıra sorusu ${"%.1f".format(asked)} ms")
        assertTrue("took $asked ms", asked < 60.0)
    }
}
