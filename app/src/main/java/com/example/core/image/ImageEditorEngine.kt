package com.example.core.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.exifinterface.media.ExifInterface
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Normalized crop rectangle in `[0f, 1f]` relative to the rotated/flipped image bounds.
 */
data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val width: Float get() = (right - left).coerceAtLeast(MIN_EXTENT)
    val height: Float get() = (bottom - top).coerceAtLeast(MIN_EXTENT)
    val isFull: Boolean get() = left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f

    fun clamped(): NormalizedCropRect {
        val l = left.coerceIn(0f, 1f - MIN_EXTENT)
        val t = top.coerceIn(0f, 1f - MIN_EXTENT)
        val r = right.coerceIn(l + MIN_EXTENT, 1f)
        val b = bottom.coerceIn(t + MIN_EXTENT, 1f)
        return NormalizedCropRect(l, t, r, b)
    }

    companion object {
        const val MIN_EXTENT = 0.08f
        val FULL = NormalizedCropRect(0f, 0f, 1f, 1f)

        /**
         * Fits a centered crop rect matching [targetAspect] (`width / height`) inside an image of
         * aspect ratio [imageAspect].
         */
        fun centeredForAspect(imageAspect: Float, targetAspect: Float): NormalizedCropRect {
            if (imageAspect <= 0f || targetAspect <= 0f) return FULL
            return if (imageAspect > targetAspect) {
                val fracW = (targetAspect / imageAspect).coerceIn(MIN_EXTENT, 1f)
                val margin = (1f - fracW) / 2f
                NormalizedCropRect(margin, 0f, 1f - margin, 1f)
            } else {
                val fracH = (imageAspect / targetAspect).coerceIn(MIN_EXTENT, 1f)
                val margin = (1f - fracH) / 2f
                NormalizedCropRect(0f, margin, 1f, 1f - margin)
            }
        }
    }
}

enum class CropAspectRatio(val label: String, val ratio: Float?) {
    FREE("Free", null),
    ORIGINAL("Original", -1f),
    SQUARE("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    CLASSIC_4_3("4:3", 4f / 3f),
    WIDE_16_9("16:9", 16f / 9f),
    STORY_9_16("9:16", 9f / 16f)
}

enum class ImageFilterPreset(val label: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    CINEMA("Cinema"),
    NOIR("Noir"),
    MONO("Mono"),
    SEPIA("Sepia"),
    WARM_GOLD("Warm"),
    COOL_MIST("Cool"),
    FADE_FILM("Fade"),
    DRAMATIC("Dramatic"),
    VINTAGE("Vintage"),
    INVERT("Invert")
}

enum class DrawToolType(val label: String) {
    PEN("Pen"),
    HIGHLIGHTER("Highlight"),
    ARROW("Arrow"),
    RECTANGLE("Box"),
    OVAL("Oval"),
    PIXELATE("Blur Mask"),
    HEAL("Heal")
}

data class NormalizedPoint(val x: Float, val y: Float)

data class DrawStroke(
    val id: String = UUID.randomUUID().toString(),
    val tool: DrawToolType,
    val colorArgb: Int,
    /** Brush width expressed as a fraction of the shorter image dimension (e.g., 0.012f). */
    val strokeWidthFraction: Float,
    val points: List<NormalizedPoint>
)

enum class TextBackgroundStyle(val label: String) {
    NONE("Clear"),
    TRANSLUCENT("Glass"),
    SOLID("Solid")
}

data class TextOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    /** Center X/Y in `[0f, 1f]` of the cropped image space. */
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    /** Text size as fraction of shorter image dimension. */
    val sizeFraction: Float = 0.065f,
    val colorArgb: Int = Color.WHITE,
    val backgroundStyle: TextBackgroundStyle = TextBackgroundStyle.TRANSLUCENT,
    val isBold: Boolean = true
)

enum class ImageExportFormat(val label: String, val extension: String, val mimeType: String) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WebP", "webp", "image/webp")
}

data class ImageExportOptions(
    val format: ImageExportFormat = ImageExportFormat.JPEG,
    val quality: Int = 92,
    val scalePercent: Int = 100,
    val overwriteOriginal: Boolean = false
)

/**
 * Complete, immutable, non-destructive edit document for the image editor.
 * Every user interaction produces a new snapshot for instant Undo/Redo.
 */
data class ImageEditState(
    val rotationQuarterTurns: Int = 0, // 0, 1, 2, 3 (multiples of 90 deg clockwise)
    val fineRotationDegrees: Float = 0f, // -45f..45f straighten
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropRect: NormalizedCropRect = NormalizedCropRect.FULL,
    val cropAspectRatio: CropAspectRatio = CropAspectRatio.FREE,
    val filterPreset: ImageFilterPreset = ImageFilterPreset.ORIGINAL,
    val filterIntensity: Float = 1f,
    val exposure: Float = 0f,      // -1f..1f
    val brightness: Float = 0f,    // -1f..1f
    val contrast: Float = 0f,      // -1f..1f
    val saturation: Float = 0f,    // -1f..1f
    val warmth: Float = 0f,        // -1f..1f
    val vignette: Float = 0f,      // 0f..1f
    val sharpness: Float = 0f,     // 0f..1f
    val strokes: List<DrawStroke> = emptyList(),
    val textItems: List<TextOverlayItem> = emptyList(),
    val backgroundRemoval: BackgroundRemovalConfig = BackgroundRemovalConfig()
) {
    val totalRotationDegrees: Float
        get() = ((rotationQuarterTurns % 4) * 90f) + fineRotationDegrees

    val hasTransparentBackground: Boolean
        get() = backgroundRemoval.enabled && backgroundRemoval.fillMode == BackgroundFillMode.TRANSPARENT

    val hasEdits: Boolean
        get() = (rotationQuarterTurns % 4) != 0 ||
            abs(fineRotationDegrees) > 0.05f ||
            flipHorizontal ||
            flipVertical ||
            !cropRect.isFull ||
            filterPreset != ImageFilterPreset.ORIGINAL ||
            abs(exposure) > 0.005f ||
            abs(brightness) > 0.005f ||
            abs(contrast) > 0.005f ||
            abs(saturation) > 0.005f ||
            abs(warmth) > 0.005f ||
            vignette > 0.005f ||
            sharpness > 0.005f ||
            strokes.isNotEmpty() ||
            textItems.isNotEmpty() ||
            backgroundRemoval.enabled
}

data class LoadedEditableImage(
    val previewBitmap: Bitmap,
    val originalWidth: Int,
    val originalHeight: Int,
    val sourceFile: File,
    val exifOrientation: Int
)

/**
 * Undo/Redo snapshot manager for [ImageEditState].
 */
class EditHistoryStack(initial: ImageEditState = ImageEditState(), private val maxEntries: Int = 40) {
    private val undoStack = ArrayDeque<ImageEditState>()
    private val redoStack = ArrayDeque<ImageEditState>()

    var current: ImageEditState = initial
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun push(next: ImageEditState): ImageEditState {
        if (next == current) return current
        undoStack.addLast(current)
        while (undoStack.size > maxEntries) {
            undoStack.removeFirst()
        }
        redoStack.clear()
        current = next
        return current
    }

    /** Updates the current state without adding an undo checkpoint (for continuous slider drags). */
    fun replaceCurrent(next: ImageEditState): ImageEditState {
        current = next
        return current
    }

    fun undo(): ImageEditState {
        if (undoStack.isEmpty()) return current
        redoStack.addLast(current)
        current = undoStack.removeLast()
        return current
    }

    fun redo(): ImageEditState {
        if (redoStack.isEmpty()) return current
        undoStack.addLast(current)
        current = redoStack.removeLast()
        return current
    }
}

/**
 * Pure image editing, color matrix math, EXIF-aware decoding, full-resolution rendering,
 * and file export engine.
 */
object ImageEditorEngine {

    private const val PREVIEW_MAX_DIM = 1600
    internal const val EXPORT_MAX_DIM = 8192
    internal const val SVG_EXPORT_MIN_LONG_EDGE = 1600

