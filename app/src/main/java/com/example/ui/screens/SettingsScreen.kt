package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.KeyOff
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.core.filesystem.MediaVisibilityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.apps.AppIconOption
import com.example.core.datastore.AppSettingsState
import com.example.core.datastore.FolderCollageStyle
import com.example.core.datastore.PlayerUiTuning
import com.example.core.datastore.CategoryFolderViewMode
import com.example.core.datastore.FileOpenAction
import com.example.core.datastore.StartupLocationMode
import com.example.core.datastore.MusicPlayerCustomSettings
import com.example.core.datastore.PlayButtonShape
import com.example.core.datastore.PlayerFontSize
import com.example.core.datastore.PlayerFontStyle
import com.example.core.datastore.PlayerThemePreset
import com.example.core.datastore.ProgressBarPreset
import com.example.core.dictionary.DictionaryStatus
import com.example.core.model.ViewMode
import com.example.core.model.formatByteSize
import com.example.core.update.AppUpdateUiState
import com.example.ui.components.AppIconPickerSection
import com.example.ui.components.MiniProgressBarPreview
import com.example.ui.components.FolderStyleMiniPreview
import com.example.ui.components.OfflineDictionaryDownloadCard
import com.example.ui.theme.ApkGreen
import com.example.ui.theme.AppThemeCategory
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.ThemeMode

private const val OPENFILE_GITHUB_REPO_URL = "https://github.com/sumon317/OpenFile"

private enum class SettingsPage(
    val title: String,
    val description: String,
    val icon: ImageVector
) {
    APPEARANCE(
        "Theme & Appearance",
        "Theme mode, color palettes, app icon, status bar & animation speed",
        Icons.Filled.Palette
    ),
    DISPLAY(
        "Layout & Previews",
        "List/Grid view, thumbnails, video cards & folder collage styles",
        Icons.Filled.GridView
    ),
    PLAYER(
        "Player & Glass UI",
        "Player sheet transparency, Music Studio themes, waveforms & visualizers",
        Icons.Filled.Audiotrack
    ),
    FILES(
        "Files & Storage",
        "File opening, hidden files, .nomedia, trash, SAF, Shizuku & cache",
        Icons.Filled.Folder
    ),
    PRIVACY(
        "Security & Privacy",
        "Keystore credential vault, browsing history & data wipe",
        Icons.Filled.Shield
    ),
    UPDATES_ABOUT(
        "Updates & About",
        "App updates, support OpenFile on GitHub & architecture info",
        Icons.Filled.SystemUpdate
    )
}

private enum class PrivacyConfirmationType {
    CLEAR_HISTORY,
    PURGE_VAULT
}

