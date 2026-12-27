package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.core.apps.AppIconOption
import com.example.core.document.PdfChapterItem
import com.example.core.document.PdfOutlineExtractor
import com.example.core.document.PdfReadingThemeStore
import com.example.core.document.PdfSmartDarkProcessor
import com.example.ui.components.PdfReadingTheme
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitWidthDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Issues56And58And60Test {

    // ---- #56 ----

    @Test
    fun borderlessCutoutIconOption_isRegistered() {
        assertEquals("com.example.LauncherCutout", AppIconOption.BORDERLESS_CUTOUT.aliasClassName)
        assertEquals("Borderless Cutout", AppIconOption.BORDERLESS_CUTOUT.label)
        assertEquals(AppIconOption.BORDERLESS_CUTOUT, AppIconOption.fromNameOrDefault("BORDERLESS_CUTOUT"))
    }

    // ---- #58 ----

    @Test
    fun pdfReadingThemeStore_persistsThemeAndPagePosition() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        PdfReadingThemeStore.saveThemeName(ctx, PdfReadingTheme.SMART_DARK.name)
        assertEquals(PdfReadingTheme.SMART_DARK.name, PdfReadingThemeStore.loadThemeName(ctx))

        PdfReadingThemeStore.savePageIndex(ctx, "/sdcard/book.pdf", 14)
        assertEquals(14, PdfReadingThemeStore.loadPageIndex(ctx, "/sdcard/book.pdf"))
        PdfReadingThemeStore.saveThemeName(ctx, PdfReadingTheme.DAY.name)
    }

    @Test
    fun pdfSmartDarkProcessor_darkensPaperLightensTextAndPreservesPhotoColors() {
        // 120x120 synthetic page: white paper, black text pixel cluster, and a saturated crimson photo block
        val src = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.WHITE)
        // Black text stroke near top-left (away from photo block)
        for (y in 8..16) {
            for (x in 8..40) src.setPixel(x, y, Color.BLACK)
        }
        // Saturated photo block near bottom-right (x=60..119, y=60..119)
        val photoColor = Color.rgb(210, 60, 45)
        for (y in 60 until 120) {
            for (x in 60 until 120) src.setPixel(x, y, photoColor)
        }

        val out = PdfSmartDarkProcessor.createSmartDarkBitmap(src)

        val bgLum = PdfSmartDarkProcessor.luminance(out.getPixel(5, 110))
        val textLum = PdfSmartDarkProcessor.luminance(out.getPixel(20, 12))
        val photoOut = out.getPixel(90, 90)

        assertTrue("White background should become dark charcoal (lum=$bgLum)", bgLum < 60)
        assertTrue("Black text should become bright legible text (lum=$textLum)", textLum > 190)
        assertTrue(
            "Embedded photo color should stay strongly red-dominant, got r=${Color.red(photoOut)} g=${Color.green(photoOut)} b=${Color.blue(photoOut)}",
            Color.red(photoOut) > 170 && Color.green(photoOut) < 80 && Color.blue(photoOut) < 70
        )
    }

    // ---- #60 ----

    @Test
    fun pdfOutlineExtractor_extractsNestedBookmarksAndHandlesEmpty() {
        PDDocument().use { emptyDoc ->
            emptyDoc.addPage(PDPage())
            assertTrue(PdfOutlineExtractor.extractFromDocument(emptyDoc).isEmpty())
        }

        PDDocument().use { doc ->
            val p0 = PDPage().also { doc.addPage(it) }
            val p1 = PDPage().also { doc.addPage(it) }
            val p2 = PDPage().also { doc.addPage(it) }

            val outline = PDDocumentOutline()
            doc.documentCatalog.documentOutline = outline

            val ch1 = PDOutlineItem().apply {
                title = "Chapter 1"
                destination = PDPageFitWidthDestination().apply { page = p0 }
            }
            val sec1 = PDOutlineItem().apply {
                title = "Section 1.1"
                destination = PDPageFitWidthDestination().apply { page = p1 }
            }
            ch1.addLast(sec1)
            val ch2 = PDOutlineItem().apply {
                title = "Chapter 2"
                destination = PDPageFitWidthDestination().apply { page = p2 }
            }
            outline.addLast(ch1)
            outline.addLast(ch2)

            val items = PdfOutlineExtractor.extractFromDocument(doc)
            assertEquals(
                listOf(
                    PdfChapterItem("Chapter 1", 0, 0),
                    PdfChapterItem("Section 1.1", 1, 1),
                    PdfChapterItem("Chapter 2", 2, 0)
                ),
                items
            )
            assertEquals(0, PdfOutlineExtractor.findActiveChapterIndex(items, 0))
            assertEquals(1, PdfOutlineExtractor.findActiveChapterIndex(items, 1))
            assertEquals(2, PdfOutlineExtractor.findActiveChapterIndex(items, 2))
        }
    }
}
