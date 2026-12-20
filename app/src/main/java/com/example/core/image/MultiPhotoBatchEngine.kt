package com.example.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.MediaScannerConnection
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PdfPageSizeOption(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("US Letter", 612, 792),
    FIT_IMAGE("Fit to Photo", 0, 0)
}

enum class PdfOrientationOption(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

enum class PdfMarginOption(val label: String, val marginPt: Float) {
    NONE("Full Bleed", 0f),
    COMPACT("Compact", 18f),
    STANDARD("Standard", 36f)
}

enum class PdfQualityOption(val label: String, val maxDecodePx: Int) {
    COMPACT("Compact (1200px)", 1200),
    HIGH("High (2048px)", 2048)
}

data class PhotosToPdfOptions(
    val fileNameBase: String = "Photos_Document",
    val pageSize: PdfPageSizeOption = PdfPageSizeOption.A4,
    val orientation: PdfOrientationOption = PdfOrientationOption.AUTO,
    val margin: PdfMarginOption = PdfMarginOption.COMPACT,
    val quality: PdfQualityOption = PdfQualityOption.HIGH
)

enum class StitchDirection(val label: String) {
    VERTICAL("Vertical Scroll"),
    HORIZONTAL("Horizontal Strip")
}

enum class WatermarkPosition(val label: String) {
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left"),
    CENTER("Center"),
    TILED("Tiled Diagonal")
}

data class BatchOperationResult(
    val outputFiles: List<File>,
    val summaryMessage: String
)

/**
 * Multi-photo transformation engine:
 * - Multi-page PDF export (A4 / Letter / Fit-to-Photo)
 * - Long vertical/horizontal image stitching
 * - Printable labeled Contact Sheet generator
 * - Batch Format Conversion & Resizing (JPEG/PNG/WebP)
 * - Batch Rotation (90° CW / CCW / 180°)
 * - Batch Aesthetic Filter application
 * - Batch Text Watermarking
 */
object MultiPhotoBatchEngine {

    /**
     * Computes PDF page dimensions (widthPt, heightPt) for an image given user PDF options.
     */
    fun computePdfPageDimensions(
        imageWidth: Int,
        imageHeight: Int,
        pageSize: PdfPageSizeOption,
        orientation: PdfOrientationOption
    ): Pair<Int, Int> {
        val safeW = imageWidth.coerceAtLeast(1)
        val safeH = imageHeight.coerceAtLeast(1)
        if (pageSize == PdfPageSizeOption.FIT_IMAGE) {
            val maxPt = 1080f
            val scale = min(1f, maxPt / max(safeW, safeH).toFloat())
            return (safeW * scale).roundToInt().coerceAtLeast(72) to
                (safeH * scale).roundToInt().coerceAtLeast(72)
        }
        val useLandscape = when (orientation) {
            PdfOrientationOption.PORTRAIT -> false
            PdfOrientationOption.LANDSCAPE -> true
            PdfOrientationOption.AUTO -> safeW > safeH
        }
        return if (useLandscape) {
            pageSize.heightPt to pageSize.widthPt
        } else {
            pageSize.widthPt to pageSize.heightPt
        }
    }

    /**
     * Transforms multiple photos into a crisp multi-page PDF document.
     */
    suspend fun exportPhotosToPdf(
        context: Context,
        photos: List<CollagePhotoSource>,
        options: PhotosToPdfOptions,
        outputDir: File? = null,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(photos.isNotEmpty()) { "Select at least one photo to create a PDF." }
            val pdfDoc = PdfDocument()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            var pagesWritten = 0

            try {
                photos.forEachIndexed { idx, photo ->
                    coroutineContext.ensureActive()
                    onProgress(idx + 1, photos.size)
                    val bmp = PhotoCollageEngine.decodeSourceBitmap(context, photo, options.quality.maxDecodePx)
                        ?: return@forEachIndexed
                    try {
                        val (pageW, pageH) = computePdfPageDimensions(
                            imageWidth = bmp.width,
                            imageHeight = bmp.height,
                            pageSize = options.pageSize,
                            orientation = options.orientation
                        )
                        val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pagesWritten + 1).create()
                        val page = pdfDoc.startPage(pageInfo)
                        val canvas = page.canvas
                        canvas.drawColor(Color.WHITE)

                        val margin = if (options.pageSize == PdfPageSizeOption.FIT_IMAGE) 0f else options.margin.marginPt
                        val availW = (pageW - margin * 2f).coerceAtLeast(1f)
                        val availH = (pageH - margin * 2f).coerceAtLeast(1f)
                        val scale = min(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                        val drawW = bmp.width * scale
                        val drawH = bmp.height * scale
                        val left = margin + (availW - drawW) / 2f
                        val top = margin + (availH - drawH) / 2f

                        canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), paint)
                        pdfDoc.finishPage(page)
                        pagesWritten++
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }

                if (pagesWritten == 0) {
                    throw IllegalStateException("None of the selected photos could be decoded.")
                }

                val targetDir = resolveDocumentDirectory(context, outputDir)
                val outFile = PhotoCollageEngine.uniqueFile(targetDir, options.fileNameBase, "pdf")
                val tmpFile = File(targetDir, ".tmp_${java.util.UUID.randomUUID().toString().take(8)}_${outFile.name}")
                try {
                    FileOutputStream(tmpFile).use { fos ->
                        pdfDoc.writeTo(fos)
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
                    MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("application/pdf"), null)
                }
                outFile
            } finally {
                runCatching { pdfDoc.close() }
            }
        }
    }

    /**
     * Stitches multiple photos seamlessly into a single vertical scroll-strip or horizontal panorama.
     */
    suspend fun stitchPhotos(
        context: Context,
        photos: List<CollagePhotoSource>,
        direction: StitchDirection,
        spacingPx: Int = 8,
        backgroundColorArgb: Int = Color.WHITE,
        outputDir: File? = null,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(photos.size >= 2) { "Select at least 2 photos to stitch." }
            require(photos.size <= 16) { "Select at most 16 photos to stitch at once." }
            val decoded = mutableListOf<Bitmap>()
            try {
                val maxEdge = if (photos.size > 6) 1280 else 1600
                photos.forEachIndexed { idx, photo ->
                    coroutineContext.ensureActive()
                    onProgress(idx + 1, photos.size)
                    PhotoCollageEngine.decodeSourceBitmap(context, photo, maxEdge)?.let { decoded.add(it) }
                }
                if (decoded.size < 2) throw IllegalStateException("Could not decode enough photos to stitch.")

                val gap = spacingPx.coerceIn(0, 64)
                val targetCross = 1440
                val maxLongCanvas = 12_000

                val outBitmap: Bitmap = when (direction) {
                    StitchDirection.VERTICAL -> {
                        val rawHeights = decoded.map { bmp ->
                            (bmp.height * (targetCross.toFloat() / bmp.width.toFloat())).roundToInt().coerceAtLeast(1)
                        }
                        val rawTotalH = rawHeights.sum() + gap * (decoded.size - 1)
                        val shrink = if (rawTotalH > maxLongCanvas) maxLongCanvas.toFloat() / rawTotalH.toFloat() else 1f
                        val finalW = (targetCross * shrink).roundToInt().coerceAtLeast(240)
                        val scaledHeights = rawHeights.map { (it * shrink).roundToInt().coerceAtLeast(1) }
                        val scaledGap = (gap * shrink).roundToInt()
                        val finalH = scaledHeights.sum() + scaledGap * (decoded.size - 1)

                        Bitmap.createBitmap(finalW, finalH, Bitmap.Config.ARGB_8888).also { out ->
                            val canvas = Canvas(out)
                            canvas.drawColor(backgroundColorArgb)
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                            var y = 0f
                            decoded.forEachIndexed { i, bmp ->
                                val h = scaledHeights[i].toFloat()
                                canvas.drawBitmap(bmp, null, RectF(0f, y, finalW.toFloat(), y + h), paint)
                                y += h + scaledGap
                            }
                        }
                    }

                    StitchDirection.HORIZONTAL -> {
                        val rawWidths = decoded.map { bmp ->
                            (bmp.width * (targetCross.toFloat() / bmp.height.toFloat())).roundToInt().coerceAtLeast(1)
                        }
                        val rawTotalW = rawWidths.sum() + gap * (decoded.size - 1)
                        val shrink = if (rawTotalW > maxLongCanvas) maxLongCanvas.toFloat() / rawTotalW.toFloat() else 1f
                        val finalH = (targetCross * shrink).roundToInt().coerceAtLeast(240)
                        val scaledWidths = rawWidths.map { (it * shrink).roundToInt().coerceAtLeast(1) }
                        val scaledGap = (gap * shrink).roundToInt()
                        val finalW = scaledWidths.sum() + scaledGap * (decoded.size - 1)

                        Bitmap.createBitmap(finalW, finalH, Bitmap.Config.ARGB_8888).also { out ->
                            val canvas = Canvas(out)
                            canvas.drawColor(backgroundColorArgb)
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                            var x = 0f
                            decoded.forEachIndexed { i, bmp ->
                                val w = scaledWidths[i].toFloat()
                                canvas.drawBitmap(bmp, null, RectF(x, 0f, x + w, finalH.toFloat()), paint)
                                x += w + scaledGap
                            }
                        }
                    }
                }

                try {
                    val dir = PhotoCollageEngine.resolveOutputDirectory(context, outputDir, "OpenFile Photos")
                    val prefix = if (direction == StitchDirection.VERTICAL) "Stitched_Long" else "Stitched_Strip"
                    saveBitmapAtomically(context, outBitmap, dir, "${prefix}_${System.currentTimeMillis()}", ImageExportFormat.JPEG, 92)
                } finally {
                    if (!outBitmap.isRecycled) outBitmap.recycle()
                }
            } finally {
                decoded.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    /**
     * Generates a printable labeled Contact Sheet with thumbnails & filenames for photo proofing.
     */
    suspend fun exportContactSheet(
        context: Context,
        photos: List<CollagePhotoSource>,
        columns: Int = 3,
        title: String = "Photo Contact Sheet",
        outputDir: File? = null,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(photos.isNotEmpty()) { "Select at least one photo." }
            val cols = columns.coerceIn(2, 5)
            val rows = ceil(photos.size.toDouble() / cols.toDouble()).toInt().coerceAtLeast(1)
            val sheetW = 2100
            val pad = 64
            val headerH = 120
            val gap = 36
            val labelH = 44
            val cellW = (sheetW - pad * 2 - gap * (cols - 1)) / cols
            val cellImgH = (cellW * 0.78f).roundToInt()
            val cellTotalH = cellImgH + labelH
            val sheetH = (pad * 2 + headerH + rows * cellTotalH + (rows - 1) * gap).coerceAtMost(10_000)

            val output = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(output)
                canvas.drawColor(Color.WHITE)

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#111827")
                    textSize = 46f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#6B7280")
                    textSize = 26f
                }
                val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#374151")
                    textSize = 24f
                    textAlign = Paint.Align.CENTER
                }
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F3F4F6")
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#E5E7EB")
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                }
                val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

                val dateLabel = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault()).format(Date())
                canvas.drawText(title, pad.toFloat(), (pad + 44).toFloat(), titlePaint)
                canvas.drawText("${photos.size} photos • $dateLabel", pad.toFloat(), (pad + 86).toFloat(), metaPaint)

                photos.forEachIndexed { idx, photo ->
                    coroutineContext.ensureActive()
                    onProgress(idx + 1, photos.size)
                    val r = idx / cols
                    val c = idx % cols
                    val x = pad + c * (cellW + gap)
                    val y = pad + headerH + r * (cellTotalH + gap)
                    if (y + cellTotalH > sheetH) return@forEachIndexed

                    val imgRect = RectF(x.toFloat(), y.toFloat(), (x + cellW).toFloat(), (y + cellImgH).toFloat())
                    canvas.drawRoundRect(imgRect, 14f, 14f, framePaint)

                    val bmp = PhotoCollageEngine.decodeSourceBitmap(context, photo, cellW)
                    if (bmp != null) {
                        try {
                            val scale = min(imgRect.width() / bmp.width.toFloat(), imgRect.height() / bmp.height.toFloat())
                            val dw = bmp.width * scale
                            val dh = bmp.height * scale
                            val dx = imgRect.left + (imgRect.width() - dw) / 2f
                            val dy = imgRect.top + (imgRect.height() - dh) / 2f
                            canvas.drawBitmap(bmp, null, RectF(dx, dy, dx + dw, dy + dh), imgPaint)
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                    canvas.drawRoundRect(imgRect, 14f, 14f, borderPaint)

                    val truncated = if (photo.displayName.length > 26) {
                        photo.displayName.take(23) + "…"
                    } else {
                        photo.displayName
                    }
                    canvas.drawText(truncated, imgRect.centerX(), imgRect.bottom + 32f, captionPaint)
                }

                val dir = PhotoCollageEngine.resolveOutputDirectory(context, outputDir, "OpenFile Photos")
                saveBitmapAtomically(context, output, dir, "ContactSheet_${System.currentTimeMillis()}", ImageExportFormat.JPEG, 92)
            } finally {
                if (!output.isRecycled) output.recycle()
            }
        }
    }

    /**
     * Batch converts format (JPEG/PNG/WebP), compresses quality, and optionally resizes max dimension.
     */
    suspend fun batchConvertAndResize(
        context: Context,
        photos: List<CollagePhotoSource>,
        format: ImageExportFormat,
        quality: Int,
        maxDimensionPx: Int?, // null = keep original (clamped safely to 4096)
        outputDir: File? = null,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<BatchOperationResult> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = PhotoCollageEngine.resolveOutputDirectory(context, outputDir, "OpenFile Converted")
            val decodeMax = (maxDimensionPx ?: 4096).coerceIn(320, 4096)
            val saved = mutableListOf<File>()

            photos.forEachIndexed { idx, photo ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, photos.size)
                val decoded = PhotoCollageEngine.decodeSourceBitmap(context, photo, decodeMax) ?: return@forEachIndexed
                var working = decoded
                try {
                    if (maxDimensionPx != null && max(decoded.width, decoded.height) > maxDimensionPx) {
                        val scale = maxDimensionPx.toFloat() / max(decoded.width, decoded.height).toFloat()
                        val nw = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                        val nh = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                        working = Bitmap.createScaledBitmap(decoded, nw, nh, true)
                    }
                    val baseName = photo.displayName.substringBeforeLast('.').ifBlank { "photo_${idx + 1}" }
                    saved.add(saveBitmapAtomically(context, working, dir, "${baseName}_conv", format, quality))
                } finally {
                    if (working !== decoded && !working.isRecycled) working.recycle()
                    if (!decoded.isRecycled) decoded.recycle()
                }
            }

            if (saved.isEmpty()) throw IllegalStateException("No photos could be converted.")
            BatchOperationResult(saved, "Converted ${saved.size} photo(s) to ${format.label}")
        }
    }

    /**
     * Batch rotates selected photos by [degrees] (90, 180, or 270).
     */
    suspend fun batchRotatePhotos(
        context: Context,
        photos: List<CollagePhotoSource>,
        degrees: Int,
        outputDir: File? = null,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<BatchOperationResult> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = PhotoCollageEngine.resolveOutputDirectory(context, outputDir, "OpenFile Photos")
            val saved = mutableListOf<File>()
            val normDeg = ((degrees % 360) + 360) % 360

            photos.forEachIndexed { idx, photo ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, photos.size)
                val decoded = PhotoCollageEngine.decodeSourceBitmap(context, photo, 3200) ?: return@forEachIndexed
                val matrix = Matrix().apply { postRotate(normDeg.toFloat()) }
                val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                try {
                    val baseName = photo.displayName.substringBeforeLast('.').ifBlank { "photo_${idx + 1}" }
                    saved.add(saveBitmapAtomically(context, rotated, dir, "${baseName}_rot${normDeg}", ImageExportFormat.JPEG, 94))
                } finally {
                    if (rotated !== decoded && !rotated.isRecycled) rotated.recycle()
                    if (!decoded.isRecycled) decoded.recycle()
                }
            }

            if (saved.isEmpty()) throw IllegalStateException("No photos could be rotated.")
            BatchOperationResult(saved, "Rotated ${saved.size} photo(s) by ${normDeg}°")
        }
    }

    /**
     * Batch applies a curated aesthetic filter preset across all selected photos.
     */
    suspend fun batchApplyFilter(
        context: Context,
        photos: List<CollagePhotoSource>,
        preset: ImageFilterPreset,
        outputDir: File? = null,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<BatchOperationResult> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = PhotoCollageEngine.resolveOutputDirectory(context, outputDir, "OpenFile Filtered")
            val editState = ImageEditState(filterPreset = preset, filterIntensity = 1f)
            val saved = mutableListOf<File>()

            photos.forEachIndexed { idx, photo ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, photos.size)
                val decoded = PhotoCollageEngine.decodeSourceBitmap(context, photo, 3000) ?: return@forEachIndexed
                val rendered = ImageEditorEngine.renderEditedBitmap(decoded, editState, 100, null)
                try {
                    val baseName = photo.displayName.substringBeforeLast('.').ifBlank { "photo_${idx + 1}" }
                    val tag = preset.label.lowercase(Locale.US).replace(" ", "_")
                    saved.add(saveBitmapAtomically(context, rendered, dir, "${baseName}_$tag", ImageExportFormat.JPEG, 94))
                } finally {
                    if (rendered !== decoded && !rendered.isRecycled) rendered.recycle()
                    if (!decoded.isRecycled) decoded.recycle()
                }
            }

            if (saved.isEmpty()) throw IllegalStateException("No photos could be filtered.")
            BatchOperationResult(saved, "Applied '${preset.label}' filter to ${saved.size} photo(s)")
        }
    }

    /**
     * Batch stamps a customizable text watermark across all selected photos.
     */
    suspend fun batchApplyWatermark(
        context: Context,
        photos: List<CollagePhotoSource>,
        watermarkText: String,
        position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
        opacityFraction: Float = 0.72f,
        outputDir: File? = null,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): Result<BatchOperationResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanText = watermarkText.trim()
            require(cleanText.isNotEmpty()) { "Enter watermark text first." }
            val dir = PhotoCollageEngine.resolveOutputDirectory(context, outputDir, "OpenFile Watermarked")
            val saved = mutableListOf<File>()
            val alphaInt = (opacityFraction.coerceIn(0.15f, 1f) * 255f).roundToInt()

            photos.forEachIndexed { idx, photo ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, photos.size)
                val decoded = PhotoCollageEngine.decodeSourceBitmap(context, photo, 3000) ?: return@forEachIndexed
                val mutableBmp = decoded.copy(Bitmap.Config.ARGB_8888, true)
                try {
                    val canvas = Canvas(mutableBmp)
                    val minSide = min(mutableBmp.width, mutableBmp.height).toFloat()
                    val textSize = (minSide * 0.048f).coerceIn(22f, 120f)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(alphaInt, 255, 255, 255)
                        this.textSize = textSize
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                        setShadowLayer(textSize * 0.14f, 2f, 2f, Color.argb((alphaInt * 0.85f).roundToInt(), 0, 0, 0))
                    }
                    val pad = minSide * 0.04f

                    when (position) {
                        WatermarkPosition.BOTTOM_RIGHT -> {
                            paint.textAlign = Paint.Align.RIGHT
                            canvas.drawText(cleanText, mutableBmp.width - pad, mutableBmp.height - pad, paint)
                        }
                        WatermarkPosition.BOTTOM_LEFT -> {
                            paint.textAlign = Paint.Align.LEFT
                            canvas.drawText(cleanText, pad, mutableBmp.height - pad, paint)
                        }
                        WatermarkPosition.CENTER -> {
                            paint.textAlign = Paint.Align.CENTER
                            canvas.drawText(cleanText, mutableBmp.width / 2f, mutableBmp.height / 2f + textSize * 0.35f, paint)
                        }
                        WatermarkPosition.TILED -> {
                            paint.textAlign = Paint.Align.CENTER
                            paint.alpha = (alphaInt * 0.5f).roundToInt().coerceAtLeast(35)
                            val stepX = max(paint.measureText(cleanText) * 1.6f, minSide * 0.42f)
                            val stepY = max(textSize * 3.8f, minSide * 0.28f)
                            canvas.save()
                            canvas.rotate(-28f, mutableBmp.width / 2f, mutableBmp.height / 2f)
                            var y = -mutableBmp.height.toFloat() * 0.4f
                            while (y < mutableBmp.height * 1.4f) {
                                var x = -mutableBmp.width.toFloat() * 0.4f
                                while (x < mutableBmp.width * 1.4f) {
                                    canvas.drawText(cleanText, x, y, paint)
                                    x += stepX
                                }
                                y += stepY
                            }
                            canvas.restore()
                        }
                    }

                    val baseName = photo.displayName.substringBeforeLast('.').ifBlank { "photo_${idx + 1}" }
                    saved.add(saveBitmapAtomically(context, mutableBmp, dir, "${baseName}_wm", ImageExportFormat.JPEG, 94))
                } finally {
                    if (!mutableBmp.isRecycled) mutableBmp.recycle()
                    if (!decoded.isRecycled) decoded.recycle()
                }
            }

            if (saved.isEmpty()) throw IllegalStateException("No photos could be watermarked.")
            BatchOperationResult(saved, "Watermarked ${saved.size} photo(s)")
        }
    }

    private fun resolveDocumentDirectory(context: Context, preferred: File?): File {
        if (preferred != null && preferred.exists() && preferred.isDirectory && preferred.canWrite()) {
            return preferred
        }
        val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        if ((docs.exists() || docs.mkdirs()) && docs.canWrite()) {
            return docs
        }
        val fallback = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
            ?: File(context.filesDir, "Documents")
        fallback.mkdirs()
        return fallback
    }

    private fun saveBitmapAtomically(
        context: Context,
        bitmap: Bitmap,
        dir: File,
        baseName: String,
        format: ImageExportFormat,
        quality: Int
    ): File {
        val outFile = PhotoCollageEngine.uniqueFile(dir, baseName, format.extension)
        val tmpFile = File(dir, ".tmp_${java.util.UUID.randomUUID().toString().take(8)}_${outFile.name}")
        try {
            FileOutputStream(tmpFile).use { fos ->
                val ok = bitmap.compress(
                    PhotoCollageEngine.resolveCompressFormat(format),
                    quality.coerceIn(50, 100),
                    fos
                )
                if (!ok) throw IllegalStateException("Failed to encode ${outFile.name}")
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
        return outFile
    }
}
