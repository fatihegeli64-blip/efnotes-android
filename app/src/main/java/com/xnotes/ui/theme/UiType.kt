package com.xnotes.ui.theme

import android.content.res.AssetManager
import androidx.compose.material3.Typography
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.xnotes.settings.UiFont

/** What the chrome's words are set in. */
val LocalUiFont = staticCompositionLocalOf { UiFont.PLAIN }

/** The same as a family, for the few words that bring a whole style of their own; null for the system's. */
val LocalUiFamily = staticCompositionLocalOf<FontFamily?> { null }

private val families = java.util.concurrent.ConcurrentHashMap<UiFont, FontFamily>()
private val typographies = java.util.concurrent.ConcurrentHashMap<UiFont, Typography>()

/** The weights the chrome writes in. A face with no weights of its own is thickened where it has to be. */
private val WEIGHTS = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

/** [font] as a family, null for the system's own, which nothing has to be read for. */
@OptIn(ExperimentalTextApi::class)
internal fun uiFamily(font: UiFont, assets: AssetManager): FontFamily? {
    val file = font.file ?: return null
    return families.getOrPut(font) {
        val path = "fonts/$file/regular.ttf"
        if (font == UiFont.HAND) FontFamily(Font(path, assets))
        else FontFamily(WEIGHTS.map { Font(path, assets, it, FontStyle.Normal, FontVariation.Settings(FontVariation.weight(it.weight))) })
    }
}

/** Every style Material writes in, in [family]; the same ones each time it is asked for. */
internal fun uiTypography(font: UiFont, family: FontFamily): Typography = typographies.getOrPut(font) {
    fun TextStyle.own() = copy(fontFamily = family)
    Typography().run {
        Typography(
            displayLarge.own(), displayMedium.own(), displaySmall.own(), headlineLarge.own(), headlineMedium.own(), headlineSmall.own(),
            titleLarge.own(), titleMedium.own(), titleSmall.own(), bodyLarge.own(), bodyMedium.own(), bodySmall.own(),
            labelLarge.own(), labelMedium.own(), labelSmall.own(),
        )
    }
}
