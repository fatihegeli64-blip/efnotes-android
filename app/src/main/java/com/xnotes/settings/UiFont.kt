package com.xnotes.settings

/**
 * Efnotes: what the app's own words are set in: its menus, windows and the library. The [file] is the
 * typeface's folder among the bundled ones, null for the system's; [scale] makes up for a face drawn small.
 * What is written in a note keeps the fonts it was given.
 */
enum class UiFont(val id: String, val file: String? = null, val scale: Float = 1f) {
    PLAIN("plain"),
    ROUND("round", "nunito"),
    BOOK("book", "lora"),
    HAND("hand", "patrick-hand", 1.08f);

    companion object {
        fun fromId(id: String): UiFont = entries.find { it.id == id } ?: PLAIN
    }
}
