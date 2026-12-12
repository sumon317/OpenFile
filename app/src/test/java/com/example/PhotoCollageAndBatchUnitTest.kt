package com.example

import com.example.core.image.CollageLayoutPreset
import com.example.core.image.MultiPhotoBatchEngine
import com.example.core.image.PdfOrientationOption
import com.example.core.image.PdfPageSizeOption
import com.example.core.image.PhotoCollageEngine
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.ui.components.isPhotoFileReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoCollageAndBatchUnitTest {

    @Test
    fun collageLayoutPresets_containsExactly20DistinctValidLayouts() {
        val presets = CollageLayoutPreset.entries
        assertEquals(20, presets.size)
        assertEquals(20, presets.map { it.displayName }.toSet().size)

        presets.forEach { preset ->
            assertTrue("${preset.name} must have >= 2 slots", preset.slotCount >= 2)
            preset.slots.forEach { slot ->
                assertTrue(slot.left >= 0f && slot.left < slot.right && slot.right <= 1.001f)
                assertTrue(slot.top >= 0f && slot.top < slot.bottom && slot.bottom <= 1.001f)
            }
        }
    }

    @Test
    fun collageLayoutPresets_recommendedForCount_mapsSensibly() {
        assertEquals(CollageLayoutPreset.SIDE_BY_SIDE, CollageLayoutPreset.recommendedForCount(2))
        assertEquals(CollageLayoutPreset.LEFT_HERO_TWO, CollageLayoutPreset.recommendedForCount(3))
        assertEquals(CollageLayoutPreset.CLASSIC_2X2, CollageLayoutPreset.recommendedForCount(4))
        assertEquals(CollageLayoutPreset.TWO_TOP_THREE_BOTTOM, CollageLayoutPreset.recommendedForCount(5))
        assertEquals(CollageLayoutPreset.BENTO_SIX, CollageLayoutPreset.recommendedForCount(6))
        assertEquals(CollageLayoutPreset.GRID_3X3, CollageLayoutPreset.recommendedForCount(9))
    }

    @Test
    fun computeSlotPixelRect_keepsAllSlotsInsideCanvasBounds() {
        val canvasW = 1080f
        val canvasH = 1350f
        CollageLayoutPreset.entries.forEach { preset ->
            preset.slots.forEach { slot ->
                val bounds = PhotoCollageEngine.computeSlotPixelBounds(
                    slot = slot,
                    canvasWidth = canvasW,
                    canvasHeight = canvasH,
                    outerPaddingFraction = 0.03f,
                    spacingFraction = 0.02f
                )
                assertTrue(bounds.left >= 0f)
                assertTrue(bounds.top >= 0f)
                assertTrue(bounds.right <= canvasW + 1f)
                assertTrue(bounds.bottom <= canvasH + 1f)
                assertTrue(bounds.width > 4f)
                assertTrue(bounds.height > 4f)
            }
        }
    }

    @Test
    fun computePdfPageDimensions_respectsPageSizeAndAutoOrientation() {
        // Landscape photo on A4 Auto -> landscape A4 (842 x 595)
        val (wAutoLand, hAutoLand) = MultiPhotoBatchEngine.computePdfPageDimensions(
            imageWidth = 4000,
            imageHeight = 2000,
            pageSize = PdfPageSizeOption.A4,
            orientation = PdfOrientationOption.AUTO
        )
        assertEquals(842, wAutoLand)
        assertEquals(595, hAutoLand)

        // Portrait photo on A4 Auto -> portrait A4 (595 x 842)
        val (wAutoPort, hAutoPort) = MultiPhotoBatchEngine.computePdfPageDimensions(
            imageWidth = 2000,
            imageHeight = 4000,
            pageSize = PdfPageSizeOption.A4,
            orientation = PdfOrientationOption.AUTO
        )
        assertEquals(595, wAutoPort)
        assertEquals(842, hAutoPort)

        // Fit-to-Image preserves aspect ratio within 1080pt max edge
        val (wFit, hFit) = MultiPhotoBatchEngine.computePdfPageDimensions(
            imageWidth = 2160,
            imageHeight = 1080,
            pageSize = PdfPageSizeOption.FIT_IMAGE,
            orientation = PdfOrientationOption.AUTO
        )
        assertEquals(1080, wFit)
        assertEquals(540, hFit)
    }

    @Test
    fun isPhotoFileReference_identifiesImagesCorrectly() {
        val jpg = FileReference(ProviderType.LOCAL, "/tmp/a.jpg", "a.jpg", "/tmp", false, 100L)
        val webp = FileReference(ProviderType.LOCAL, "/tmp/b.webp", "b.webp", "/tmp", false, 100L)
        val pdf = FileReference(ProviderType.LOCAL, "/tmp/c.pdf", "c.pdf", "/tmp", false, 100L)
        val folder = FileReference(ProviderType.LOCAL, "/tmp/pics.jpg", "pics.jpg", "/tmp", true, 0L)

        assertTrue(isPhotoFileReference(jpg))
        assertTrue(isPhotoFileReference(webp))
        assertFalse(isPhotoFileReference(pdf))
        assertFalse(isPhotoFileReference(folder))
    }
}
