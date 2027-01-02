package com.xnotes.core.model

/** Efnotes: the colour of a book's leaves at their edges. [light] and [line] are a leaf and the shade between two; none for [PLAIN], whose leaves take after their paper. */
enum class EdgeTint(val id: String, val light: Rgba? = null, val line: Rgba? = null) {
    PLAIN("plain"),
    CREAM("cream", Rgba(0xF3, 0xE6, 0xC8), Rgba(0xD6, 0xC2, 0x93)),
    GOLD("gold", Rgba(0xF3, 0xD5, 0x8A), Rgba(0xC9, 0x9A, 0x3A)),
    PINK("pink", Rgba(0xF7, 0xC3, 0xCF), Rgba(0xDE, 0x92, 0xA5)),
    BLUE("blue", Rgba(0xB9, 0xD6, 0xEE), Rgba(0x82, 0xAC, 0xD0)),
}

/**
 * Efnotes: how a notebook is made up besides its cover: a [ribbon] to mark the place with, a [band] round it
 * when shut, the colour of its leaves' [edge], and whether it is wire-bound ([spiral]) rather than in cloth.
 * Saved with the note, as one word of its parts, and so readable without opening it.
 */
data class BookMake(val ribbon: Rgba? = null, val band: Rgba? = null, val edge: EdgeTint = EdgeTint.PLAIN, val spiral: Boolean = false) {

    /** Its parts in one line; empty for the plain notebook. */
    fun write(): String = listOfNotNull(
        ribbon?.let { "ribbon:" + Rgba.toHex(it) },
        band?.let { "band:" + Rgba.toHex(it) },
        if (edge != EdgeTint.PLAIN) "edge:" + edge.id else null,
        if (spiral) "spiral" else null,
    ).joinToString(",")

    companion object {
        val PLAIN = BookMake()

        /** What [write] wrote; a part it does not know is passed over. */
        fun read(s: String?): BookMake {
            if (s.isNullOrBlank()) return PLAIN
            var make = PLAIN
            for (part in s.split(',')) {
                val value = part.substringAfter(':', "").trim()
                when (part.substringBefore(':').trim()) {
                    "ribbon" -> make = make.copy(ribbon = Rgba.fromHex(value)?.withAlpha(255))
                    "band" -> make = make.copy(band = Rgba.fromHex(value)?.withAlpha(255))
                    "edge" -> make = make.copy(edge = EdgeTint.entries.find { it.id == value } ?: EdgeTint.PLAIN)
                    "spiral" -> make = make.copy(spiral = true)
                }
            }
            return make
        }

        /** The colours a ribbon or a band comes in. */
        val COLOURS = listOf(Rgba(0xCD, 0x36, 0x6D), Rgba(0xE0, 0xA2, 0x3F), Rgba(0x3F, 0x8F, 0x55), Rgba(0x3F, 0x6D, 0xB5), Rgba(0x2B, 0x2B, 0x2E))
    }
}
