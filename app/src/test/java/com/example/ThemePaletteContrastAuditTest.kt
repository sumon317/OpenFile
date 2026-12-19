package com.example

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AppThemeCategory
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.OnSurfaceAmoled
import com.example.ui.theme.PlayerOnDarkPrimary
import com.example.ui.theme.SurfaceAmoled
import com.example.ui.theme.colorSchemeForPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ThemePaletteContrastAuditTest {

    private fun linearize(channel: Float): Double {
        val c = channel.toDouble()
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun relativeLuminance(color: Color): Double =
        0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)

    private fun contrastRatio(c1: Color, c2: Color): Double {
        val l1 = relativeLuminance(c1)
        val l2 = relativeLuminance(c2)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    @Test
    fun twilightSagePresetIsRegisteredInProfessionalCategory() {
        assertTrue(AppThemePreset.entries.size >= 13)
        assertTrue(AppThemePreset.entries.contains(AppThemePreset.TWILIGHT_SAGE))
        assertEquals("Twilight Sage", AppThemePreset.TWILIGHT_SAGE.label)
        assertEquals(AppThemeCategory.PROFESSIONAL, AppThemePreset.TWILIGHT_SAGE.category)
    }

    @Test
    fun allThemePresetsMeetWcagAaAndSoftContrastComfortBounds() {
        AppThemePreset.entries.forEach { preset ->
            listOf(false, true).forEach { useDark ->
                val mode = if (useDark) "Dark" else "Light"
                val scheme = colorSchemeForPreset(preset, useDark)

                val onSurfaceRatio = contrastRatio(scheme.onSurface, scheme.surface)
                assertTrue(
                    "${preset.name} ($mode) onSurface/surface=$onSurfaceRatio should be in 10.0..14.5",
                    onSurfaceRatio in 10.0..14.5
                )

                val onSurfaceVariantRatio = contrastRatio(scheme.onSurfaceVariant, scheme.surface)
                assertTrue(
                    "${preset.name} ($mode) onSurfaceVariant/surface=$onSurfaceVariantRatio should be >= 5.0",
                    onSurfaceVariantRatio >= 5.0
                )

                val primarySurfaceRatio = contrastRatio(scheme.primary, scheme.surface)
                assertTrue(
                    "${preset.name} ($mode) primary/surface=$primarySurfaceRatio should be in 4.5..11.0",
                    primarySurfaceRatio in 4.5..11.0
                )

                val onPrimaryRatio = contrastRatio(scheme.onPrimary, scheme.primary)
                assertTrue(
                    "${preset.name} ($mode) onPrimary/primary=$onPrimaryRatio should be >= 4.5",
                    onPrimaryRatio >= 4.5
                )

                val onPrimaryContainerRatio = contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer)
                assertTrue(
                    "${preset.name} ($mode) onPrimaryContainer/primaryContainer=$onPrimaryContainerRatio should be >= 4.5",
                    onPrimaryContainerRatio >= 4.5
                )

                val onSecondaryRatio = contrastRatio(scheme.onSecondary, scheme.secondary)
                assertTrue(
                    "${preset.name} ($mode) onSecondary/secondary=$onSecondaryRatio should be >= 4.5",
                    onSecondaryRatio >= 4.5
                )

                val onSecondaryContainerRatio = contrastRatio(scheme.onSecondaryContainer, scheme.secondaryContainer)
                assertTrue(
                    "${preset.name} ($mode) onSecondaryContainer/secondaryContainer=$onSecondaryContainerRatio should be >= 4.5",
                    onSecondaryContainerRatio >= 4.5
                )

                val onTertiaryRatio = contrastRatio(scheme.onTertiary, scheme.tertiary)
                assertTrue(
                    "${preset.name} ($mode) onTertiary/tertiary=$onTertiaryRatio should be >= 4.5",
                    onTertiaryRatio >= 4.5
                )

                val onTertiaryContainerRatio = contrastRatio(scheme.onTertiaryContainer, scheme.tertiaryContainer)
                assertTrue(
                    "${preset.name} ($mode) onTertiaryContainer/tertiaryContainer=$onTertiaryContainerRatio should be >= 4.5",
                    onTertiaryContainerRatio >= 4.5
                )
            }
        }
    }

    @Test
    fun amoledAndPlayerForegroundsAvoidPureWhiteGlare() {
        val amoledRatio = contrastRatio(OnSurfaceAmoled, SurfaceAmoled)
        assertTrue("AMOLED onSurface/surface=$amoledRatio should stay below harsh 16:1 glare", amoledRatio in 11.0..15.5)
        assertTrue("PlayerOnDarkPrimary should be softened below pure #FFFFFF", PlayerOnDarkPrimary != Color.White)
    }
}
