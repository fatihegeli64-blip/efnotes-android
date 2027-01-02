package com.xnotes.core.model

/** Efnotes: what a folder's front or a cover is patterned with; the last two are what it is made of. */
enum class Motif(val id: String) {
    PLAIN("plain"),
    STRIPES("stripes"),
    DOTS("dots"),
    CHECKS("checks"),
    FLOWERS("flowers"),
    LEAVES("leaves"),
    WAVES("waves"),
    STARS("stars"),
    LINEN("linen"),
    KRAFT("kraft");

    companion object {
        fun fromId(id: String?): Motif = entries.find { it.id == id } ?: PLAIN
    }
}

/** What stands in the middle of a folder's front. */
enum class FolderTrim(val id: String) {
    NONE("none"),

    /** Its name on a label. */
    LABEL("label"),

    /** Its name typed on the front itself. */
    TYPED("typed"),
    RIBBON("ribbon"),
    STICKER("sticker");

    companion object {
        fun fromId(id: String?): FolderTrim = entries.find { it.id == id } ?: NONE
    }
}

/**
 * Efnotes: how a folder is dressed besides its colour. [sticker] is the picture a [FolderTrim.STICKER] shows, as the
 * text of its file, so that it goes wherever the folder does.
 */
data class FolderDress(val motif: Motif = Motif.PLAIN, val trim: FolderTrim = FolderTrim.NONE, val sticker: String? = null) {

    val plain: Boolean get() = motif == Motif.PLAIN && trim == FolderTrim.NONE

    /** As one line of text, which [read] makes the same of. */
    fun write(): String = buildList {
        if (motif != Motif.PLAIN) add("motif=${motif.id}")
        if (trim != FolderTrim.NONE) add("trim=${trim.id}")
        if (trim == FolderTrim.STICKER && sticker != null) add("sticker=$sticker")
    }.joinToString(";")

    companion object {
        /** What [write] wrote. What a later version adds is left out, and a sticker without its picture is none. */
        fun read(text: String?): FolderDress {
            if (text.isNullOrEmpty()) return FolderDress()
            val set = text.split(';').mapNotNull { s -> s.indexOf('=').takeIf { it > 0 }?.let { s.substring(0, it) to s.substring(it + 1) } }.toMap()
            val sticker = set["sticker"]?.takeIf { it.isNotEmpty() }
            val trim = FolderTrim.fromId(set["trim"]).takeIf { it != FolderTrim.STICKER || sticker != null } ?: FolderTrim.NONE
            return FolderDress(Motif.fromId(set["motif"]), trim, sticker.takeIf { trim == FolderTrim.STICKER })
        }
    }
}

/** How an item of the library looks there, apart from what is in it: the colour and the dress of a folder. */
data class ItemLook(val color: Rgba? = null, val dress: FolderDress = FolderDress()) {
    val plain: Boolean get() = color == null && dress.plain
}