    /**
     * Loads a memory-safe, EXIF-upright preview bitmap plus true original dimensions.
     */
    suspend fun loadEditableImage(sourceFile: File): Result<LoadedEditableImage> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.isFile) { "Image file does not exist" }
            if (isSvgFile(sourceFile)) {
                val (rawW, rawH) = readSvgDimensions(sourceFile)
                val preview = decodeSvgBitmap(sourceFile, PREVIEW_MAX_DIM, minLongEdge = 1280)
                    ?: error("Unable to parse SVG image")
                return@runCatching LoadedEditableImage(
                    previewBitmap = preview,
                    originalWidth = rawW,
                    originalHeight = rawH,
                    sourceFile = sourceFile,
                    exifOrientation = ExifInterface.ORIENTATION_NORMAL
                )
            }
            val exifOrientation = readExifOrientation(sourceFile)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported or corrupted image file" }

            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            val swapped = exifOrientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                exifOrientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE

            val uprightW = if (swapped) rawH else rawW
            val uprightH = if (swapped) rawW else rawH

            val preview = decodeUprightBitmap(sourceFile, exifOrientation, PREVIEW_MAX_DIM)
                ?: error("Failed to decode image preview")

            LoadedEditableImage(
                previewBitmap = preview,
                originalWidth = uprightW,
                originalHeight = uprightH,
                sourceFile = sourceFile,
                exifOrientation = exifOrientation
            )
        }
    }

    /**
     * Generates a small square thumbnail for filter strip previews.
     */
    suspend fun buildFilterThumbBitmap(previewBitmap: Bitmap, maxEdge: Int = 180): Bitmap = withContext(Dispatchers.Default) {
        val w = previewBitmap.width
        val h = previewBitmap.height
        val scale = min(maxEdge.toFloat() / max(w, 1), maxEdge.toFloat() / max(h, 1)).coerceAtMost(1f)
        val tw = max(1, (w * scale).roundToInt())
        val th = max(1, (h * scale).roundToInt())
        Bitmap.createScaledBitmap(previewBitmap, tw, th, true)
    }

    /**
     * Builds the 20-element 4x5 Android/Compose color matrix combining tone adjustments and
     * the selected [ImageFilterPreset] blended by [ImageEditState.filterIntensity].
     */
    fun buildCombinedColorMatrixValues(state: ImageEditState): FloatArray {
        val matrix = FloatArray(20)
        setIdentity(matrix)

        // 1. Exposure (multiplicative gain: 2^(exposure * 0.85))
        if (abs(exposureVal(state)) > 0.001f) {
            val gain = Math.pow(2.0, (state.exposure * 0.85f).toDouble()).toFloat()
            val expMat = floatArrayOf(
                gain, 0f, 0f, 0f, 0f,
                0f, gain, 0f, 0f, 0f,
                0f, 0f, gain, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
            postConcat(matrix, expMat)
        }

        // 2. Contrast (centered around 128)
        if (abs(state.contrast) > 0.001f) {
            val c = (1f + state.contrast * 0.85f).coerceIn(0.2f, 2.2f)
            val translate = (-0.5f * c + 0.5f) * 255f
            val contrastMat = floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
            postConcat(matrix, contrastMat)
        }

        // 3. Brightness (additive offset)
        if (abs(state.brightness) > 0.001f) {
            val b = state.brightness * 90f
            val brightMat = floatArrayOf(
                1f, 0f, 0f, 0f, b,
                0f, 1f, 0f, 0f, b,
                0f, 0f, 1f, 0f, b,
                0f, 0f, 0f, 1f, 0f
            )
            postConcat(matrix, brightMat)
        }

        // 4. Saturation (Rec.709 luminance weights)
        if (abs(state.saturation) > 0.001f) {
            val s = (1f + state.saturation).coerceIn(0f, 2.2f)
            val inv = 1f - s
            val r = 0.2126f * inv
            val g = 0.7152f * inv
            val b = 0.0722f * inv
            val satMat = floatArrayOf(
                r + s, g, b, 0f, 0f,
                r, g + s, b, 0f, 0f,
                r, g, b + s, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
            postConcat(matrix, satMat)
        }

        // 5. Warmth / Temperature shift (red/blue balance)
        if (abs(state.warmth) > 0.001f) {
            val w = state.warmth
            val rScale = (1f + w * 0.18f).coerceIn(0.75f, 1.25f)
            val gScale = (1f + w * 0.04f).coerceIn(0.92f, 1.08f)
            val bScale = (1f - w * 0.20f).coerceIn(0.75f, 1.25f)
            val warmMat = floatArrayOf(
                rScale, 0f, 0f, 0f, w * 10f,
                0f, gScale, 0f, 0f, 0f,
                0f, 0f, bScale, 0f, -w * 10f,
                0f, 0f, 0f, 1f, 0f
            )
            postConcat(matrix, warmMat)
        }

        // 6. Filter preset blended by filterIntensity
        if (state.filterPreset != ImageFilterPreset.ORIGINAL && state.filterIntensity > 0.001f) {
            val presetMat = presetMatrixValues(state.filterPreset)
            val blended = lerpMatrix(identityMatrix(), presetMat, state.filterIntensity.coerceIn(0f, 1f))
            postConcat(matrix, blended)
        }

        return matrix
    }

    private fun exposureVal(state: ImageEditState): Float = state.exposure

    fun presetMatrixValues(preset: ImageFilterPreset): FloatArray = when (preset) {
        ImageFilterPreset.ORIGINAL -> identityMatrix()
        ImageFilterPreset.VIVID -> floatArrayOf(
            1.22f, -0.08f, -0.04f, 0f, 4f,
            -0.06f, 1.20f, -0.04f, 0f, 4f,
            -0.05f, -0.05f, 1.24f, 0f, 4f,
            0f, 0f, 0f, 1f, 0f
        )
        ImageFilterPreset.CINEMA -> floatArrayOf(
            1.10f, 0.05f, -0.05f, 0f, -6f,
            0.00f, 1.04f, 0.04f, 0f, -4f,
            -0.06f, 0.06f, 1.12f, 0f, 8f,
            0f, 0f, 0f, 1f, 0f
        )
        ImageFilterPreset.NOIR -> floatArrayOf(
            0.34f, 0.68f, 0.16f, 0f, -24f,
            0.34f, 0.68f, 0.16f, 0f, -24f,
            0.34f, 0.68f, 0.16f, 0f, -24f,
            0f, 0f, 0f, 1f, 0f
        )
        ImageFilterPreset.MONO -> floatArrayOf(
            0.299f, 0.587f, 0.114f, 0f, 0f,
            0.299f, 0.587f, 0.114f, 0f, 0f,
            0.299f, 0.587f, 0.114f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        ImageFilterPreset.SEPIA -> floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        ImageFilterPreset.WARM_GOLD -> floatArrayOf(
            1.14f, 0.04f, 0f, 0f, 10f,
            0f, 1.05f, 0f, 0f, 4f,
            0f, 0f, 0.86f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f
        )
        ImageFilterPreset.COOL_MIST -> floatArrayOf(
            0.90f, 0f, 0.04f, 0f, -4f,
            0f, 1.02f, 0.05f, 0f, 2f,
            0.02f, 0.06f, 1.16f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f
        )
        ImageFilterPreset.FADE_FILM -> floatArrayOf(
            0.92f, 0.04f, 0.04f, 0f, 22f,
            0.04f, 0.90f, 0.04f, 0f, 20f,
            0.04f, 0.05f, 0.88f, 0f, 26f,
            0f, 0f, 0f, 1f, 0f
        )
        ImageFilterPreset.DRAMATIC -> floatArrayOf(
            1.28f, -0.05f, -0.05f, 0f, -20f,
            -0.05f, 1.24f, -0.05f, 0f, -20f,
            -0.05f, -0.05f, 1.22f, 0f, -16f,
            0f, 0f, 0f, 1f, 0f
        )
        ImageFilterPreset.VINTAGE -> floatArrayOf(
            0.92f, 0.18f, 0.05f, 0f, 10f,
            0.08f, 0.88f, 0.08f, 0f, 6f,
            0.05f, 0.12f, 0.72f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f
        )
        ImageFilterPreset.INVERT -> floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    /**
     * Computes expected output pixel dimensions (width, height) given original upright dimensions,
     * current edit state, and export scale percentage.
     */
    fun computeOutputDimensions(
        originalWidth: Int,
        originalHeight: Int,
        state: ImageEditState,
        scalePercent: Int = 100
    ): Pair<Int, Int> {
        val quarterSwapped = (state.rotationQuarterTurns % 2) != 0
        val rotW = if (quarterSwapped) originalHeight else originalWidth
        val rotH = if (quarterSwapped) originalWidth else originalHeight
        val crop = state.cropRect.clamped()
        val croppedW = max(1, (rotW * crop.width).roundToInt())
        val croppedH = max(1, (rotH * crop.height).roundToInt())
        val factor = (scalePercent.coerceIn(10, 100) / 100f)
        val outW = max(1, (croppedW * factor).roundToInt())
        val outH = max(1, (croppedH * factor).roundToInt())
        return outW to outH
    }

    private fun transformEditAnnotations(
        state: ImageEditState,
        mapPoint: (Float, Float) -> NormalizedPoint,
        mapCrop: (NormalizedCropRect) -> NormalizedCropRect
    ): ImageEditState {
        return state.copy(
            cropRect = mapCrop(state.cropRect.clamped()).clamped(),
            strokes = state.strokes.map { stroke ->
                stroke.copy(points = stroke.points.map { p -> mapPoint(p.x, p.y) })
            },
            textItems = state.textItems.map { item ->
                val mapped = mapPoint(item.x, item.y)
                item.copy(x = mapped.x, y = mapped.y)
            }
        )
    }

    /** Rotates the image + crop + strokes + text overlays +90° clockwise so annotations stay locked to pixels. */
    fun rotateQuarterTurnsCw(state: ImageEditState): ImageEditState {
        val rotated = transformEditAnnotations(
            state = state,
            mapPoint = { x, y -> NormalizedPoint((1f - y).coerceIn(0f, 1f), x.coerceIn(0f, 1f)) },
            mapCrop = { c -> NormalizedCropRect(1f - c.bottom, c.left, 1f - c.top, c.right) }
        )
        return rotated.copy(rotationQuarterTurns = (state.rotationQuarterTurns + 1) % 4)
    }

    /** Rotates the image + crop + strokes + text overlays -90° counter-clockwise so annotations stay locked to pixels. */
    fun rotateQuarterTurnsCcw(state: ImageEditState): ImageEditState {
        val rotated = transformEditAnnotations(
            state = state,
            mapPoint = { x, y -> NormalizedPoint(y.coerceIn(0f, 1f), (1f - x).coerceIn(0f, 1f)) },
            mapCrop = { c -> NormalizedCropRect(c.top, 1f - c.right, c.bottom, 1f - c.left) }
        )
        return rotated.copy(rotationQuarterTurns = (state.rotationQuarterTurns + 3) % 4)
    }

    /**
     * Flips horizontally in screen space while mirroring crop + strokes + text overlays so annotations
     * stay locked to pixels. On 90°/270° rotated images, screen-horizontal corresponds to raw vertical.
     * Negates [ImageEditState.fineRotationDegrees] because flips are applied before rotation in rendering.
     */
    fun flipHorizontalPreservingAnnotations(state: ImageEditState): ImageEditState {
        val flipped = transformEditAnnotations(
            state = state,
            mapPoint = { x, y -> NormalizedPoint((1f - x).coerceIn(0f, 1f), y.coerceIn(0f, 1f)) },
            mapCrop = { c -> NormalizedCropRect(1f - c.right, c.top, 1f - c.left, c.bottom) }
        )
        val swapped = ((state.rotationQuarterTurns % 2) + 2) % 2 == 1
        val nextFine = -state.fineRotationDegrees
        return if (swapped) {
            flipped.copy(flipVertical = !state.flipVertical, fineRotationDegrees = nextFine)
        } else {
            flipped.copy(flipHorizontal = !state.flipHorizontal, fineRotationDegrees = nextFine)
        }
    }

    /**
     * Flips vertically in screen space while mirroring crop + strokes + text overlays so annotations
     * stay locked to pixels. On 90°/270° rotated images, screen-vertical corresponds to raw horizontal.
     * Negates [ImageEditState.fineRotationDegrees] because flips are applied before rotation in rendering.
     */
    fun flipVerticalPreservingAnnotations(state: ImageEditState): ImageEditState {
        val flipped = transformEditAnnotations(
            state = state,
            mapPoint = { x, y -> NormalizedPoint(x.coerceIn(0f, 1f), (1f - y).coerceIn(0f, 1f)) },
            mapCrop = { c -> NormalizedCropRect(c.left, 1f - c.bottom, c.right, 1f - c.top) }
        )
        val swapped = ((state.rotationQuarterTurns % 2) + 2) % 2 == 1
        val nextFine = -state.fineRotationDegrees
        return if (swapped) {
            flipped.copy(flipHorizontal = !state.flipHorizontal, fineRotationDegrees = nextFine)
        } else {
            flipped.copy(flipVertical = !state.flipVertical, fineRotationDegrees = nextFine)
        }
    }

    /** Resets rotation/flip/crop transform while projecting annotations cleanly back into full upright image space. */
    fun resetCropTransformPreservingAnnotations(state: ImageEditState): ImageEditState {
        var working = state
        // Undo rotation FIRST (since renderEditedBitmap applies flip before quarter-rotation)
        val turns = ((working.rotationQuarterTurns % 4) + 4) % 4
        repeat((4 - turns) % 4) {
            working = rotateQuarterTurnsCw(working)
        }
        working = working.copy(rotationQuarterTurns = 0)
        if (working.flipHorizontal) working = flipHorizontalPreservingAnnotations(working)
        if (working.flipVertical) working = flipVerticalPreservingAnnotations(working)
        val crop = working.cropRect.clamped()
        val projected = if (crop.isFull) {
            working
        } else {
            val scale = min(crop.width, crop.height).coerceIn(0.05f, 1f)
            working.copy(
                strokes = working.strokes.map { stroke ->
                    stroke.copy(
                        strokeWidthFraction = (stroke.strokeWidthFraction * scale).coerceAtLeast(0.002f),
                        points = stroke.points.map { p ->
                            NormalizedPoint(
                                x = (crop.left + p.x * crop.width).coerceIn(0f, 1f),
                                y = (crop.top + p.y * crop.height).coerceIn(0f, 1f)
                            )
                        }
                    )
                },
                textItems = working.textItems.map { item ->
                    item.copy(
                        sizeFraction = (item.sizeFraction * scale).coerceAtLeast(0.015f),
                        x = (crop.left + item.x * crop.width).coerceIn(0f, 1f),
                        y = (crop.top + item.y * crop.height).coerceIn(0f, 1f)
                    )
                }
            )
        }
        return projected.copy(
            rotationQuarterTurns = 0,
            fineRotationDegrees = 0f,
            flipHorizontal = false,
            flipVertical = false,
            cropRect = NormalizedCropRect.FULL,
            cropAspectRatio = CropAspectRatio.FREE
        )
    }

    /** Maps a normalized point `[0, 1]` inside the visible cropped/rotated/straightened/flipped image back to raw upright bitmap coords. */
    fun mapDisplayPointToRawImage(
        normX: Float,
        normY: Float,
        state: ImageEditState,
        rotAspect: Float = 1f
    ): NormalizedPoint {
        val crop = state.cropRect.clamped()
        var x = crop.left + normX.coerceIn(0f, 1f) * crop.width
        var y = crop.top + normY.coerceIn(0f, 1f) * crop.height
        if (abs(state.fineRotationDegrees) > 0.05f) {
            val safeAspect = rotAspect.takeIf { it.isFinite() && it > 0f } ?: 1f
            val radAbs = Math.toRadians(abs(state.fineRotationDegrees).toDouble())
            val sx = (safeAspect * cos(radAbs) + sin(radAbs)) / safeAspect
            val sy = (cos(radAbs) + safeAspect * sin(radAbs))
            val autoZoom = max(sx, sy).toFloat().coerceAtLeast(1f)
            // Inverse-rotate around (0.5, 0.5) in rotated aspect-corrected space, then inverse-scale by autoZoom
            val rad = Math.toRadians(-state.fineRotationDegrees.toDouble())
            val cosR = cos(rad).toFloat()
            val sinR = sin(rad).toFloat()
            val dx = (x - 0.5f) * safeAspect
            val dy = y - 0.5f
            val rx = (dx * cosR - dy * sinR) / autoZoom
            val ry = (dx * sinR + dy * cosR) / autoZoom
            x = rx / safeAspect + 0.5f
            y = ry + 0.5f
        }
        val turns = ((state.rotationQuarterTurns % 4) + 4) % 4
        when (turns) {
            1 -> {
                val tx = y
                val ty = 1f - x
                x = tx
                y = ty
            }
            2 -> {
                x = 1f - x
                y = 1f - y
            }
            3 -> {
                val tx = 1f - y
                val ty = x
                x = tx
                y = ty
            }
        }
        if (state.flipHorizontal) x = 1f - x
        if (state.flipVertical) y = 1f - y
        return NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
    }

    /**
     * Computes true export dimensions matching [decodeUprightBitmap] / [decodeSvgBitmap]
     * capping so the Save dialog never reports dimensions that export will silently downscale.
     */
    fun computeExportDimensions(
        originalWidth: Int,
        originalHeight: Int,
        state: ImageEditState,
        scalePercent: Int = 100,
        isSvg: Boolean = false
    ): Pair<Int, Int> {
        if (originalWidth <= 0 || originalHeight <= 0) return 1 to 1
        if (isSvg) {
            val baseMax = max(originalWidth, originalHeight).toFloat().coerceAtLeast(1f)
            val targetLong = baseMax.coerceIn(SVG_EXPORT_MIN_LONG_EDGE.toFloat(), EXPORT_MAX_DIM.toFloat())
            val s = targetLong / baseMax
            val baseW = (originalWidth * s).roundToInt().coerceIn(1, EXPORT_MAX_DIM)
            val baseH = (originalHeight * s).roundToInt().coerceIn(1, EXPORT_MAX_DIM)
            return computeOutputDimensions(baseW, baseH, state, scalePercent)
        }
        val rawTarget = computeOutputDimensions(originalWidth, originalHeight, state, scalePercent)
        val sample = computeDecodeSampleSize(
            rawWidth = originalWidth,
            rawHeight = originalHeight,
            maxDim = EXPORT_MAX_DIM,
            targetWidth = if (state.cropRect.isFull) rawTarget.first else null,
            targetHeight = if (state.cropRect.isFull) rawTarget.second else null
        )
        val decodedW = max(1, originalWidth / sample)
        val decodedH = max(1, originalHeight / sample)
        return if (state.cropRect.isFull) {
            val quarterSwapped = (state.rotationQuarterTurns % 2) != 0
            val rotDecodedW = if (quarterSwapped) decodedH else decodedW
            val rotDecodedH = if (quarterSwapped) decodedW else decodedH
            min(rawTarget.first, rotDecodedW).coerceAtLeast(1) to
                min(rawTarget.second, rotDecodedH).coerceAtLeast(1)
        } else {
            computeOutputDimensions(decodedW, decodedH, state, scalePercent)
        }
    }

    /**
     * Picks the largest power-of-2 `inSampleSize` that stays within [maxDim] without
     * undersampling below `[targetWidth] x [targetHeight]` (when provided).
     */
    fun computeDecodeSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        maxDim: Int,
        targetWidth: Int? = null,
        targetHeight: Int? = null
    ): Int {
        val rawMax = max(rawWidth, rawHeight)
        if (rawMax <= 0) return 1
        var sample = 1
        while (rawMax / sample > maxDim) {
            sample *= 2
        }
        if (targetWidth != null && targetHeight != null && targetWidth > 0 && targetHeight > 0) {
            // Note: rawWidth/rawHeight may be swapped relative to targetWidth/targetHeight when rotated 90/270.
            val rawLong = max(rawWidth, rawHeight)
            val rawShort = min(rawWidth, rawHeight)
            val targetLong = max(targetWidth, targetHeight)
            val targetShort = min(targetWidth, targetHeight)
            while (rawLong / (sample * 2) >= targetLong && rawShort / (sample * 2) >= targetShort) {
                sample *= 2
            }
        }
        return sample
    }

    /**
     * Renders the full edit pipeline onto a new [Bitmap] and writes it to disk, returning the
     * saved [File].
     */
    suspend fun exportEditedImage(
        context: Context,
        sourceFile: File,
        state: ImageEditState,
        options: ImageExportOptions,
        preferredOutputDirectory: File? = null,
        subjectMask: SubjectAlphaMask? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val isSvg = isSvgFile(sourceFile)
            val exifOrientation = if (isSvg) ExifInterface.ORIENTATION_NORMAL else readExifOrientation(sourceFile)
            var explicitTargetSize: Pair<Int, Int>? = null
            val decoded = if (isSvg) {
                decodeSvgBitmap(sourceFile, EXPORT_MAX_DIM, minLongEdge = SVG_EXPORT_MIN_LONG_EDGE)
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
                val swapped = exifOrientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                    exifOrientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                    exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                    exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE
                val uprightW = if (swapped) bounds.outHeight else bounds.outWidth
                val uprightH = if (swapped) bounds.outWidth else bounds.outHeight
                if (uprightW > 0 && uprightH > 0 && state.cropRect.isFull) {
                    explicitTargetSize = computeExportDimensions(uprightW, uprightH, state, options.scalePercent, isSvg = false)
                }
                val target = if (uprightW > 0 && uprightH > 0 && state.cropRect.isFull) {
                    computeOutputDimensions(uprightW, uprightH, state, options.scalePercent)
                } else null
                decodeUprightBitmap(
                    file = sourceFile,
                    exifOrientation = exifOrientation,
                    maxDim = EXPORT_MAX_DIM,
                    targetWidth = target?.first,
                    targetHeight = target?.second,
                    mutable = true
                )
            } ?: error("Could not decode source image for export")

            val rendered = try {
                renderEditedBitmap(
                    source = decoded,
                    state = state,
                    scalePercent = options.scalePercent,
                    subjectMask = subjectMask,
                    allowMutateSource = true,
                    targetSizeOverride = explicitTargetSize
                )
            } catch (t: Throwable) {
                if (!decoded.isRecycled) decoded.recycle()
                throw t
            }
            if (rendered !== decoded && !decoded.isRecycled) {
                decoded.recycle()
            }

            val outputFile = try {
                // Never overwrite a vector .svg file with rasterized PNG/JPEG/WebP bytes
                val targetFile = if (options.overwriteOriginal && !isSvg && sourceFile.parentFile?.canWrite() == true) {
                    sourceFile
                } else {
                    resolveCopyOutputFile(sourceFile, options.format, preferredOutputDirectory)
                }

                // Write atomically via temp sibling then rename so original is never corrupted on failure
                val parent = targetFile.parentFile ?: error("Output directory unavailable")
                if (!parent.exists()) parent.mkdirs()
                val tempOut = File(parent, ".openfile_edit_${UUID.randomUUID().toString().take(8)}.tmp")
                try {
                    // Flatten transparent cutouts onto white in-place row-by-row to avoid
                    // allocating a second full-resolution bitmap during JPEG export (#24).
                    if (options.format == ImageExportFormat.JPEG && state.hasTransparentBackground) {
                        flattenAlphaOntoWhiteInPlace(rendered)
                    }
                    FileOutputStream(tempOut).use { fos ->
                        val compressFormat = when (options.format) {
                            ImageExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
                            ImageExportFormat.PNG -> Bitmap.CompressFormat.PNG
                            ImageExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                Bitmap.CompressFormat.WEBP_LOSSY
                            } else {
                                @Suppress("DEPRECATION")
                                Bitmap.CompressFormat.WEBP
                            }
                        }
                        val ok = rendered.compress(compressFormat, options.quality.coerceIn(50, 100), fos)
                        if (!ok) error("Failed to encode image as ${options.format.label}")
                        fos.flush()
                    }

                    if (targetFile.exists()) {
                        val backup = File(parent, ".${targetFile.name}.bak_${UUID.randomUUID().toString().take(4)}")
                        val backedUp = targetFile.renameTo(backup)
                        try {
                            if (!tempOut.renameTo(targetFile)) {
                                tempOut.copyTo(targetFile, overwrite = true)
                                tempOut.delete()
                            }
                            if (backedUp) runCatching { backup.delete() }
                        } catch (writeErr: Throwable) {
                            if (backedUp && backup.exists() && !targetFile.exists()) {
                                runCatching { backup.renameTo(targetFile) }
                            }
                            throw writeErr
                        }
                    } else if (!tempOut.renameTo(targetFile)) {
                        tempOut.copyTo(targetFile, overwrite = true)
                        tempOut.delete()
                    }
                } catch (t: Throwable) {
                    runCatching { tempOut.delete() }
                    throw t
                }

                runCatching {
                    MediaScannerConnection.scanFile(
                        context.applicationContext,
                        arrayOf(targetFile.absolutePath),
                        arrayOf(options.format.mimeType),
                        null
                    )
                }
                targetFile
            } finally {
                if (!rendered.isRecycled) rendered.recycle()
            }

            outputFile
        }.recoverCatching { err ->
            if (err is OutOfMemoryError) {
                throw ExportOutOfMemoryException(
                    "Not enough memory to save at ${options.scalePercent}% scale.",
                    err
                )
            }
            throw err
        }
    }

    /** Actionable OOM failure raised during high-resolution export so UI can offer lower scales (#24). */
    class ExportOutOfMemoryException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

    private fun flattenAlphaOntoWhiteInPlace(bitmap: Bitmap) {
        if (!bitmap.isMutable) return
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return
        val row = IntArray(w)
        for (y in 0 until h) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            flattenRowOntoWhite(row)
            bitmap.setPixels(row, 0, w, 0, y, w, 1)
        }
    }

    /** Pure JVM row helper: alpha-blends each ARGB pixel over opaque white in-place. */
    fun flattenRowOntoWhite(row: IntArray) {
        for (x in row.indices) {
            val px = row[x]
            val a = (px ushr 24) and 0xFF
            if (a == 255) continue
            val invA = 255 - a
            val r = (((px ushr 16) and 0xFF) * a + 255 * invA) / 255
            val g = (((px ushr 8) and 0xFF) * a + 255 * invA) / 255
            val b = ((px and 0xFF) * a + 255 * invA) / 255
            row[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    /**
     * Resolves a non-colliding copy file path in the source directory (or Pictures/OpenFile Edited
     * if the source directory is read-only or inside the app cache).
     */
    fun resolveCopyOutputFile(
        sourceFile: File,
        format: ImageExportFormat,
        preferredOutputDirectory: File? = null
    ): File {
        val parent = preferredOutputDirectory?.takeIf { it.exists() || it.mkdirs() }
            ?: sourceFile.parentFile?.takeIf {
                it.canWrite() && !it.absolutePath.contains("/cache/")
            }
            ?: File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "OpenFile Edited"
            ).apply { mkdirs() }

        val base = sourceFile.nameWithoutExtension
            .removeSuffix("_edited")
            .ifBlank { "image" }
        var candidate = File(parent, "${base}_edited.${format.extension}")
        var counter = 2
        while (candidate.exists()) {
            candidate = File(parent, "${base}_edited_${counter}.${format.extension}")
            counter++
        }
        return candidate
    }

    /**
     * Applies transforms (rotation, flip, fine straighten, crop), color matrix adjustments/filters,
     * sharpness, vignette, drawing/pixelate strokes, and text overlays to [source].
     *
     * Uses a single combined transform/crop/color pass and in-place row-wise cutout/sharpen when
     * [allowMutateSource] is true so peak native RAM stays near 1x-2x instead of 3x-4x (#24).
     */
    fun renderEditedBitmap(
        source: Bitmap,
        state: ImageEditState,
        scalePercent: Int = 100,
        subjectMask: SubjectAlphaMask? = null,
        allowMutateSource: Boolean = false,
        targetSizeOverride: Pair<Int, Int>? = null
    ): Bitmap {
        // 0. Optional Background Removal (in-place when exporting our own mutable decoded bitmap)
        val cutoutSource = if (state.backgroundRemoval.enabled && subjectMask != null) {
            BackgroundRemoverEngine.applyBackgroundRemoval(
                sourceBitmap = source,
                mask = subjectMask,
                config = state.backgroundRemoval,
                inPlace = allowMutateSource && source.isMutable
            )
        } else {
            source
        }

        // Compute rotated dimensions and single-pass transform matrix (quarter rotate + flip + fine straighten + crop + scale)
        val quarterTurns = ((state.rotationQuarterTurns % 4) + 4) % 4
        val quarterDeg = quarterTurns * 90f
        val quarterSwapped = (quarterTurns % 2) != 0
        val srcW = cutoutSource.width
        val srcH = cutoutSource.height
        val rotW = if (quarterSwapped) srcH else srcW
        val rotH = if (quarterSwapped) srcW else srcH

        val crop = state.cropRect.clamped()
        val cropLeft = (crop.left * rotW).roundToInt().coerceIn(0, max(0, rotW - 1))
        val cropTop = (crop.top * rotH).roundToInt().coerceIn(0, max(0, rotH - 1))
        val cropW = (crop.width * rotW).roundToInt().coerceIn(1, rotW - cropLeft)
        val cropH = (crop.height * rotH).roundToInt().coerceIn(1, rotH - cropTop)

        val scaleFactor = (scalePercent.coerceIn(10, 100) / 100f)
        val outW = (targetSizeOverride?.first ?: (cropW * scaleFactor).roundToInt()).coerceAtLeast(1)
        val outH = (targetSizeOverride?.second ?: (cropH * scaleFactor).roundToInt()).coerceAtLeast(1)

        val combinedMatrixValues = buildCombinedColorMatrixValues(state)
        val isIdentityColor = isIdentityColorMatrix(combinedMatrixValues)
        val hasBaseTransform = state.flipHorizontal || state.flipVertical || quarterTurns != 0
        val hasFineRotate = abs(state.fineRotationDegrees) > 0.05f
        val canReuseCutout = cutoutSource.isMutable &&
            (allowMutateSource || cutoutSource !== source) &&
            !hasBaseTransform &&
            !hasFineRotate &&
            crop.isFull &&
            outW == srcW &&
            outH == srcH &&
            isIdentityColor

        val result = try {
            if (canReuseCutout) {
                cutoutSource
            } else {
                val dest = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                try {
                    val canvas = Canvas(dest)
                    try {
                        val m = Matrix()
                        // Center source at origin, apply flip & quarter-turn rotation, move to rotated bounds
                        m.postTranslate(-srcW / 2f, -srcH / 2f)
                        if (state.flipHorizontal || state.flipVertical) {
                            m.postScale(if (state.flipHorizontal) -1f else 1f, if (state.flipVertical) -1f else 1f)
                        }
                        if (quarterDeg != 0f) {
                            m.postRotate(quarterDeg)
                        }
                        // Apply fine straighten with auto-zoom around the rotated center
                        if (hasFineRotate) {
                            val rad = Math.toRadians(abs(state.fineRotationDegrees).toDouble())
                            val w = rotW.toDouble()
                            val h = rotH.toDouble()
                            val scaleX = (w * cos(rad) + h * sin(rad)) / w
                            val scaleY = (h * cos(rad) + w * sin(rad)) / h
                            val autoZoom = max(scaleX, scaleY).toFloat()
                            m.postRotate(state.fineRotationDegrees)
                            m.postScale(autoZoom, autoZoom)
                        }
                        // Translate rotated image center into place, apply crop origin, and scale to output size
                        m.postTranslate(rotW / 2f - cropLeft, rotH / 2f - cropTop)
                        m.postScale(outW.toFloat() / cropW.toFloat(), outH.toFloat() / cropH.toFloat())

                        val colorPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
                            if (!isIdentityColor) {
                                colorFilter = ColorMatrixColorFilter(ColorMatrix(combinedMatrixValues))
                            }
                        }
                        canvas.drawBitmap(cutoutSource, m, colorPaint)
                    } finally {
                        canvas.setBitmap(null)
                    }
                    dest
                } catch (t: Throwable) {
                    if (!dest.isRecycled) dest.recycle()
                    throw t
                }
            }
        } catch (t: Throwable) {
            if (cutoutSource !== source && !cutoutSource.isRecycled) cutoutSource.recycle()
            throw t
        }
        if (result !== cutoutSource && cutoutSource !== source && !cutoutSource.isRecycled) {
            cutoutSource.recycle()
        }

        // Optional unsharp-mask sharpness pass (in-place 3-row ring buffer when mutable!)
        val finalBitmap = try {
            if (state.sharpness > 0.02f) {
                val sharpened = applySharpen(result, state.sharpness, inPlace = result.isMutable)
                if (sharpened !== result && result !== source && !result.isRecycled) result.recycle()
                sharpened
            } else {
                result
            }
        } catch (t: Throwable) {
            if (result !== source && !result.isRecycled) result.recycle()
            throw t
        }

        val needsOverlay = state.vignette > 0.01f || state.strokes.isNotEmpty() || state.textItems.isNotEmpty()
        if (needsOverlay) {
            val overlayCanvas = Canvas(finalBitmap)
            try {
                // Optional vignette
                if (state.vignette > 0.01f) {
                    drawVignette(overlayCanvas, outW.toFloat(), outH.toFloat(), state.vignette)
                }

                // Draw strokes (including Mosaic/Pixelate privacy brush!)
                val minDim = min(outW, outH).toFloat()
                for (stroke in state.strokes) {
                    drawStrokeOnCanvas(overlayCanvas, finalBitmap, stroke, outW.toFloat(), outH.toFloat(), minDim)
                }

                // Draw text overlays
                for (item in state.textItems) {
                    drawTextOverlayOnCanvas(overlayCanvas, item, outW.toFloat(), outH.toFloat(), minDim)
                }
            } finally {
                // Detach Skia canvas immediately so rendered.recycle() frees native pixels without waiting for GC.
                overlayCanvas.setBitmap(null)
            }
        }

        return finalBitmap
    }

    private fun isIdentityColorMatrix(m: FloatArray): Boolean {
        val id = identityMatrix()
        for (i in 0 until 20) {
            if (abs(m[i] - id[i]) > 0.001f) return false
        }
        return true
    }

    private fun drawVignette(canvas: Canvas, width: Float, height: Float, amount: Float) {
        val radius = max(width, height) * 0.78f
        val alpha = (amount.coerceIn(0f, 1f) * 210f).roundToInt()
        val gradient = RadialGradient(
            width / 2f,
            height / 2f,
            radius.coerceAtLeast(1f),
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(alpha, 0, 0, 0)),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = gradient }
        canvas.drawRect(0f, 0f, width, height, paint)
    }

    private fun drawStrokeOnCanvas(
        canvas: Canvas,
        backingBitmap: Bitmap,
        stroke: DrawStroke,
        width: Float,
        height: Float,
        minDim: Float
    ) {
        if (stroke.points.isEmpty()) return
        val pxWidth = (stroke.strokeWidthFraction * minDim).coerceAtLeast(2f)

        if (stroke.tool == DrawToolType.PIXELATE) {
            val blockSize = max(8, (pxWidth * 0.65f).roundToInt())
            val paint = Paint().apply { style = Paint.Style.FILL }
            val radius = max(blockSize.toFloat(), pxWidth * 0.75f)
            val seenCells = HashSet<Long>()
            for (pt in stroke.points) {
                val cx = pt.x * width
                val cy = pt.y * height
                val startX = ((cx - radius) / blockSize).toInt() * blockSize
                val endX = ((cx + radius) / blockSize).toInt() * blockSize
                val startY = ((cy - radius) / blockSize).toInt() * blockSize
                val endY = ((cy + radius) / blockSize).toInt() * blockSize
                var bx = startX
                while (bx <= endX) {
                    var by = startY
                    while (by <= endY) {
                        val key = (bx.toLong() shl 32) or (by.toLong() and 0xFFFFFFFFL)
                        if (seenCells.add(key)) {
                            val sx = (bx + blockSize / 2).coerceIn(0, backingBitmap.width - 1)
                            val sy = (by + blockSize / 2).coerceIn(0, backingBitmap.height - 1)
                            paint.color = backingBitmap.getPixel(sx, sy)
                            canvas.drawRect(
                                bx.toFloat(),
                                by.toFloat(),
                                (bx + blockSize).toFloat(),
                                (by + blockSize).toFloat(),
                                paint
                            )
                        }
                        by += blockSize
                    }
                    bx += blockSize
                }
            }
            return
        }

        if (stroke.tool == DrawToolType.HEAL) {
            inpaintStrokeRegion(backingBitmap, stroke, width, height, pxWidth)
            return
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stroke.colorArgb
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = if (stroke.tool == DrawToolType.HIGHLIGHTER) pxWidth * 2.1f else pxWidth
            if (stroke.tool == DrawToolType.HIGHLIGHTER) {
                alpha = 110
            }
        }

        when (stroke.tool) {
            DrawToolType.PEN, DrawToolType.HIGHLIGHTER -> {
                if (stroke.points.size == 1) {
                    val p = stroke.points.first()
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(p.x * width, p.y * height, paint.strokeWidth / 2f, paint)
                } else {
                    val path = Path()
                    val first = stroke.points.first()
                    path.moveTo(first.x * width, first.y * height)
                    for (i in 1 until stroke.points.size) {
                        val prev = stroke.points[i - 1]
                        val cur = stroke.points[i]
                        val midX = (prev.x + cur.x) * 0.5f * width
                        val midY = (prev.y + cur.y) * 0.5f * height
                        path.quadTo(prev.x * width, prev.y * height, midX, midY)
                    }
                    val last = stroke.points.last()
                    path.lineTo(last.x * width, last.y * height)
                    canvas.drawPath(path, paint)
                }
            }
            DrawToolType.RECTANGLE -> {
                val p0 = stroke.points.first()
                val p1 = stroke.points.last()
                canvas.drawRect(
                    min(p0.x, p1.x) * width,
                    min(p0.y, p1.y) * height,
                    max(p0.x, p1.x) * width,
                    max(p0.y, p1.y) * height,
                    paint
                )
            }
            DrawToolType.OVAL -> {
                val p0 = stroke.points.first()
                val p1 = stroke.points.last()
                canvas.drawOval(
                    RectF(
                        min(p0.x, p1.x) * width,
                        min(p0.y, p1.y) * height,
                        max(p0.x, p1.x) * width,
                        max(p0.y, p1.y) * height
                    ),
                    paint
                )
            }
            DrawToolType.ARROW -> {
                val p0 = stroke.points.first()
                val p1 = stroke.points.last()
                val x0 = p0.x * width
                val y0 = p0.y * height
                val x1 = p1.x * width
                val y1 = p1.y * height
                canvas.drawLine(x0, y0, x1, y1, paint)
                val angle = atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
                val headLen = max(pxWidth * 4.2f, minDim * 0.035f)
                val headAngle = Math.toRadians(28.0)
                val hx1 = x1 - (headLen * cos(angle - headAngle)).toFloat()
                val hy1 = y1 - (headLen * sin(angle - headAngle)).toFloat()
                val hx2 = x1 - (headLen * cos(angle + headAngle)).toFloat()
                val hy2 = y1 - (headLen * sin(angle + headAngle)).toFloat()
                canvas.drawLine(x1, y1, hx1, hy1, paint)
                canvas.drawLine(x1, y1, hx2, hy2, paint)
            }
            DrawToolType.PIXELATE -> Unit
            DrawToolType.HEAL -> Unit
        }
    }

    /**
     * Single source of truth for clamping a text overlay's normalized center `[0f, 1f]` so its
     * rendered box stays inside `[0, frameExtent]` (1:1 WYSIWYG between drag preview and export).
     */
    fun clampTextOverlayCenter(normCenter: Float, boxExtent: Float, frameExtent: Float): Float {
        if (frameExtent <= 0f) return 0.5f
        val halfFrac = ((boxExtent * 0.5f) / frameExtent).coerceAtLeast(0f)
        if (halfFrac >= 0.5f) return 0.5f
        return normCenter.coerceIn(halfFrac, 1f - halfFrac)
    }

    private fun drawTextOverlayOnCanvas(
        canvas: Canvas,
        item: TextOverlayItem,
        width: Float,
        height: Float,
        minDim: Float
    ) {
        if (item.text.isBlank()) return
        val textSizePx = (item.sizeFraction * minDim).coerceAtLeast(16f)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.colorArgb
            textSize = textSizePx
            typeface = if (item.isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textAlign = Paint.Align.CENTER
            if (item.backgroundStyle == TextBackgroundStyle.NONE) {
                setShadowLayer(textSizePx * 0.14f, 0f, textSizePx * 0.05f, Color.argb(180, 0, 0, 0))
            }
        }
        val lines = item.text.split("\n")
        val fm = textPaint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent) * 1.15f
        val maxLineW = lines.maxOf { textPaint.measureText(it) }
        val totalH = lineHeight * lines.size
        val padH = if (item.backgroundStyle != TextBackgroundStyle.NONE) textSizePx * 0.45f else textSizePx * 0.15f
        val padV = if (item.backgroundStyle != TextBackgroundStyle.NONE) textSizePx * 0.28f else textSizePx * 0.10f
        val boxW = maxLineW + padH * 2f
        val boxH = totalH + padV * 2f
        val cx = clampTextOverlayCenter(item.x, boxW, width) * width
        val cy = clampTextOverlayCenter(item.y, boxH, height) * height

        if (item.backgroundStyle != TextBackgroundStyle.NONE) {
            val isLightText = Color.luminance(item.colorArgb) > 0.45f
            val bgColor = when (item.backgroundStyle) {
                TextBackgroundStyle.TRANSLUCENT -> if (isLightText) Color.argb(145, 16, 18, 24) else Color.argb(175, 255, 255, 255)
                TextBackgroundStyle.SOLID -> if (isLightText) Color.rgb(18, 20, 26) else Color.WHITE
                TextBackgroundStyle.NONE -> Color.TRANSPARENT
            }
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bgColor
                style = Paint.Style.FILL
            }
            val bgRect = RectF(
                cx - maxLineW / 2f - padH,
                cy - totalH / 2f - padV,
                cx + maxLineW / 2f + padH,
                cy + totalH / 2f + padV
            )
            canvas.drawRoundRect(bgRect, textSizePx * 0.35f, textSizePx * 0.35f, bgPaint)
        }

        var baseline = cy - totalH / 2f - fm.ascent + (lineHeight - (fm.descent - fm.ascent)) / 2f
        for (line in lines) {
            canvas.drawText(line, cx, baseline, textPaint)
            baseline += lineHeight
        }
    }

    /**
     * Lightweight 3x3 sharpening kernel blended by [strength] (`0f..1f`).
     */
    /**
     * Content-aware fill for the "Heal" brush (#26): masked pixels are reconstructed from
     * their surroundings via multi-source BFS from the mask boundary, followed by smoothing
     * passes that blend the fill seam. Pure JVM so it runs in unit tests without Android
     * graphics; the caller supplies a region's pixels and its boolean mask.
     */
    fun inpaintMaskedPixels(
        pixels: IntArray,
        mask: BooleanArray,
        width: Int,
        height: Int,
        smoothPasses: Int = 2
    ): IntArray {
        if (width <= 0 || height <= 0) return pixels
        val total = width * height
        if (pixels.size < total || mask.size < total) return pixels
        val out = pixels.copyOf()
        var maskedCount = 0
        for (i in 0 until total) if (mask[i]) maskedCount++
        // Nothing to heal, or nothing to sample from - leave the region untouched.
        if (maskedCount == 0 || maskedCount == total) return out

        val known = BooleanArray(total) { !mask[it] }
        val queued = BooleanArray(total)
        val queue = IntArray(total)
        var head = 0
        var tail = 0

        fun hasKnownNeighbor(x: Int, y: Int): Boolean {
            for (dy in -1..1) {
                val ny = y + dy
                if (ny !in 0 until height) continue
                for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = x + dx
                    if (nx !in 0 until width) continue
                    if (known[ny * width + nx]) return true
                }
            }
            return false
        }

        // Seed the frontier with every masked pixel that touches known content.
        for (y in 0 until height) {
            for (x in 0 until width) {
                val i = y * width + x
                if (!known[i] && hasKnownNeighbor(x, y)) {
                    queued[i] = true
                    queue[tail++] = i
                }
            }
        }

        while (head < tail) {
            val i = queue[head++]
            val x = i % width
            val y = i / width
            var a = 0f
            var r = 0f
            var g = 0f
            var b = 0f
            var weight = 0f
            for (dy in -1..1) {
                val ny = y + dy
                if (ny !in 0 until height) continue
                for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = x + dx
                    if (nx !in 0 until width) continue
                    val ni = ny * width + nx
                    if (!known[ni]) continue
                    val wgt = if (dx == 0 || dy == 0) 1f else 0.70710678f
                    val p = out[ni]
                    a += ((p ushr 24) and 0xFF) * wgt
                    r += ((p ushr 16) and 0xFF) * wgt
                    g += ((p ushr 8) and 0xFF) * wgt
                    b += (p and 0xFF) * wgt
                    weight += wgt
                }
            }
            if (weight > 0f) {
                val ia = (a / weight).roundToInt().coerceIn(0, 255)
                val ir = (r / weight).roundToInt().coerceIn(0, 255)
                val ig = (g / weight).roundToInt().coerceIn(0, 255)
                val ib = (b / weight).roundToInt().coerceIn(0, 255)
                out[i] = (ia shl 24) or (ir shl 16) or (ig shl 8) or ib
            }
            known[i] = true

            for (dy in -1..1) {
                val ny = y + dy
                if (ny !in 0 until height) continue
                for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = x + dx
                    if (nx !in 0 until width) continue
                    val ni = ny * width + nx
                    if (!known[ni] && !queued[ni]) {
                        queued[ni] = true
                        queue[tail++] = ni
                    }
                }
            }
        }

        repeat(smoothPasses.coerceIn(0, 8)) {
            val snapshot = out.copyOf()
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val i = y * width + x
                    if (!mask[i]) continue
                    var a = 0
                    var r = 0
                    var g = 0
                    var b = 0
                    var n = 0
                    for (dy in -1..1) {
                        val ny = y + dy
                        if (ny !in 0 until height) continue
                        for (dx in -1..1) {
                            val nx = x + dx
                            if (nx !in 0 until width) continue
                            val p = snapshot[ny * width + nx]
                            a += (p ushr 24) and 0xFF
                            r += (p ushr 16) and 0xFF
                            g += (p ushr 8) and 0xFF
                            b += p and 0xFF
                            n++
                        }
                    }
                    if (n > 0) {
                        out[i] = (((a / n) and 0xFF) shl 24) or (((r / n) and 0xFF) shl 16) or
                            (((g / n) and 0xFF) shl 8) or ((b / n) and 0xFF)
                    }
                }
            }
        }
        return out
    }

    /**
     * Rasterizes a Heal stroke into a mask and inpaints the covered region of [bitmap].
     * Work is tiled (with overlap for fill sources) so even a stroke across a 32 MP image
     * keeps transient buffers bounded.
     */
    private fun inpaintStrokeRegion(
        bitmap: Bitmap,
        stroke: DrawStroke,
        width: Float,
        height: Float,
        pxWidth: Float
    ) {
        if (stroke.points.isEmpty()) return
        val bw = bitmap.width
        val bh = bitmap.height
        if (bw <= 1 || bh <= 1) return
        val radius = (pxWidth / 2f).coerceAtLeast(1f)

        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in stroke.points) {
            minX = min(minX, p.x * bw)
            maxX = max(maxX, p.x * bw)
            minY = min(minY, p.y * bh)
            maxY = max(maxY, p.y * bh)
        }
        val pad = radius + 3f
        val left = (minX - pad).toInt().coerceIn(0, bw - 1)
        val top = (minY - pad).toInt().coerceIn(0, bh - 1)
        val right = (maxX + pad).toInt().coerceIn(left + 1, bw)
        val bottom = (maxY + pad).toInt().coerceIn(top + 1, bh)

        val tile = 768
        var ty = top
        while (ty < bottom) {
            val th = min(tile, bottom - ty)
            var tx = left
            while (tx < right) {
                val tw = min(tile, right - tx)
                inpaintTile(bitmap, stroke, tx, ty, tw, th, radius)
                tx += tw
            }
            ty += th
        }
    }

    private fun inpaintTile(
        bitmap: Bitmap,
        stroke: DrawStroke,
        coreLeft: Int,
        coreTop: Int,
        coreW: Int,
        coreH: Int,
        radius: Float
    ) {
        // Overlap gives the fill real pixels outside the tile; capped so huge brushes stay bounded.
        val pad = (radius.roundToInt() + 2).coerceIn(2, 128)
        val left = (coreLeft - pad).coerceAtLeast(0)
        val top = (coreTop - pad).coerceAtLeast(0)
        val right = (coreLeft + coreW + pad).coerceAtMost(bitmap.width)
        val bottom = (coreTop + coreH + pad).coerceAtMost(bitmap.height)
        val w = right - left
        val h = bottom - top
        if (w <= 0 || h <= 0) return

        val maskBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val maskPixels = try {
            val maskCanvas = Canvas(maskBitmap)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = radius * 2f
            }
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                maskCanvas.drawCircle(p.x * bitmap.width - left, p.y * bitmap.height - top, radius, maskPaint)
            } else {
                val path = Path()
                val first = stroke.points.first()
                path.moveTo(first.x * bitmap.width - left, first.y * bitmap.height - top)
                for (i in 1 until stroke.points.size) {
                    val prev = stroke.points[i - 1]
                    val cur = stroke.points[i]
                    val px = prev.x * bitmap.width - left
                    val py = prev.y * bitmap.height - top
                    val mx = (prev.x + cur.x) * 0.5f * bitmap.width - left
                    val my = (prev.y + cur.y) * 0.5f * bitmap.height - top
                    path.quadTo(px, py, mx, my)
                }
                val last = stroke.points.last()
                path.lineTo(last.x * bitmap.width - left, last.y * bitmap.height - top)
                maskCanvas.drawPath(path, maskPaint)
            }
            IntArray(w * h).also { maskBitmap.getPixels(it, 0, w, 0, 0, w, h) }
        } finally {
            if (!maskBitmap.isRecycled) maskBitmap.recycle()
        }
        val mask = BooleanArray(w * h) { ((maskPixels[it] ushr 24) and 0xFF) > 32 }
        if (!mask.any { it }) return

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, left, top, w, h)
        val filled = inpaintMaskedPixels(pixels, mask, w, h)
        bitmap.setPixels(filled, 0, w, left, top, w, h)
    }

    private fun applySharpen(src: Bitmap, strength: Float, inPlace: Boolean = false): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 3 || h < 3) return if (inPlace && src.isMutable) src else src.copy(Bitmap.Config.ARGB_8888, true)
        val k = (strength.coerceIn(0f, 1f) * 0.85f)
        val mutateInPlace = inPlace && src.isMutable
        val outBitmap = if (mutateInPlace) src else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            var prevRow = IntArray(w)
            var currRow = IntArray(w)
            var nextRow = IntArray(w)
            val outRow = IntArray(w)

            src.getPixels(prevRow, 0, w, 0, 0, w, 1)
            if (!mutateInPlace) {
                outBitmap.setPixels(prevRow, 0, w, 0, 0, w, 1)
            }
            src.getPixels(currRow, 0, w, 0, 1, w, 1)

            for (y in 1 until h - 1) {
                // Read row y+1 BEFORE overwriting row y so in-place writes never corrupt neighbor reads.
                src.getPixels(nextRow, 0, w, 0, y + 1, w, 1)
                sharpenRow(prevRow, currRow, nextRow, outRow, w, k)
                outBitmap.setPixels(outRow, 0, w, 0, y, w, 1)

                val recycled = prevRow
                prevRow = currRow
                currRow = nextRow
                nextRow = recycled
            }
            if (!mutateInPlace) {
                // Last row (currRow holds row h - 1) is copied unchanged.
                outBitmap.setPixels(currRow, 0, w, 0, h - 1, w, 1)
            }
            return outBitmap
        } catch (t: Throwable) {
            if (!mutateInPlace && !outBitmap.isRecycled) outBitmap.recycle()
            throw t
        }
    }

    /** Pure JVM 3x3 unsharp-mask row helper for pixel-exact equivalence testing. */
    fun sharpenRow(
        prevRow: IntArray,
        currRow: IntArray,
        nextRow: IntArray,
        outRow: IntArray,
        width: Int,
        k: Float
    ) {
        if (width <= 0) return
        outRow[0] = currRow[0]
        if (width == 1) return
        outRow[width - 1] = currRow[width - 1]
        for (x in 1 until width - 1) {
            val c = currRow[x]
            val t = prevRow[x]
            val b = nextRow[x]
            val l = currRow[x - 1]
            val r = currRow[x + 1]

            val a = (c ushr 24) and 0xFF
            val cr = (c ushr 16) and 0xFF
            val cg = (c ushr 8) and 0xFF
            val cb = c and 0xFF

            val nr = (cr + k * (4 * cr - ((t ushr 16) and 0xFF) - ((b ushr 16) and 0xFF) - ((l ushr 16) and 0xFF) - ((r ushr 16) and 0xFF))).roundToInt().coerceIn(0, 255)
            val ng = (cg + k * (4 * cg - ((t ushr 8) and 0xFF) - ((b ushr 8) and 0xFF) - ((l ushr 8) and 0xFF) - ((r ushr 8) and 0xFF))).roundToInt().coerceIn(0, 255)
            val nb = (cb + k * (4 * cb - (t and 0xFF) - (b and 0xFF) - (l and 0xFF) - (r and 0xFF))).roundToInt().coerceIn(0, 255)

            outRow[x] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
    }

    /** Returns true when [file] appears to be an SVG vector document. */
    fun isSvgFile(file: File): Boolean {
        if (file.extension.equals("svg", ignoreCase = true) ||
            file.extension.equals("svgz", ignoreCase = true)
        ) return true
        return runCatching {
            file.inputStream().use { input ->
                val buf = ByteArray(1024)
                val read = input.read(buf)
                if (read <= 0) return@runCatching false
                String(buf, 0, read, Charsets.UTF_8).contains("<svg", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    private fun readSvgDimensions(file: File): Pair<Int, Int> {
        return runCatching {
            file.inputStream().use { input ->
                val svg = com.caverock.androidsvg.SVG.getFromInputStream(input) ?: return@runCatching 1024 to 1024
                val vb = svg.documentViewBox
                val w = when {
                    vb != null && vb.width() > 0f -> vb.width()
                    svg.documentWidth > 0f -> svg.documentWidth
                    else -> 1024f
                }
                val h = when {
                    vb != null && vb.height() > 0f -> vb.height()
                    svg.documentHeight > 0f -> svg.documentHeight
                    else -> 1024f
                }
                w.roundToInt().coerceAtLeast(1) to h.roundToInt().coerceAtLeast(1)
            }
        }.getOrDefault(1024 to 1024)
    }

    private fun decodeSvgBitmap(file: File, maxDim: Int, minLongEdge: Int = 1024): Bitmap? {
        return try {
            val svg = file.inputStream().use { input ->
                com.caverock.androidsvg.SVG.getFromInputStream(input)
            } ?: return null
            val vb = svg.documentViewBox
            val rawW = when {
                vb != null && vb.width() > 0f -> vb.width()
                svg.documentWidth > 0f -> svg.documentWidth
                else -> 1024f
            }
            val rawH = when {
                vb != null && vb.height() > 0f -> vb.height()
                svg.documentHeight > 0f -> svg.documentHeight
                else -> 1024f
            }
            val baseMax = max(rawW, rawH).coerceAtLeast(1f)
            val targetLongEdge = baseMax.coerceIn(minLongEdge.toFloat(), maxDim.toFloat())
            val scale = targetLongEdge / baseMax
            val outW = (rawW * scale).roundToInt().coerceIn(1, maxDim)
            val outH = (rawH * scale).roundToInt().coerceIn(1, maxDim)

            svg.setDocumentPreserveAspectRatio(com.caverock.androidsvg.PreserveAspectRatio.LETTERBOX)
            svg.setDocumentWidth(outW.toFloat())
            svg.setDocumentHeight(outH.toFloat())

            val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            svg.renderToCanvas(canvas)
            bitmap
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun readExifOrientation(file: File): Int {
        return runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun decodeUprightBitmap(
        file: File,
        exifOrientation: Int,
        maxDim: Int,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        mutable: Boolean = false
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = computeDecodeSampleSize(
            rawWidth = bounds.outWidth,
            rawHeight = bounds.outHeight,
            maxDim = maxDim,
            targetWidth = targetWidth,
            targetHeight = targetHeight
        )
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = mutable
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null

        val m = Matrix()
        var needsTransform = false
        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> { m.postRotate(90f); needsTransform = true }
            ExifInterface.ORIENTATION_ROTATE_180 -> { m.postRotate(180f); needsTransform = true }
            ExifInterface.ORIENTATION_ROTATE_270 -> { m.postRotate(270f); needsTransform = true }
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> { m.postScale(-1f, 1f); needsTransform = true }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> { m.postScale(1f, -1f); needsTransform = true }
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f); needsTransform = true }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f); needsTransform = true }
        }
        if (!needsTransform) return decoded
        return try {
            val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
            if (upright !== decoded && !decoded.isRecycled) decoded.recycle()
            // Avoid a redundant full-resolution copy solely for mutability on EXIF-rotated photos;
            // downstream compositing/transforms already allocate mutable outputs only when needed.
            upright
        } catch (t: Throwable) {
            if (!decoded.isRecycled) decoded.recycle()
            throw t
        }
    }

    // ---- Pure Kotlin 4x5 ColorMatrix helpers (testable on pure JVM without android.graphics.ColorMatrix) ----

    fun identityMatrix(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )

    private fun setIdentity(dst: FloatArray) {
        val id = identityMatrix()
        id.copyInto(dst)
    }

    private fun lerpMatrix(a: FloatArray, b: FloatArray, t: Float): FloatArray {
        val out = FloatArray(20)
        for (i in 0 until 20) {
            out[i] = a[i] + (b[i] - a[i]) * t
        }
        return out
    }

    /** Computes `dst = post * dst` for 4x5 RGBA color matrices. */
    private fun postConcat(dst: FloatArray, post: FloatArray) {
        val tmp = FloatArray(20)
        for (row in 0 until 4) {
            val r = row * 5
            for (col in 0 until 4) {
                tmp[r + col] =
                    post[r + 0] * dst[0 * 5 + col] +
                    post[r + 1] * dst[1 * 5 + col] +
                    post[r + 2] * dst[2 * 5 + col] +
                    post[r + 3] * dst[3 * 5 + col]
            }
            tmp[r + 4] =
                post[r + 0] * dst[4] +
                post[r + 1] * dst[9] +
                post[r + 2] * dst[14] +
                post[r + 3] * dst[19] +
                post[r + 4]
        }
        tmp.copyInto(dst)
    }
}
