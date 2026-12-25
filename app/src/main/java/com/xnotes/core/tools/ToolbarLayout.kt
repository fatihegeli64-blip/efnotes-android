package com.xnotes.core.tools

/**
 * User-customisable toolbar layout: ordered [sections], each an ordered list of [ToolbarEntry].
 * Pure model (no Android, no JSON) so the add/remove/move/migration logic is unit-testable on
 * the JVM; the settings layer persists it and the UI renders from it.
 */

/** Every atomic, movable toolbar element. The three block ids each render a fixed multi-control
 *  cluster but move and hide as one unit. [id] is the persistence key (never rename without a
 *  migration); the tool ids match the matching [Tool.id]. */
enum class ToolbarItem(val id: String) {
    HOME("home"),
    SIDEBAR("sidebar"),
    PEN("pen"),
    PENCIL("pencil"),
    DASHED("dashed"),
    CALLIGRAPHY("calligraphy"),
    SPEED("speed"),
    TAPER("taper"),
    HIGHLIGHTER("highlighter"),
    ERASER("eraser"),
    PAN("pan"),
    SELECT("select"),
    LASSO("lasso"),
    SCREENSHOT("screenshot"),
    WAND("wand"),
    TAPE("tape"),
    SHAPE("shape"),
    RULER("ruler"),
    TEXT("text"),
    TEXT_BOX("text_box"),

    /** The text markup tool; only notes with a PDF show it. */
    MARKUP("markup"),
    IMAGE("image"),
    UNDO("undo"),
    REDO("redo"),
    COLORS("colors"),

    /** Notes only: opens and closes room on a page. Kept late, so a stored bar missing older items too still gets it right after the lasso. */
    INSERT_SPACE("insert_space"),

    /** Notes only: opens the side panel to search the note. */
    SEARCH("search"),

    /** Efnotes: opens the sticker library straight from the bar. */
    STICKER("sticker"),

    /** Efnotes: opens the photos straight from the bar. Kept after the sticker, which it stands beside. */
    PHOTO("photo"),

    /** Efnotes: opens the sticky notes straight from the bar. Kept last, so it stands right after the sticker on a stored bar too. */
    NOTE("note");

    companion object {
        fun fromId(id: String?): ToolbarItem? = entries.firstOrNull { it.id == id }
    }
}

data class ToolbarEntry(val item: ToolbarItem, val visible: Boolean = true)

data class ToolbarSection(val entries: List<ToolbarEntry>) {
    val visibleEntries: List<ToolbarEntry> get() = entries.filter { it.visible }
    val hasVisible: Boolean get() = entries.any { it.visible }
}

data class ToolbarLayout(val sections: List<ToolbarSection>) {

    /** Sections that paint on the real bar; a separator goes between consecutive ones. */
    val visibleSections: List<ToolbarSection> get() = sections.filter { it.hasVisible }

    fun addSection(): ToolbarLayout = copy(sections = sections + ToolbarSection(emptyList()))

    /**
     * Remove section [i], merging its entries into the previous section, or the next one when [i]
     * is the first. Order and visibility are preserved. No-op when only one section remains.
     */
    fun removeSection(i: Int): ToolbarLayout {
        if (sections.size <= 1 || i !in sections.indices) return this
        val target = if (i == 0) i + 1 else i - 1
        val moved = sections[i].entries
        val rebuilt = sections.mapIndexedNotNull { idx, sec ->
            when (idx) {
                i -> null
                target -> sec.copy(entries = if (target < i) sec.entries + moved else moved + sec.entries)
                else -> sec
            }
        }
        return copy(sections = rebuilt)
    }

    fun moveSection(from: Int, to: Int): ToolbarLayout {
        if (from !in sections.indices || to !in sections.indices || from == to) return this
        val list = sections.toMutableList()
        list.add(to, list.removeAt(from))
        return copy(sections = list)
    }

    /** The same bar with [item] hidden wherever it sits (Efnotes keeps colours in the pen menu). */
    fun hiding(item: ToolbarItem): ToolbarLayout =
        copy(sections = sections.map { sec -> sec.copy(entries = sec.entries.map { if (it.item == item) it.copy(visible = false) else it }) })

    fun toggleVisible(sectionIndex: Int, entryIndex: Int): ToolbarLayout {
        val sec = sections.getOrNull(sectionIndex) ?: return this
        val e = sec.entries.getOrNull(entryIndex) ?: return this
        val entries = sec.entries.toMutableList().also { it[entryIndex] = e.copy(visible = !e.visible) }
        return copy(sections = sections.toMutableList().also { it[sectionIndex] = sec.copy(entries = entries) })
    }

