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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
        tagline = "Balanced indigo & teal",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFF1F5BB0,
        previewSecondary = 0xFF1E6B6B,
        previewSurfaceLight = 0xFFF7F8FC,
        previewSurfaceDark = 0xFF14171D
    ),
    TWILIGHT_SAGE(
        label = "Twilight Sage",
        tagline = "Warm linen & muted dusk sage",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFF3A6B5C,
        previewSecondary = 0xFF6B6254,
        previewSurfaceLight = 0xFFF6F4EE,
        previewSurfaceDark = 0xFF171B1D
    ),
    OBSIDIAN_GOLD(
        label = "Obsidian Gold",
        tagline = "Executive slate & champagne",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFF8C6418,
        previewSecondary = 0xFF6B5D47,
        previewSurfaceLight = 0xFFF8F6F1,
        previewSurfaceDark = 0xFF15161A
    ),
    NORDIC_FROST(
        label = "Nordic Frost",
        tagline = "Scandinavian arctic blue",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFF2B679E,
        previewSecondary = 0xFF2B7576,
        previewSurfaceLight = 0xFFF3F7FA,
        previewSurfaceDark = 0xFF151B23
    ),
    EMERALD_EXECUTIVE(
        label = "Emerald Studio",
        tagline = "Refined forest & jade",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFF1B726A,
        previewSecondary = 0xFF327553,
        previewSurfaceLight = 0xFFF3F8F6,
        previewSurfaceDark = 0xFF131B19
    ),
    MONOCHROME_INK(
        label = "Swiss Ink",
        tagline = "Editorial minimalist",
        category = AppThemeCategory.PROFESSIONAL,
        previewPrimary = 0xFF3A3E47,
        previewSecondary = 0xFF5D626E,
        previewSurfaceLight = 0xFFF8F8F9,
        previewSurfaceDark = 0xFF151619
    ),
    SAKURA_BLOSSOM(
        label = "Sakura Blossom",
        tagline = "Soft dusty cherry petal",
        category = AppThemeCategory.CUTE,
        previewPrimary = 0xFFB43F6E,
        previewSecondary = 0xFF94526D,
        previewSurfaceLight = 0xFFFAF3F6,
        previewSurfaceDark = 0xFF1C1418
    ),
    MATCHA_LATTE(
        label = "Matcha Latte",
        tagline = "Creamy oat & matcha",
        category = AppThemeCategory.CUTE,
        previewPrimary = 0xFF477843,
        previewSecondary = 0xFF5D704D,
        previewSurfaceLight = 0xFFF5F8F0,
        previewSurfaceDark = 0xFF151B14
    ),
    LAVENDER_DREAM(
        label = "Lavender Dream",
        tagline = "Dreamy muted lilac",
        category = AppThemeCategory.CUTE,
        previewPrimary = 0xFF684CB8,
        previewSecondary = 0xFF6D5B8F,
        previewSurfaceLight = 0xFFF6F3FB,
        previewSurfaceDark = 0xFF171522
    ),
    PEACH_MILK(
        label = "Peach Milk",
        tagline = "Warm apricot & cream",
        category = AppThemeCategory.CUTE,
        previewPrimary = 0xFFB04B30,
        previewSecondary = 0xFF8E5845,
        previewSurfaceLight = 0xFFFAF4F0,
        previewSurfaceDark = 0xFF1D1613
    ),
    BERRY_MOCHI(
        label = "Berry Mochi",
        tagline = "Soft berry & seafoam",
        category = AppThemeCategory.CUTE,
        previewPrimary = 0xFFA93B78,
        previewSecondary = 0xFF287A76,
        previewSurfaceLight = 0xFFFAF3F7,
        previewSurfaceDark = 0xFF1C141A
    ),
    CYBER_SYNTH(
        label = "Cyber Synth",
        tagline = "Refined synth cyan & magenta",
        category = AppThemeCategory.EXPRESSIVE,
        previewPrimary = 0xFF0E7685,
        previewSecondary = 0xFFB02572,
        previewSurfaceLight = 0xFFF2F8FA,
        previewSurfaceDark = 0xFF121626
    ),
    SUNSET_EMBER(
        label = "Sunset Ember",
        tagline = "Terracotta & warm amber",
        category = AppThemeCategory.EXPRESSIVE,
        previewPrimary = 0xFFB54128,
        previewSecondary = 0xFF965A14,
        previewSurfaceLight = 0xFFFAF4F1,
        previewSurfaceDark = 0xFF1D1513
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
    onSurface: Color = Color(0xFF24262C),
    onSurfaceVariant: Color = Color(0xFF525560),
    outlineVariant: Color = Color(0xFFD6D3DC)
): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = Color(0xFFFDFDFF),
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = Color(0xFFFDFDFF),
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
    surfaceContainerLowest = Color(0xFFFCFCFE),
    surfaceContainerLow = surfaceLow,
    surfaceContainer = surfaceMed,
    surfaceContainerHigh = surfaceHigh,
    surfaceContainerHighest = surfaceHighest,
    surfaceVariant = surfaceHigh,
    onSurfaceVariant = onSurfaceVariant,
    outline = onSurfaceVariant.copy(alpha = 0.44f),
    outlineVariant = outlineVariant,
    inverseSurface = Color(0xFF2F3036),
    inverseOnSurface = Color(0xFFEFEEF3),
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
    onSurface: Color = Color(0xFFDADBE3),
    onSurfaceVariant: Color = Color(0xFFA7AAB6),
    outlineVariant: Color = Color(0xFF393B45)
): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = Color(0xFF17181E),
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = Color(0xFF17181E),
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
    outline = onSurfaceVariant.copy(alpha = 0.44f),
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

        AppThemePreset.TWILIGHT_SAGE -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFF8FB8A8),
            onPrimary = Color(0xFF113128),
            primaryContainer = Color(0xFF26493E),
            onPrimaryContainer = Color(0xFFD2EBE0),
            secondary = Color(0xFFB8B0A2),
            secondaryContainer = Color(0xFF3D3932),
            onSecondaryContainer = Color(0xFFE6E0D5),
            tertiary = Color(0xFF96B0C4),
            tertiaryContainer = Color(0xFF2A3E4E),
            onTertiaryContainer = Color(0xFFD5E6F3),
            surface = Color(0xFF171B1D),
            surfaceLowest = Color(0xFF111516),
            surfaceLow = Color(0xFF1E2326),
            surfaceMed = Color(0xFF242A2D),
            surfaceHigh = Color(0xFF2D3438),
            surfaceHighest = Color(0xFF373F44),
            onSurface = Color(0xFFD8DDD9),
            onSurfaceVariant = Color(0xFFA4ACA8),
            outlineVariant = Color(0xFF3A4246)
        ) else buildLightPresetScheme(
            primary = Color(0xFF3A6B5C),
            onPrimary = Color(0xFFF9FBF9),
            primaryContainer = Color(0xFFD5E9E0),
            onPrimaryContainer = Color(0xFF102E25),
            secondary = Color(0xFF665D50),
            secondaryContainer = Color(0xFFEAE3D8),
            onSecondaryContainer = Color(0xFF262119),
            tertiary = Color(0xFF476278),
            tertiaryContainer = Color(0xFFD9E6F2),
            onTertiaryContainer = Color(0xFF132737),
            surface = Color(0xFFF6F4EE),
            surfaceLow = Color(0xFFF0EDE5),
            surfaceMed = Color(0xFFEAE6DC),
            surfaceHigh = Color(0xFFE3DFD4),
            surfaceHighest = Color(0xFFDBD6C9),
            onSurface = Color(0xFF262927),
            onSurfaceVariant = Color(0xFF535955),
            outlineVariant = Color(0xFFD0CCC0)
        )

        AppThemePreset.OBSIDIAN_GOLD -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFD2B06A),
            onPrimary = Color(0xFF332404),
            primaryContainer = Color(0xFF4D3A10),
            onPrimaryContainer = Color(0xFFF5DFB0),
            secondary = Color(0xFFBFB4A0),
            secondaryContainer = Color(0xFF403A2F),
            onSecondaryContainer = Color(0xFFE5DAC6),
            tertiary = Color(0xFF8EB5B2),
            tertiaryContainer = Color(0xFF254240),
            onTertiaryContainer = Color(0xFFC8E5E3),
            surface = Color(0xFF15161A),
            surfaceLowest = Color(0xFF101114),
            surfaceLow = Color(0xFF1C1D22),
            surfaceMed = Color(0xFF22242A),
            surfaceHigh = Color(0xFF2C2E35),
            surfaceHighest = Color(0xFF363841),
            outlineVariant = Color(0xFF3F3E3A)
        ) else buildLightPresetScheme(
            primary = Color(0xFF845E14),
            onPrimary = Color(0xFFFFFDF9),
            primaryContainer = Color(0xFFF6E2B8),
            onPrimaryContainer = Color(0xFF2D1E02),
            secondary = Color(0xFF665945),
            secondaryContainer = Color(0xFFEDE1CF),
            onSecondaryContainer = Color(0xFF261D0E),
            tertiary = Color(0xFF2C6966),
            tertiaryContainer = Color(0xFFCBE8E6),
            onTertiaryContainer = Color(0xFF072524),
            surface = Color(0xFFF8F6F1),
            surfaceLow = Color(0xFFF2EFE8),
            surfaceMed = Color(0xFFECE8DF),
            surfaceHigh = Color(0xFFE5E0D5),
            surfaceHighest = Color(0xFFDED8CB),
            outlineVariant = Color(0xFFD4CEC0)
        )

        AppThemePreset.NORDIC_FROST -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFF86B4C4),
            onPrimary = Color(0xFF082A36),
            primaryContainer = Color(0xFF1F4554),
            onPrimaryContainer = Color(0xFFCDE9F2),
            secondary = Color(0xFF8AA4BE),
            secondaryContainer = Color(0xFF2A3B4C),
            onSecondaryContainer = Color(0xFFD2E1F0),
            tertiary = Color(0xFF8CB4B3),
            tertiaryContainer = Color(0xFF244343),
            onTertiaryContainer = Color(0xFFC8E6E5),
            surface = Color(0xFF151B23),
            surfaceLowest = Color(0xFF0F141A),
            surfaceLow = Color(0xFF1B232E),
            surfaceMed = Color(0xFF222B38),
            surfaceHigh = Color(0xFF2A3544),
            surfaceHighest = Color(0xFF344152),
            outlineVariant = Color(0xFF394759)
        ) else buildLightPresetScheme(
            primary = Color(0xFF2B679E),
            onPrimary = Color(0xFFFBFDFE),
            primaryContainer = Color(0xFFD4E6F7),
            onPrimaryContainer = Color(0xFF0A2642),
            secondary = Color(0xFF49647B),
            secondaryContainer = Color(0xFFDCE7F1),
            onSecondaryContainer = Color(0xFF132736),
            tertiary = Color(0xFF2B7374),
            tertiaryContainer = Color(0xFFC9ECEB),
            onTertiaryContainer = Color(0xFF072B2B),
            surface = Color(0xFFF3F7FA),
            surfaceLow = Color(0xFFECF2F7),
            surfaceMed = Color(0xFFE5EDF4),
            surfaceHigh = Color(0xFFDDE6EF),
            surfaceHighest = Color(0xFFD4DFE9),
            outlineVariant = Color(0xFFC3D1DE)
        )

        AppThemePreset.EMERALD_EXECUTIVE -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFF72BFA9),
            onPrimary = Color(0xFF063027),
            primaryContainer = Color(0xFF194B3F),
            onPrimaryContainer = Color(0xFFC2ECE0),
            secondary = Color(0xFF8DC49E),
            secondaryContainer = Color(0xFF234530),
            onSecondaryContainer = Color(0xFFCCEED6),
            tertiary = Color(0xFF9AB8D4),
            tertiaryContainer = Color(0xFF263F57),
            onTertiaryContainer = Color(0xFFD4E5F5),
            surface = Color(0xFF131B19),
            surfaceLowest = Color(0xFF0D1412),
            surfaceLow = Color(0xFF192421),
            surfaceMed = Color(0xFF202C29),
            surfaceHigh = Color(0xFF283733),
            surfaceHighest = Color(0xFF32433E),
            outlineVariant = Color(0xFF374A45)
        ) else buildLightPresetScheme(
            primary = Color(0xFF1B726A),
            onPrimary = Color(0xFFF9FDFC),
            primaryContainer = Color(0xFFC9ECE6),
            onPrimaryContainer = Color(0xFF042925),
            secondary = Color(0xFF327553),
            secondaryContainer = Color(0xFFD4EDE0),
            onSecondaryContainer = Color(0xFF0B2A1A),
            tertiary = Color(0xFF3A6488),
            tertiaryContainer = Color(0xFFD6E6F6),
            onTertiaryContainer = Color(0xFF0D2336),
            surface = Color(0xFFF3F8F6),
            surfaceLow = Color(0xFFECF4F1),
            surfaceMed = Color(0xFFE5EFEA),
            surfaceHigh = Color(0xFFDCE8E3),
            surfaceHighest = Color(0xFFD3E1DB),
            outlineVariant = Color(0xFFC1D3CC)
        )

        AppThemePreset.MONOCHROME_INK -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFC5C9D2),
            onPrimary = Color(0xFF181A1F),
            primaryContainer = Color(0xFF34373F),
            onPrimaryContainer = Color(0xFFE5E7EE),
            secondary = Color(0xFFAAB0BC),
            secondaryContainer = Color(0xFF2C2F36),
            onSecondaryContainer = Color(0xFFDADDE5),
            tertiary = Color(0xFF969CA8),
            tertiaryContainer = Color(0xFF292C33),
            onTertiaryContainer = Color(0xFFDCDFE6),
            surface = Color(0xFF151619),
            surfaceLowest = Color(0xFF0F1012),
            surfaceLow = Color(0xFF1B1D21),
            surfaceMed = Color(0xFF222429),
            surfaceHigh = Color(0xFF2B2E34),
            surfaceHighest = Color(0xFF353840),
            onSurface = Color(0xFFD8DBE2),
            outlineVariant = Color(0xFF3B3E47)
        ) else buildLightPresetScheme(
            primary = Color(0xFF3A3E47),
            onPrimary = Color(0xFFFAFAFC),
            primaryContainer = Color(0xFFE0E2E8),
            onPrimaryContainer = Color(0xFF1A1C21),
            secondary = Color(0xFF565B66),
            secondaryContainer = Color(0xFFE6E8EE),
            onSecondaryContainer = Color(0xFF21242A),
            tertiary = Color(0xFF636975),
            tertiaryContainer = Color(0xFFEAECF1),
            onTertiaryContainer = Color(0xFF22252B),
            surface = Color(0xFFF8F8F9),
            surfaceLow = Color(0xFFF1F2F5),
            surfaceMed = Color(0xFFEAECEF),
            surfaceHigh = Color(0xFFE2E5EA),
            surfaceHighest = Color(0xFFDBDDE4),
            onSurface = Color(0xFF26282E),
            outlineVariant = Color(0xFFCDD1D8)
        )

        AppThemePreset.SAKURA_BLOSSOM -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFDE9CB6),
            onPrimary = Color(0xFF421228),
            primaryContainer = Color(0xFF622641),
            onPrimaryContainer = Color(0xFFF8DAE6),
            secondary = Color(0xFFD5A9BA),
            secondaryContainer = Color(0xFF4F313E),
            onSecondaryContainer = Color(0xFFF3DCE5),
            tertiary = Color(0xFFDFB89A),
            tertiaryContainer = Color(0xFF533A26),
            onTertiaryContainer = Color(0xFFF6E0CE),
            surface = Color(0xFF1C1418),
            surfaceLowest = Color(0xFF150F12),
            surfaceLow = Color(0xFF241B20),
            surfaceMed = Color(0xFF2C2127),
            surfaceHigh = Color(0xFF362930),
            surfaceHighest = Color(0xFF41333B),
            outlineVariant = Color(0xFF4E3B45)
        ) else buildLightPresetScheme(
            primary = Color(0xFFB43F6E),
            onPrimary = Color(0xFFFFFBFD),
            primaryContainer = Color(0xFFF9DAE6),
            onPrimaryContainer = Color(0xFF3D0A20),
            secondary = Color(0xFF94526D),
            secondaryContainer = Color(0xFFF6E1EA),
            onSecondaryContainer = Color(0xFF381323),
            tertiary = Color(0xFF995336),
            tertiaryContainer = Color(0xFFF8E0D5),
            onTertiaryContainer = Color(0xFF361709),
            surface = Color(0xFFFAF3F6),
            surfaceLow = Color(0xFFF6EBF0),
            surfaceMed = Color(0xFFF1E3E9),
            surfaceHigh = Color(0xFFEBD9E1),
            surfaceHighest = Color(0xFFE4CFD9),
            onSurface = Color(0xFF301F26),
            onSurfaceVariant = Color(0xFF634855),
            outlineVariant = Color(0xFFDFC4D0)
        )

        AppThemePreset.MATCHA_LATTE -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFF9BC291),
            onPrimary = Color(0xFF163512),
            primaryContainer = Color(0xFF2D4F27),
            onPrimaryContainer = Color(0xFFD4ECD0),
            secondary = Color(0xFFB5C3A6),
            secondaryContainer = Color(0xFF3C4733),
            onSecondaryContainer = Color(0xFFDFEBD3),
            tertiary = Color(0xFFD3BA94),
            tertiaryContainer = Color(0xFF4E4027),
            onTertiaryContainer = Color(0xFFF3E2C6),
            surface = Color(0xFF151B14),
            surfaceLowest = Color(0xFF0F140E),
            surfaceLow = Color(0xFF1C231B),
            surfaceMed = Color(0xFF232B21),
            surfaceHigh = Color(0xFF2C362A),
            surfaceHighest = Color(0xFF364134),
            outlineVariant = Color(0xFF414F3E)
        ) else buildLightPresetScheme(
            primary = Color(0xFF477843),
            onPrimary = Color(0xFFFAFDF9),
            primaryContainer = Color(0xFFD4ECD0),
            onPrimaryContainer = Color(0xFF0D290B),
            secondary = Color(0xFF5D704D),
            secondaryContainer = Color(0xFFE0ECD5),
            onSecondaryContainer = Color(0xFF1D2A13),
            tertiary = Color(0xFF856436),
            tertiaryContainer = Color(0xFFF2E3CA),
            onTertiaryContainer = Color(0xFF2D1E07),
            surface = Color(0xFFF5F8F0),
            surfaceLow = Color(0xFFEEF3E7),
            surfaceMed = Color(0xFFE7EDDE),
            surfaceHigh = Color(0xFFDFE6D5),
            surfaceHighest = Color(0xFFD6DFCB),
            onSurface = Color(0xFF242B21),
            onSurfaceVariant = Color(0xFF4F5A4A),
            outlineVariant = Color(0xFFC8D3BE)
        )

        AppThemePreset.LAVENDER_DREAM -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFB3A2E3),
            onPrimary = Color(0xFF29165C),
            primaryContainer = Color(0xFF442F7C),
            onPrimaryContainer = Color(0xFFE4DCFA),
            secondary = Color(0xFFBFB2D9),
            secondaryContainer = Color(0xFF413757),
            onSecondaryContainer = Color(0xFFE7DFFA),
            tertiary = Color(0xFFD9A4C2),
            tertiaryContainer = Color(0xFF563047),
            onTertiaryContainer = Color(0xFFF7DBE9),
            surface = Color(0xFF171522),
            surfaceLowest = Color(0xFF110F19),
            surfaceLow = Color(0xFF1F1C2C),
            surfaceMed = Color(0xFF262236),
            surfaceHigh = Color(0xFF302B43),
            surfaceHighest = Color(0xFF3B3550),
            outlineVariant = Color(0xFF47415E)
        ) else buildLightPresetScheme(
            primary = Color(0xFF684CB8),
            onPrimary = Color(0xFFFCFBFD),
            primaryContainer = Color(0xFFE6DDFB),
            onPrimaryContainer = Color(0xFF220B57),
            secondary = Color(0xFF6D5B8F),
            secondaryContainer = Color(0xFFECE4FA),
            onSecondaryContainer = Color(0xFF261A3D),
            tertiary = Color(0xFF9C4A79),
            tertiaryContainer = Color(0xFFF8DCEB),
            onTertiaryContainer = Color(0xFF3A0F28),
            surface = Color(0xFFF6F3FB),
            surfaceLow = Color(0xFFF0EBF8),
            surfaceMed = Color(0xFFE8E2F3),
            surfaceHigh = Color(0xFFE0D9EE),
            surfaceHighest = Color(0xFFD7CFE8),
            onSurface = Color(0xFF252032),
            onSurfaceVariant = Color(0xFF544C69),
            outlineVariant = Color(0xFFCEC5E0)
        )

        AppThemePreset.PEACH_MILK -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFDF9F88),
            onPrimary = Color(0xFF451B0D),
            primaryContainer = Color(0xFF682F1D),
            onPrimaryContainer = Color(0xFFF9DDD3),
            secondary = Color(0xFFD5AEA0),
            secondaryContainer = Color(0xFF51372D),
            onSecondaryContainer = Color(0xFFF5DFD6),
            tertiary = Color(0xFFD5B683),
            tertiaryContainer = Color(0xFF4F3E1E),
            onTertiaryContainer = Color(0xFFF6E3BF),
            surface = Color(0xFF1D1613),
            surfaceLowest = Color(0xFF15100D),
            surfaceLow = Color(0xFF261D19),
            surfaceMed = Color(0xFF2E231F),
            surfaceHigh = Color(0xFF392C27),
            surfaceHighest = Color(0xFF443630),
            outlineVariant = Color(0xFF514039)
        ) else buildLightPresetScheme(
            primary = Color(0xFFB04B30),
            onPrimary = Color(0xFFFFFCFB),
            primaryContainer = Color(0xFFF9DDD3),
            onPrimaryContainer = Color(0xFF3D1306),
            secondary = Color(0xFF8E5845),
            secondaryContainer = Color(0xFFF7E2DA),
            onSecondaryContainer = Color(0xFF361B11),
            tertiary = Color(0xFF8F6022),
            tertiaryContainer = Color(0xFFF7E4C6),
            onTertiaryContainer = Color(0xFF342006),
            surface = Color(0xFFFAF4F0),
            surfaceLow = Color(0xFFF6ECE6),
            surfaceMed = Color(0xFFF1E4DC),
            surfaceHigh = Color(0xFFEBDAD1),
            surfaceHighest = Color(0xFFE4D0C5),
            onSurface = Color(0xFF2E201B),
            onSurfaceVariant = Color(0xFF624A42),
            outlineVariant = Color(0xFFDEC4B9)
        )

        AppThemePreset.BERRY_MOCHI -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFDB95BA),
            onPrimary = Color(0xFF440F2D),
            primaryContainer = Color(0xFF642348),
            onPrimaryContainer = Color(0xFFF8D8E9),
            secondary = Color(0xFF84BFBC),
            secondaryContainer = Color(0xFF1F4745),
            onSecondaryContainer = Color(0xFFC8ECEA),
            tertiary = Color(0xFFB7A6DF),
            tertiaryContainer = Color(0xFF42326B),
            onTertiaryContainer = Color(0xFFE5DCF8),
            surface = Color(0xFF1C141A),
            surfaceLowest = Color(0xFF140E13),
            surfaceLow = Color(0xFF241B22),
            surfaceMed = Color(0xFF2D222B),
            surfaceHigh = Color(0xFF372A35),
            surfaceHighest = Color(0xFF423340),
            outlineVariant = Color(0xFF4F3E4C)
        ) else buildLightPresetScheme(
            primary = Color(0xFFA93B78),
            onPrimary = Color(0xFFFFFBFD),
            primaryContainer = Color(0xFFF9D8EA),
            onPrimaryContainer = Color(0xFF3B0624),
            secondary = Color(0xFF287A76),
            secondaryContainer = Color(0xFFCCEEEC),
            onSecondaryContainer = Color(0xFF082B29),
            tertiary = Color(0xFF6D50B3),
            tertiaryContainer = Color(0xFFE8DFFA),
            onTertiaryContainer = Color(0xFF24114E),
            surface = Color(0xFFFAF3F7),
            surfaceLow = Color(0xFFF5EBF1),
            surfaceMed = Color(0xFFF0E2EB),
            surfaceHigh = Color(0xFFEAD9E4),
            surfaceHighest = Color(0xFFE3CEDC),
            onSurface = Color(0xFF2E1E29),
            onSurfaceVariant = Color(0xFF604658),
            outlineVariant = Color(0xFFDEC2D4)
        )

        AppThemePreset.CYBER_SYNTH -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFF67C5D4),
            onPrimary = Color(0xFF042D35),
            primaryContainer = Color(0xFF124752),
            onPrimaryContainer = Color(0xFFC0EEF5),
            secondary = Color(0xFFD97EB4),
            secondaryContainer = Color(0xFF5A2144),
            onSecondaryContainer = Color(0xFFF7D6EA),
            tertiary = Color(0xFFA194E0),
            tertiaryContainer = Color(0xFF362C6B),
            onTertiaryContainer = Color(0xFFE1DCFA),
            surface = Color(0xFF121626),
            surfaceLowest = Color(0xFF0C0F1B),
            surfaceLow = Color(0xFF191E33),
            surfaceMed = Color(0xFF20263F),
            surfaceHigh = Color(0xFF29304E),
            surfaceHighest = Color(0xFF333B5E),
            outlineVariant = Color(0xFF3E4870)
        ) else buildLightPresetScheme(
            primary = Color(0xFF0E7685),
            onPrimary = Color(0xFFF9FEFF),
            primaryContainer = Color(0xFFC5EFF5),
            onPrimaryContainer = Color(0xFF02282E),
            secondary = Color(0xFFB02572),
            secondaryContainer = Color(0xFFF9D8EA),
            onSecondaryContainer = Color(0xFF3B0523),
            tertiary = Color(0xFF5844BA),
            tertiaryContainer = Color(0xFFE4DFFA),
            onTertiaryContainer = Color(0xFF1C0E59),
            surface = Color(0xFFF2F8FA),
            surfaceLow = Color(0xFFEAF3F6),
            surfaceMed = Color(0xFFE2EDF1),
            surfaceHigh = Color(0xFFD9E6EC),
            surfaceHighest = Color(0xFFCFDFE6),
            outlineVariant = Color(0xFFB9D0D9)
        )

        AppThemePreset.SUNSET_EMBER -> if (useDark) buildDarkPresetScheme(
            primary = Color(0xFFDF8E74),
            onPrimary = Color(0xFF471507),
            primaryContainer = Color(0xFF6B2814),
            onPrimaryContainer = Color(0xFFF9DBD2),
            secondary = Color(0xFFD8AF6C),
            secondaryContainer = Color(0xFF543C10),
            onSecondaryContainer = Color(0xFFF7E2BD),
            tertiary = Color(0xFFD696AB),
            tertiaryContainer = Color(0xFF542737),
            onTertiaryContainer = Color(0xFFF6D8E2),
            surface = Color(0xFF1D1513),
            surfaceLowest = Color(0xFF150F0D),
            surfaceLow = Color(0xFF261C19),
            surfaceMed = Color(0xFF2E221F),
            surfaceHigh = Color(0xFF392B27),
            surfaceHighest = Color(0xFF453530),
            outlineVariant = Color(0xFF53403A)
        ) else buildLightPresetScheme(
            primary = Color(0xFFB54128),
            onPrimary = Color(0xFFFFFCFB),
            primaryContainer = Color(0xFFF9DBD3),
            onPrimaryContainer = Color(0xFF3E0E03),
            secondary = Color(0xFF965A14),
            secondaryContainer = Color(0xFFF8E3C2),
            onSecondaryContainer = Color(0xFF382003),
            tertiary = Color(0xFF9E4263),
            tertiaryContainer = Color(0xFFF8D8E3),
            onTertiaryContainer = Color(0xFF3B0C1E),
            surface = Color(0xFFFAF4F1),
            surfaceLow = Color(0xFFF5ECE7),
            surfaceMed = Color(0xFFF0E4DD),
            surfaceHigh = Color(0xFFEADAD2),
            surfaceHighest = Color(0xFFE3D0C6),
            outlineVariant = Color(0xFFDFC4B9)
        )
    }
}

