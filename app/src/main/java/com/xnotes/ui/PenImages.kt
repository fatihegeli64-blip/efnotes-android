package com.xnotes.ui

import com.xnotes.R
import com.xnotes.core.tools.Tool

/**
 * Efnotes: the stroke tools and the eraser are shown on a horizontal bar as real pen pictures
 * (res/drawable-nodpi/pen_*.png, tip up), not line icons. Value: picture, its pixel width and height.
 */
internal data class PenImage(val res: Int, val w: Int, val h: Int)

internal val PEN_IMAGES: Map<Tool, PenImage> = mapOf(
    Tool.PEN to PenImage(R.drawable.pen_ballpoint, 48, 240),
    Tool.CALLIGRAPHY to PenImage(R.drawable.pen_fountain, 55, 240),
    Tool.DASHED to PenImage(R.drawable.pen_pencil, 39, 240),
    Tool.SPEED to PenImage(R.drawable.pen_fine, 47, 240),
    Tool.TAPER to PenImage(R.drawable.pen_marker, 57, 240),
    Tool.HIGHLIGHTER to PenImage(R.drawable.pen_highlighter, 60, 240),
    Tool.ERASER to PenImage(R.drawable.pen_eraser, 67, 238),
)
