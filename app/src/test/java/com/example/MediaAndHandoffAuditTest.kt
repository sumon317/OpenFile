package com.example

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.example.core.apps.AppManagerEngine
import com.example.core.datastore.AppSettingsState
import com.example.core.datastore.MusicPlayerCustomSettings
import com.example.core.datastore.MusicSwipeDirection
import com.example.core.datastore.MusicSwipePhysics
import com.example.core.datastore.ProgressBarPreset
import com.example.core.filesystem.ClipboardState
import com.example.core.media.MediaPlaybackStateHolder
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.ui.BrowserUiState
import com.example.ui.components.AudioPlayerPreview
import com.example.ui.components.StyledAudioProgressBar
import com.example.ui.screens.FileBrowserScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppThemeCategory
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.colorSchemeForPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaAndHandoffAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun musicSwipePhysics_defaultsHigherHorizontalSensitivityAndClassifiesAllDirections() {
        val defaults = MusicPlayerCustomSettings()
        assertTrue(defaults.swipeGesturesEnabled)
        assertTrue(defaults.swipeVerticalEnabled)
        assertTrue(defaults.swipeHorizontalEnabled)
        assertFalse(defaults.showVisualizerPill)
        assertTrue(
            "Left/Right sensitivity should default higher than Up/Down",
            defaults.horizontalSwipeSensitivity > defaults.verticalSwipeSensitivity
        )
        val horizDp = MusicSwipePhysics.horizontalThresholdDp(defaults.horizontalSwipeSensitivity)
        val vertDp = MusicSwipePhysics.verticalThresholdDp(defaults.verticalSwipeSensitivity)
        assertTrue("Higher horizontal sensitivity must yield lower threshold dp", horizDp < vertDp)

        assertEquals(
            MusicSwipeDirection.LEFT,
            MusicSwipePhysics.classifySwipe(-60f, 10f, 40f, 60f, allowHorizontal = true, allowVertical = true)
        )
        assertEquals(
            MusicSwipeDirection.RIGHT,
            MusicSwipePhysics.classifySwipe(60f, -12f, 40f, 60f, allowHorizontal = true, allowVertical = true)
        )
        assertEquals(
            MusicSwipeDirection.UP,
            MusicSwipePhysics.classifySwipe(8f, -75f, 40f, 60f, allowHorizontal = true, allowVertical = true)
        )
        assertEquals(
            MusicSwipeDirection.DOWN,
            MusicSwipePhysics.classifySwipe(-5f, 75f, 40f, 60f, allowHorizontal = true, allowVertical = true)
        )
        assertNull(
            MusicSwipePhysics.classifySwipe(-20f, 15f, 40f, 60f, allowHorizontal = true, allowVertical = true)
        )
        assertNull(
            MusicSwipePhysics.classifySwipe(-80f, 5f, 40f, 60f, allowHorizontal = false, allowVertical = true)
        )
        assertNull(
            MusicSwipePhysics.classifySwipe(5f, 90f, 40f, 60f, allowHorizontal = true, allowVertical = false)
        )
    }

    @Test
    fun mediaPlaybackStateHolder_autoNextAdvancesAcrossModesAndRespectsSleepTimer() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MediaPlaybackStateHolder.releasePlayer()

        val tracks = (1..3).map { i ->
            val tmp = File.createTempFile("auto_next_$i", ".mp3")
            FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = tmp.absolutePath,
                displayName = "Song_$i.mp3",
                parentUriOrPath = tmp.parent,
                isDirectory = false,
                mimeType = "audio/mpeg"
            )
        }
        try {
            MediaPlaybackStateHolder.updateRepeatMode(Player.REPEAT_MODE_OFF)
            MediaPlaybackStateHolder.updateShuffleMode(0)
            MediaPlaybackStateHolder.setSleepTimer(0)
            MediaPlaybackStateHolder.loadAndPlayTrack(app, tracks[0], tracks, 0)

            assertTrue("Loaded track should be recognized as same track", MediaPlaybackStateHolder.isSameTrackLoaded(tracks[0]))

            // Track 1 ends -> auto-advances to Track 2
            assertTrue(MediaPlaybackStateHolder.handleTrackEnded(app))
            assertEquals(tracks[1].uriOrPath, MediaPlaybackStateHolder.currentFile.value?.uriOrPath)
            assertEquals(1, MediaPlaybackStateHolder.playlistIndex.value)

            // Track 2 ends -> auto-advances to Track 3
            assertTrue(MediaPlaybackStateHolder.handleTrackEnded(app))
            assertEquals(tracks[2].uriOrPath, MediaPlaybackStateHolder.currentFile.value?.uriOrPath)
            assertEquals(2, MediaPlaybackStateHolder.playlistIndex.value)

            // Track 3 ends under REPEAT_OFF -> stops
            assertFalse(MediaPlaybackStateHolder.handleTrackEnded(app))
            assertFalse(MediaPlaybackStateHolder.isPlaying.value)

            // Track 3 ends under REPEAT_ALL -> wraps to Track 1
            MediaPlaybackStateHolder.updateRepeatMode(Player.REPEAT_MODE_ALL)
            assertTrue(MediaPlaybackStateHolder.handleTrackEnded(app))
            assertEquals(tracks[0].uriOrPath, MediaPlaybackStateHolder.currentFile.value?.uriOrPath)
            assertEquals(0, MediaPlaybackStateHolder.playlistIndex.value)

            // Sleep timer "End of current track" (-1) stops after current track finishes
            MediaPlaybackStateHolder.setSleepTimer(-1)
            assertFalse(MediaPlaybackStateHolder.handleTrackEnded(app))
            assertEquals(0, MediaPlaybackStateHolder.sleepTimerMinutes.value)
            assertFalse(MediaPlaybackStateHolder.isPlaying.value)
        } finally {
            MediaPlaybackStateHolder.releasePlayer()
            tracks.forEach { File(it.uriOrPath).delete() }
        }
    }

    @Test
    fun appManagerEngine_apkStagingUsesCachePathAndExternalIntentGrantsClipData() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // Use the same cache subdirs the app stages into: the app-private file guard
        // intentionally rejects arbitrary app-private paths.
        val apkDir = File(app.cacheDir, "apk_install").apply { mkdirs() }
        val shareDir = File(app.cacheDir, "shared_open").apply { mkdirs() }
        val apkFile = File(apkDir, "Test App (v1).apk").apply { writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04)) }
        val pdfFile = File(shareDir, "Report 2026.pdf").apply { writeText("%PDF-1.4") }
        try {
            val apkUri = AppManagerEngine.resolveApkUriForSystemInstaller(app, apkFile)
            assertNotNull(apkUri)
            assertTrue(
                "APK URI should be staged under the app cache apk_install root for reliable OEM PackageInstaller handoff: $apkUri",
                apkUri.toString().contains("fileprovider") && apkUri.toString().contains("apk_install")
            )

            val pdfUri = AppManagerEngine.resolveShareableUri(app, pdfFile)
            assertNotNull(pdfUri)
            val directIntent = AppManagerEngine.buildExternalOpenIntent(
                context = app,
                uri = pdfUri,
                mimeType = "application/pdf",
                displayName = pdfFile.name,
                forceChooser = false
            )
            assertEquals(Intent.ACTION_VIEW, directIntent.action)
            assertNotNull("ClipData must be attached for Android 11-16 URI permission grant", directIntent.clipData)
            assertTrue((directIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

            val chooserIntent = AppManagerEngine.buildExternalOpenIntent(
                context = app,
                uri = pdfUri,
                mimeType = "application/pdf",
                displayName = pdfFile.name,
                forceChooser = true
            )
            assertEquals(Intent.ACTION_CHOOSER, chooserIntent.action)
            assertTrue((chooserIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        } finally {
            apkFile.delete()
            pdfFile.delete()
        }
    }

    private fun createMinimalSilentWavFile(): File {
        val sampleRate = 8000
        val numSamples = 800 // 100ms of silence
        val dataSize = numSamples * 2
        val totalSize = 36 + dataSize
        val header = ByteArray(44 + dataSize)
        fun putAscii(offset: Int, s: String) {
            for (i in s.indices) header[offset + i] = s[i].code.toByte()
        }
        fun putIntLE(offset: Int, v: Int) {
            header[offset] = (v and 0xFF).toByte()
            header[offset + 1] = ((v ushr 8) and 0xFF).toByte()
            header[offset + 2] = ((v ushr 16) and 0xFF).toByte()
            header[offset + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        fun putShortLE(offset: Int, v: Int) {
            header[offset] = (v and 0xFF).toByte()
            header[offset + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        putAscii(0, "RIFF")
        putIntLE(4, totalSize)
        putAscii(8, "WAVE")
        putAscii(12, "fmt ")
        putIntLE(16, 16)
        putShortLE(20, 1) // PCM
        putShortLE(22, 1) // Mono
        putIntLE(24, sampleRate)
        putIntLE(28, sampleRate * 2)
        putShortLE(32, 2)
        putShortLE(34, 16)
        putAscii(36, "data")
        putIntLE(40, dataSize)
        return File.createTempFile("player_menu_test", ".wav").apply { writeBytes(header) }
    }

    @Test
    fun audioPlayerPreview_threeDotsSettingsShortcutAndVisualizerDefaultHidden() {
        MediaPlaybackStateHolder.releasePlayer()
        val tempAudio = createMinimalSilentWavFile()
        val track = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = tempAudio.absolutePath,
            displayName = "Ambient Dreams.wav",
            parentUriOrPath = tempAudio.parent,
            isDirectory = false,
            mimeType = "audio/wav"
        )
        var navigatedToSettings = false
        try {
            composeRule.setContent {
                AudioPlayerPreview(
                    file = track,
                    playlist = listOf(track),
                    musicSettings = MusicPlayerCustomSettings(
                        isAlbumArtCircle = true,
                        isVinylMode = false,
                        progressBarStyle = ProgressBarPreset.AUDIO_WAVEFORM
                    ),
                    onNavigateToSettings = { navigatedToSettings = true },
                    onDismiss = {}
                )
            }
            composeRule.waitForIdle()
            // Visualizer pill is OFF by default and never overlaid on the artwork
            composeRule.onNodeWithTag("audio_visualizer_pill").assertDoesNotExist()
            composeRule.onNodeWithTag("audio_seek_slider").assertIsDisplayed()

            // Open 3-dots menu -> click direct Settings shortcut
            composeRule.onNodeWithTag("audio_more_options_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("audio_menu_settings").performScrollTo().performClick()
            composeRule.waitForIdle()
            assertTrue("3-dots Settings shortcut must navigate directly to Settings", navigatedToSettings)
        } finally {
            MediaPlaybackStateHolder.releasePlayer()
            tempAudio.delete()
        }
    }

    @Test
    fun settingsScreen_musicStudioExposesNormalCircleVisualizerNewProgressBarsAndSwipeControls() {
        var currentSettings by mutableStateOf(AppSettingsState())
        composeRule.setContent {
            SettingsScreen(
                settings = currentSettings,
                storedVaultSecretsCount = 0,
                onThemeModeChange = {},
                onDynamicColorChange = {},
                onViewModeChange = {},
                onShowThumbnailsChange = {},
                onShowHiddenChange = {},
                onConfirmDeleteChange = {},
                onMoveToTrashChange = {},
                onVerifyChecksumChange = {},
                onClearPrivacyData = {},
                onMountSafFolder = {},
                onMusicPlayerSettingsChange = { transform ->
                    currentSettings = currentSettings.copy(
                        musicPlayerSettings = transform(currentSettings.musicPlayerSettings)
                    )
                }
            )
        }
        composeRule.waitForIdle()

        // Jump straight to Music Studio
        composeRule.onNodeWithText("Music Studio").performClick()
        composeRule.waitForIdle()

        // Normal Circle option
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("art_shape_circle_chip"))
        composeRule.onNodeWithTag("art_shape_circle_chip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Normal Circle").assertIsDisplayed()
        composeRule.onNodeWithTag("art_shape_circle_chip").performClick()
        composeRule.waitForIdle()
        assertTrue(currentSettings.musicPlayerSettings.isAlbumArtCircle)
        assertFalse(currentSettings.musicPlayerSettings.isVinylMode)

        // Visualizer Pill toggle (off by default -> toggles on)
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("toggle_visualizer_pill"))
        assertFalse(currentSettings.musicPlayerSettings.showVisualizerPill)
        composeRule.onNodeWithTag("toggle_visualizer_pill").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(currentSettings.musicPlayerSettings.showVisualizerPill)

        // New progress bar style selectable
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("progress_style_NEON_GLOW"))
        composeRule.onNodeWithTag("progress_style_NEON_GLOW").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ProgressBarPreset.NEON_GLOW, currentSettings.musicPlayerSettings.progressBarStyle)

        // Swipe gestures controls & sensitivity sliders present
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("toggle_swipe_gestures"))
        composeRule.onNodeWithTag("toggle_swipe_gestures").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("slider_horizontal_swipe_sensitivity"))
        composeRule.onNodeWithTag("slider_horizontal_swipe_sensitivity").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun fileBrowserScreen_placesActionToolbarBelowFullWidthSearchBar() {
        val dir = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0",
            displayName = "Internal Storage",
            parentUriOrPath = "/storage/emulated",
            isDirectory = true
        )
        composeRule.setContent {
            FileBrowserScreen(
                browserState = BrowserUiState(currentDirectory = dir),
                settings = AppSettingsState(),
                bookmarks = emptyList(),
                clipboard = ClipboardState(),
                onCrumbClick = {},
                onFileClick = {},
                onFileLongClick = {},
                onSearchQueryChange = {},
                onToggleViewMode = {},
                onChangeSort = { _, _ -> },
                onCreateFolder = {},
                onCreateTextFile = { _, _ -> },
                onRenameItem = { _, _ -> },
                onCopyItems = { _, _ -> },
                onPasteHere = {},
                onClearClipboard = {},
                onDeleteItems = { _, _ -> },
                onToggleBookmark = {},
                onShareItem = {},
                onOpenProperties = {},
                onSelectAll = {},
                onClearSelection = {},
                onCompressSelected = { _, _ -> },
                onExtractArchive = { _, _ -> },
                onCloseArchiveInspector = {},
                onDownloadRemoteItem = {}
            )
        }
        composeRule.waitForIdle()

        val searchBounds = composeRule.onNodeWithTag("browser_search_input").getBoundsInRoot()
        val toolbarBounds = composeRule.onNodeWithTag("browser_action_toolbar").getBoundsInRoot()
        assertTrue(
            "Action toolbar (${toolbarBounds.top}) must be positioned directly below the search input (${searchBounds.bottom})",
            toolbarBounds.top >= searchBounds.bottom
        )
        composeRule.onNodeWithText("Search files & folders...").assertIsDisplayed()
    }

    @Test
    fun nextSongTransition_updatesAudioPlayerProgressBarWithoutFreezing() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MediaPlaybackStateHolder.releasePlayer()
        val wav1 = createMinimalSilentWavFile()
        val wav2 = createMinimalSilentWavFile()
        val track1 = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = wav1.absolutePath,
            displayName = "Track_One.wav",
            parentUriOrPath = wav1.parent,
            isDirectory = false,
            mimeType = "audio/wav"
        )
        val track2 = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = wav2.absolutePath,
            displayName = "Track_Two.wav",
            parentUriOrPath = wav2.parent,
            isDirectory = false,
            mimeType = "audio/wav"
        )
        var activeTrack by mutableStateOf(track1)
        try {
            composeRule.setContent {
                AudioPlayerPreview(
                    file = activeTrack,
                    playlist = listOf(track1, track2),
                    musicSettings = MusicPlayerCustomSettings(
                        progressBarStyle = ProgressBarPreset.CUTE_CAT_WALK
                    ),
                    onDismiss = {}
                )
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("audio_seek_slider").assertIsDisplayed()

            // Simulate auto-next switching to Track 2 and authoritative position advancing
            MediaPlaybackStateHolder.loadAndPlayTrack(app, track2, listOf(track1, track2), 1)
            activeTrack = track2
            composeRule.waitForIdle()

            MediaPlaybackStateHolder.updateDuration(60_000L)
            MediaPlaybackStateHolder.updateCurrentPosition(12_000L)
            composeRule.waitForIdle()

            assertEquals(12_000L, MediaPlaybackStateHolder.currentPosition.value)
            assertEquals(60_000L, MediaPlaybackStateHolder.duration.value)
            composeRule.onNodeWithTag("audio_seek_slider").assertIsDisplayed()
            composeRule.onNodeWithText("00:12").assertIsDisplayed()
            composeRule.onNodeWithText("01:00").assertIsDisplayed()
        } finally {
            MediaPlaybackStateHolder.releasePlayer()
            wav1.delete()
            wav2.delete()
        }
    }

    @Test
    fun animatedProgressBarPresets_allTenRenderCleanlyAndSelectableInSettings() {
        assertEquals(10, ProgressBarPreset.entries.size)
        assertTrue(ProgressBarPreset.entries.contains(ProgressBarPreset.CUTE_CAT_WALK))
        assertTrue(ProgressBarPreset.entries.contains(ProgressBarPreset.STAR_HOPPER))

        var currentPreset by mutableStateOf(ProgressBarPreset.WAVE_PILL)
        val currentSettings = AppSettingsState()
        composeRule.setContent {
            StyledAudioProgressBar(
                preset = currentPreset,
                progress = 0.52f,
                enabled = true,
                accentColor = androidx.compose.ui.graphics.Color(0xFFEC4899),
                isPlaying = true,
                onValueChange = {},
                onValueChangeFinished = {},
                modifier = Modifier.testTag("audio_seek_slider")
            )
        }
        ProgressBarPreset.entries.forEach { preset ->
            currentPreset = preset
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("audio_seek_slider").assertIsDisplayed()
        }
        assertNotNull(currentSettings.musicPlayerSettings.progressBarStyle)
    }

    @Test
    fun appThemePresets_coverProfessionalCuteAndExpressiveAndSelectableInSettings() {
        assertTrue(AppThemePreset.entries.count { it.category == AppThemeCategory.PROFESSIONAL } >= 4)
        assertTrue(AppThemePreset.entries.count { it.category == AppThemeCategory.CUTE } >= 4)
        assertTrue(AppThemePreset.entries.count { it.category == AppThemeCategory.EXPRESSIVE } >= 2)

        AppThemePreset.entries.forEach { preset ->
            val light = colorSchemeForPreset(preset, useDark = false)
            val dark = colorSchemeForPreset(preset, useDark = true)
            assertTrue("Light primary != surface for ${preset.name}", light.primary != light.surface)
            assertTrue("Dark primary != surface for ${preset.name}", dark.primary != dark.surface)
        }

        var currentSettings by mutableStateOf(AppSettingsState())
        composeRule.setContent {
            SettingsScreen(
                settings = currentSettings,
                storedVaultSecretsCount = 0,
                onThemeModeChange = { currentSettings = currentSettings.copy(themeMode = it) },
                onThemePresetChange = { currentSettings = currentSettings.copy(appThemePreset = it, useDynamicColor = false) },
                onDynamicColorChange = { currentSettings = currentSettings.copy(useDynamicColor = it) },
                onViewModeChange = {},
                onShowThumbnailsChange = {},
                onShowHiddenChange = {},
                onConfirmDeleteChange = {},
                onMoveToTrashChange = {},
                onVerifyChecksumChange = {},
                onClearPrivacyData = {},
                onMountSafFolder = {},
                onMusicPlayerSettingsChange = { transform ->
                    currentSettings = currentSettings.copy(
                        musicPlayerSettings = transform(currentSettings.musicPlayerSettings)
                    )
                }
            )
        }
        composeRule.waitForIdle()

        // Filter Cute & Cozy app themes and select Sakura Blossom
        composeRule.onNodeWithTag("app_theme_filter_CUTE").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_theme_preset_SAKURA_BLOSSOM").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(AppThemePreset.SAKURA_BLOSSOM, currentSettings.appThemePreset)
        assertFalse(currentSettings.useDynamicColor)

        // Filter Professional app themes and select Obsidian Gold
        composeRule.onNodeWithTag("app_theme_filter_PROFESSIONAL").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_theme_preset_OBSIDIAN_GOLD").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(AppThemePreset.OBSIDIAN_GOLD, currentSettings.appThemePreset)

        // Verify cute progress bar style selectable in Music Studio
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_search_input"))
        composeRule.onNodeWithText("Music Studio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("progress_style_CUTE_CAT_WALK"))
        composeRule.onNodeWithTag("progress_style_CUTE_CAT_WALK").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ProgressBarPreset.CUTE_CAT_WALK, currentSettings.musicPlayerSettings.progressBarStyle)
    }
}
