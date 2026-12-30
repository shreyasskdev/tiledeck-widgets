package io.github.shreyasskdev.tiledeck.ui.theme

import androidx.annotation.FontRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.shreyasskdev.tiledeck.R

/**
 * The fonts to choose from. Both are variable, and a font ignores the axes it doesn't have, so
 * the same text settings work for each.
 */
enum class AppFont(val label: String, @param:FontRes val resId: Int, val maxWeight: Int) {
    /** The default. Has weight only. Percentages, counts and marks use Geist Mono. */
    Geist("Geist", R.font.geist, 700),

    /** Has roundness, width and slant besides weight and optical size. */
    GoogleSansFlex("Google Sans Flex", R.font.google_sans_flex, 1000);

    companion object {
        fun from(name: String?): AppFont = entries.firstOrNull { it.name == name } ?: Geist
    }
}

/** The font in use. The app and its widgets set it from the saved choice when they start. */
var appFont: AppFont by mutableStateOf(AppFont.Geist)
