package com.xnotes.settings

import com.xnotes.core.model.Rgba
import org.json.JSONObject

private fun rgb(v: Int) = Rgba((v shr 16) and 255, (v shr 8) and 255, v and 255, 255)

/**
 * Efnotes: the looks made up beforehand, each a theme colour, a desk, a book's cover and a set of inks that go
 * together. What is not among those, such as the library's ground or the ornaments, stays as it is.
 * [shown] is the theme colour as the light theme shows it.
 */
enum class Look(val id: String, accent: Int, shown: Int, val desk: Desk, board: Int?, val inks: InkSet, val dark: Boolean = false) {
    PLAIN("plain", 0xe0457b, 0xcd366d, Desk.PLAIN, null, InkSet.CLASSIC),
    ROSE("rose", 0xe0457b, 0xcd366d, Desk.LINEN, 0x7a2a4d, InkSet.ROSE),
    LAVENDER("lavender", 0x7c4dce, 0x7c4dce, Desk.DAYLIGHT, 0x5b3fa8, InkSet.LAVENDER),
    SEA("sea", 0x1f74b8, 0x1f74b8, Desk.FELT, 0x27477c, InkSet.SEA),
    FOREST("forest", 0x3c7a55, 0x3c7a55, Desk.OAK, 0x2f5d41, InkSet.FOREST),
    COFFEE("coffee", 0x9a5f34, 0x9a5f34, Desk.WALNUT, 0x6b3f27, InkSet.EARTH),

    /** The chrome goes dark, the pages stay as white as they are by day: what is written on them keeps being read. */
    NIGHT("night", 0x8f7bf0, 0x8f7bf0, Desk.NIGHT, 0x17151f, InkSet.LAVENDER, dark = true);

    val accent: Rgba = rgb(accent)
    val shown: Rgba = rgb(shown)
    val board: Rgba? = board?.let(::rgb)

    /** Whether [w] is this look: by day under a mode that is light or follows the tablet, [NIGHT] under either dark one. */
    fun isOn(w: Worn): Boolean = w.desk == desk && w.board == board && w.inks == inks && w.lightPages == dark &&
        (if (dark) w.appearance == "dark" || w.appearance == "oled" else w.appearance == "light" || w.appearance == "system") &&
        // The app starts out in a colour of its own, which is as plain as any.
        (w.mode == MaterialColourMode.CUSTOM && w.accent == accent && w.surface == null || this == PLAIN && w.freshColour)

    /** This look over [w], which keeps its mode where that will do. */
    fun over(w: Worn): Worn = Worn(
        appearance = if (dark) (if (w.appearance == "oled") "oled" else "dark") else if (w.appearance == "system") "system" else "light",
        mode = MaterialColourMode.CUSTOM, accent = accent, surface = null, desk = desk, board = board, inks = inks, lightPages = dark,
    )
}

/** Efnotes: all a look is made of, as it stands; [Look.NIGHT] has [lightPages]. */
data class Worn(
    val appearance: String,
    val mode: MaterialColourMode,
    val accent: Rgba,
    val surface: Rgba?,
    val desk: Desk,
    val board: Rgba?,
    val inks: InkSet,
    val lightPages: Boolean,
) {
    internal val freshColour get() = Preferences.let { mode == MaterialColourMode.CUSTOM && accent == it.DEFAULT_MATERIAL_ACCENT && (surface == null || surface == it.DEFAULT_MATERIAL_SURFACE) }

    fun write(): JSONObject = JSONObject().put("appearance", appearance).put("mode", if (mode == MaterialColourMode.SYSTEM) "system" else "custom")
        .put("accent", Rgba.toHex(accent)).put("desk", desk.id).put("inks", inks.id).apply {
            if (surface != null) put("surface", Rgba.toHex(surface))
            if (board != null) put("board", Rgba.toHex(board))
            if (lightPages) put("light_pages", true)
        }

    companion object {
        fun read(o: JSONObject?): Worn? {
            val accent = o?.let { Rgba.fromHex(it.optString("accent")) } ?: return null
            return Worn(
                appearance = o.optString("appearance").takeIf { it == "dark" || it == "oled" || it == "system" } ?: "light",
                mode = if (o.optString("mode") == "system") MaterialColourMode.SYSTEM else MaterialColourMode.CUSTOM,
                accent = accent, surface = Rgba.fromHex(o.optString("surface")), desk = Desk.fromId(o.optString("desk")),
                board = Rgba.fromHex(o.optString("board")), inks = InkSet.fromId(o.optString("inks")), lightPages = o.optBoolean("light_pages"),
            )
        }
    }
}

/** What of these preferences a look is made of. */
val Preferences.worn: Worn get() = Worn(uiAppearance, materialMode, materialAccent, materialSurface, deskStyle, bookBoard, inks.set, lightPages)

private fun Preferences.wearing(w: Worn) = copy(
    uiAppearance = w.appearance, materialMode = w.mode, materialAccent = w.accent, materialSurface = w.surface, deskStyle = w.desk, bookBoard = w.board,
    inks = inks.copy(set = if (w.inks == InkSet.OWN && inks.own == null) InkSet.CLASSIC else w.inks), lightPages = w.lightPages,
)

/** The look made up beforehand that these preferences have; null while it is one of one's own. */
val Preferences.look: Look? get() = if (ownLookOn) null else worn.let { w -> Look.entries.find { it.isOn(w) } }

/** One's own look: the one worn while none made up beforehand is, or the one kept; null until there is one. */
val Preferences.own: Worn? get() = if (look == null) worn else ownLook

/** These preferences in [look]; one's own is kept to come back to. */
fun Preferences.pick(look: Look): Preferences = wearing(look.over(worn)).copy(ownLook = own, ownLookOn = false)

/** These preferences in one's own look, which starts out as the one worn. */
fun Preferences.pickOwn(): Preferences = (own?.let { wearing(it).copy(ownLook = it) } ?: copy(ownLook = worn)).copy(ownLookOn = true)
