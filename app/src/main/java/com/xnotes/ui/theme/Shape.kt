package com.xnotes.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xnotes.settings.CornerStyle

/**
 * The corners of everything but paper, pictures and circles, by how deep a thing sits: a window is extraLarge, a
 * menu, popover or dialog large, a plate on one medium, a control small, and the smallest mark extraSmall. Each is
 * nearly the one outside it less the room between them, so corners that lie in one another curve together. A control
 * is no taller than twice its corner and so a capsule, unless [style] is the sharp one.
 */
fun uiShapes(style: CornerStyle): Shapes {
    val r = when (style) {
        CornerStyle.SHARP -> listOf(3, 6, 8, 10, 13)
        CornerStyle.ROUNDED -> listOf(8, 18, 22, 28, 36)
        CornerStyle.SOFT -> listOf(10, 22, 28, 34, 44)
    }.map { RoundedCornerShape(it.dp) }
    return Shapes(extraSmall = r[0], small = r[1], medium = r[2], large = r[3], extraLarge = r[4])
}

/** The corner of a small picture: a page, a cover, a tile with something drawn on it. */
val Shapes.picture: CornerBasedShape get() = extraSmall

/** The shape that sits [gap] inside this one with its corners curving about the same centres. */
fun CornerBasedShape.nested(gap: Dp, density: Density): RoundedCornerShape {
    // The roles are fixed radii, so the size they are resolved against does not matter.
    val outer = topStart.toPx(Size.Unspecified, density)
    return RoundedCornerShape((outer - gap.value * density.density).coerceAtLeast(0f))
}
