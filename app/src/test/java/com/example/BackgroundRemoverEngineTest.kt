package com.example

import com.example.core.image.BackgroundFillMode
import com.example.core.image.BackgroundRemovalConfig
import com.example.core.image.BackgroundRemovalMode
import com.example.core.image.BackgroundRemoverEngine
import com.example.core.image.ImageEditState
import com.example.core.image.SubjectAlphaMask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundRemoverEngineTest {

    @Test
    fun computeRefinedAlpha_hardThresholdWithoutFeather() {
        assertEquals(0, BackgroundRemoverEngine.computeRefinedAlpha(0.49f, threshold = 0.50f, feather = 0f))
        assertEquals(255, BackgroundRemoverEngine.computeRefinedAlpha(0.50f, threshold = 0.50f, feather = 0f))
        assertEquals(255, BackgroundRemoverEngine.computeRefinedAlpha(0.95f, threshold = 0.50f, feather = 0f))
    }

    @Test
    fun computeRefinedAlpha_smoothstepGradientInsideFeatherBand() {
        val below = BackgroundRemoverEngine.computeRefinedAlpha(0.30f, threshold = 0.50f, feather = 0.15f)
        val mid = BackgroundRemoverEngine.computeRefinedAlpha(0.50f, threshold = 0.50f, feather = 0.15f)
        val above = BackgroundRemoverEngine.computeRefinedAlpha(0.70f, threshold = 0.50f, feather = 0.15f)

        assertEquals(0, below)
        assertTrue("Expected smooth mid alpha near 128, got $mid", mid in 124..131)
        assertEquals(255, above)
    }

    @Test
    fun computeRefinedAlpha_invertMaskFlipsAlphaCleanly() {
        val normalFg = BackgroundRemoverEngine.computeRefinedAlpha(0.90f, threshold = 0.50f, feather = 0.10f, invertMask = false)
        val invertedFg = BackgroundRemoverEngine.computeRefinedAlpha(0.90f, threshold = 0.50f, feather = 0.10f, invertMask = true)
        val invertedBg = BackgroundRemoverEngine.computeRefinedAlpha(0.10f, threshold = 0.50f, feather = 0.10f, invertMask = true)

        assertEquals(255, normalFg)
        assertEquals(0, invertedFg)
        assertEquals(255, invertedBg)
    }

    @Test
    fun computeSmartBackdropMask_isolatesCenterSubjectAndPreservesEnclosedWhiteHole() {
        val w = 32
        val h = 32
        val white = 0xFFFFFFFF.toInt()
        val crimson = 0xFFD32F2F.toInt()
        val pixels = IntArray(w * h) { white }

        // Draw a bold crimson square subject in the center (x in 8..23, y in 8..23)
        for (y in 8..23) {
            for (x in 8..23) {
                pixels[y * w + x] = crimson
            }
        }
        // Carve an enclosed white highlight inside the subject (x in 13..18, y in 13..18)
        for (y in 13..18) {
            for (x in 13..18) {
                pixels[y * w + x] = white
            }
        }

        val mask = BackgroundRemoverEngine.computeSmartBackdropMask(pixels, w, h)
        assertEquals(w, mask.width)
        assertEquals(h, mask.height)
        assertEquals("Smart Backdrop", mask.engineLabel)

        // Corner background pixel should be confidently background (< 0.25)
        val cornerConf = mask.confidences[0]
        assertTrue("Expected corner pixel to be background, got $cornerConf", cornerConf < 0.25f)

        // Subject crimson border pixel should be confidently foreground (> 0.75)
        val subjectConf = mask.confidences[10 * w + 10]
        assertTrue("Expected subject pixel to be foreground, got $subjectConf", subjectConf > 0.75f)

        // Enclosed interior white pixel should stay protected as foreground (> 0.55)
        val enclosedWhiteConf = mask.confidences[15 * w + 15]
        assertTrue(
            "Expected enclosed interior white highlight to remain foreground, got $enclosedWhiteConf",
            enclosedWhiteConf > 0.55f
        )

        val coverage = mask.foregroundCoverage(0.5f)
        assertTrue("Expected ~25% foreground coverage, got $coverage", coverage in 0.15f..0.40f)
    }

    @Test
    fun imageEditState_tracksBackgroundRemovalAndTransparencyAccurately() {
        val clean = ImageEditState()
        assertFalse(clean.hasEdits)
        assertFalse(clean.hasTransparentBackground)

        val transparentCutout = clean.copy(
            backgroundRemoval = BackgroundRemovalConfig(
                enabled = true,
                mode = BackgroundRemovalMode.AUTO_SUBJECT,
                fillMode = BackgroundFillMode.TRANSPARENT
            )
        )
        assertTrue(transparentCutout.hasEdits)
        assertTrue(transparentCutout.hasTransparentBackground)

        val solidBgCutout = transparentCutout.copy(
            backgroundRemoval = transparentCutout.backgroundRemoval.copy(
                fillMode = BackgroundFillMode.SOLID_COLOR,
                fillColorArgb = 0xFF000000.toInt()
            )
        )
        assertTrue(solidBgCutout.hasEdits)
        assertFalse(solidBgCutout.hasTransparentBackground)

        val blurBgCutout = transparentCutout.copy(
            backgroundRemoval = transparentCutout.backgroundRemoval.copy(
                fillMode = BackgroundFillMode.BLUR_BG
            )
        )
        assertTrue(blurBgCutout.hasEdits)
        assertFalse(blurBgCutout.hasTransparentBackground)
    }

    @Test
    fun subjectAlphaMask_emptyArrayCoverageIsZero() {
        val emptyMask = SubjectAlphaMask(0, 0, FloatArray(0), "Test")
        assertEquals(0f, emptyMask.foregroundCoverage(0.5f), 0.0001f)
    }
}
