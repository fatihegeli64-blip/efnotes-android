package com.xnotes.core.model

import com.xnotes.core.geometry.Pt
import com.xnotes.core.geometry.Rect
import com.xnotes.core.pal.Renderer
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * Efnotes: the pictures of a pile nothing shows of. Photos laid over one another are the most a page
 * can ask of a painter, each read and drawn whole only for the next to go over it.
 */
object CoveredPictures {

    /**
     * Those of [items], bottom first, that [region] shows nothing of: a picture over them that [r]
     * fills with solid colour lies across all that would be seen. One alone has to do it, as two that
     * meet may leave a hairline between them.
     */
    fun of(items: List<CanvasItem>, region: Rect, r: Renderer): Set<CanvasItem> {
        if (items.count { it is ImageItem } < 2) return emptySet()
        val over = ArrayList<ImageItem>()
        var hidden: MutableSet<CanvasItem>? = null
        for (i in items.indices.reversed()) {
            val p = items[i] as? ImageItem ?: continue
            val seen = seen(p.paintBounds(), region) ?: continue
            if (over.any { it.covers(p.corners()) || it.covers(seen) }) {
                val h = hidden ?: Collections.newSetFromMap(IdentityHashMap<CanvasItem, Boolean>()).also { hidden = it }
                h.add(p)
            } else if (r.solid(p.image)) {
                over.add(p)
            }
        }
        return hidden ?: emptySet()
    }

    /** The corners of what [region] shows of [b], or null for nothing. */
    private fun seen(b: Rect, region: Rect): List<Pt>? {
        val l = max(b.left, region.left)
        val t = max(b.top, region.top)
        val r = min(b.right, region.right)
        val m = min(b.bottom, region.bottom)
        return if (r <= l || m <= t) null else listOf(Pt(l, t), Pt(r, t), Pt(r, m), Pt(l, m))
    }
}
