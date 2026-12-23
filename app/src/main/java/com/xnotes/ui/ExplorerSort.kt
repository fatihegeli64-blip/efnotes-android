package com.xnotes.ui

import com.xnotes.core.util.NaturalOrder
import com.xnotes.settings.ExplorerSortKey

/**
 * Orders explorer entries: folders first when [foldersFirst] (rendered on their own), then files,
 * with the chosen [key]/[descending] sort applied within each group. [createdOf] supplies the
 * creation time (see [com.xnotes.platform.CreationTimeStore]); it breaks ties on the modified/size
 * keys, and name is the final ascending tiebreaker so the order is always stable. [modifiedOf] is when it
 * was last written in, for a caller that knows better than the listing; see [writtenBy].
 *
 * Pure (no Android), so it's unit-tested directly on [BrowseEntry] lists.
 */
internal fun explorerComparator(
    key: ExplorerSortKey,
    descending: Boolean,
    foldersFirst: Boolean = true,
    modifiedOf: (BrowseEntry) -> Long = { it.modified },
    createdOf: (BrowseEntry) -> Long,
): Comparator<BrowseEntry> {
    val base: Comparator<BrowseEntry> = when (key) {
        ExplorerSortKey.NAME -> compareBy(NaturalOrder) { it.name }
        ExplorerSortKey.MODIFIED -> compareBy({ modifiedOf(it) }, { createdOf(it) })
        ExplorerSortKey.CREATED -> compareBy({ createdOf(it) }, { modifiedOf(it) })
        ExplorerSortKey.SIZE -> compareBy({ it.size }, { createdOf(it) })
    }
    val within = (if (descending) base.reversed() else base).thenBy(NaturalOrder) { it.name }
    if (!foldersFirst) return within
    return Comparator { a, b ->
        when {
            a.isDir && !b.isDir -> -1
            !a.isDir && b.isDir -> 1
            else -> within.compare(a, b)
        }
    }
}

/** When an entry was last written in: as its file says, or later by [sent], for one whose save is still on its way. */
internal fun writtenBy(sent: Map<String, Long>): (BrowseEntry) -> Long =
    if (sent.isEmpty()) { e -> e.modified } else { e -> maxOf(e.modified, sent[e.documentUri] ?: 0L) }
