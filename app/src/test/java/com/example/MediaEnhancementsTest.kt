package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.test.core.app.ApplicationProvider
import com.example.core.datastore.AppSettingsState
import com.example.core.datastore.MusicPlayerCustomSettings
import com.example.core.media.CoverArtThemeEngine
import com.example.core.media.ImageMetadataCache
import com.example.core.media.VideoMetadataCache
import com.example.core.media.VideoResumeStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaEnhancementsTest {

    @Test
    fun videoMetadataCache_formatsDurationsAndResolutionBadges() {
        assertEquals("00:05", VideoMetadataCache.formatDuration(5_000L))
        assertEquals("12:34", VideoMetadataCache.formatDuration((12 * 60 + 34) * 1000L))
        assertEquals("11:01:57", VideoMetadataCache.formatDuration(((11 * 3600) + 60 + 57) * 1000L))

        assertEquals("4K", VideoMetadataCache.resolutionBadgeForDimensions(3840, 2160))
        assertEquals("1440p", VideoMetadataCache.resolutionBadgeForDimensions(2560, 1440))
        assertEquals("1080p", VideoMetadataCache.resolutionBadgeForDimensions(1920, 1080))
        assertEquals("720p", VideoMetadataCache.resolutionBadgeForDimensions(1280, 720))
        assertEquals("720p", VideoMetadataCache.resolutionBadgeForDimensions(720, 1280))
        assertEquals("480p", VideoMetadataCache.resolutionBadgeForDimensions(854, 480))
        assertEquals("360p", VideoMetadataCache.resolutionBadgeForDimensions(640, 360))
        assertNull(VideoMetadataCache.resolutionBadgeForDimensions(0, 0))
    }

    @Test
    fun videoResumeStore_persistsMidVideoProgressAndClearsNearStartOrEnd() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val path = "/storage/emulated/0/Movies/sample_resume_test.mp4"
        VideoResumeStore.clearProgress(app, path)

        // Too early (< 3s) should not store a Resume badge
        VideoResumeStore.recordProgress(app, path, 1_500L, 60_000L)
        assertNull(VideoResumeStore.getProgress(app, path))

        // Mid-video progress is stored accurately
        VideoResumeStore.recordProgress(app, path, 24_000L, 60_000L)
        val saved = VideoResumeStore.getProgress(app, path)
        assertNotNull(saved)
        assertEquals(24_000L, saved!!.positionMs)
        assertEquals(60_000L, saved.durationMs)
        assertEquals(0.4f, saved.fraction, 0.01f)

        // Completing >= 95% automatically clears Resume state
        VideoResumeStore.recordProgress(app, path, 58_000L, 60_000L)
        assertNull(VideoResumeStore.getProgress(app, path))
    }

    @Test
    fun coverArtThemeEngine_extractsReadableAccentAndBlursSafely() {
        val warmGold = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.rgb(240, 175, 70))
        }
        try {
            val palette = CoverArtThemeEngine.extractPalette(warmGold)
            assertTrue("Accent should be bright enough for dark backdrops", palette.accent.red > 0.6f)
            assertNotNull(palette.onAccent)

            val blurred = CoverArtThemeEngine.createBlurredBackdrop(warmGold, targetSize = 48, radius = 4)
            assertEquals(48, blurred.width)
            assertEquals(48, blurred.height)
            blurred.recycle()
        } finally {
            warmGold.recycle()
        }
    }

    @Test
    fun settingsDefaults_matchExpectedFeatureToggleDefaults() {
        val defaults = AppSettingsState()
        assertTrue(defaults.richVideoCards)
        assertTrue(defaults.folderCollagePreviews)
        assertFalse("Animated video thumbnails should default off for battery safety", defaults.animatedVideoThumbnails)
        assertTrue(defaults.translucentQueueSheets)
        assertTrue(MusicPlayerCustomSettings().blurredCoverBackdrop)
    }

    @Test
    fun imageMetadataCache_computesResolutionTierAndMegapixelLabels() {
        assertEquals("4K", ImageMetadataCache.resolutionTier(4000, 3000))
        assertEquals("2K", ImageMetadataCache.resolutionTier(2560, 1440))
        assertEquals("FHD", ImageMetadataCache.resolutionTier(1920, 1080))
        assertEquals("HD", ImageMetadataCache.resolutionTier(1280, 720))
        assertNull(ImageMetadataCache.resolutionTier(640, 480))
        assertNull(ImageMetadataCache.resolutionTier(0, 0))

        assertEquals("32MP", ImageMetadataCache.megapixelLabel(4896, 6528))
        assertEquals("1.9MP", ImageMetadataCache.megapixelLabel(1600, 1200))
        assertNull(ImageMetadataCache.megapixelLabel(10, 10))
    }

    @Test
    fun imageMetadataCache_detectsRawAndHdrTagsSafely() {
        val rawDng = com.example.core.model.FileReference(
            providerType = com.example.core.model.ProviderType.LOCAL,
            uriOrPath = "/storage/IMG_001.dng",
            displayName = "IMG_001.dng",
            parentUriOrPath = "/storage",
            isDirectory = false,
            sizeBytes = 25_000_000L,
            lastModifiedEpochMs = 0L,
            mimeType = "image/x-adobe-dng"
        )
        val hdrPhoto = rawDng.copy(uriOrPath = "/storage/PXL_2026_HDR.jpg", displayName = "PXL_2026_HDR.jpg", extension = "jpg", mimeType = "image/jpeg")
        val hdrMeta = rawDng.copy(uriOrPath = "/storage/sunset.heic", displayName = "sunset.heic", extension = "heic", mimeType = "image/heic", metadata = mapOf("isHdr" to "true"))
        val plainJpg = rawDng.copy(uriOrPath = "/storage/birthday.jpg", displayName = "birthday.jpg", extension = "jpg", mimeType = "image/jpeg")
        val trickyName = rawDng.copy(uriOrPath = "/storage/myhdrphoto.jpg", displayName = "myhdrphoto.jpg", extension = "jpg", mimeType = "image/jpeg")
        val dirRef = rawDng.copy(uriOrPath = "/storage/HDR", displayName = "HDR", extension = "", isDirectory = true)

        assertEquals("RAW", ImageMetadataCache.detectFormatTag(rawDng))
        assertEquals("HDR", ImageMetadataCache.detectFormatTag(hdrPhoto))
        assertEquals("HDR", ImageMetadataCache.detectFormatTag(hdrMeta))
        assertNull(ImageMetadataCache.detectFormatTag(plainJpg))
        assertNull(ImageMetadataCache.detectFormatTag(trickyName))
        assertNull(ImageMetadataCache.detectFormatTag(dirRef))
    }
}
