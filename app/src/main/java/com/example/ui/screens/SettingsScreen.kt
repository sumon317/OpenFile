package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.example.core.datastore.AppSettingsState
import com.example.core.datastore.CategoryFolderViewMode
import com.example.core.datastore.FileOpenAction
import com.example.core.datastore.MusicPlayerCustomSettings
import com.example.core.datastore.PlayButtonShape
import com.example.core.datastore.PlayerFontSize
import com.example.core.datastore.PlayerFontStyle
import com.example.core.datastore.PlayerThemePreset
import com.example.core.datastore.ProgressBarPreset
import com.example.core.model.ViewMode
import com.example.core.model.formatByteSize
import com.example.core.update.AppUpdateUiState
import com.example.ui.theme.ApkGreen
import com.example.ui.theme.ThemeMode

private enum class SettingsCategory(val label: String) {
    ALL("All"),
    APPEARANCE("Appearance"),
    FILES("Files & Browser"),
    MUSIC("Music Studio"),
    PRIVACY("Security"),
    UPDATES("Updates")
}

private enum class PrivacyConfirmationType {
    CLEAR_HISTORY,
    PURGE_VAULT
}

/**
 * Modern Material 3 Settings Screen covering Appearance, Music Player Studio customization,
 * File Browser & Transfer preferences, Keystore Security & Privacy, App Updates, and About.
 */
