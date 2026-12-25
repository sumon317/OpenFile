package com.example

import com.example.core.image.HeifDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeifDecoderTest {

    @Test
    fun recommendedParallelism_capsLowRamAndSmallHeapDevicesToOne() {
        assertEquals(1, HeifDecoder.recommendedParallelism(isLowRamDevice = true, memoryClassMb = 256))
        assertEquals(1, HeifDecoder.recommendedParallelism(isLowRamDevice = false, memoryClassMb = 128))
        assertEquals(1, HeifDecoder.recommendedParallelism(isLowRamDevice = false, memoryClassMb = 192))
        assertEquals(2, HeifDecoder.recommendedParallelism(isLowRamDevice = false, memoryClassMb = 256))
        assertEquals(2, HeifDecoder.recommendedParallelism(isLowRamDevice = false, memoryClassMb = 512))
    }

    @Test
    fun isThumbnailRequest_identifiesThumbnailVsFullScreenSizes() {
        assertTrue(HeifDecoder.isThumbnailRequest(256, 256))
        assertTrue(HeifDecoder.isThumbnailRequest(360, 260))
        assertTrue(HeifDecoder.isThumbnailRequest(512, 512))
        assertFalse(HeifDecoder.isThumbnailRequest(1080, 1920))
        assertFalse(HeifDecoder.isThumbnailRequest(2048, 2048))
        assertFalse(HeifDecoder.isThumbnailRequest(0, 0))
    }

    @Test
    fun computeTargetSize_downscalesPreservingAspectWithoutUpscaling() {
        assertEquals(360 to 270, HeifDecoder.computeTargetSize(4000, 3000, 360, 360))
        assertEquals(256 to 192, HeifDecoder.computeTargetSize(4000, 3000, 256, 256))
        // Never upscales small images
        assertEquals(120 to 80, HeifDecoder.computeTargetSize(120, 80, 360, 360))
        // Guards zero/negative inputs
        assertEquals(1 to 1, HeifDecoder.computeTargetSize(0, 0, 256, 256))
    }

    @Test
    fun diskCacheKey_isDeterministicUniqueAndSafeHex() {
        val k1 = HeifDecoder.diskCacheKey("/storage/DCIM/photo.heic", 4_200_000L, 1700000000L, 256)
        val k2 = HeifDecoder.diskCacheKey("/storage/DCIM/photo.heic", 4_200_000L, 1700000000L, 256)
        val kDiffEdge = HeifDecoder.diskCacheKey("/storage/DCIM/photo.heic", 4_200_000L, 1700000000L, 384)
        val kDiffSize = HeifDecoder.diskCacheKey("/storage/DCIM/photo.heic", 4_200_001L, 1700000000L, 256)
        val kTraversal = HeifDecoder.diskCacheKey("../../../etc/passwd", 10L, 20L, 256)

        assertEquals(k1, k2)
        assertNotEquals(k1, kDiffEdge)
        assertNotEquals(k1, kDiffSize)
        assertTrue(k1.matches(Regex("^[a-f0-9]{32}$")))
        assertTrue(kTraversal.matches(Regex("^[a-f0-9]{32}$")))
    }
}
