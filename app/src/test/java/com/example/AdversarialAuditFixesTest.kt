package com.example

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import com.example.core.apps.AppIconOption
import com.example.core.document.PdfSmartDarkProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdversarialAuditFixesTest {

    @Test
    fun smartDark_darkensWhiteGutterAdjacentToFlatColoredSquares() {
        val w = 240
        val h = 160
        val src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            for (x in 0 until w) src.setPixel(x, y, AndroidColor.WHITE)
        }
        // Three flat colored squares surrounded by white paper (matching QA_Handbook.pdf page)
        fun fillRect(x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
            for (y in y0 until y1) {
                for (x in x0 until x1) src.setPixel(x, y, color)
            }
        }
        fillRect(24, 40, 80, 96, AndroidColor.rgb(219, 68, 55)) // red
        fillRect(92, 40, 148, 96, AndroidColor.rgb(52, 152, 219)) // blue
        fillRect(160, 40, 216, 96, AndroidColor.rgb(46, 204, 113)) // green
        assertEquals(AndroidColor.WHITE, src.getPixel(18, 60))

        val out = PdfSmartDarkProcessor.createSmartDarkBitmap(src)

        // White gutter right next to the red square (within 24px cell dilation halo) must darken,
        // NOT remain glaring bright white.
        val haloPx = out.getPixel(18, 60)
        val betweenSquaresPx = out.getPixel(86, 68)
        val farBgPx = out.getPixel(4, 4)

        assertTrue(
            "Expected halo next to flat colored square to darken (lum=${PdfSmartDarkProcessor.luminance(haloPx)})",
            PdfSmartDarkProcessor.luminance(haloPx) < 70
        )
        assertTrue(
            "Expected white gutter between flat squares to darken (lum=${PdfSmartDarkProcessor.luminance(betweenSquaresPx)})",
            PdfSmartDarkProcessor.luminance(betweenSquaresPx) < 70
        )
        assertTrue(
            "Expected far white background to darken (lum=${PdfSmartDarkProcessor.luminance(farBgPx)})",
            PdfSmartDarkProcessor.luminance(farBgPx) < 60
        )

        // Flat colored squares must still retain their distinct vivid hues
        val redPx = out.getPixel(52, 68)
        val bluePx = out.getPixel(120, 68)
        assertTrue("Red square should stay chromatic", PdfSmartDarkProcessor.saturation(redPx) > 80)
        assertTrue("Blue square should stay chromatic", PdfSmartDarkProcessor.saturation(bluePx) > 80)
        assertTrue("Red square R > B", AndroidColor.red(redPx) > AndroidColor.blue(redPx))
        assertTrue("Blue square B > R", AndroidColor.blue(bluePx) > AndroidColor.red(bluePx))
    }

    @Test
    fun appIconOption_allOptionsHaveNonBlankBadges() {
        val missing = AppIconOption.entries.filter { it.badge.isNullOrBlank() }.map { it.name }
        assertTrue("Expected every AppIconOption to have a badge pill, missing: $missing", missing.isEmpty())
    }

    @Test
    fun smartDark_stillProtectsWhiteInsideRichMultiColorPhotoBlock() {
        val w = 160
        val h = 160
        val src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // Simulate a varied photograph patch with many distinct hues + small white specular highlight inside
        for (y in 24 until 120) {
            for (x in 24 until 120) {
                val r = ((x * 5 + y * 3) % 220) + 20
                val g = ((x * 2 + y * 7) % 200) + 30
                val b = ((x * 9 + y * 1) % 210) + 25
                src.setPixel(x, y, AndroidColor.rgb(r, g, b))
            }
        }
        // Small white sky/highlight inside the photo
        for (y in 56 until 72) {
            for (x in 56 until 72) {
                src.setPixel(x, y, AndroidColor.WHITE)
            }
        }
        // Pure white paper border far from photo
        for (y in 0 until 20) {
            for (x in 0 until w) src.setPixel(x, y, AndroidColor.WHITE)
        }
        for (y in 120 until h) {
            for (x in 0 until w) src.setPixel(x, y, AndroidColor.WHITE)
        }

        val out = PdfSmartDarkProcessor.createSmartDarkBitmap(src)
        val insideHighlight = out.getPixel(64, 64)
        val farPaper = out.getPixel(10, 10)
        assertTrue(
            "Specular highlight inside rich photo should stay bright (lum=${PdfSmartDarkProcessor.luminance(insideHighlight)})",
            PdfSmartDarkProcessor.luminance(insideHighlight) > 180
        )
        assertTrue(
            "Paper outside photo should darken (lum=${PdfSmartDarkProcessor.luminance(farPaper)})",
            PdfSmartDarkProcessor.luminance(farPaper) < 60
        )
        assertEquals(false, src.isRecycled)
    }

    @Test
    fun smartDark_darkensNarrowWhiteGutterBetweenTwoRichPhotos() {
        val w = 168 // 7 cells of 24px: photo(0..2), white gutter(3), photo(4..6)
        val h = 96
        val src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) {
            for (x in 0 until w) src.setPixel(x, y, AndroidColor.WHITE)
        }
        fun paintPhoto(x0: Int, x1: Int) {
            for (y in 0 until h) {
                for (x in x0 until x1) {
                    val r = ((x * 7 + y * 5) % 210) + 25
                    val g = ((x * 3 + y * 11) % 195) + 30
                    val b = ((x * 13 + y * 2) % 205) + 25
                    src.setPixel(x, y, AndroidColor.rgb(r, g, b))
                }
            }
        }
        paintPhoto(0, 72)
        paintPhoto(96, 168)

        val out = PdfSmartDarkProcessor.createSmartDarkBitmap(src)
        val gutterPx = out.getPixel(84, 48)
        assertTrue(
            "Narrow 24px white gutter between two photos must darken (lum=${PdfSmartDarkProcessor.luminance(gutterPx)})",
            PdfSmartDarkProcessor.luminance(gutterPx) < 70
        )
    }
}
