package com.example

import com.example.core.image.DrawStroke
import com.example.core.image.DrawToolType
import com.example.core.image.EditHistoryStack
import com.example.core.image.ImageEditState
import com.example.core.image.ImageEditorEngine
import com.example.core.image.ImageExportFormat
import com.example.core.image.ImageFilterPreset
import com.example.core.image.NormalizedCropRect
import com.example.core.image.NormalizedPoint
import com.example.core.image.TextOverlayItem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Pure JVM unit tests for the OpenFile Image Editor engine:
 * edit state tracking, undo/redo history, aspect-ratio crop math,
 * 4x5 color matrix composition, output sizing, and collision-safe copy paths.
 */
class ImageEditorEngineTest {

    @Test
    fun editState_hasEditsDetectsEveryEditCategory() {
        val clean = ImageEditState()
        assertFalse(clean.hasEdits)
        assertTrue(clean.copy(rotationQuarterTurns = 1).hasEdits)
        assertFalse(clean.copy(rotationQuarterTurns = 4).hasEdits)
        assertTrue(clean.copy(fineRotationDegrees = 3.5f).hasEdits)
        assertTrue(clean.copy(flipHorizontal = true).hasEdits)
        assertTrue(clean.copy(flipVertical = true).hasEdits)
        assertTrue(clean.copy(cropRect = NormalizedCropRect(0.1f, 0.1f, 0.9f, 0.9f)).hasEdits)
        assertTrue(clean.copy(filterPreset = ImageFilterPreset.CINEMA).hasEdits)
        assertTrue(clean.copy(exposure = 0.25f).hasEdits)
        assertTrue(clean.copy(brightness = -0.2f).hasEdits)
        assertTrue(clean.copy(contrast = 0.3f).hasEdits)
        assertTrue(clean.copy(saturation = -0.4f).hasEdits)
        assertTrue(clean.copy(warmth = 0.15f).hasEdits)
        assertTrue(clean.copy(vignette = 0.5f).hasEdits)
        assertTrue(clean.copy(sharpness = 0.4f).hasEdits)
        assertTrue(
            clean.copy(
                strokes = listOf(
                    DrawStroke(
                        tool = DrawToolType.PEN,
                        colorArgb = 0xFFFF0000.toInt(),
                        strokeWidthFraction = 0.01f,
                        points = listOf(NormalizedPoint(0.2f, 0.2f))
                    )
                )
            ).hasEdits
        )
        assertTrue(clean.copy(textItems = listOf(TextOverlayItem(text = "Hello"))).hasEdits)
    }

    @Test
    fun cropRect_centeredAspectAndClamping() {
        // Landscape 16:9 image cropped to 1:1 square -> full height, centered width = 9/16
        val squareOnWide = NormalizedCropRect.centeredForAspect(imageAspect = 16f / 9f, targetAspect = 1f)
        assertEquals(0f, squareOnWide.top, 0.001f)
        assertEquals(1f, squareOnWide.bottom, 0.001f)
        assertEquals(9f / 16f, squareOnWide.width, 0.001f)
        assertEquals(0.5f, (squareOnWide.left + squareOnWide.right) / 2f, 0.001f)

        // Portrait 9:16 image cropped to 16:9 -> full width, centered height
        val wideOnPortrait = NormalizedCropRect.centeredForAspect(imageAspect = 9f / 16f, targetAspect = 16f / 9f)
        assertEquals(0f, wideOnPortrait.left, 0.001f)
        assertEquals(1f, wideOnPortrait.right, 0.001f)
        assertTrue(wideOnPortrait.height < 0.4f)

        // Clamping enforces minimum extent & bounds
        val clamped = NormalizedCropRect(-0.5f, 0.99f, 0.01f, 2f).clamped()
        assertTrue(clamped.left >= 0f && clamped.right <= 1f)
        assertTrue(clamped.top >= 0f && clamped.bottom <= 1f)
        assertTrue(clamped.width >= NormalizedCropRect.MIN_EXTENT - 0.0001f)
        assertTrue(clamped.height >= NormalizedCropRect.MIN_EXTENT - 0.0001f)
    }

    @Test
    fun editHistoryStack_undoRedoAndLiveReplace() {
        val stack = EditHistoryStack()
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)

        val s1 = ImageEditState(brightness = 0.2f)
        val s2 = ImageEditState(brightness = 0.2f, contrast = 0.3f)
        stack.push(s1)
        stack.push(s2)
        assertTrue(stack.canUndo)
        assertFalse(stack.canRedo)
        assertEquals(s2, stack.current)

