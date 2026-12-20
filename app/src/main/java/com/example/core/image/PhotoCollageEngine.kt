package com.example.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Normalized cell rectangle (0f..1f in canvas content coordinates) for a photo collage slot.
 */
data class CollageSlotRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val isCircle: Boolean = false,
    val isPolaroid: Boolean = false,
    val tiltDegrees: Float = 0f
) {
    val width: Float get() = (right - left).coerceAtLeast(0.01f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.01f)
}

enum class CollageAspectRatio(val label: String, val ratio: Float) {
    SQUARE("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    STORY_9_16("9:16", 9f / 16f),
    PHOTO_3_2("3:2", 3f / 2f),
    WIDE_16_9("16:9", 16f / 9f),
    PRINT_A4("A4", 210f / 297f)
}

enum class CollageFitMode(val label: String) {
    COVER("Fill"),
    CONTAIN("Fit")
}

/**
 * 20 curated Photo Collage layouts spanning 2-photo duos, 3-photo trios, 4-photo grids,
 * 5-photo features, 6-photo mosaics, 9-photo grids, spotlight circles, and Polaroid frames.
 */
enum class CollageLayoutPreset(
    val displayName: String,
    val category: String,
    val slots: List<CollageSlotRect>
) {
    // 1
    SIDE_BY_SIDE(
        displayName = "Side by Side",
        category = "2 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.5f, 1f),
            CollageSlotRect(0.5f, 0f, 1f, 1f)
        )
    ),
    // 2
    STACKED_DUO(
        displayName = "Stacked Duo",
        category = "2 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 1f, 0.5f),
            CollageSlotRect(0f, 0.5f, 1f, 1f)
        )
    ),
    // 3
    HERO_STRIP_DUO(
        displayName = "Hero + Strip",
        category = "2 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.68f, 1f),
            CollageSlotRect(0.68f, 0f, 1f, 1f)
        )
    ),
    // 4
    PIP_INSET_DUO(
        displayName = "Picture Inset",
        category = "2 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 1f, 1f),
            CollageSlotRect(0.56f, 0.56f, 0.96f, 0.96f)
        )
    ),
    // 5
    TRIPLE_COLUMNS(
        displayName = "3 Columns",
        category = "3 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 1f / 3f, 1f),
            CollageSlotRect(1f / 3f, 0f, 2f / 3f, 1f),
            CollageSlotRect(2f / 3f, 0f, 1f, 1f)
        )
    ),
    // 6
    TRIPLE_ROWS(
        displayName = "3 Rows",
        category = "3 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 1f, 1f / 3f),
            CollageSlotRect(0f, 1f / 3f, 1f, 2f / 3f),
            CollageSlotRect(0f, 2f / 3f, 1f, 1f)
        )
    ),
    // 7
    LEFT_HERO_TWO(
        displayName = "Left Hero + 2",
        category = "3 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.58f, 1f),
            CollageSlotRect(0.58f, 0f, 1f, 0.5f),
            CollageSlotRect(0.58f, 0.5f, 1f, 1f)
        )
    ),
    // 8
    TOP_HERO_TWO(
        displayName = "Top Banner + 2",
        category = "3 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 1f, 0.58f),
            CollageSlotRect(0f, 0.58f, 0.5f, 1f),
            CollageSlotRect(0.5f, 0.58f, 1f, 1f)
        )
    ),
    // 9
    BOTTOM_HERO_TWO(
        displayName = "2 Top + Hero",
        category = "3 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.5f, 0.42f),
            CollageSlotRect(0.5f, 0f, 1f, 0.42f),
            CollageSlotRect(0f, 0.42f, 1f, 1f)
        )
    ),
    // 10
    CLASSIC_2X2(
        displayName = "2×2 Classic",
        category = "4 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.5f, 0.5f),
            CollageSlotRect(0.5f, 0f, 1f, 0.5f),
            CollageSlotRect(0f, 0.5f, 0.5f, 1f),
            CollageSlotRect(0.5f, 0.5f, 1f, 1f)
        )
    ),
    // 11
    FOUR_FILMSTRIP(
        displayName = "4-Strip Film",
        category = "4 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.25f, 1f),
            CollageSlotRect(0.25f, 0f, 0.50f, 1f),
            CollageSlotRect(0.50f, 0f, 0.75f, 1f),
            CollageSlotRect(0.75f, 0f, 1f, 1f)
        )
    ),
    // 12
    HERO_LEFT_THREE(
        displayName = "Hero + 3 Side",
        category = "4 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.62f, 1f),
            CollageSlotRect(0.62f, 0f, 1f, 1f / 3f),
            CollageSlotRect(0.62f, 1f / 3f, 1f, 2f / 3f),
            CollageSlotRect(0.62f, 2f / 3f, 1f, 1f)
        )
    ),
    // 13
    TOP_HERO_THREE(
        displayName = "Top Hero + 3",
        category = "4 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 1f, 0.60f),
            CollageSlotRect(0f, 0.60f, 1f / 3f, 1f),
            CollageSlotRect(1f / 3f, 0.60f, 2f / 3f, 1f),
            CollageSlotRect(2f / 3f, 0.60f, 1f, 1f)
        )
    ),
    // 14
    EDITORIAL_QUAD(
        displayName = "Editorial Split",
        category = "4 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.60f, 0.58f),
            CollageSlotRect(0.60f, 0f, 1f, 0.42f),
            CollageSlotRect(0f, 0.58f, 0.40f, 1f),
            CollageSlotRect(0.40f, 0.42f, 1f, 1f)
        )
    ),
    // 15
    POLAROID_STORY(
        displayName = "Polaroid Cards",
        category = "4 Photos",
        slots = listOf(
            CollageSlotRect(0.03f, 0.04f, 0.48f, 0.48f, isPolaroid = true, tiltDegrees = -2.2f),
            CollageSlotRect(0.52f, 0.04f, 0.97f, 0.48f, isPolaroid = true, tiltDegrees = 2.0f),
            CollageSlotRect(0.03f, 0.52f, 0.48f, 0.96f, isPolaroid = true, tiltDegrees = 1.8f),
            CollageSlotRect(0.52f, 0.52f, 0.97f, 0.96f, isPolaroid = true, tiltDegrees = -1.8f)
        )
    ),
    // 16
    TWO_TOP_THREE_BOTTOM(
        displayName = "2 Top + 3 Low",
        category = "5 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.5f, 0.54f),
            CollageSlotRect(0.5f, 0f, 1f, 0.54f),
            CollageSlotRect(0f, 0.54f, 1f / 3f, 1f),
            CollageSlotRect(1f / 3f, 0.54f, 2f / 3f, 1f),
            CollageSlotRect(2f / 3f, 0.54f, 1f, 1f)
        )
    ),
    // 17
    CENTER_SPOTLIGHT(
        displayName = "Center Badge",
        category = "5 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.5f, 0.5f),
            CollageSlotRect(0.5f, 0f, 1f, 0.5f),
            CollageSlotRect(0f, 0.5f, 0.5f, 1f),
            CollageSlotRect(0.5f, 0.5f, 1f, 1f),
            CollageSlotRect(0.28f, 0.28f, 0.72f, 0.72f, isCircle = true)
        )
    ),
    // 18
    GRID_2X3(
        displayName = "2×3 Gallery",
        category = "6 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 0.5f, 1f / 3f),
            CollageSlotRect(0.5f, 0f, 1f, 1f / 3f),
            CollageSlotRect(0f, 1f / 3f, 0.5f, 2f / 3f),
            CollageSlotRect(0.5f, 1f / 3f, 1f, 2f / 3f),
            CollageSlotRect(0f, 2f / 3f, 0.5f, 1f),
            CollageSlotRect(0.5f, 2f / 3f, 1f, 1f)
        )
    ),
    // 19
    BENTO_SIX(
        displayName = "Bento Mosaic",
        category = "6 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 2f / 3f, 2f / 3f),
            CollageSlotRect(2f / 3f, 0f, 1f, 1f / 3f),
            CollageSlotRect(2f / 3f, 1f / 3f, 1f, 2f / 3f),
            CollageSlotRect(0f, 2f / 3f, 1f / 3f, 1f),
            CollageSlotRect(1f / 3f, 2f / 3f, 2f / 3f, 1f),
            CollageSlotRect(2f / 3f, 2f / 3f, 1f, 1f)
        )
    ),
    // 20
    GRID_3X3(
        displayName = "3×3 Matrix",
        category = "9 Photos",
        slots = listOf(
            CollageSlotRect(0f, 0f, 1f / 3f, 1f / 3f),
            CollageSlotRect(1f / 3f, 0f, 2f / 3f, 1f / 3f),
            CollageSlotRect(2f / 3f, 0f, 1f, 1f / 3f),
            CollageSlotRect(0f, 1f / 3f, 1f / 3f, 2f / 3f),
            CollageSlotRect(1f / 3f, 1f / 3f, 2f / 3f, 2f / 3f),
            CollageSlotRect(2f / 3f, 1f / 3f, 1f, 2f / 3f),
            CollageSlotRect(0f, 2f / 3f, 1f / 3f, 1f),
            CollageSlotRect(1f / 3f, 2f / 3f, 2f / 3f, 1f),
            CollageSlotRect(2f / 3f, 2f / 3f, 1f, 1f)
        )
    );

    val slotCount: Int get() = slots.size

    companion object {
        /**
         * Selects the most natural default collage template for a given initial photo count.
         */
        fun recommendedForCount(photoCount: Int): CollageLayoutPreset = when {
            photoCount <= 2 -> SIDE_BY_SIDE
            photoCount == 3 -> LEFT_HERO_TWO
            photoCount == 4 -> CLASSIC_2X2
            photoCount == 5 -> TWO_TOP_THREE_BOTTOM
            photoCount in 6..7 -> BENTO_SIX
            else -> GRID_3X3
        }
    }
}

