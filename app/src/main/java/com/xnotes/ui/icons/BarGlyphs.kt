package com.xnotes.ui.icons

import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import com.xnotes.ui.icons.BarGlyphs
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.fill
import java.util.IdentityHashMap

/**
 * How a toolbar, and the settings' list, draw the line set: a lighter line at rest, and the chosen one's icon filled in.
 * A glyph that is filled is two pictures laid over each other: its [body], and the lines inside it
 * ([cut]), which are drawn in the colour of the tile behind so they read as gaps. One with nothing
 * to fill (a cross of arrows, a dashed loop) only takes a heavier line.
 */
internal object BarGlyphs {

    /** A chosen button's icon: [body] in the accent, then [cut] in the tile's own colour. */
    class Chosen(val body: ImageVector, val cut: ImageVector? = null)

    private const val REST = 1.8f
    private const val HEAVY = 2.5f
    private const val CUT = 1.9f

    private val rest = IdentityHashMap<ImageVector, ImageVector>()
    private val chosen = IdentityHashMap<ImageVector, Chosen>()

    /** [icon] in the bar's own line. The set's icons live as long as the app, so each is redrawn once. */
    fun rest(icon: ImageVector): ImageVector = rest.getOrPut(icon) { lined(icon, REST) }

    fun chosen(icon: ImageVector): Chosen = chosen.getOrPut(icon) { filled(icon) ?: Chosen(lined(icon, HEAVY)) }

    private fun filled(icon: ImageVector): Chosen? = when (icon) {
        XnotesIcons.thumbnails, XnotesIcons.bookmark -> Chosen(lined(icon, REST, full = true))
        XnotesIcons.sidebar -> Chosen(solid(SIDEBAR), lines(CUT, "M9 4v16", "M5 8h1.4", "M5 11h1.4", "M5 14h1.4"))
        XnotesIcons.sticker -> Chosen(
            solid(PEELED),
            lines(CUT, "M15 3v4a2 2 0 0 0 2 2h4", "M8 13h.01", "M16 13h.01", "M10 16s.8 1 2 1c1.3 0 2-1 2-1"),
        )
        XnotesIcons.stickyNote -> Chosen(solid(NOTE), lines(CUT, "M15 21v-4a2 2 0 0 1 2-2h4", "M8 8.5h8", "M8 12.5h4"))
        XnotesIcons.select -> Chosen(solid("M3 3l7.07 16.97 2.51-7.39 7.39-2.51Z", "M13 13l6 6"))
        XnotesIcons.shape -> Chosen(
            solid("M8.3 10a.7.7 0 0 1-.626-1.079L11.4 3a.7.7 0 0 1 1.198-.043L16.3 8.9a.7.7 0 0 1-.572 1.1Z", "M4 14h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1v-5a1 1 0 0 1 1-1Z", "M14 17.5a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0"),
        )
        XnotesIcons.ruler -> Chosen(
            solid("M20.6 14.2a2.6 2.6 0 0 1 0 3.7l-2.7 2.7a2.6 2.6 0 0 1-3.7 0L3.4 9.8a2.6 2.6 0 0 1 0-3.7l2.7-2.7a2.6 2.6 0 0 1 3.7 0Z"),
            lines(CUT, "M12 5.6 9.6 8", "M15.2 8.8 12.8 11.2", "M18.4 12 16 14.4"),
        )
        XnotesIcons.tape -> Chosen(
            solid(TAPE),
            builder(24f, 24f).apply {
                line(nodes("M7.84 5.33C10.95 6.43 13.48 10.31 13.48 14 13.48 16.4 12.6 18 11.15 18.57"), 1.7f, fill = false)
                line(nodes("M9.81 12.7C9.81 11.41 8.93 10.05 7.84 9.66C6.75 9.28 5.87 10.01 5.87 11.3C5.87 12.59 6.75 13.95 7.84 14.33C8.93 14.72 9.81 13.99 9.81 12.7Z"), 0.2f, fill = true)
            }.build(),
        )
        // The settings' own list.
        XnotesIcons.sun, XnotesIcons.folder -> Chosen(lined(icon, REST, full = true))
        XnotesIcons.toolbarPrefs -> Chosen(solid("M5 4h14a3 3 0 0 1 0 6H5a3 3 0 0 1 0-6Z", "M5 15h14", "M5 19h9"), lines(CUT, "M8 7h.01", "M12 7h.01", "M16 7h.01"))
        XnotesIcons.stylus -> Chosen(solid(STYLUS), lines(CUT, "M15 5l4 4"))
        XnotesIcons.touch -> Chosen(solid(HAND), lines(CUT, "M10 9.5v2.5", "M14 10v2.5", "M18 11v2"))
        XnotesIcons.bookOpen -> Chosen(solid(BOOK), lines(CUT, "M12 8v12"))
        XnotesIcons.filePlus -> Chosen(solid("M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z"), lines(CUT, "M14 2v6h6", "M12 12v6", "M9 15h6"))
        XnotesIcons.tablet -> Chosen(solid("M6 2h12a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2Z"), lines(CUT, "M12 18h.01"))
        XnotesIcons.info -> Chosen(solid("M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0"), lines(CUT, "M12 16v-4", "M12 8h.01"))
        else -> null
    }

