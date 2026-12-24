package com.xnotes.core.util

import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** The bookmarks a ready-made planner or journal is given: its year page, then its months. */
object PlannerMarks {
    val TURKISH: Locale = Locale.forLanguageTag("tr")

    fun year(turkish: Boolean): String = if (turkish) "Yıl" else "Year"

    fun month(month: Month, locale: Locale): String =
        month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

    private val ours: Set<String> by lazy {
        buildSet {
            for (turkish in listOf(true, false)) {
                add(year(turkish))
                Month.entries.forEach { add(month(it, if (turkish) TURKISH else Locale.ENGLISH)) }
            }
        }
    }

    /** The month a bookmark [label] names in either language, or null. */
    fun monthOf(label: String): Month? =
        Month.entries.firstOrNull { label == month(it, TURKISH) || label == month(it, Locale.ENGLISH) }

    /** Whether [label] marks one of the planner's own parts beside its months: the year, or the notes at its end. */
    fun isPart(label: String): Boolean = label in PARTS

    private val PARTS = setOf(year(true), year(false), "Notlar", "Notes")

    /** Whether a note whose first bookmark is [label] is one of ours. */
    fun isOne(label: String?): Boolean = label != null && label in ours
}
