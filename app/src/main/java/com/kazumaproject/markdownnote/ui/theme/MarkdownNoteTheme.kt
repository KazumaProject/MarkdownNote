package com.kazumaproject.markdownnote.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.kazumaproject.markdownnote.model.AppThemeMode
import com.kazumaproject.markdownnote.model.StickyColor

@Immutable
data class StickyColorTokens(
    val container: Color,
    val border: Color,
    val content: Color,
    val subContent: Color,
    val accent: Color
)

@Immutable
data class StickyPalette(
    val isDark: Boolean,
    val map: Map<StickyColor, StickyColorTokens>
) {
    fun get(color: StickyColor): StickyColorTokens =
        map[color] ?: map.getValue(StickyColor.NONE)
}

private val LightSkyColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF1A8FE3),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDFF0FF),
    onPrimaryContainer = Color(0xFF0A395E),
    secondary = Color(0xFF4A667E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3EDF7),
    onSecondaryContainer = Color(0xFF1D3244),
    background = Color(0xFFEEF5FC),
    onBackground = Color(0xFF1C242C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C242C),
    surfaceVariant = Color(0xFFE6EFF8),
    onSurfaceVariant = Color(0xFF566676),
    outline = Color(0xFFC9D8E7),
    outlineVariant = Color(0xFFDCE6F0),
    error = Color(0xFFD9383A),
    onError = Color(0xFFFFFFFF)
)

private val DarkSlateColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF4AA8FF),
    onPrimary = Color(0xFF081523),
    primaryContainer = Color(0xFF1A3754),
    onPrimaryContainer = Color(0xFFCDE8FF),
    secondary = Color(0xFF8AA8C7),
    onSecondary = Color(0xFF102030),
    secondaryContainer = Color(0xFF233040),
    onSecondaryContainer = Color(0xFFD2E1F0),
    background = Color(0xFF0F141B),
    onBackground = Color(0xFFE6EDF5),
    surface = Color(0xFF18202A),
    onSurface = Color(0xFFE6EDF5),
    surfaceVariant = Color(0xFF202B38),
    onSurfaceVariant = Color(0xFF9FB0C3),
    outline = Color(0xFF334459),
    outlineVariant = Color(0xFF263344),
    error = Color(0xFFF87171),
    onError = Color(0xFF2D0A0B)
)

private val DarkAmberColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFE07B22),
    onPrimary = Color(0xFF180D05),
    primaryContainer = Color(0xFF3C2410),
    onPrimaryContainer = Color(0xFFFFDCB9),
    secondary = Color(0xFFC7A484),
    onSecondary = Color(0xFF24170B),
    secondaryContainer = Color(0xFF2F251D),
    onSecondaryContainer = Color(0xFFEEDBC9),
    background = Color(0xFF120D09),
    onBackground = Color(0xFFF0E6DC),
    surface = Color(0xFF1E1813),
    onSurface = Color(0xFFF0E6DC),
    surfaceVariant = Color(0xFF282019),
    onSurfaceVariant = Color(0xFFB6A595),
    outline = Color(0xFF47382D),
    outlineVariant = Color(0xFF342921),
    error = Color(0xFFEF6B6B),
    onError = Color(0xFF2A0909)
)

private val LightStickyPalette = StickyPalette(
    isDark = false,
    map = mapOf(
        StickyColor.NONE to StickyColorTokens(
            container = Color(0xFFFFFFFF),
            border = Color(0xFFD5E2EF),
            content = Color(0xFF1C242C),
            subContent = Color(0xFF5B6B7A),
            accent = Color(0xFF1A8FE3)
        ),
        StickyColor.CREAM to StickyColorTokens(
            container = Color(0xFFFFF6C9),
            border = Color(0xFFEAD77E),
            content = Color(0xFF3B320F),
            subContent = Color(0xFF6B5D22),
            accent = Color(0xFFB88A00)
        ),
        StickyColor.MINT to StickyColorTokens(
            container = Color(0xFFDCFCE7),
            border = Color(0xFF9DE3B5),
            content = Color(0xFF133923),
            subContent = Color(0xFF2B6040),
            accent = Color(0xFF16A34A)
        ),
        StickyColor.SKY to StickyColorTokens(
            container = Color(0xFFDFF2FF),
            border = Color(0xFFA0D2F7),
            content = Color(0xFF11314B),
            subContent = Color(0xFF2D5C82),
            accent = Color(0xFF0284C7)
        ),
        StickyColor.LAVENDER to StickyColorTokens(
            container = Color(0xFFEFE5FF),
            border = Color(0xFFCBB1F8),
            content = Color(0xFF2F1A52),
            subContent = Color(0xFF593E86),
            accent = Color(0xFF7C3AED)
        ),
        StickyColor.CORAL to StickyColorTokens(
            container = Color(0xFFFFE5E0),
            border = Color(0xFFF6B7AB),
            content = Color(0xFF4A1C15),
            subContent = Color(0xFF7D3E34),
            accent = Color(0xFFE11D48)
        ),
        StickyColor.GRAPHITE to StickyColorTokens(
            container = Color(0xFFE7ECF2),
            border = Color(0xFFC1CCDA),
            content = Color(0xFF1E293B),
            subContent = Color(0xFF475569),
            accent = Color(0xFF334155)
        )
    )
)

