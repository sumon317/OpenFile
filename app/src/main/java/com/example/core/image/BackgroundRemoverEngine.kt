package com.example.core.image

import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class BackgroundRemovalMode(val label: String) {
    AUTO_SUBJECT("Auto AI"),
    PORTRAIT("Portrait"),
    SMART_COLOR("Backdrop")
}

enum class BackgroundFillMode(val label: String) {
    TRANSPARENT("Transparent"),
    BLUR_BG("Blur BG"),
    SOLID_COLOR("Color")
}

enum class MaskBrushMode(val label: String) {
    NONE("Off"),
    ERASE("Erase"),
    RESTORE("Restore")
}

data class BackgroundRemovalConfig(
    val enabled: Boolean = false,
    val mode: BackgroundRemovalMode = BackgroundRemovalMode.AUTO_SUBJECT,
    val fillMode: BackgroundFillMode = BackgroundFillMode.TRANSPARENT,
    val fillColorArgb: Int = Color.WHITE,
    /** Foreground confidence cutoff in `[0.10f, 0.90f]`. */
    val threshold: Float = 0.50f,
    /** Soft edge feather band half-width in `[0.0f, 0.35f]`. */
    val feather: Float = 0.12f,
    /** Background blur radius (pixels on scaled blur pass) when [fillMode] is [BackgroundFillMode.BLUR_BG]. */
    val blurRadius: Int = 14,
    /** When true, erases the foreground subject and keeps the background. */
    val invertMask: Boolean = false
)

/**
 * Compact 8-bit immutable snapshot of a [SubjectAlphaMask] for Undo history.
 * Uses 1 byte/pixel instead of 4 bytes/pixel (4x smaller on the Java heap).
 */
class CompactMaskSnapshot(
    val width: Int,
    val height: Int,
    private val alphaBytes: ByteArray,
    val engineLabel: String
) {
    fun toSubjectAlphaMask(): SubjectAlphaMask {
        val floats = FloatArray(alphaBytes.size) { i -> (alphaBytes[i].toInt() and 0xFF) / 255f }
        return SubjectAlphaMask(width, height, floats, engineLabel)
    }
}

/**
 * Per-pixel foreground confidence mask (`0f` = background, `1f` = foreground).
 * Intentionally kept out of [ImageEditState] data equality so Undo/Redo snapshots stay lightweight.
 */