    private const val STYLUS = "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497Z"
    private const val HAND = "M6 14V4a2 2 0 0 1 4 0V9a2 2 0 0 1 4 0V10a2 2 0 0 1 4 0V11a2 2 0 1 1 4 0v3a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.86-5.99-2.34l-3.6-3.6a2 2 0 0 1 2.83-2.82Z"
    private const val BOOK = "M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4 4 4 0 0 1 4-4h5a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-6a3 3 0 0 0-3 3 3 3 0 0 0-3-3Z"
    private const val SIDEBAR = "M5 4h14a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H5a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3Z"
    private const val PEELED = "M15.5 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V8.5Z"
    private const val NOTE = "M15 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v10Z"

    /** The roll and the strip coming off it, as one outline. */
    private const val TAPE = "M4.53 5.42 9.89 2.72C12.41 1.45 15.94 3.37 17.77 7 19.59 10.63 19.03 14.6 16.51 15.87L15.03 16.62 21.66 18.97 21.8 19.78 19.87 19.87 20.01 20.68 " +
        "18.08 20.77 18.22 21.58 16.3 21.67 7.84 18.67C4.72 17.56 2.2 13.68 2.2 10 2.2 7.8 3.1 6.1 4.53 5.42Z"

    private fun solid(vararg paths: String) = vector(REST, fill = true, paths)
    private fun lines(width: Float, vararg paths: String) = vector(width, fill = false, paths)

    private fun vector(width: Float, fill: Boolean, paths: Array<out String>): ImageVector {
        // Each path for itself: joined, two that overlap would leave a hole where they do.
        val b = builder(24f, 24f)
        paths.forEach { d -> b.line(nodes(d), width, fill) }
        return b.build()
    }

    private fun nodes(d: String) = PathParser().parsePathString(d).toNodes()

    /** [icon] again with its strokes [width] wide, and whatever it fills left as it is, or all of it filled when [full]. */
    private fun lined(icon: ImageVector, width: Float, full: Boolean = false): ImageVector {
        val b = builder(icon.viewportWidth, icon.viewportHeight)
        for (node in icon.root) {
            // The set is flat. An icon of any other make is drawn as it came.
            if (node !is VectorPath || node.stroke == null) return icon
            b.line(node.pathData, width, full || node.fill != null)
        }
        return b.build()
    }

    private fun builder(w: Float, h: Float) =
        ImageVector.Builder(name = "bar", defaultWidth = w.dp, defaultHeight = h.dp, viewportWidth = w, viewportHeight = h)

    private fun ImageVector.Builder.line(nodes: List<androidx.compose.ui.graphics.vector.PathNode>, width: Float, fill: Boolean) = addPath(
        pathData = nodes,
        fill = if (fill) SolidColor(Color.White) else null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
}
