package com.example.core.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Global SharedPreferences store for the PDF reader display theme (#58),
 * matching `EpubReadingPositionStore` for instant synchronous startup with zero white flash.
 */
object PdfReadingThemeStore {
    private const val PREFS_NAME = "openfile_pdf_prefs"
    private const val KEY_THEME = "global_pdf_theme"
    private const val KEY_POS_PREFIX = "pos_"

    fun loadThemeName(context: Context): String? =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME, null)

    fun saveThemeName(context: Context, themeName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, themeName)
            .apply()
    }

    fun loadPageIndex(context: Context, key: String): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_POS_PREFIX + key.hashCode().toUInt().toString(16), 0)
            .coerceAtLeast(0)

    fun savePageIndex(context: Context, key: String, pageIndex: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_POS_PREFIX + key.hashCode().toUInt().toString(16), pageIndex.coerceAtLeast(0))
            .apply()
    }
}

/**
 * Image-preserving Smart Dark Mode bitmap processor for rendered PDF pages (#58).
 *
 * Uses a coarse grid classifier to identify embedded photographs/illustrations (cells with
 * significant color saturation), dilates those cells by 1 tile to protect photo highlights and
 * shadows, then smoothly maps achromatic paper/text outside photo blocks to soft charcoal
 * (`#FFFFFF -> #1A1C20`, `#000000 -> #E6E8EC`) while keeping embedded images in natural color.
 */
object PdfSmartDarkProcessor {
    private const val CELL_PX = 24
    private const val SATURATION_THRESHOLD = 28
    private const val PHOTO_CELL_RATIO = 0.22f
    private const val BG_R = 26
    private const val BG_G = 28
    private const val BG_B = 32
    private const val FG_R = 230
    private const val FG_G = 232
    private const val FG_B = 236

    fun createSmartDarkBitmap(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return source
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val cols = (w + CELL_PX - 1) / CELL_PX
        val rows = (h + CELL_PX - 1) / CELL_PX
        val rawPhoto = BooleanArray(cols * rows)

        // Pass 1: Detect chromatic, multi-tone photographic/illustrated grid cells.
        // Flat solid vector blocks/badges stay chromatic in Pass 3 without triggering white-halo dilation.
        val bucketCounts = BooleanArray(512)
        for (cy in 0 until rows) {
            val yStart = cy * CELL_PX
            val yEnd = min(h, yStart + CELL_PX)
            for (cx in 0 until cols) {
                val xStart = cx * CELL_PX
                val xEnd = min(w, xStart + CELL_PX)
                var total = 0
                var chromatic = 0
                var distinctBuckets = 0
                java.util.Arrays.fill(bucketCounts, false)
                var y = yStart
                while (y < yEnd) {
                    val rowOff = y * w
                    var x = xStart
                    while (x < xEnd) {
                        val c = pixels[rowOff + x]
                        val r = (c ushr 16) and 0xFF
                        val g = (c ushr 8) and 0xFF
                        val b = c and 0xFF
                        val sat = max(r, max(g, b)) - min(r, min(g, b))
                        if (sat > SATURATION_THRESHOLD) chromatic++
                        val bucket = ((r ushr 5) shl 6) or ((g ushr 5) shl 3) or (b ushr 5)
                        if (!bucketCounts[bucket]) {
                            bucketCounts[bucket] = true
                            distinctBuckets++
                        }
                        total++
                        x += 2 // 2x stride keeps classification very fast on full pages
                    }
                    y += 2
                }
                if (total > 0 &&
                    (chromatic.toFloat() / total.toFloat()) >= PHOTO_CELL_RATIO &&
                    distinctBuckets >= 6
                ) {
                    rawPhoto[cy * cols + cx] = true
                }
            }
        }

        // Pass 2: Protect interior white highlights/skies enclosed by rich photo cells
        // without creating a bright white halo around photos or flat vector diagrams.
        val protectedPhoto = BooleanArray(cols * rows)
        for (cy in 0 until rows) {
            for (cx in 0 until cols) {
                val idx = cy * cols + cx
                if (rawPhoto[idx]) {
                    protectedPhoto[idx] = true
                    continue
                }
                val hasLeft = cx > 0 && rawPhoto[cy * cols + (cx - 1)]
                val hasRight = cx + 1 < cols && rawPhoto[cy * cols + (cx + 1)]
                val hasUp = cy > 0 && rawPhoto[(cy - 1) * cols + cx]
                val hasDown = cy + 1 < rows && rawPhoto[(cy + 1) * cols + cx]
                val orthogonalSides = (if (hasLeft) 1 else 0) + (if (hasRight) 1 else 0) +
                    (if (hasUp) 1 else 0) + (if (hasDown) 1 else 0)
                var neighborHits = 0
                for (dy in -1..1) {
                    val ny = cy + dy
                    if (ny !in 0 until rows) continue
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = cx + dx
                        if (nx !in 0 until cols) continue
                        if (rawPhoto[ny * cols + nx]) neighborHits++
                    }
                }
                // Require at least 3 orthogonal enclosing sides + 5 total neighbors so vertical or
                // horizontal <= 24px white gutters between adjacent photos darken smoothly to charcoal.
                protectedPhoto[idx] = orthogonalSides >= 3 && neighborHits >= 5
            }
        }