private fun ColorScheme.withDarkroomSurfaces(): ColorScheme = copy(
    background = Color(0xFF0B0C10),
    onBackground = Color(0xFFF0F2F7),
    surface = Color(0xFF13151C),
    onSurface = Color(0xFFE6E9F0),
    surfaceContainerLowest = Color(0xFF0B0C10),
    surfaceContainerLow = Color(0xFF101218),
    surfaceContainer = Color(0xFF151820),
    surfaceContainerHigh = Color(0xFF1C202B),
    surfaceContainerHighest = Color(0xFF252A38),
    surfaceVariant = Color(0xFF1F232D),
    onSurfaceVariant = Color(0xFFB0B7C6),
    outline = Color(0xFF4A5164),
    outlineVariant = Color(0xFF2E3342)
)

private val LocalDarkroomColorScheme = staticCompositionLocalOf<ColorScheme> {
    DarkColorScheme.withDarkroomSurfaces()
}

/**
 * When false (e.g., user enabled "Follow Global Theme in Media Players" for Audio/Video),
 * [OpenFileDarkroomTheme] becomes a transparent pass-through so all nested player sheets,
 * dialogs, and menus follow the app's global theme instead of forcing darkroom colors (#36).
 */
val LocalForceDarkroomTheme = staticCompositionLocalOf { true }

