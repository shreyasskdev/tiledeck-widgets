package io.github.shreyasskdev.tiledeck.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

enum class ThemeMode(val label: String) {
    System("System"), Light("Light"), Dark("Dark");

    @Composable
    fun isDark(): Boolean = when (this) {
        System -> isSystemInDarkTheme()
        Light -> false
        Dark -> true
    }

    companion object {
        fun from(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: System
    }
}

@Composable
fun AttendanceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),   // follows system automatically
    dynamicColor: Boolean = true,                 // wallpaper-driven personalization
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val font = appFont

    val colorScheme = when {
        // Android 12+ → pull palette from the user's wallpaper
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        // Fallbacks
        darkTheme -> darkColorScheme()
        else -> expressiveLightColorScheme()
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        typography = remember(font) { appTypography(font) },
        shapes = ExpressiveShapes,
        content = content,
    )
}