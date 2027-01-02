package com.xnotes.settings

import com.xnotes.core.model.Rgba

/**
 * Efnotes: what a note's bar is made of, in the order the settings show them. [ground] is its colour, on average
 * where it is a picture; the plain bar has none and takes the theme's. One that is [dark] of itself is drawn on in
 * light ink; the others are seen in [dusk] in a dark theme, this much of their own light.
 */
enum class BarSkin(val id: String, val ground: Rgba? = null, val dark: Boolean = false, val dusk: Double = 1.0) {
    PLAIN("plain"),
    ROSE("rose", Rgba(0xfb, 0xe3, 0xeb), dusk = 0.26),
    LINEN("linen", Rgba(0xf5, 0xf2, 0xed), dusk = 0.24),
    WOOD("wood", Rgba(0xe6, 0xd7, 0xbe), dusk = 0.28),
    LEATHER("leather", Rgba(0x4b, 0x39, 0x31), dark = true),
    NIGHT("night", Rgba(0x2a, 0x24, 0x40), dark = true);

    companion object {
        fun fromId(id: String): BarSkin = entries.find { it.id == id } ?: PLAIN
    }
}

/** Efnotes: what the pens in the bar look like, in the order the settings show them. */
enum class PenLook(val id: String) {
    CLASSIC("classic"),
    PASTEL("pastel"),
    ROSE("rose"),
    SEA("sea"),
    WOOD("wood"),
    BLACK("black");

    companion object {
        fun fromId(id: String): PenLook = entries.find { it.id == id } ?: CLASSIC
    }
}