@Composable
fun SettingsScreen(
    settings: AppSettingsState,
    storedVaultSecretsCount: Int,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onViewModeChange: (ViewMode) -> Unit,
    onShowThumbnailsChange: (Boolean) -> Unit,
    onShowHiddenChange: (Boolean) -> Unit,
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
    onCategoryFolderViewModeChange: (CategoryFolderViewMode) -> Unit = {},
    onMusicPlayerSettingsChange: ((MusicPlayerCustomSettings) -> MusicPlayerCustomSettings) -> Unit = {}
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(SettingsCategory.ALL) }
    var musicStudioExpanded by rememberSaveable { mutableStateOf(false) }
    var architectureExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingPrivacyConfirmation by rememberSaveable { mutableStateOf<PrivacyConfirmationType?>(null) }

    val normalizedQuery = searchQuery.trim().lowercase()
    fun matchesSection(category: SettingsCategory, vararg keywords: String): Boolean {
        val catMatch = selectedCategory == SettingsCategory.ALL || selectedCategory == category
        if (normalizedQuery.isBlank()) return catMatch
        return keywords.any { it.contains(normalizedQuery, ignoreCase = true) }
    }

    val showAppearance = matchesSection(
        SettingsCategory.APPEARANCE,
        "appearance", "theme", "light", "dark", "amoled", "system", "dynamic", "material", "color", "grid", "list", "thumbnail", "view"
    )
    val showMusicStudio = matchesSection(
        SettingsCategory.MUSIC,
        "music", "audio", "player", "studio", "vinyl", "disc", "album", "art", "radius", "marquee", "progress", "play", "font", "theme", "preset"
    )
    val showFiles = matchesSection(
        SettingsCategory.FILES,
        "file", "browser", "open", "built-in", "external", "ask", "category", "folder", "hidden", "dotfile", "delete", "confirm", "trash", "recycle", "checksum", "sha", "transfer", "saf", "mount", "storage"
    )
    val showSecurity = matchesSection(
        SettingsCategory.PRIVACY,
        "security", "privacy", "vault", "keystore", "aes", "secret", "password", "search", "recent", "history", "clear", "purge"
    )
    val showUpdates = matchesSection(
        SettingsCategory.UPDATES,
        "update", "github", "release", "version", "download", "install", "check", "about", "architecture"
    )

    val isSearchingMusic = normalizedQuery.isNotBlank() && showMusicStudio

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen")
    ) {
        // Hero Summary + Search & Quick Category Chips
        item(key = "settings_header") {
            SettingsHeaderAndFilter(
                appUpdateState = appUpdateState,
                themeMode = settings.themeMode,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                selectedCategory = selectedCategory,
                onSelectCategory = { selectedCategory = it }
            )
        }

        // Empty Search State
        if (!showAppearance && !showMusicStudio && !showFiles && !showSecurity && !showUpdates) {
            item(key = "settings_empty_search") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No matching settings",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Try searching for \"theme\", \"trash\", \"hidden\", \"vinyl\", or \"updates\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        TextButton(onClick = { searchQuery = "" }) {
                            Text("Clear Search")
                        }
                    }
                }
            }
        }

        // 1. Appearance & Layout
        if (showAppearance) {
            item(key = "settings_appearance") {
                SettingsSectionBlock(
                    title = "Appearance & Display",
                    subtitle = "Theme palette, layout density, and visual previews"
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = "Theme Palette",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ThemeModeSelectorRow(
                            selectedMode = settings.themeMode,
                            onSelectMode = onThemeModeChange
                        )
                    }
                    SettingsGroupDivider()
                    SettingsSwitchRow(
                        icon = Icons.Filled.Palette,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Dynamic Colors (Material You)",
                        subtitle = "Adapt surfaces and accents to your Android 12+ wallpaper",
                        checked = settings.useDynamicColor,
                        onCheckedChange = onDynamicColorChange
                    )
                    SettingsGroupDivider()
                    SettingsSwitchRow(
                        icon = Icons.Filled.GridView,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = "Default Grid View",
                        subtitle = if (settings.defaultViewMode == ViewMode.GRID) "Folders & files open in a multi-column grid" else "Folders & files open in a detailed list",
                        checked = settings.defaultViewMode == ViewMode.GRID,
                        onCheckedChange = { onViewModeChange(if (it) ViewMode.GRID else ViewMode.LIST) }
                    )
                    SettingsGroupDivider()
                    SettingsSwitchRow(
                        icon = Icons.Filled.Image,
                        iconTint = MaterialTheme.colorScheme.tertiary,
                        title = "Show Media Thumbnails",
                        subtitle = "Generate crisp previews for images and videos while browsing",
                        checked = settings.showThumbnails,
                        onCheckedChange = onShowThumbnailsChange
                    )
                }
            }
        }

        // 2. Music Player Studio Customization
        if (showMusicStudio) {
            item(key = "settings_music_studio") {
                MusicStudioSectionCard(
                    music = settings.musicPlayerSettings,
                    expanded = musicStudioExpanded || isSearchingMusic || selectedCategory == SettingsCategory.MUSIC,
                    onToggleExpanded = { musicStudioExpanded = !musicStudioExpanded },
                    onMusicPlayerSettingsChange = onMusicPlayerSettingsChange
                )
            }
        }

        // 3. Files, Browser & Transfer Engine
        if (showFiles) {
            item(key = "settings_files") {
                SettingsSectionBlock(
                    title = "Files, Browser & Transfers",
                    subtitle = "Opening defaults, category views, recycle bin & storage access"
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Default File Opening Behavior",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FileOpenAction.entries.forEach { action ->
                            val isSelected = settings.fileOpenAction == action
                            Surface(
                                onClick = { onFileOpenActionChange(action) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f)
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                                } else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { onFileOpenActionChange(action) },
                                        modifier = Modifier.testTag("setting_file_action_${action.name}")
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = action.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = action.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsGroupDivider()

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Category Tiles Grouping",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Choose how Songs, Photos, Videos, and Documents categories organize items",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CategoryFolderViewMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.categoryFolderViewMode == mode,
                                    onClick = { onCategoryFolderViewModeChange(mode) },
                                    label = { Text(mode.label) },
                                    leadingIcon = {
                                        Icon(
                                            if (mode == CategoryFolderViewMode.ALL_FILES) {
                                                Icons.AutoMirrored.Filled.ViewList
                                            } else {
                                                Icons.Filled.Folder
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("category_mode_chip_${mode.name}")
                                )
                            }
                        }
                    }

                    SettingsGroupDivider()

                    SettingsSwitchRow(
                        icon = Icons.Filled.Visibility,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Show Hidden Files (Dotfiles)",
                        subtitle = "Reveal files and folders whose names begin with a dot",
                        checked = settings.showHiddenFiles,
                        onCheckedChange = onShowHiddenChange,
                        testTag = "settings_toggle_hidden"
                    )
                    SettingsGroupDivider()
                    SettingsSwitchRow(
                        icon = Icons.Filled.WarningAmber,
                        iconTint = Color(0xFFF59E0B),
                        title = "Confirm Before Deleting",
                        subtitle = "Prompt for confirmation before deleting or trashing selected files",
                        checked = settings.confirmBeforeDelete,
                        onCheckedChange = onConfirmDeleteChange
                    )
                    SettingsGroupDivider()
                    SettingsSwitchRow(
                        icon = Icons.Filled.DeleteOutline,
                        iconTint = if (settings.moveToTrashByDefault) ApkGreen else MaterialTheme.colorScheme.error,
                        title = "Move Deleted Files to Recycle Bin",
                        subtitle = if (settings.moveToTrashByDefault) {
                            "Deleted items can be restored later from Trash"
                        } else {
                            "Recycle Bin bypassed — files are deleted permanently right away"
                        },
                        checked = settings.moveToTrashByDefault,
                        onCheckedChange = onMoveToTrashChange,
                        testTag = "settings_toggle_move_to_trash"
                    )
                    SettingsGroupDivider()
                    SettingsSwitchRow(
                        icon = Icons.Filled.VerifiedUser,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = "Verify SHA-256 After Copy/Move",
                        subtitle = "Compute cryptographic digest to validate transfer integrity",
                        checked = settings.verifyChecksumAfterTransfer,
                        onCheckedChange = onVerifyChecksumChange
                    )
                    SettingsGroupDivider()
                    SettingsActionRow(
                        icon = Icons.Filled.FolderOpen,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Mount SAF External Folder",
                        subtitle = "Grant persistent Storage Access Framework permission for SD cards or USB drives",
                        onClick = onMountSafFolder
                    )
                }
            }
        }

        // 4. Security & Privacy
        if (showSecurity) {
            item(key = "settings_security") {
                SettingsSectionBlock(
                    title = "Security & Privacy",
                    subtitle = "Hardware-backed Keystore encryption & local history controls"
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Key,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$storedVaultSecretsCount encrypted credential(s) in Vault",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Protected with Android Keystore AES-256-GCM. Zero telemetry, zero ad SDKs.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { pendingPrivacyConfirmation = PrivacyConfirmationType.CLEAR_HISTORY },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Clear History", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { pendingPrivacyConfirmation = PrivacyConfirmationType.PURGE_VAULT },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Purge Vault", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // 5. App Updates & About
        if (showUpdates) {
            item(key = "settings_updates") {
                SettingsSectionBlock(
                    title = "App Updates",
                    subtitle = "Direct GitHub Releases self-updater"
                ) {
                    AppUpdatesCardContent(
                        settings = settings,
                        appUpdateState = appUpdateState,
                        onAutoCheckUpdatesChange = onAutoCheckUpdatesChange,
                        onCheckForUpdatesNow = onCheckForUpdatesNow,
                        onDownloadAndInstallUpdate = onDownloadAndInstallUpdate,
                        onOpenReleasesInBrowser = onOpenReleasesInBrowser
                    )
                }
            }

            item(key = "settings_about") {
                SettingsSectionBlock(
                    title = "About OpenFile",
                    subtitle = null
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "OpenFile File Manager",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "v${appUpdateState.currentVersionName} (Build ${appUpdateState.currentVersionCode}) • com.openfile.manager",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            onClick = { architectureExpanded = !architectureExpanded },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Engine & Codec Architecture",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Icon(
                                        imageVector = if (architectureExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AnimatedVisibility(visible = architectureExpanded) {
                                    Text(
                                        text = "VirtualFileSystemProvider • Room + DataStore • Media3 ExoPlayer + NextLib FFmpeg • Commons Compress & XZ • FTP/FTPS • JSch SFTP w/ SHA-256 Pinning • SMBJ SMB2/3 • OAuth 2.0 PKCE",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "settings_bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // Confirmation Dialog for Destructive Privacy Actions
    pendingPrivacyConfirmation?.let { actionType ->
        val isPurge = actionType == PrivacyConfirmationType.PURGE_VAULT
        AlertDialog(
            onDismissRequest = { pendingPrivacyConfirmation = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    tint = if (isPurge) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(if (isPurge) "Purge Keystore Vault?" else "Clear Search & Recents?")
            },
            text = {
                Text(
                    if (isPurge) {
                        "This permanently removes all $storedVaultSecretsCount encrypted password(s) and keys for saved FTP, SFTP, SMB, and cloud accounts, along with search and recent history."
                    } else {
                        "This clears local search history and recent files list. Encrypted server passwords in your Keystore Vault remain untouched."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearPrivacyData(isPurge)
                        pendingPrivacyConfirmation = null
                    },
                    colors = if (isPurge) {
                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    } else {
                        ButtonDefaults.buttonColors()
                    }
                ) {
                    Text(if (isPurge) "Purge Everything" else "Clear History")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPrivacyConfirmation = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsHeaderAndFilter(
    appUpdateState: AppUpdateUiState,
    themeMode: ThemeMode,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedCategory: SettingsCategory,
    onSelectCategory: (SettingsCategory) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "OpenFile Preferences",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "v${appUpdateState.currentVersionName} • Theme: ${themeMode.displayName()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (appUpdateState.updateAvailable) {
                        ApkGreen.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ) {
                    Text(
                        text = if (appUpdateState.updateAvailable) "Update Ready" else "v${appUpdateState.currentVersionName}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (appUpdateState.updateAvailable) ApkGreen else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Search settings (e.g. theme, hidden, trash, updates)") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear Search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_search_input")
        )

        if (searchQuery.isBlank()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat.label) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionBlock(
    title: String,
    subtitle: String?,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun SettingsGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(iconTint.copy(alpha = if (enabled) 0.14f else 0.06f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) iconTint else iconTint.copy(alpha = 0.38f),
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

@Composable
private fun SettingsActionRow(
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
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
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
}

@Composable
private fun ThemeModeSelectorRow(
    selectedMode: ThemeMode,
    onSelectMode: (ThemeMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ThemeMode.entries.forEach { mode ->
            val selected = selectedMode == mode
            val (swatchBg, swatchFg, icon) = when (mode) {
                ThemeMode.SYSTEM -> Triple(
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                    MaterialTheme.colorScheme.primary,
                    Icons.Filled.BrightnessAuto
                )
                ThemeMode.LIGHT -> Triple(Color(0xFFF8FAFC), Color(0xFF2563EB), Icons.Filled.LightMode)
                ThemeMode.DARK -> Triple(Color(0xFF1E293B), Color(0xFF93C5FD), Icons.Filled.DarkMode)
                ThemeMode.AMOLED -> Triple(Color(0xFF000000), Color(0xFF38BDF8), Icons.Filled.Contrast)
            }
            Surface(
                onClick = { onSelectMode(mode) },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                },
                border = if (selected) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("theme_chip_${mode.name}")
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(swatchBg)
                            .border(1.dp, swatchFg.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = swatchFg,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = mode.displayName(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun ThemeMode.displayName(): String = when (this) {
    ThemeMode.SYSTEM -> "System"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
    ThemeMode.AMOLED -> "AMOLED"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MusicStudioSectionCard(
    music: MusicPlayerCustomSettings,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onMusicPlayerSettingsChange: ((MusicPlayerCustomSettings) -> MusicPlayerCustomSettings) -> Unit
) {
    val activeTheme = music.playerTheme
    val accentColor = Color(activeTheme.accentColor)

    SettingsSectionBlock(
        title = "Music Player Studio",
        subtitle = "Artwork shape, vinyl mode, progress bar & in-player theme"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .testTag("settings_music_player_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(16.dp)
                    .testTag("settings_music_studio_toggle"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(if (music.isVinylMode || music.isAlbumArtCircle) CircleShape else RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(activeTheme.backgroundStart), Color(activeTheme.backgroundEnd))
                            )
                        )
                        .border(1.5.dp, accentColor.copy(alpha = 0.7f), if (music.isVinylMode || music.isAlbumArtCircle) CircleShape else RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (music.isVinylMode) Icons.Filled.Album else Icons.Filled.Audiotrack,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Customize Audio Player Appearance",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${activeTheme.label} • ${if (music.isVinylMode) "Vinyl" else "Card"} • ${music.progressBarStyle.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (expanded) "Hide" else "Edit",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    MusicLivePreviewCard(music = music)

                    Text("In-Player View Mode", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = !music.isVinylMode,
                            onClick = { onMusicPlayerSettingsChange { it.copy(isVinylMode = false) } },
                            label = { Text("Artwork Card View") },
                            modifier = Modifier.testTag("view_mode_card_chip")
                        )
                        FilterChip(
                            selected = music.isVinylMode,
                            onClick = { onMusicPlayerSettingsChange { it.copy(isVinylMode = true) } },
                            label = { Text("Spinning Vinyl Mode") },
                            modifier = Modifier.testTag("view_mode_vinyl_chip")
                        )
                    }

                    Text("Album Art Shape & Radius", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = !music.isAlbumArtCircle,
                            onClick = { onMusicPlayerSettingsChange { it.copy(isAlbumArtCircle = false, isVinylMode = false) } },
                            label = { Text("Rounded Card") },
                            modifier = Modifier.testTag("art_shape_rounded_chip")
                        )
                        FilterChip(
                            selected = music.isAlbumArtCircle,
                            onClick = { onMusicPlayerSettingsChange { it.copy(isAlbumArtCircle = true, isVinylMode = false) } },
                            label = { Text("Circle (Disc)") },
                            modifier = Modifier.testTag("art_shape_circle_chip")
                        )
                    }

                    if (!music.isAlbumArtCircle) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Corner Radius", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${music.albumArtCornerRadiusDp} dp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = music.albumArtCornerRadiusDp.toFloat(),
                                onValueChange = { radius ->
                                    onMusicPlayerSettingsChange {
                                        it.copy(albumArtCornerRadiusDp = radius.toInt(), isAlbumArtCircle = false, isVinylMode = false)
                                    }
                                },
                                valueRange = 0f..48f,
                                steps = 47,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("art_radius_slider")
                            )
                        }
                    } else {
                        Text(
                            text = "Circle disc enabled — vinyl spin toggle unlocked below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ApkGreen
                        )
                    }

                    SettingsSwitchRow(
                        icon = Icons.Filled.Album,
                        iconTint = accentColor,
                        title = "Spinning Disc on Play",
                        subtitle = if (music.isAlbumArtCircle) {
                            "Smoothly rotates album disc while music plays"
                        } else {
                            "Select 'Circle (Disc)' above to enable vinyl rotation"
                        },
                        checked = if (music.isAlbumArtCircle) music.rotateIfCircle else false,
                        enabled = music.isAlbumArtCircle,
                        onCheckedChange = { rotate -> onMusicPlayerSettingsChange { it.copy(rotateIfCircle = rotate) } },
                        testTag = "toggle_rotate_circle"
                    )

                    SettingsSwitchRow(
                        icon = Icons.Filled.Audiotrack,
                        iconTint = accentColor,
                        title = "Marquee Song Title",
                        subtitle = "Auto-scroll long track titles across the player header",
                        checked = music.songTitleMarquee,
                        onCheckedChange = { marquee -> onMusicPlayerSettingsChange { it.copy(songTitleMarquee = marquee) } },
                        testTag = "toggle_marquee_title"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Text("Progress Bar Style", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProgressBarPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = music.progressBarStyle == preset,
                                onClick = { onMusicPlayerSettingsChange { it.copy(progressBarStyle = preset) } },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("progress_style_${preset.name}")
                            )
                        }
                    }
                    Text(
                        text = music.progressBarStyle.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Text("Play Button Shape", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlayButtonShape.entries.forEach { shape ->
                            FilterChip(
                                selected = music.playButtonShape == shape,
                                onClick = { onMusicPlayerSettingsChange { it.copy(playButtonShape = shape) } },
                                label = { Text(shape.label) },
                                modifier = Modifier.testTag("play_button_shape_${shape.name}")
                            )
                        }
                    }

                    if (music.playButtonShape == PlayButtonShape.ROUNDED) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Button Corner Radius", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${music.playButtonCornerRadiusDp} dp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = music.playButtonCornerRadiusDp.toFloat(),
                                onValueChange = { radius ->
                                    onMusicPlayerSettingsChange { it.copy(playButtonCornerRadiusDp = radius.toInt()) }
                                },
                                valueRange = 0f..36f,
                                steps = 35,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("play_button_radius_slider")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Text("In-Player Theme Presets", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlayerThemePreset.entries.forEach { themePreset ->
                            FilterChip(
                                selected = music.playerTheme == themePreset,
                                onClick = { onMusicPlayerSettingsChange { it.copy(playerTheme = themePreset) } },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(themePreset.accentColor))
                                    )
                                },
                                label = { Text(themePreset.label) },
                                modifier = Modifier.testTag("theme_preset_${themePreset.name}")
                            )
                        }
                    }

                    Text("Typography Style & Scale", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlayerFontStyle.entries.forEach { fontStyle ->
                            FilterChip(
                                selected = music.fontStyle == fontStyle,
                                onClick = { onMusicPlayerSettingsChange { it.copy(fontStyle = fontStyle) } },
                                label = { Text(fontStyle.label) },
                                modifier = Modifier.testTag("font_style_${fontStyle.name}")
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlayerFontSize.entries.forEach { fontSize ->
                            FilterChip(
                                selected = music.fontSize == fontSize,
                                onClick = { onMusicPlayerSettingsChange { it.copy(fontSize = fontSize) } },
                                label = { Text("${fontSize.label} (${(fontSize.scaleFactor * 100).toInt()}%)") },
                                modifier = Modifier.testTag("font_size_${fontSize.name}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicLivePreviewCard(music: MusicPlayerCustomSettings) {
    val activeTheme = music.playerTheme
    val accentColor = Color(activeTheme.accentColor)
    val themeBgStart = Color(activeTheme.backgroundStart)
    val themeBgEnd = Color(activeTheme.backgroundEnd)
    val themeSurface = Color(activeTheme.cardSurface)

    val previewFontFamily = when (music.fontStyle) {
        PlayerFontStyle.DEFAULT -> FontFamily.Default
        PlayerFontStyle.MONOSPACE -> FontFamily.Monospace
        PlayerFontStyle.SERIF -> FontFamily.Serif
        PlayerFontStyle.CURSIVE -> FontFamily.Cursive
    }
    val previewFontScale = music.fontSize.scaleFactor

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(themeBgStart, themeBgEnd)))
            .padding(16.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE STUDIO PREVIEW",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp
                    ),
                    color = accentColor
                )
                Text(
                    text = activeTheme.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.LightGray
                )
            }

            val infiniteTransition = rememberInfiniteTransition(label = "preview_vinyl_rot")
            val previewAngle by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 6000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "preview_art_angle"
            )
            val shouldRotate = music.isVinylMode || (music.isAlbumArtCircle && music.rotateIfCircle)
            val previewShape = if (music.isVinylMode || music.isAlbumArtCircle) {
                CircleShape
            } else {
                RoundedCornerShape(music.albumArtCornerRadiusDp.dp)
            }

            Box(
                modifier = Modifier
                    .size(96.dp)
                    .then(if (shouldRotate) Modifier.graphicsLayer(rotationZ = previewAngle) else Modifier)
                    .clip(previewShape)
                    .background(if (music.isVinylMode) Color(0xFF14151B) else themeSurface)
                    .border(2.dp, accentColor.copy(alpha = 0.55f), previewShape),
                contentAlignment = Alignment.Center
            ) {
                if (music.isVinylMode) {
                    Box(modifier = Modifier.fillMaxSize(0.86f).border(1.dp, Color(0xFF282A36), CircleShape))
                    Box(modifier = Modifier.fillMaxSize(0.68f).border(1.dp, Color(0xFF22242E), CircleShape))
                    Surface(shape = CircleShape, color = accentColor, modifier = Modifier.size(38.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Album, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    Surface(shape = CircleShape, color = Color.Black, modifier = Modifier.size(9.dp)) {}
                } else {
                    Icon(
                        imageVector = Icons.Filled.Audiotrack,
                        contentDescription = null,
                        tint = accentColor.copy(alpha = 0.9f),
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Midnight City Dreams (Lossless Remaster)",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = previewFontFamily,
                        fontSize = (15 * previewFontScale).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (music.songTitleMarquee) {
                        Modifier
                            .fillMaxWidth()
                            .basicMarquee(iterations = Int.MAX_VALUE)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Aether Soundworks • Studio FLAC",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = previewFontFamily,
                        fontSize = (12 * previewFontScale).sp,
                        textAlign = TextAlign.Center
                    ),
                    color = Color(0xFFA0A5B5),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Progress Bar Preview matching ProgressBarPreset
            when (music.progressBarStyle) {
                ProgressBarPreset.STANDARD -> {
                    Box(modifier = Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.CenterStart) {
                        Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f)))
                        Box(modifier = Modifier.fillMaxWidth(0.45f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(accentColor))
                    }
                }
                ProgressBarPreset.WAVE_PILL -> {
                    Box(modifier = Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.CenterStart) {
                        Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.16f)))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.45f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Brush.horizontalGradient(listOf(accentColor.copy(alpha = 0.7f), accentColor)))
                        )
                    }
                }
                ProgressBarPreset.SEGMENTED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (seg in 0 until 20) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(if (seg == 8) 12.dp else 6.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(if (seg < 9) accentColor else Color.White.copy(alpha = 0.2f))
                            )
                        }
                    }
                }
                ProgressBarPreset.MINIMAL_THIN -> {
                    Box(modifier = Modifier.fillMaxWidth().height(12.dp), contentAlignment = Alignment.CenterStart) {
                        Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.16f)))
                        Box(modifier = Modifier.fillMaxWidth(0.45f).height(2.dp).background(accentColor))
                    }
                }
            }

            val previewPlayShape = if (music.playButtonShape == PlayButtonShape.CIRCLE) {
                CircleShape
            } else {
                RoundedCornerShape(music.playButtonCornerRadiusDp.dp)
            }
            Surface(
                shape = previewPlayShape,
                color = Color.White,
                shadowElevation = 4.dp,
                modifier = Modifier.size(46.dp)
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
    }
}

@Composable
private fun AppUpdatesCardContent(
    settings: AppSettingsState,
    appUpdateState: AppUpdateUiState,
    onAutoCheckUpdatesChange: (Boolean) -> Unit,
    onCheckForUpdatesNow: () -> Unit,
    onDownloadAndInstallUpdate: () -> Unit,
    onOpenReleasesInBrowser: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_app_updates_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (appUpdateState.updateAvailable) ApkGreen.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = if (appUpdateState.updateAvailable) ApkGreen else MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Installed: v${appUpdateState.currentVersionName} (Build ${appUpdateState.currentVersionCode})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = appUpdateState.statusMessage
                        ?: "Fetches signed APKs directly from GitHub Releases",
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        appUpdateState.errorMessage != null -> MaterialTheme.colorScheme.error
                        appUpdateState.updateAvailable -> ApkGreen
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }

        SettingsGroupDivider()

        SettingsSwitchRow(
            icon = Icons.Filled.Refresh,
            iconTint = MaterialTheme.colorScheme.primary,
            title = "Auto-Check Updates on Startup",
            subtitle = "Checks GitHub Releases silently in the background",
            checked = settings.autoCheckUpdates,
            onCheckedChange = onAutoCheckUpdatesChange,
            testTag = "settings_toggle_auto_update"
        )

        if (appUpdateState.isDownloading) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LinearProgressIndicator(
                    progress = { appUpdateState.downloadProgressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Text(
                    text = "Downloading APK: ${(appUpdateState.downloadProgressFraction * 100).toInt()}% (${formatByteSize(appUpdateState.downloadedBytes)} / ${formatByteSize(appUpdateState.totalBytes)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (appUpdateState.updateAvailable && appUpdateState.latestRelease != null) {
            val rel = appUpdateState.latestRelease
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "New Release: ${rel.releaseTitle} (${rel.tagName})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = rel.changelog,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                    Button(
                        onClick = onDownloadAndInstallUpdate,
                        enabled = !appUpdateState.isDownloading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_download_install_update_button")
                    ) {
                        Text(
                            when {
                                appUpdateState.isDownloading -> "Downloading..."
                                appUpdateState.downloadedApkFile != null -> "Install Update (${rel.tagName})"
                                else -> "Download & Install ${rel.tagName} (${formatByteSize(rel.apkSizeBytes)})"
                            }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onCheckForUpdatesNow,
                enabled = !appUpdateState.isChecking && !appUpdateState.isDownloading,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_check_updates_button")
            ) {
                Text(if (appUpdateState.isChecking) "Checking..." else "Check for Updates")
            }
            OutlinedButton(
                onClick = onOpenReleasesInBrowser,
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
    }
}
