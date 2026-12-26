package com.example

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import com.example.core.media.Media3VideoFrameGrabber
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Media3VideoFrameGrabberTest {

    @Test
    fun buildSilentTrackParameters_disablesAudioAndTextAndKeepsVideoEnabled() {
        val params = Media3VideoFrameGrabber.buildSilentTrackParameters(
            TrackSelectionParameters.DEFAULT
        )
        assertTrue(params.disabledTrackTypes.contains(C.TRACK_TYPE_AUDIO))
        assertTrue(params.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT))
        assertFalse(params.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO))
    }

    @Test
    fun hasSelectableVideoTrack_returnsFalseForAudioOnlyAndTrueWhenVideoExists() {
        val audioFormat = Format.Builder()
            .setId("a1")
            .setSampleMimeType(MimeTypes.AUDIO_AAC)
            .build()
        val audioOnlyTracks = Tracks(
            listOf(
                Tracks.Group(
                    TrackGroup("audio", audioFormat),
                    /* adaptiveSupported = */ false,
                    intArrayOf(C.FORMAT_HANDLED),
                    booleanArrayOf(false)
                )
            )
        )
        assertFalse(Media3VideoFrameGrabber.hasSelectableVideoTrack(audioOnlyTracks))

        val videoFormat = Format.Builder()
            .setId("v1")
            .setSampleMimeType(MimeTypes.VIDEO_H264)
            .build()
        val withVideoTracks = Tracks(
            listOf(
                Tracks.Group(
                    TrackGroup("audio", audioFormat),
                    /* adaptiveSupported = */ false,
                    intArrayOf(C.FORMAT_HANDLED),
                    booleanArrayOf(false)
                ),
                Tracks.Group(
                    TrackGroup("video", videoFormat),
                    /* adaptiveSupported = */ false,
                    intArrayOf(C.FORMAT_HANDLED),
                    booleanArrayOf(false)
                )
            )
        )
        assertTrue(Media3VideoFrameGrabber.hasSelectableVideoTrack(withVideoTracks))
    }
}
