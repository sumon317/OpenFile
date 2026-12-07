package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED
}

enum class AppThemeCategory(val label: String) {
    PROFESSIONAL("Professional"),
    CUTE("Cute & Cozy"),
    EXPRESSIVE("Vibrant & Studio")
}

enum class AppThemePreset(
    val label: String,
    val tagline: String,
    val category: AppThemeCategory,
    val previewPrimary: Long,
    val previewSecondary: Long,
    val previewSurfaceLight: Long,
    val previewSurfaceDark: Long
) {
    CLASSIC_COBALT(
        label = "Classic Cobalt",
        tagline = "Crisp indigo & teal",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFF005AC1,
        previewSecondary = 0xFF006A6A,
        previewSurfaceLight = 0xFFF9F9FF,
        previewSurfaceDark = 0xFF111318
    ),
    OBSIDIAN_GOLD(
        label = "Obsidian Gold",
        tagline = "Executive slate & champagne",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFFC6932C,
        previewSecondary = 0xFF7B6B4F,
        previewSurfaceLight = 0xFFFAF8F4,
        previewSurfaceDark = 0xFF121316
    ),
    NORDIC_FROST(
        label = "Nordic Frost",
        tagline = "Scandinavian arctic blue",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFF2B6CB0,
        previewSecondary = 0xFF319795,
        previewSurfaceLight = 0xFFF4F8FB,
        previewSurfaceDark = 0xFF121820
    ),
    EMERALD_EXECUTIVE(
        label = "Emerald Studio",
        tagline = "Refined forest & jade",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFF0F766E,
        previewSecondary = 0xFF2F855A,
        previewSurfaceLight = 0xFFF3FAF7,
        previewSurfaceDark = 0xFF0E1715
    ),
    MONOCHROME_INK(
        label = "Swiss Ink",
        tagline = "Editorial minimalist",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFF2B2D33,
        previewSecondary = 0xFF6B7280,
        previewSurfaceLight = 0xFFFAFAFA,
        previewSurfaceDark = 0xFF121214
    ),
    SAKURA_BLOSSOM(
        label = "Sakura Blossom",
        tagline = "Soft cherry petal pink",
        category = AppThemeCategory.CUTE,
        previewPrimary = 0xFFE25C8E,
        previewSecondary = 0xFFF497B6,
        previewSurfaceLight = 0xFFFFF5F8,
        previewSurfaceDark = 0xFF1B1217
    ),
    MATCHA_LATTE(
        label = "Matcha Latte",
        tagline = "Creamy oat & matcha",
        category = AppThemeCategory.CUTE,
        previewPrimary = 0xFF5A8F55,
        previewSecondary = 0xFF94B47B,
        previewSurfaceLight = 0xFFF6FAF2,
        previewSurfaceDark = 0xFF131912
    ),
    LAVENDER_DREAM(
        label = "Lavender Dream",
        tagline = "Dreamy pastel lilac",
        category = AppThemeCategory.CUTE,
        previewPrimary = 0xFF7E5FD4,
        previewSecondary = 0xFFB095F0,
        previewSurfaceLight = 0xFFF8F5FF,
        previewSurfaceDark = 0xFF161321
    ),
    PEACH_MILK(
        label = "Peach Milk",
        tagline = "Warm apricot & cream",
        category = AppThemeCategory.CUTE,
        previewPrimary = 0xFFE37252,
        previewSecondary = 0xFFF4A287,
        previewSurfaceLight = 0xFFFFF6F2,
        previewSurfaceDark = 0xFF1C1411
    ),
    BERRY_MOCHI(
        label = "Berry Mochi",
        tagline = "Kawaii berry & mint",
        category = AppThemeCategory.CUTE,
        previewPrimary = 0xFFC74E8E,
        previewSecondary = 0xFF4FB9B4,
        previewSurfaceLight = 0xFFFFF4FA,
        previewSurfaceDark = 0xFF1B1219
    ),
    CYBER_SYNTH(
        label = "Cyber Synth",
        tagline = "Neon cyan & magenta",
        category = AppThemeCategory.EXPRESSIVE,
        previewPrimary = 0xFF00ACC1,
        previewSecondary = 0xFFE91E8C,
        previewSurfaceLight = 0xFFF2FAFC,
        previewSurfaceDark = 0xFF0D1021
    ),
    SUNSET_EMBER(
        label = "Sunset Ember",
        tagline = "Terracotta & amber glow",
        category = AppThemeCategory.EXPRESSIVE,
        previewPrimary = 0xFFD94E34,
        previewSecondary = 0xFFEA8C24,
        previewSurfaceLight = 0xFFFFF6F3,
        previewSurfaceDark = 0xFF1B1210
    )
}

val OpenFileShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimaryLight,
    onPrimary = OnCobaltPrimaryLight,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = OnCobaltContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = OnSlateSecondaryLight,
    secondaryContainer = SlateContainerLight,
    onSecondaryContainer = OnSlateContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = OnAmberTertiaryLight,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = OnAmberTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    inverseSurface = InverseSurfaceLight,
    inverseOnSurface = InverseOnSurfaceLight,
    inversePrimary = InversePrimaryLight
)

private val DarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = OnCobaltPrimaryDark,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = OnCobaltContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = OnSlateSecondaryDark,
    secondaryContainer = SlateContainerDark,
    onSecondaryContainer = OnSlateContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = OnAmberTertiaryDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = OnAmberContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    inverseSurface = InverseSurfaceDark,
    inverseOnSurface = InverseOnSurfaceDark,
    inversePrimary = InversePrimaryDark
)

private fun buildLightPresetScheme(
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    secondary: Color,
    secondaryContainer: Color,
    onSecondaryContainer: Color,
    tertiary: Color,
    tertiaryContainer: Color,
    onTertiaryContainer: Color,
    surface: Color,
    surfaceLow: Color,
    surfaceMed: Color,
    surfaceHigh: Color,
    surfaceHighest: Color,
    onSurface: Color = Color(0xFF1B1B1F),
    onSurfaceVariant: Color = Color(0xFF4B4B55),
    outlineVariant: Color = Color(0xFFD2CDD8)
): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = Color.White,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = Color.White,
    tertiaryContainer = tertiaryContainer,
    onTertiaryContainer = onTertiaryContainer,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = surface,
    onBackground = onSurface,
    surface = surface,
    onSurface = onSurface,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = surfaceLow,
    surfaceContainer = surfaceMed,
    surfaceContainerHigh = surfaceHigh,
    surfaceContainerHighest = surfaceHighest,
    surfaceVariant = surfaceHigh,
    onSurfaceVariant = onSurfaceVariant,
    outline = onSurfaceVariant.copy(alpha = 0.65f),
    outlineVariant = outlineVariant,
    inverseSurface = Color(0xFF2D2C32),
    inverseOnSurface = Color(0xFFF5F3F7),
    inversePrimary = primaryContainer
)

private fun buildDarkPresetScheme(
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    secondary: Color,
    secondaryContainer: Color,
    onSecondaryContainer: Color,
    tertiary: Color,
    tertiaryContainer: Color,
    onTertiaryContainer: Color,
    surface: Color,
    surfaceLowest: Color,
    surfaceLow: Color,
    surfaceMed: Color,
    surfaceHigh: Color,
    surfaceHighest: Color,
    onSurface: Color = Color(0xFFECEBF2),
    onSurfaceVariant: Color = Color(0xFFC4C2CE),
    outlineVariant: Color = Color(0xFF43424E)
): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = Color(0xFF16161B),
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = Color(0xFF16161B),
    tertiaryContainer = tertiaryContainer,
    onTertiaryContainer = onTertiaryContainer,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = surface,
    onBackground = onSurface,
    surface = surface,
    onSurface = onSurface,
    surfaceContainerLowest = surfaceLowest,
    surfaceContainerLow = surfaceLow,
    surfaceContainer = surfaceMed,
    surfaceContainerHigh = surfaceHigh,
    surfaceContainerHighest = surfaceHighest,
    surfaceVariant = surfaceHigh,
    onSurfaceVariant = onSurfaceVariant,
    outline = onSurfaceVariant.copy(alpha = 0.65f),
    outlineVariant = outlineVariant,
    inverseSurface = onSurface,
    inverseOnSurface = surface,
    inversePrimary = primaryContainer
)