    /**
     * Move the entry at ([fromSection], [fromIndex]) to ([toSection], [toIndex]), keeping its
     * visibility. The target index is interpreted against the layout after the source is removed.
     */
    fun moveItem(fromSection: Int, fromIndex: Int, toSection: Int, toIndex: Int): ToolbarLayout {
        val src = sections.getOrNull(fromSection) ?: return this
        val entry = src.entries.getOrNull(fromIndex) ?: return this
        if (toSection !in sections.indices) return this
        val mutable = sections.map { it.entries.toMutableList() }.toMutableList()
        mutable[fromSection].removeAt(fromIndex)
        val adjusted = if (toSection == fromSection && toIndex > fromIndex) toIndex - 1 else toIndex
        mutable[toSection].add(adjusted.coerceIn(0, mutable[toSection].size), entry)
        return copy(sections = mutable.mapIndexed { idx, e -> sections[idx].copy(entries = e) })
    }

    /** Efnotes: the sticker button gets a section right after the one holding the eraser, the note and photo buttons with it. */
    fun withStickerAfterEraser(): ToolbarLayout {
        val stripped = sections.map { s -> s.copy(entries = s.entries.filter { it.item !in STICKER_SECTION }) }
            .filterIndexed { i, s -> s.entries.isNotEmpty() || sections[i].entries.isEmpty() }
        val at = stripped.indexOfFirst { s -> s.entries.any { it.item == ToolbarItem.ERASER } }
        if (at < 0) return this
        return copy(sections = stripped.toMutableList().also { it.add(at + 1, ToolbarSection(STICKER_SECTION.map { ToolbarEntry(it) })) })
    }

    /** Add any of [among] missing from this layout, visible, so the bar never goes stale
     *  across versions: an item with a designated neighbour ([INSERT_AFTER]) slots in right
     *  after it; anything else is appended to the last section. */
    fun withMissingItemsAppended(among: Set<ToolbarItem> = NOTE_ITEMS): ToolbarLayout {
        var layout = this
        for (item in ToolbarItem.entries) {
            if (item !in among) continue
            if (layout.sections.any { s -> s.entries.any { it.item == item } }) continue
            layout = layout.insertMissing(item)
        }
        return layout
    }

    private fun insertMissing(item: ToolbarItem): ToolbarLayout {
        // The dashed pen was the pencil until there was one: the pencil takes its place, on the bar or off it, and the dashes stand next.
        if (item == ToolbarItem.PENCIL) sections.forEachIndexed { si, sec ->
            val i = sec.entries.indexOfFirst { it.item == ToolbarItem.DASHED }
            if (i >= 0) {
                val entries = sec.entries.toMutableList().also { it.add(i, ToolbarEntry(item, sec.entries[i].visible)) }
                return copy(sections = sections.toMutableList().also { it[si] = sec.copy(entries = entries) })
            }
        }
        if (item in OWN_SECTION) return copy(sections = sections + ToolbarSection(listOf(ToolbarEntry(item))))
        for (anchor in INSERT_AFTER[item].orEmpty()) {
            sections.forEachIndexed { si, sec ->
                val i = sec.entries.indexOfFirst { it.item == anchor }
                if (i >= 0) {
                    val entries = sec.entries.toMutableList().also { it.add(i + 1, ToolbarEntry(item)) }
                    return copy(sections = sections.toMutableList().also { it[si] = sec.copy(entries = entries) })
                }
            }
        }
        val last = sections.last()
        return copy(sections = sections.dropLast(1) + last.copy(entries = last.entries + ToolbarEntry(item)))
    }

