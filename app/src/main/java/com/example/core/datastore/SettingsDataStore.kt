package com.example.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.apps.AppIconOption
import com.example.core.model.SortField
import com.example.core.model.SortOrder
import com.example.core.model.ViewMode
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt
import kotlin.math.abs

private val Context.openFileDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "openfile_settings"
)

enum class StartupLocationMode(val label: String, val description: String) {
    HOME(
        label = "Home Page",
        description = "Always start on Home with categories and storage overview"
    ),
    LAST_OPENED_FOLDER(
        label = "Last Opened Folder",
        description = "Resume directly in the last folder you were browsing"
    ),
    CUSTOM_FOLDER(
        label = "Custom Folder",
        description = "Always open a fixed starting folder path"
    )
}

/**
 * Pure resolver for Issue #19:
 * Resolves the target startup folder path and safely falls back to null (Home Page)
 * when the configured folder no longer exists, is unmounted, or lacks read permission.
 */
object StartupLocationResolver {
    fun resolveStartupDirectory(
        mode: StartupLocationMode,
        lastOpenedPath: String,
        customPath: String,
        isReadableDir: (String) -> Boolean
    ): String? {
        val candidate = when (mode) {
            StartupLocationMode.HOME -> return null
            StartupLocationMode.LAST_OPENED_FOLDER -> lastOpenedPath.trim()
            StartupLocationMode.CUSTOM_FOLDER -> customPath.trim()
        }
        if (candidate.isEmpty()) return null
        return candidate.takeIf { isReadableDir(it) }
    }
}

data class AppSettingsState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appThemePreset: AppThemePreset = AppThemePreset.CLASSIC_COBALT,
    val appIcon: AppIconOption = AppIconOption.COBALT_GLASS,
    val useDynamicColor: Boolean = false,
    val defaultViewMode: ViewMode = ViewMode.LIST,
    val gridCellSizeDp: Float = GridDisplayTuning.DEFAULT_CELL_SIZE_DP,
    val preserveThumbnailsInSelection: Boolean = false,
    val showThumbnails: Boolean = true,
    val showHiddenFiles: Boolean = false,
    val autoClearCacheOnExit: Boolean = true,
    val showFileExtensions: Boolean = true,
    val confirmBeforeDelete: Boolean = true,
    val moveToTrashByDefault: Boolean = true,
    val verifyChecksumAfterTransfer: Boolean = false,
    val defaultSortField: SortField = SortField.NAME,
    val defaultSortOrder: SortOrder = SortOrder.ASCENDING,
    val largeFileThresholdMb: Int = 25,
    // FTP Server Preferences
    val ftpPort: Int = 2121,
    val ftpPassivePortStart: Int = 50000,
    val ftpPassivePortEnd: Int = 50050,
    val ftpUsername: String = "openfile",
    val ftpSecretAlias: String = "",
    val ftpAnonymousAllowed: Boolean = false,
    val ftpAllowWrite: Boolean = true,
    val ftpUseExplicitTls: Boolean = false,
    val ftpIdleTimeoutMinutes: Int = 15,
    val ftpRootPath: String = "",
    val autoCheckUpdates: Boolean = true,
    val fileOpenAction: FileOpenAction = FileOpenAction.BUILT_IN_FIRST,
    val startupLocationMode: StartupLocationMode = StartupLocationMode.HOME,
    val lastOpenedFolderPath: String = "",
    val customStartupFolderPath: String = "",
    val categoryFolderViewMode: CategoryFolderViewMode = CategoryFolderViewMode.ALL_FILES,
    val pdfPageWiseZoom: Boolean = true,
    val richVideoCards: Boolean = true,
    val audioResumeEnabled: Boolean = true,
    val biometricUnlockEnabled: Boolean = false,
    val gesturesEnabled: Boolean = true,
    val pullToRefreshEnabled: Boolean = true,
    val imageSwipeDownAction: ImageSwipeDownAction = ImageSwipeDownAction.DISMISS,
    val imageBarSwipeUpAction: ImageBarSwipeUpAction = ImageBarSwipeUpAction.MORE,
    val selectionBarSwipeUpAction: SelectionBarSwipeUpAction = SelectionBarSwipeUpAction.PROPERTIES,
    val lastAudioExportDir: String = "",
    val lastApkBackupDir: String = "",
    val folderCollagePreviews: Boolean = true,
    val folderCollageStyle: FolderCollageStyle = FolderCollageStyle.POLAROID_FOLDER,
    val folderCustomizations: Map<String, FolderCustomization> = emptyMap(),
    val animatedVideoThumbnails: Boolean = false,
    val translucentQueueSheets: Boolean = true,
    val followGlobalThemeInPlayers: Boolean = false,
    val playerSheetTransparency: Float = 0.22f,
    val animationSpeed: Float = 1.0f,
    val keepSystemStatusBarUntouched: Boolean = true,
    val pdfThumbnailsEnabled: Boolean = true,
    val autoEnableEmbeddedSubtitles: Boolean = true,
    val persistSubtitleState: Boolean = true,
    val lastSubtitleEnabled: Boolean? = null,
    val preferredSubtitleLanguage: String = "",
    val homeCategoryOrder: List<String> = emptyList(),
    val hiddenHomeCategories: Set<String> = emptySet(),
    val musicPlayerSettings: MusicPlayerCustomSettings = MusicPlayerCustomSettings()
)

/**
 * Shared clamping & responsive column-floor math for pinch-to-zoom grid sizing (#34).
 */
object GridDisplayTuning {
    const val DEFAULT_CELL_SIZE_DP: Float = 140f
    const val MIN_CELL_SIZE_DP: Float = 88f
    const val MAX_CELL_SIZE_DP: Float = 260f

    fun clampCellSize(value: Float): Float =
        if (value.isNaN() || value.isInfinite()) DEFAULT_CELL_SIZE_DP
        else value.coerceIn(MIN_CELL_SIZE_DP, MAX_CELL_SIZE_DP)

    /**
     * Prevents pinch-zooming from collapsing narrow phone screens down to 1 column
     * while preserving free 88..260dp scaling on tablets and landscape screens.
     */
    fun effectiveMinCellSizeDp(savedDp: Float, availableWidthDp: Int): Float {
        val clamped = clampCellSize(savedDp)
        if (availableWidthDp <= 0) return clamped
        // 12dp horizontal padding on each side + 10dp spacing between two columns.
        val twoColumnMax = ((availableWidthDp - 34) / 2f).coerceIn(MIN_CELL_SIZE_DP, MAX_CELL_SIZE_DP)
        return clamped.coerceAtMost(twoColumnMax)
    }

    fun isDefault(value: Float): Boolean =
        abs(clampCellSize(value) - DEFAULT_CELL_SIZE_DP) < 0.5f
}


/**
 * Shared math and human-readable labels for player sheet/menu transparency
 * and configurable UI animation speed across Settings, Mini Player, and Full Players.
 */
/**
 * Visual style for folder collage previews in Grid / Boxed mode (Issue #11).
 */
enum class FolderCollageStyle(val label: String, val subtitle: String) {
    POLAROID_FOLDER(
        "Scrapbook Folder",
        "Classic folder silhouette with tilted white-bordered photo prints on the front"
    ),
    GRID(
        "Clean Grid",
        "Edge-to-edge 2x2 tile collage inside the card"
    ),
    PEEKING_FOLDER(
        "Peeking Pocket",
        "Fanned photos peeking out from inside the folder sleeve"
    )
}

