package com.xnotes.settings

import com.xnotes.core.model.Rgba

/**
 * Efnotes: what a book lies on while it is written in, in the order the settings show them. [ground] is
 * the average colour of a desk that is a picture; a plain desk has none and takes its colour from the
 * theme. In a dark theme a desk is seen in [dusk], this much of its own light.
 */
enum class Desk(val id: String, val ground: Rgba? = null, val dusk: Double = 1.0) {
    PLAIN("plain"),
    DAYLIGHT("daylight", Rgba(239, 235, 232), 0.22),
    LINEN("linen", Rgba(226, 220, 210), 0.24),
    FELT("felt", Rgba(170, 172, 179), 0.28),
    OAK("oak", Rgba(219, 201, 173), 0.28),
    WALNUT("walnut", Rgba(109, 78, 58), 0.5),
    LEATHER("leather", Rgba(73, 67, 66), 0.6),
    SAND("sand", Rgba(229, 214, 184), 0.26),
    NIGHT("night");

    companion object {
        /** The desk saved as [id]. The washes an older version drew, glow and aurora, were all but plain and are plain now. */
        fun fromId(id: String): Desk = entries.find { it.id == id } ?: PLAIN
    }
}

/** Efnotes: what lies on the desk beside the book, with the desk it is at home on. It is never on a page. */
enum class DeskDecor(val id: String, val home: Desk) {
    NONE("none", Desk.PLAIN),
    LEAVES("leaves", Desk.DAYLIGHT),
    COFFEE("coffee", Desk.OAK),
    LAVENDER("lavender", Desk.LINEN),
    AUTUMN("autumn", Desk.WALNUT),
    SEA("sea", Desk.SAND),
    WINTER("winter", Desk.LEATHER);

    companion object {
        fun fromId(id: String): DeskDecor = entries.find { it.id == id } ?: NONE
    }
}