        // Pass 3: Transform pixels
        for (y in 0 until h) {
            val rowOff = y * w
            val cy = y / CELL_PX
            val cellRow = cy * cols
            for (x in 0 until w) {
                val c = pixels[rowOff + x]
                val a = c and 0xFF000000.toInt()
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val isPhoto = protectedPhoto[cellRow + (x / CELL_PX)]
                if (isPhoto) {
                    // Gently dim embedded photos ~6% so bright images don't glare in dark rooms
                    val nr = (r * 94) / 100
                    val ng = (g * 94) / 100
                    val nb = (b * 94) / 100
                    pixels[rowOff + x] = a or (nr shl 16) or (ng shl 8) or nb
                } else {
                    val maxC = max(r, max(g, b))
                    val minC = min(r, min(g, b))
                    val sat = maxC - minC
                    if (sat <= SATURATION_THRESHOLD) {
                        // Achromatic paper / text / gray borders: map white -> dark charcoal, black -> crisp light
                        val lum = (r * 77 + g * 150 + b * 29) ushr 8 // 0..255
                        val t = (255 - lum) / 255f // 0 for white bg, 1 for black text
                        val nr = (BG_R + (FG_R - BG_R) * t).toInt().coerceIn(0, 255)
                        val ng = (BG_G + (FG_G - BG_G) * t).toInt().coerceIn(0, 255)
                        val nb = (BG_B + (FG_B - BG_B) * t).toInt().coerceIn(0, 255)
                        pixels[rowOff + x] = a or (nr shl 16) or (ng shl 8) or nb
                    } else {
                        // Colored headings/links/badges: keep hue intact while preventing harsh dark-on-dark
                        val lum = (r * 77 + g * 150 + b * 29) ushr 8
                        val boost = if (lum < 95) {
                            // Lift very dark colored ink so links/headings stay readable on charcoal
                            val delta = (95 - lum) * 0.9f
                            floatArrayOf(
                                (r + delta).coerceAtMost(255f),
                                (g + delta).coerceAtMost(255f),
                                (b + delta).coerceAtMost(255f)
                            )
                        } else {
                            floatArrayOf(r.toFloat(), g.toFloat(), b.toFloat())
                        }
                        pixels[rowOff + x] = a or
                            (boost[0].toInt() shl 16) or
                            (boost[1].toInt() shl 8) or
                            boost[2].toInt()
                    }
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /** Convenience luminance helper used in tests to confirm white darkened and black lightened. */
    fun luminance(argb: Int): Int {
        val r = Color.red(argb)
        val g = Color.green(argb)
        val b = Color.blue(argb)
        return (r * 77 + g * 150 + b * 29) ushr 8
    }

    /** Convenience saturation helper used in tests. */
    fun saturation(argb: Int): Int {
        val r = Color.red(argb)
        val g = Color.green(argb)
        val b = Color.blue(argb)
        return abs(max(r, max(g, b)) - min(r, min(g, b)))
    }
}