/**
 * Per-folder visual customization persisted in DataStore.
 * - colorHex: ARGB Long (e.g., 0xFFB85A17) overriding the default folder amber tint
 * - iconKey: Symbolic icon identifier (e.g., "star", "heart", "music", "camera", etc.)
 * - customPhotoPaths: Up to 4 user-selected image/video paths or content URIs pinned on the folder cover
 */
data class FolderCustomization(
    val colorHex: Long? = null,
    val iconKey: String? = null,
    val customPhotoPaths: List<String> = emptyList()
) {
    val isCustomized: Boolean
        get() = colorHex != null || !iconKey.isNullOrBlank() || customPhotoPaths.isNotEmpty()
}

object FolderCustomizationCodec {
    fun normalizeKey(folderPath: String): String =
        folderPath.trim().trimEnd('/').ifEmpty { "/" }

    fun encode(map: Map<String, FolderCustomization>): String {
        val root = org.json.JSONObject()
        for ((rawKey, value) in map) {
            if (!value.isCustomized) continue
            val key = normalizeKey(rawKey)
            val obj = org.json.JSONObject()
            if (value.colorHex != null) obj.put("c", value.colorHex)
            if (!value.iconKey.isNullOrBlank()) obj.put("i", value.iconKey)
            if (value.customPhotoPaths.isNotEmpty()) {
                val arr = org.json.JSONArray()
                value.customPhotoPaths.take(4).forEach { arr.put(it) }
                obj.put("p", arr)
            }
            root.put(key, obj)
        }
        return root.toString()
    }

    fun decode(raw: String?): Map<String, FolderCustomization> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = org.json.JSONObject(raw)
            val out = LinkedHashMap<String, FolderCustomization>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val colorHex = if (obj.has("c") && !obj.isNull("c")) obj.optLong("c") else null
                val iconKey = obj.optString("i", "").takeIf { it.isNotBlank() }
                val photos = mutableListOf<String>()
                val arr = obj.optJSONArray("p")
                if (arr != null) {
                    for (idx in 0 until arr.length()) {
                        val p = arr.optString(idx, "").trim()
                        if (p.isNotEmpty() && photos.size < 4) photos.add(p)
                    }
                }
                val item = FolderCustomization(
                    colorHex = colorHex,
                    iconKey = iconKey,
                    customPhotoPaths = photos
                )
                if (item.isCustomized) {
                    out[normalizeKey(key)] = item
                }
            }
            out
        }.getOrDefault(emptyMap())
    }
}

object PlayerUiTuning {
    const val MIN_TRANSPARENCY: Float = 0.0f
    const val MAX_TRANSPARENCY: Float = 0.85f
    const val DEFAULT_TRANSPARENCY: Float = 0.22f

    const val MIN_ANIMATION_SPEED: Float = 0.0f
    const val MAX_ANIMATION_SPEED: Float = 2.0f
    const val DEFAULT_ANIMATION_SPEED: Float = 1.0f

    fun clampTransparency(value: Float): Float =
        if (value.isNaN()) DEFAULT_TRANSPARENCY else value.coerceIn(MIN_TRANSPARENCY, MAX_TRANSPARENCY)

    fun effectiveTransparency(enabled: Boolean, transparency: Float): Float =
        if (!enabled) 0.0f else clampTransparency(transparency)

    fun surfaceAlpha(enabled: Boolean, transparency: Float): Float =
        (1.0f - effectiveTransparency(enabled, transparency)).coerceIn(0.15f, 1.0f)

    fun scrimAlpha(enabled: Boolean, transparency: Float): Float {
        val t = effectiveTransparency(enabled, transparency)
        return (0.65f - (t * 0.44f)).coerceIn(0.24f, 0.65f)
    }

    fun transparencyPercent(enabled: Boolean, transparency: Float): Int =
        (effectiveTransparency(enabled, transparency) * 100f).roundToInt().coerceIn(0, 85)

    fun transparencyLabel(enabled: Boolean, transparency: Float): String {
        val t = effectiveTransparency(enabled, transparency)
        val pct = transparencyPercent(enabled, transparency)
        return when {
            !enabled || t < 0.03f -> "Solid (0%)"
            t < 0.28f -> "Subtle ($pct%)"
            t < 0.56f -> "Frosted ($pct%)"
            else -> "Glass ($pct%)"
        }
    }

    fun nextTransparencyPreset(enabled: Boolean, transparency: Float): Float {
        val current = effectiveTransparency(enabled, transparency)
        return when {
            current < 0.10f -> 0.22f
            current < 0.35f -> 0.45f
            current < 0.60f -> 0.70f
            else -> 0.0f
        }
    }

    fun clampAnimationSpeed(speed: Float): Float =
        if (speed.isNaN()) DEFAULT_ANIMATION_SPEED else speed.coerceIn(MIN_ANIMATION_SPEED, MAX_ANIMATION_SPEED)

    fun scaledDurationMs(baseMs: Int, speed: Float): Int {
        if (baseMs <= 0) return 0
        val clamped = clampAnimationSpeed(speed)
        if (clamped <= 0.05f) return 0
        return (baseMs / clamped).roundToInt().coerceIn(16, 1_500)
    }

    fun animationSpeedLabel(speed: Float): String {
        val s = clampAnimationSpeed(speed)
        return when {
            s <= 0.05f -> "Instant (Off)"
            s < 0.80f -> "Smooth (${"%.1f".format(s)}x)"
            s < 1.20f -> "Normal (1.0x)"
            s < 1.70f -> "Fast (${"%.1f".format(s)}x)"
            else -> "Snappy (${"%.1f".format(s)}x)"
        }
    }
}

enum class CategoryFolderViewMode(val label: String) {
    ALL_FILES("All Files"),
    BY_FOLDER("Folders")
}

enum class ProgressBarPreset(val label: String, val description: String) {
    WAVE_PILL("Liquid Squiggle", "Flowing animated sine-wave ribbon that ripples with the beat"),
    CUTE_CAT_WALK("Kawaii Cat Walk", "Cute kitty buddy trotting along a glowing paw-print trail"),
    STAR_HOPPER("Starlight Hopper", "Bouncing pastel star companion on a rainbow cloud ribbon"),
    AUDIO_WAVEFORM("Dancing Equalizer", "Staggered kinetic bars bouncing around the playhead"),
    NEON_GLOW("Lightsaber Laser", "Metallic hilt with pulsing neon plasma blade & sparks"),
    DOTTED_BEADS("Gooey Jelly Beads", "Elastic metaball droplets that swell as music flows"),
    RETRO_TAPE("Candy Barberpole", "Animated glossy diagonal-striped ribbon capsule"),
    SEGMENTED("Cyber LED Matrix", "Cascading arcade power-cells with bright core glow"),
    STANDARD("Elastic Comet", "Sleek gradient beam with glowing meteor tail & sparks"),
    MINIMAL_THIN("Heartbeat Pulse", "Minimalist hairline rail with animated audio pulse")
}

enum class PlayButtonShape(val label: String) {
    CIRCLE("Circle"),
    ROUNDED("Square / Rounded")
}

