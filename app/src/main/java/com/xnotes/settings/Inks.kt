package com.xnotes.settings

import com.xnotes.core.model.Rgba
import org.json.JSONArray
import org.json.JSONObject

/** Efnotes: a pen menu's colours, [InkSet.SIZE] to a set; [OWN] is put together by hand. */
enum class InkSet(val id: String, private vararg val rgb: Int) {
    CLASSIC("classic", 0x2b2b2e, 0x2742c4, 0xd9452f, 0x7a4a33, 0x7b3fe4, 0x3b8fd9, 0x2e9e5b, 0xf2c522, 0xf28a2e, 0xe8436a, 0x6b7a8c),
    PASTEL("pastel", 0x5f5a6b, 0x7896d4, 0x86b8e0, 0x84c29a, 0xb6d282, 0xf0d36e, 0xf0b877, 0xec9684, 0xee96ac, 0xc795d4, 0xab94e0),
    VIVID("vivid", 0x111114, 0x0047ff, 0x00a3ff, 0x00b894, 0x4cd137, 0xffd500, 0xff8c00, 0xff3b30, 0xff2d87, 0xb02bff, 0x6a35ff),
    EARTH("earth", 0x2e2520, 0x5a3320, 0x9a5f34, 0xc79266, 0xe6c9a0, 0x7d2f2a, 0xc2603c, 0xe0a23f, 0x8a8f4d, 0x4f6b5a, 0x8a7a6c),
    SEA("sea", 0x1f2a3a, 0x1f3a66, 0x1f74b8, 0x55a7d8, 0x9fd6e8, 0x2b9a93, 0x8fd0b4, 0xf2d48a, 0xf0a07a, 0xd9605a, 0x6b7a8c),
    FOREST("forest", 0x26302a, 0x2f5d41, 0x3c7a55, 0x7fae7a, 0xbcd3a0, 0x8a6a3a, 0xc79a55, 0xe8cf8a, 0xd9733f, 0xa8442f, 0x6f7a6a),
    ROSE("rose", 0x2b2b2e, 0x7d2547, 0xcd366d, 0xe8829f, 0xf3b6c4, 0xd98a34, 0xf2c94c, 0x8fb58a, 0x5d8069, 0x6b7a8c, 0xa84d72),
    LAVENDER("lavender", 0x2b2b2e, 0x4b3a86, 0x7c4dd8, 0xa98be8, 0xcfc0f2, 0xd48fc0, 0xf0b8a0, 0xf2d675, 0x8fc3b0, 0x6ea3c9, 0x6b7a8c),
    OWN("own");

    val colours: List<Rgba> = rgb.map { Rgba((it shr 16) and 255, (it shr 8) and 255, it and 255, 255) }

    companion object {
        const val SIZE = 11
        fun fromId(id: String): InkSet = entries.find { it.id == id } ?: CLASSIC
    }
}

/** The colours the pens' menus open on: the [set] chosen, and the one put together by hand, null until there is one. */
data class Inks(val set: InkSet = InkSet.CLASSIC, val own: List<Rgba>? = null) {
    val colours: List<Rgba> get() = if (set == InkSet.OWN) own ?: InkSet.CLASSIC.colours else set.colours

    /** The own set with [colour] in place [at], now the one in use; it starts out as the set it was made from. */
    fun withOwn(at: Int, colour: Rgba): Inks = Inks(InkSet.OWN, (own ?: colours).toMutableList().also { it[at] = colour.withAlpha(255) })

    fun write(to: JSONObject) {
        if (set != InkSet.CLASSIC) to.put("ink_set", set.id)
        if (own != null) to.put("own_inks", JSONArray().apply { own.forEach { put(Rgba.toHex(it)) } })
    }

    companion object {
        fun read(from: JSONObject): Inks {
            val own = from.optJSONArray("own_inks")?.let { a -> List(a.length()) { Rgba.fromHex(a.optString(it)) }.filterNotNull().takeIf { it.size == InkSet.SIZE } }
            val set = InkSet.fromId(from.optString("ink_set"))
            return Inks(if (set == InkSet.OWN && own == null) InkSet.CLASSIC else set, own)
        }
    }
}
