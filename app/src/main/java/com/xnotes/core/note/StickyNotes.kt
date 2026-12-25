package com.xnotes.core.note

import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.model.AudioItem
import com.xnotes.core.model.CanvasItem
import com.xnotes.core.model.ImageItem

/**
 * Efnotes: what lies on a sticky note goes where the note goes. Nothing ties the two together: it is read off the
 * page each time a note is picked, so what is written on one belongs to it at once, and what is dragged off it,
 * alone, no longer does.
 */
object StickyNotes {

    fun isNote(item: CanvasItem): Boolean = item is ImageItem && item.image.note != null

    /** The note of [items], listed bottom to top, that [item] lies on: the topmost one under it. */
    fun under(item: CanvasItem, items: List<CanvasItem>): ImageItem? {
        if (!rides(item)) return null
        val at = items.indexOfFirst { it === item }
        for (i in at - 1 downTo 0) {
            val note = items[i]
            if (note is ImageItem && lies(item, note) && isNote(note)) return note
        }
        return null
    }

    /** What lies on [note] among [items], bottom to top. */
    fun on(note: ImageItem, items: List<CanvasItem>): List<CanvasItem> {
        val at = items.indexOfFirst { it === note }
        if (at < 0) return emptyList()
        val out = ArrayList<CanvasItem>()
        // The notes lying higher, met on the way up: what lies on one of them is that one's.
        val higher = ArrayList<ImageItem>(0)
        for (i in at + 1 until items.size) {
            val item = items[i]
            if (item is ImageItem && isNote(item)) higher.add(item)
            else if (rides(item) && lies(item, note) && higher.none { lies(item, it) }) out.add(item)
        }
        return out
    }

    /** For each of [picked] that notes standing higher among [items] lie over and are smaller than, as on a photo, those notes. */
    fun bearing(picked: Set<CanvasItem>, items: List<CanvasItem>): Map<CanvasItem, List<CanvasItem>> {
        if (items.none(::isNote)) return emptyMap()
        val out = HashMap<CanvasItem, ArrayList<CanvasItem>>()
        val under = ArrayList<CanvasItem>()
        for (item in items) {
            if (item in picked) { if (!isNote(item)) under.add(item) } else if (under.isNotEmpty() && isNote(item)) {
                val n = item.bounds()
                for (u in under) u.bounds().let { b -> if (b.w * b.h > n.w * n.h && b.intersects(n)) out.getOrPut(u) { ArrayList() }.add(item) }
            }
        }
        return out
    }

    /**
     * [items] with [picked], just let go, brought to the top in the order they were in; null when they lie right as
     * they are. A note put down lies on whatever it came down on, as one of paper does: what stood higher on the page
     * would show through it, and pass for its own. And whatever is put down on a note lies on that note, unless the
     * note lay on it already and is the smaller, by [bore]: a photo moved a little stays under the notes stuck on it.
     */
    fun raised(picked: Set<CanvasItem>, items: List<CanvasItem>, bore: Map<CanvasItem, List<CanvasItem>> = emptyMap()): List<CanvasItem>? {
        if (items.none(::isNote)) return null
        val notes = ArrayList<Pair<Int, Rect>>(0)
        val others = ArrayList<Pair<Int, CanvasItem>>()
        var lowest = Int.MAX_VALUE
        items.forEachIndexed { at, item ->
            if (item in picked) {
                if (isNote(item)) notes.add(at to item.bounds()) else others.add(at to item)
            } else if (notes.isNotEmpty() || others.isNotEmpty()) {
                val b = item.bounds()
                notes.firstOrNull { it.second.intersects(b) }?.let { lowest = minOf(lowest, it.first) }
                if (isNote(item)) others.firstOrNull { (_, o) -> o.bounds().intersects(b) && bore[o]?.any { it === item } != true }?.let { lowest = minOf(lowest, it.first) }
            }
        }
        if (lowest == Int.MAX_VALUE) return null
        return items.filterIndexed { at, item -> at < lowest || item !in picked } + items.filterIndexed { at, item -> at >= lowest && item in picked }
    }

    /** Notes lie side by side, never on each other, and a recording's pill, which cannot turn, stays with the page. */
    private fun rides(item: CanvasItem): Boolean = item !is AudioItem && !isNote(item)

    /** Whether [item] lies on [note]: its middle does, and most of it, so writing may run a little over the edge. */
    private fun lies(item: CanvasItem, note: ImageItem): Boolean {
        val b = item.bounds()
        if (!note.contains(b.center)) return false
        var on = 0
        for (i in 0..2) for (j in 0..2) if (note.contains(Pt(b.left + b.w * i / 2.0, b.top + b.h * j / 2.0))) on++
        return on >= MOST_OF_NINE
    }

    /** Of the nine points an item is felt at, its corners, its edges' middles and its own: over one edge three are off. */
    private const val MOST_OF_NINE = 6
}