enum class PlayerThemePreset(
    val label: String,
    val backgroundStart: Long,
    val backgroundEnd: Long,
    val accentColor: Long,
    val cardSurface: Long
) {
    STUDIO_PURPLE("Studio Purple", 0xFF140D2B, 0xFF0A0714, 0xFF8B5CF6, 0xFF1E1736),
    OLED_BLACK("OLED Black", 0xFF000000, 0xFF050505, 0xFF6366F1, 0xFF111111),
    CYBERPUNK_NEON("Cyberpunk Neon", 0xFF080F1E, 0xFF03070E, 0xFF00E5FF, 0xFF0F1B2E),
    WARM_SUNSET("Warm Sunset", 0xFF1F0D15, 0xFF0E050A, 0xFFFF6B6B, 0xFF2D1520),
    OCEAN_DEPTHS("Ocean Depths", 0xFF071824, 0xFF030B12, 0xFF00B4D8, 0xFF0E2536),
    MINIMAL_MONOCHROME("Monochrome", 0xFF121214, 0xFF0A0A0B, 0xFFE0E0E0, 0xFF1E1E22)
}

enum class PlayerFontStyle(val label: String) {
    DEFAULT("Sans Serif"),
    MONOSPACE("Monospace (Retro)"),
    SERIF("Serif (Classic)"),
    CURSIVE("Cursive (Artistic)")
}

enum class PlayerFontSize(val label: String, val scaleFactor: Float) {
    COMPACT("Compact", 0.85f),
    STANDARD("Standard", 1.0f),
    LARGE("Large", 1.18f)
}

enum class MusicSwipeDirection {
    LEFT, RIGHT, UP, DOWN
}

/**
 * Pure gesture threshold & direction calculator for Music Player & Mini Player swipes.
 * Sensitivity is in [0.1f..1.0f] where higher sensitivity = shorter drag distance required.
 */
object MusicSwipePhysics {
    const val MIN_SENSITIVITY = 0.1f
    const val MAX_SENSITIVITY = 1.0f
    const val DEFAULT_VERTICAL_SENSITIVITY = 0.55f
    const val DEFAULT_HORIZONTAL_SENSITIVITY = 0.72f

    fun verticalThresholdDp(sensitivity: Float): Float {
        val s = sensitivity.coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY)
        // 0.1 -> ~106dp, 0.55 -> ~63dp, 1.0 -> 20dp
        return 115f - (s * 95f)
    }

    fun horizontalThresholdDp(sensitivity: Float): Float {
        val s = sensitivity.coerceIn(MIN_SENSITIVITY, MAX_SENSITIVITY)
        // 0.1 -> ~92dp, 0.72 -> ~39dp (responsive default), 1.0 -> 16dp
        return 100f - (s * 84f)
    }

    fun classifySwipe(
        totalDxPx: Float,
        totalDyPx: Float,
        horizontalThresholdPx: Float,
        verticalThresholdPx: Float,
        allowHorizontal: Boolean = true,
        allowVertical: Boolean = true
    ): MusicSwipeDirection? {
        val absX = abs(totalDxPx)
        val absY = abs(totalDyPx)
        return when {
            allowHorizontal && absX >= horizontalThresholdPx && absX >= absY * 1.15f -> {
                if (totalDxPx < 0f) MusicSwipeDirection.LEFT else MusicSwipeDirection.RIGHT
            }
            allowVertical && absY >= verticalThresholdPx && absY >= absX * 1.15f -> {
                if (totalDyPx < 0f) MusicSwipeDirection.UP else MusicSwipeDirection.DOWN
            }
            else -> null
        }
    }
}

data class MusicPlayerCustomSettings(
    val albumArtCornerRadiusDp: Int = 24,
    val isAlbumArtCircle: Boolean = false,
    val rotateIfCircle: Boolean = false,
    val isVinylMode: Boolean = false,
    val songTitleMarquee: Boolean = true,
    val progressBarStyle: ProgressBarPreset = ProgressBarPreset.STANDARD,
    val playButtonShape: PlayButtonShape = PlayButtonShape.CIRCLE,
    val playButtonCornerRadiusDp: Int = 36,
    val playerTheme: PlayerThemePreset = PlayerThemePreset.STUDIO_PURPLE,
    val fontStyle: PlayerFontStyle = PlayerFontStyle.DEFAULT,
    val fontSize: PlayerFontSize = PlayerFontSize.STANDARD,
    val showVisualizerPill: Boolean = false,
    val swipeGesturesEnabled: Boolean = true,
    val swipeVerticalEnabled: Boolean = true,
    val swipeHorizontalEnabled: Boolean = true,
    val verticalSwipeSensitivity: Float = MusicSwipePhysics.DEFAULT_VERTICAL_SENSITIVITY,
    val horizontalSwipeSensitivity: Float = MusicSwipePhysics.DEFAULT_HORIZONTAL_SENSITIVITY,
    val blurredCoverBackdrop: Boolean = true,
    val coverFlowEnabled: Boolean = false
)

enum class ImageSwipeDownAction(val label: String) {
    DISMISS("Dismiss viewer"),
    DISABLED("Disabled")
}

enum class ImageBarSwipeUpAction(val label: String) {
    MORE("More options"),
    SHARE("Share"),
    PROPERTIES("Properties"),
    DISABLED("Disabled")
}

enum class SelectionBarSwipeUpAction(val label: String) {
    PROPERTIES("Properties"),
    SHARE("Share"),
    MOVE("Move"),
    COMPRESS("Compress"),
    DISABLED("Disabled")
}

enum class FileOpenAction(val label: String, val description: String) {
    BUILT_IN_FIRST("Built-in Viewer First", "Opens files in OpenFile's built-in readers and players (media, documents, images)"),
    ASK_OPEN_WITH("Ask Every Time", "Shows the 'Open With...' bottom sheet to choose built-in or external app"),
    ALWAYS_EXTERNAL("Always Use System Chooser", "Always shows Android's system App Chooser to pick an external app")
}

