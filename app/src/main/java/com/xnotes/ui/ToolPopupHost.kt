package com.xnotes.ui

import com.xnotes.core.model.Rgba
import com.xnotes.core.tools.ShapeConfig
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolConfig

/** The colours a menu can start from: the toolbar's ink swatches, and those lately mixed. */
interface SwatchHost {
    /** Every swatch of the toolbar, the ones it has no room for as well. */
    val hostToolbarColors: List<Rgba>
    val hostRecentColors: List<Rgba>

    /** The picker closed: keep the swatch's colour among the recents. */
    fun rememberSwatchColor(index: Int)

    /** Keep [color], just mixed for a tool, among the recents. */
    fun rememberColor(color: Rgba)
}

/**
 * What a tool popup needs from whichever editor is open.
 *
 * The popups are the same controls on either surface, so they are the same composables rather than
 * a second set that resembles them. A lookalike drifts: a control added to one, a label reworded, a
 * range widened, and the two stop matching in ways nobody notices until a user does. Taking the few
 * members the popups actually read through an interface is what makes "identical" a property of the
 * code rather than a thing to keep checking.
 */
interface ToolPopupHost : SwatchHost {
    /** The stored style for [tool], without any live ink colour folded into it. */
    fun toolConfig(tool: Tool): ToolConfig

    /** Apply and persist a tool's style. */
    fun updateToolConfig(tool: Tool, config: ToolConfig)

    /** The shape tool's style. */
    val hostShapeConfig: ShapeConfig

    fun updateShapeConfig(config: ShapeConfig)

    /** The active swatch. */
    val hostActiveColorIndex: Int

    /** Recolour swatch [index] and arm it, live while the picker is open. */
    fun setSwatchColor(index: Int, color: Rgba)

    /** Whether the open note has a PDF, whose text markups the eraser can take. */
    val hostHasPdf: Boolean get() = false

    /** The paper under the nib: the page in view, or the canvas. */
    val hostPaperColor: Rgba

    /** Screen px to a content px, which sizes the stroke preview as the nib would draw it. */
    val hostZoom: Double

    /** Peel back every tape in the open note or canvas, or cover them all again. */
    fun setAllTapePeeled(peeled: Boolean)
}
