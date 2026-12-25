package com.xnotes.core.note

/** How a sticky note's paper is cut and held. [w] and [h] are the paper's size, in the units the note is drawn in. */
enum class NoteShape(val id: String, val w: Float = 200f, val h: Float = 200f) {
    CLASSIC("classic"),
    CURL("curl"),
    TAPED("taped"),
    PINNED("pinned"),
    CLIPPED("clipped"),
    TORN("torn"),
    BUBBLE("bubble", h = 176f),
    TAG("tag", h = 60f);

    companion object {
        fun fromId(id: String?): NoteShape? = entries.firstOrNull { it.id == id }
    }
}

/** What is printed on a sticky note. */
enum class NoteSheet(val id: String) {
    PLAIN("plain"), LINES("lines"), GRID("grid"), DOTS("dots"), CHECKLIST("checklist");

    companion object {
        fun fromId(id: String?): NoteSheet? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Efnotes: a sticky note as it is chosen: its cut, its print and its paper's colour, [rgb] as 0xRRGGBB. On the page
 * it is a picture like any sticker, so no file changes shape for it; [text], kept inside that picture, is what tells
 * it from the others.
 */
data class NoteLook(val shape: NoteShape = NoteShape.CLASSIC, val sheet: NoteSheet = NoteSheet.PLAIN, val rgb: Int = COLOURS.first()) {

    /** This look as one word for the settings and the picture. */
    val text: String get() = "1;${shape.id};${sheet.id};%06X".format(rgb and 0xFFFFFF)

    companion object {
        /** The papers a note comes in; any other colour can be mixed. */
        val COLOURS: List<Int> = listOf(0xFFE98A, 0xFFC4D3, 0xFFD0A3, 0xC4E7B8, 0xB9DBF5, 0xD7C9F3, 0xF6EFDF)

        /** The look [text] says, or null when it says none this app knows. */
        fun of(text: String?): NoteLook? {
            val p = text?.split(';') ?: return null
            if (p.size < 4 || p[0] != "1") return null
            return NoteLook(NoteShape.fromId(p[1]) ?: return null, NoteSheet.fromId(p[2]) ?: return null, p[3].toIntOrNull(16)?.and(0xFFFFFF) ?: return null)
        }
    }
}
