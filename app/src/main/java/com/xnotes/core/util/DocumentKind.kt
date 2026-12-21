package com.xnotes.core.util

/**
 * The document types the app stores, and the file extension each uses.
 *
 * The extension is spelled once here rather than at the two dozen sites that used to hard-code
 * `.xnote`. That matters now there are two: every place that lists, names, renames or opens a file
 * has to agree on which extensions are documents, and a place that forgets one silently hides the
 * user's files from the explorer.
 */
enum class DocumentKind(val extension: String, val legacy: List<String> = emptyList()) {
    /** The paged notebook. Efnotes writes new notes as `.efnotes`; xnotes' `.xnote` still opens as one. */
    NOTE("efnotes", listOf("xnote")),

    /** The infinite canvas. */
    CANVAS("xcanvas"),

    /** A PDF: a paged notebook too, one that keeps its note inside it once it has been written on. */
    PDF("pdf"),
    ;

    /** The extension with its dot, as it appears at the end of a file name. */
    val suffix: String get() = ".$extension"

    /** Every suffix that names this kind: the current one first, then the older ones it still reads. */
    val suffixes: List<String> get() = listOf(suffix) + legacy.map { ".$it" }

    companion object {
        /** The kind [name] denotes, or null when it is not a document at all. */
        fun ofName(name: String): DocumentKind? =
            entries.firstOrNull { k -> k.suffixes.any { name.endsWith(it, ignoreCase = true) } }

        /** The document suffix [name] ends with (".efnotes", ".xnote", …), or null. */
        fun suffixOf(name: String): String? =
            entries.firstNotNullOfOrNull { k -> k.suffixes.firstOrNull { name.endsWith(it, ignoreCase = true) } }

        fun isDocument(name: String): Boolean = ofName(name) != null

        /** [name] without its document extension, or unchanged when it has none. */
        fun stripSuffix(name: String): String {
            val suffix = suffixOf(name) ?: return name
            return name.dropLast(suffix.length)
        }

        /** [name] with [kind]'s extension, added only if it is not already the right one. */
        fun withSuffix(name: String, kind: DocumentKind): String =
            if (kind.suffixes.any { name.endsWith(it, ignoreCase = true) }) name else "$name${kind.suffix}"
    }
}
