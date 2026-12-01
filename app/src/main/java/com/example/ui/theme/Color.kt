package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.model.JarvisThemeStyle

data class JarvisPalette(
    val style: JarvisThemeStyle,
    val backgroundDeep: Color,
    val backgroundSurface: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val glowCore: Color,
    val particleEmerald: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val success: Color,
    val warning: Color,
    val error: Color
)

fun paletteForTheme(style: JarvisThemeStyle): JarvisPalette = when (style) {
    JarvisThemeStyle.ARC_BLUE -> JarvisPalette(
        style = style,
        backgroundDeep = Color(0xFF030711),
        backgroundSurface = Color(0xFF081224),
        glassSurface = Color(0xB30B1A33),
        glassBorder = Color(0x6600E5FF),
        primary = Color(0xFF00E5FF),
        secondary = Color(0xFF2979FF),
        tertiary = Color(0xFF1DE9B6),
        glowCore = Color(0xFF80F3FF),
        particleEmerald = Color(0xFF00E676),
        textPrimary = Color(0xFFF0F8FF),
        textSecondary = Color(0xFF8FB3D9),
        success = Color(0xFF00E676),
        warning = Color(0xFFFFC107),
        error = Color(0xFFFF3D57)
    )
    JarvisThemeStyle.AMBER_GOLD -> JarvisPalette(
        style = style,
        backgroundDeep = Color(0xFF0A0702),
        backgroundSurface = Color(0xFF191206),
        glassSurface = Color(0xB3221808),
        glassBorder = Color(0x66FFB300),
        primary = Color(0xFFFFCA28),
        secondary = Color(0xFFFF8F00),
        tertiary = Color(0xFFFFE082),
        glowCore = Color(0xFFFFF3C4),
        particleEmerald = Color(0xFF69F0AE),
        textPrimary = Color(0xFFFFF8E1),
        textSecondary = Color(0xFFD6B982),
        success = Color(0xFF00E676),
        warning = Color(0xFFFFAB00),
        error = Color(0xFFFF5252)
    )
    JarvisThemeStyle.CYBER_PURPLE -> JarvisPalette(
        style = style,
        backgroundDeep = Color(0xFF070312),
        backgroundSurface = Color(0xFF130926),
        glassSurface = Color(0xB31B0E35),
        glassBorder = Color(0x66B388FF),
        primary = Color(0xFFBB86FC),
        secondary = Color(0xFF7C4DFF),
        tertiary = Color(0xFF00E5FF),
        glowCore = Color(0xFFE3C8FF),
        particleEmerald = Color(0xFF00E676),
        textPrimary = Color(0xFFF7F0FF),
        textSecondary = Color(0xFFB39DDB),
        success = Color(0xFF00E676),
        warning = Color(0xFFFFD54F),
        error = Color(0xFFFF4081)
    )
    JarvisThemeStyle.EMERALD_GREEN -> JarvisPalette(
        style = style,
        backgroundDeep = Color(0xFF020C08),
        backgroundSurface = Color(0xFF061E14),
        glassSurface = Color(0xB3092A1C),
        glassBorder = Color(0x6600E676),
        primary = Color(0xFF00E676),
        secondary = Color(0xFF00BFA5),
        tertiary = Color(0xFF18FFFF),
        glowCore = Color(0xFFA7FFEB),
        particleEmerald = Color(0xFF69F0AE),
        textPrimary = Color(0xFFE8FFF5),
        textSecondary = Color(0xFF80CBC4),
        success = Color(0xFF00E676),
        warning = Color(0xFFFFCA28),
        error = Color(0xFFFF5252)
    )
    JarvisThemeStyle.ICE_WHITE -> JarvisPalette(
        style = style,
        backgroundDeep = Color(0xFF060A10),
        backgroundSurface = Color(0xFF101824),
        glassSurface = Color(0xB3192434),
        glassBorder = Color(0x66E0F7FA),
        primary = Color(0xFFE0F7FA),
        secondary = Color(0xFF80DEEA),
        tertiary = Color(0xFFB2EBF2),
        glowCore = Color(0xFFFFFFFF),
        particleEmerald = Color(0xFF64FFDA),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFB0BEC5),
        success = Color(0xFF69F0AE),
        warning = Color(0xFFFFE082),
        error = Color(0xFFFF6E6E)
    )
    JarvisThemeStyle.NEON_RED -> JarvisPalette(
        style = style,
        backgroundDeep = Color(0xFF0D0205),
        backgroundSurface = Color(0xFF21070E),
        glassSurface = Color(0xB32C0B14),
        glassBorder = Color(0x66FF1744),
        primary = Color(0xFFFF2E55),
        secondary = Color(0xFFFF6D00),
        tertiary = Color(0xFF00E5FF),
        glowCore = Color(0xFFFFB3C1),
        particleEmerald = Color(0xFF00E676),
        textPrimary = Color(0xFFFFEFF2),
        textSecondary = Color(0xFFD99AA6),
        success = Color(0xFF00E676),
        warning = Color(0xFFFFB300),
        error = Color(0xFFFF1744)
    )
}