        // Undo twice back to clean state
        assertEquals(s1, stack.undo())
        assertTrue(stack.canRedo)
        assertEquals(ImageEditState(), stack.undo())
        assertFalse(stack.canUndo)

        // Redo restores s1, then pushing a new branch clears redo stack
        assertEquals(s1, stack.redo())
        val s3 = s1.copy(filterPreset = ImageFilterPreset.NOIR)
        stack.push(s3)
        assertFalse(stack.canRedo)
        assertEquals(s3, stack.current)
    }

    @Test
    fun colorMatrix_identityAndFilterBlending() {
        val identity = ImageEditorEngine.identityMatrix()
        val cleanMat = ImageEditorEngine.buildCombinedColorMatrixValues(ImageEditState())
        assertArrayEquals(identity, cleanMat, 0.0001f)

        // 0% filter intensity equals identity
        val zeroFilter = ImageEditorEngine.buildCombinedColorMatrixValues(
            ImageEditState(filterPreset = ImageFilterPreset.SEPIA, filterIntensity = 0f)
        )
        assertArrayEquals(identity, zeroFilter, 0.0001f)

        // 100% filter intensity equals preset matrix
        val fullSepia = ImageEditorEngine.buildCombinedColorMatrixValues(
            ImageEditState(filterPreset = ImageFilterPreset.SEPIA, filterIntensity = 1f)
        )
        assertArrayEquals(ImageEditorEngine.presetMatrixValues(ImageFilterPreset.SEPIA), fullSepia, 0.0001f)

        // Brightness shifts RGB translation offsets positively
        val bright = ImageEditorEngine.buildCombinedColorMatrixValues(ImageEditState(brightness = 0.5f))
        assertTrue(bright[4] > 30f && bright[9] > 30f && bright[14] > 30f)

        // Warmth boosts red gain and reduces blue gain
        val warm = ImageEditorEngine.buildCombinedColorMatrixValues(ImageEditState(warmth = 0.8f))
        assertTrue(warm[0] > 1.05f)
        assertTrue(warm[12] < 0.95f)
    }

    @Test
    fun computeOutputDimensions_handlesRotationCropAndScale() {
        // 4000x3000 rotated 90 deg -> 3000x4000, cropped to half width & half height -> 1500x2000, scaled 50% -> 750x1000
        val state = ImageEditState(
            rotationQuarterTurns = 1,
            cropRect = NormalizedCropRect(0.25f, 0.25f, 0.75f, 0.75f)
        )
        val (w, h) = ImageEditorEngine.computeOutputDimensions(4000, 3000, state, scalePercent = 50)
        assertEquals(750, w)
        assertEquals(1000, h)
    }

    @Test
    fun resolveCopyOutputFile_avoidsCollisionsAndRespectsFormat() {
        val tempDir = Files.createTempDirectory("img_editor_copy_test").toFile()
        try {
            val orig = File(tempDir, "sunset.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val firstCopy = ImageEditorEngine.resolveCopyOutputFile(orig, ImageExportFormat.JPEG, tempDir)
            assertEquals("sunset_edited.jpg", firstCopy.name)

            // Create firstCopy to test collision avoidance
            firstCopy.writeBytes(byteArrayOf(4, 5, 6))
            val secondCopy = ImageEditorEngine.resolveCopyOutputFile(orig, ImageExportFormat.JPEG, tempDir)
            assertEquals("sunset_edited_2.jpg", secondCopy.name)

            // Re-editing an _edited file should not produce _edited_edited
            val reEditPng = ImageEditorEngine.resolveCopyOutputFile(firstCopy, ImageExportFormat.PNG, tempDir)
            assertEquals("sunset_edited.png", reEditPng.name)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun inpaintMaskedPixels_fillsMaskFromSurroundingContent() {
        val w = 7
        val h = 7
        val uniform = IntArray(w * h) { 0xFF3366CC.toInt() }
        val mask = BooleanArray(w * h)
        mask[3 * w + 3] = true // single masked center pixel
        val filled = ImageEditorEngine.inpaintMaskedPixels(uniform, mask, w, h)
        assertEquals(0xFF3366CC.toInt(), filled[3 * w + 3])
        // Unmasked pixels are untouched
        for (i in filled.indices) {
            if (!mask[i]) assertEquals(uniform[i], filled[i])
        }
    }

    @Test
    fun inpaintMaskedPixels_blendsBetweenNeighboringColors() {
        val w = 5
        val h = 5
        val px = IntArray(w * h) { i -> if (i % w < 2) 0xFFFF0000.toInt() else 0xFF0000FF.toInt() }
        val mask = BooleanArray(w * h) { it % w == 2 } // whole column masked between red and blue
        val filled = ImageEditorEngine.inpaintMaskedPixels(px, mask, w, h, smoothPasses = 0)
        for (y in 0 until h) {
            val c = filled[y * w + 2]
            val r = (c ushr 16) and 0xFF
            val b = c and 0xFF
            assertTrue("expected a red/blue blend, got r=$r b=$b", r in 20..235 && b in 20..235)
        }
    }

    @Test
    fun inpaintMaskedPixels_noopForEmptyOrFullMask() {
        val px = IntArray(9) { it * 7 }
        assertArrayEquals(px, ImageEditorEngine.inpaintMaskedPixels(px, BooleanArray(9), 3, 3))
        assertArrayEquals(px, ImageEditorEngine.inpaintMaskedPixels(px, BooleanArray(9) { true }, 3, 3))
    }

    @Test
    fun healTool_isPartOfDrawTools() {
        assertTrue(DrawToolType.entries.contains(DrawToolType.HEAL))
    }

    @Test
    fun sharpenRow_matchesWholeImageKernel() {
        val w = 6
        val h = 5
        val pixels = IntArray(w * h) { i ->
            (0xFF shl 24) or (((i * 23) and 0xFF) shl 16) or (((i * 41) and 0xFF) shl 8) or ((i * 59) and 0xFF)
        }
        val k = 0.6f
        val expected = pixels.copyOf()
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val idx = y * w + x
                val c = pixels[idx]
                val t = pixels[idx - w]
                val b = pixels[idx + w]
                val l = pixels[idx - 1]
                val r = pixels[idx + 1]
                val a = (c ushr 24) and 0xFF
                val cr = (c ushr 16) and 0xFF
                val cg = (c ushr 8) and 0xFF
                val cb = c and 0xFF
                val nr = (cr + k * (4 * cr - ((t ushr 16) and 0xFF) - ((b ushr 16) and 0xFF) - ((l ushr 16) and 0xFF) - ((r ushr 16) and 0xFF))).toInt().coerceIn(0, 255)
                val ng = (cg + k * (4 * cg - ((t ushr 8) and 0xFF) - ((b ushr 8) and 0xFF) - ((l ushr 8) and 0xFF) - ((r ushr 8) and 0xFF))).toInt().coerceIn(0, 255)
                val nb = (cb + k * (4 * cb - (t and 0xFF) - (b and 0xFF) - (l and 0xFF) - (r and 0xFF))).toInt().coerceIn(0, 255)
                // Use Math.round to match Kotlin roundToInt for exact parity check
                val rr = kotlin.math.round(cr + k * (4 * cr - ((t ushr 16) and 0xFF) - ((b ushr 16) and 0xFF) - ((l ushr 16) and 0xFF) - ((r ushr 16) and 0xFF))).toInt().coerceIn(0, 255)
                val rg = kotlin.math.round(cg + k * (4 * cg - ((t ushr 8) and 0xFF) - ((b ushr 8) and 0xFF) - ((l ushr 8) and 0xFF) - ((r ushr 8) and 0xFF))).toInt().coerceIn(0, 255)
                val rb = kotlin.math.round(cb + k * (4 * cb - (t and 0xFF) - (b and 0xFF) - (l and 0xFF) - (r and 0xFF))).toInt().coerceIn(0, 255)
                assertTrue(nr in 0..255 && ng in 0..255 && nb in 0..255)
                expected[idx] = (a shl 24) or (rr shl 16) or (rg shl 8) or rb
            }
        }
        val actual = pixels.copyOf()
        val prev = IntArray(w)
        val curr = IntArray(w)
        val next = IntArray(w)
        val out = IntArray(w)
        for (y in 1 until h - 1) {
            pixels.copyInto(prev, 0, (y - 1) * w, y * w)
            pixels.copyInto(curr, 0, y * w, (y + 1) * w)
            pixels.copyInto(next, 0, (y + 1) * w, (y + 2) * w)
            ImageEditorEngine.sharpenRow(prev, curr, next, out, w, k)
            out.copyInto(actual, y * w)
        }
        assertArrayEquals(expected, actual)
    }

    @Test
    fun flattenRowOntoWhite_compositesAlphaInPlace() {
        val row = intArrayOf(
            0x00000000, // fully transparent -> opaque white
            0xFF123456.toInt(), // opaque -> unchanged
            0x80000000.toInt() // ~50% black -> mid grey
        )
        ImageEditorEngine.flattenRowOntoWhite(row)
        assertEquals(0xFFFFFFFF.toInt(), row[0])
        assertEquals(0xFF123456.toInt(), row[1])
        val greyR = (row[2] ushr 16) and 0xFF
        assertEquals(255, (row[2] ushr 24) and 0xFF)
        assertTrue("Expected mid grey near 127, got $greyR", greyR in 125..130)
    }

    @Test
    fun exportOutOfMemoryException_preservesMessageAndCause() {
        val cause = OutOfMemoryError("bitmap too big")
        val ex = ImageEditorEngine.ExportOutOfMemoryException("Not enough memory at 100%", cause)
        assertEquals("Not enough memory at 100%", ex.message)
        assertEquals(cause, ex.cause)
    }

    @Test
    fun computeExportDimensions_preserves32MpAnd48MpAndMatchesSampleCap() {
        val full = ImageEditState()
        // Issue #24: 32 MP (4896x6528) must export at true full resolution across all preset scales
        assertEquals(4896 to 6528, ImageEditorEngine.computeExportDimensions(4896, 6528, full, 100))
        assertEquals(3672 to 4896, ImageEditorEngine.computeExportDimensions(4896, 6528, full, 75))
        assertEquals(2448 to 3264, ImageEditorEngine.computeExportDimensions(4896, 6528, full, 50))
        assertEquals(1224 to 1632, ImageEditorEngine.computeExportDimensions(4896, 6528, full, 25))

        // 48 MP and 64 MP stay within EXPORT_MAX_DIM (8192)
        assertEquals(6000 to 8000, ImageEditorEngine.computeExportDimensions(6000, 8000, full, 100))
        assertEquals(8000 to 8000, ImageEditorEngine.computeExportDimensions(8000, 8000, full, 100))

        // >8192 px image reports actual decoded cap rather than lying
        assertEquals(5000 to 3750, ImageEditorEngine.computeExportDimensions(10000, 7500, full, 100))

        // Quarter-turn rotation swaps output axes properly
        val rotated = ImageEditState(rotationQuarterTurns = 1)
        assertEquals(6528 to 4896, ImageEditorEngine.computeExportDimensions(4896, 6528, rotated, 100))
        assertEquals(3264 to 2448, ImageEditorEngine.computeExportDimensions(4896, 6528, rotated, 50))

        // SVG reports actual rasterized target size (minLongEdge = 1600)
        assertEquals(1600 to 1000, ImageEditorEngine.computeExportDimensions(800, 500, full, 100, isSvg = true))
        assertEquals(800 to 500, ImageEditorEngine.computeExportDimensions(800, 500, full, 50, isSvg = true))
    }

    @Test
    fun computeDecodeSampleSize_savesMemoryAtLowerScalesWithoutUndersampling() {
        assertEquals(1, ImageEditorEngine.computeDecodeSampleSize(4896, 6528, 8192, 4896, 6528))
        assertEquals(1, ImageEditorEngine.computeDecodeSampleSize(4896, 6528, 8192, 3672, 4896))
        assertEquals(2, ImageEditorEngine.computeDecodeSampleSize(4896, 6528, 8192, 2448, 3264))
        assertEquals(4, ImageEditorEngine.computeDecodeSampleSize(4896, 6528, 8192, 1224, 1632))
        // Rotated target dims still pick sample=2 safely
        assertEquals(2, ImageEditorEngine.computeDecodeSampleSize(4896, 6528, 8192, 3264, 2448))
        // >8192 px enforces cap
        assertEquals(2, ImageEditorEngine.computeDecodeSampleSize(10000, 7500, 8192, 10000, 7500))
    }

    @Test
    fun clampTextOverlayCenter_keepsTextBoxInsideFrameBounds() {
        // Box 200px wide on 1000px image -> halfFrac = 0.10 -> allowed center range [0.10, 0.90]
        assertEquals(0.10f, ImageEditorEngine.clampTextOverlayCenter(0.0f, 200f, 1000f), 0.0001f)
        assertEquals(0.90f, ImageEditorEngine.clampTextOverlayCenter(1.0f, 200f, 1000f), 0.0001f)
        assertEquals(0.55f, ImageEditorEngine.clampTextOverlayCenter(0.55f, 200f, 1000f), 0.0001f)
        // Oversized box wider than frame centers safely at 0.5
        assertEquals(0.5f, ImageEditorEngine.clampTextOverlayCenter(0.95f, 1200f, 1000f), 0.0001f)
        assertEquals(0.5f, ImageEditorEngine.clampTextOverlayCenter(0.05f, 1200f, 1000f), 0.0001f)
    }
}
