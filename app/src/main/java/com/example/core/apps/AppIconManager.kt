package com.example.core.apps

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.example.R

/**
 * Curated adaptive launcher icon styles for OpenFile.
 * Each option corresponds 1:1 with an `<activity-alias>` entry in `AndroidManifest.xml`.
 */
enum class AppIconOption(
    val label: String,
    val subtitle: String,
    val badge: String?,
    val aliasClassName: String,
    @param:DrawableRes val previewDrawableRes: Int,
    val accentHex: Long,
    val isDefaultManifestAlias: Boolean = false
) {
    COBALT_GLASS(
        label = "Royal Cobalt",
        subtitle = "Amber & frosted glass on cobalt",
        badge = "Default",
        aliasClassName = "com.example.LauncherCobalt",
        previewDrawableRes = R.drawable.app_icon_cobalt,
        accentHex = 0xFF3B82F6,
        isDefaultManifestAlias = true
    ),
    MIDNIGHT_AURORA(
        label = "Midnight Aurora",
        subtitle = "Emerald & indigo crystal glass",
        badge = "Glass",
        aliasClassName = "com.example.LauncherAurora",
        previewDrawableRes = R.drawable.app_icon_aurora,
        accentHex = 0xFF2DD4BF
    ),
    ORIGAMI_LIGHT(
        label = "Origami Light",
        subtitle = "Crisp cobalt & teal folded paper",
        badge = "Light",
        aliasClassName = "com.example.LauncherMinimal",
        previewDrawableRes = R.drawable.app_icon_minimal,
        accentHex = 0xFF1D4ED8
    ),
    OBSIDIAN_VAULT(
        label = "Obsidian Vault",
        subtitle = "Metallic blue-mint lock folder",
        badge = "AMOLED",
        aliasClassName = "com.example.LauncherObsidian",
        previewDrawableRes = R.drawable.app_icon_obsidian,
        accentHex = 0xFF14B8A6
    ),
    SUNSET_STUDIO(
        label = "Sunset Studio",
        subtitle = "Coral & golden amber glass",
        badge = "Warm",
        aliasClassName = "com.example.LauncherSunset",
        previewDrawableRes = R.drawable.app_icon_sunset,
        accentHex = 0xFFFF6B6B
    ),
    SAKURA_PASTEL(
        label = "Sakura Pastel",
        subtitle = "Soft rose-pink & lavender",
        badge = "Cozy",
        aliasClassName = "com.example.LauncherSakura",
        previewDrawableRes = R.drawable.app_icon_sakura,
        accentHex = 0xFFF472B6
    ),
    EMERALD_FOREST(
        label = "Emerald Forest",
        subtitle = "Jade glass & champagne gold",
        badge = "Pro",
        aliasClassName = "com.example.LauncherEmerald",
        previewDrawableRes = R.drawable.app_icon_emerald,
        accentHex = 0xFF10B981
    ),
    CYBER_NEON(
        label = "Cyber Neon",
        subtitle = "Electric cyan & magenta prism",
        badge = "Neon",
        aliasClassName = "com.example.LauncherCyber",
        previewDrawableRes = R.drawable.app_icon_cyber,
        accentHex = 0xFF00E5FF
    ),
    MONO_INK(
        label = "Mono Ink",
        subtitle = "Crisp white & brushed silver",
        badge = "Mono",
        aliasClassName = "com.example.LauncherMono",
        previewDrawableRes = R.drawable.app_icon_mono,
        accentHex = 0xFFCBD5E1
    ),
    CLASSIC_ORIGINAL(
        label = "Classic Folder",
        subtitle = "Original OpenFile vector icon",
        badge = "Classic",
        aliasClassName = "com.example.LauncherClassic",
        previewDrawableRes = R.drawable.app_icon_classic,
        accentHex = 0xFFF59E0B
    ),
    BORDERLESS_CUTOUT(
        label = "Borderless Cutout",
        subtitle = "Transparent backdrop (launcher mask limits apply)",
        badge = "Cutout",
        aliasClassName = "com.example.LauncherCutout",
        previewDrawableRes = R.drawable.app_icon_cutout,
        accentHex = 0xFFF59E0B
    );

    companion object {
        fun fromNameOrDefault(raw: String?): AppIconOption {
            if (raw.isNullOrBlank()) return COBALT_GLASS
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COBALT_GLASS
        }
    }
}

data class IconSwitchStep(
    val option: AppIconOption,
    val enable: Boolean
)

/**
 * Safely switches the Android launcher icon at runtime by toggling manifest `<activity-alias>`
 * components. Always enables the target alias BEFORE disabling the previously active alias so
 * the app never enters a zero-launcher state.
 */
object AppIconManager {

    /**
     * Pure deterministic planner used both at runtime and in unit tests.
     * Guarantees [target] is always enabled first, followed by disabling all other aliases.
     */
    fun planIconSwitch(target: AppIconOption): List<IconSwitchStep> {
        val steps = ArrayList<IconSwitchStep>(AppIconOption.entries.size)
        steps.add(IconSwitchStep(option = target, enable = true))
        for (option in AppIconOption.entries) {
            if (option != target) {
                steps.add(IconSwitchStep(option = option, enable = false))
            }
        }
        return steps
    }

    /**
     * Reads the currently active launcher icon directly from Android's [PackageManager].
     */
    fun getActiveIcon(context: Context): AppIconOption {
        val pm = context.packageManager
        val pkg = context.packageName
        for (option in AppIconOption.entries) {
            val state = runCatching {
                pm.getComponentEnabledSetting(ComponentName(pkg, option.aliasClassName))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return option
            }
        }
        // When all aliases remain in DEFAULT state, the manifest-enabled default is active
        return AppIconOption.entries.firstOrNull { it.isDefaultManifestAlias }
            ?: AppIconOption.COBALT_GLASS
    }

    /**
     * Applies [target] as the active Android launcher icon.
     */
    fun applyAppIcon(context: Context, target: AppIconOption): Result<AppIconOption> = runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        val plan = planIconSwitch(target)

        for (step in plan) {
            val component = ComponentName(pkg, step.option.aliasClassName)
            val desiredState = if (step.enable) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val currentState = pm.getComponentEnabledSetting(component)
            val alreadyInDesiredState = when {
                currentState == desiredState -> true
                !step.enable &&
                    !step.option.isDefaultManifestAlias &&
                    currentState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> true
                else -> false
            }
            if (!alreadyInDesiredState) {
                pm.setComponentEnabledSetting(
                    component,
                    desiredState,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
        target
    }
}
