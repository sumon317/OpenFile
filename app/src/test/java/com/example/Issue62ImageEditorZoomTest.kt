package com.example

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.example.core.image.DrawStroke
import com.example.core.image.DrawToolType
import com.example.core.image.ImageEditState
import com.example.core.image.ImageEditorEngine
import com.example.core.image.NormalizedCropRect
import com.example.core.image.NormalizedPoint
import com.example.core.image.TextOverlayItem
import com.example.ui.components.ImageEditorCanvas
import com.example.ui.components.ImageEditorTab
import com.example.ui.components.ImageEditorViewport
import com.example.ui.components.LocalGesturesEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class Issue62ImageEditorZoomTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val size = Size(1000f, 800f)

    @Test
    fun transformBy_anchorsFocalCentroidAndClampsScaleBounds() {
        val focal = Offset(750f, 300f)
        val vp = ImageEditorViewport.IDENTITY.transformBy(
            centroid = focal,
            panDelta = Offset.Zero,
            zoomFactor = 3f,
            containerSize = size
        )
        assertEquals(3f, vp.scale, 1e-4f)
        assertTrue(vp.isZoomed)

        val canvasUnderFocal = vp.screenToCanvas(focal, size)
        assertEquals(focal.x, canvasUnderFocal.x, 0.5f)
        assertEquals(focal.y, canvasUnderFocal.y, 0.5f)

        val tooBig = vp.transformBy(focal, Offset.Zero, 100f, size)
        assertEquals(ImageEditorViewport.MAX_SCALE, tooBig.scale, 1e-4f)

        val reset = tooBig.transformBy(focal, Offset.Zero, 0.01f, size)
        assertEquals(ImageEditorViewport.IDENTITY, reset)
        assertFalse(reset.isZoomed)
    }

    @Test
    fun panBy_clampsToImageBoundsSoCanvasNeverDriftsOffScreen() {
        val zoomed = ImageEditorViewport.IDENTITY.transformBy(
            centroid = Offset(500f, 400f),
            panDelta = Offset.Zero,
            zoomFactor = 2f,
            containerSize = size
        )
        val panned = zoomed.panBy(Offset(5000f, -5000f), size)
        assertEquals(500f, panned.panX, 1e-3f)
        assertEquals(-400f, panned.panY, 1e-3f)
        assertEquals(ImageEditorViewport.IDENTITY, ImageEditorViewport.IDENTITY.panBy(Offset(200f, 200f), size))
    }

    @Test
    fun toggleDoubleTap_zoomsInAtTapAndResetsBackToIdentity() {
        val tap = Offset(300f, 200f)
        val zoomed = ImageEditorViewport.IDENTITY.toggleDoubleTap(tap, size)
        assertEquals(ImageEditorViewport.DOUBLE_TAP_ZOOM, zoomed.scale, 1e-4f)
        val mapped = zoomed.screenToCanvas(tap, size)
        assertEquals(tap.x, mapped.x, 0.5f)
        assertEquals(tap.y, mapped.y, 0.5f)

        val fitAgain = zoomed.toggleDoubleTap(tap, size)
        assertEquals(ImageEditorViewport.IDENTITY, fitAgain)
    }

    @Test
    fun transformBy_ignoresInvalidZoomPanAndCentroidAndEliminatesDeadZone() {
        val vp = ImageEditorViewport(scale = 2f, panX = 10f, panY = -20f)
        assertEquals(2f, vp.transformBy(Offset(500f, 400f), Offset.Zero, Float.NaN, size).scale, 1e-4f)
        assertEquals(2f, vp.transformBy(Offset(500f, 400f), Offset.Zero, Float.POSITIVE_INFINITY, size).scale, 1e-4f)
        // NaN panDelta / centroid must not corrupt viewport coordinates
        val nanPan = vp.transformBy(Offset(500f, 400f), Offset(Float.NaN, 10f), 1.5f, size)
        assertFalse("panX must not be NaN", nanPan.panX.isNaN())
        val nanCentroid = vp.transformBy(Offset(Float.NaN, 400f), Offset.Zero, 1.5f, size)
        assertFalse("panX must not be NaN for NaN centroid", nanCentroid.panX.isNaN())
        val nanPanBy = vp.panBy(Offset(Float.NaN, Float.POSITIVE_INFINITY), size)
        assertFalse("panBy must ignore NaN", nanPanBy.panX.isNaN() || nanPanBy.panY.isNaN())

        // Dead zone check: 1.005f must snap cleanly to IDENTITY rather than leaving unzoomed micro-offset
        val tinyZoom = ImageEditorViewport.IDENTITY.transformBy(Offset(200f, 200f), Offset(5f, 5f), 1.005f, size)
        assertEquals(ImageEditorViewport.IDENTITY, tinyZoom)
    }

    @Test
    fun imageEditorCanvas_pinchZoomsDrawsAccuratelyPansAndHasAccessibleHudTargets() {
        val bmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        var editState by mutableStateOf(ImageEditState())
        val strokes = mutableListOf<DrawStroke>()

        composeRule.setContent {
            Box(Modifier.size(400.dp, 400.dp)) {
                ImageEditorCanvas(
                    previewBitmap = bmp,
                    editState = editState,
                    activeTab = ImageEditorTab.DRAW,
                    isComparingOriginal = false,
                    activeDrawTool = DrawToolType.PEN,
                    activeDrawColor = Color.White,
                    activeBrushWidthFraction = 0.02f,
                    selectedTextId = null,
                    onCropRectLiveChange = {},
                    onCropRectCommit = {},
                    onAddStroke = { s ->
                        strokes += s
                        editState = editState.copy(strokes = editState.strokes + s)
                    },
                    onSelectText = {},
                    onMoveTextLive = { _, _, _ -> },
                    onMoveTextCommit = { _, _, _ -> },
                    onEditTextRequested = {}
                )
            }
        }

        // 1. Pinch out on Draw tab -> zooms in to ~4x with zero stray stroke
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput {
            pinch(
                start0 = Offset(centerX - 40f, centerY),
                end0 = Offset(centerX - 160f, centerY),
                start1 = Offset(centerX + 40f, centerY),
                end1 = Offset(centerX + 160f, centerY)
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_zoom_reset_button", useUnmergedTree = true)
            .assertExists()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("editor_pan_toggle_button", useUnmergedTree = true)
            .assertExists()
            .assertHeightIsAtLeast(48.dp)
        assertEquals("Pinch should not add a stray stroke", 0, strokes.size)

        // 2. Single-finger drag while zoomed (~4x) must record stroke spanning much less than 1x
        //    (verifies screenToCanvas divides by zoom factor instead of treating raw screen delta as 1x!)
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput {
            swipe(
                start = Offset(centerX - 180f, centerY),
                end = Offset(centerX + 180f, centerY)
            )
        }
        composeRule.waitForIdle()
        assertEquals("Drawing while zoomed should add 1 stroke", 1, strokes.size)
        val first = strokes.first().points.first()
        val last = strokes.first().points.last()
        val spanX = last.x - first.x
        assertTrue("Stroke span at ~4x zoom should be well under 0.25f of image width, got $spanX", spanX in 0.04f..0.22f)
        assertEquals("Stroke should stay centered vertically", 0.5f, first.y, 0.03f)

        // 3. Toggle Pan mode -> pan shifts viewport without adding a stroke, then disabling Pan shifts where next stroke lands
        composeRule.onNodeWithTag("editor_pan_toggle_button", useUnmergedTree = true).performTouchInput { click() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput {
            swipe(
                start = Offset(centerX - 180f, centerY),
                end = Offset(centerX + 180f, centerY)
            )
        }
        composeRule.waitForIdle()
        assertEquals("Pan mode drag must not add a stroke", 1, strokes.size)

        // Switch back to Draw and tap center; stroke must now be shifted left compared to step 2 (proof pan actually moved!)
        composeRule.onNodeWithTag("editor_pan_toggle_button", useUnmergedTree = true).performTouchInput { click() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput {
            swipe(
                start = Offset(centerX - 180f, centerY),
                end = Offset(centerX + 180f, centerY)
            )
        }
        composeRule.waitForIdle()
        assertEquals(2, strokes.size)
        assertTrue(
            "After panning right, drawing at screen center should land left of previous stroke (${strokes[1].points.first().x} vs ${first.x})",
            strokes[1].points.first().x < first.x - 0.03f
        )

        // 4. Reset returns to 1x and hides zoom HUD
        composeRule.onNodeWithTag("editor_zoom_reset_button", useUnmergedTree = true).performTouchInput { click() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_zoom_reset_button", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun imageEditorCanvas_stickyPanModeClearsWhenSwitchingToCropTab() {
        val bmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        var activeTab by mutableStateOf(ImageEditorTab.DRAW)
        var editState by mutableStateOf(ImageEditState())
        var cropCommits = 0

        composeRule.setContent {
            Box(Modifier.size(400.dp, 400.dp)) {
                ImageEditorCanvas(
                    previewBitmap = bmp,
                    editState = editState,
                    activeTab = activeTab,
                    isComparingOriginal = false,
                    activeDrawTool = DrawToolType.PEN,
                    activeDrawColor = Color.White,
                    activeBrushWidthFraction = 0.02f,
                    selectedTextId = null,
                    onCropRectLiveChange = { editState = editState.copy(cropRect = it) },
                    onCropRectCommit = {
                        cropCommits++
                        editState = editState.copy(cropRect = it)
                    },
                    onAddStroke = {},
                    onSelectText = {},
                    onMoveTextLive = { _, _, _ -> },
                    onMoveTextCommit = { _, _, _ -> },
                    onEditTextRequested = {}
                )
            }
        }

        // Zoom in on DRAW and enable Pan mode
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput {
            pinch(
                start0 = Offset(centerX - 40f, centerY),
                end0 = Offset(centerX - 100f, centerY),
                start1 = Offset(centerX + 40f, centerY),
                end1 = Offset(centerX + 100f, centerY)
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_pan_toggle_button", useUnmergedTree = true).performTouchInput { click() }
        composeRule.waitForIdle()

        // Switch to CROP tab — sticky Pan mode MUST clear so dragging the crop handle actually crops
        activeTab = ImageEditorTab.CROP
        composeRule.waitForIdle()
        // Reset zoom back to 1x via HUD button isn't even needed if handle works; use 1x via double tap? No, test while zoomed at 2.5x!
        composeRule.onNodeWithTag("editor_zoom_reset_button", useUnmergedTree = true).performTouchInput { click() }
        composeRule.waitForIdle()
        // Now zoom back in on CROP with Pan having been ON before switching? Test BOTH:
        // Re-enter DRAW, zoom via pinch, turn Pan ON, switch to CROP (keep zoomed!)
        activeTab = ImageEditorTab.DRAW
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput {
            pinch(
                start0 = Offset(centerX - 40f, centerY),
                end0 = Offset(centerX - 100f, centerY),
                start1 = Offset(centerX + 40f, centerY),
                end1 = Offset(centerX + 100f, centerY)
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_pan_toggle_button", useUnmergedTree = true).performTouchInput { click() }
        composeRule.waitForIdle()
        activeTab = ImageEditorTab.CROP
        composeRule.waitForIdle()

        // Reset so top-left corner is in view, wait — just verify after switching from DRAW(Pan=true) to CROP while zoomed:
        // Top-left corner may be outside viewport at 2.5x centered; dragging inside image should MOVE? No, on full crop it's MOVE_BOX or corner.
        // Better: start with non-full cropRect inside center, then drag left edge from center-left!
        editState = editState.copy(cropRect = NormalizedCropRect(0.35f, 0.35f, 0.65f, 0.65f))
        composeRule.waitForIdle()
        // Drag inside crop box at center -> MUST trigger crop MOVE_BOX commit (not silently pan!)
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput {
            swipe(
                start = center,
                end = Offset(centerX + 100f, centerY)
            )
        }
        composeRule.waitForIdle()
        assertTrue("Switching from DRAW(Pan=true) to CROP must keep crop interaction alive", cropCommits >= 1)
    }

    @Test
    fun imageEditorCanvas_textDragWorksAtNormalScreenDistanceWhileZoomed() {
        val bmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        var editState by mutableStateOf(
            ImageEditState(
                textItems = listOf(TextOverlayItem(id = "t1", text = "HI", x = 0.5f, y = 0.5f, colorArgb = android.graphics.Color.WHITE))
            )
        )
        var commits = 0

        composeRule.setContent {
            Box(Modifier.size(400.dp, 400.dp)) {
                ImageEditorCanvas(
                    previewBitmap = bmp,
                    editState = editState,
                    activeTab = ImageEditorTab.TEXT,
                    isComparingOriginal = false,
                    activeDrawTool = DrawToolType.PEN,
                    activeDrawColor = Color.White,
                    activeBrushWidthFraction = 0.02f,
                    selectedTextId = "t1",
                    onCropRectLiveChange = {},
                    onCropRectCommit = {},
                    onAddStroke = {},
                    onSelectText = {},
                    onMoveTextLive = { id, x, y ->
                        editState = editState.copy(textItems = editState.textItems.map { if (it.id == id) it.copy(x = x, y = y) else it })
                    },
                    onMoveTextCommit = { id, x, y ->
                        commits++
                        editState = editState.copy(textItems = editState.textItems.map { if (it.id == id) it.copy(x = x, y = y) else it })
                    },
                    onEditTextRequested = {}
                )
            }
        }

        // Pinch zoom ~8x
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput {
            pinch(
                start0 = Offset(centerX - 20f, centerY),
                end0 = Offset(centerX - 180f, centerY),
                start1 = Offset(centerX + 20f, centerY),
                end1 = Offset(centerX + 180f, centerY)
            )
        }
        composeRule.waitForIdle()
        val beforeX = editState.textItems.first().x

        // Drag a modest physical distance (~90px); old scaled touchSlop at ~8x required ~192px+ so it never started!
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput {
            swipe(
                start = center,
                end = Offset(centerX + 90f, centerY)
            )
        }
        composeRule.waitForIdle()
        assertTrue("Text drag must commit at normal screen distance even while zoomed (commits=$commits)", commits >= 1)
        assertNotEquals("Text x should move", beforeX, editState.textItems.first().x, 0.002f)
    }

    @Test
    fun imageEditorCanvas_respectsGlobalGesturesDisabledAndDoubleTapOnFilters() {
        val bmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        var gesturesEnabled by mutableStateOf(true)
        composeRule.setContent {
            CompositionLocalProvider(LocalGesturesEnabled provides gesturesEnabled) {
                Box(Modifier.size(400.dp, 400.dp)) {
                    ImageEditorCanvas(
                        previewBitmap = bmp,
                        editState = ImageEditState(),
                        activeTab = ImageEditorTab.FILTERS,
                        isComparingOriginal = false,
                        activeDrawTool = DrawToolType.PEN,
                        activeDrawColor = Color.White,
                        activeBrushWidthFraction = 0.02f,
                        selectedTextId = null,
                        onCropRectLiveChange = {},
                        onCropRectCommit = {},
                        onAddStroke = {},
                        onSelectText = {},
                        onMoveTextLive = { _, _, _ -> },
                        onMoveTextCommit = { _, _, _ -> },
                        onEditTextRequested = {}
                    )
                }
            }
        }

        // Double tap zooms in on FILTERS
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput { doubleClick(position = center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_zoom_reset_button", useUnmergedTree = true).assertExists()

        // Double tap resets back to 1x
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput { doubleClick(position = center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_zoom_reset_button", useUnmergedTree = true).assertDoesNotExist()

        // Turning gestures OFF blocks pinch & double-tap
        gesturesEnabled = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput {
            doubleClick(position = center)
            pinch(
                start0 = Offset(centerX - 40f, centerY),
                end0 = Offset(centerX - 160f, centerY),
                start1 = Offset(centerX + 40f, centerY),
                end1 = Offset(centerX + 160f, centerY)
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_zoom_reset_button", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun clampTo_reclampsPanWhenContainerShrinks() {
        val wide = Size(1000f, 800f)
        val narrow = Size(600f, 400f)
        val panned = ImageEditorViewport(scale = 2f, panX = 500f, panY = 400f)
        val reclamped = panned.clampTo(narrow)
        // At 2x on 600x400, max pan is +/-300 and +/-200
        assertEquals(300f, reclamped.panX, 1e-3f)
        assertEquals(200f, reclamped.panY, 1e-3f)
        assertEquals(ImageEditorViewport.IDENTITY, ImageEditorViewport.IDENTITY.clampTo(wide))
    }

    @Test
    fun imageEditorEngine_rotationsFlipsAndResetKeepAnnotationsLockedToPixels() {
        val base = ImageEditState(
            cropRect = NormalizedCropRect(0.2f, 0.1f, 0.6f, 0.7f),
            strokes = listOf(
                DrawStroke(
                    tool = DrawToolType.PEN,
                    colorArgb = android.graphics.Color.WHITE,
                    strokeWidthFraction = 0.02f,
                    points = listOf(NormalizedPoint(0.2f, 0.3f))
                )
            ),
            textItems = listOf(
                TextOverlayItem(id = "t1", text = "Redacted", x = 0.2f, y = 0.3f, colorArgb = android.graphics.Color.WHITE)
            )
        )

        // -90° CCW moves (0.2, 0.3) -> (0.3, 0.8) and moves crop [0.2,0.1,0.6,0.7] -> [0.1,0.4,0.7,0.8]
        val ccw = ImageEditorEngine.rotateQuarterTurnsCcw(base)
        assertEquals(3, ccw.rotationQuarterTurns)
        assertEquals(0.3f, ccw.strokes.first().points.first().x, 1e-4f)
        assertEquals(0.8f, ccw.strokes.first().points.first().y, 1e-4f)
        assertEquals(0.3f, ccw.textItems.first().x, 1e-4f)
        assertEquals(0.8f, ccw.textItems.first().y, 1e-4f)
        assertEquals(0.1f, ccw.cropRect.left, 1e-4f)
        assertEquals(0.4f, ccw.cropRect.top, 1e-4f)

        // +90° CW brings it right back to original coordinates
        val roundTrip = ImageEditorEngine.rotateQuarterTurnsCw(ccw)
        assertEquals(0, roundTrip.rotationQuarterTurns)
        assertEquals(0.2f, roundTrip.strokes.first().points.first().x, 1e-4f)
        assertEquals(0.3f, roundTrip.strokes.first().points.first().y, 1e-4f)
        assertEquals(0.2f, roundTrip.cropRect.left, 1e-4f)
        assertEquals(0.1f, roundTrip.cropRect.top, 1e-4f)

        // Flip H then reset crop transform returns annotation cleanly to upright raw FULL-image space!
        val flipped = ImageEditorEngine.flipHorizontalPreservingAnnotations(ccw)
        assertEquals(0.7f, flipped.strokes.first().points.first().x, 1e-4f)
        val reset = ImageEditorEngine.resetCropTransformPreservingAnnotations(flipped)
        assertEquals(0, reset.rotationQuarterTurns)
        assertFalse(reset.flipHorizontal)
        assertFalse(reset.flipVertical)
        assertTrue(reset.cropRect.isFull)
        // Original point was (0.2, 0.3) inside crop [0.2, 0.1, 0.6, 0.7] -> full image: (0.2 + 0.2*0.4, 0.1 + 0.3*0.6) = (0.28, 0.28)
        assertEquals(0.28f, reset.strokes.first().points.first().x, 1e-4f)
        assertEquals(0.28f, reset.strokes.first().points.first().y, 1e-4f)
        assertEquals(0.28f, reset.textItems.first().x, 1e-4f)
        assertEquals(0.28f, reset.textItems.first().y, 1e-4f)
    }

    @Test
    fun imageEditorEngine_flipNegatesFineRotationAndMapDisplayInvertsFineRotation() {
        val state = ImageEditState(fineRotationDegrees = 20f)
        val flippedH = ImageEditorEngine.flipHorizontalPreservingAnnotations(state)
        assertEquals(-20f, flippedH.fineRotationDegrees, 1e-4f)
        val flippedV = ImageEditorEngine.flipVerticalPreservingAnnotations(state)
        assertEquals(-20f, flippedV.fineRotationDegrees, 1e-4f)

        // Forward transform of raw point (0.2, 0.3) on 1:1 image with +20° fine rotation around center (0.5, 0.5)
        val rad = Math.toRadians(20.0)
        val autoScale = (Math.cos(rad) + Math.sin(rad)).toFloat()
        val dx = (0.2f - 0.5f) * autoScale
        val dy = (0.3f - 0.5f) * autoScale
        val dispX = 0.5f + (dx * Math.cos(rad) - dy * Math.sin(rad)).toFloat()
        val dispY = 0.5f + (dx * Math.sin(rad) + dy * Math.cos(rad)).toFloat()
        val rawBack = ImageEditorEngine.mapDisplayPointToRawImage(dispX, dispY, state)
        assertEquals(0.2f, rawBack.x, 1e-3f)
        assertEquals(0.3f, rawBack.y, 1e-3f)
    }

    @Test
    fun imageEditorEngine_mapDisplayPointToRawImage_invertsCropRotateAndFlip() {
        val state = ImageEditState(
            rotationQuarterTurns = 1, // +90° CW
            flipHorizontal = true,
            cropRect = NormalizedCropRect(0f, 0f, 1f, 1f)
        )
        // Raw point (0.2, 0.3) -> flipH (0.8, 0.3) -> rotateCW (0.7, 0.8)
        val mapped = ImageEditorEngine.mapDisplayPointToRawImage(0.7f, 0.8f, state)
        assertEquals(0.2f, mapped.x, 1e-4f)
        assertEquals(0.3f, mapped.y, 1e-4f)
    }

    @Test
    fun imageEditorCanvas_resetsViewportWhenSwitchingBetweenCropAndDrawWithActiveCrop() {
        val bmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        var activeTab by mutableStateOf(ImageEditorTab.CROP)
        val croppedState = ImageEditState(cropRect = NormalizedCropRect(0.2f, 0.2f, 0.8f, 0.8f))

        composeRule.setContent {
            Box(Modifier.size(400.dp, 400.dp)) {
                ImageEditorCanvas(
                    previewBitmap = bmp,
                    editState = croppedState,
                    activeTab = activeTab,
                    isComparingOriginal = false,
                    activeDrawTool = DrawToolType.PEN,
                    activeDrawColor = Color.White,
                    activeBrushWidthFraction = 0.02f,
                    selectedTextId = null,
                    onCropRectLiveChange = {},
                    onCropRectCommit = {},
                    onAddStroke = {},
                    onSelectText = {},
                    onMoveTextLive = { _, _, _ -> },
                    onMoveTextCommit = { _, _, _ -> },
                    onEditTextRequested = {}
                )
            }
        }

        composeRule.onNodeWithTag("image_editor_canvas").performTouchInput { doubleClick(position = center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_zoom_reset_button", useUnmergedTree = true).assertExists()

        // Switching from CROP (full image) to DRAW (cropped frame) with active crop resets viewport cleanly
        activeTab = ImageEditorTab.DRAW
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("editor_zoom_reset_button", useUnmergedTree = true).assertDoesNotExist()
    }
}