@Composable
fun ForceSheetLightStatusBarIcons(
    isDarkSheet: Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
    isDarkScrim: Boolean = isDarkSheet
) {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view, isDarkSheet, isDarkScrim) {
        val dialogWindow = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        val controller = dialogWindow?.let { WindowCompat.getInsetsController(it, view) }
        val prevStatus = controller?.isAppearanceLightStatusBars
        val prevNav = controller?.isAppearanceLightNavigationBars
        if (controller != null) {
            controller.isAppearanceLightStatusBars = !isDarkScrim
            controller.isAppearanceLightNavigationBars = !isDarkSheet
        }
        onDispose {
            if (controller != null) {
                if (prevStatus != null) controller.isAppearanceLightStatusBars = prevStatus
                if (prevNav != null) controller.isAppearanceLightNavigationBars = prevNav
            }
        }
    }
}

@Composable
fun OpenFileDarkroomTheme(
    forceSystemBarsDark: Boolean = true,
    content: @Composable () -> Unit
) {
    if (!LocalForceDarkroomTheme.current) {
        content()
        return
    }
    val darkroomScheme = LocalDarkroomColorScheme.current
    val view = LocalView.current
    if (forceSystemBarsDark && !view.isInEditMode) {
        DisposableEffect(view) {
            val window = (view.context as? Activity)?.window
            val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
            val previousLightStatusBars = insetsController?.isAppearanceLightStatusBars
            val previousLightNavBars = insetsController?.isAppearanceLightNavigationBars
            if (insetsController != null) {
                insetsController.isAppearanceLightStatusBars = false
                insetsController.isAppearanceLightNavigationBars = false
            }
            onDispose {
                if (insetsController != null) {
                    if (previousLightStatusBars != null) {
                        insetsController.isAppearanceLightStatusBars = previousLightStatusBars
                    }
                    if (previousLightNavBars != null) {
                        insetsController.isAppearanceLightNavigationBars = previousLightNavBars
                    }
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = darkroomScheme,
        shapes = OpenFileShapes,
        typography = Typography,
        content = content
    )
}

@Composable
fun OpenFileTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    themePreset: AppThemePreset = AppThemePreset.CLASSIC_COBALT,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }

    val darkBaseScheme = when {
        dynamicColor && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) -> dynamicDarkColorScheme(context)
        else -> colorSchemeForPreset(themePreset, useDark = true)
    }

    val baseScheme = when {
        useDark -> darkBaseScheme
        dynamicColor && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) -> dynamicLightColorScheme(context)
        else -> colorSchemeForPreset(themePreset, useDark = false)
    }

    val darkroomScheme = darkBaseScheme.withDarkroomSurfaces()

    val targetScheme = if (themeMode == ThemeMode.AMOLED) {
        baseScheme.copy(
            background = SurfaceAmoled,
            onBackground = OnSurfaceAmoled,
            surface = SurfaceAmoled,
            onSurface = OnSurfaceAmoled,
            surfaceContainerLowest = SurfaceContainerLowestAmoled,
            surfaceContainerLow = SurfaceContainerLowAmoled,
            surfaceContainer = SurfaceContainerAmoled,
            surfaceContainerHigh = SurfaceContainerHighAmoled,
            surfaceContainerHighest = SurfaceContainerHighestAmoled,
            surfaceVariant = SurfaceVariantAmoled,
            onSurfaceVariant = OnSurfaceVariantAmoled,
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

    CompositionLocalProvider(LocalDarkroomColorScheme provides darkroomScheme) {
        MaterialTheme(
            colorScheme = targetScheme,
            shapes = OpenFileShapes,
            typography = Typography,
            content = content
        )
    }
}