    companion object {
        /** Later-added items that belong beside an existing one in stored layouts, the first of these that is there. */
        private val INSERT_AFTER = mapOf(
            ToolbarItem.TEXT_BOX to listOf(ToolbarItem.TEXT),
            ToolbarItem.WAND to listOf(ToolbarItem.LASSO),
            ToolbarItem.TAPE to listOf(ToolbarItem.WAND),
            ToolbarItem.INSERT_SPACE to listOf(ToolbarItem.LASSO),
            ToolbarItem.MARKUP to listOf(ToolbarItem.TEXT_BOX),
            ToolbarItem.STICKER to listOf(ToolbarItem.IMAGE),
            // A canvas has no stickers on its bar.
            ToolbarItem.PHOTO to listOf(ToolbarItem.STICKER, ToolbarItem.IMAGE),
            ToolbarItem.NOTE to listOf(ToolbarItem.STICKER, ToolbarItem.IMAGE),
        )

        /** What stands together after the eraser. */
        private val STICKER_SECTION = listOf(ToolbarItem.STICKER, ToolbarItem.NOTE, ToolbarItem.PHOTO)

        /** Later-added items that join a stored bar as a section of their own at its end. */
        private val OWN_SECTION = setOf(ToolbarItem.SEARCH)

        /**
         * The two bars hold different things, so each has its own set and neither can be handed the
         * other's: text, the ruler and the page tools mean nothing on an unbounded canvas. An item
         * outside a layout's set is dropped on load rather than drawn as a dead chip.
         */
        val CANVAS_ITEMS: Set<ToolbarItem> = setOf(
            ToolbarItem.HOME,
            ToolbarItem.PEN, ToolbarItem.PENCIL, ToolbarItem.DASHED, ToolbarItem.CALLIGRAPHY, ToolbarItem.SPEED,
            ToolbarItem.TAPER, ToolbarItem.HIGHLIGHTER, ToolbarItem.ERASER,
            ToolbarItem.PAN, ToolbarItem.SELECT, ToolbarItem.LASSO, ToolbarItem.WAND,
            ToolbarItem.TAPE, ToolbarItem.SHAPE,
            ToolbarItem.IMAGE, ToolbarItem.PHOTO, ToolbarItem.COLORS, ToolbarItem.UNDO, ToolbarItem.REDO,
        )

        /** Everything the paged bar can hold: the whole enum. Page, zoom and view settings live behind the gear on both bars. */
        val NOTE_ITEMS: Set<ToolbarItem> = ToolbarItem.entries.toSet()

        /** The note bar as it ships; the gear after it is always on the bar, not part of the layout. */
        val DEFAULT: ToolbarLayout = of(
            listOf(ToolbarItem.HOME),
            listOf(ToolbarItem.SIDEBAR),
            listOf(
                ToolbarItem.PEN, ToolbarItem.PENCIL, ToolbarItem.DASHED, ToolbarItem.CALLIGRAPHY, ToolbarItem.SPEED,
                ToolbarItem.TAPER, ToolbarItem.HIGHLIGHTER, ToolbarItem.ERASER,
            ),
            STICKER_SECTION,
            listOf(ToolbarItem.PAN, ToolbarItem.SELECT, ToolbarItem.LASSO, ToolbarItem.INSERT_SPACE, ToolbarItem.SCREENSHOT),
            listOf(ToolbarItem.WAND, ToolbarItem.TAPE, ToolbarItem.SHAPE, ToolbarItem.RULER, ToolbarItem.TEXT, ToolbarItem.TEXT_BOX, ToolbarItem.MARKUP),
            listOf(ToolbarItem.IMAGE),
            listOf(ToolbarItem.COLORS),
            listOf(ToolbarItem.UNDO, ToolbarItem.REDO),
            listOf(ToolbarItem.SEARCH),
        ).hiding(ToolbarItem.COLORS)

        /** Mirrors the hardcoded canvas bar (see InfiniteToolbar.kt). */
        val CANVAS_DEFAULT: ToolbarLayout = of(
            listOf(ToolbarItem.HOME),
            listOf(
                ToolbarItem.PEN, ToolbarItem.PENCIL, ToolbarItem.DASHED, ToolbarItem.CALLIGRAPHY, ToolbarItem.SPEED,
                ToolbarItem.TAPER, ToolbarItem.HIGHLIGHTER, ToolbarItem.ERASER,
            ),
            listOf(ToolbarItem.PAN, ToolbarItem.SELECT, ToolbarItem.LASSO),
            listOf(ToolbarItem.WAND, ToolbarItem.TAPE, ToolbarItem.SHAPE),
            listOf(ToolbarItem.IMAGE, ToolbarItem.PHOTO),
            listOf(ToolbarItem.COLORS),
            listOf(ToolbarItem.UNDO, ToolbarItem.REDO),
        )

        private fun of(vararg groups: List<ToolbarItem>): ToolbarLayout =
            ToolbarLayout(groups.map { g -> ToolbarSection(g.map { ToolbarEntry(it) }) })

        /**
         * Build from raw (id, visible) pairs per section as read from storage: ids outside [among]
         * are dropped, duplicates keep their first occurrence, empty input falls back to [fallback],
         * and any item of [among] not present is appended so the bar never goes stale across
         * versions.
         */
        fun fromRaw(
            rawSections: List<List<Pair<String, Boolean>>>,
            among: Set<ToolbarItem> = NOTE_ITEMS,
            fallback: ToolbarLayout = DEFAULT,
        ): ToolbarLayout {
            if (rawSections.isEmpty()) return fallback
            val seen = LinkedHashSet<ToolbarItem>()
            val sections = rawSections.map { raw ->
                ToolbarSection(
                    raw.mapNotNull { (id, visible) ->
                        val item = ToolbarItem.fromId(id) ?: return@mapNotNull null
                        if (item !in among) return@mapNotNull null
                        if (!seen.add(item)) return@mapNotNull null
                        ToolbarEntry(item, visible)
                    },
                )
            }
            if (sections.all { it.entries.isEmpty() }) return fallback
            // A section emptied by dropped items goes with them; one stored empty is the user's and stays.
            val kept = sections.filterIndexed { i, s -> s.entries.isNotEmpty() || rawSections[i].isEmpty() }
            return ToolbarLayout(kept).withMissingItemsAppended(among)
        }
    }
}