data class CollageStyleConfig(
    val layout: CollageLayoutPreset = CollageLayoutPreset.CLASSIC_2X2,
    val aspectRatio: CollageAspectRatio = CollageAspectRatio.SQUARE,
    val spacingFraction: Float = 0.018f, // 0f..0.06f
    val outerPaddingFraction: Float = 0.025f, // 0f..0.08f
    val cornerRadiusFraction: Float = 0.028f, // 0f..0.12f
    val backgroundColorArgb: Int = Color.WHITE,
    val gradientSecondaryArgb: Int? = null,
    val fitMode: CollageFitMode = CollageFitMode.COVER
)

/**
 * Pure bitmap photo source abstraction supporting local files, content URIs, and in-memory bitmaps.
 */
data class CollagePhotoSource(
    val id: String,
    val displayName: String,
    val localFile: File? = null,
    val contentUri: Uri? = null,
    val preRenderedBitmap: Bitmap? = null
)

object PhotoCollageEngine {

    val BACKGROUND_PRESETS: List<Pair<String, Pair<Int, Int?>>> = listOf(
        "Snow" to (0xFFFFFFFF.toInt() to null),
        "Obsidian" to (0xFF101218.toInt() to null),
        "Cream" to (0xFFF7F2E7.toInt() to null),
        "Slate" to (0xFF1E293B.toInt() to null),
        "Blush" to (0xFFFCE7F3.toInt() to null),
        "Sage" to (0xFFE6F4EA.toInt() to null),
        "Aurora" to (0xFF0F172A.toInt() to 0xFF312E81.toInt()),
        "Sunset" to (0xFFFF9A8B.toInt() to 0xFFFF6A88.toInt()),
        "Ocean" to (0xFF0EA5E9.toInt() to 0xFF1D4ED8.toInt()),
        "Gold" to (0xFFFEF3C7.toInt() to 0xFFFDE68A.toInt())
    )

