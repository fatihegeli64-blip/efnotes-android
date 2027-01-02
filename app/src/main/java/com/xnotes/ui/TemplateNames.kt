package com.xnotes.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.xnotes.R
import com.xnotes.core.template.Template
import com.xnotes.core.template.TemplateParam

/** A template the app comes with: the name its file gives, the app's own word for it and what it says of it. */
private class Known(val id: String, val name: String, @StringRes val label: Int, @StringRes val about: Int? = null)

/** In the order New notebook shows them: everyday paper first, then the decorated, planning, writing, music and drawing. */
private val KNOWN = listOf(
    Known("com.xnotes.lines", "Lines", R.string.tpl_lines),
    Known("com.xnotes.dots", "Dots", R.string.tpl_dots),
    Known("com.xnotes.grid", "Grid", R.string.tpl_grid),
    Known("xtemplate.examples.todo", "Checklist", R.string.tpl_todo, R.string.about_todo),
    Known("xtemplate.examples.cornell", "Cornell notes", R.string.tpl_cornell, R.string.about_cornell),
    Known("xtemplate.examples.ruled", "Ruled with margin", R.string.tpl_ruled, R.string.about_ruled),
    Known("com.efnotes.paper-flowers", "Flowers", R.string.tpl_paper_flowers, R.string.about_paper_flowers),
    Known("com.efnotes.paper-leaves", "Leaves", R.string.tpl_paper_leaves, R.string.about_paper_leaves),
    Known("com.efnotes.paper-clouds", "Clouds", R.string.tpl_paper_clouds, R.string.about_paper_clouds),
    Known("com.efnotes.paper-mountains", "Mountains", R.string.tpl_paper_mountains, R.string.about_paper_mountains),
    Known("com.efnotes.paper-night", "Night", R.string.tpl_paper_night, R.string.about_paper_night),
    Known("com.efnotes.paper-frame", "Frame", R.string.tpl_paper_frame, R.string.about_paper_frame),
    Known("com.efnotes.paper-ribbon", "Ribbon", R.string.tpl_paper_ribbon, R.string.about_paper_ribbon),
    Known("com.efnotes.paper-daisies", "Daisies", R.string.tpl_paper_daisies, R.string.about_paper_daisies),
    Known("xtemplate.examples.daily-planner", "Daily planner", R.string.tpl_daily, R.string.about_daily),
    Known("xtemplate.examples.weekly-planner", "Weekly planner", R.string.tpl_weekly, R.string.about_weekly),
    Known("com.efnotes.year-planner", "Year planner", R.string.tpl_year, R.string.about_year),
    Known("com.efnotes.habit-tracker", "Habit tracker", R.string.tpl_habits, R.string.about_habits),
    Known("com.efnotes.meal-planner", "Meal planner", R.string.tpl_meals, R.string.about_meals),
    Known("com.efnotes.budget", "Budget", R.string.tpl_budget, R.string.about_budget),
    Known("com.efnotes.reading-log", "Reading log", R.string.tpl_reading, R.string.about_reading),
    Known("com.efnotes.mood-tracker", "Mood tracker", R.string.tpl_mood, R.string.about_mood),
    Known("xtemplate.examples.primary-ruled", "Handwriting practice", R.string.tpl_handwriting, R.string.about_handwriting),
    Known("xtemplate.examples.calligraphy", "Calligraphy guide", R.string.tpl_calligraphy, R.string.about_calligraphy),
    Known("xtemplate.examples.seyes", "Seyes", R.string.tpl_seyes, R.string.about_seyes),
    Known("xtemplate.examples.dot-grid", "Dot grid", R.string.tpl_dot_grid, R.string.about_dot_grid),
    Known("xtemplate.examples.musical-staves", "Musical staves", R.string.tpl_staves, R.string.about_staves),
    Known("xtemplate.examples.guitar-tab", "Guitar tablature", R.string.tpl_guitar, R.string.about_guitar),
    Known("xtemplate.examples.hexagons", "Hexagon grid", R.string.tpl_hexagons, R.string.about_hexagons),
    Known("xtemplate.examples.isometric", "Isometric grid", R.string.tpl_isometric, R.string.about_isometric),
    Known("xtemplate.examples.isometric-dots", "Isometric dots", R.string.tpl_isometric_dots, R.string.about_isometric_dots),
    Known("xtemplate.examples.engineering", "Engineering paper", R.string.tpl_engineering, R.string.about_engineering),
    Known("xtemplate.examples.semilog", "Semi-log paper", R.string.tpl_semilog, R.string.about_semilog),
    Known("xtemplate.examples.polar", "Polar grid", R.string.tpl_polar, R.string.about_polar),
    Known("xtemplate.examples.perspective", "Two-point perspective", R.string.tpl_perspective, R.string.about_perspective),
    Known("xtemplate.examples.storyboard", "Storyboard", R.string.tpl_storyboard, R.string.about_storyboard),
    Known("xtemplate.examples.pleading", "Pleading paper", R.string.tpl_pleading, R.string.about_pleading),
    Known(CLOTH_COVER, "Book Cloth", R.string.tpl_cover_cloth, R.string.about_cover_cloth),
    Known("xtemplate.examples.cover-almond-blossom", "Almond Blossom", R.string.tpl_cover_almond, R.string.about_cover_almond),
    Known("xtemplate.examples.cover-bubble-net", "Bubble Net", R.string.tpl_cover_bubble, R.string.about_cover_bubble),
    Known("xtemplate.examples.cover-cosmic-cliffs", "Cosmic Cliffs", R.string.tpl_cover_cosmic, R.string.about_cover_cosmic),
    Known("xtemplate.examples.cover-earthrise", "Earthrise", R.string.tpl_cover_earthrise, R.string.about_cover_earthrise),
    Known("xtemplate.examples.cover-floe", "Floe", R.string.tpl_cover_floe, R.string.about_cover_floe),
    Known("xtemplate.examples.cover-kanagawa", "Kanagawa", R.string.tpl_cover_kanagawa, R.string.about_cover_kanagawa),
    Known("xtemplate.examples.cover-pine-forest", "Pine Forest", R.string.tpl_cover_pine, R.string.about_cover_pine),
    Known("xtemplate.examples.cover-saint-tropez", "Saint-Tropez", R.string.tpl_cover_tropez, R.string.about_cover_tropez),
    Known("xtemplate.examples.cover-strawberry-thief", "Strawberry Thief", R.string.tpl_cover_strawberry, R.string.about_cover_strawberry),
)

