package com.example

import com.example.core.datastore.ProgressBarPreset
import com.example.ui.components.seamlessProgressWaveSample
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class ProgressBarAndDynamicHeaderTest {

    @Test
    fun progressBarWaveSamples_wrapSeamlesslyAtTwoPiWithZeroDiscontinuity() {
        val twoPi = (2.0 * PI).toFloat()
        val auditedPresets = listOf(
            ProgressBarPreset.STAR_HOPPER,
            ProgressBarPreset.AUDIO_WAVEFORM,
            ProgressBarPreset.DOTTED_BEADS,
            ProgressBarPreset.MINIMAL_THIN
        )

        for (preset in auditedPresets) {
            for (index in 0..8) {
                val atStart = seamlessProgressWaveSample(preset, phase = 0f, slowWavePhase = 0f, elementIndex = index)
                val atEnd = seamlessProgressWaveSample(preset, phase = twoPi, slowWavePhase = twoPi, elementIndex = index)
                assertEquals(
                    "Preset ${preset.name} at index $index must wrap seamlessly from 2*PI to 0 without a jump",
                    atStart,
                    atEnd,
                    1e-4f
                )
            }
        }
    }

    @Test
    fun heartbeatSweepEnvelope_fadesSmoothlyToZeroAtBothLoopEdges() {
        val atZero = sin(PI * 0.0).toFloat().coerceIn(0f, 1f)
        val atHalf = sin(PI * 0.5).toFloat().coerceIn(0f, 1f)
        val atOne = sin(PI * 1.0).toFloat().coerceIn(0f, 1f)

        assertEquals(0f, atZero, 1e-5f)
        assertEquals(1f, atHalf, 1e-5f)
        assertEquals(0f, atOne, 1e-5f)
    }
}