fun colorSchemeForPreset(preset: AppThemePreset, useDark: Boolean): ColorScheme {
    if (preset == AppThemePreset.CLASSIC_COBALT) {
        return if (useDark) DarkColorScheme else LightColorScheme
    }
    return when (preset) {
        AppThemePreset.CLASSIC_COBALT -> if (useDark) DarkColorScheme else LightColorScheme

        AppThemePreset.OBSIDIAN_GOLD -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFE9C065),
            onPrimary = Color(0xFF3A2900),
            primaryContainer = Color(0xFF563F00),
            onPrimaryContainer = Color(0xFFFFE2A8),
            secondary = Color(0xFFD0C3AC),
            secondaryContainer = Color(0xFF453D30),
            onSecondaryContainer = Color(0xFFEDE0C8),
            tertiary = Color(0xFF9AC5C2),
            tertiaryContainer = Color(0xFF264745),
            onTertiaryContainer = Color(0xFFCDEEEB),
            surface = Color(0xFF121316),
            surfaceLowest = Color(0xFF0C0D0F),
            surfaceLow = Color(0xFF191A1F),
            surfaceMed = Color(0xFF202127),
            surfaceHigh = Color(0xFF2A2B32),
            surfaceHighest = Color(0xFF35363E),
            outlineVariant = Color(0xFF47453F)
        ) else buildLightPresetScheme(
            primary = Color(0xFF8C6200),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFE2A4),
            onPrimaryContainer = Color(0xFF2D1D00),
            secondary = Color(0xFF6B5D47),
            secondaryContainer = Color(0xFFF3E4CE),
            onSecondaryContainer = Color(0xFF251B0B),
            tertiary = Color(0xFF2C6B68),
            tertiaryContainer = Color(0xFFC5ECE9),
            onTertiaryContainer = Color(0xFF052423),
            surface = Color(0xFFFAF8F4),
            surfaceLow = Color(0xFFF4F1EA),
            surfaceMed = Color(0xFFEEEAE1),
            surfaceHigh = Color(0xFFE7E2D7),
            surfaceHighest = Color(0xFFE0DACD),
            outlineVariant = Color(0xFFD5CEBF)
        )

        AppThemePreset.NORDIC_FROST -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFF88C0D0),
            onPrimary = Color(0xFF062C38),
            primaryContainer = Color(0xFF1E4A5C),
            onPrimaryContainer = Color(0xFFD0F0F8),
            secondary = Color(0xFF81A1C1),
            secondaryContainer = Color(0xFF2B3E52),
            onSecondaryContainer = Color(0xFFD4E4F7),
            tertiary = Color(0xFF8FBCBB),
            tertiaryContainer = Color(0xFF234747),
            onTertiaryContainer = Color(0xFFCBECEB),
            surface = Color(0xFF12171F),
            surfaceLowest = Color(0xFF0C1016),
            surfaceLow = Color(0xFF18202B),
            surfaceMed = Color(0xFF1E2836),
            surfaceHigh = Color(0xFF273344),
            surfaceHighest = Color(0xFF324054),
            outlineVariant = Color(0xFF3E4E63)
        ) else buildLightPresetScheme(
            primary = Color(0xFF2B6CB0),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD4E8FC),
            onPrimaryContainer = Color(0xFF092545),
            secondary = Color(0xFF4A667E),
            secondaryContainer = Color(0xFFDCE9F4),
            onSecondaryContainer = Color(0xFF122636),
            tertiary = Color(0xFF2C7A7B),
            tertiaryContainer = Color(0xFFC6F1F0),
            onTertiaryContainer = Color(0xFF062A2A),
            surface = Color(0xFFF4F8FB),
            surfaceLow = Color(0xFFECF3F8),
            surfaceMed = Color(0xFFE5EEF5),
            surfaceHigh = Color(0xFFDCE7F0),
            surfaceHighest = Color(0xFFD4E0EB),
            outlineVariant = Color(0xFFC0D0DE)
        )

        AppThemePreset.EMERALD_EXECUTIVE -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFF5EEAD4),
            onPrimary = Color(0xFF003730),
            primaryContainer = Color(0xFF0F5147),
            onPrimaryContainer = Color(0xFFB5F7EC),
            secondary = Color(0xFF86EFAC),
            secondaryContainer = Color(0xFF1E4730),
            onSecondaryContainer = Color(0xFFC9FADB),
            tertiary = Color(0xFFA7C7E7),
            tertiaryContainer = Color(0xFF24405C),
            onTertiaryContainer = Color(0xFFD6E9FA),
            surface = Color(0xFF0E1614),
            surfaceLowest = Color(0xFF080E0D),
            surfaceLow = Color(0xFF14201D),
            surfaceMed = Color(0xFF1A2825),
            surfaceHigh = Color(0xFF233430),
            surfaceHighest = Color(0xFF2D413C),
            outlineVariant = Color(0xFF3B514B)
        ) else buildLightPresetScheme(
            primary = Color(0xFF0F766E),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFC2F3EC),
            onPrimaryContainer = Color(0xFF002925),
            secondary = Color(0xFF2F7A54),
            secondaryContainer = Color(0xFFD2F2E0),
            onSecondaryContainer = Color(0xFF092917),
            tertiary = Color(0xFF3B668C),
            tertiaryContainer = Color(0xFFD6E8FA),
            onTertiaryContainer = Color(0xFF0C2236),
            surface = Color(0xFFF3FAF7),
            surfaceLow = Color(0xFFECF6F2),
            surfaceMed = Color(0xFFE4F0EC),
            surfaceHigh = Color(0xFFDBE9E4),
            surfaceHighest = Color(0xFFD2E2DC),
            outlineVariant = Color(0xFFBED3CB)
        )

        AppThemePreset.MONOCHROME_INK -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFE5E7EB),
            onPrimary = Color(0xFF111214),
            primaryContainer = Color(0xFF34363C),
            onPrimaryContainer = Color(0xFFF3F4F6),
            secondary = Color(0xFFB8BCC6),
            secondaryContainer = Color(0xFF2C2E33),
            onSecondaryContainer = Color(0xFFE2E4EA),
            tertiary = Color(0xFF9CA3AF),
            tertiaryContainer = Color(0xFF282A30),
            onTertiaryContainer = Color(0xFFE5E7EB),
            surface = Color(0xFF111214),
            surfaceLowest = Color(0xFF0A0A0C),
            surfaceLow = Color(0xFF18191C),
            surfaceMed = Color(0xFF1F2024),
            surfaceHigh = Color(0xFF292B30),
            surfaceHighest = Color(0xFF34363D),
            outlineVariant = Color(0xFF42444C)
        ) else buildLightPresetScheme(
            primary = Color(0xFF202227),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE2E4EA),
            onPrimaryContainer = Color(0xFF111214),
            secondary = Color(0xFF525660),
            secondaryContainer = Color(0xFFE8E9EE),
            onSecondaryContainer = Color(0xFF1C1E22),
            tertiary = Color(0xFF6B7280),
            tertiaryContainer = Color(0xFFECEEF2),
            onTertiaryContainer = Color(0xFF1F2227),
            surface = Color(0xFFFAFAFB),
            surfaceLow = Color(0xFFF3F4F6),
            surfaceMed = Color(0xFFECEEF1),
            surfaceHigh = Color(0xFFE4E6EB),
            surfaceHighest = Color(0xFFDCE0E6),
            outlineVariant = Color(0xFFCBCFD6)
        )

        AppThemePreset.SAKURA_BLOSSOM -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFFFA6C9),
            onPrimary = Color(0xFF4F0E2B),
            primaryContainer = Color(0xFF742146),
            onPrimaryContainer = Color(0xFFFFDCE8),
            secondary = Color(0xFFF5B8CC),
            secondaryContainer = Color(0xFF593142),
            onSecondaryContainer = Color(0xFFFFDFE9),
            tertiary = Color(0xFFFFCFA8),
            tertiaryContainer = Color(0xFF5D3B22),
            onTertiaryContainer = Color(0xFFFFE5D0),
            surface = Color(0xFF1A1116),
            surfaceLowest = Color(0xFF120B0F),
            surfaceLow = Color(0xFF23181E),
            surfaceMed = Color(0xFF2B1E25),
            surfaceHigh = Color(0xFF36262F),
            surfaceHighest = Color(0xFF41303A),
            outlineVariant = Color(0xFF59404E)
        ) else buildLightPresetScheme(
            primary = Color(0xFFD64B82),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFD8E7),
            onPrimaryContainer = Color(0xFF3E001E),
            secondary = Color(0xFFB35D7D),
            secondaryContainer = Color(0xFFFFE2EC),
            onSecondaryContainer = Color(0xFF3A1021),
            tertiary = Color(0xFFC26D4A),
            tertiaryContainer = Color(0xFFFFE3D6),
            onTertiaryContainer = Color(0xFF381607),
            surface = Color(0xFFFFF5F8),
            surfaceLow = Color(0xFFFFECF2),
            surfaceMed = Color(0xFFFCE4EC),
            surfaceHigh = Color(0xFFF7DBE5),
            surfaceHighest = Color(0xFFF2D1DD),
            onSurface = Color(0xFF2B1820),
            onSurfaceVariant = Color(0xFF634452),
            outlineVariant = Color(0xFFE7C2D1)
        )

        AppThemePreset.MATCHA_LATTE -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFA8D89B),
            onPrimary = Color(0xFF143810),
            primaryContainer = Color(0xFF2C5525),
            onPrimaryContainer = Color(0xFFD6F4CE),
            secondary = Color(0xFFC7D6B5),
            secondaryContainer = Color(0xFF3E4B33),
            onSecondaryContainer = Color(0xFFE3F0D5),
            tertiary = Color(0xFFE5C99E),
            tertiaryContainer = Color(0xFF544326),
            onTertiaryContainer = Color(0xFFFFE8C4),
            surface = Color(0xFF121811),
            surfaceLowest = Color(0xFF0C100B),
            surfaceLow = Color(0xFF192118),
            surfaceMed = Color(0xFF202A1E),
            surfaceHigh = Color(0xFF2A3527),
            surfaceHighest = Color(0xFF354132),
            outlineVariant = Color(0xFF475743)
        ) else buildLightPresetScheme(
            primary = Color(0xFF4C8047),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD3F2CC),
            onPrimaryContainer = Color(0xFF0B2909),
            secondary = Color(0xFF6B7F58),
            secondaryContainer = Color(0xFFE1EED5),
            onSecondaryContainer = Color(0xFF1C2911),
            tertiary = Color(0xFF9A7745),
            tertiaryContainer = Color(0xFFF8E7CC),
            onTertiaryContainer = Color(0xFF2E1E06),
            surface = Color(0xFFF7FAF2),
            surfaceLow = Color(0xFFF0F5E9),
            surfaceMed = Color(0xFFE8EFE0),
            surfaceHigh = Color(0xFFE0E8D6),
            surfaceHighest = Color(0xFFD7E1CB),
            onSurface = Color(0xFF1C2419),
            onSurfaceVariant = Color(0xFF4D5947),
            outlineVariant = Color(0xFFC8D4BC)
        )

        AppThemePreset.LAVENDER_DREAM -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFC7B3FF),
            onPrimary = Color(0xFF2E1569),
            primaryContainer = Color(0xFF4A2E8F),
            onPrimaryContainer = Color(0xFFE8DDFF),
            secondary = Color(0xFFD2C2EC),
            secondaryContainer = Color(0xFF45395E),
            onSecondaryContainer = Color(0xFFECE2FF),
            tertiary = Color(0xFFF3B3D7),
            tertiaryContainer = Color(0xFF5F304D),
            onTertiaryContainer = Color(0xFFFFDCEB),
            surface = Color(0xFF15121F),
            surfaceLowest = Color(0xFF0E0C16),
            surfaceLow = Color(0xFF1D192B),
            surfaceMed = Color(0xFF241F35),
            surfaceHigh = Color(0xFF2F2944),
            surfaceHighest = Color(0xFF3A3352),
            outlineVariant = Color(0xFF4D4568)
        ) else buildLightPresetScheme(
            primary = Color(0xFF6F4EC9),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE8DDFF),
            onPrimaryContainer = Color(0xFF22075C),
            secondary = Color(0xFF7B679E),
            secondaryContainer = Color(0xFFEDE4FF),
            onSecondaryContainer = Color(0xFF26183E),
            tertiary = Color(0xFFB45B8E),
            tertiaryContainer = Color(0xFFFFDCEF),
            onTertiaryContainer = Color(0xFF3B0C28),
            surface = Color(0xFFF8F5FF),
            surfaceLow = Color(0xFFF1ECFC),
            surfaceMed = Color(0xFFEAE3F8),
            surfaceHigh = Color(0xFFE2DAF3),
            surfaceHighest = Color(0xFFD9CFEE),
            onSurface = Color(0xFF1E192B),
            onSurfaceVariant = Color(0xFF524969),
            outlineVariant = Color(0xFFCFC3E4)
        )

        AppThemePreset.PEACH_MILK -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFFFB49A),
            onPrimary = Color(0xFF521B0A),
            primaryContainer = Color(0xFF7A311B),
            onPrimaryContainer = Color(0xFFFFDFD4),
            secondary = Color(0xFFF2C2AE),
            secondaryContainer = Color(0xFF59382B),
            onSecondaryContainer = Color(0xFFFFE3D8),
            tertiary = Color(0xFFEAC78A),
            tertiaryContainer = Color(0xFF57421B),
            onTertiaryContainer = Color(0xFFFFE8BD),
            surface = Color(0xFF1B1310),
            surfaceLowest = Color(0xFF130D0A),
            surfaceLow = Color(0xFF241A16),
            surfaceMed = Color(0xFF2C201C),
            surfaceHigh = Color(0xFF382A24),
            surfaceHighest = Color(0xFF44342E),
            outlineVariant = Color(0xFF5A453D)
        ) else buildLightPresetScheme(
            primary = Color(0xFFD45E3E),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDDD2),
            onPrimaryContainer = Color(0xFF3F1004),
            secondary = Color(0xFFA86A54),
            secondaryContainer = Color(0xFFFFE5DB),
            onSecondaryContainer = Color(0xFF381A0F),
            tertiary = Color(0xFFB57B2E),
            tertiaryContainer = Color(0xFFFFE8C4),
            onTertiaryContainer = Color(0xFF362004),
            surface = Color(0xFFFFF6F2),
            surfaceLow = Color(0xFFFFEDE6),
            surfaceMed = Color(0xFFFCE5DC),
            surfaceHigh = Color(0xFFF7DCD2),
            surfaceHighest = Color(0xFFF1D2C6),
            onSurface = Color(0xFF291A15),
            onSurfaceVariant = Color(0xFF63483F),
            outlineVariant = Color(0xFFE5C5B9)
        )

        AppThemePreset.BERRY_MOCHI -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFFF9BD0),
            onPrimary = Color(0xFF520835),
            primaryContainer = Color(0xFF781D52),
            onPrimaryContainer = Color(0xFFFFD8ED),
            secondary = Color(0xFF8BE5E0),
            secondaryContainer = Color(0xFF1C4F4C),
            onSecondaryContainer = Color(0xFFC9FAF7),
            tertiary = Color(0xFFCBB6FF),
            tertiaryContainer = Color(0xFF47337A),
            onTertiaryContainer = Color(0xFFE9DEFF),
            surface = Color(0xFF1A1118),
            surfaceLowest = Color(0xFF110B10),
            surfaceLow = Color(0xFF231821),
            surfaceMed = Color(0xFF2C1F29),
            surfaceHigh = Color(0xFF372734),
            surfaceHighest = Color(0xFF433140),
            outlineVariant = Color(0xFF5A4256)
        ) else buildLightPresetScheme(
            primary = Color(0xFFC04288),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFD6EC),
            onPrimaryContainer = Color(0xFF3D0024),
            secondary = Color(0xFF2B8E89),
            secondaryContainer = Color(0xFFC9F6F3),
            onSecondaryContainer = Color(0xFF062C2A),
            tertiary = Color(0xFF7B5AC4),
            tertiaryContainer = Color(0xFFEBE0FF),
            onTertiaryContainer = Color(0xFF240F52),
            surface = Color(0xFFFFF4FA),
            surfaceLow = Color(0xFFFCEAF4),
            surfaceMed = Color(0xFFF7E2EE),
            surfaceHigh = Color(0xFFF2D8E7),
            surfaceHighest = Color(0xFFECCEE0),
            onSurface = Color(0xFF2A1724),
            onSurfaceVariant = Color(0xFF614458),
            outlineVariant = Color(0xFFE3C0D5)
        )

        AppThemePreset.CYBER_SYNTH -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFF38E8FF),
            onPrimary = Color(0xFF00363F),
            primaryContainer = Color(0xFF004F5C),
            onPrimaryContainer = Color(0xFFA6F5FF),
            secondary = Color(0xFFFF6BC8),
            secondaryContainer = Color(0xFF6B174D),
            onSecondaryContainer = Color(0xFFFFD6EE),
            tertiary = Color(0xFF9F8CFF),
            tertiaryContainer = Color(0xFF36287A),
            onTertiaryContainer = Color(0xFFE2DCFF),
            surface = Color(0xFF0D1020),
            surfaceLowest = Color(0xFF070914),
            surfaceLow = Color(0xFF14182E),
            surfaceMed = Color(0xFF1B203B),
            surfaceHigh = Color(0xFF242B4D),
            surfaceHighest = Color(0xFF2E3760),
            outlineVariant = Color(0xFF3E497A)
        ) else buildLightPresetScheme(
            primary = Color(0xFF008394),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFBDF5FF),
            onPrimaryContainer = Color(0xFF00272E),
            secondary = Color(0xFFC21878),
            secondaryContainer = Color(0xFFFFD8EC),
            onSecondaryContainer = Color(0xFF3E0023),
            tertiary = Color(0xFF5D46C9),
            tertiaryContainer = Color(0xFFE5DEFF),
            onTertiaryContainer = Color(0xFF1C0C5E),
            surface = Color(0xFFF2FAFC),
            surfaceLow = Color(0xFFE8F5F8),
            surfaceMed = Color(0xFFDFEFF4),
            surfaceHigh = Color(0xFFD5E9EF),
            surfaceHighest = Color(0xFFCAE2E9),
            outlineVariant = Color(0xFFB4D0DA)
        )

        AppThemePreset.SUNSET_EMBER -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFFF8A6B),
            onPrimary = Color(0xFF561303),
            primaryContainer = Color(0xFF7D240E),
            onPrimaryContainer = Color(0xFFFFDBD1),
            secondary = Color(0xFFFFBE5C),
            secondaryContainer = Color(0xFF613E00),
            onSecondaryContainer = Color(0xFFFFE4B8),
            tertiary = Color(0xFFF29CB8),
            tertiaryContainer = Color(0xFF5E2438),
            onTertiaryContainer = Color(0xFFFFD9E4),
            surface = Color(0xFF1B1210),
            surfaceLowest = Color(0xFF120B0A),
            surfaceLow = Color(0xFF241916),
            surfaceMed = Color(0xFF2D1F1C),
            surfaceHigh = Color(0xFF392824),
            surfaceHighest = Color(0xFF45322D),
            outlineVariant = Color(0xFF5E453E)
        ) else buildLightPresetScheme(
            primary = Color(0xFFC94124),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDAD0),
            onPrimaryContainer = Color(0xFF400B00),
            secondary = Color(0xFFC26E0A),
            secondaryContainer = Color(0xFFFFE5BD),
            onSecondaryContainer = Color(0xFF3B1F00),
            tertiary = Color(0xFFAD476C),
            tertiaryContainer = Color(0xFFFFD9E5),
            onTertiaryContainer = Color(0xFF3D0A1E),
            surface = Color(0xFFFFF6F3),
            surfaceLow = Color(0xFFFFEDE7),
            surfaceMed = Color(0xFFFCE5DD),
            surfaceHigh = Color(0xFFF7DCD3),
            surfaceHighest = Color(0xFFF1D2C7),
            outlineVariant = Color(0xFFE6C4B8)
        )
    }
}

@Composable
fun OpenFileTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    themePreset: AppThemePreset = AppThemePreset.CLASSIC_COBALT,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }

    val baseScheme = when {
        dynamicColor && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) -> {
            val context = LocalContext.current
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> colorSchemeForPreset(themePreset, useDark)
    }

    val targetScheme = if (themeMode == ThemeMode.AMOLED) {
        baseScheme.copy(
            background = SurfaceAmoled,
            surface = SurfaceAmoled,
            surfaceContainerLowest = SurfaceContainerLowestAmoled,
            surfaceContainerLow = SurfaceContainerLowAmoled,
            surfaceContainer = SurfaceContainerAmoled,
            surfaceContainerHigh = SurfaceContainerHighAmoled,
            surfaceContainerHighest = SurfaceContainerHighestAmoled,
            surfaceVariant = SurfaceVariantAmoled,
            outlineVariant = OutlineVariantAmoled
        )
    } else {
        baseScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !useDark
                insetsController.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    MaterialTheme(
        colorScheme = targetScheme,
        shapes = OpenFileShapes,
        typography = Typography,
        content = content
    )
}
