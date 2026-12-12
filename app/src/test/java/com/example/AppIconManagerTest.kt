package com.example

import com.example.core.apps.AppIconManager
import com.example.core.apps.AppIconOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconManagerTest {

    @Test
    fun allAppIconOptions_haveUniqueAliasesAndExactlyOneDefault() {
        val options = AppIconOption.entries
        assertEquals(10, options.size)

        val uniqueAliases = options.map { it.aliasClassName }.toSet()
        assertEquals("Every AppIconOption must map to a unique manifest activity-alias", options.size, uniqueAliases.size)

        val uniqueLabels = options.map { it.label }.toSet()
        assertEquals("Every AppIconOption must have a unique user-facing label", options.size, uniqueLabels.size)

        val defaults = options.filter { it.isDefaultManifestAlias }
        assertEquals("Exactly one icon alias must be enabled by default in AndroidManifest", 1, defaults.size)
        assertEquals(AppIconOption.COBALT_GLASS, defaults.first())
    }

    @Test
    fun planIconSwitch_alwaysEnablesTargetFirstBeforeDisablingOthers() {
        for (target in AppIconOption.entries) {
            val plan = AppIconManager.planIconSwitch(target)
            assertEquals(AppIconOption.entries.size, plan.size)

            // First step MUST enable the target so the launcher never sees zero enabled aliases
            assertEquals(target, plan.first().option)
            assertTrue("First step must enable target alias", plan.first().enable)

            // Every remaining step MUST disable a distinct non-target alias
            val disabledSteps = plan.drop(1)
            assertTrue(disabledSteps.all { !it.enable })
            assertTrue(disabledSteps.none { it.option == target })
            assertEquals(
                AppIconOption.entries.size,
                plan.map { it.option }.toSet().size
            )
        }
    }

    @Test
    fun fromNameOrDefault_parsesCaseInsensitivelyAndFallsBackSafely() {
        assertEquals(AppIconOption.MIDNIGHT_AURORA, AppIconOption.fromNameOrDefault("MIDNIGHT_AURORA"))
        assertEquals(AppIconOption.SAKURA_PASTEL, AppIconOption.fromNameOrDefault("sakura_pastel"))
        assertEquals(AppIconOption.EMERALD_FOREST, AppIconOption.fromNameOrDefault("emerald_forest"))
        assertEquals(AppIconOption.CYBER_NEON, AppIconOption.fromNameOrDefault("CYBER_NEON"))
        assertEquals(AppIconOption.MONO_INK, AppIconOption.fromNameOrDefault("mono_ink"))
        assertEquals(AppIconOption.COBALT_GLASS, AppIconOption.fromNameOrDefault(null))
        assertEquals(AppIconOption.COBALT_GLASS, AppIconOption.fromNameOrDefault(""))
        assertEquals(AppIconOption.COBALT_GLASS, AppIconOption.fromNameOrDefault("NON_EXISTENT_ICON"))
        assertFalse(AppIconOption.CLASSIC_ORIGINAL.isDefaultManifestAlias)
    }
}
