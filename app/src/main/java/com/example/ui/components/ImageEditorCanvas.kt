package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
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
    onAddStroke: (DrawStroke) -> Unit,
    onSelectText: (String?) -> Unit,
    onMoveTextLive: (String, Float, Float) -> Unit,
    onMoveTextCommit: (String, Float, Float) -> Unit,
    onEditTextRequested: (TextOverlayItem) -> Unit,
    maskBrushMode: MaskBrushMode = MaskBrushMode.NONE,
    maskBrushRadiusFraction: Float = 0.06f,
    onMaskBrushStrokeStart: () -> Unit = {},
    onMaskBrushPaint: (Float, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val activeBitmap = if (!isComparingOriginal && editState.backgroundRemoval.enabled && cutoutPreviewBitmap != null && !cutoutPreviewBitmap.isRecycled) {
        cutoutPreviewBitmap
    } else {
        previewBitmap
    }
    val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
    val density = LocalDensity.current

    // Keep latest values accessible inside long-lived pointerInput lambdas
    val latestEditState by rememberUpdatedState(editState)
    val latestActiveTab by rememberUpdatedState(activeTab)
    val latestDrawTool by rememberUpdatedState(activeDrawTool)
    val latestDrawColor by rememberUpdatedState(activeDrawColor)
    val latestBrushFraction by rememberUpdatedState(activeBrushWidthFraction)

    val latestMaskBrushMode by rememberUpdatedState(maskBrushMode)
    val latestMaskBrushRadius by rememberUpdatedState(maskBrushRadiusFraction)
    val latestOnMaskBrushStart by rememberUpdatedState(onMaskBrushStrokeStart)
    val latestOnMaskBrushPaint by rememberUpdatedState(onMaskBrushPaint)

    var activeStroke by remember { mutableStateOf<DrawStroke?>(null) }
    var activeMaskCursor by remember { mutableStateOf<Offset?>(null) }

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
        val activeCrop = if (showFullUncropped) NormalizedCropRect.FULL else editState.cropRect.clamped()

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

        Box(modifier = Modifier.fillMaxSize()) {
            // Main GPU-accelerated photo + overlays Canvas
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(activeTab) {
                        if (activeTab == ImageEditorTab.CROP) {
                            var currentHandle = CropDragHandle.NONE
                            var startCrop = NormalizedCropRect.FULL
                            var dragAccum = Offset.Zero
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val rect = latestDisplayRect
                                    startCrop = latestEditState.cropRect.clamped()
                                    dragAccum = Offset.Zero
                                    currentHandle = hitTestCropHandle(pos, rect, startCrop)
                                },
                                onDragEnd = {
                                    if (currentHandle != CropDragHandle.NONE) {
                                        onCropRectCommit(latestEditState.cropRect.clamped())
                                    }
                                    currentHandle = CropDragHandle.NONE
                                },
                                onDragCancel = {
                                    currentHandle = CropDragHandle.NONE
                                },
                                onDrag = { change, dragAmount ->
                                    if (currentHandle == CropDragHandle.NONE) return@detectDragGestures
                                    change.consume()
                                    dragAccum += dragAmount
                                    val rect = latestDisplayRect
                                    val dx = dragAccum.x / rect.width.coerceAtLeast(1f)
                                    val dy = dragAccum.y / rect.height.coerceAtLeast(1f)
                                    val updated = applyCropDrag(
                                        start = startCrop,
                                        handle = currentHandle,
                                        dx = dx,
                                        dy = dy,
                                        aspectRatio = latestEditState.cropAspectRatio,
                                        imageAspect = latestRotAspect
                                    )
                                    onCropRectLiveChange(updated)
                                }
                            )
                        } else if (activeTab == ImageEditorTab.CUTOUT && latestMaskBrushMode != MaskBrushMode.NONE) {
                            var lastNormX = -1f
                            var lastNormY = -1f
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val rect = latestDisplayRect
                                    if (!rect.contains(pos)) return@detectDragGestures
                                    activeMaskCursor = pos
                                    val nx = ((pos.x - rect.left) / rect.width).coerceIn(0f, 1f)
                                    val ny = ((pos.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                    lastNormX = nx
                                    lastNormY = ny
                                    latestOnMaskBrushStart()
                                    latestOnMaskBrushPaint(nx, ny, nx, ny)
                                },
                                onDragEnd = {
                                    activeMaskCursor = null
                                    lastNormX = -1f
                                    lastNormY = -1f
                                },
                                onDragCancel = {
                                    activeMaskCursor = null
                                    lastNormX = -1f
                                    lastNormY = -1f
                                },
                                onDrag = { change, _ ->
                                    if (lastNormX < 0f) return@detectDragGestures
                                    change.consume()
                                    val rect = latestDisplayRect
                                    val pos = change.position
                                    activeMaskCursor = pos
                                    val nx = ((pos.x - rect.left) / rect.width).coerceIn(0f, 1f)
                                    val ny = ((pos.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                    latestOnMaskBrushPaint(lastNormX, lastNormY, nx, ny)
                                    lastNormX = nx
                                    lastNormY = ny
                                }
                            )
                        } else if (activeTab == ImageEditorTab.DRAW) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val rect = latestDisplayRect
                                    if (!rect.contains(pos)) return@detectDragGestures
                                    val nx = ((pos.x - rect.left) / rect.width).coerceIn(0f, 1f)
                                    val ny = ((pos.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                    activeStroke = DrawStroke(
                                        tool = latestDrawTool,
                                        colorArgb = latestDrawColor.toArgb(),
                                        strokeWidthFraction = latestBrushFraction,
                                        points = listOf(NormalizedPoint(nx, ny))
                                    )
                                },
                                onDragEnd = {
                                    activeStroke?.let { s ->
                                        if (s.points.isNotEmpty()) {
                                            onAddStroke(s)
                                        }
                                    }
                                    activeStroke = null
                                },
                                onDragCancel = {
                                    activeStroke = null
                                },
                                onDrag = { change, _ ->
                                    val cur = activeStroke ?: return@detectDragGestures
                                    change.consume()
                                    val rect = latestDisplayRect
                                    val pos = change.position
                                    val nx = ((pos.x - rect.left) / rect.width).coerceIn(0f, 1f)
                                    val ny = ((pos.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                    val pt = NormalizedPoint(nx, ny)
                                    activeStroke = when (cur.tool) {
                                        DrawToolType.ARROW, DrawToolType.RECTANGLE, DrawToolType.OVAL -> {
                                            cur.copy(points = listOf(cur.points.first(), pt))
                                        }
                                        else -> {
                                            val last = cur.points.lastOrNull()
                                            if (last == null || hypot(pt.x - last.x, pt.y - last.y) >= 0.003f) {
                                                cur.copy(points = cur.points + pt)
                                            } else cur
                                        }
                                    }
                                }
                            )
                        }
                    }
                    .pointerInput(activeTab) {
                        if (activeTab == ImageEditorTab.TEXT) {
                            detectTapGestures(onTap = { onSelectText(null) })
                        }
                    }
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
                    drawCropOverlay(displayRect, editState.cropRect.clamped())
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
                        style = Stroke(width = 2.dp.toPx())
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
                    var measuredSize by remember(item.id) { mutableStateOf(IntSize.Zero) }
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
                                measuredSize = IntSize(placeable.width, placeable.height)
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
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.place(topLeftX, topLeftY)
                                }
                            }
                            .clipToBounds()
                            .then(
                                if (activeTab == ImageEditorTab.TEXT) {
                                    Modifier
                                        .pointerInput(item.id, textFrame) {
                                            detectTapGestures(
                                                onTap = {
                                                    if (isSelected) {
                                                        onEditTextRequested(latestItem)
                                                    } else {
                                                        onSelectText(latestItem.id)
                                                    }
                                                },
                                                onDoubleTap = {
                                                    onSelectText(latestItem.id)
                                                    onEditTextRequested(latestItem)
                                                }
                                            )
                                        }
                                        .pointerInput(item.id, textFrame) {
                                            var startX = 0.5f
                                            var startY = 0.5f
                                            var totalDrag = Offset.Zero
                                            detectDragGestures(
                                                onDragStart = {
                                                    onSelectText(latestItem.id)
                                                    startX = ImageEditorEngine.clampTextOverlayCenter(
                                                        latestItem.x,
                                                        measuredSize.width.toFloat(),
                                                        textFrame.width
                                                    )
                                                    startY = ImageEditorEngine.clampTextOverlayCenter(
                                                        latestItem.y,
                                                        measuredSize.height.toFloat(),
                                                        textFrame.height
                                                    )
                                                    totalDrag = Offset.Zero
                                                },
                                                onDragEnd = {
                                                    val finalX = ImageEditorEngine.clampTextOverlayCenter(
                                                        startX + totalDrag.x / textFrame.width.coerceAtLeast(1f),
                                                        measuredSize.width.toFloat(),
                                                        textFrame.width
                                                    )
                                                    val finalY = ImageEditorEngine.clampTextOverlayCenter(
                                                        startY + totalDrag.y / textFrame.height.coerceAtLeast(1f),
                                                        measuredSize.height.toFloat(),
                                                        textFrame.height
                                                    )
                                                    totalDrag = Offset.Zero
                                                    onMoveTextCommit(latestItem.id, finalX, finalY)
                                                },
                                                onDragCancel = { totalDrag = Offset.Zero },
                                                onDrag = { change, amount ->
                                                    change.consume()
                                                    totalDrag += amount
                                                    val liveX = ImageEditorEngine.clampTextOverlayCenter(
                                                        startX + totalDrag.x / textFrame.width.coerceAtLeast(1f),
                                                        measuredSize.width.toFloat(),
                                                        textFrame.width
                                                    )
                                                    val liveY = ImageEditorEngine.clampTextOverlayCenter(
                                                        startY + totalDrag.y / textFrame.height.coerceAtLeast(1f),
                                                        measuredSize.height.toFloat(),
                                                        textFrame.height
                                                    )
                                                    onMoveTextLive(latestItem.id, liveX, liveY)
                                                }
                                            )
                                        }
                                } else {
                                    Modifier
                                }
                            )
                            .clip(RoundedCornerShape(8.dp))
                            .background(bgColor)
                            .then(
                                if (isSelected) {
                                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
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

private fun DrawScope.drawCropOverlay(imageRect: Rect, crop: NormalizedCropRect) {
    val sub = cropSubRect(imageRect, crop)
    val scrim = Color.Black.copy(alpha = 0.62f)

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
        drawLine(gridColor, Offset(x, sub.top), Offset(x, sub.bottom), strokeWidth = 1.dp.toPx())
        drawLine(gridColor, Offset(sub.left, y), Offset(sub.right, y), strokeWidth = 1.dp.toPx())
    }

    // Crisp outer border
    drawRect(
        color = Color.White.copy(alpha = 0.9f),
        topLeft = sub.topLeft,
        size = sub.size,
        style = Stroke(width = 1.5.dp.toPx())
    )

    // Bold corner L-brackets
    val arm = min(22.dp.toPx(), min(sub.width, sub.height) * 0.35f)
    val thick = 3.5.dp.toPx()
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

private fun hitTestCropHandle(pos: Offset, imageRect: Rect, crop: NormalizedCropRect): CropDragHandle {
    val sub = cropSubRect(imageRect, crop)
    val tol = 44f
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
