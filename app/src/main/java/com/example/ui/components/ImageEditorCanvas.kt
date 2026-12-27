package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.image.CropAspectRatio
import com.example.core.image.DrawStroke
import com.example.core.image.DrawToolType
import com.example.core.image.ImageEditState
import com.example.core.image.MaskBrushMode
import com.example.core.image.ImageEditorEngine
import com.example.core.image.NormalizedCropRect
import com.example.core.image.NormalizedPoint
import com.example.core.image.TextBackgroundStyle
import com.example.core.image.TextOverlayItem
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure immutable viewport transform for the Image Editor canvas (#62).
 * Screen space relates to unzoomed canvas space via:
 * `screen = center + pan + (canvas - center) * scale`.
 */
@Immutable
internal data class ImageEditorViewport(
    val scale: Float = MIN_SCALE,
    val panX: Float = 0f,
    val panY: Float = 0f
) {
    val isZoomed: Boolean get() = scale > 1.01f

    /** Maps a point from screen/container space back to unzoomed canvas space. */
    fun screenToCanvas(screenPoint: Offset, containerSize: Size): Offset {
        val cx = containerSize.width * 0.5f
        val cy = containerSize.height * 0.5f
        val safeScale = scale.coerceAtLeast(MIN_SCALE)
        return Offset(
            x = cx + (screenPoint.x - cx - panX) / safeScale,
            y = cy + (screenPoint.y - cy - panY) / safeScale
        )
    }

    /** Anchors pinch scaling at `centroid` while applying `panDelta` and clamping pan bounds. */
    fun transformBy(
        centroid: Offset,
        panDelta: Offset,
        zoomFactor: Float,
        containerSize: Size
    ): ImageEditorViewport {
        val safeZoom = if (zoomFactor.isNaN() || zoomFactor.isInfinite() || zoomFactor <= 0f) 1f else zoomFactor
        val safePanX = if (panDelta.x.isNaN() || panDelta.x.isInfinite()) 0f else panDelta.x
        val safePanY = if (panDelta.y.isNaN() || panDelta.y.isInfinite()) 0f else panDelta.y
        val safeCx = if (centroid.x.isNaN() || centroid.x.isInfinite()) containerSize.width * 0.5f else centroid.x
        val safeCy = if (centroid.y.isNaN() || centroid.y.isInfinite()) containerSize.height * 0.5f else centroid.y
        val nextScale = (scale * safeZoom).coerceIn(MIN_SCALE, MAX_SCALE)
        if (nextScale <= ZOOM_THRESHOLD) return IDENTITY

        val effZoom = nextScale / scale.coerceAtLeast(MIN_SCALE)
        val cx = containerSize.width * 0.5f
        val cy = containerSize.height * 0.5f
        val fx = safeCx - cx
        val fy = safeCy - cy
        val rawPanX = panX * effZoom + fx * (1f - effZoom) + safePanX
        val rawPanY = panY * effZoom + fy * (1f - effZoom) + safePanY
        return clampedPan(nextScale, rawPanX, rawPanY, containerSize)
    }

    /** Applies a screen-space single-finger pan delta with safe bounds clamping. */
    fun panBy(panDelta: Offset, containerSize: Size): ImageEditorViewport {
        if (!isZoomed) return IDENTITY
        val dx = if (panDelta.x.isNaN() || panDelta.x.isInfinite()) 0f else panDelta.x
        val dy = if (panDelta.y.isNaN() || panDelta.y.isInfinite()) 0f else panDelta.y
        return clampedPan(scale, panX + dx, panY + dy, containerSize)
    }

    /** Re-clamps pan offsets after container resize, rotation, or tool-tray height changes. */
    fun clampTo(containerSize: Size): ImageEditorViewport {
        if (!isZoomed) return IDENTITY
        return clampedPan(scale, panX, panY, containerSize)
    }

    /** Toggles between fit-to-screen (1x) and a 2.5x zoom anchored at `tapPoint`. */
    fun toggleDoubleTap(tapPoint: Offset, containerSize: Size): ImageEditorViewport {
        return if (isZoomed) {
            IDENTITY
        } else {
            transformBy(
                centroid = tapPoint,
                panDelta = Offset.Zero,
                zoomFactor = DOUBLE_TAP_ZOOM,
                containerSize = containerSize
            )
        }
    }

    private fun clampedPan(
        nextScale: Float,
        rawPanX: Float,
        rawPanY: Float,
        containerSize: Size
    ): ImageEditorViewport {
        val maxPanX = ((containerSize.width * (nextScale - 1f)) * 0.5f).coerceAtLeast(0f)
        val maxPanY = ((containerSize.height * (nextScale - 1f)) * 0.5f).coerceAtLeast(0f)
        return ImageEditorViewport(
            scale = nextScale,
            panX = rawPanX.coerceIn(-maxPanX, maxPanX),
            panY = rawPanY.coerceIn(-maxPanY, maxPanY)
        )
    }

    companion object {
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 10f
        const val ZOOM_THRESHOLD = 1.01f
        const val DOUBLE_TAP_ZOOM = 2.5f
        val IDENTITY = ImageEditorViewport(1f, 0f, 0f)
    }
}

enum class ImageEditorTab(val label: String) {
    CROP("Crop"),
    CUTOUT("Cutout"),
    FILTERS("Filters"),
    ADJUST("Adjust"),
    DRAW("Draw"),
    TEXT("Text")
}

private enum class CropDragHandle {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    RIGHT,
    TOP,
    BOTTOM,
    MOVE_BOX
}

@Composable
internal fun ImageEditorCanvas(
    previewBitmap: Bitmap,
    cutoutPreviewBitmap: Bitmap? = null,
    editState: ImageEditState,
    activeTab: ImageEditorTab,
    isComparingOriginal: Boolean,
    activeDrawTool: DrawToolType,
    activeDrawColor: Color,
    activeBrushWidthFraction: Float,
    selectedTextId: String?,
    onCropRectLiveChange: (NormalizedCropRect) -> Unit,
    onCropRectCommit: (NormalizedCropRect) -> Unit,
    onCropRectCancel: () -> Unit = {},
    onAddStroke: (DrawStroke) -> Unit,
    onSelectText: (String?) -> Unit,
    onMoveTextLive: (String, Float, Float) -> Unit,
    onMoveTextCommit: (String, Float, Float) -> Unit,
    onMoveTextCancel: () -> Unit = {},
    onEditTextRequested: (TextOverlayItem) -> Unit,
    maskBrushMode: MaskBrushMode = MaskBrushMode.NONE,
    maskBrushRadiusFraction: Float = 0.06f,
    onMaskBrushStrokeStart: () -> Unit = {},
    onMaskBrushPaint: (Float, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    onMaskBrushStrokeCancel: () -> Unit = {},
    resetViewportNonce: Int = 0,
    modifier: Modifier = Modifier
) {
    val activeBitmap = if (!isComparingOriginal && editState.backgroundRemoval.enabled && cutoutPreviewBitmap != null && !cutoutPreviewBitmap.isRecycled) {
        cutoutPreviewBitmap
    } else {
        previewBitmap
    }
    val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
    val density = LocalDensity.current
    val cropHandleToleranceBasePx = remember(density) { with(density) { 24.dp.toPx() } }

    // Keep latest values and callbacks accessible inside long-lived pointerInput(Unit) lambdas
    val latestEditState by rememberUpdatedState(editState)
    val latestActiveTab by rememberUpdatedState(activeTab)
    val latestDrawTool by rememberUpdatedState(activeDrawTool)
    val latestDrawColor by rememberUpdatedState(activeDrawColor)
    val latestBrushFraction by rememberUpdatedState(activeBrushWidthFraction)
    val latestSelectedTextId by rememberUpdatedState(selectedTextId)

    val latestOnCropRectLiveChange by rememberUpdatedState(onCropRectLiveChange)
    val latestOnCropRectCommit by rememberUpdatedState(onCropRectCommit)
    val latestOnCropRectCancel by rememberUpdatedState(onCropRectCancel)
    val latestOnAddStroke by rememberUpdatedState(onAddStroke)
    val latestOnSelectText by rememberUpdatedState(onSelectText)
    val latestOnMoveTextLive by rememberUpdatedState(onMoveTextLive)
    val latestOnMoveTextCommit by rememberUpdatedState(onMoveTextCommit)
    val latestOnMoveTextCancel by rememberUpdatedState(onMoveTextCancel)
    val latestOnEditTextRequested by rememberUpdatedState(onEditTextRequested)

    val latestMaskBrushMode by rememberUpdatedState(maskBrushMode)
    val latestMaskBrushRadius by rememberUpdatedState(maskBrushRadiusFraction)
    val latestOnMaskBrushStart by rememberUpdatedState(onMaskBrushStrokeStart)
    val latestOnMaskBrushPaint by rememberUpdatedState(onMaskBrushPaint)
    val latestOnMaskBrushCancel by rememberUpdatedState(onMaskBrushStrokeCancel)

    var activeStroke by remember { mutableStateOf<DrawStroke?>(null) }
    var activeMaskCursor by remember { mutableStateOf<Offset?>(null) }
    var viewport by remember { mutableStateOf(ImageEditorViewport.IDENTITY) }
    var isPanMode by remember { mutableStateOf(false) }
    var cancelToolGestureNonce by remember { mutableIntStateOf(0) }
    val textBoxRects = remember { mutableStateMapOf<String, Rect>() }
    val textBoxSizes = remember { mutableStateMapOf<String, IntSize>() }

    LaunchedEffect(editState.textItems) {
        val validIds = editState.textItems.mapTo(HashSet()) { it.id }
        textBoxRects.keys.toList().forEach { if (it !in validIds) textBoxRects.remove(it) }
        textBoxSizes.keys.toList().forEach { if (it !in validIds) textBoxSizes.remove(it) }
    }

    val gesturesEnabled = LocalGesturesEnabled.current
    val latestGesturesEnabled by rememberUpdatedState(gesturesEnabled)
    val latestViewport by rememberUpdatedState(viewport)
    val latestIsPanMode by rememberUpdatedState(isPanMode)

    LaunchedEffect(resetViewportNonce) {
        if (resetViewportNonce > 0) {
            viewport = ImageEditorViewport.IDENTITY
            isPanMode = false
        }
    }
    LaunchedEffect(viewport.isZoomed) {
        if (!viewport.isZoomed && isPanMode) {
            isPanMode = false
        }
    }

    val colorMatrixFilter = remember(editState, isComparingOriginal) {
        if (isComparingOriginal) {
            null
        } else {
            val vals = ImageEditorEngine.buildCombinedColorMatrixValues(editState)
            ColorFilter.colorMatrix(ColorMatrix(vals))
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("image_editor_canvas"),
        contentAlignment = Alignment.Center
    ) {
        val availW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val availH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Effective upright dimensions after 90-deg turns
        val quarterSwapped = !isComparingOriginal && (editState.rotationQuarterTurns % 2) != 0
        val rotW = (if (quarterSwapped) previewBitmap.height else previewBitmap.width).toFloat().coerceAtLeast(1f)
        val rotH = (if (quarterSwapped) previewBitmap.width else previewBitmap.height).toFloat().coerceAtLeast(1f)
        val rotAspect = rotW / rotH

        val showFullUncropped = activeTab == ImageEditorTab.CROP || isComparingOriginal
        val isCropTab = activeTab == ImageEditorTab.CROP
        val activeCrop = if (showFullUncropped) NormalizedCropRect.FULL else editState.cropRect.clamped()

        // Re-clamp pan offset whenever container dimensions change (rotation / tray height / split-screen)
        LaunchedEffect(availW, availH) {
            viewport = viewport.clampTo(Size(availW, availH))
        }
        // Reset zoom cleanly when switching between cropped & full-image Crop view while a crop is active
        LaunchedEffect(isCropTab) {
            if (!latestEditState.cropRect.isFull) {
                viewport = ImageEditorViewport.IDENTITY
                isPanMode = false
            }
        }

        val displayAspect = if (showFullUncropped) {
            rotAspect
        } else {
            (rotW * activeCrop.width) / (rotH * activeCrop.height).coerceAtLeast(1f)
        }

        // Fit the displayed rectangle into available canvas space
        val displayRect = remember(availW, availH, displayAspect) {
            val fitW: Float
            val fitH: Float
            if (availW / availH > displayAspect) {
                fitH = availH
                fitW = fitH * displayAspect
            } else {
                fitW = availW
                fitH = fitW / displayAspect
            }
            val left = (availW - fitW) / 2f
            val top = (availH - fitH) / 2f
            Rect(left, top, left + fitW, top + fitH)
        }

        val latestDisplayRect by rememberUpdatedState(displayRect)
        val latestRotAspect by rememberUpdatedState(rotAspect)
        val latestContainerSize by rememberUpdatedState(Size(availW, availH))

        // Compute where the full rotated image sits so that the activeCrop aligns exactly with displayRect
        val fullImageRect = remember(displayRect, activeCrop) {
            val fullW = displayRect.width / activeCrop.width
            val fullH = displayRect.height / activeCrop.height
            val fullLeft = displayRect.left - activeCrop.left * fullW
            val fullTop = displayRect.top - activeCrop.top * fullH
            Rect(fullLeft, fullTop, fullLeft + fullW, fullTop + fullH)
        }

        val fineScale = remember(editState.fineRotationDegrees, rotW, rotH, isComparingOriginal) {
            if (isComparingOriginal || abs(editState.fineRotationDegrees) <= 0.05f) {
                1f
            } else {
                val rad = Math.toRadians(abs(editState.fineRotationDegrees).toDouble())
                val sx = (rotW * cos(rad) + rotH * sin(rad)) / rotW
                val sy = (rotH * cos(rad) + rotW * sin(rad)) / rotH
                max(sx, sy).toFloat()
            }
        }

        val showPanToggle = viewport.isZoomed && (
            activeTab == ImageEditorTab.DRAW ||
                (activeTab == ImageEditorTab.CUTOUT && maskBrushMode != MaskBrushMode.NONE) ||
                activeTab == ImageEditorTab.TEXT
            )

        // Never leave sticky isPanMode active once the toggle pill hides (e.g., switching to CROP)
        LaunchedEffect(showPanToggle) {
            if (!showPanToggle && isPanMode) {
                isPanMode = false
            }
        }

        val latestTextFrame by rememberUpdatedState(
            if (showFullUncropped) cropSubRect(displayRect, editState.cropRect.clamped()) else displayRect
        )
        val latestCropHandleToleranceBasePx by rememberUpdatedState(cropHandleToleranceBasePx)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .pointerInput(Unit) {
                    // Multi-touch pinch-zoom & two-finger pan intercepted on Initial pass so it always
                    // wins over brush strokes, crop handles, text drags, and single-finger panning (#62).
                    // Key stays stable (Unit) so viewport updates never cancel an active pinch gesture (#55).
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (!latestGesturesEnabled) return@awaitEachGesture
                        var pinchActive = false
                        var didPinch = false
                        do {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                if (!pinchActive) {
                                    pinchActive = true
                                    didPinch = true
                                    activeStroke = null
                                    activeMaskCursor = null
                                    cancelToolGestureNonce++
                                }
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (centroid != Offset.Unspecified) {
                                    viewport = latestViewport.transformBy(
                                        centroid = centroid,
                                        panDelta = pan,
                                        zoomFactor = zoom,
                                        containerSize = latestContainerSize
                                    )
                                }
                                event.changes.forEach { ch ->
                                    if (ch.positionChanged()) ch.consume()
                                }
                            } else if (didPinch) {
                                // Prevent trailing finger movement/release from drawing a stray stroke
                                event.changes.forEach { ch ->
                                    if (ch.positionChanged() || !ch.pressed) ch.consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(Unit) {
                    // Unified screen-space single-finger router (#62):
                    // Keeps touchSlop in physical screen pixels regardless of zoom (1x..10x)
                    // and maps screen points back to unzoomed canvas space via viewport.screenToCanvas.
                    var currentCropHandle = CropDragHandle.NONE
                    var startCrop = NormalizedCropRect.FULL
                    var lastLiveCrop: NormalizedCropRect? = null
                    var cropCanvasDragAccum = Offset.Zero
                    var draggingTextId: String? = null
                    var startTextX = 0.5f
                    var startTextY = 0.5f
                    var textCanvasDragAccum = Offset.Zero
                    var lastMaskNormX = -1f
                    var lastMaskNormY = -1f
                    var activeMode = "" // "PAN", "CROP", "MASK", "DRAW", "TEXT"
                    var observedCancelNonce = cancelToolGestureNonce

                    fun cancelActiveModeIfLive() {
                        when (activeMode) {
                            "CROP" -> if (currentCropHandle != CropDragHandle.NONE) latestOnCropRectCancel()
                            "TEXT" -> if (draggingTextId != null) latestOnMoveTextCancel()
                            "MASK" -> if (lastMaskNormX >= 0f) latestOnMaskBrushCancel()
                        }
                    }

                    detectDragGestures(
                        onDragStart = { screenStart ->
                            observedCancelNonce = cancelToolGestureNonce
                            currentCropHandle = CropDragHandle.NONE
                            lastLiveCrop = null
                            draggingTextId = null
                            textCanvasDragAccum = Offset.Zero
                            lastMaskNormX = -1f
                            lastMaskNormY = -1f
                            activeMode = ""

                            val vp = latestViewport
                            val containerSize = latestContainerSize
                            val canvasPos = vp.screenToCanvas(screenStart, containerSize)
                            val rect = latestDisplayRect
                            val tab = latestActiveTab

                            if (latestIsPanMode) {
                                if (latestGesturesEnabled && vp.isZoomed) activeMode = "PAN"
                                return@detectDragGestures
                            }

                            when {
                                tab == ImageEditorTab.CROP -> {
                                    startCrop = latestEditState.cropRect.clamped()
                                    cropCanvasDragAccum = Offset.Zero
                                    currentCropHandle = hitTestCropHandle(
                                        pos = canvasPos,
                                        imageRect = rect,
                                        crop = startCrop,
                                        viewportScale = vp.scale,
                                        baseTolerancePx = latestCropHandleToleranceBasePx
                                    )
                                    activeMode = when {
                                        currentCropHandle != CropDragHandle.NONE -> "CROP"
                                        latestGesturesEnabled && vp.isZoomed -> "PAN"
                                        else -> ""
                                    }
                                }
                                tab == ImageEditorTab.TEXT -> {
                                    val hitItem = latestEditState.textItems.asReversed().firstOrNull { item ->
                                        textBoxRects[item.id]?.contains(canvasPos) == true
                                    }
                                    if (hitItem != null) {
                                        activeMode = "TEXT"
                                        draggingTextId = hitItem.id
                                        latestOnSelectText(hitItem.id)
                                        val frame = latestTextFrame
                                        val boxSize = textBoxSizes[hitItem.id] ?: IntSize.Zero
                                        startTextX = ImageEditorEngine.clampTextOverlayCenter(
                                            hitItem.x,
                                            boxSize.width.toFloat(),
                                            frame.width
                                        )
                                        startTextY = ImageEditorEngine.clampTextOverlayCenter(
                                            hitItem.y,
                                            boxSize.height.toFloat(),
                                            frame.height
                                        )
                                        textCanvasDragAccum = Offset.Zero
                                    } else if (latestGesturesEnabled && vp.isZoomed) {
                                        activeMode = "PAN"
                                    }
                                }
                                tab == ImageEditorTab.CUTOUT && latestMaskBrushMode != MaskBrushMode.NONE -> {
                                    if (!rect.contains(canvasPos)) return@detectDragGestures
                                    activeMode = "MASK"
                                    activeMaskCursor = canvasPos
                                    val nx = ((canvasPos.x - rect.left) / rect.width).coerceIn(0f, 1f)
                                    val ny = ((canvasPos.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                    val rawPt = ImageEditorEngine.mapDisplayPointToRawImage(nx, ny, latestEditState, latestRotAspect)
                                    lastMaskNormX = rawPt.x
                                    lastMaskNormY = rawPt.y
                                    latestOnMaskBrushStart()
                                    latestOnMaskBrushPaint(rawPt.x, rawPt.y, rawPt.x, rawPt.y)
                                }
                                tab == ImageEditorTab.DRAW -> {
                                    if (!rect.contains(canvasPos)) return@detectDragGestures
                                    activeMode = "DRAW"
                                    val nx = ((canvasPos.x - rect.left) / rect.width).coerceIn(0f, 1f)
                                    val ny = ((canvasPos.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                    activeStroke = DrawStroke(
                                        tool = latestDrawTool,
                                        colorArgb = latestDrawColor.toArgb(),
                                        strokeWidthFraction = latestBrushFraction,
                                        points = listOf(NormalizedPoint(nx, ny))
                                    )
                                }
                                latestGesturesEnabled && vp.isZoomed -> {
                                    activeMode = "PAN"
                                }
                            }
                        },
                        onDragEnd = {
                            if (observedCancelNonce == cancelToolGestureNonce) {
                                when (activeMode) {
                                    "CROP" -> if (currentCropHandle != CropDragHandle.NONE) {
                                        latestOnCropRectCommit((lastLiveCrop ?: latestEditState.cropRect).clamped())
                                    }
                                    "TEXT" -> draggingTextId?.let { id ->
                                        val frame = latestTextFrame
                                        val boxSize = textBoxSizes[id] ?: IntSize.Zero
                                        val finalX = ImageEditorEngine.clampTextOverlayCenter(
                                            startTextX + textCanvasDragAccum.x / frame.width.coerceAtLeast(1f),
                                            boxSize.width.toFloat(),
                                            frame.width
                                        )
                                        val finalY = ImageEditorEngine.clampTextOverlayCenter(
                                            startTextY + textCanvasDragAccum.y / frame.height.coerceAtLeast(1f),
                                            boxSize.height.toFloat(),
                                            frame.height
                                        )
                                        latestOnMoveTextCommit(id, finalX, finalY)
                                    }
                                    "DRAW" -> activeStroke?.let { s ->
                                        if (s.points.isNotEmpty()) latestOnAddStroke(s)
                                    }
                                }
                            } else {
                                cancelActiveModeIfLive()
                            }
                            activeStroke = null
                            activeMaskCursor = null
                            currentCropHandle = CropDragHandle.NONE
                            lastLiveCrop = null
                            draggingTextId = null
                            textCanvasDragAccum = Offset.Zero
                            lastMaskNormX = -1f
                            lastMaskNormY = -1f
                            activeMode = ""
                        },
                        onDragCancel = {
                            cancelActiveModeIfLive()
                            activeStroke = null
                            activeMaskCursor = null
                            currentCropHandle = CropDragHandle.NONE
                            lastLiveCrop = null
                            draggingTextId = null
                            textCanvasDragAccum = Offset.Zero
                            lastMaskNormX = -1f
                            lastMaskNormY = -1f
                            activeMode = ""
                        },
                        onDrag = { change, screenDelta ->
                            if (observedCancelNonce != cancelToolGestureNonce || activeMode.isEmpty()) {
                                return@detectDragGestures
                            }
                            val vp = latestViewport
                            val containerSize = latestContainerSize
                            val rect = latestDisplayRect
                            val canvasPos = vp.screenToCanvas(change.position, containerSize)

                            when (activeMode) {
                                "PAN" -> {
                                    if (latestGesturesEnabled && vp.isZoomed) {
                                        change.consume()
                                        viewport = vp.panBy(screenDelta, containerSize)
                                    }
                                }
                                "CROP" -> {
                                    if (currentCropHandle == CropDragHandle.NONE) return@detectDragGestures
                                    change.consume()
                                    cropCanvasDragAccum += screenDelta / vp.scale.coerceAtLeast(1f)
                                    val dx = cropCanvasDragAccum.x / rect.width.coerceAtLeast(1f)
                                    val dy = cropCanvasDragAccum.y / rect.height.coerceAtLeast(1f)
                                    val updated = applyCropDrag(
                                        start = startCrop,
                                        handle = currentCropHandle,
                                        dx = dx,
                                        dy = dy,
                                        aspectRatio = latestEditState.cropAspectRatio,
                                        imageAspect = latestRotAspect
                                    )
                                    lastLiveCrop = updated
                                    latestOnCropRectLiveChange(updated)
                                }
                                "TEXT" -> {
                                    val id = draggingTextId ?: return@detectDragGestures
                                    change.consume()
                                    textCanvasDragAccum += screenDelta / vp.scale.coerceAtLeast(1f)
                                    val frame = latestTextFrame
                                    val boxSize = textBoxSizes[id] ?: IntSize.Zero
                                    val liveX = ImageEditorEngine.clampTextOverlayCenter(
                                        startTextX + textCanvasDragAccum.x / frame.width.coerceAtLeast(1f),
                                        boxSize.width.toFloat(),
                                        frame.width
                                    )
                                    val liveY = ImageEditorEngine.clampTextOverlayCenter(
                                        startTextY + textCanvasDragAccum.y / frame.height.coerceAtLeast(1f),
                                        boxSize.height.toFloat(),
                                        frame.height
                                    )
                                    latestOnMoveTextLive(id, liveX, liveY)
                                }
                                "MASK" -> {
                                    if (lastMaskNormX < 0f) return@detectDragGestures
                                    change.consume()
                                    activeMaskCursor = canvasPos
                                    val nx = ((canvasPos.x - rect.left) / rect.width).coerceIn(0f, 1f)
                                    val ny = ((canvasPos.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                    val rawPt = ImageEditorEngine.mapDisplayPointToRawImage(nx, ny, latestEditState, latestRotAspect)
                                    latestOnMaskBrushPaint(lastMaskNormX, lastMaskNormY, rawPt.x, rawPt.y)
                                    lastMaskNormX = rawPt.x
                                    lastMaskNormY = rawPt.y
                                }
                                "DRAW" -> {
                                    val cur = activeStroke ?: return@detectDragGestures
                                    change.consume()
                                    val nx = ((canvasPos.x - rect.left) / rect.width).coerceIn(0f, 1f)
                                    val ny = ((canvasPos.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                    val pt = NormalizedPoint(nx, ny)
                                    val minStep = (0.003f / vp.scale.coerceAtLeast(1f)).coerceAtLeast(0.0005f)
                                    activeStroke = when (cur.tool) {
                                        DrawToolType.ARROW, DrawToolType.RECTANGLE, DrawToolType.OVAL -> {
                                            cur.copy(points = listOf(cur.points.first(), pt))
                                        }
                                        else -> {
                                            val last = cur.points.lastOrNull()
                                            if (last == null || hypot(pt.x - last.x, pt.y - last.y) >= minStep) {
                                                cur.copy(points = cur.points + pt)
                                            } else cur
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { tapPos ->
                            if (latestActiveTab == ImageEditorTab.TEXT && !latestIsPanMode) {
                                val canvasPos = latestViewport.screenToCanvas(tapPos, latestContainerSize)
                                val hitItem = latestEditState.textItems.asReversed().firstOrNull { item ->
                                    textBoxRects[item.id]?.contains(canvasPos) == true
                                }
                                when {
                                    hitItem == null -> latestOnSelectText(null)
                                    hitItem.id == latestSelectedTextId -> latestOnEditTextRequested(hitItem)
                                    else -> latestOnSelectText(hitItem.id)
                                }
                            }
                        },
                        onDoubleTap = { tapPos ->
                            val tab = latestActiveTab
                            if (tab == ImageEditorTab.TEXT && !latestIsPanMode) {
                                val canvasPos = latestViewport.screenToCanvas(tapPos, latestContainerSize)
                                val hitItem = latestEditState.textItems.asReversed().firstOrNull { item ->
                                    textBoxRects[item.id]?.contains(canvasPos) == true
                                }
                                if (hitItem != null) {
                                    latestOnSelectText(hitItem.id)
                                    latestOnEditTextRequested(hitItem)
                                    return@detectTapGestures
                                }
                            }
                            if (!latestGesturesEnabled) return@detectTapGestures
                            val allowDoubleTap = !latestIsPanMode && (
                                tab == ImageEditorTab.FILTERS ||
                                    tab == ImageEditorTab.ADJUST ||
                                    tab == ImageEditorTab.CROP ||
                                    (tab == ImageEditorTab.CUTOUT && latestMaskBrushMode == MaskBrushMode.NONE)
                                )
                            if (allowDoubleTap || latestIsPanMode) {
                                viewport = latestViewport.toggleDoubleTap(tapPos, latestContainerSize)
                            }
                        }
                    )
                }
        ) {
            // Unified GPU-transformed stage containing photo, crop frame, strokes, and text overlays.
            // Temporarily display original at IDENTITY when comparing across a crop or quarter-rotation.
            val stageViewport = if (isComparingOriginal &&
                (!editState.cropRect.isFull || editState.rotationQuarterTurns % 4 != 0)
            ) {
                ImageEditorViewport.IDENTITY
            } else {
                viewport
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = stageViewport.scale
                        scaleY = stageViewport.scale
                        translationX = stageViewport.panX
                        translationY = stageViewport.panY
                    }
            ) {
            // Main GPU-accelerated photo + overlays Canvas (all touch routing lives on outer Box in screen space)
            Canvas(
                modifier = Modifier.fillMaxSize()
            ) {
                // Clip strictly to the active display rectangle
                withTransform({
                    clipRect(
                        left = displayRect.left,
                        top = displayRect.top,
                        right = displayRect.right,
                        bottom = displayRect.bottom
                    )
                }) {
                    // Draw darkroom transparency checkerboard behind transparent cutouts
                    if (!isComparingOriginal && editState.hasTransparentBackground) {
                        val tile = 12.dp.toPx()
                        val light = Color(0xFF343946)
                        val dark = Color(0xFF232732)
                        var cyTile = displayRect.top
                        var rowIdx = 0
                        while (cyTile < displayRect.bottom) {
                            var cxTile = displayRect.left
                            var colIdx = 0
                            while (cxTile < displayRect.right) {
                                drawRect(
                                    color = if ((rowIdx + colIdx) % 2 == 0) light else dark,
                                    topLeft = Offset(cxTile, cyTile),
                                    size = Size(
                                        min(tile, displayRect.right - cxTile),
                                        min(tile, displayRect.bottom - cyTile)
                                    )
                                )
                                cxTile += tile
                                colIdx++
                            }
                            cyTile += tile
                            rowIdx++
                        }
                    }

                    // Draw photo with rotation, straighten, flip, and color matrix
                    val cx = fullImageRect.center.x
                    val cy = fullImageRect.center.y
                    val drawW = if (quarterSwapped) fullImageRect.height else fullImageRect.width
                    val drawH = if (quarterSwapped) fullImageRect.width else fullImageRect.height
                    val totalRot = if (isComparingOriginal) 0f else editState.totalRotationDegrees
                    val flipX = if (!isComparingOriginal && editState.flipHorizontal) -1f else 1f
                    val flipY = if (!isComparingOriginal && editState.flipVertical) -1f else 1f

                    withTransform({
                        translate(left = cx, top = cy)
                        rotate(degrees = totalRot, pivot = Offset.Zero)
                        scale(scaleX = flipX * fineScale, scaleY = flipY * fineScale, pivot = Offset.Zero)
                        translate(left = -drawW / 2f, top = -drawH / 2f)
                    }) {
                        if (!activeBitmap.isRecycled) {
                            drawImage(
                                image = imageBitmap,
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                                colorFilter = colorMatrixFilter
                            )
                        }
                    }

                    // Vignette preview overlay (applied in cropped coordinates when not comparing)
                    if (!isComparingOriginal && editState.vignette > 0.01f) {
                        val vigRect = if (showFullUncropped) {
                            cropSubRect(displayRect, editState.cropRect.clamped())
                        } else {
                            displayRect
                        }
                        val radius = max(vigRect.width, vigRect.height) * 0.78f
                        val alpha = (editState.vignette.coerceIn(0f, 1f) * 0.82f)
                        drawRect(
                            brush = Brush.radialGradient(
                                0f to Color.Transparent,
                                0.52f to Color.Transparent,
                                1f to Color.Black.copy(alpha = alpha),
                                center = vigRect.center,
                                radius = radius.coerceAtLeast(1f)
                            ),
                            topLeft = vigRect.topLeft,
                            size = vigRect.size
                        )
                    }

                    // Draw committed strokes + live stroke in the cropped image frame
                    if (!isComparingOriginal) {
                        val strokesRect = if (showFullUncropped) {
                            cropSubRect(displayRect, editState.cropRect.clamped())
                        } else {
                            displayRect
                        }
                        val allStrokes = if (activeStroke != null) editState.strokes + activeStroke!! else editState.strokes
                        for (stroke in allStrokes) {
                            drawComposeStroke(stroke, strokesRect)
                        }
                    }
                }

                // Crop overlay frame & handles when on Crop tab
                if (activeTab == ImageEditorTab.CROP && !isComparingOriginal) {
                    drawCropOverlay(displayRect, editState.cropRect.clamped(), viewport.scale)
                }

                // Live brush cursor ring while painting Erase/Restore mask strokes
                val cursor = activeMaskCursor
                if (activeTab == ImageEditorTab.CUTOUT && maskBrushMode != MaskBrushMode.NONE && cursor != null) {
                    val radiusPx = (maskBrushRadiusFraction * min(displayRect.width, displayRect.height)).coerceAtLeast(8f)
                    val ringColor = if (maskBrushMode == MaskBrushMode.ERASE) Color(0xFFFF5252) else Color(0xFF69F0AE)
                    drawCircle(
                        color = ringColor.copy(alpha = 0.22f),
                        radius = radiusPx,
                        center = cursor
                    )
                    drawCircle(
                        color = ringColor,
                        radius = radiusPx,
                        center = cursor,
                        style = Stroke(width = 2.dp.toPx() / viewport.scale.coerceAtLeast(1f))
                    )
                }
            }

            // Draggable & tappable Text Overlays (positioned accurately over cropped frame)
            if (!isComparingOriginal && editState.textItems.isNotEmpty()) {
                val textFrame = if (showFullUncropped) {
                    cropSubRect(displayRect, editState.cropRect.clamped())
                } else {
                    displayRect
                }
                val minDimPx = min(textFrame.width, textFrame.height).coerceAtLeast(1f)
                editState.textItems.forEach { item ->
                    val isSelected = activeTab == ImageEditorTab.TEXT && item.id == selectedTextId
                    val latestItem by rememberUpdatedState(item)
                    val fontSp = with(density) { (item.sizeFraction * minDimPx).coerceAtLeast(14f).toSp() }
                    val itemColor = Color(item.colorArgb)
                    val isLightText = itemColor.luminance() > 0.45f
                    val bgColor = when (item.backgroundStyle) {
                        TextBackgroundStyle.NONE -> Color.Transparent
                        TextBackgroundStyle.TRANSLUCENT -> if (isLightText) Color(0x90101218) else Color(0xB0FFFFFF)
                        TextBackgroundStyle.SOLID -> if (isLightText) Color(0xFF12141A) else Color.White
                    }

                    Box(
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                // Measure unbounded relative to the image frame width so long captions never wrap/clip weirdly,
                                // then place the box centered identically to ImageEditorEngine.drawTextOverlayOnCanvas (#41).
                                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                                val measured = IntSize(placeable.width, placeable.height)
                                val clampedX = ImageEditorEngine.clampTextOverlayCenter(
                                    latestItem.x,
                                    placeable.width.toFloat(),
                                    textFrame.width
                                )
                                val clampedY = ImageEditorEngine.clampTextOverlayCenter(
                                    latestItem.y,
                                    placeable.height.toFloat(),
                                    textFrame.height
                                )
                                val topLeftX = (textFrame.left + clampedX * textFrame.width - placeable.width * 0.5f).roundToInt()
                                val topLeftY = (textFrame.top + clampedY * textFrame.height - placeable.height * 0.5f).roundToInt()
                                textBoxSizes[latestItem.id] = measured
                                textBoxRects[latestItem.id] = Rect(
                                    left = topLeftX.toFloat(),
                                    top = topLeftY.toFloat(),
                                    right = (topLeftX + placeable.width).toFloat(),
                                    bottom = (topLeftY + placeable.height).toFloat()
                                )
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.place(topLeftX, topLeftY)
                                }
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .background(bgColor)
                            .then(
                                if (isSelected) {
                                    Modifier.border(
                                        1.5.dp / viewport.scale.coerceAtLeast(1f),
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(8.dp)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.text,
                            color = itemColor,
                            fontSize = fontSp,
                            fontWeight = if (item.isBold) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            } // End unified GPU-transformed stage

            // Screen-space Zoom Indicator, Fit/Reset button, and Hand/Pan toggle (#62)
            // Outer touch boxes enforce >= 48dp touch targets and 12dp spacing to prevent accidental zoom resets.
            if (viewport.isZoomed) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showPanToggle) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { isPanMode = !isPanMode }
                                .testTag("editor_pan_toggle_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isPanMode) MaterialTheme.colorScheme.primary
                                        else Color.Black.copy(alpha = 0.78f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isPanMode) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.28f),
                                        RoundedCornerShape(999.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PanTool,
                                    contentDescription = if (isPanMode) "Switch back to tool" else "Pan canvas",
                                    tint = if (isPanMode) MaterialTheme.colorScheme.onPrimary else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isPanMode) "Panning" else "Pan",
                                    color = if (isPanMode) MaterialTheme.colorScheme.onPrimary else Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                viewport = ImageEditorViewport.IDENTITY
                                isPanMode = false
                            }
                            .testTag("editor_zoom_reset_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.Black.copy(alpha = 0.78f))
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FitScreen,
                                contentDescription = "Reset zoom to fit",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f×", viewport.scale),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("editor_zoom_level_label")
                            )
                        }
                    }
                }
            }

            // "Original" badge while press-and-holding Compare
            if (isComparingOriginal) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Original",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun cropSubRect(imageRect: Rect, crop: NormalizedCropRect): Rect {
    return Rect(
        left = imageRect.left + crop.left * imageRect.width,
        top = imageRect.top + crop.top * imageRect.height,
        right = imageRect.left + crop.right * imageRect.width,
        bottom = imageRect.top + crop.bottom * imageRect.height
    )
}

private fun DrawScope.drawComposeStroke(stroke: DrawStroke, frame: Rect) {
    if (stroke.points.isEmpty()) return
    val minDim = min(frame.width, frame.height).coerceAtLeast(1f)
    val pxW = (stroke.strokeWidthFraction * minDim).coerceAtLeast(2f)

    if (stroke.tool == DrawToolType.PIXELATE) {
        val block = max(10f, pxW * 0.7f)
        val radius = max(block, pxW * 0.75f)
        val seen = HashSet<Long>()
        for (pt in stroke.points) {
            val cx = frame.left + pt.x * frame.width
            val cy = frame.top + pt.y * frame.height
            val gx0 = ((cx - radius - frame.left) / block).toInt()
            val gx1 = ((cx + radius - frame.left) / block).toInt()
            val gy0 = ((cy - radius - frame.top) / block).toInt()
            val gy1 = ((cy + radius - frame.top) / block).toInt()
            for (gx in gx0..gx1) {
                for (gy in gy0..gy1) {
                    val key = (gx.toLong() shl 32) or (gy.toLong() and 0xFFFFFFFFL)
                    if (seen.add(key)) {
                        val bx = frame.left + gx * block
                        val by = frame.top + gy * block
                        if (bx + block >= frame.left && bx <= frame.right && by + block >= frame.top && by <= frame.bottom) {
                            val shade = if ((gx + gy) % 2 == 0) Color(0xCC242833) else Color(0xCC3B4254)
                            drawRect(
                                color = shade,
                                topLeft = Offset(bx, by),
                                size = Size(block, block)
                            )
                        }
                    }
                }
            }
        }
        return
    }

    if (stroke.tool == DrawToolType.HEAL) {
        // Preview only: the area that will be content-aware filled when the image is rendered.
        val overlay = Color(0x5524C4FF)
        val radius = pxW / 2f
        if (stroke.points.size == 1) {
            val p = stroke.points.first()
            drawCircle(overlay, radius, Offset(frame.left + p.x * frame.width, frame.top + p.y * frame.height))
        } else {
            val path = Path()
            val first = stroke.points.first()
            path.moveTo(frame.left + first.x * frame.width, frame.top + first.y * frame.height)
            for (i in 1 until stroke.points.size) {
                val prev = stroke.points[i - 1]
                val cur = stroke.points[i]
                val px = frame.left + prev.x * frame.width
                val py = frame.top + prev.y * frame.height
                val mx = frame.left + (prev.x + cur.x) * 0.5f * frame.width
                val my = frame.top + (prev.y + cur.y) * 0.5f * frame.height
                path.quadraticTo(px, py, mx, my)
            }
            val last = stroke.points.last()
            path.lineTo(frame.left + last.x * frame.width, frame.top + last.y * frame.height)
            drawPath(path, overlay, style = Stroke(width = pxW, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        return
    }

    val color = if (stroke.tool == DrawToolType.HIGHLIGHTER) {
        Color(stroke.colorArgb).copy(alpha = 0.42f)
    } else {
        Color(stroke.colorArgb)
    }
    val width = if (stroke.tool == DrawToolType.HIGHLIGHTER) pxW * 2.1f else pxW
    val style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (stroke.tool) {
        DrawToolType.PEN, DrawToolType.HIGHLIGHTER -> {
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                drawCircle(
                    color = color,
                    radius = width / 2f,
                    center = Offset(frame.left + p.x * frame.width, frame.top + p.y * frame.height)
                )
            } else {
                val path = Path()
                val first = stroke.points.first()
                path.moveTo(frame.left + first.x * frame.width, frame.top + first.y * frame.height)
                for (i in 1 until stroke.points.size) {
                    val prev = stroke.points[i - 1]
                    val cur = stroke.points[i]
                    val px = frame.left + prev.x * frame.width
                    val py = frame.top + prev.y * frame.height
                    val mx = frame.left + (prev.x + cur.x) * 0.5f * frame.width
                    val my = frame.top + (prev.y + cur.y) * 0.5f * frame.height
                    path.quadraticTo(px, py, mx, my)
                }
                val last = stroke.points.last()
                path.lineTo(frame.left + last.x * frame.width, frame.top + last.y * frame.height)
                drawPath(path = path, color = color, style = style)
            }
        }
        DrawToolType.RECTANGLE -> {
            val p0 = stroke.points.first()
            val p1 = stroke.points.last()
            val left = frame.left + min(p0.x, p1.x) * frame.width
            val top = frame.top + min(p0.y, p1.y) * frame.height
            val right = frame.left + max(p0.x, p1.x) * frame.width
            val bottom = frame.top + max(p0.y, p1.y) * frame.height
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f)),
                style = style
            )
        }
        DrawToolType.OVAL -> {
            val p0 = stroke.points.first()
            val p1 = stroke.points.last()
            val left = frame.left + min(p0.x, p1.x) * frame.width
            val top = frame.top + min(p0.y, p1.y) * frame.height
            val right = frame.left + max(p0.x, p1.x) * frame.width
            val bottom = frame.top + max(p0.y, p1.y) * frame.height
            drawOval(
                color = color,
                topLeft = Offset(left, top),
                size = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f)),
                style = style
            )
        }
        DrawToolType.ARROW -> {
            val p0 = stroke.points.first()
            val p1 = stroke.points.last()
            val start = Offset(frame.left + p0.x * frame.width, frame.top + p0.y * frame.height)
            val end = Offset(frame.left + p1.x * frame.width, frame.top + p1.y * frame.height)
            drawLine(color = color, start = start, end = end, strokeWidth = width, cap = StrokeCap.Round)
            val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
            val headLen = max(width * 4.2f, minDim * 0.04f)
            val headAngle = Math.toRadians(28.0)
            val h1 = Offset(
                end.x - (headLen * cos(angle - headAngle)).toFloat(),
                end.y - (headLen * sin(angle - headAngle)).toFloat()
            )
            val h2 = Offset(
                end.x - (headLen * cos(angle + headAngle)).toFloat(),
                end.y - (headLen * sin(angle + headAngle)).toFloat()
            )
            drawLine(color = color, start = end, end = h1, strokeWidth = width, cap = StrokeCap.Round)
            drawLine(color = color, start = end, end = h2, strokeWidth = width, cap = StrokeCap.Round)
        }
        DrawToolType.PIXELATE -> Unit
        DrawToolType.HEAL -> Unit
    }
}

private fun DrawScope.drawCropOverlay(imageRect: Rect, crop: NormalizedCropRect, viewportScale: Float = 1f) {
    val sub = cropSubRect(imageRect, crop)
    val scrim = Color.Black.copy(alpha = 0.62f)
    val invScale = (1f / viewportScale.coerceAtLeast(1f))

    // 4 scrim bands outside the crop box
    drawRect(scrim, topLeft = imageRect.topLeft, size = Size(imageRect.width, (sub.top - imageRect.top).coerceAtLeast(0f)))
    drawRect(scrim, topLeft = Offset(imageRect.left, sub.bottom), size = Size(imageRect.width, (imageRect.bottom - sub.bottom).coerceAtLeast(0f)))
    drawRect(scrim, topLeft = Offset(imageRect.left, sub.top), size = Size((sub.left - imageRect.left).coerceAtLeast(0f), sub.height))
    drawRect(scrim, topLeft = Offset(sub.right, sub.top), size = Size((imageRect.right - sub.right).coerceAtLeast(0f), sub.height))

    // Rule of thirds grid lines
    val gridColor = Color.White.copy(alpha = 0.35f)
    for (i in 1..2) {
        val x = sub.left + sub.width * (i / 3f)
        val y = sub.top + sub.height * (i / 3f)
        drawLine(gridColor, Offset(x, sub.top), Offset(x, sub.bottom), strokeWidth = 1.dp.toPx() * invScale)
        drawLine(gridColor, Offset(sub.left, y), Offset(sub.right, y), strokeWidth = 1.dp.toPx() * invScale)
    }

    // Crisp outer border
    drawRect(
        color = Color.White.copy(alpha = 0.9f),
        topLeft = sub.topLeft,
        size = sub.size,
        style = Stroke(width = 1.5.dp.toPx() * invScale)
    )

    // Bold corner L-brackets
    val arm = min(22.dp.toPx() * invScale, min(sub.width, sub.height) * 0.35f)
    val thick = 3.5.dp.toPx() * invScale
    val cornerColor = Color.White
    // Top-left
    drawLine(cornerColor, Offset(sub.left, sub.top), Offset(sub.left + arm, sub.top), thick, StrokeCap.Square)
    drawLine(cornerColor, Offset(sub.left, sub.top), Offset(sub.left, sub.top + arm), thick, StrokeCap.Square)
    // Top-right
    drawLine(cornerColor, Offset(sub.right, sub.top), Offset(sub.right - arm, sub.top), thick, StrokeCap.Square)
    drawLine(cornerColor, Offset(sub.right, sub.top), Offset(sub.right, sub.top + arm), thick, StrokeCap.Square)
    // Bottom-left
    drawLine(cornerColor, Offset(sub.left, sub.bottom), Offset(sub.left + arm, sub.bottom), thick, StrokeCap.Square)
    drawLine(cornerColor, Offset(sub.left, sub.bottom), Offset(sub.left, sub.bottom - arm), thick, StrokeCap.Square)
    // Bottom-right
    drawLine(cornerColor, Offset(sub.right, sub.bottom), Offset(sub.right - arm, sub.bottom), thick, StrokeCap.Square)
    drawLine(cornerColor, Offset(sub.right, sub.bottom), Offset(sub.right, sub.bottom - arm), thick, StrokeCap.Square)
}

private fun hitTestCropHandle(
    pos: Offset,
    imageRect: Rect,
    crop: NormalizedCropRect,
    viewportScale: Float = 1f,
    baseTolerancePx: Float = 48f
): CropDragHandle {
    val sub = cropSubRect(imageRect, crop)
    val tol = baseTolerancePx / viewportScale.coerceAtLeast(1f)
    fun near(a: Offset, b: Offset): Boolean = hypot(a.x - b.x, a.y - b.y) <= tol

    return when {
        near(pos, sub.topLeft) -> CropDragHandle.TOP_LEFT
        near(pos, sub.topRight) -> CropDragHandle.TOP_RIGHT
        near(pos, sub.bottomLeft) -> CropDragHandle.BOTTOM_LEFT
        near(pos, sub.bottomRight) -> CropDragHandle.BOTTOM_RIGHT
        abs(pos.x - sub.left) <= tol && pos.y in (sub.top - tol)..(sub.bottom + tol) -> CropDragHandle.LEFT
        abs(pos.x - sub.right) <= tol && pos.y in (sub.top - tol)..(sub.bottom + tol) -> CropDragHandle.RIGHT
        abs(pos.y - sub.top) <= tol && pos.x in (sub.left - tol)..(sub.right + tol) -> CropDragHandle.TOP
        abs(pos.y - sub.bottom) <= tol && pos.x in (sub.left - tol)..(sub.right + tol) -> CropDragHandle.BOTTOM
        sub.contains(pos) -> CropDragHandle.MOVE_BOX
        else -> CropDragHandle.NONE
    }
}

private fun applyCropDrag(
    start: NormalizedCropRect,
    handle: CropDragHandle,
    dx: Float,
    dy: Float,
    aspectRatio: CropAspectRatio,
    imageAspect: Float
): NormalizedCropRect {
    val minSize = NormalizedCropRect.MIN_EXTENT
    if (handle == CropDragHandle.MOVE_BOX) {
        val w = start.width
        val h = start.height
        val nl = (start.left + dx).coerceIn(0f, 1f - w)
        val nt = (start.top + dy).coerceIn(0f, 1f - h)
        return NormalizedCropRect(nl, nt, nl + w, nt + h)
    }

    var l = start.left
    var t = start.top
    var r = start.right
    var b = start.bottom

    when (handle) {
        CropDragHandle.TOP_LEFT -> {
            l = (start.left + dx).coerceIn(0f, r - minSize)
            t = (start.top + dy).coerceIn(0f, b - minSize)
        }
        CropDragHandle.TOP_RIGHT -> {
            r = (start.right + dx).coerceIn(l + minSize, 1f)
            t = (start.top + dy).coerceIn(0f, b - minSize)
        }
        CropDragHandle.BOTTOM_LEFT -> {
            l = (start.left + dx).coerceIn(0f, r - minSize)
            b = (start.bottom + dy).coerceIn(t + minSize, 1f)
        }
        CropDragHandle.BOTTOM_RIGHT -> {
            r = (start.right + dx).coerceIn(l + minSize, 1f)
            b = (start.bottom + dy).coerceIn(t + minSize, 1f)
        }
        CropDragHandle.LEFT -> l = (start.left + dx).coerceIn(0f, r - minSize)
        CropDragHandle.RIGHT -> r = (start.right + dx).coerceIn(l + minSize, 1f)
        CropDragHandle.TOP -> t = (start.top + dy).coerceIn(0f, b - minSize)
        CropDragHandle.BOTTOM -> b = (start.bottom + dy).coerceIn(t + minSize, 1f)
        CropDragHandle.MOVE_BOX, CropDragHandle.NONE -> Unit
    }

    val targetAspect: Float? = when (aspectRatio) {
        CropAspectRatio.FREE -> null
        CropAspectRatio.ORIGINAL -> imageAspect
        else -> aspectRatio.ratio
    }

    if (targetAspect != null && targetAspect > 0f && imageAspect > 0f) {
        // normalized (w / h) must equal (targetAspect / imageAspect)
        val normAspect = targetAspect / imageAspect
        var nw = (r - l).coerceAtLeast(minSize)
        var nh = (nw / normAspect).coerceAtLeast(minSize)

        if (handle == CropDragHandle.TOP || handle == CropDragHandle.BOTTOM) {
            nh = (b - t).coerceAtLeast(minSize)
            nw = (nh * normAspect).coerceAtLeast(minSize)
        }

        // Clamp within 0..1 while anchoring opposite edge/corner
        when (handle) {
            CropDragHandle.TOP_LEFT -> {
                if (r - nw < 0f) { nw = r; nh = nw / normAspect }
                if (b - nh < 0f) { nh = b; nw = nh * normAspect }
                l = r - nw
                t = b - nh
            }
            CropDragHandle.TOP_RIGHT -> {
                if (l + nw > 1f) { nw = 1f - l; nh = nw / normAspect }
                if (b - nh < 0f) { nh = b; nw = nh * normAspect }
                r = l + nw
                t = b - nh
            }
            CropDragHandle.BOTTOM_LEFT -> {
                if (r - nw < 0f) { nw = r; nh = nw / normAspect }
                if (t + nh > 1f) { nh = 1f - t; nw = nh * normAspect }
                l = r - nw
                b = t + nh
            }
            CropDragHandle.BOTTOM_RIGHT, CropDragHandle.RIGHT, CropDragHandle.BOTTOM -> {
                if (l + nw > 1f) { nw = 1f - l; nh = nw / normAspect }
                if (t + nh > 1f) { nh = 1f - t; nw = nh * normAspect }
                r = l + nw
                b = t + nh
            }
            CropDragHandle.LEFT -> {
                if (r - nw < 0f) { nw = r; nh = nw / normAspect }
                val cy = (t + b) / 2f
                val maxH = min(cy, 1f - cy) * 2f
                if (nh > maxH) { nh = maxH; nw = nh * normAspect }
                l = r - nw
                t = cy - nh / 2f
                b = cy + nh / 2f
            }
            CropDragHandle.TOP -> {
                if (b - nh < 0f) { nh = b; nw = nh * normAspect }
                val cx = (l + r) / 2f
                val maxW = min(cx, 1f - cx) * 2f
                if (nw > maxW) { nw = maxW; nh = nw / normAspect }
                t = b - nh
                l = cx - nw / 2f
                r = cx + nw / 2f
            }
            CropDragHandle.MOVE_BOX, CropDragHandle.NONE -> Unit
        }
    }

    return NormalizedCropRect(l, t, r, b).clamped()
}