/**
 * Redesigned Material 3 Expressive Settings Screen covering Appearance & visual Theme Previews,
 * File Browser & Safety controls, interactive Music Player Studio, Keystore Security & Privacy,
 * Self-Contained GitHub App Updates, and About/Architecture specs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettingsState,
    storedVaultSecretsCount: Int,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onViewModeChange: (ViewMode) -> Unit,
    onShowThumbnailsChange: (Boolean) -> Unit,
    onPreserveThumbnailsInSelectionChange: (Boolean) -> Unit = {},
    onResetGridCellSize: () -> Unit = {},
    onPdfThumbnailsEnabledChange: (Boolean) -> Unit = {},
    onAutoEnableEmbeddedSubtitlesChange: (Boolean) -> Unit = {},
    onPersistSubtitleStateChange: (Boolean) -> Unit = {},
    onRichVideoCardsChange: (Boolean) -> Unit = {},
    onAudioResumeEnabledChange: (Boolean) -> Unit = {},
    onGesturesEnabledChange: (Boolean) -> Unit = {},
    onPullToRefreshEnabledChange: (Boolean) -> Unit = {},
    onImageSwipeDownActionChange: (com.example.core.datastore.ImageSwipeDownAction) -> Unit = {},
    onImageBarSwipeUpActionChange: (com.example.core.datastore.ImageBarSwipeUpAction) -> Unit = {},
    onSelectionBarSwipeUpActionChange: (com.example.core.datastore.SelectionBarSwipeUpAction) -> Unit = {},
    onBiometricUnlockEnabledChange: (Boolean) -> Unit = {},
    onRevokeBiometricUnlocks: () -> Unit = {},
    onFolderCollagePreviewsChange: (Boolean) -> Unit = {},
    onFolderCollageStyleChange: (FolderCollageStyle) -> Unit = {},
    onAnimatedVideoThumbnailsChange: (Boolean) -> Unit = {},
    onTranslucentQueueSheetsChange: (Boolean) -> Unit = {},
    onFollowGlobalThemeInPlayersChange: (Boolean) -> Unit = {},
    onPlayerSheetTransparencyChange: (Float) -> Unit = {},
    onAnimationSpeedChange: (Float) -> Unit = {},
    onKeepSystemStatusBarUntouchedChange: (Boolean) -> Unit = {},
    onShowHiddenChange: (Boolean) -> Unit,
    onAutoClearCacheChange: (Boolean) -> Unit = {},
    onClearCache: () -> Unit = {},
    onConfirmDeleteChange: (Boolean) -> Unit,
    onMoveToTrashChange: (Boolean) -> Unit,
    onVerifyChecksumChange: (Boolean) -> Unit,
    onClearPrivacyData: (Boolean) -> Unit,
    onMountSafFolder: () -> Unit,
    appUpdateState: AppUpdateUiState = AppUpdateUiState(),
    onAutoCheckUpdatesChange: (Boolean) -> Unit = {},
    onCheckForUpdatesNow: () -> Unit = {},
    onDownloadAndInstallUpdate: () -> Unit = {},
    onOpenReleasesInBrowser: () -> Unit = {},
    onFileOpenActionChange: (FileOpenAction) -> Unit = {},
    onStartupLocationModeChange: (StartupLocationMode) -> Unit = {},
    onCustomStartupFolderPathChange: (String) -> Unit = {},
    currentBrowsingPath: String? = null,
    onCategoryFolderViewModeChange: (CategoryFolderViewMode) -> Unit = {},
    onMusicPlayerSettingsChange: (((MusicPlayerCustomSettings) -> MusicPlayerCustomSettings) -> Unit)? = null,
    onThemePresetChange: (AppThemePreset) -> Unit = {},
    onAppIconChange: (AppIconOption) -> Unit = {},
    dictionaryStatus: DictionaryStatus = DictionaryStatus(),
    onDownloadOfflineDictionary: () -> Unit = {},
    onDeleteOfflineDictionary: () -> Unit = {},
    onPdfPageWiseZoomChange: (Boolean) -> Unit = {},
    shizukuState: com.example.core.shizuku.ShizukuState = com.example.core.shizuku.ShizukuState(),
    onRequestShizukuAccess: () -> Unit = {}
) {
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activePage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    var selectedThemeFilter by rememberSaveable { mutableStateOf<AppThemeCategory?>(null) }
    var privacyConfirmDialog by rememberSaveable { mutableStateOf<PrivacyConfirmationType?>(null) }
    var aboutExpanded by rememberSaveable { mutableStateOf(true) }

    // Hardware / gesture Back from any Settings sub-page returns to the Settings Hub
    BackHandler(enabled = activePage != null) {
        activePage = null
    }

    val normalizedQuery = searchQuery.trim().lowercase()
    val isSearching = normalizedQuery.isNotEmpty()
    fun matches(vararg keywords: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        return keywords.any { it.contains(normalizedQuery, ignoreCase = true) }
    }

    val openGitHubRepo: () -> Unit = {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(OPENFILE_GITHUB_REPO_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    val showAppearance = (activePage == SettingsPage.APPEARANCE || isSearching) &&
        matches(
            "appearance", "theme", "palette", "skin", "light", "dark", "amoled", "system",
            "dynamic", "material", "color", "status bar", "top bar", "animation", "speed",
            "icon", "app icon", "launcher", "logo", "badge", "cobalt", "aurora", "origami", "classic", "neon", "mono",
            "professional", "obsidian", "gold", "nordic", "frost", "emerald", "monochrome", "ink",
            "cute", "pastel", "cozy", "sakura", "blossom", "pink", "matcha", "latte", "lavender",
            "peach", "milk", "berry", "mochi", "cyber", "synth", "sunset", "ember"
        )

    val showDisplay = (activePage == SettingsPage.DISPLAY || isSearching) &&
        matches(
            "display", "layout", "view", "list", "grid", "thumbnail", "preview",
            "video", "audio", "resume", "card", "badge", "resolution", "folder", "collage",
            "scrapbook", "polaroid", "peeking", "animated", "epub", "docx",
            "gesture", "gestures", "swipe", "pull", "refresh", "dismiss", "properties", "selection"
        )

    val showPlayer = (activePage == SettingsPage.PLAYER || isSearching) &&
        matches(
            "music", "audio", "player", "studio", "vinyl", "album", "art", "circle", "marquee",
            "progress", "wave", "squiggle", "waveform", "equalizer", "neon", "lightsaber", "laser",
            "retro", "candy", "barberpole", "beads", "jelly", "gooey", "cat", "kawaii", "star",
            "comet", "heartbeat", "play button", "font", "theme", "preset", "visualizer", "swipe",
            "gesture", "sensitivity", "glass", "transparent", "transparency", "translucent", "sheet", "queue", "backdrop", "blur"
        )

    val showFiles = (activePage == SettingsPage.FILES || isSearching) &&
        matches(
            "file", "browser", "storage", "hidden", "trash", "delete", "confirm", "checksum",
            "sha", "verify", "saf", "shizuku", "obb", "data", "sd", "usb", "folder", "category", "open", "viewer",
            "external", "pdf", "zoom", "pgz", "page", "dictionary", "english", "ocr", "meaning", "offline",
            "nomedia", "media visibility", "cache"
        )

    val showPrivacy = (activePage == SettingsPage.PRIVACY || isSearching) &&
        matches("security", "privacy", "vault", "keystore", "credential", "password", "history", "recent", "purge", "clear", "encrypted")

    val showUpdatesAbout = (activePage == SettingsPage.UPDATES_ABOUT || isSearching) &&
        matches(
            "update", "version", "release", "github", "star", "like", "support", "apk", "download", "install", "auto", "check",
            "about", "openfile", "architecture", "media3", "ffmpeg", "engine", "license"
        )

    val hasAnyMatch = !isSearching || showAppearance || showDisplay || showPlayer || showFiles || showPrivacy || showUpdatesAbout

    val listState = rememberLazyListState()
    LaunchedEffect(searchQuery, activePage) {
        listState.scrollToItem(0)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("settings_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Top Header: Hub Header + Search Bar OR Focused Sub-Page Back Header
        if (activePage == null || isSearching) {
            item(key = "header_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsHeroStrip(
                        themeMode = settings.themeMode,
                        appThemePreset = settings.appThemePreset,
                        useDynamicColor = settings.useDynamicColor,
                        appUpdateState = appUpdateState,
                        onJumpToUpdates = {
                            searchQuery = ""
                            activePage = SettingsPage.UPDATES_ABOUT
                        }
                    )

                    // Floating Tonal Pill Search Bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Search settings, themes, vault, player...",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Clear search",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_search_input")
                    )
                }
            }
        } else {
            val currentPage = activePage!!
            item(key = "subpage_header_${currentPage.name}") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { activePage = null },
                            modifier = Modifier.testTag("settings_subpage_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Settings",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        SettingsIconBadge(
                            icon = currentPage.icon,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentPage.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = currentPage.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Settings Hub Page (when no sub-page is open and not searching)
        if (activePage == null && !isSearching) {
            item(key = "settings_hub_cards") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val hubEntries = listOf(
                            Triple(
                                SettingsPage.APPEARANCE,
                                MaterialTheme.colorScheme.primary,
                                "${settings.themeMode.name.lowercase().replaceFirstChar { it.uppercase() }} • ${settings.appThemePreset.label} • ${PlayerUiTuning.animationSpeedLabel(settings.animationSpeed)}"
                            ),
                            Triple(
                                SettingsPage.DISPLAY,
                                MaterialTheme.colorScheme.tertiary,
                                "${if (settings.defaultViewMode == ViewMode.GRID) "Grid" else "List"} • ${settings.folderCollageStyle.label}"
                            ),
                            Triple(
                                SettingsPage.PLAYER,
                                MaterialTheme.colorScheme.primary,
                                "${PlayerUiTuning.transparencyLabel(settings.translucentQueueSheets, settings.playerSheetTransparency)} • ${settings.musicPlayerSettings.progressBarStyle.label}"
                            ),
                            Triple(
                                SettingsPage.FILES,
                                MaterialTheme.colorScheme.secondary,
                                "${if (settings.moveToTrashByDefault) "Trash On" else "Direct Delete"} • ${if (settings.showHiddenFiles) "Hidden Shown" else "Hidden Off"}"
                            ),
                            Triple(
                                SettingsPage.PRIVACY,
                                MaterialTheme.colorScheme.error,
                                "$storedVaultSecretsCount encrypted credential(s) in Vault"
                            ),
                            Triple(
                                SettingsPage.UPDATES_ABOUT,
                                MaterialTheme.colorScheme.tertiary,
                                if (appUpdateState.updateAvailable) {
                                    "Update available: v${appUpdateState.latestRelease?.versionName.orEmpty()}"
                                } else {
                                    "v${appUpdateState.currentVersionName} • Support on GitHub"
                                }
                            )
                        )

                        hubEntries.forEachIndexed { idx, (page, tint, liveSummary) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { activePage = page }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("settings_hub_${page.name}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                SettingsIconBadge(icon = page.icon, tint = tint)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = page.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (page == SettingsPage.UPDATES_ABOUT && appUpdateState.updateAvailable) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer
                                            ) {
                                                Text(
                                                    text = "NEW",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = liveSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Open ${page.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (idx < hubEntries.lastIndex) {
                                SettingsCardDivider()
                            }
                        }
                    }
                }
            }

            item(key = "hub_github_support") {
                SupportGitHubStarCard(onOpenGitHub = openGitHubRepo)
            }
        }

        // Empty Search State
        if (!hasAnyMatch) {
            item(key = "empty_search") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Text(
                            text = "No matching settings",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "No preferences matched \"$searchQuery\". Try another keyword or reset your filters.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        FilledTonalButton(
                            onClick = {
                                searchQuery = ""
                                activePage = null
                            },
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Text("Clear Search")
                        }
                    }
                }
            }
        }

        // 2A. Page: Theme & Appearance
        if (showAppearance) {
            item(key = "appearance_section") {
                SettingsSectionBlock(
                    title = "Theme & Appearance",
                    subtitle = "Theme mode, color palettes, app icon, status bar & animation speed",
                    icon = SettingsPage.APPEARANCE.icon,
                    showHeader = isSearching
                ) {
                    // 4 Visual Mini-Chrome Theme Mode Cards
                    Text(
                        text = "Color Mode",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            ThemePreviewCard(
                                mode = mode,
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_chip_${mode.name}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    SettingsCardDivider()

                    // Dynamic App Icon Switcher & Visual Preview Gallery
                    AppIconPickerSection(
                        activeIcon = settings.appIcon,
                        onApplyIcon = onAppIconChange
                    )

                    SettingsCardDivider()

                    // App-Wide Theme Collection (Professional, Cute & Cozy, Vibrant & Studio)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "App Theme Palette",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Professional, cute pastel, and vibrant themes for the entire app",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Category filter row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val filterOptions = listOf<Pair<AppThemeCategory?, String>>(
                                null to "All (${AppThemePreset.entries.size})",
                                AppThemeCategory.PROFESSIONAL to "Professional",
                                AppThemeCategory.CUTE to "Cute & Cozy",
                                AppThemeCategory.EXPRESSIVE to "Vibrant"
                            )
                            filterOptions.forEach { (cat, title) ->
                                val isSel = selectedThemeFilter == cat
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    border = if (isSel) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedThemeFilter = cat }
                                        .testTag("app_theme_filter_${cat?.name ?: "ALL"}")
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        val visiblePresets = AppThemePreset.entries.filter {
                            selectedThemeFilter == null || it.category == selectedThemeFilter
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            visiblePresets.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { preset ->
                                        AppThemePresetCard(
                                            preset = preset,
                                            selected = !settings.useDynamicColor && settings.appThemePreset == preset,
                                            onClick = { onThemePresetChange(preset) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("app_theme_preset_${preset.name}")
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    SettingsCardDivider()

                    // Dynamic Color Switch
                    SettingsSwitchTile(
                        icon = Icons.Filled.AutoAwesome,
                        iconTint = MaterialTheme.colorScheme.tertiary,
                        title = "Dynamic Color (Material You)",
                        subtitle = "Override theme palette with your device wallpaper on Android 12+",
                        checked = settings.useDynamicColor,
                        onCheckedChange = onDynamicColorChange
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.Visibility,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = "Keep Device Status Bar Untouched",
                        subtitle = "Prevent player dynamic background and blur from affecting the phone/tablet top status bar (turn off for edge-to-edge blur)",
                        checked = settings.keepSystemStatusBarUntouched,
                        onCheckedChange = onKeepSystemStatusBarUntouchedChange
                    )

                    SettingsCardDivider()

                    // UI & Player Animation Speed Slider + Presets
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val currentAnimSpeed = PlayerUiTuning.clampAnimationSpeed(settings.animationSpeed)
                        val animLabel = PlayerUiTuning.animationSpeedLabel(currentAnimSpeed)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Animation Speed",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Controls smoothness and speed of Mini Player ↔ Full Player swipes and UI transitions",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = animLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Slider(
                            value = currentAnimSpeed,
                            onValueChange = { value ->
                                val snapped = if (value < 0.25f) 0.0f else ((value * 10f).toInt() / 10f)
                                onAnimationSpeedChange(snapped)
                            },
                            valueRange = PlayerUiTuning.MIN_ANIMATION_SPEED..PlayerUiTuning.MAX_ANIMATION_SPEED,
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                0.0f to "Off",
                                0.5f to "0.5x Smooth",
                                1.0f to "1.0x Normal",
                                1.5f to "1.5x Fast",
                                2.0f to "2.0x Snappy"
                            ).forEach { (presetSpeed, presetLabel) ->
                                val isPresetSelected = kotlin.math.abs(currentAnimSpeed - presetSpeed) < 0.08f
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isPresetSelected) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    border = BorderStroke(
                                        width = if (isPresetSelected) 1.25.dp else 1.dp,
                                        color = if (isPresetSelected) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        }
                                    ),
                                    modifier = Modifier.clickable {
                                        onAnimationSpeedChange(presetSpeed)
                                    }
                                ) {
                                    Text(
                                        text = presetLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPresetSelected) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2B. Page: Layout & Previews
        if (showDisplay) {
            item(key = "display_section") {
                SettingsSectionBlock(
                    title = "Layout & Previews",
                    subtitle = "Default view layout, thumbnails, video cards & folder collage styles",
                    icon = SettingsPage.DISPLAY.icon,
                    showHeader = isSearching
                ) {
                    // Default Layout Segmented Control
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(
                                icon = if (settings.defaultViewMode == ViewMode.GRID) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Default Directory Layout",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Choose how files appear when opening folders",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        SegmentedPillBar(
                            options = listOf(
                                Triple(ViewMode.LIST, "List View", Icons.AutoMirrored.Filled.ViewList),
                                Triple(ViewMode.GRID, "Grid View", Icons.Filled.GridView)
                            ),
                            selected = settings.defaultViewMode,
                            onSelect = onViewModeChange
                        )
                    }

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.Image,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = "Media Thumbnails",
                        subtitle = "Render previews for photos, videos, and APK icons",
                        checked = settings.showThumbnails,
                        onCheckedChange = onShowThumbnailsChange
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.Check,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Keep Thumbnails During Selection",
                        subtitle = "Keep image, video, audio & folder previews visible with a corner checkmark when multi-selecting",
                        checked = settings.preserveThumbnailsInSelection,
                        onCheckedChange = onPreserveThumbnailsInSelectionChange
                    )

                    SettingsCardDivider()

                    val isGridDefault = com.example.core.datastore.GridDisplayTuning.isDefault(settings.gridCellSizeDp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(
                            icon = Icons.Filled.ZoomIn,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Grid Zoom Size",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (isGridDefault) {
                                    "Default (${settings.gridCellSizeDp.toInt()} dp) • Pinch grid to resize"
                                } else {
                                    "Custom (${settings.gridCellSizeDp.toInt()} dp) • Saved globally"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = onResetGridCellSize,
                            enabled = !isGridDefault,
                            modifier = Modifier.testTag("settings_reset_grid_zoom")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset to Default")
                        }
                    }

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.PictureAsPdf,
                        iconTint = MaterialTheme.colorScheme.tertiary,
                        title = "Document Page Previews",
                        subtitle = "Render page-1 and cover thumbnails for PDFs, EPUBs, and DOCX files in list, grid, and folder collages",
                        checked = settings.pdfThumbnailsEnabled,
                        onCheckedChange = onPdfThumbnailsEnabledChange
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.PlayArrow,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Rich Media Cards",
                        subtitle = "Show resolution/megapixel badges, duration, resume bar, and quick menu on media grid cards",
                        checked = settings.richVideoCards,
                        onCheckedChange = onRichVideoCardsChange
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.AudioFile,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Audio Playback Resume & Progress",
                        subtitle = "Remember last playback position and show progress bar on audio cards",
                        checked = settings.audioResumeEnabled,
                        onCheckedChange = onAudioResumeEnabledChange
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.GridView,
                        iconTint = MaterialTheme.colorScheme.tertiary,
                        title = "4-Item Folder Collage Previews",
                        subtitle = "Show up to 4 photo, video, or cover-art previews inside folder grid tiles",
                        checked = settings.folderCollagePreviews,
                        onCheckedChange = onFolderCollagePreviewsChange
                    )

                    if (settings.folderCollagePreviews) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Folder Collage Style",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FolderCollageStyle.entries.forEach { style ->
                                    val selected = settings.folderCollageStyle == style
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onFolderCollageStyleChange(style) }
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            FolderStyleMiniPreview(
                                                style = style,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(64.dp)
                                            )
                                            Text(
                                                text = style.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.AutoAwesome,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = "Sequential Animated Video Thumbnails",
                        subtitle = "Animate visible video previews one-by-one from top to bottom (pauses while scrolling)",
                        checked = settings.animatedVideoThumbnails,
                        onCheckedChange = onAnimatedVideoThumbnailsChange
                    )
                }
            }

            item(key = "gestures_settings_section") {
                SettingsSectionBlock(
                    title = "Gestures",
                    subtitle = "Enable or disable swipe and pull gestures across the browser and viewers"
                ) {
                    SettingsSwitchTile(
                        icon = Icons.Filled.TouchApp,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Enable Gestures",
                        subtitle = "Master switch for pull-to-refresh, pinch-to-zoom, EPUB page swipes, and bar swipe shortcuts",
                        checked = settings.gesturesEnabled,
                        onCheckedChange = onGesturesEnabledChange,
                        switchTag = "toggle_enable_gestures"
                    )

                    SettingsCardDivider()

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (settings.gesturesEnabled) 1f else 0.58f)
                    ) {
                        SettingsSwitchTile(
                            icon = Icons.Filled.Refresh,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "Pull-to-Refresh in File Browser",
                            subtitle = "Pull down at the top of a folder list or grid to reload files",
                            checked = settings.pullToRefreshEnabled,
                            onCheckedChange = onPullToRefreshEnabledChange,
                            enabled = settings.gesturesEnabled
                        )

                        SettingsCardDivider()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Image Viewer: Swipe Down",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                com.example.core.datastore.ImageSwipeDownAction.entries.forEach { action ->
                                    FilterChip(
                                        enabled = settings.gesturesEnabled,
                                        selected = settings.imageSwipeDownAction == action,
                                        onClick = { onImageSwipeDownActionChange(action) },
                                        label = { Text(action.label) }
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Image & EPUB Floating Bar: Swipe Up",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                com.example.core.datastore.ImageBarSwipeUpAction.entries.forEach { action ->
                                    FilterChip(
                                        enabled = settings.gesturesEnabled,
                                        selected = settings.imageBarSwipeUpAction == action,
                                        onClick = { onImageBarSwipeUpActionChange(action) },
                                        label = { Text(action.label) }
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Selection Bar: Swipe Up",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                com.example.core.datastore.SelectionBarSwipeUpAction.entries.forEach { action ->
                                    FilterChip(
                                        enabled = settings.gesturesEnabled,
                                        selected = settings.selectionBarSwipeUpAction == action,
                                        onClick = { onSelectionBarSwipeUpActionChange(action) },
                                        label = { Text(action.label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2C. Page: Player Glass UI (paired with Music Studio below)
        if (showPlayer) {
            item(key = "player_glass_section") {
                SettingsSectionBlock(
                    title = "Player Glass & Transparency",
                    subtitle = "Apply glass transparency to Now Playing, Queue, Subtitles & player menus"
                ) {
                    SettingsSwitchTile(
                        icon = Icons.Filled.Palette,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = "Follow Global Theme in Media Players",
                        subtitle = "Match Audio & Video players and their sheets/menus to your Light/Dark app theme (Image Viewer stays dark)",
                        checked = settings.followGlobalThemeInPlayers,
                        onCheckedChange = onFollowGlobalThemeInPlayersChange
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.Tune,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Translucent Player Sheets & Menus",
                        subtitle = "Apply glass transparency to Now Playing, Queue, Subtitles, Tracks, Equalizer, and all Audio/Video player options",
                        checked = settings.translucentQueueSheets,
                        onCheckedChange = { enabled ->
                            onTranslucentQueueSheetsChange(enabled)
                            if (enabled && settings.playerSheetTransparency <= 0.01f) {
                                onPlayerSheetTransparencyChange(PlayerUiTuning.DEFAULT_TRANSPARENCY)
                            }
                        }
                    )

                    // Player Sheet & Menu Transparency Slider + Label Presets
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val effectiveTransparency = PlayerUiTuning.effectiveTransparency(
                            enabled = settings.translucentQueueSheets,
                            transparency = settings.playerSheetTransparency
                        )
                        val transparencyLabelText = PlayerUiTuning.transparencyLabel(
                            enabled = settings.translucentQueueSheets,
                            transparency = settings.playerSheetTransparency
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Player Sheet & Menu Transparency",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = transparencyLabelText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Slider(
                            value = effectiveTransparency,
                            onValueChange = { value ->
                                onPlayerSheetTransparencyChange(value)
                            },
                            valueRange = PlayerUiTuning.MIN_TRANSPARENCY..PlayerUiTuning.MAX_TRANSPARENCY,
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                0.0f to "Solid 0%",
                                0.22f to "Subtle 22%",
                                0.45f to "Frosted 45%",
                                0.70f to "Glass 70%"
                            ).forEach { (presetValue, presetLabel) ->
                                val isPresetSelected = kotlin.math.abs(effectiveTransparency - presetValue) < 0.05f
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isPresetSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    border = BorderStroke(
                                        width = if (isPresetSelected) 1.25.dp else 1.dp,
                                        color = if (isPresetSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        }
                                    ),
                                    modifier = Modifier.clickable {
                                        onPlayerSheetTransparencyChange(presetValue)
                                    }
                                ) {
                                    Text(
                                        text = presetLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isPresetSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.Subtitles,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Auto-Enable Embedded Subtitles",
                        subtitle = "Automatically display embedded video subtitles when playback starts",
                        checked = settings.autoEnableEmbeddedSubtitles,
                        onCheckedChange = onAutoEnableEmbeddedSubtitlesChange
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.ClosedCaption,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = "Remember Subtitle State",
                        subtitle = "Persist your last subtitle on/off choice and language across videos",
                        checked = settings.persistSubtitleState,
                        onCheckedChange = onPersistSubtitleStateChange
                    )
                }
            }
        }

        // 3. File Browser & Safety
        if (showFiles) {
            item(key = "files_section") {
                SettingsSectionBlock(
                    title = "File Browser & Safety",
                    subtitle = "File open behavior, trash protection, and external storage",
                    icon = Icons.Filled.Folder,
                    accentColor = MaterialTheme.colorScheme.secondary
                ) {
                    // Startup Location (Issue #19)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Startup Location",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StartupLocationMode.entries.forEach { mode ->
                            val isSelected = settings.startupLocationMode == mode
                            val dynamicSubtitle = when (mode) {
                                StartupLocationMode.LAST_OPENED_FOLDER -> {
                                    val saved = settings.lastOpenedFolderPath
                                    if (saved.isNotBlank()) "Last visited: $saved" else mode.description
                                }
                                StartupLocationMode.CUSTOM_FOLDER -> {
                                    val saved = settings.customStartupFolderPath
                                    if (saved.isNotBlank()) "Starts in: $saved" else mode.description
                                }
                                StartupLocationMode.HOME -> mode.description
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.25.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onStartupLocationModeChange(mode) }
                                    .testTag("setting_startup_location_${mode.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                        Text(
                                            text = dynamicSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }

                        if (settings.startupLocationMode == StartupLocationMode.CUSTOM_FOLDER) {
                            var customPathDraft by remember(settings.customStartupFolderPath) {
                                mutableStateOf(settings.customStartupFolderPath)
                            }
                            OutlinedTextField(
                                value = customPathDraft,
                                onValueChange = { customPathDraft = it },
                                label = { Text("Custom folder path") },
                                placeholder = { Text("/storage/emulated/0/Download") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!currentBrowsingPath.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            customPathDraft = currentBrowsingPath
                                            onCustomStartupFolderPathChange(currentBrowsingPath)
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Use Current Folder", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Button(
                                    onClick = { onCustomStartupFolderPathChange(customPathDraft.trim()) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Save Path")
                                }
                            }
                        }
                    }

                    SettingsCardDivider()

                    // File Open Behavior
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "When Tapping a File",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FileOpenAction.entries.forEach { action ->
                            val isSelected = settings.fileOpenAction == action
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.25.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onFileOpenActionChange(action) }
                                    .testTag("setting_file_action_${action.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = action.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                        Text(
                                            text = action.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsCardDivider()

                    // Category Grouping Mode
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Category Grouping",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Choose how Images, Videos, Audio, and Documents are grouped",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CategoryFolderViewMode.entries.forEach { mode ->
                                val isSelected = settings.categoryFolderViewMode == mode
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                    border = if (isSelected) null else BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onCategoryFolderViewModeChange(mode) }
                                        .testTag("category_mode_chip_${mode.name}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.Visibility,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Show Hidden Files",
                        subtitle = "Reveal dotfiles and hidden system folders (e.g. .nomedia)",
                        checked = settings.showHiddenFiles,
                        onCheckedChange = onShowHiddenChange,
                        switchTag = "settings_toggle_hidden"
                    )

                    SettingsCardDivider()

                    var showNoMediaManager by remember { mutableStateOf(false) }
                    SettingsActionTile(
                        icon = Icons.Filled.VisibilityOff,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = "Media Visibility (.nomedia)",
                        subtitle = "Manage folders hidden from gallery, music and video scanners",
                        onClick = { showNoMediaManager = true }
                    )
                    if (showNoMediaManager) {
                        MediaVisibilityManagerDialog(
                            rootPath = android.os.Environment.getExternalStorageDirectory().absolutePath,
                            onDismiss = { showNoMediaManager = false }
                        )
                    }

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.CleaningServices,
                        iconTint = MaterialTheme.colorScheme.tertiary,
                        title = "Auto-clear Cache on Exit",
                        subtitle = "Clear temporary files when the app exits; leftovers are removed on next launch",
                        checked = settings.autoClearCacheOnExit,
                        onCheckedChange = onAutoClearCacheChange
                    )

                    SettingsCardDivider()

                    SettingsActionTile(
                        icon = Icons.Filled.DeleteSweep,
                        iconTint = MaterialTheme.colorScheme.error,
                        title = "Clear Cache Now",
                        subtitle = "Delete all temporary files: previews, thumbnails, staged APKs and renders",
                        onClick = onClearCache
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.DeleteOutline,
                        iconTint = MaterialTheme.colorScheme.tertiary,
                        title = "Move to Trash by Default",
                        subtitle = "Soft-delete items into Recycle Bin before permanent removal",
                        checked = settings.moveToTrashByDefault,
                        onCheckedChange = onMoveToTrashChange,
                        switchTag = "settings_toggle_move_to_trash"
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.WarningAmber,
                        iconTint = MaterialTheme.colorScheme.error,
                        title = "Confirm Before Deleting",
                        subtitle = "Require confirmation prompt before erasing files or folders",
                        checked = settings.confirmBeforeDelete,
                        onCheckedChange = onConfirmDeleteChange
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.Fingerprint,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Biometric Unlock for .oflock",
                        subtitle = "Allow fingerprint or face unlock using Android Keystore (manual password always works)",
                        checked = settings.biometricUnlockEnabled,
                        onCheckedChange = onBiometricUnlockEnabledChange
                    )

                    SettingsCardDivider()

                    SettingsActionTile(
                        icon = Icons.Filled.KeyOff,
                        iconTint = MaterialTheme.colorScheme.error,
                        title = "Revoke Saved Biometric Unlocks",
                        subtitle = "Clear all Keystore-wrapped .oflock unlock bindings on this device",
                        onClick = onRevokeBiometricUnlocks
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.VerifiedUser,
                        iconTint = ApkGreen,
                        title = "Verify Transfer Checksums",
                        subtitle = "Validate SHA-256 integrity after copying or moving files",
                        checked = settings.verifyChecksumAfterTransfer,
                        onCheckedChange = onVerifyChecksumChange
                    )

                    SettingsCardDivider()

                    SettingsSwitchTile(
                        icon = Icons.Filled.ZoomIn,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "PDF Page Zoom (PGZ)",
                        subtitle = "ON: zoom each PDF page individually • OFF: zoom the entire PDF continuously",
                        checked = settings.pdfPageWiseZoom,
                        onCheckedChange = onPdfPageWiseZoomChange,
                        switchTag = "settings_toggle_pdf_pgz"
                    )

                    SettingsCardDivider()

                    // Offline English Dictionary section
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(
                                icon = Icons.AutoMirrored.Filled.MenuBook,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Offline English Dictionary",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (dictionaryStatus.isDownloaded) {
                                        "Installed • ${dictionaryStatus.wordCount} entries (${formatByteSize(dictionaryStatus.sizeBytes)})"
                                    } else {
                                        "Download once for instant offline word meanings in PDFs & documents"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (dictionaryStatus.isDownloaded && !dictionaryStatus.isDownloading) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onDeleteOfflineDictionary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_delete_dictionary_button")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Remove Dictionary")
                                }
                            }
                        } else {
                            OfflineDictionaryDownloadCard(
                                status = dictionaryStatus,
                                onDownloadClick = onDownloadOfflineDictionary,
                                modifier = Modifier.testTag("settings_download_dictionary_card")
                            )
                        }
                    }

                    SettingsCardDivider()

                    // Mount SAF Folder action row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onMountSafFolder)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(
                            icon = Icons.Filled.FolderOpen,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mount SD Card / USB Folder (SAF)",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Grant persistent Storage Access Framework read/write access",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SettingsCardDivider()

                    // Shizuku Privileged Access row (Android/data & Android/obb on Android 13+)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onRequestShizukuAccess)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(
                            icon = Icons.Filled.Shield,
                            tint = if (shizukuState.isReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Shizuku Access (Android/data & obb)",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = shizukuState.statusSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (shizukuState.isReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 4. Music Player Studio
        if (showPlayer && onMusicPlayerSettingsChange != null) {
            item(key = "music_studio_section") {
                MusicPlayerStudioSection(
                    musicSettings = settings.musicPlayerSettings,
                    onUpdate = onMusicPlayerSettingsChange,
                    defaultExpanded = activePage == SettingsPage.PLAYER || isSearching
                )
            }
        }

        // 5. Security & Privacy
        if (showPrivacy) {
            item(key = "security_section") {
                SettingsSectionBlock(
                    title = "Security & Privacy",
                    subtitle = "Hardware-backed Keystore encryption and browsing history",
                    icon = Icons.Filled.Security,
                    accentColor = MaterialTheme.colorScheme.primary
                ) {
                    // Keystore Vault Status Banner
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Key,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$storedVaultSecretsCount encrypted credential(s) in Vault",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "FTP, SFTP, and SMB credentials are sealed with Android Keystore AES-256-GCM",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 16.sp
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (storedVaultSecretsCount > 0) ApkGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = if (storedVaultSecretsCount > 0) ApkGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (storedVaultSecretsCount > 0) "Active" else "Empty",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (storedVaultSecretsCount > 0) ApkGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Privacy Action Buttons (Safe vs Destructive)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { privacyConfirmDialog = PrivacyConfirmationType.CLEAR_HISTORY },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear History", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Button(
                            onClick = { privacyConfirmDialog = PrivacyConfirmationType.PURGE_VAULT },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Purge Vault", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // 6. Updates, Support & About Page
        if (showUpdatesAbout) {
            item(key = "updates_section") {
                AppUpdatesSection(
                    settings = settings,
                    appUpdateState = appUpdateState,
                    onAutoCheckUpdatesChange = onAutoCheckUpdatesChange,
                    onCheckForUpdatesNow = onCheckForUpdatesNow,
                    onDownloadAndInstallUpdate = onDownloadAndInstallUpdate,
                    onOpenReleasesInBrowser = onOpenReleasesInBrowser
                )
            }

            item(key = "github_support_section") {
                SupportGitHubStarCard(onOpenGitHub = openGitHubRepo)
            }
        }

        // 7. About & Architecture Card (inside Updates & About page)
        if (showUpdatesAbout) {
            item(key = "about_section") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { aboutExpanded = !aboutExpanded }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(
                                icon = Icons.Filled.Info,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "About OpenFile",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "v${appUpdateState.currentVersionName} (Build ${appUpdateState.currentVersionCode}) • Offline-First File & Media Suite",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (aboutExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (aboutExpanded) "Collapse About" else "Expand About",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(
                            visible = aboutExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                AboutSpecRow("Media Engine", "AndroidX Media3 + FFmpeg Software Fallback + 5-Band Hardware DSP")
                                AboutSpecRow("File Search", "Parallel Recursive Directory Crawler with Highlighted Results")
                                AboutSpecRow("Network", "Local FTP Server, LAN Discovery, FTPS, SFTP, and SMBv2/v3")
                                AboutSpecRow("Encryption", "Android Keystore AES-256-GCM Credential Vault")
                            }
                        }
                    }
                }
            }
        }
    }

    // Privacy & Vault Confirmation Dialog
    privacyConfirmDialog?.let { confirmType ->
        val isPurge = confirmType == PrivacyConfirmationType.PURGE_VAULT
        AlertDialog(
            onDismissRequest = { privacyConfirmDialog = null },
            icon = {
                Icon(
                    imageVector = if (isPurge) Icons.Filled.WarningAmber else Icons.Filled.History,
                    contentDescription = null,
                    tint = if (isPurge) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = if (isPurge) "Purge Keystore Vault?" else "Clear Browsing History?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isPurge) {
                        "This permanently deletes all recent file history, search history, and all $storedVaultSecretsCount encrypted network credentials from Android Keystore. This cannot be undone."
                    } else {
                        "This clears your recent files list and search history while keeping your encrypted Keystore credentials intact."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        privacyConfirmDialog = null
                        onClearPrivacyData(isPurge)
                    },
                    colors = if (isPurge) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    }
                ) {
                    Text(if (isPurge) "Purge Everything" else "Clear Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { privacyConfirmDialog = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SupportGitHubStarCard(
    onOpenGitHub: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Support OpenFile on GitHub",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Enjoying OpenFile? Please support the app by giving it a star on GitHub — it's free, open source, and helps the project grow!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Button(
                onClick = onOpenGitHub,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_github_star_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.ThumbUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Like & Star on GitHub",
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = Color(0xFFFDE047),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsHeroStrip(
    themeMode: ThemeMode,
    appThemePreset: AppThemePreset,
    useDynamicColor: Boolean,
    appUpdateState: AppUpdateUiState,
    onJumpToUpdates: () -> Unit
) {
    val activeThemeLabel = when (themeMode) {
        ThemeMode.SYSTEM -> "Auto"
        ThemeMode.LIGHT -> "Light"
        ThemeMode.DARK -> "Dark"
        ThemeMode.AMOLED -> "AMOLED"
    }
    val activePaletteLabel = if (useDynamicColor) "Material You" else appThemePreset.label
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Preferences",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$activePaletteLabel • $activeThemeLabel • v${appUpdateState.currentVersionName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (appUpdateState.updateAvailable && appUpdateState.latestRelease != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ApkGreen.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, ApkGreen.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onJumpToUpdates)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = ApkGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "v${appUpdateState.latestRelease.versionName}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ApkGreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionBlock(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Filled.Tune,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    showHeader: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                content = content
            )
        }
    }
}

@Composable
private fun ThemePreviewCard(
    mode: ThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = when (mode) {
        ThemeMode.SYSTEM -> "System"
        ThemeMode.LIGHT -> "Light"
        ThemeMode.DARK -> "Dark"
        ThemeMode.AMOLED -> "AMOLED"
    }

    val previewBg = when (mode) {
        ThemeMode.SYSTEM -> Color(0xFF1F2937)
        ThemeMode.LIGHT -> Color(0xFFF6F7FB)
        ThemeMode.DARK -> Color(0xFF161820)
        ThemeMode.AMOLED -> Color(0xFF000000)
    }
    val previewCard = when (mode) {
        ThemeMode.SYSTEM -> Color(0xFFE5E7EB)
        ThemeMode.LIGHT -> Color(0xFFFFFFFF)
        ThemeMode.DARK -> Color(0xFF232735)
        ThemeMode.AMOLED -> Color(0xFF121318)
    }
    val previewAccent = when (mode) {
        ThemeMode.SYSTEM -> Color(0xFF60A5FA)
        ThemeMode.LIGHT -> Color(0xFF2563EB)
        ThemeMode.DARK -> Color(0xFF818CF8)
        ThemeMode.AMOLED -> Color(0xFFA78BFA)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Miniature UI Chrome Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(previewBg)
                    .border(
                        width = 0.75.dp,
                        color = Color.Gray.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(10.dp)
                    )
            ) {
                if (mode == ThemeMode.SYSTEM) {
                    // Split light/dark preview for System mode
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(0.5f)
                            .align(Alignment.CenterStart)
                            .background(Color(0xFFF3F4F6))
                    )
                }
                // Mini card bars
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(previewAccent)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(previewCard)
                        )
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(previewAccent.copy(alpha = 0.85f))
                        )
                    }
                }
                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(14.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun <T> SegmentedPillBar(
    options: List<Triple<T, String, ImageVector>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (value, label, icon) ->
                val isSelected = value == selected
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(value) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.13f),
        modifier = modifier.size(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun SettingsSwitchTile(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String? = null,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconBadge(icon = icon, tint = iconTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = if (switchTag != null) Modifier.testTag(switchTag) else Modifier
        )
    }
}

@Composable
private fun SettingsActionTile(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconBadge(icon = icon, tint = iconTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Lists folders containing a `.nomedia` marker and lets the user remove it, so the
 * folder's media becomes visible to Android's media scanners again.
 */