class SubjectAlphaMask(
    val width: Int,
    val height: Int,
    val confidences: FloatArray,
    val engineLabel: String
) {
    fun toCompactSnapshot(): CompactMaskSnapshot {
        val bytes = ByteArray(confidences.size) { i ->
            (confidences[i].coerceIn(0f, 1f) * 255f).roundToInt().toByte()
        }
        return CompactMaskSnapshot(width, height, bytes, engineLabel)
    }

    fun foregroundCoverage(threshold: Float = 0.5f): Float {
        if (confidences.isEmpty()) return 0f
        var count = 0
        for (c in confidences) {
            if (c >= threshold) count++
        }
        return count.toFloat() / confidences.size.toFloat()
    }

    /**
     * Paints a soft-edged circular brush stroke from `(fromNormX, fromNormY)` to `(toNormX, toNormY)`
     * onto a cloned mask array (`targetValue = 0f` to erase, `1f` to restore).
     */
    fun paintStroke(
        fromNormX: Float,
        fromNormY: Float,
        toNormX: Float,
        toNormY: Float,
        radiusNorm: Float,
        targetValue: Float,
        mutateInPlace: Boolean = false
    ): SubjectAlphaMask {
        if (width <= 0 || height <= 0 || confidences.size < width * height) return this
        // In-place painting avoids allocating/copying the whole mask on every pointer
        // move during a brush stroke; the caller signals redraws itself.
        val next = if (mutateInPlace) confidences else confidences.copyOf()
        val x0 = fromNormX.coerceIn(0f, 1f) * (width - 1)
        val y0 = fromNormY.coerceIn(0f, 1f) * (height - 1)
        val x1 = toNormX.coerceIn(0f, 1f) * (width - 1)
        val y1 = toNormY.coerceIn(0f, 1f) * (height - 1)
        val minDim = minOf(width, height).toFloat()
        val maxRadius = (minDim * 0.25f).coerceAtLeast(1f)
        val minRadius = minOf(2f, maxRadius)
        val radiusPx = (radiusNorm * minDim).coerceIn(minRadius, maxRadius)
        val dist = sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0))
        val steps = maxOf(1, (dist / (radiusPx * 0.35f).coerceAtLeast(1f)).roundToInt())
        val rInt = radiusPx.roundToInt()
        val rSq = radiusPx * radiusPx

        for (s in 0..steps) {
            val t = s.toFloat() / steps.toFloat()
            val cx = x0 + (x1 - x0) * t
            val cy = y0 + (y1 - y0) * t
            val minX = (cx.roundToInt() - rInt).coerceAtLeast(0)
            val maxX = (cx.roundToInt() + rInt).coerceAtMost(width - 1)
            val minY = (cy.roundToInt() - rInt).coerceAtLeast(0)
            val maxY = (cy.roundToInt() + rInt).coerceAtMost(height - 1)
            for (py in minY..maxY) {
                val dy = py - cy
                val rowOff = py * width
                for (px in minX..maxX) {
                    val dx = px - cx
                    val dSq = dx * dx + dy * dy
                    if (dSq <= rSq) {
                        val d = sqrt(dSq) / radiusPx
                        // Crisp core (0..0.65) with smooth feathered edge (0.65..1.0)
                        val strength = if (d <= 0.65f) 1f else ((1f - d) / 0.35f).coerceIn(0f, 1f)
                        val idx = rowOff + px
                        val cur = next[idx]
                        next[idx] = if (targetValue <= 0.5f) {
                            minOf(cur, 1f - strength)
                        } else {
                            maxOf(cur, strength)
                        }
                    }
                }
            }
        }
        return if (mutateInPlace) this else SubjectAlphaMask(width, height, next, engineLabel)
    }

    companion object {
        /** Creates an all-foreground mask for manual-only background erasing. */
        fun createFullForeground(width: Int, height: Int): SubjectAlphaMask {
            val w = width.coerceAtLeast(1)
            val h = height.coerceAtLeast(1)
            require(w.toLong() * h.toLong() <= 20_000_000L) { "Mask dimensions exceed safe limit" }
            return SubjectAlphaMask(w, h, FloatArray(w * h) { 1f }, "Manual")
        }
    }
}

/**
 * On-device Background Remover powered by:
 * 1. Google ML Kit Subject Segmentation (any subject: people, pets, products, objects)
 * 2. Bundled offline ML Kit Selfie Segmentation (100% offline portrait fallback)
 * 3. Smart edge-flood color-distance backdrop remover (logos, stickers, white/solid backdrops)
 */
object BackgroundRemoverEngine {

    private const val SEGMENT_MAX_DIM = 768

    /**
     * Generates a soft per-pixel foreground confidence mask for [sourceBitmap].
     */
    suspend fun segmentSubject(
        sourceBitmap: Bitmap,
        mode: BackgroundRemovalMode = BackgroundRemovalMode.AUTO_SUBJECT
    ): Result<SubjectAlphaMask> = withContext(Dispatchers.Default) {
        runCatching {
            require(!sourceBitmap.isRecycled && sourceBitmap.width > 0 && sourceBitmap.height > 0) {
                "Source bitmap is unavailable"
            }

            // Downscale large images for fast segmentation while preserving crisp edges
            val workBitmap = scaleDownIfNeeded(sourceBitmap, SEGMENT_MAX_DIM)
            try {
                when (mode) {
                    BackgroundRemovalMode.AUTO_SUBJECT -> {
                        // 1. Primary: ML Kit Subject Segmentation (general subjects)
                        val subjectMask = runCatching { runMlKitSubjectSegmentation(workBitmap) }.getOrNull()
                        if (subjectMask != null && subjectMask.foregroundCoverage(0.4f) in 0.004f..0.995f) {
                            return@runCatching subjectMask
                        }
                        // 2. Bundled Offline Fallback: ML Kit Selfie Segmentation (portraits/people)
                        val selfieMask = runCatching { runMlKitSelfieSegmentation(workBitmap) }.getOrNull()
                        if (selfieMask != null && selfieMask.foregroundCoverage(0.45f) in 0.015f..0.985f) {
                            return@runCatching selfieMask
                        }
                        // 3. Universal Fallback: Smart edge-flood backdrop cutout
                        computeSmartBackdropMaskFromBitmap(workBitmap)
                    }
                    BackgroundRemovalMode.PORTRAIT -> {
                        val selfieMask = runCatching { runMlKitSelfieSegmentation(workBitmap) }.getOrNull()
                        if (selfieMask != null && selfieMask.foregroundCoverage(0.35f) > 0.005f) {
                            selfieMask
                        } else {
                            // If no portrait subject detected, fall back to general subject AI or backdrop
                            runCatching { runMlKitSubjectSegmentation(workBitmap) }.getOrNull()
                                ?: computeSmartBackdropMaskFromBitmap(workBitmap)
                        }
                    }
                    BackgroundRemovalMode.SMART_COLOR -> {
                        computeSmartBackdropMaskFromBitmap(workBitmap)
                    }
                }
            } finally {
                if (workBitmap !== sourceBitmap && !workBitmap.isRecycled) {
                    workBitmap.recycle()
                }
            }
        }
    }