/** What the papers with pictures on them are tagged with. */
internal const val DECORATED = "decorated"

/** The cover whose cloth takes any colour. */
internal const val CLOTH_COVER = "xtemplate.examples.cover-book-cloth"

private val PLACE: Map<String, Int> = KNOWN.withIndex().associate { (i, k) -> k.id to i }

/** The name the app expects template [id]'s file to give, or null for one it doesn't know. */
internal fun knownTemplateName(id: String?): String? = PLACE[id]?.let { KNOWN[it].name }

/** Where [t] stands among the templates to pick from; one the app doesn't know comes after them all. */
internal fun templatePlace(t: Template): Int = PLACE[t.id] ?: KNOWN.size

/** [t]'s name in the app's language. One that was given another name keeps it. */
@Composable
internal fun templateName(t: Template): String {
    val known = PLACE[t.id]?.let { KNOWN[it] }
    return if (known != null && known.name == t.name) stringResource(known.label) else t.name
}

/** The app's own words on what template [id] is, or null where it has none. */
@StringRes
internal fun knownTemplateAbout(id: String?): Int? = PLACE[id]?.let { KNOWN[it].about }

/** What [t] is, in the app's language. One that was given another name keeps its file's words. */
@Composable
internal fun templateAbout(t: Template): String? {
    val about = if (knownTemplateName(t.id) == t.name) knownTemplateAbout(t.id) else null
    return if (about != null) stringResource(about) else t.description
}

/** A template tag in the app's language, or as its file writes it. */
@Composable
internal fun tagName(tag: String): String = when (tag) {
    "lines" -> stringResource(R.string.tag_lines)
    "dots" -> stringResource(R.string.tag_dots)
    "grid" -> stringResource(R.string.tag_grid)
    "drawing" -> stringResource(R.string.tag_drawing)
    "math" -> stringResource(R.string.tag_math)
    "music" -> stringResource(R.string.tag_music)
    "planner" -> stringResource(R.string.tag_planner)
    "school" -> stringResource(R.string.tag_school)
    "writing" -> stringResource(R.string.tag_writing)
    "isometric" -> stringResource(R.string.tag_isometric)
    DECORATED -> stringResource(R.string.tag_decorated)
    else -> tag.replaceFirstChar { it.uppercase() }
}

/** What the bundled templates call the settings Customize shows, and the app's own words for them. */
private val SETTINGS: Map<String, Int> = mapOf(
    "Label" to R.string.param_label,
    "Label rule" to R.string.param_label_rule,
    "Label size" to R.string.param_label_size,
    "Cloth" to R.string.param_cloth,
    "Spacing" to R.string.param_spacing,
    "Line spacing" to R.string.param_line_spacing,
    "Fine line spacing" to R.string.param_fine_line_spacing,
    "Dot spacing" to R.string.param_dot_spacing,
    "Linear spacing" to R.string.param_linear_spacing,
    "Ring spacing" to R.string.param_ring_spacing,
    "String spacing" to R.string.param_string_spacing,
    "Line gap" to R.string.param_line_gap,
    "Margin width" to R.string.param_margin_width,
    "Header height" to R.string.param_header_height,
    "Row height" to R.string.param_row_height,
    "Letter height" to R.string.param_letter_height,
    "Cue column width" to R.string.param_cue_width,
    "Summary height" to R.string.param_summary_height,
    "First hour" to R.string.param_first_hour,
    "Hours" to R.string.param_hours,
    "Numbered lines" to R.string.param_numbered_lines,
    "Nib width" to R.string.param_nib_width,
    "x-height (nib widths)" to R.string.param_x_height,
    "Slant (degrees)" to R.string.param_slant,
    "Small square" to R.string.param_small_square,
    "Squares per block" to R.string.param_squares_per_block,
    "Hexagon size" to R.string.param_hexagon_size,
    "Triangle side" to R.string.param_triangle_side,
    "Spokes" to R.string.param_spokes,
    "Decades" to R.string.param_decades,
    "Horizon height" to R.string.param_horizon_height,
    "Rays per point" to R.string.param_rays_per_point,
)

/** The app's word for the setting a template labels [label], or null for one it doesn't know. */
@StringRes
internal fun paramWord(label: String?): Int? = SETTINGS[label]

/** [p]'s name in the app's language, or as its file writes it. */
@Composable
internal fun paramName(p: TemplateParam): String =
    paramWord(p.label)?.let { stringResource(it) } ?: p.label ?: p.name.replaceFirstChar { it.uppercase() }
