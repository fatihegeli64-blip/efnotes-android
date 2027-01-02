package com.xnotes.core.model

import java.io.File

/** What a cover's name stands on. */
enum class CoverTag(val id: String) {
    CLASSIC("classic"),
    OVAL("oval"),
    PLAIN("plain"),
    RIBBON("ribbon"),

    /** The cloth itself. */
    NONE("none");

    companion object {
        fun fromId(id: String?): CoverTag = entries.find { it.id == id } ?: NONE
    }
}

/** How a cover's name is lettered: [font] is one of the app's own, whose letters stand [size] high on a cover 200 wide. */
enum class Lettering(val id: String, val font: String, val size: Float, val bold: Boolean = false) {
    HAND("hand", "Caveat", 29f, bold = true),
    ELEGANT("elegant", "Dancing Script", 27f),
    BOOK("book", "Playfair Display", 22f),
    PLAIN("plain", "Roboto", 20f),
    ROUND("round", "Comfortaa", 19f),
    NARROW("narrow", "Amatic SC", 34f, bold = true);

    companion object {
        fun fromId(id: String?): Lettering = entries.find { it.id == id } ?: ELEGANT
    }
}

/** How photos lie on a cover; [photos] of them at once. */
enum class PhotoLayout(val id: String, val photos: Int = 1) {
    FULL("full"),
    WINDOW("window"),
    OVAL("oval"),
    POLAROID("polaroid"),
    HALF("half"),
    COLLAGE("collage", 4),
    STRIP("strip"),
    FRAME("frame");

    companion object {
        fun fromId(id: String?): PhotoLayout? = entries.find { it.id == id }
    }
}

/**
 * Efnotes: a cover made in the app: cloth of [color] with a pattern and its name on a label, or with photos in a
 * [layout]. [year] stands under a strip of photos. The cover itself is kept as one picture; this is kept beside it, so
 * that it can be changed later.
 */
data class CoverArt(
    val color: Rgba,
    val title: String = "",
    val lettering: Lettering = Lettering.ELEGANT,
    val motif: Motif = Motif.PLAIN,
    val tag: CoverTag = CoverTag.OVAL,
    val layout: PhotoLayout? = null,
    val photos: List<File> = emptyList(),
    val sticker: File? = null,
    val year: Int = 0,
) {
    /** As one line of text, its pictures aside, which [read] makes the same of. */
    fun write(): String = buildList {
        add("color=" + "%06x".format(color.toArgb() and 0xFFFFFF))
        if (title.isNotEmpty()) add("title=" + title.replace("%", "%25").replace(";", "%3B").replace('\n', ' '))
        add("letters=${lettering.id}")
        if (motif != Motif.PLAIN) add("motif=${motif.id}")
        add("tag=${tag.id}")
        if (layout != null) add("layout=${layout.id}")
        if (layout == PhotoLayout.STRIP && year > 0) add("year=$year")
    }.joinToString(";")

    companion object {
        /** What [write] wrote, with its [photos] and its [sticker]; null when it is not that. What a later version adds is left out. */
        fun read(text: String?, photos: List<File> = emptyList(), sticker: File? = null): CoverArt? {
            if (text.isNullOrEmpty()) return null
            val set = text.split(';').mapNotNull { s -> s.indexOf('=').takeIf { it > 0 }?.let { s.substring(0, it) to s.substring(it + 1) } }.toMap()
            val rgb = set["color"]?.toIntOrNull(16) ?: return null
            val layout = PhotoLayout.fromId(set["layout"]).takeIf { photos.isNotEmpty() }
            return CoverArt(
                color = Rgba.fromArgb(rgb or (0xFF shl 24)),
                title = set["title"].orEmpty().replace("%3B", ";").replace("%25", "%"),
                lettering = Lettering.fromId(set["letters"]),
                motif = Motif.fromId(set["motif"]),
                tag = CoverTag.fromId(set["tag"]),
                layout = layout,
                photos = if (layout == null) emptyList() else photos,
                sticker = sticker,
                year = set["year"]?.toIntOrNull() ?: 0,
            )
        }
    }
}
