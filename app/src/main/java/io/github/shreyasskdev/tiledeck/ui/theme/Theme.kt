package io.github.shreyasskdev.tiledeck.ui.theme

import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity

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

/** Android can make a color scheme from the wallpaper since version 12. */
val hasWallpaperColors: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

// Without wallpaper colors the app is black, white and gray. Green (tertiary) and red (error) are
// kept for attendance, so a color always means something.

private fun neutralScheme(
    base: ColorScheme,
    page: Color,
    ink: Color,
    quietInk: Color,
    sheet: Color,
    card: Color,
    control: Color,
    line: Color,
    strongLine: Color,
) = base.copy(
    primary = ink,
    onPrimary = page,
    primaryContainer = control,
    onPrimaryContainer = ink,
    secondary = ink,
    onSecondary = page,
    secondaryContainer = control,
    onSecondaryContainer = ink,
    background = page,
    onBackground = ink,
    surface = page,
    onSurface = ink,
    onSurfaceVariant = quietInk,
    surfaceVariant = control,
    surfaceTint = Color.Transparent,
    surfaceBright = page,
    surfaceContainerLowest = page,
    surfaceContainerLow = sheet,
    surfaceContainer = sheet,
    surfaceContainerHigh = card,
    surfaceContainerHighest = control,
    outline = strongLine,
    outlineVariant = line,
)

private val LightScheme = neutralScheme(
    base = lightColorScheme(
        tertiary = Color(0xFF0B7A3E),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFD5F0DF),
        onTertiaryContainer = Color(0xFF07522A),
        error = Color(0xFFC3142D),
        onError = Color.White,
        errorContainer = Color(0xFFFBDDE0),
        onErrorContainer = Color(0xFF8A0E20),
    ),
    page = Color.White,
    ink = Color(0xFF0F0F0F),
    quietInk = Color(0xFF5A5A5A),
    sheet = Color.White,
    card = Color(0xFFF3F3F3),
    control = Color(0xFFE4E4E4),
    line = Color(0xFFD8D8D8),
    strongLine = Color(0xFF7A7A7A),
)

private val DarkScheme = neutralScheme(
    base = darkColorScheme(
        tertiary = Color(0xFF5FD38D),
        onTertiary = Color(0xFF00391C),
        tertiaryContainer = Color(0xFF174229),
        onTertiaryContainer = Color(0xFFB9F1CD),
        error = Color(0xFFFF8A92),
        onError = Color(0xFF4A0410),
        errorContainer = Color(0xFF552026),
        onErrorContainer = Color(0xFFFFDADD),
    ),
    page = Color(0xFF111111),
    ink = Color.White,
    quietInk = Color(0xFFB4B4B4),
    sheet = Color(0xFF1B1B1B),
    card = Color(0xFF262626),
    control = Color(0xFF3A3A3A),
    line = Color(0xFF3A3A3A),
    strongLine = Color(0xFF8C8C8C),
)

@Composable
fun AttendanceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),   // follows system automatically
    wallpaperColors: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val largeText = LocalDensity.current.fontScale > 1.3f

    val colorScheme = when {
        wallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            (if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context))
                // Material makes these two pairs equal, but some phones send a light "background" for
                // the dark theme, which left white text on a light page.
                .let { it.copy(background = it.surface, onBackground = it.onSurface) }
        darkTheme -> DarkScheme
        else -> LightScheme
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        typography = remember(largeText) { appTypography(hyphenate = largeText) },
        shapes = AppShapes,
        content = content,
    )
}
