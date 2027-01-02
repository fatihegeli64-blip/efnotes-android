package com.xnotes.settings

/** Efnotes: what the library's books stand before, in the order the settings show them. */
enum class LibraryGround(val id: String) {
    /** The theme's own pale wash. */
    PLAIN("plain"),
    PAPER("paper"),
    LINEN("linen"),
    GRID("grid"),
    WATER("water"),

    /** A picture of one's own. */
    PHOTO("photo");

    companion object {
        fun fromId(id: String): LibraryGround = entries.find { it.id == id } ?: PLAIN
    }
}