class SettingsDataStore(
    private val context: Context,
    private val dataStoreOverride: DataStore<Preferences>? = null
) {

    private val dataStore: DataStore<Preferences>
        get() = dataStoreOverride ?: context.openFileDataStore

    private val themeCache = context.getSharedPreferences("openfile_theme_cache", Context.MODE_PRIVATE)

    fun getInitialThemeMode(): ThemeMode {
        val saved = themeCache.getString("theme_mode", null) ?: return ThemeMode.SYSTEM
        return runCatching { ThemeMode.valueOf(saved) }.getOrDefault(ThemeMode.SYSTEM)
    }

    fun getInitialAppThemePreset(): AppThemePreset {
        val saved = themeCache.getString("app_theme_preset", null) ?: return AppThemePreset.CLASSIC_COBALT
        return runCatching { AppThemePreset.valueOf(saved) }.getOrDefault(AppThemePreset.CLASSIC_COBALT)
    }

    fun getInitialDynamicColor(): Boolean {
        return themeCache.getBoolean("dynamic_color", false)
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_THEME_PRESET = stringPreferencesKey("app_theme_preset")
        val APP_ICON = stringPreferencesKey("app_icon")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val VIEW_MODE = stringPreferencesKey("view_mode")
        val GRID_CELL_SIZE_DP = floatPreferencesKey("grid_cell_size_dp")
        val PRESERVE_THUMBNAILS_IN_SELECTION = booleanPreferencesKey("preserve_thumbnails_in_selection")
        val SHOW_THUMBNAILS = booleanPreferencesKey("show_thumbnails")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val AUTO_CLEAR_CACHE = booleanPreferencesKey("auto_clear_cache_on_exit")
        val SHOW_EXTENSIONS = booleanPreferencesKey("show_extensions")
        val CONFIRM_DELETE = booleanPreferencesKey("confirm_delete")
        val USE_TRASH = booleanPreferencesKey("use_trash")
        val VERIFY_CHECKSUM = booleanPreferencesKey("verify_checksum")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val LARGE_FILE_MB = intPreferencesKey("large_file_mb")

        val FTP_PORT = intPreferencesKey("ftp_port")
        val FTP_PASV_START = intPreferencesKey("ftp_pasv_start")
        val FTP_PASV_END = intPreferencesKey("ftp_pasv_end")
        val FTP_USERNAME = stringPreferencesKey("ftp_username")
        val FTP_SECRET_ALIAS = stringPreferencesKey("ftp_secret_alias")
        val FTP_ANONYMOUS = booleanPreferencesKey("ftp_anonymous")
        val FTP_ALLOW_WRITE = booleanPreferencesKey("ftp_allow_write")
        val FTP_USE_TLS = booleanPreferencesKey("ftp_use_tls")
        val FTP_TIMEOUT_MIN = intPreferencesKey("ftp_timeout_min")
        val FTP_ROOT_PATH = stringPreferencesKey("ftp_root_path")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val FILE_OPEN_ACTION = stringPreferencesKey("file_open_action")
        val STARTUP_LOCATION_MODE = stringPreferencesKey("startup_location_mode")
        val LAST_OPENED_FOLDER_PATH = stringPreferencesKey("last_opened_folder_path")
        val CUSTOM_STARTUP_FOLDER_PATH = stringPreferencesKey("custom_startup_folder_path")
        val CATEGORY_FOLDER_VIEW_MODE = stringPreferencesKey("category_folder_view_mode")
        val PDF_PAGE_WISE_ZOOM = booleanPreferencesKey("pdf_page_wise_zoom")
        val RICH_VIDEO_CARDS = booleanPreferencesKey("rich_video_cards")
        val AUDIO_RESUME_ENABLED = booleanPreferencesKey("audio_resume_enabled")
        val BIOMETRIC_UNLOCK_ENABLED = booleanPreferencesKey("biometric_unlock_enabled")
        val GESTURES_ENABLED = booleanPreferencesKey("gestures_enabled")
        val PULL_TO_REFRESH_ENABLED = booleanPreferencesKey("pull_to_refresh_enabled")
        val IMAGE_SWIPE_DOWN_ACTION = stringPreferencesKey("image_swipe_down_action")
        val IMAGE_BAR_SWIPE_UP_ACTION = stringPreferencesKey("image_bar_swipe_up_action")
        val SELECTION_BAR_SWIPE_UP_ACTION = stringPreferencesKey("selection_bar_swipe_up_action")
        val LAST_AUDIO_EXPORT_DIR = stringPreferencesKey("last_audio_export_dir")
        val LAST_APK_BACKUP_DIR = stringPreferencesKey("last_apk_backup_dir")
        val FOLDER_COLLAGE_PREVIEWS = booleanPreferencesKey("folder_collage_previews")
        val FOLDER_COLLAGE_STYLE = stringPreferencesKey("folder_collage_style")
        val FOLDER_CUSTOMIZATIONS_JSON = stringPreferencesKey("folder_customizations_json")
        val ANIMATED_VIDEO_THUMBNAILS = booleanPreferencesKey("animated_video_thumbnails")
        val TRANSLUCENT_QUEUE_SHEETS = booleanPreferencesKey("translucent_queue_sheets")
        val FOLLOW_GLOBAL_THEME_IN_PLAYERS = booleanPreferencesKey("follow_global_theme_in_players")
        val PLAYER_SHEET_TRANSPARENCY = floatPreferencesKey("player_sheet_transparency")
        val ANIMATION_SPEED = floatPreferencesKey("animation_speed")
        val KEEP_SYSTEM_STATUS_BAR_UNTOUCHED = booleanPreferencesKey("keep_system_status_bar_untouched")
        val PDF_THUMBNAILS_ENABLED = booleanPreferencesKey("pdf_thumbnails_enabled")
        val AUTO_ENABLE_EMBEDDED_SUBTITLES = booleanPreferencesKey("auto_enable_embedded_subtitles")
        val PERSIST_SUBTITLE_STATE = booleanPreferencesKey("persist_subtitle_state")
        val LAST_SUBTITLE_ENABLED = stringPreferencesKey("last_subtitle_enabled")
        val PREFERRED_SUBTITLE_LANGUAGE = stringPreferencesKey("preferred_subtitle_language")
        val HOME_CATEGORY_ORDER = stringPreferencesKey("home_category_order")
        val HIDDEN_HOME_CATEGORIES = stringPreferencesKey("hidden_home_categories")

        // Custom Music Player & Audio Studio Preferences
        val MUSIC_ART_RADIUS = intPreferencesKey("music_art_radius")
        val MUSIC_ART_IS_CIRCLE = booleanPreferencesKey("music_art_is_circle")
        val MUSIC_ART_ROTATE_CIRCLE = booleanPreferencesKey("music_art_rotate_circle")
        val MUSIC_VINYL_MODE = booleanPreferencesKey("music_vinyl_mode")
        val MUSIC_TITLE_MARQUEE = booleanPreferencesKey("music_title_marquee")
        val MUSIC_PROGRESS_STYLE = stringPreferencesKey("music_progress_style")
        val MUSIC_PLAY_BUTTON_SHAPE = stringPreferencesKey("music_play_button_shape")
        val MUSIC_PLAY_BUTTON_RADIUS = intPreferencesKey("music_play_button_radius")
        val MUSIC_PLAYER_THEME = stringPreferencesKey("music_player_theme")
        val MUSIC_FONT_STYLE = stringPreferencesKey("music_font_style")
        val MUSIC_FONT_SIZE = stringPreferencesKey("music_font_size")
        val MUSIC_SHOW_VISUALIZER_PILL = booleanPreferencesKey("music_show_visualizer_pill")
        val MUSIC_SWIPE_ENABLED = booleanPreferencesKey("music_swipe_enabled")
        val MUSIC_SWIPE_VERTICAL_ENABLED = booleanPreferencesKey("music_swipe_vertical_enabled")
        val MUSIC_SWIPE_HORIZONTAL_ENABLED = booleanPreferencesKey("music_swipe_horizontal_enabled")
        val MUSIC_SWIPE_VERTICAL_SENSITIVITY = floatPreferencesKey("music_swipe_vertical_sensitivity")
        val MUSIC_SWIPE_HORIZONTAL_SENSITIVITY = floatPreferencesKey("music_swipe_horizontal_sensitivity")
        val MUSIC_BLURRED_COVER_BACKDROP = booleanPreferencesKey("music_blurred_cover_backdrop")
        val MUSIC_COVER_FLOW_ENABLED = booleanPreferencesKey("music_cover_flow_enabled")
    }

    val settingsFlow: Flow<AppSettingsState> = dataStore.data.map { prefs ->
        val resolvedThemeMode = runCatching {
            ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
        }.getOrDefault(ThemeMode.SYSTEM)
        val resolvedThemePreset = runCatching {
            AppThemePreset.valueOf(prefs[Keys.APP_THEME_PRESET] ?: AppThemePreset.CLASSIC_COBALT.name)
        }.getOrDefault(AppThemePreset.CLASSIC_COBALT)
        val resolvedDynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false
        themeCache.edit()
            .putString("theme_mode", resolvedThemeMode.name)
            .putString("app_theme_preset", resolvedThemePreset.name)
            .putBoolean("dynamic_color", resolvedDynamicColor)
            .apply()

        val musicSettings = MusicPlayerCustomSettings(
            albumArtCornerRadiusDp = prefs[Keys.MUSIC_ART_RADIUS] ?: 24,
            isAlbumArtCircle = prefs[Keys.MUSIC_ART_IS_CIRCLE] ?: false,
            rotateIfCircle = prefs[Keys.MUSIC_ART_ROTATE_CIRCLE] ?: false,
            isVinylMode = prefs[Keys.MUSIC_VINYL_MODE] ?: false,
            songTitleMarquee = prefs[Keys.MUSIC_TITLE_MARQUEE] ?: true,
            progressBarStyle = runCatching {
                ProgressBarPreset.valueOf(prefs[Keys.MUSIC_PROGRESS_STYLE] ?: ProgressBarPreset.STANDARD.name)
            }.getOrDefault(ProgressBarPreset.STANDARD),
            playButtonShape = runCatching {
                PlayButtonShape.valueOf(prefs[Keys.MUSIC_PLAY_BUTTON_SHAPE] ?: PlayButtonShape.CIRCLE.name)
            }.getOrDefault(PlayButtonShape.CIRCLE),
            playButtonCornerRadiusDp = prefs[Keys.MUSIC_PLAY_BUTTON_RADIUS] ?: 36,
            playerTheme = runCatching {
                PlayerThemePreset.valueOf(prefs[Keys.MUSIC_PLAYER_THEME] ?: PlayerThemePreset.STUDIO_PURPLE.name)
            }.getOrDefault(PlayerThemePreset.STUDIO_PURPLE),
            fontStyle = runCatching {
                PlayerFontStyle.valueOf(prefs[Keys.MUSIC_FONT_STYLE] ?: PlayerFontStyle.DEFAULT.name)
            }.getOrDefault(PlayerFontStyle.DEFAULT),
            fontSize = runCatching {
                PlayerFontSize.valueOf(prefs[Keys.MUSIC_FONT_SIZE] ?: PlayerFontSize.STANDARD.name)
            }.getOrDefault(PlayerFontSize.STANDARD),
            showVisualizerPill = prefs[Keys.MUSIC_SHOW_VISUALIZER_PILL] ?: false,
            swipeGesturesEnabled = prefs[Keys.MUSIC_SWIPE_ENABLED] ?: true,
            swipeVerticalEnabled = prefs[Keys.MUSIC_SWIPE_VERTICAL_ENABLED] ?: true,
            swipeHorizontalEnabled = prefs[Keys.MUSIC_SWIPE_HORIZONTAL_ENABLED] ?: true,
            verticalSwipeSensitivity = (prefs[Keys.MUSIC_SWIPE_VERTICAL_SENSITIVITY]
                ?: MusicSwipePhysics.DEFAULT_VERTICAL_SENSITIVITY)
                .coerceIn(MusicSwipePhysics.MIN_SENSITIVITY, MusicSwipePhysics.MAX_SENSITIVITY),
            horizontalSwipeSensitivity = (prefs[Keys.MUSIC_SWIPE_HORIZONTAL_SENSITIVITY]
                ?: MusicSwipePhysics.DEFAULT_HORIZONTAL_SENSITIVITY)
                .coerceIn(MusicSwipePhysics.MIN_SENSITIVITY, MusicSwipePhysics.MAX_SENSITIVITY),
            blurredCoverBackdrop = prefs[Keys.MUSIC_BLURRED_COVER_BACKDROP] ?: true,
            coverFlowEnabled = prefs[Keys.MUSIC_COVER_FLOW_ENABLED] ?: false
        )

        AppSettingsState(
            themeMode = resolvedThemeMode,
            appThemePreset = resolvedThemePreset,
            appIcon = AppIconOption.fromNameOrDefault(prefs[Keys.APP_ICON]),
            useDynamicColor = resolvedDynamicColor,
            defaultViewMode = runCatching {
                ViewMode.valueOf(prefs[Keys.VIEW_MODE] ?: ViewMode.LIST.name)
            }.getOrDefault(ViewMode.LIST),
            gridCellSizeDp = GridDisplayTuning.clampCellSize(
                prefs[Keys.GRID_CELL_SIZE_DP] ?: GridDisplayTuning.DEFAULT_CELL_SIZE_DP
            ),
            preserveThumbnailsInSelection = prefs[Keys.PRESERVE_THUMBNAILS_IN_SELECTION] ?: false,
            showThumbnails = prefs[Keys.SHOW_THUMBNAILS] ?: true,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: false,
            autoClearCacheOnExit = prefs[Keys.AUTO_CLEAR_CACHE] ?: true,
            showFileExtensions = prefs[Keys.SHOW_EXTENSIONS] ?: true,
            confirmBeforeDelete = prefs[Keys.CONFIRM_DELETE] ?: true,
            moveToTrashByDefault = prefs[Keys.USE_TRASH] ?: true,
            verifyChecksumAfterTransfer = prefs[Keys.VERIFY_CHECKSUM] ?: false,
            defaultSortField = runCatching {
                SortField.valueOf(prefs[Keys.SORT_FIELD] ?: SortField.NAME.name)
            }.getOrDefault(SortField.NAME),
            defaultSortOrder = runCatching {
                SortOrder.valueOf(prefs[Keys.SORT_ORDER] ?: SortOrder.ASCENDING.name)
            }.getOrDefault(SortOrder.ASCENDING),
            largeFileThresholdMb = prefs[Keys.LARGE_FILE_MB] ?: 25,
            ftpPort = prefs[Keys.FTP_PORT] ?: 2121,
            ftpPassivePortStart = prefs[Keys.FTP_PASV_START] ?: 50000,
            ftpPassivePortEnd = prefs[Keys.FTP_PASV_END] ?: 50050,
            ftpUsername = prefs[Keys.FTP_USERNAME] ?: "openfile",
            ftpSecretAlias = prefs[Keys.FTP_SECRET_ALIAS] ?: "",
            ftpAnonymousAllowed = prefs[Keys.FTP_ANONYMOUS] ?: false,
            ftpAllowWrite = prefs[Keys.FTP_ALLOW_WRITE] ?: true,
            ftpUseExplicitTls = prefs[Keys.FTP_USE_TLS] ?: false,
            ftpIdleTimeoutMinutes = prefs[Keys.FTP_TIMEOUT_MIN] ?: 15,
            ftpRootPath = prefs[Keys.FTP_ROOT_PATH] ?: "",
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            fileOpenAction = runCatching {
                FileOpenAction.valueOf(prefs[Keys.FILE_OPEN_ACTION] ?: FileOpenAction.BUILT_IN_FIRST.name)
            }.getOrDefault(FileOpenAction.BUILT_IN_FIRST),
            startupLocationMode = runCatching {
                StartupLocationMode.valueOf(prefs[Keys.STARTUP_LOCATION_MODE] ?: StartupLocationMode.HOME.name)
            }.getOrDefault(StartupLocationMode.HOME),
            lastOpenedFolderPath = prefs[Keys.LAST_OPENED_FOLDER_PATH] ?: "",
            customStartupFolderPath = prefs[Keys.CUSTOM_STARTUP_FOLDER_PATH] ?: "",
            categoryFolderViewMode = runCatching {
                CategoryFolderViewMode.valueOf(prefs[Keys.CATEGORY_FOLDER_VIEW_MODE] ?: CategoryFolderViewMode.ALL_FILES.name)
            }.getOrDefault(CategoryFolderViewMode.ALL_FILES),
            pdfPageWiseZoom = prefs[Keys.PDF_PAGE_WISE_ZOOM] ?: true,
            richVideoCards = prefs[Keys.RICH_VIDEO_CARDS] ?: true,
            audioResumeEnabled = prefs[Keys.AUDIO_RESUME_ENABLED] ?: true,
            biometricUnlockEnabled = prefs[Keys.BIOMETRIC_UNLOCK_ENABLED] ?: false,
            gesturesEnabled = prefs[Keys.GESTURES_ENABLED] ?: true,
            pullToRefreshEnabled = prefs[Keys.PULL_TO_REFRESH_ENABLED] ?: true,
            imageSwipeDownAction = runCatching {
                ImageSwipeDownAction.valueOf(prefs[Keys.IMAGE_SWIPE_DOWN_ACTION] ?: ImageSwipeDownAction.DISMISS.name)
            }.getOrDefault(ImageSwipeDownAction.DISMISS),
            imageBarSwipeUpAction = runCatching {
                ImageBarSwipeUpAction.valueOf(prefs[Keys.IMAGE_BAR_SWIPE_UP_ACTION] ?: ImageBarSwipeUpAction.MORE.name)
            }.getOrDefault(ImageBarSwipeUpAction.MORE),
            selectionBarSwipeUpAction = runCatching {
                SelectionBarSwipeUpAction.valueOf(prefs[Keys.SELECTION_BAR_SWIPE_UP_ACTION] ?: SelectionBarSwipeUpAction.PROPERTIES.name)
            }.getOrDefault(SelectionBarSwipeUpAction.PROPERTIES),
            lastAudioExportDir = prefs[Keys.LAST_AUDIO_EXPORT_DIR] ?: "",
            lastApkBackupDir = prefs[Keys.LAST_APK_BACKUP_DIR] ?: "",
            folderCollagePreviews = prefs[Keys.FOLDER_COLLAGE_PREVIEWS] ?: true,
            folderCollageStyle = runCatching {
                FolderCollageStyle.valueOf(prefs[Keys.FOLDER_COLLAGE_STYLE] ?: FolderCollageStyle.POLAROID_FOLDER.name)
            }.getOrDefault(FolderCollageStyle.POLAROID_FOLDER),
            folderCustomizations = FolderCustomizationCodec.decode(prefs[Keys.FOLDER_CUSTOMIZATIONS_JSON]),
            animatedVideoThumbnails = prefs[Keys.ANIMATED_VIDEO_THUMBNAILS] ?: false,
            translucentQueueSheets = prefs[Keys.TRANSLUCENT_QUEUE_SHEETS] ?: true,
            followGlobalThemeInPlayers = prefs[Keys.FOLLOW_GLOBAL_THEME_IN_PLAYERS] ?: false,
            playerSheetTransparency = PlayerUiTuning.clampTransparency(
                prefs[Keys.PLAYER_SHEET_TRANSPARENCY] ?: PlayerUiTuning.DEFAULT_TRANSPARENCY
            ),
            animationSpeed = PlayerUiTuning.clampAnimationSpeed(
                prefs[Keys.ANIMATION_SPEED] ?: PlayerUiTuning.DEFAULT_ANIMATION_SPEED
            ),
            keepSystemStatusBarUntouched = prefs[Keys.KEEP_SYSTEM_STATUS_BAR_UNTOUCHED] ?: true,
            pdfThumbnailsEnabled = prefs[Keys.PDF_THUMBNAILS_ENABLED] ?: true,
            autoEnableEmbeddedSubtitles = prefs[Keys.AUTO_ENABLE_EMBEDDED_SUBTITLES] ?: true,
            persistSubtitleState = prefs[Keys.PERSIST_SUBTITLE_STATE] ?: true,
            lastSubtitleEnabled = when (prefs[Keys.LAST_SUBTITLE_ENABLED]) {
                "true" -> true
                "false" -> false
                else -> null
            },
            preferredSubtitleLanguage = prefs[Keys.PREFERRED_SUBTITLE_LANGUAGE] ?: "",
            homeCategoryOrder = prefs[Keys.HOME_CATEGORY_ORDER]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList(),
            hiddenHomeCategories = prefs[Keys.HIDDEN_HOME_CATEGORIES]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet(),
            musicPlayerSettings = musicSettings
        )
    }

    suspend fun setCategoryFolderViewMode(mode: CategoryFolderViewMode) {
        dataStore.edit { it[Keys.CATEGORY_FOLDER_VIEW_MODE] = mode.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        themeCache.edit().putString("theme_mode", mode.name).apply()
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAppThemePreset(preset: AppThemePreset) {
        themeCache.edit()
            .putString("app_theme_preset", preset.name)
            .putBoolean("dynamic_color", false)
            .apply()
        dataStore.edit {
            it[Keys.APP_THEME_PRESET] = preset.name
            it[Keys.DYNAMIC_COLOR] = false
        }
    }

    suspend fun setAppIcon(icon: AppIconOption) {
        dataStore.edit { it[Keys.APP_ICON] = icon.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        themeCache.edit().putBoolean("dynamic_color", enabled).apply()
        dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setViewMode(mode: ViewMode) {
        dataStore.edit { it[Keys.VIEW_MODE] = mode.name }
    }

    suspend fun setGridCellSizeDp(cellSizeDp: Float) {
        val clamped = GridDisplayTuning.clampCellSize(cellSizeDp)
        dataStore.edit { it[Keys.GRID_CELL_SIZE_DP] = clamped }
    }

    suspend fun resetGridCellSizeDp() {
        dataStore.edit { it.remove(Keys.GRID_CELL_SIZE_DP) }
    }

    suspend fun setPreserveThumbnailsInSelection(enabled: Boolean) {
        dataStore.edit { it[Keys.PRESERVE_THUMBNAILS_IN_SELECTION] = enabled }
    }

    suspend fun setHomeCategoryLayout(order: List<String>, hidden: Set<String>) {
        dataStore.edit { prefs ->
            val cleanOrder = order.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            val cleanHidden = hidden.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            if (cleanOrder.isEmpty()) prefs.remove(Keys.HOME_CATEGORY_ORDER)
            else prefs[Keys.HOME_CATEGORY_ORDER] = cleanOrder.joinToString(",")
            if (cleanHidden.isEmpty()) prefs.remove(Keys.HIDDEN_HOME_CATEGORIES)
            else prefs[Keys.HIDDEN_HOME_CATEGORIES] = cleanHidden.joinToString(",")
        }
    }

    suspend fun resetHomeCategoryLayout() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.HOME_CATEGORY_ORDER)
            prefs.remove(Keys.HIDDEN_HOME_CATEGORIES)
        }
    }

    suspend fun setShowThumbnails(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_THUMBNAILS] = enabled }
    }

    suspend fun setShowHiddenFiles(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_HIDDEN] = enabled }
    }

    suspend fun setAutoClearCacheOnExit(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_CLEAR_CACHE] = enabled }
    }

    suspend fun setShowFileExtensions(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_EXTENSIONS] = enabled }
    }

    suspend fun setConfirmBeforeDelete(enabled: Boolean) {
        dataStore.edit { it[Keys.CONFIRM_DELETE] = enabled }
    }

    suspend fun setMoveToTrashByDefault(enabled: Boolean) {
        dataStore.edit { it[Keys.USE_TRASH] = enabled }
    }

    suspend fun setVerifyChecksumAfterTransfer(enabled: Boolean) {
        dataStore.edit { it[Keys.VERIFY_CHECKSUM] = enabled }
    }

    suspend fun setSorting(field: SortField, order: SortOrder) {
        dataStore.edit {
            it[Keys.SORT_FIELD] = field.name
            it[Keys.SORT_ORDER] = order.name
        }
    }

    suspend fun setLargeFileThresholdMb(mb: Int) {
        dataStore.edit { it[Keys.LARGE_FILE_MB] = mb.coerceIn(1, 5000) }
    }

    suspend fun updateFtpServerConfig(
        port: Int,
        passiveStart: Int,
        passiveEnd: Int,
        username: String,
        secretAlias: String,
        anonymousAllowed: Boolean,
        allowWrite: Boolean,
        useTls: Boolean,
        idleTimeoutMinutes: Int,
        rootPath: String
    ) {
        dataStore.edit {
            val safePasvStart = passiveStart.coerceIn(1025, 65500)
            it[Keys.FTP_PORT] = port.coerceIn(1024, 65535)
            it[Keys.FTP_PASV_START] = safePasvStart
            it[Keys.FTP_PASV_END] = passiveEnd.coerceIn(safePasvStart + 1, 65535)
            it[Keys.FTP_USERNAME] = username.ifBlank { "openfile" }
            it[Keys.FTP_SECRET_ALIAS] = secretAlias
            it[Keys.FTP_ANONYMOUS] = anonymousAllowed
            it[Keys.FTP_ALLOW_WRITE] = allowWrite
            it[Keys.FTP_USE_TLS] = useTls
            it[Keys.FTP_TIMEOUT_MIN] = idleTimeoutMinutes.coerceIn(1, 240)
            it[Keys.FTP_ROOT_PATH] = rootPath
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setFileOpenAction(action: FileOpenAction) {
        dataStore.edit { it[Keys.FILE_OPEN_ACTION] = action.name }
    }

    suspend fun setStartupLocationMode(mode: StartupLocationMode) {
        dataStore.edit { it[Keys.STARTUP_LOCATION_MODE] = mode.name }
    }

    suspend fun setLastOpenedFolderPath(path: String) {
        dataStore.edit { it[Keys.LAST_OPENED_FOLDER_PATH] = path.trim() }
    }

    suspend fun setCustomStartupFolderPath(path: String) {
        dataStore.edit { it[Keys.CUSTOM_STARTUP_FOLDER_PATH] = path.trim() }
    }

    suspend fun setPdfPageWiseZoom(enabled: Boolean) {
        dataStore.edit { it[Keys.PDF_PAGE_WISE_ZOOM] = enabled }
    }

    suspend fun setRichVideoCards(enabled: Boolean) {
        dataStore.edit { it[Keys.RICH_VIDEO_CARDS] = enabled }
    }

    suspend fun setBiometricUnlockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BIOMETRIC_UNLOCK_ENABLED] = enabled }
    }

    suspend fun setFolderCollagePreviews(enabled: Boolean) {
        dataStore.edit { it[Keys.FOLDER_COLLAGE_PREVIEWS] = enabled }
    }

    suspend fun setFolderCollageStyle(style: FolderCollageStyle) {
        dataStore.edit { it[Keys.FOLDER_COLLAGE_STYLE] = style.name }
    }

    suspend fun setFolderCustomization(folderPath: String, customization: FolderCustomization?) {
        val key = FolderCustomizationCodec.normalizeKey(folderPath)
        dataStore.edit { prefs ->
            val current = FolderCustomizationCodec.decode(prefs[Keys.FOLDER_CUSTOMIZATIONS_JSON]).toMutableMap()
            if (customization == null || !customization.isCustomized) {
                current.remove(key)
            } else {
                current[key] = customization.copy(
                    customPhotoPaths = customization.customPhotoPaths.distinct().take(4)
                )
            }
            if (current.isEmpty()) {
                prefs.remove(Keys.FOLDER_CUSTOMIZATIONS_JSON)
            } else {
                prefs[Keys.FOLDER_CUSTOMIZATIONS_JSON] = FolderCustomizationCodec.encode(current)
            }
        }
    }

    suspend fun setAnimatedVideoThumbnails(enabled: Boolean) {
        dataStore.edit { it[Keys.ANIMATED_VIDEO_THUMBNAILS] = enabled }
    }

    suspend fun setTranslucentQueueSheets(enabled: Boolean) {
        dataStore.edit { it[Keys.TRANSLUCENT_QUEUE_SHEETS] = enabled }
    }

    suspend fun setFollowGlobalThemeInPlayers(enabled: Boolean) {
        dataStore.edit { it[Keys.FOLLOW_GLOBAL_THEME_IN_PLAYERS] = enabled }
    }

    suspend fun setPlayerSheetTransparency(transparency: Float) {
        val clamped = PlayerUiTuning.clampTransparency(transparency)
        dataStore.edit {
            it[Keys.PLAYER_SHEET_TRANSPARENCY] = clamped
            it[Keys.TRANSLUCENT_QUEUE_SHEETS] = clamped > 0.01f
        }
    }

    suspend fun setAnimationSpeed(speed: Float) {
        val clamped = PlayerUiTuning.clampAnimationSpeed(speed)
        dataStore.edit { it[Keys.ANIMATION_SPEED] = clamped }
    }

    suspend fun setKeepSystemStatusBarUntouched(enabled: Boolean) {
        dataStore.edit { it[Keys.KEEP_SYSTEM_STATUS_BAR_UNTOUCHED] = enabled }
    }

    suspend fun setPdfThumbnailsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PDF_THUMBNAILS_ENABLED] = enabled }
    }

    suspend fun setAudioResumeEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.AUDIO_RESUME_ENABLED] = enabled }
    }

    suspend fun setGesturesEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.GESTURES_ENABLED] = enabled }
    }

    suspend fun setPullToRefreshEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PULL_TO_REFRESH_ENABLED] = enabled }
    }

    suspend fun setImageSwipeDownAction(action: ImageSwipeDownAction) {
        dataStore.edit { it[Keys.IMAGE_SWIPE_DOWN_ACTION] = action.name }
    }

    suspend fun setImageBarSwipeUpAction(action: ImageBarSwipeUpAction) {
        dataStore.edit { it[Keys.IMAGE_BAR_SWIPE_UP_ACTION] = action.name }
    }

    suspend fun setSelectionBarSwipeUpAction(action: SelectionBarSwipeUpAction) {
        dataStore.edit { it[Keys.SELECTION_BAR_SWIPE_UP_ACTION] = action.name }
    }

    suspend fun setLastAudioExportDir(path: String) {
        dataStore.edit { it[Keys.LAST_AUDIO_EXPORT_DIR] = path.trim() }
    }

    suspend fun setLastApkBackupDir(path: String) {
        dataStore.edit { it[Keys.LAST_APK_BACKUP_DIR] = path.trim() }
    }

    suspend fun setAutoEnableEmbeddedSubtitles(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_ENABLE_EMBEDDED_SUBTITLES] = enabled }
    }

    suspend fun setPersistSubtitleState(enabled: Boolean) {
        dataStore.edit { it[Keys.PERSIST_SUBTITLE_STATE] = enabled }
    }

    suspend fun recordSubtitlePreference(enabled: Boolean, preferredLanguage: String?) {
        val normalizedLang = preferredLanguage?.trim().orEmpty()
        dataStore.edit { prefs ->
            prefs[Keys.LAST_SUBTITLE_ENABLED] = if (enabled) "true" else "false"
            if (normalizedLang.isNotEmpty()) {
                prefs[Keys.PREFERRED_SUBTITLE_LANGUAGE] = normalizedLang
            }
        }
    }

    suspend fun updateMusicPlayerSettings(transform: (MusicPlayerCustomSettings) -> MusicPlayerCustomSettings) {
        dataStore.edit { prefs ->
            val current = MusicPlayerCustomSettings(
                albumArtCornerRadiusDp = prefs[Keys.MUSIC_ART_RADIUS] ?: 24,
                isAlbumArtCircle = prefs[Keys.MUSIC_ART_IS_CIRCLE] ?: false,
                rotateIfCircle = prefs[Keys.MUSIC_ART_ROTATE_CIRCLE] ?: false,
                isVinylMode = prefs[Keys.MUSIC_VINYL_MODE] ?: false,
                songTitleMarquee = prefs[Keys.MUSIC_TITLE_MARQUEE] ?: true,
                progressBarStyle = runCatching {
                    ProgressBarPreset.valueOf(prefs[Keys.MUSIC_PROGRESS_STYLE] ?: ProgressBarPreset.STANDARD.name)
                }.getOrDefault(ProgressBarPreset.STANDARD),
                playButtonShape = runCatching {
                    PlayButtonShape.valueOf(prefs[Keys.MUSIC_PLAY_BUTTON_SHAPE] ?: PlayButtonShape.CIRCLE.name)
                }.getOrDefault(PlayButtonShape.CIRCLE),
                playButtonCornerRadiusDp = prefs[Keys.MUSIC_PLAY_BUTTON_RADIUS] ?: 36,
                playerTheme = runCatching {
                    PlayerThemePreset.valueOf(prefs[Keys.MUSIC_PLAYER_THEME] ?: PlayerThemePreset.STUDIO_PURPLE.name)
                }.getOrDefault(PlayerThemePreset.STUDIO_PURPLE),
                fontStyle = runCatching {
                    PlayerFontStyle.valueOf(prefs[Keys.MUSIC_FONT_STYLE] ?: PlayerFontStyle.DEFAULT.name)
                }.getOrDefault(PlayerFontStyle.DEFAULT),
                fontSize = runCatching {
                    PlayerFontSize.valueOf(prefs[Keys.MUSIC_FONT_SIZE] ?: PlayerFontSize.STANDARD.name)
                }.getOrDefault(PlayerFontSize.STANDARD),
                showVisualizerPill = prefs[Keys.MUSIC_SHOW_VISUALIZER_PILL] ?: false,
                swipeGesturesEnabled = prefs[Keys.MUSIC_SWIPE_ENABLED] ?: true,
                swipeVerticalEnabled = prefs[Keys.MUSIC_SWIPE_VERTICAL_ENABLED] ?: true,
                swipeHorizontalEnabled = prefs[Keys.MUSIC_SWIPE_HORIZONTAL_ENABLED] ?: true,
                verticalSwipeSensitivity = (prefs[Keys.MUSIC_SWIPE_VERTICAL_SENSITIVITY]
                    ?: MusicSwipePhysics.DEFAULT_VERTICAL_SENSITIVITY).coerceIn(0.1f, 1.0f),
                horizontalSwipeSensitivity = (prefs[Keys.MUSIC_SWIPE_HORIZONTAL_SENSITIVITY]
                    ?: MusicSwipePhysics.DEFAULT_HORIZONTAL_SENSITIVITY).coerceIn(0.1f, 1.0f),
                blurredCoverBackdrop = prefs[Keys.MUSIC_BLURRED_COVER_BACKDROP] ?: true,
                coverFlowEnabled = prefs[Keys.MUSIC_COVER_FLOW_ENABLED] ?: false
            )
            val updated = transform(current)
            prefs[Keys.MUSIC_ART_RADIUS] = updated.albumArtCornerRadiusDp.coerceIn(0, 48)
            prefs[Keys.MUSIC_ART_IS_CIRCLE] = updated.isAlbumArtCircle
            prefs[Keys.MUSIC_ART_ROTATE_CIRCLE] = if (updated.isAlbumArtCircle) updated.rotateIfCircle else false
            prefs[Keys.MUSIC_VINYL_MODE] = updated.isVinylMode
            prefs[Keys.MUSIC_TITLE_MARQUEE] = updated.songTitleMarquee
            prefs[Keys.MUSIC_PROGRESS_STYLE] = updated.progressBarStyle.name
            prefs[Keys.MUSIC_PLAY_BUTTON_SHAPE] = updated.playButtonShape.name
            prefs[Keys.MUSIC_PLAY_BUTTON_RADIUS] = updated.playButtonCornerRadiusDp.coerceIn(0, 36)
            prefs[Keys.MUSIC_PLAYER_THEME] = updated.playerTheme.name
            prefs[Keys.MUSIC_FONT_STYLE] = updated.fontStyle.name
            prefs[Keys.MUSIC_FONT_SIZE] = updated.fontSize.name
            prefs[Keys.MUSIC_SHOW_VISUALIZER_PILL] = updated.showVisualizerPill
            prefs[Keys.MUSIC_SWIPE_ENABLED] = updated.swipeGesturesEnabled
            prefs[Keys.MUSIC_SWIPE_VERTICAL_ENABLED] = updated.swipeVerticalEnabled
            prefs[Keys.MUSIC_SWIPE_HORIZONTAL_ENABLED] = updated.swipeHorizontalEnabled
            prefs[Keys.MUSIC_SWIPE_VERTICAL_SENSITIVITY] = updated.verticalSwipeSensitivity.coerceIn(0.1f, 1.0f)
            prefs[Keys.MUSIC_SWIPE_HORIZONTAL_SENSITIVITY] = updated.horizontalSwipeSensitivity.coerceIn(0.1f, 1.0f)
            prefs[Keys.MUSIC_BLURRED_COVER_BACKDROP] = updated.blurredCoverBackdrop
            prefs[Keys.MUSIC_COVER_FLOW_ENABLED] = updated.coverFlowEnabled
        }
    }
}