@Composable
private fun MediaVisibilityManagerDialog(
    rootPath: String,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(true) }
    var hiddenFolders by remember { mutableStateOf<List<String>>(emptyList()) }
    var refreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(refreshKey) {
        scanning = true
        hiddenFolders = withContext(Dispatchers.IO) {
            MediaVisibilityEngine.findHiddenFolders(File(rootPath))
                .map { it.absolutePath }
                .sorted()
        }
        scanning = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        title = { Text("Media Visibility (.nomedia)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Folders containing a .nomedia marker are skipped by gallery, music and video apps on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                when {
                    scanning -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Scanning storage…", style = MaterialTheme.typography.bodySmall)
                    }
                    hiddenFolders.isEmpty() -> Text(
                        "No hidden folders found.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    else -> LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(hiddenFolders, key = { it }) { path ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = File(path).name.ifBlank { path },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = path,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            MediaVisibilityEngine.showInMediaScanners(File(path))
                                        }
                                        refreshKey++
                                    }
                                }) { Text("Show") }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun SettingsCardDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MusicPlayerStudioSection(
    musicSettings: MusicPlayerCustomSettings,
    onUpdate: ((MusicPlayerCustomSettings) -> MusicPlayerCustomSettings) -> Unit,
    defaultExpanded: Boolean
) {
    var expanded by rememberSaveable(defaultExpanded) { mutableStateOf(defaultExpanded) }
    val activeAccent = Color(musicSettings.playerTheme.accentColor)
    val summaryMode = if (musicSettings.isVinylMode) "Spinning Vinyl" else "Artwork Card"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_music_player_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = activeAccent.copy(alpha = 0.16f),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Audiotrack,
                        contentDescription = null,
                        tint = activeAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column {
                Text(
                    text = "Music Player Studio",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Customize player stage, vinyl turntable, progress bar, and typography",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                width = 1.dp,
                color = if (expanded) activeAccent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Expandable Studio Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("settings_music_studio_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Live Color Swatch Pill
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(musicSettings.playerTheme.backgroundStart),
                                        activeAccent
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (musicSettings.isVinylMode) Icons.Filled.Album else Icons.Filled.Audiotrack,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Player Appearance & Controls",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$summaryMode • ${musicSettings.playerTheme.label} • ${musicSettings.progressBarStyle.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (expanded) "Collapse Studio" else "Expand Studio",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                        // Live Interactive Miniature Player Preview
                        LiveMiniPlayerStudioPreview(musicSettings = musicSettings)

                        // Group 1: Display Mode & Artwork Shape
                        StudioSubGroup(title = "STAGE & ARTWORK") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StudioOptionTile(
                                    label = "Artwork Card",
                                    icon = Icons.Filled.Image,
                                    selected = !musicSettings.isVinylMode,
                                    accent = activeAccent,
                                    onClick = { onUpdate { it.copy(isVinylMode = false) } },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("view_mode_card_chip")
                                )
                                StudioOptionTile(
                                    label = "Spinning Vinyl",
                                    icon = Icons.Filled.Album,
                                    selected = musicSettings.isVinylMode,
                                    accent = activeAccent,
                                    onClick = { onUpdate { it.copy(isVinylMode = true) } },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("view_mode_vinyl_chip")
                                )
                            }

                            if (!musicSettings.isVinylMode) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StudioOptionTile(
                                        label = "Rounded",
                                        icon = null,
                                        selected = !musicSettings.isAlbumArtCircle,
                                        accent = activeAccent,
                                        onClick = { onUpdate { it.copy(isAlbumArtCircle = false) } },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("art_shape_rounded_chip")
                                    )
                                    StudioOptionTile(
                                        label = "Normal Circle",
                                        icon = null,
                                        selected = musicSettings.isAlbumArtCircle,
                                        accent = activeAccent,
                                        onClick = { onUpdate { it.copy(isAlbumArtCircle = true) } },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("art_shape_circle_chip")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "3-Deck CoverFlow Carousel",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Angled neighbor covers with center reflection & queue clamping",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = musicSettings.coverFlowEnabled,
                                        onCheckedChange = { enabled ->
                                            onUpdate { it.copy(coverFlowEnabled = enabled) }
                                        }
                                    )
                                }

                                if (!musicSettings.isAlbumArtCircle) {
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Corner Radius", style = MaterialTheme.typography.labelMedium)
                                            Text(
                                                "${musicSettings.albumArtCornerRadiusDp} dp",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = activeAccent
                                            )
                                        }
                                        Slider(
                                            value = musicSettings.albumArtCornerRadiusDp.toFloat(),
                                            onValueChange = { value ->
                                                onUpdate { it.copy(albumArtCornerRadiusDp = value.toInt()) }
                                            },
                                            valueRange = 0f..48f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = activeAccent,
                                                activeTrackColor = activeAccent
                                            ),
                                            modifier = Modifier.testTag("art_radius_slider")
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Rotate Normal Circle", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text(
                                                "Full album cover in a circle — optionally spin while playing",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = musicSettings.rotateIfCircle,
                                            onCheckedChange = { checked -> onUpdate { it.copy(rotateIfCircle = checked) } },
                                            modifier = Modifier.testTag("toggle_rotate_circle")
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Audio Visualizer Pill", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "Show non-rotating equalizer bars cleanly beneath the artwork",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = musicSettings.showVisualizerPill,
                                    onCheckedChange = { checked -> onUpdate { it.copy(showVisualizerPill = checked) } },
                                    modifier = Modifier.testTag("toggle_visualizer_pill")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Scrolling Title Marquee", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "Smoothly scroll long song titles horizontally",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = musicSettings.songTitleMarquee,
                                    onCheckedChange = { checked -> onUpdate { it.copy(songTitleMarquee = checked) } },
                                    modifier = Modifier.testTag("toggle_marquee_title")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Blurred Cover Backdrop & Dynamic Colors", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "Softly blur track artwork behind Now Playing and tint buttons from the cover",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = musicSettings.blurredCoverBackdrop,
                                    onCheckedChange = { checked -> onUpdate { it.copy(blurredCoverBackdrop = checked) } },
                                    modifier = Modifier.testTag("toggle_blurred_cover_backdrop")
                                )
                            }
                        }

                        // Group 2: Progress Bar & Play Button
                        StudioSubGroup(title = "PROGRESS BAR & TRANSPORT") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProgressBarPreset.entries.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { preset ->
                                            val isSelected = musicSettings.progressBarStyle == preset
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isSelected) activeAccent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) activeAccent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { onUpdate { it.copy(progressBarStyle = preset) } }
                                                    .testTag("progress_style_${preset.name}")
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(Color(0xFF141620))
                                                            .padding(horizontal = 4.dp, vertical = 4.dp)
                                                    ) {
                                                        MiniProgressBarPreview(
                                                            preset = preset,
                                                            accent = activeAccent,
                                                            height = 24.dp
                                                        )
                                                    }
                                                    Text(
                                                        text = preset.label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isSelected) activeAccent else MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        if (pair.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PlayButtonShape.entries.forEach { shape ->
                                    StudioOptionTile(
                                        label = shape.label,
                                        icon = Icons.Filled.PlayArrow,
                                        selected = musicSettings.playButtonShape == shape,
                                        accent = activeAccent,
                                        onClick = { onUpdate { it.copy(playButtonShape = shape) } },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("play_button_shape_${shape.name}")
                                    )
                                }
                            }

                            if (musicSettings.playButtonShape == PlayButtonShape.ROUNDED) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Play Button Radius", style = MaterialTheme.typography.labelMedium)
                                        Text(
                                            "${musicSettings.playButtonCornerRadiusDp} dp",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = activeAccent
                                        )
                                    }
                                    Slider(
                                        value = musicSettings.playButtonCornerRadiusDp.toFloat(),
                                        onValueChange = { value ->
                                            onUpdate { it.copy(playButtonCornerRadiusDp = value.toInt()) }
                                        },
                                        valueRange = 6f..34f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = activeAccent,
                                            activeTrackColor = activeAccent
                                        ),
                                        modifier = Modifier.testTag("play_button_radius_slider")
                                    )
                                }
                            }
                        }

                        // Group 3: Theme Palette & Typography
                        StudioSubGroup(title = "THEME PALETTE & TYPOGRAPHY") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PlayerThemePreset.entries.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { preset ->
                                            val isSelected = musicSettings.playerTheme == preset
                                            val presetAccent = Color(preset.accentColor)
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isSelected) presetAccent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) presetAccent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { onUpdate { it.copy(playerTheme = preset) } }
                                                    .testTag("theme_preset_${preset.name}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                Brush.linearGradient(
                                                                    listOf(Color(preset.backgroundStart), presetAccent)
                                                                )
                                                            )
                                                            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                                    )
                                                    Text(
                                                        text = preset.label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Check,
                                                            contentDescription = null,
                                                            tint = presetAccent,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PlayerFontStyle.entries.forEach { fontStyle ->
                                    val isSelected = musicSettings.fontStyle == fontStyle
                                    val ff = when (fontStyle) {
                                        PlayerFontStyle.DEFAULT -> FontFamily.Default
                                        PlayerFontStyle.MONOSPACE -> FontFamily.Monospace
                                        PlayerFontStyle.SERIF -> FontFamily.Serif
                                        PlayerFontStyle.CURSIVE -> FontFamily.Cursive
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) activeAccent else MaterialTheme.colorScheme.surfaceContainer,
                                        border = if (isSelected) null else BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onUpdate { it.copy(fontStyle = fontStyle) } }
                                            .testTag("font_style_${fontStyle.name}")
                                    ) {
                                        Text(
                                            text = fontStyle.label,
                                            fontFamily = ff,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                if (activeAccent.luminance() > 0.45f) Color(0xFF0F172A) else Color.White
                                            } else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PlayerFontSize.entries.forEach { size ->
                                    val isSelected = musicSettings.fontSize == size
                                    StudioOptionTile(
                                        label = size.label,
                                        icon = null,
                                        selected = isSelected,
                                        accent = activeAccent,
                                        onClick = { onUpdate { it.copy(fontSize = size) } },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("font_size_${size.name}")
                                    )
                                }
                            }
                        }

                        // Group 4: Swipe Gestures & Sensitivity
                        StudioSubGroup(title = "SWIPE GESTURES & SENSITIVITY") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Enable Swipe Controls", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "Control Mini Player and Full Player with directional swipes",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = musicSettings.swipeGesturesEnabled,
                                    onCheckedChange = { checked -> onUpdate { it.copy(swipeGesturesEnabled = checked) } },
                                    modifier = Modifier.testTag("toggle_swipe_gestures")
                                )
                            }

                            if (musicSettings.swipeGesturesEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Up / Down Swipes", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            "Full: Down minimizes, Up opens Queue • Mini: Up or Down expands",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = musicSettings.swipeVerticalEnabled,
                                        onCheckedChange = { checked -> onUpdate { it.copy(swipeVerticalEnabled = checked) } },
                                        modifier = Modifier.testTag("toggle_swipe_vertical")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Left / Right Swipes", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            "Swipe left for Next song and right for Previous in Mini & Full players",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = musicSettings.swipeHorizontalEnabled,
                                        onCheckedChange = { checked -> onUpdate { it.copy(swipeHorizontalEnabled = checked) } },
                                        modifier = Modifier.testTag("toggle_swipe_horizontal")
                                    )
                                }

                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Up / Down Sensitivity", style = MaterialTheme.typography.labelMedium)
                                        Text(
                                            "${(musicSettings.verticalSwipeSensitivity * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = activeAccent
                                        )
                                    }
                                    Slider(
                                        value = musicSettings.verticalSwipeSensitivity,
                                        onValueChange = { v ->
                                            onUpdate { it.copy(verticalSwipeSensitivity = v.coerceIn(0.1f, 1.0f)) }
                                        },
                                        valueRange = 0.1f..1.0f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = activeAccent,
                                            activeTrackColor = activeAccent
                                        ),
                                        modifier = Modifier.testTag("slider_vertical_swipe_sensitivity")
                                    )
                                }

                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Left / Right Sensitivity", style = MaterialTheme.typography.labelMedium)
                                        Text(
                                            "${(musicSettings.horizontalSwipeSensitivity * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = activeAccent
                                        )
                                    }
                                    Slider(
                                        value = musicSettings.horizontalSwipeSensitivity,
                                        onValueChange = { v ->
                                            onUpdate { it.copy(horizontalSwipeSensitivity = v.coerceIn(0.1f, 1.0f)) }
                                        },
                                        valueRange = 0.1f..1.0f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = activeAccent,
                                            activeTrackColor = activeAccent
                                        ),
                                        modifier = Modifier.testTag("slider_horizontal_swipe_sensitivity")
                                    )
                                }
                            }
                        }

                        // Reset Music Studio Defaults
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { onUpdate { MusicPlayerCustomSettings() } }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reset Studio Defaults")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveMiniPlayerStudioPreview(musicSettings: MusicPlayerCustomSettings) {
    val preset = musicSettings.playerTheme
    val accent = Color(preset.accentColor)
    val fontFamily = when (musicSettings.fontStyle) {
        PlayerFontStyle.DEFAULT -> FontFamily.Default
        PlayerFontStyle.MONOSPACE -> FontFamily.Monospace
        PlayerFontStyle.SERIF -> FontFamily.Serif
        PlayerFontStyle.CURSIVE -> FontFamily.Cursive
    }
    val infiniteTransition = rememberInfiniteTransition(label = "settings_vinyl")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "settings_vinyl_angle"
    )
    val shouldSpin = musicSettings.isVinylMode || (musicSettings.isAlbumArtCircle && musicSettings.rotateIfCircle)
    val artShape = when {
        musicSettings.isVinylMode || musicSettings.isAlbumArtCircle -> CircleShape
        else -> RoundedCornerShape(musicSettings.albumArtCornerRadiusDp.coerceAtMost(30).dp)
    }
    val playBtnShape = if (musicSettings.playButtonShape == PlayButtonShape.CIRCLE) {
        CircleShape
    } else {
        RoundedCornerShape(musicSettings.playButtonCornerRadiusDp.coerceAtMost(22).dp)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(preset.backgroundStart), Color(preset.backgroundEnd))
                )
            )
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Miniature Album Art or Vinyl Disc
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .graphicsLayer { rotationZ = if (shouldSpin) spinAngle else 0f }
                        .clip(artShape)
                        .background(if (musicSettings.isVinylMode) Color(0xFF14151B) else Color(preset.cardSurface))
                        .border(
                            width = 1.5.dp,
                            color = accent.copy(alpha = 0.55f),
                            shape = artShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (musicSettings.isVinylMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize(0.84f)
                                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Audiotrack,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE STUDIO PREVIEW",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontSize = 9.sp),
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val titleMod = if (musicSettings.songTitleMarquee) {
                        Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    Text(
                        text = "Midnight Echoes — OpenFile Studio Mastering",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = fontFamily,
                            fontSize = (14.5f * musicSettings.fontSize.scaleFactor).sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = titleMod
                    )
                    Text(
                        text = "FLAC • 96 kHz • Studio DSP",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = fontFamily),
                        color = Color(0xFFA7AEC2),
                        maxLines = 1
                    )
                }

                // Miniature Play Button matching selected shape
                Surface(
                    shape = playBtnShape,
                    color = Color.White,
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF0F172A),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Live Animated Progress Bar Preview
            MiniProgressBarPreview(
                preset = musicSettings.progressBarStyle,
                accent = accent,
                height = 28.dp
            )
        }
    }
}

