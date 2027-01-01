package com.xnotes.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntSize

/**
 * Keeps a picture of what this draws and how large it is; once [gone], it is only that. What leaves the screen
 * can then be let go of at once, and nothing it was about has to be there still while it goes.
 */
@Composable
internal fun Modifier.keepsake(gone: Boolean): Modifier {
    val picture = rememberGraphicsLayer()
    return this
        .layout { measurable, constraints ->
            val p = measurable.measure(constraints)
            val kept = picture.size
            if (gone && kept != IntSize.Zero) layout(kept.width, kept.height) { p.place(0, 0) } else layout(p.width, p.height) { p.place(0, 0) }
        }
        .drawWithContent {
            if (!gone) picture.record { this@drawWithContent.drawContent() }
            drawLayer(picture)
        }
}