    data class CollagePixelBounds(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    /**
     * Pure JVM-safe geometry calculation for a collage slot inside [canvasWidth] x [canvasHeight].
     */
    fun computeSlotPixelBounds(
        slot: CollageSlotRect,
        canvasWidth: Float,
        canvasHeight: Float,
        outerPaddingFraction: Float,
        spacingFraction: Float
    ): CollagePixelBounds {
        val minDim = min(canvasWidth, canvasHeight)
        val pad = minDim * outerPaddingFraction.coerceIn(0f, 0.12f)
        val halfGap = (minDim * spacingFraction.coerceIn(0f, 0.08f)) / 2f
        val contentLeft = pad
        val contentTop = pad
        val contentW = (canvasWidth - pad * 2f).coerceAtLeast(1f)
        val contentH = (canvasHeight - pad * 2f).coerceAtLeast(1f)

        val insetLeft = if (slot.left > 0.001f) halfGap else 0f
        val insetTop = if (slot.top > 0.001f) halfGap else 0f
        val insetRight = if (slot.right < 0.999f) halfGap else 0f
        val insetBottom = if (slot.bottom < 0.999f) halfGap else 0f

        val l = contentLeft + slot.left * contentW + insetLeft
        val t = contentTop + slot.top * contentH + insetTop
        val r = (contentLeft + slot.right * contentW - insetRight).coerceAtLeast(l + 4f)
        val b = (contentTop + slot.bottom * contentH - insetBottom).coerceAtLeast(t + 4f)
        return CollagePixelBounds(l, t, r, b)
    }

    /**
     * Computes the exact Android RectF for a given slot inside a canvas of [canvasWidth] x [canvasHeight].
     */
    fun computeSlotPixelRect(
        slot: CollageSlotRect,
        canvasWidth: Float,
        canvasHeight: Float,
        outerPaddingFraction: Float,
        spacingFraction: Float
    ): RectF {
        val b = computeSlotPixelBounds(slot, canvasWidth, canvasHeight, outerPaddingFraction, spacingFraction)
        return RectF(b.left, b.top, b.right, b.bottom)
    }

    /**
     * Decodes a [CollagePhotoSource] upright (respecting EXIF orientation) and scaled to [maxDimPx].
     */
    fun decodeSourceBitmap(
        context: Context,
        source: CollagePhotoSource,
        maxDimPx: Int
    ): Bitmap? {
        source.preRenderedBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
            val largest = max(bmp.width, bmp.height)
            if (largest <= maxDimPx) return bmp.copy(Bitmap.Config.ARGB_8888, false)
            val scale = maxDimPx.toFloat() / largest.toFloat()
            val w = (bmp.width * scale).roundToInt().coerceAtLeast(1)
            val h = (bmp.height * scale).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(bmp, w, h, true)
        }

        val file = source.localFile?.takeIf { it.exists() && it.isFile }
        if (file != null) {
            return decodeUprightFileBitmap(file, maxDimPx)
        }

        val uri = source.contentUri ?: return null
        return decodeUprightUriBitmap(context, uri, maxDimPx)
    }