@Composable
private fun AppThemePresetCard(
    preset: AppThemePreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = Color(preset.previewPrimary)
    val secondary = Color(preset.previewSecondary)
    val lightBg = Color(preset.previewSurfaceLight)
    val darkBg = Color(preset.previewSurfaceDark)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.75.dp else 1.dp,
            color = if (selected) primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Split Light / Dark miniature UI chrome preview strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(lightBg)
                        .padding(6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(primary)
                        )
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(secondary)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(darkBg)
                        .padding(6.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Brush.horizontalGradient(listOf(primary, secondary)))
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = preset.tagline,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Selected",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioSubGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

@Composable
private fun StudioOptionTile(
    label: String,
    icon: ImageVector?,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AppUpdatesSection(
    settings: AppSettingsState,
    appUpdateState: AppUpdateUiState,
    onAutoCheckUpdatesChange: (Boolean) -> Unit,
    onCheckForUpdatesNow: () -> Unit,
    onDownloadAndInstallUpdate: () -> Unit,
    onOpenReleasesInBrowser: () -> Unit
) {
    SettingsSectionBlock(
        title = "App Updates",
        subtitle = "Direct GitHub Releases updater with in-app APK verification",
        icon = Icons.Filled.SystemUpdate,
        accentColor = ApkGreen,
        modifier = Modifier.testTag("settings_app_updates_card")
    ) {
        // Version & Status Summary Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Installed: v${appUpdateState.currentVersionName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Build ${appUpdateState.currentVersionCode}" +
                        (appUpdateState.statusMessage?.let { " • $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val badgeColor = if (appUpdateState.updateAvailable) ApkGreen else MaterialTheme.colorScheme.primary
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = badgeColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = if (appUpdateState.updateAvailable) "Update Ready" else "Up to Date",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        // Available Release Banner
        val latest = appUpdateState.latestRelease
        if (appUpdateState.updateAvailable && latest != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ApkGreen.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, ApkGreen.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = latest.releaseTitle.ifBlank { "OpenFile v${latest.versionName}" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (latest.apkSizeBytes > 0L) {
                            Text(
                                text = formatByteSize(latest.apkSizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (latest.changelog.isNotBlank()) {
                        Text(
                            text = latest.changelog,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (appUpdateState.isDownloading) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { appUpdateState.downloadProgressFraction.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = ApkGreen
                            )
                            Text(
                                text = "Downloading ${(appUpdateState.downloadProgressFraction * 100).toInt()}% (${formatByteSize(appUpdateState.downloadedBytes)} / ${formatByteSize(appUpdateState.totalBytes)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = onDownloadAndInstallUpdate,
                        enabled = !appUpdateState.isDownloading,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ApkGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_download_install_update_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                appUpdateState.isDownloading -> "Downloading Update..."
                                appUpdateState.downloadedApkFile != null -> "Install v${latest.versionName}"
                                else -> "Download & Install v${latest.versionName}"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (!appUpdateState.errorMessage.isNullOrBlank()) {
            Text(
                text = appUpdateState.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Check Now + GitHub Releases Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onCheckForUpdatesNow,
                enabled = !appUpdateState.isChecking && !appUpdateState.isDownloading,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_check_updates_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (appUpdateState.isChecking) "Checking..." else "Check Now")
            }

            OutlinedButton(
                onClick = onOpenReleasesInBrowser,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_open_github_releases_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Releases")
            }
        }

        SettingsCardDivider()

        SettingsSwitchTile(
            icon = Icons.Filled.Refresh,
            iconTint = ApkGreen,
            title = "Auto-Check on Launch",
            subtitle = "Periodically check GitHub Releases for newer builds",
            checked = settings.autoCheckUpdates,
            onCheckedChange = onAutoCheckUpdatesChange,
            switchTag = "settings_toggle_auto_update"
        )
    }
}

@Composable
private fun AboutSpecRow(
    label: String,
    value: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
