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

    @Test
    fun compositeRow_matchesWholeImageReferenceAcrossAllFillModesAndInvert() {
        val w = 9
        val h = 7
        val src = IntArray(w * h) { i ->
            val a = if (i % 5 == 0) 200 else 255
            val r = (i * 17) and 0xFF
            val g = (i * 31 + 11) and 0xFF
            val b = (i * 53 + 7) and 0xFF
            (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        val bg = IntArray(w * h) { i ->
            (0xFF shl 24) or (((i * 13) and 0xFF) shl 16) or (((i * 29) and 0xFF) shl 8) or ((i * 41) and 0xFF)
        }
        val mw = 4
        val mh = 3
        val mask = FloatArray(mw * mh) { idx -> idx.toFloat() / (mw * mh - 1).toFloat() }

        val configs = listOf(
            BackgroundRemovalConfig(enabled = true, fillMode = BackgroundFillMode.TRANSPARENT, threshold = 0.5f, feather = 0.12f, invertMask = false),
            BackgroundRemovalConfig(enabled = true, fillMode = BackgroundFillMode.TRANSPARENT, threshold = 0.45f, feather = 0.15f, invertMask = true),
            BackgroundRemovalConfig(enabled = true, fillMode = BackgroundFillMode.SOLID_COLOR, fillColorArgb = 0xFF2080E0.toInt(), threshold = 0.5f, feather = 0.10f),
            BackgroundRemovalConfig(enabled = true, fillMode = BackgroundFillMode.BLUR_BG, threshold = 0.5f, feather = 0.20f, invertMask = true)
        )

        for (cfg in configs) {
            val solidR = (cfg.fillColorArgb ushr 16) and 0xFF
            val solidG = (cfg.fillColorArgb ushr 8) and 0xFF
            val solidB = cfg.fillColorArgb and 0xFF
            val scaleX = (mw - 1).toFloat() / (w - 1).toFloat()
            val scaleY = (mh - 1).toFloat() / (h - 1).toFloat()

            val expected = IntArray(w * h)
            for (y in 0 until h) {
                val fy = y * scaleY
                val y0 = fy.toInt().coerceIn(0, mh - 1)
                val y1 = minOf(y0 + 1, mh - 1)
                val wy = fy - y0
                for (x in 0 until w) {
                    val fx = x * scaleX
                    val x0 = fx.toInt().coerceIn(0, mw - 1)
                    val x1 = minOf(x0 + 1, mw - 1)
                    val wx = fx - x0
                    val top = mask[y0 * mw + x0] + (mask[y0 * mw + x1] - mask[y0 * mw + x0]) * wx
                    val bot = mask[y1 * mw + x0] + (mask[y1 * mw + x1] - mask[y1 * mw + x0]) * wx
                    val alpha = BackgroundRemoverEngine.computeRefinedAlpha(top + (bot - top) * wy, cfg.threshold, cfg.feather, cfg.invertMask)
                    val idx = y * w + x
                    val px = src[idx]
                    val sr = (px ushr 16) and 0xFF
                    val sg = (px ushr 8) and 0xFF
                    val sb = px and 0xFF
                    val sa = (px ushr 24) and 0xFF
                    expected[idx] = when (cfg.fillMode) {
                        BackgroundFillMode.TRANSPARENT -> (((sa * alpha) / 255) shl 24) or (sr shl 16) or (sg shl 8) or sb
                        BackgroundFillMode.SOLID_COLOR -> {
                            val inv = 255 - alpha
                            (0xFF shl 24) or (((sr * alpha + solidR * inv) / 255) shl 16) or (((sg * alpha + solidG * inv) / 255) shl 8) or ((sb * alpha + solidB * inv) / 255)
                        }
                        BackgroundFillMode.BLUR_BG -> {
                            val bpx = bg[idx]
                            val inv = 255 - alpha
                            (0xFF shl 24) or (((sr * alpha + ((bpx ushr 16) and 0xFF) * inv) / 255) shl 16) or (((sg * alpha + ((bpx ushr 8) and 0xFF) * inv) / 255) shl 8) or ((sb * alpha + (bpx and 0xFF) * inv) / 255)
                        }
                    }
                }
            }

            val actual = IntArray(w * h)
            val srcRow = IntArray(w)
            val bgRow = IntArray(w)
            val outRow = IntArray(w)
            for (y in 0 until h) {
                src.copyInto(srcRow, 0, y * w, (y + 1) * w)
                bg.copyInto(bgRow, 0, y * w, (y + 1) * w)
                BackgroundRemoverEngine.compositeRow(srcRow, bgRow, outRow, y, w, h, mask, mw, mh, cfg)
                outRow.copyInto(actual, y * w)
            }
            assertTrue("Row-wise composite mismatch for $cfg", expected.contentEquals(actual))
        }
    }

    @Test
    fun memoryGuard_flags32MpOn192MbHeapAndPermitsLowerScale() {
        // 32MP (4896x6528) matches issue #24 real-world device report (~192 MB growth limit)
        assertTrue(4896L * 6528L <= BackgroundRemoverEngine.MAX_COMPOSITE_PIXELS)
        val est100 = BackgroundRemoverEngine.estimateExportWorkingSetBytes(
            width = 4896,
            height = 6528,
            hasBackgroundRemoval = true,
            hasBlurBackground = false,
            hasTransform = false
        )
        val max192Mb = 192L * 1024L * 1024L
        assertFalse(
            "32MP BG removal should trigger pre-flight guard on 192 MB heap (est=${est100 / (1024 * 1024)} MB)",
            BackgroundRemoverEngine.fitsInHeapBudget(est100, max192Mb, usedHeapBytes = 32L * 1024L * 1024L)
        )

        val est25 = BackgroundRemoverEngine.estimateExportWorkingSetBytes(
            width = 4896 / 4,
            height = 6528 / 4,
            hasBackgroundRemoval = true,
            hasBlurBackground = false,
            hasTransform = false
        )
        assertTrue(
            "25% scale should comfortably fit on 192 MB heap",
            BackgroundRemoverEngine.fitsInHeapBudget(est25, max192Mb, usedHeapBytes = 32L * 1024L * 1024L)
        )
    }

    @Test
    fun sampleBlurredRow_bilinearlyInterpolatesCompactBackdrop() {
        val bg = intArrayOf(
            0xFF000000.toInt(), 0xFFFF0000.toInt(),
            0xFF00FF00.toInt(), 0xFF0000FF.toInt()
        )
        val row = IntArray(3)
        // Middle row (y=1 of 3) hits halfway vertically between top (black, red) and bottom (green, blue)
        BackgroundRemoverEngine.sampleBlurredRow(bg, 2, 2, y = 1, targetWidth = 3, targetHeight = 3, outRow = row)
        assertEquals(0xFF008000.toInt(), row[0])
        assertEquals(0xFF800080.toInt(), row[2])
        assertEquals(0xFF404040.toInt(), row[1])
    }

    @Test
    fun compactMaskSnapshot_roundTripsAndIsImmutableCopy() {
        val original = com.example.core.image.SubjectAlphaMask(
            width = 4,
            height = 1,
            confidences = floatArrayOf(0f, 0.25f, 0.75f, 1f),
            engineLabel = "Manual"
        )
        val snap = original.toCompactSnapshot()
        // Mutating original in-place must NOT corrupt the saved undo snapshot
        original.paintStroke(0f, 0f, 1f, 0f, 0.5f, 0f, mutateInPlace = true)
        val restored = snap.toSubjectAlphaMask()
        assertEquals(0f, restored.confidences[0], 0.01f)
        assertEquals(0.25f, restored.confidences[1], 0.01f)
        assertEquals(0.75f, restored.confidences[2], 0.01f)
        assertEquals(1f, restored.confidences[3], 0.01f)
    }
}