    internal fun decodeUprightFileBitmap(file: File, maxDimPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        while (maxSide / sample > maxDimPx) sample *= 2

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val exifOrientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return applyExifOrientation(raw, exifOrientation)
    }

    internal fun decodeUprightUriBitmap(context: Context, uri: Uri, maxDimPx: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        while (maxSide / sample > maxDimPx) sample *= 2

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull() ?: return null

        val exifOrientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return applyExifOrientation(raw, exifOrientation)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed !== bitmap) bitmap.recycle()
        return transformed
    }

    /**
     * Renders the complete collage onto a freshly allocated Bitmap at [targetLongEdgePx].
     */
    suspend fun renderCollageBitmap(
        context: Context,
        photos: List<CollagePhotoSource>,
        config: CollageStyleConfig,
        targetLongEdgePx: Int = 2160
    ): Result<Bitmap> = withContext(Dispatchers.Default) {
        runCatching {
            val ratio = config.aspectRatio.ratio.coerceIn(0.4f, 2.5f)
            val width: Int
            val height: Int
            if (ratio >= 1f) {
                width = targetLongEdgePx
                height = (targetLongEdgePx / ratio).roundToInt().coerceAtLeast(320)
            } else {
                height = targetLongEdgePx
                width = (targetLongEdgePx * ratio).roundToInt().coerceAtLeast(320)
            }

            val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)

            // Draw background (solid or diagonal gradient)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val secondary = config.gradientSecondaryArgb
            if (secondary != null) {
                bgPaint.shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    config.backgroundColorArgb, secondary, Shader.TileMode.CLAMP
                )
            } else {
                bgPaint.color = config.backgroundColorArgb
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            val minDim = min(width, height).toFloat()
            val cornerRadiusPx = minDim * config.cornerRadiusFraction.coerceIn(0f, 0.14f)
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = config.backgroundColorArgb
                strokeWidth = (minDim * 0.009f).coerceAtLeast(3f)
            }
            val polaroidFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                setShadowLayer(minDim * 0.012f, 0f, minDim * 0.005f, Color.argb(72, 0, 0, 0))
            }
            val emptySlotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(28, 128, 138, 155)
            }

            // Decode each distinct needed photo once at high resolution
            val slots = config.layout.slots
            val decodedBySourceId = HashMap<String, Bitmap>()
            try {
                for (slotIdx in slots.indices) {
                    coroutineContext.ensureActive()
                    val photo = photos.getOrNull(slotIdx) ?: continue
                    if (photo.id !in decodedBySourceId) {
                        val slotMax = (targetLongEdgePx * 0.85f).roundToInt().coerceIn(800, 2200)
                        decodeSourceBitmap(context, photo, slotMax)?.let { bmp ->
                            decodedBySourceId[photo.id] = bmp
                        }
                    }
                }

                slots.forEachIndexed { idx, slot ->
                    coroutineContext.ensureActive()
                    val rect = computeSlotPixelRect(
                        slot = slot,
                        canvasWidth = width.toFloat(),
                        canvasHeight = height.toFloat(),
                        outerPaddingFraction = config.outerPaddingFraction,
                        spacingFraction = config.spacingFraction
                    )
                    val photo = photos.getOrNull(idx)
                    val bmp = photo?.let { decodedBySourceId[it.id] }

                    canvas.save()
                    if (slot.tiltDegrees != 0f) {
                        canvas.rotate(slot.tiltDegrees, rect.centerX(), rect.centerY())
                    }

                    if (slot.isPolaroid) {
                        val frameRadius = min(rect.width(), rect.height()) * 0.03f
                        canvas.drawRoundRect(rect, frameRadius, frameRadius, polaroidFramePaint)
                        val sideInset = rect.width() * 0.065f
                        val topInset = rect.height() * 0.065f
                        val bottomInset = rect.height() * 0.21f
                        val innerRect = RectF(
                            rect.left + sideInset,
                            rect.top + topInset,
                            rect.right - sideInset,
                            (rect.bottom - bottomInset).coerceAtLeast(rect.top + topInset + 16f)
                        )
                        drawBitmapInClippedRect(
                            canvas = canvas,
                            bitmap = bmp,
                            dest = innerRect,
                            cornerRadius = frameRadius * 0.5f,
                            isCircle = false,
                            fitMode = config.fitMode,
                            imgPaint = imgPaint,
                            emptyPaint = emptySlotPaint
                        )
                    } else {
                        val radius = if (slot.isCircle) min(rect.width(), rect.height()) / 2f else cornerRadiusPx
                        drawBitmapInClippedRect(
                            canvas = canvas,
                            bitmap = bmp,
                            dest = rect,
                            cornerRadius = radius,
                            isCircle = slot.isCircle,
                            fitMode = config.fitMode,
                            imgPaint = imgPaint,
                            emptyPaint = emptySlotPaint
                        )
                        // Subtle framing stroke for floating inset / circle badges
                        if (slot.isCircle || (config.layout == CollageLayoutPreset.PIP_INSET_DUO && idx == 1)) {
                            if (slot.isCircle) {
                                val r = min(rect.width(), rect.height()) / 2f
                                canvas.drawCircle(rect.centerX(), rect.centerY(), r, borderPaint)
                            } else {
                                canvas.drawRoundRect(rect, radius, radius, borderPaint)
                            }
                        }
                    }

                    canvas.restore()
                }
            } finally {
                decodedBySourceId.values.forEach { bmp ->
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }

            output
        }
    }

    private fun drawBitmapInClippedRect(
        canvas: Canvas,
        bitmap: Bitmap?,
        dest: RectF,
        cornerRadius: Float,
        isCircle: Boolean,
        fitMode: CollageFitMode,
        imgPaint: Paint,
        emptyPaint: Paint
    ) {
        val clipPath = Path().apply {
            if (isCircle) {
                val r = min(dest.width(), dest.height()) / 2f
                addCircle(dest.centerX(), dest.centerY(), r, Path.Direction.CW)
            } else {
                addRoundRect(dest, cornerRadius, cornerRadius, Path.Direction.CW)
            }
        }
        canvas.save()
        canvas.clipPath(clipPath)
        if (bitmap == null || bitmap.isRecycled) {
            canvas.drawRect(dest, emptyPaint)
        } else {
            val scale = when (fitMode) {
                CollageFitMode.COVER -> max(
                    dest.width() / bitmap.width.toFloat(),
                    dest.height() / bitmap.height.toFloat()
                )
                CollageFitMode.CONTAIN -> min(
                    dest.width() / bitmap.width.toFloat(),
                    dest.height() / bitmap.height.toFloat()
                )
            }
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val dx = dest.left + (dest.width() - drawW) / 2f
            val dy = dest.top + (dest.height() - drawH) / 2f
            val drawRect = RectF(dx, dy, dx + drawW, dy + drawH)
            if (fitMode == CollageFitMode.CONTAIN) {
                canvas.drawRect(dest, emptyPaint)
            }
            canvas.drawBitmap(bitmap, null, drawRect, imgPaint)
        }
        canvas.restore()
    }

    /**
     * Renders and exports the collage safely to disk (in [outputDir] or Pictures/OpenFile Collages),
     * using atomic temp-file swap and MediaScanner notification.
     */
    suspend fun exportCollage(
        context: Context,
        photos: List<CollagePhotoSource>,
        config: CollageStyleConfig,
        outputDir: File? = null,
        format: ImageExportFormat = ImageExportFormat.JPEG,
        quality: Int = 94,
        longEdgePx: Int = 2160
    ): Result<File> = withContext(Dispatchers.IO) {
        val bitmapRes = renderCollageBitmap(context, photos, config, longEdgePx)
        val bitmap = bitmapRes.getOrElse { return@withContext Result.failure(it) }
        try {
            val dir = resolveOutputDirectory(context, outputDir, "OpenFile Collages")
            val timestamp = System.currentTimeMillis()
            val outFile = uniqueFile(dir, "Collage_$timestamp", format.extension)
            val tmpFile = File(dir, ".tmp_${java.util.UUID.randomUUID().toString().take(8)}_${outFile.name}")
            try {
                FileOutputStream(tmpFile).use { fos ->
                    val ok = bitmap.compress(resolveCompressFormat(format), quality.coerceIn(50, 100), fos)
                    if (!ok) throw IllegalStateException("Failed to encode collage image")
                    fos.flush()
                }
                if (!tmpFile.renameTo(outFile)) {
                    tmpFile.copyTo(outFile, overwrite = true)
                    tmpFile.delete()
                }
            } catch (e: Exception) {
                tmpFile.delete()
                throw e
            }
            runCatching {
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(format.mimeType), null)
            }
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    internal fun resolveOutputDirectory(context: Context, preferred: File?, fallbackFolderName: String): File {
        if (preferred != null && preferred.exists() && preferred.isDirectory && preferred.canWrite()) {
            return preferred
        }
        val picturesRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val publicSub = File(picturesRoot, fallbackFolderName)
        if ((publicSub.exists() || publicSub.mkdirs()) && publicSub.canWrite()) {
            return publicSub
        }
        val appExternal = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            ?: File(context.filesDir, fallbackFolderName)
        appExternal.mkdirs()
        return appExternal
    }

    internal fun resolveCompressFormat(format: ImageExportFormat): Bitmap.CompressFormat = when (format) {
        ImageExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
        ImageExportFormat.PNG -> Bitmap.CompressFormat.PNG
        ImageExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
    }

    internal fun uniqueFile(dir: File, baseName: String, extension: String): File {
        val cleanBase = baseName.replace(Regex("[^a-zA-Z0-9._ -]"), "_").trim().ifBlank { "OpenFile_Output" }
        var candidate = File(dir, "$cleanBase.$extension")
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, "${cleanBase}_$idx.$extension")
            idx++
        }
        return candidate
    }
}