    /** Safe upper bound for full-resolution compositing (supports 32MP-64MP photos while blocking DoS headers). */
    const val MAX_COMPOSITE_PIXELS: Long = 100_000_000L

    /**
     * Composites [sourceBitmap] using [mask] and [config] (Transparent PNG cutout, Solid Color
     * replacement, or Portrait Bokeh Background Blur).
     *
     * Processes one row at a time using a compact blurred backdrop (~1 MB instead of a full
     * 128 MB+ scaled bitmap) so even 32MP-64MP exports keep peak memory minimal (#24).
     * When [inPlace] is true and [sourceBitmap] is mutable, writes directly back into
     * [sourceBitmap] to avoid allocating a second full-resolution bitmap.
     */
    fun applyBackgroundRemoval(
        sourceBitmap: Bitmap,
        mask: SubjectAlphaMask,
        config: BackgroundRemovalConfig,
        inPlace: Boolean = false
    ): Bitmap {
        val w = sourceBitmap.width
        val h = sourceBitmap.height
        val totalPixels = w.toLong() * h.toLong()
        require(w > 0 && h > 0 && totalPixels <= MAX_COMPOSITE_PIXELS) {
            "Source bitmap dimensions exceed safe processing limit"
        }

        val mw = mask.width
        val mh = mask.height
        val mData = mask.confidences
        if (mw <= 0 || mh <= 0 || mData.size < mw * mh) {
            return if (inPlace && sourceBitmap.isMutable) sourceBitmap
            else sourceBitmap.copy(Bitmap.Config.ARGB_8888, false)
        }

        val smallBlur: SmallBlurredBackdrop? = if (config.fillMode == BackgroundFillMode.BLUR_BG) {
            createSmallBlurredBackground(sourceBitmap, config.blurRadius)
        } else {
            null
        }

        val mutateInPlace = inPlace && sourceBitmap.isMutable
        val outBitmap = if (mutateInPlace) sourceBitmap else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (config.fillMode == BackgroundFillMode.TRANSPARENT && !outBitmap.hasAlpha()) {
            // Bitmaps decoded from JPEG start with hasAlpha=false even when ARGB_8888 & mutable;
            // PNG/WebP encoders drop alpha unless setHasAlpha(true) is set explicitly.
            outBitmap.setHasAlpha(true)
        }
        try {
            val srcRow = IntArray(w)
            val outRow = IntArray(w)
            val bgRow = if (smallBlur != null) IntArray(w) else null
            for (y in 0 until h) {
                sourceBitmap.getPixels(srcRow, 0, w, 0, y, w, 1)
                if (smallBlur != null && bgRow != null) {
                    sampleBlurredRow(
                        bgPixels = smallBlur.pixels,
                        bgWidth = smallBlur.width,
                        bgHeight = smallBlur.height,
                        y = y,
                        targetWidth = w,
                        targetHeight = h,
                        outRow = bgRow
                    )
                }
                compositeRow(
                    srcRow = srcRow,
                    bgRow = bgRow,
                    outRow = outRow,
                    y = y,
                    width = w,
                    height = h,
                    maskData = mData,
                    maskWidth = mw,
                    maskHeight = mh,
                    config = config
                )
                outBitmap.setPixels(outRow, 0, w, 0, y, w, 1)
            }
            return outBitmap
        } catch (t: Throwable) {
            if (!mutateInPlace && !outBitmap.isRecycled) outBitmap.recycle()
            throw t
        }
    }

