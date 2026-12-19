package com.example

import com.example.core.datastore.AppSettingsState
import com.example.core.media.FolderCollageCache
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.ui.components.MediaThumbnailCache
import com.example.ui.components.SubtitlePreferencePolicy
import com.example.ui.components.SubtitleTrackCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SubtitlesAndPdfThumbnailsTest {

    @Test
    fun userSettingsDefaultsEnablePdfThumbnailsAndEmbeddedSubtitles() {
        val defaults = AppSettingsState()
        assertTrue(defaults.pdfThumbnailsEnabled)
        assertTrue(defaults.autoEnableEmbeddedSubtitles)
        assertTrue(defaults.persistSubtitleState)
        assertNull(defaults.lastSubtitleEnabled)
        assertEquals("", defaults.preferredSubtitleLanguage)
    }

    @Test
    fun subtitlePolicyHonorsPersistedStateWhenEnabledAndFallsBackToDefault() {
        // No previous selection -> follows autoEnableDefault
        assertTrue(SubtitlePreferencePolicy.shouldEnableSubtitlesOnStart(autoEnableDefault = true, persistState = true, lastEnabled = null))
        assertFalse(SubtitlePreferencePolicy.shouldEnableSubtitlesOnStart(autoEnableDefault = false, persistState = true, lastEnabled = null))

        // Persisted state overrides default when persistState = true
        assertFalse(SubtitlePreferencePolicy.shouldEnableSubtitlesOnStart(autoEnableDefault = true, persistState = true, lastEnabled = false))
        assertTrue(SubtitlePreferencePolicy.shouldEnableSubtitlesOnStart(autoEnableDefault = false, persistState = true, lastEnabled = true))

        // When persistState = false, ignores lastEnabled and uses autoEnableDefault
        assertTrue(SubtitlePreferencePolicy.shouldEnableSubtitlesOnStart(autoEnableDefault = true, persistState = false, lastEnabled = false))
        assertFalse(SubtitlePreferencePolicy.shouldEnableSubtitlesOnStart(autoEnableDefault = false, persistState = false, lastEnabled = true))
    }

    @Test
    fun subtitlePolicySelectsPreferredLanguageOrDefaultNonForcedTrack() {
        val candidates = listOf(
            SubtitleTrackCandidate(groupIndex = 0, trackIndex = 0, language = "en", label = "English (Forced)", isDefault = true, isForced = true),
            SubtitleTrackCandidate(groupIndex = 0, trackIndex = 1, language = "ja", label = "Japanese", isDefault = false, isForced = false),
            SubtitleTrackCandidate(groupIndex = 1, trackIndex = 0, language = "en-US", label = "English Full", isDefault = true, isForced = false),
            SubtitleTrackCandidate(groupIndex = 1, trackIndex = 1, language = "es", label = "Spanish", isDefault = false, isForced = false)
        )

        // Exact language match
        assertEquals(1, SubtitlePreferencePolicy.selectBestTrackIndex(candidates, "ja"))
        // Subtag language match ("es" / "en")
        assertEquals(3, SubtitlePreferencePolicy.selectBestTrackIndex(candidates, "es-MX"))
        // Label match fallback
        assertEquals(2, SubtitlePreferencePolicy.selectBestTrackIndex(candidates, "English Full"))
        // No preference -> chooses default non-forced track (index 2, skipping forced index 0)
        assertEquals(2, SubtitlePreferencePolicy.selectBestTrackIndex(candidates, ""))
        // Empty track list -> clean null fallback
        assertNull(SubtitlePreferencePolicy.selectBestTrackIndex(emptyList(), "en"))
    }

    @Test
    fun pdfCacheKeyChangesOnModifiedTimestampOrSize() {
        val pdfA = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Documents/manual.pdf",
            displayName = "manual.pdf",
            parentUriOrPath = "/storage/emulated/0/Documents",
            isDirectory = false,
            sizeBytes = 2048L,
            lastModifiedEpochMs = 1_700_000_000_000L
        )
        val pdfModified = pdfA.copy(lastModifiedEpochMs = 1_700_000_050_000L)
        val pdfResized = pdfA.copy(sizeBytes = 4096L)

        val keyA = MediaThumbnailCache.getPdfCacheKey(pdfA)
        assertTrue(keyA.startsWith("pdf_thumb:"))
        assertNotEquals(keyA, MediaThumbnailCache.getPdfCacheKey(pdfModified))
        assertNotEquals(keyA, MediaThumbnailCache.getPdfCacheKey(pdfResized))
    }

    @Test
    fun folderCollageCacheKeyDifferentiatesPdfThumbnailFlag() {
        val folder = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Documents/Books",
            displayName = "Books",
            parentUriOrPath = "/storage/emulated/0/Documents",
            isDirectory = true,
            lastModifiedEpochMs = 1_700_000_000_000L
        )
        val keyWithPdf = FolderCollageCache.keyFor(folder, includePdfThumbnails = true)
        val keyWithoutPdf = FolderCollageCache.keyFor(folder, includePdfThumbnails = false)
        assertNotEquals(keyWithPdf, keyWithoutPdf)
    }
}
