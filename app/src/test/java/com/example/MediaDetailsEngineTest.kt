package com.example

import androidx.exifinterface.media.ExifInterface
import com.example.core.media.MediaDetailsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure JVM tests for the Properties-sheet media metadata formatting helpers (#27). */
class MediaDetailsEngineTest {

    @Test
    fun codecLabel_mapsCommonMimeTypes() {
        assertEquals("H.264 (AVC)", MediaDetailsEngine.codecLabel("video/avc"))
        assertEquals("HEVC (H.265)", MediaDetailsEngine.codecLabel("video/hevc"))
        assertEquals("AV1", MediaDetailsEngine.codecLabel("video/av01"))
        assertEquals("AAC", MediaDetailsEngine.codecLabel("audio/mp4a-latm"))
        assertEquals("MP3", MediaDetailsEngine.codecLabel("audio/mpeg"))
        assertEquals("FLAC", MediaDetailsEngine.codecLabel("audio/flac"))
        assertEquals("Opus", MediaDetailsEngine.codecLabel("audio/opus"))
        assertEquals("Unknown", MediaDetailsEngine.codecLabel(null))
        assertEquals("X-UNKNOWN", MediaDetailsEngine.codecLabel("video/x-unknown"))
    }

    @Test
    fun channelLayout_describesCommonLayouts() {
        assertEquals("Mono", MediaDetailsEngine.channelLayout(1))
        assertEquals("Stereo", MediaDetailsEngine.channelLayout(2))
        assertEquals("5.1", MediaDetailsEngine.channelLayout(6))
        assertEquals("7.1", MediaDetailsEngine.channelLayout(8))
        assertEquals("12 channels", MediaDetailsEngine.channelLayout(12))
    }

    @Test
    fun formatSampleRate_usesKhz() {
        assertEquals("44.1 kHz", MediaDetailsEngine.formatSampleRate(44_100))
        assertEquals("48 kHz", MediaDetailsEngine.formatSampleRate(48_000))
        assertEquals("Unknown", MediaDetailsEngine.formatSampleRate(0))
    }

    @Test
    fun formatBitrate_usesKbpsAndMbps() {
        assertEquals("192 kbps", MediaDetailsEngine.formatBitrate(192_000))
        assertEquals("1.5 Mbps", MediaDetailsEngine.formatBitrate(1_500_000))
        assertEquals("Unknown", MediaDetailsEngine.formatBitrate(0))
    }

    @Test
    fun formatExifDate_convertsExifTimestampAndFallsBack() {
        assertEquals("2026-12-20 11:45:00", MediaDetailsEngine.formatExifDate("2026:12:20 11:45:00"))
        assertEquals("not-a-date", MediaDetailsEngine.formatExifDate("not-a-date"))
    }

    @Test
    fun orientationLabel_coversExifValues() {
        assertEquals("Normal", MediaDetailsEngine.orientationLabel(ExifInterface.ORIENTATION_NORMAL))
        assertEquals("Rotated 90° CW", MediaDetailsEngine.orientationLabel(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals("Rotated 180°", MediaDetailsEngine.orientationLabel(ExifInterface.ORIENTATION_ROTATE_180))
        assertNull(MediaDetailsEngine.orientationLabel(999))
    }

    @Test
    fun colorAlphaLabel_distinguishesFormats() {
        assertEquals("Alpha-capable (PNG)", MediaDetailsEngine.colorAlphaLabel("image/png"))
        assertEquals("Alpha-capable (WebP)", MediaDetailsEngine.colorAlphaLabel("image/webp"))
        assertEquals("Opaque (JPEG)", MediaDetailsEngine.colorAlphaLabel("image/jpeg"))
        assertNull(MediaDetailsEngine.colorAlphaLabel("video/mp4"))
        assertNull(MediaDetailsEngine.colorAlphaLabel(null))
    }
}