    /** Bilinearly samples one full-res row from a compact blurred backdrop array (~1 MB). */
    fun sampleBlurredRow(
        bgPixels: IntArray,
        bgWidth: Int,
        bgHeight: Int,
        y: Int,
        targetWidth: Int,
        targetHeight: Int,
        outRow: IntArray
    ) {
        if (bgWidth <= 0 || bgHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) return
        val scaleX = if (targetWidth > 1) (bgWidth - 1).toFloat() / (targetWidth - 1).toFloat() else 0f
        val scaleY = if (targetHeight > 1) (bgHeight - 1).toFloat() / (targetHeight - 1).toFloat() else 0f
        val fy = y * scaleY
        val y0 = fy.toInt().coerceIn(0, bgHeight - 1)
        val y1 = min(y0 + 1, bgHeight - 1)
        val wy = fy - y0
        val row0 = y0 * bgWidth
        val row1 = y1 * bgWidth

        for (x in 0 until targetWidth) {
            val fx = x * scaleX
            val x0 = fx.toInt().coerceIn(0, bgWidth - 1)
            val x1 = min(x0 + 1, bgWidth - 1)
            val wx = fx - x0

            val p00 = bgPixels[row0 + x0]
            val p10 = bgPixels[row0 + x1]
            val p01 = bgPixels[row1 + x0]
            val p11 = bgPixels[row1 + x1]

            val rTop = ((p00 ushr 16) and 0xFF) + (((p10 ushr 16) and 0xFF) - ((p00 ushr 16) and 0xFF)) * wx
            val rBot = ((p01 ushr 16) and 0xFF) + (((p11 ushr 16) and 0xFF) - ((p01 ushr 16) and 0xFF)) * wx
            val gTop = ((p00 ushr 8) and 0xFF) + (((p10 ushr 8) and 0xFF) - ((p00 ushr 8) and 0xFF)) * wx
            val gBot = ((p01 ushr 8) and 0xFF) + (((p11 ushr 8) and 0xFF) - ((p01 ushr 8) and 0xFF)) * wx
            val bTop = (p00 and 0xFF) + ((p10 and 0xFF) - (p00 and 0xFF)) * wx
            val bBot = (p01 and 0xFF) + ((p11 and 0xFF) - (p01 and 0xFF)) * wx

            val r = (rTop + (rBot - rTop) * wy).roundToInt().coerceIn(0, 255)
            val g = (gTop + (gBot - gTop) * wy).roundToInt().coerceIn(0, 255)
            val b = (bTop + (bBot - bTop) * wy).roundToInt().coerceIn(0, 255)
            outRow[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    private class SmallBlurredBackdrop(val width: Int, val height: Int, val pixels: IntArray)

    /**
     * Pure JVM single-row compositor extracted from [applyBackgroundRemoval] so equivalence
     * tests can assert exact pixel parity against a whole-image reference implementation.
     */
    fun compositeRow(
        srcRow: IntArray,
        bgRow: IntArray?,
        outRow: IntArray,
        y: Int,
        width: Int,
        height: Int,
        maskData: FloatArray,
        maskWidth: Int,
        maskHeight: Int,
        config: BackgroundRemovalConfig
    ) {
        val solidR = (config.fillColorArgb ushr 16) and 0xFF
        val solidG = (config.fillColorArgb ushr 8) and 0xFF
        val solidB = config.fillColorArgb and 0xFF
        val scaleX = if (width > 1) (maskWidth - 1).toFloat() / (width - 1).toFloat() else 0f
        val scaleY = if (height > 1) (maskHeight - 1).toFloat() / (height - 1).toFloat() else 0f

        val fy = y * scaleY
        val y0 = fy.toInt().coerceIn(0, maskHeight - 1)
        val y1 = min(y0 + 1, maskHeight - 1)
        val wy = fy - y0
        val row0 = y0 * maskWidth
        val row1 = y1 * maskWidth

        for (x in 0 until width) {
            val fx = x * scaleX
            val x0 = fx.toInt().coerceIn(0, maskWidth - 1)
            val x1 = min(x0 + 1, maskWidth - 1)
            val wx = fx - x0

            // Bilinear confidence sampling for smooth scaling to full resolution
            val c00 = maskData[row0 + x0]
            val c10 = maskData[row0 + x1]
            val c01 = maskData[row1 + x0]
            val c11 = maskData[row1 + x1]
            val top = c00 + (c10 - c00) * wx
            val bot = c01 + (c11 - c01) * wx
            val conf = top + (bot - top) * wy

            val alphaInt = computeRefinedAlpha(
                confidence = conf,
                threshold = config.threshold,
                feather = config.feather,
                invertMask = config.invertMask
            )

            val px = srcRow[x]
            val srcA = (px ushr 24) and 0xFF
            val srcR = (px ushr 16) and 0xFF
            val srcG = (px ushr 8) and 0xFF
            val srcB = px and 0xFF

            outRow[x] = when (config.fillMode) {
                BackgroundFillMode.TRANSPARENT -> {
                    val finalA = (srcA * alphaInt) / 255
                    (finalA shl 24) or (srcR shl 16) or (srcG shl 8) or srcB
                }
                BackgroundFillMode.SOLID_COLOR -> {
                    val invA = 255 - alphaInt
                    val r = (srcR * alphaInt + solidR * invA) / 255
                    val g = (srcG * alphaInt + solidG * invA) / 255
                    val b = (srcB * alphaInt + solidB * invA) / 255
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                BackgroundFillMode.BLUR_BG -> {
                    val bg = bgRow?.get(x) ?: px
                    val bgR = (bg ushr 16) and 0xFF
                    val bgG = (bg ushr 8) and 0xFF
                    val bgB = bg and 0xFF
                    val invA = 255 - alphaInt
                    val r = (srcR * alphaInt + bgR * invA) / 255
                    val g = (srcG * alphaInt + bgG * invA) / 255
                    val b = (srcB * alphaInt + bgB * invA) / 255
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
    }

    /**
     * Estimates peak working-set bytes needed to export an image at `(width, height)`.
     * Used by the pre-flight memory guard before attempting a high-resolution render (#24).
     */
    fun estimateExportWorkingSetBytes(
        width: Int,
        height: Int,
        hasBackgroundRemoval: Boolean,
        hasBlurBackground: Boolean,
        hasTransform: Boolean = false
    ): Long {
        if (width <= 0 || height <= 0) return 0L
        val bitmapBytes = width.toLong() * height.toLong() * 4L
        var multiplier = 1L
        if (hasBackgroundRemoval) multiplier += 1L
        if (hasTransform) multiplier += 1L
        // Keep ~1 MB for compact blurred backdrop when bokeh blur is enabled.
        val blurBytes = if (hasBackgroundRemoval && hasBlurBackground) 1024L * 1024L else 0L
        // Reserve ~16 MB headroom for GC/runtime/encoder buffers.
        return bitmapBytes * multiplier + blurBytes + (16L * 1024L * 1024L)
    }

    /** Returns true when [estimatedBytes] fits comfortably within remaining JVM heap headroom. */
    fun fitsInHeapBudget(
        estimatedBytes: Long,
        maxHeapBytes: Long,
        usedHeapBytes: Long,
        safetyFraction: Double = 0.85
    ): Boolean {
        val available = (maxHeapBytes - usedHeapBytes).coerceAtLeast(0L)
        return estimatedBytes <= (available * safetyFraction).toLong()
    }

    /**
     * Maps a raw `[0f, 1f]` confidence score into a smooth `[0, 255]` alpha byte using a
     * Hermite smoothstep curve around [threshold] with half-band [feather].
     */
    fun computeRefinedAlpha(
        confidence: Float,
        threshold: Float,
        feather: Float,
        invertMask: Boolean = false
    ): Int {
        val c = if (invertMask) 1f - confidence else confidence
        val th = threshold.coerceIn(0.05f, 0.95f)
        val half = feather.coerceIn(0f, 0.40f)
        val alphaFloat = if (half <= 0.001f) {
            if (c >= th) 1f else 0f
        } else {
            val low = (th - half).coerceAtLeast(0f)
            val high = (th + half).coerceAtMost(1f)
            if (high <= low) {
                if (c >= th) 1f else 0f
            } else {
                val t = ((c - low) / (high - low)).coerceIn(0f, 1f)
                // Smoothstep (3t^2 - 2t^3) for natural anti-aliased edges
                t * t * (3f - 2f * t)
            }
        }
        return (alphaFloat * 255f).roundToInt().coerceIn(0, 255)
    }

    /**
     * Pure Kotlin smart backdrop segmentation algorithm:
     * 1. Samples perimeter pixels to estimate the dominant backdrop color(s) (via 2-cluster border means).
     * 2. Flood-fills inward from all 4 image edges across backdrop-like pixels so interior subject
     *    regions of similar color stay protected!
     * 3. Produces soft `[0f..1f]` foreground confidences along boundaries so the threshold & feather
     *    sliders work seamlessly.
     */
    fun computeSmartBackdropMask(
        pixels: IntArray,
        width: Int,
        height: Int
    ): SubjectAlphaMask {
        if (width <= 0 || height <= 0) {
            return SubjectAlphaMask(0, 0, FloatArray(0), "Smart Backdrop")
        }
        val totalLong = width.toLong() * height.toLong()
        require(totalLong <= 20_000_000L && pixels.size.toLong() >= totalLong) {
            "Backdrop mask dimensions exceed safe processing limit"
        }
        val total = totalLong.toInt()

        // 1. Collect border samples around all 4 edges
        val borderSamples = ArrayList<Int>(2 * (width + height))
        val stepX = max(1, width / 64)
        val stepY = max(1, height / 64)
        var x = 0
        while (x < width) {
            borderSamples.add(pixels[x])
            borderSamples.add(pixels[(height - 1) * width + x])
            x += stepX
        }
        var y = 0
        while (y < height) {
            borderSamples.add(pixels[y * width])
            borderSamples.add(pixels[y * width + (width - 1)])
            y += stepY
        }

        // Compute primary backdrop mean + secondary cluster mean (handles slight gradients/vignettes)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        for (px in borderSamples) {
            rSum += (px ushr 16) and 0xFF
            gSum += (px ushr 8) and 0xFF
            bSum += px and 0xFF
        }
        val n = max(1, borderSamples.size)
        val meanR = (rSum / n).toFloat()
        val meanG = (gSum / n).toFloat()
        val meanB = (bSum / n).toFloat()

        // Measure border variance to adapt distance sensitivity
        var distSum = 0f
        for (px in borderSamples) {
            distSum += colorDist(px, meanR, meanG, meanB)
        }
        val avgBorderSpread = distSum / n
        val maxBgDist = (avgBorderSpread * 2.4f + 42f).coerceIn(48f, 135f)
        val floodCutoff = (maxBgDist * 0.85f).coerceIn(36f, 115f)

        // 2. BFS flood-fill from image borders to identify exterior background connected to edges
        val visited = BooleanArray(total)
        val queue = IntArray(total)
        var head = 0
        var tail = 0

        fun tryEnqueue(idx: Int) {
            if (visited[idx]) return
            val d = colorDist(pixels[idx], meanR, meanG, meanB)
            if (d <= floodCutoff) {
                visited[idx] = true
                queue[tail++] = idx
            }
        }

        for (bx in 0 until width) {
            tryEnqueue(bx)
            tryEnqueue((height - 1) * width + bx)
        }
        for (by in 0 until height) {
            tryEnqueue(by * width)
            tryEnqueue(by * width + (width - 1))
        }

        val neighborStepTol = (avgBorderSpread * 1.15f + 24f).coerceIn(22f, 65f)
        while (head < tail) {
            val cur = queue[head++]
            val cx = cur % width
            val cy = cur / width
            val curPx = pixels[cur]

            fun checkNeighbor(nIdx: Int) {
                if (visited[nIdx]) return
                val nPx = pixels[nIdx]
                val dMean = colorDist(nPx, meanR, meanG, meanB)
                val dStep = colorDistPx(curPx, nPx)
                if (dMean <= maxBgDist && dStep <= neighborStepTol) {
                    visited[nIdx] = true
                    queue[tail++] = nIdx
                }
            }

            if (cx > 0) checkNeighbor(cur - 1)
            if (cx + 1 < width) checkNeighbor(cur + 1)
            if (cy > 0) checkNeighbor(cur - width)
            if (cy + 1 < height) checkNeighbor(cur + width)
        }

        // 3. Build continuous confidence array:
        //    - Exterior flooded pixels map 0.0..0.48 based on color distance from backdrop
        //    - Interior unvisited pixels map 0.52..1.0 based on color distance from backdrop
        val confidences = FloatArray(total)
        for (i in 0 until total) {
            val d = colorDist(pixels[i], meanR, meanG, meanB)
            confidences[i] = if (visited[i]) {
                ((d / maxBgDist).coerceIn(0f, 1f) * 0.44f)
            } else {
                // Interior subject pixel
                (0.62f + (d / maxBgDist).coerceIn(0f, 1f) * 0.38f).coerceIn(0.55f, 1f)
            }
        }

        // Single 3x3 smoothing pass on confidences to eliminate stair-step edges
        val smoothed = FloatArray(total)
        for (py in 0 until height) {
            val row = py * width
            for (px in 0 until width) {
                var sum = 0f
                var cnt = 0
                for (dy in -1..1) {
                    val ny = py + dy
                    if (ny !in 0 until height) continue
                    val nRow = ny * width
                    for (dx in -1..1) {
                        val nx = px + dx
                        if (nx !in 0 until width) continue
                        sum += confidences[nRow + nx]
                        cnt++
                    }
                }
                smoothed[row + px] = sum / max(1, cnt)
            }
        }

        return SubjectAlphaMask(
            width = width,
            height = height,
            confidences = smoothed,
            engineLabel = "Smart Backdrop"
        )
    }

    private fun computeSmartBackdropMaskFromBitmap(bitmap: Bitmap): SubjectAlphaMask {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return computeSmartBackdropMask(pixels, w, h)
    }

    private suspend fun runMlKitSubjectSegmentation(bitmap: Bitmap): SubjectAlphaMask {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundConfidenceMask()
            .build()
        val client = SubjectSegmentation.getClient(options)
        val input = InputImage.fromBitmap(bitmap, 0)
        return try {
            val result = suspendCancellableCoroutine { cont ->
                client.process(input)
                    .addOnSuccessListener { res ->
                        if (cont.isActive) cont.resume(res)
                    }
                    .addOnFailureListener { err ->
                        if (cont.isActive) cont.resumeWithException(err)
                    }
            }
            val maskBuf: FloatBuffer = result.foregroundConfidenceMask
                ?: error("Subject segmentation returned empty mask")
            val w = bitmap.width
            val h = bitmap.height
            val total = w * h
            val arr = FloatArray(total)
            maskBuf.rewind()
            val count = min(total, maskBuf.remaining())
            for (i in 0 until count) {
                arr[i] = maskBuf.get().coerceIn(0f, 1f)
            }
            SubjectAlphaMask(
                width = w,
                height = h,
                confidences = arr,
                engineLabel = "Subject AI"
            )
        } finally {
            runCatching { client.close() }
        }
    }

    private suspend fun runMlKitSelfieSegmentation(bitmap: Bitmap): SubjectAlphaMask {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val client = Segmentation.getClient(options)
        val input = InputImage.fromBitmap(bitmap, 0)
        return try {
            val mask = suspendCancellableCoroutine { cont ->
                client.process(input)
                    .addOnSuccessListener { res ->
                        if (cont.isActive) cont.resume(res)
                    }
                    .addOnFailureListener { err ->
                        if (cont.isActive) cont.resumeWithException(err)
                    }
            }
            val mw = mask.width
            val mh = mask.height
            require(mw > 0 && mh > 0 && mw.toLong() * mh.toLong() <= 20_000_000L) {
                "Segmentation mask dimensions exceed safe limit"
            }
            val buf = mask.buffer
            buf.rewind()
            val arr = FloatArray(mw * mh)
            for (i in arr.indices) {
                if (buf.remaining() >= 4) {
                    arr[i] = buf.float.coerceIn(0f, 1f)
                }
            }
            SubjectAlphaMask(
                width = mw,
                height = mh,
                confidences = arr,
                engineLabel = "Portrait AI"
            )
        } finally {
            runCatching { client.close() }
        }
    }

    /**
     * Fast, O(N) separable 2-pass box blur on a downscaled copy (~480px long edge, ~1 MB).
     * Callers sample rows bilinearly during compositing so no full-resolution blur bitmap is ever allocated.
     */
    private fun createSmallBlurredBackground(source: Bitmap, blurRadius: Int): SmallBlurredBackdrop {
        val w = source.width
        val h = source.height
        val downScale = max(1f, max(w, h) / 480f)
        val sw = max(1, (w / downScale).roundToInt())
        val sh = max(1, (h / downScale).roundToInt())
        val small = Bitmap.createScaledBitmap(source, sw, sh, true)
        val pixels = IntArray(sw * sh)
        try {
            small.getPixels(pixels, 0, sw, 0, 0, sw, sh)
        } finally {
            if (small !== source && !small.isRecycled) small.recycle()
        }

        val radius = blurRadius.coerceIn(3, 30)
        val temp = IntArray(sw * sh)
        // Two separable box-blur passes approximate a smooth Gaussian bokeh quickly
        repeat(2) {
            boxBlurHorizontal(pixels, temp, sw, sh, radius)
            boxBlurVertical(temp, pixels, sw, sh, radius)
        }

        return SmallBlurredBackdrop(sw, sh, pixels)
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val p = src[row + i.coerceIn(0, w - 1)]
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val pAdd = src[row + min(x + r + 1, w - 1)]
                val pSub = src[row + max(x - r, 0)]
                rSum += ((pAdd ushr 16) and 0xFF) - ((pSub ushr 16) and 0xFF)
                gSum += ((pAdd ushr 8) and 0xFF) - ((pSub ushr 8) and 0xFF)
                bSum += (pAdd and 0xFF) - (pSub and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -r..r) {
                val p = src[i.coerceIn(0, h - 1) * w + x]
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val pAdd = src[min(y + r + 1, h - 1) * w + x]
                val pSub = src[max(y - r, 0) * w + x]
                rSum += ((pAdd ushr 16) and 0xFF) - ((pSub ushr 16) and 0xFF)
                gSum += ((pAdd ushr 8) and 0xFF) - ((pSub ushr 8) and 0xFF)
                bSum += (pAdd and 0xFF) - (pSub and 0xFF)
            }
        }
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        val curMax = max(w, h)
        if (curMax <= maxDim) return src
        val scale = maxDim.toFloat() / curMax.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            max(1, (w * scale).roundToInt()),
            max(1, (h * scale).roundToInt()),
            true
        )
    }

    private fun colorDist(px: Int, r: Float, g: Float, b: Float): Float {
        val dr = ((px ushr 16) and 0xFF) - r
        val dg = ((px ushr 8) and 0xFF) - g
        val db = (px and 0xFF) - b
        return sqrt(0.30f * dr * dr + 0.59f * dg * dg + 0.11f * db * db) * 1.65f
    }

    private fun colorDistPx(p1: Int, p2: Int): Float {
        val dr = (((p1 ushr 16) and 0xFF) - ((p2 ushr 16) and 0xFF)).toFloat()
        val dg = (((p1 ushr 8) and 0xFF) - ((p2 ushr 8) and 0xFF)).toFloat()
        val db = ((p1 and 0xFF) - (p2 and 0xFF)).toFloat()
        return sqrt(0.30f * dr * dr + 0.59f * dg * dg + 0.11f * db * db) * 1.65f
    }
}
