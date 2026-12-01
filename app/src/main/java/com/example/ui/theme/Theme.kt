package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.example.model.JarvisThemeStyle

val LocalJarvisPalette = staticCompositionLocalOf {
    paletteForTheme(JarvisThemeStyle.ARC_BLUE)
}

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun JarvisTheme(
    themeStyle: JarvisThemeStyle = JarvisThemeStyle.ARC_BLUE,
    content: @Composable () -> Unit
) {
    val palette = paletteForTheme(themeStyle)
    val colorScheme = darkColorScheme(
        primary = palette.primary,
        onPrimary = palette.backgroundDeep,
        secondary = palette.secondary,
        onSecondary = palette.textPrimary,
        tertiary = palette.tertiary,
        background = palette.backgroundDeep,
        onBackground = palette.textPrimary,
        surface = palette.backgroundSurface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.glassSurface,
        onSurfaceVariant = palette.textSecondary,
        outline = palette.glassBorder,
        error = palette.error,
        onError = palette.textPrimary
    )

    CompositionLocalProvider(LocalJarvisPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JarvisTypography,
            shapes = JarvisShapes,
            content = content
        )
    }
}
