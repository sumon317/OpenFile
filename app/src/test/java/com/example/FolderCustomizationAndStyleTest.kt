package com.example

import com.example.core.datastore.FolderCollageStyle
import com.example.core.datastore.FolderCustomization
import com.example.core.datastore.FolderCustomizationCodec
import com.example.core.media.FolderCollageCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FolderCustomizationAndStyleTest {

    @Test
    fun folderCollageStyles_includeScrapbookPolaroidCleanGridAndPeekingPocket() {
        val entries = FolderCollageStyle.entries
        assertEquals(3, entries.size)
        assertTrue(entries.contains(FolderCollageStyle.POLAROID_FOLDER))
        assertTrue(entries.contains(FolderCollageStyle.GRID))
        assertTrue(entries.contains(FolderCollageStyle.PEEKING_FOLDER))
        assertTrue(entries.all { it.label.isNotBlank() && it.subtitle.isNotBlank() })
    }

    @Test
    fun folderCustomizationCodec_normalizesKeysAndRoundTripsJson() {
        assertEquals("/storage/emulated/0/DCIM", FolderCustomizationCodec.normalizeKey("/storage/emulated/0/DCIM///"))
        assertEquals("/", FolderCustomizationCodec.normalizeKey("/"))

        val original = mapOf(
            "/storage/emulated/0/Trips/" to FolderCustomization(
                colorHex = 0xFFB85A17L,
                iconKey = "travel",
                customPhotoPaths = listOf("/a.jpg", "/b.jpg", "/c.jpg", "/d.jpg", "/ignored_5th.jpg")
            ),
            "/storage/emulated/0/Empty" to FolderCustomization() // should be omitted
        )

        val encoded = FolderCustomizationCodec.encode(original)
        val decoded = FolderCustomizationCodec.decode(encoded)

        assertEquals(1, decoded.size)
        val trips = decoded["/storage/emulated/0/Trips"]
        assertTrue(trips != null && trips.isCustomized)
        assertEquals(0xFFB85A17L, trips?.colorHex)
        assertEquals("travel", trips?.iconKey)
        assertEquals(listOf("/a.jpg", "/b.jpg", "/c.jpg", "/d.jpg"), trips?.customPhotoPaths)
        assertNull(decoded["/storage/emulated/0/Empty"])
    }

    @Test
    fun folderCustomization_isCustomizedReflectsAnyActiveOverride() {
        assertFalse(FolderCustomization().isCustomized)
        assertTrue(FolderCustomization(colorHex = 0xFF2563EBL).isCustomized)
        assertTrue(FolderCustomization(iconKey = "star").isCustomized)
        assertTrue(FolderCustomization(customPhotoPaths = listOf("/img.png")).isCustomized)
    }

    @Test
    fun listSelectableMediaInFolder_returnsOnlyVisibleImagesAndVideos() {
        val dir = Files.createTempDirectory("folder_custom_media").toFile()
        try {
            File(dir, "photo1.jpg").writeBytes(byteArrayOf(1))
            File(dir, "clip.mp4").writeBytes(byteArrayOf(2))
            File(dir, "notes.txt").writeText("ignored")
            File(dir, ".hidden.png").writeBytes(byteArrayOf(3))
            File(dir, "subfolder").mkdirs()

            val media = FolderCollageCache.listSelectableMediaInFolder(dir.absolutePath)
            val names = media.map { it.name }.toSet()
            assertEquals(setOf("photo1.jpg", "clip.mp4"), names)
        } finally {
            dir.deleteRecursively()
        }
    }
}