private val DarkSlateStickyPalette = StickyPalette(
    isDark = true,
    map = mapOf(
        StickyColor.NONE to StickyColorTokens(
            container = Color(0xFF18202A),
            border = Color(0xFF2E3D50),
            content = Color(0xFFE6EDF5),
            subContent = Color(0xFF9FB0C3),
            accent = Color(0xFF4AA8FF)
        ),
        StickyColor.CREAM to StickyColorTokens(
            container = Color(0xFF3B341B),
            border = Color(0xFF5C5024),
            content = Color(0xFFFEF0B3),
            subContent = Color(0xFFD7C785),
            accent = Color(0xFFFACC15)
        ),
        StickyColor.MINT to StickyColorTokens(
            container = Color(0xFF163327),
            border = Color(0xFF245741),
            content = Color(0xFFCCF5DF),
            subContent = Color(0xFF8CCCAE),
            accent = Color(0xFF4ADE80)
        ),
        StickyColor.SKY to StickyColorTokens(
            container = Color(0xFF162F46),
            border = Color(0xFF254F73),
            content = Color(0xFFCDE8FF),
            subContent = Color(0xFF8AB8E0),
            accent = Color(0xFF38BDF8)
        ),
        StickyColor.LAVENDER to StickyColorTokens(
            container = Color(0xFF2B2144),
            border = Color(0xFF483770),
            content = Color(0xFFE6DAFF),
            subContent = Color(0xFFB49EE3),
            accent = Color(0xFFC084FC)
        ),
        StickyColor.CORAL to StickyColorTokens(
            container = Color(0xFF3D2122),
            border = Color(0xFF663537),
            content = Color(0xFFFFD9D4),
            subContent = Color(0xFFDFA19A),
            accent = Color(0xFFFB7185)
        ),
        StickyColor.GRAPHITE to StickyColorTokens(
            container = Color(0xFF242C36),
            border = Color(0xFF3B4656),
            content = Color(0xFFE2E8F0),
            subContent = Color(0xFF94A3B8),
            accent = Color(0xFFCBD5E1)
        )
    )
)

private val DarkAmberStickyPalette = StickyPalette(
    isDark = true,
    map = mapOf(
        StickyColor.NONE to StickyColorTokens(
            container = Color(0xFF1E1813),
            border = Color(0xFF3E3127),
            content = Color(0xFFF0E6DC),
            subContent = Color(0xFFB6A595),
            accent = Color(0xFFE07B22)
        ),
        StickyColor.CREAM to StickyColorTokens(
            container = Color(0xFF3B2F17),
            border = Color(0xFF604D23),
            content = Color(0xFFFFEBB0),
            subContent = Color(0xFFD7BF7F),
            accent = Color(0xFFF5B942)
        ),
        StickyColor.MINT to StickyColorTokens(
            container = Color(0xFF1B2E23),
            border = Color(0xFF2C4D3A),
            content = Color(0xFFD1F2DC),
            subContent = Color(0xFF90C2A2),
            accent = Color(0xFF4CC980)
        ),
        StickyColor.SKY to StickyColorTokens(
            container = Color(0xFF1A2A39),
            border = Color(0xFF2D465F),
            content = Color(0xFFD2E8FB),
            subContent = Color(0xFF92B6D6),
            accent = Color(0xFF54A8EF)
        ),
        StickyColor.LAVENDER to StickyColorTokens(
            container = Color(0xFF2C2038),
            border = Color(0xFF4A365D),
            content = Color(0xFFE7D9F7),
            subContent = Color(0xFFB9A1D4),
            accent = Color(0xFFB78BFA)
        ),
        StickyColor.CORAL to StickyColorTokens(
            container = Color(0xFF3D211B),
            border = Color(0xFF63352B),
            content = Color(0xFFFFD9CE),
            subContent = Color(0xFFD9A091),
            accent = Color(0xFFF47C5D)
        ),
        StickyColor.GRAPHITE to StickyColorTokens(
            container = Color(0xFF29231F),
            border = Color(0xFF453B34),
            content = Color(0xFFE7DED6),
            subContent = Color(0xFFA8998D),
            accent = Color(0xFFC9B9AA)
        )
    )
)

fun stickyPaletteFor(themeMode: AppThemeMode, isSystemDark: Boolean): StickyPalette =
    when (themeMode) {
        AppThemeMode.LIGHT_SKY -> LightStickyPalette
        AppThemeMode.DARK_SLATE -> DarkSlateStickyPalette
        AppThemeMode.DARK_AMBER -> DarkAmberStickyPalette
        AppThemeMode.SYSTEM -> if (isSystemDark) DarkSlateStickyPalette else LightStickyPalette
    }

fun stickySwatchForWidget(color: StickyColor, isDark: Boolean): Long {
    val tokens = (if (isDark) DarkSlateStickyPalette else LightStickyPalette).get(
        if (color == StickyColor.NONE) StickyColor.CREAM else color
    )
    return tokens.container.value.shr(32).toLong()
}

val LocalStickyPalette = staticCompositionLocalOf { LightStickyPalette }

private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun MarkdownNoteTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isSystemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.LIGHT_SKY -> false
        AppThemeMode.DARK_SLATE, AppThemeMode.DARK_AMBER -> true
        AppThemeMode.SYSTEM -> isSystemDark
    }
    val colorScheme = when (themeMode) {
        AppThemeMode.LIGHT_SKY -> LightSkyColorScheme
        AppThemeMode.DARK_SLATE -> DarkSlateColorScheme
        AppThemeMode.DARK_AMBER -> DarkAmberColorScheme
        AppThemeMode.SYSTEM -> if (isSystemDark) DarkSlateColorScheme else LightSkyColorScheme
    }
    val stickyPalette = stickyPaletteFor(themeMode, isSystemDark)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }
        }
    }

    CompositionLocalProvider(LocalStickyPalette provides stickyPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
