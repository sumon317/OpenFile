package com.example.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.image.BackgroundRemovalMode
import com.example.core.image.BackgroundRemoverEngine
import com.example.core.image.CompactMaskSnapshot
import com.example.core.image.MaskBrushMode
import com.example.core.image.CollagePhotoSource
import com.example.core.image.CropAspectRatio
import com.example.core.image.DrawToolType
import com.example.core.image.EditHistoryStack
import com.example.core.image.ImageEditState
import com.example.core.image.ImageEditorEngine
import com.example.core.image.LoadedEditableImage
import com.example.core.image.NormalizedCropRect
import com.example.core.image.SubjectAlphaMask
import com.example.core.image.TextOverlayItem
import com.example.core.model.FileReference
import com.example.ui.theme.OpenFileDarkroomTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Full-screen Darkroom Studio Image Editor launched directly from the OpenFile Image Viewer.
 */
@Composable
fun ImageEditorScreen(
    sourceFileRef: FileReference,
    explicitLocalFile: File? = null,
    siblingImages: List<FileReference> = emptyList(),
    initialTab: ImageEditorTab = ImageEditorTab.FILTERS,
    autoRunBackgroundRemoval: Boolean = false,
    onSaved: (savedFile: File, overwroteOriginal: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var loadedImage by remember(sourceFileRef, explicitLocalFile) { mutableStateOf<LoadedEditableImage?>(null) }
    var filterThumb by remember(sourceFileRef, explicitLocalFile) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(sourceFileRef, explicitLocalFile) { mutableStateOf<String?>(null) }
    var isLoading by remember(sourceFileRef, explicitLocalFile) { mutableStateOf(true) }

    val history = remember(sourceFileRef, explicitLocalFile) { EditHistoryStack() }
    var editState by remember(sourceFileRef, explicitLocalFile) { mutableStateOf(ImageEditState()) }
    var canUndo by remember(sourceFileRef, explicitLocalFile) { mutableStateOf(false) }
    var canRedo by remember(sourceFileRef, explicitLocalFile) { mutableStateOf(false) }

    // Pre-drag baseline so continuous slider/crop drags create a single clean Undo checkpoint
    var pendingDragBase by remember { mutableStateOf<ImageEditState?>(null) }

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var selectedAdjustParam by remember { mutableStateOf(AdjustParam.EXPOSURE) }
    var activeDrawTool by remember { mutableStateOf(DrawToolType.PEN) }
    var activeDrawColor by remember { mutableStateOf(Color(0xFFFF4D4F)) }
    var activeBrushWidth by remember { mutableFloatStateOf(0.012f) }
    var selectedTextId by remember { mutableStateOf<String?>(null) }

    // Background Remover state (mask kept separate from editState for lightweight Undo/Redo)
    var subjectMask by remember(sourceFileRef, explicitLocalFile) { mutableStateOf<SubjectAlphaMask?>(null) }
    var cutoutPreviewBitmap by remember(sourceFileRef, explicitLocalFile) { mutableStateOf<Bitmap?>(null) }
    var isSegmenting by remember { mutableStateOf(false) }
    var segmentError by remember { mutableStateOf<String?>(null) }
    var maskBrushMode by remember(sourceFileRef, explicitLocalFile) { mutableStateOf(MaskBrushMode.NONE) }
    // Bumped on every in-place mask paint so the cutout preview can coalesce recomposites
    // instead of being rebuilt for every pointer-move event.
    var maskRevision by remember(sourceFileRef, explicitLocalFile) { mutableIntStateOf(0) }
    var maskBrushSize by remember { mutableFloatStateOf(0.06f) }
    var maskUndoStack by remember(sourceFileRef, explicitLocalFile) { mutableStateOf<List<CompactMaskSnapshot>>(emptyList()) }
    var preStrokeMaskUndoStack by remember(sourceFileRef, explicitLocalFile) { mutableStateOf<List<CompactMaskSnapshot>?>(null) }
    var preStrokeMaskWasNull by remember(sourceFileRef, explicitLocalFile) { mutableStateOf(false) }

    var isComparingOriginal by remember { mutableStateOf(false) }
    var resetViewportNonce by remember { mutableIntStateOf(0) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var collageInitialSources by remember { mutableStateOf<List<CollagePhotoSource>?>(null) }

    // Text dialog state: null = closed, "" = new text, non-null TextOverlayItem = edit existing
    var editingTextTarget by remember { mutableStateOf<TextOverlayItem?>(null) }
    var showAddTextDialog by remember { mutableStateOf(false) }

    fun syncHistoryFlags() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    fun commitEdit(next: ImageEditState) {
        pendingDragBase = null
        editState = history.push(next)
        syncHistoryFlags()
    }

    fun liveEdit(next: ImageEditState) {
        if (pendingDragBase == null) {
            pendingDragBase = history.current
        }
        editState = history.replaceCurrent(next)
    }

    fun commitLiveEdit(finalState: ImageEditState) {
        val base = pendingDragBase
        pendingDragBase = null
        if (base != null && base != finalState) {
            history.replaceCurrent(base)
            editState = history.push(finalState)
        } else {
            editState = history.push(finalState)
        }
        syncHistoryFlags()
    }

    fun cancelLiveEdit() {
        val base = pendingDragBase ?: return
        pendingDragBase = null
        editState = history.replaceCurrent(base)
        syncHistoryFlags()
    }

    fun runBackgroundRemoval(mode: BackgroundRemovalMode, targetBitmap: Bitmap? = loadedImage?.previewBitmap) {
        val bmp = targetBitmap ?: return
        if (isSegmenting) return
        isSegmenting = true
        segmentError = null
        coroutineScope.launch {
            val res = BackgroundRemoverEngine.segmentSubject(bmp, mode)
            res.onSuccess { mask ->
                subjectMask = mask
                val nextCfg = editState.backgroundRemoval.copy(enabled = true, mode = mode)
                commitEdit(editState.copy(backgroundRemoval = nextCfg))
            }.onFailure { err ->
                segmentError = err.message ?: "Background removal failed"
            }
            isSegmenting = false
        }
    }

    // Recomposite the live preview cutout whenever mask or background removal sliders change.
    // In-place brush painting bumps maskRevision; snapshotFlow conflates bursts so a fast
    // swipe never queues up dozens of full-bitmap composites.
    LaunchedEffect(loadedImage, subjectMask, editState.backgroundRemoval) {
        val src = loadedImage?.previewBitmap
        val mask = subjectMask
        val cfg = editState.backgroundRemoval
        if (src == null || src.isRecycled || mask == null || !cfg.enabled) {
            cutoutPreviewBitmap = null
            return@LaunchedEffect
        }
        snapshotFlow { maskRevision }.collect {
            val composited = withContext(Dispatchers.Default) {
                runCatching {
                    BackgroundRemoverEngine.applyBackgroundRemoval(src, mask, cfg)
                }.getOrNull()
            }
            if (composited != null) {
                cutoutPreviewBitmap = composited
            }
        }
    }

    // Load EXIF-upright preview bitmap + miniature filter thumbnail
    LaunchedEffect(sourceFileRef, explicitLocalFile) {
        isLoading = true
        loadError = null
        val resolvedFile = explicitLocalFile?.takeIf { it.exists() }
            ?: withContext(Dispatchers.IO) { resolveOrCacheLocalFile(sourceFileRef, context) }
        if (resolvedFile == null || !resolvedFile.exists()) {
            loadError = "Unable to access this image file for editing."
            isLoading = false
            return@LaunchedEffect
        }
        val res = ImageEditorEngine.loadEditableImage(resolvedFile)
        res.onSuccess { loaded ->
            val thumb = runCatching { ImageEditorEngine.buildFilterThumbBitmap(loaded.previewBitmap) }.getOrNull()
            filterThumb = thumb
            loadedImage = loaded
            if (autoRunBackgroundRemoval) {
                runBackgroundRemoval(BackgroundRemovalMode.AUTO_SUBJECT, loaded.previewBitmap)
            }
        }.onFailure { err ->
            loadError = err.message ?: "Failed to decode image"
        }
        isLoading = false
    }

    val requestClose: () -> Unit = {
        if (editState.hasEdits && !isExporting) {
            showDiscardDialog = true
        } else if (!isExporting) {
            onDismiss()
        }
    }

    BackHandler { requestClose() }

    val canOverwriteOriginal = remember(sourceFileRef, loadedImage) {
        val local = resolveLocalBackingFile(sourceFileRef)
        local != null && local.exists() && local.parentFile?.canWrite() == true &&
            !local.absolutePath.contains("/cache/") &&
            !ImageEditorEngine.isSvgFile(local)
    }

    OpenFileDarkroomTheme {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("image_editor_screen"),
        color = Color(0xFF0B0C10)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Darkroom Studio Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF13151C))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = requestClose,
                    modifier = Modifier.testTag("editor_close_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close editor", tint = Color.White)
                }

                IconButton(
                    onClick = {
                        val prev = editState
                        pendingDragBase = null
                        val next = history.undo()
                        if (next.rotationQuarterTurns != prev.rotationQuarterTurns ||
                            next.cropRect != prev.cropRect ||
                            next.fineRotationDegrees != prev.fineRotationDegrees
                        ) {
                            resetViewportNonce++
                        }
                        editState = next
                        syncHistoryFlags()
                    },
                    enabled = canUndo,
                    modifier = Modifier.testTag("editor_undo_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.28f)
                    )
                }

                IconButton(
                    onClick = {
                        val prev = editState
                        pendingDragBase = null
                        val next = history.redo()
                        if (next.rotationQuarterTurns != prev.rotationQuarterTurns ||
                            next.cropRect != prev.cropRect ||
                            next.fineRotationDegrees != prev.fineRotationDegrees
                        ) {
                            resetViewportNonce++
                        }
                        editState = next
                        syncHistoryFlags()
                    },
                    enabled = canRedo,
                    modifier = Modifier.testTag("editor_redo_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) Color.White else Color.White.copy(alpha = 0.28f)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // Press-and-hold Before/After Compare button
                if (editState.hasEdits) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isComparingOriginal) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Transparent)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        isComparingOriginal = true
                                        tryAwaitRelease()
                                        isComparingOriginal = false
                                    }
                                )
                            }
                            .testTag("editor_compare_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Compare,
                            contentDescription = "Hold to compare original",
                            tint = if (isComparingOriginal) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }

                    IconButton(
                        onClick = {
                            selectedTextId = null
                            resetViewportNonce++
                            commitEdit(ImageEditState())
                        },
                        modifier = Modifier.testTag("editor_reset_all_button")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Reset all edits", tint = Color(0xFFFFB74D))
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Button(
                    onClick = { showExportDialog = true },
                    enabled = loadedImage != null && !isExporting,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .testTag("editor_save_button")
                ) {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            }

            // Main Interactive Canvas Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF0B0C10)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text("Preparing studio canvas...", color = Color(0xFFB8C0D0), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    loadError != null -> {
                        val errText = loadError.orEmpty()
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(errText, color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = onDismiss) { Text("Back to Viewer") }
                        }
                    }
                    loadedImage != null -> {
                        val activeLoaded = loadedImage ?: return@Box
                        ImageEditorCanvas(
                            previewBitmap = activeLoaded.previewBitmap,
                            cutoutPreviewBitmap = cutoutPreviewBitmap,
                            editState = editState,
                            activeTab = activeTab,
                            isComparingOriginal = isComparingOriginal,
                            activeDrawTool = activeDrawTool,
                            activeDrawColor = activeDrawColor,
                            activeBrushWidthFraction = activeBrushWidth,
                            selectedTextId = selectedTextId,
                            onCropRectLiveChange = { rect -> liveEdit(editState.copy(cropRect = rect)) },
                            onCropRectCommit = { rect -> commitLiveEdit(editState.copy(cropRect = rect)) },
                            onCropRectCancel = { cancelLiveEdit() },
                            onAddStroke = { stroke -> commitEdit(editState.copy(strokes = editState.strokes + stroke)) },
                            onSelectText = { id -> selectedTextId = id },
                            onMoveTextLive = { id, nx, ny ->
                                liveEdit(
                                    editState.copy(
                                        textItems = editState.textItems.map { if (it.id == id) it.copy(x = nx, y = ny) else it }
                                    )
                                )
                            },
                            onMoveTextCommit = { id, nx, ny ->
                                commitLiveEdit(
                                    editState.copy(
                                        textItems = editState.textItems.map { if (it.id == id) it.copy(x = nx, y = ny) else it }
                                    )
                                )
                            },
                            onMoveTextCancel = { cancelLiveEdit() },
                            onEditTextRequested = { item -> editingTextTarget = item },
                            maskBrushMode = maskBrushMode,
                            maskBrushRadiusFraction = maskBrushSize,
                            onMaskBrushStrokeStart = {
                                preStrokeMaskWasNull = subjectMask == null
                                preStrokeMaskUndoStack = maskUndoStack
                                val current = subjectMask ?: loadedImage?.previewBitmap?.let { bmp ->
                                    val maxD = 768
                                    val scale = minOf(1f, maxD.toFloat() / maxOf(bmp.width, bmp.height).coerceAtLeast(1))
                                    SubjectAlphaMask.createFullForeground(
                                        (bmp.width * scale).toInt().coerceAtLeast(1),
                                        (bmp.height * scale).toInt().coerceAtLeast(1)
                                    )
                                }
                                if (current != null) {
                                    maskUndoStack = (maskUndoStack + current.toCompactSnapshot()).takeLast(10)
                                    if (subjectMask == null) {
                                        subjectMask = current
                                    }
                                }
                            },
                            onMaskBrushPaint = { x0, y0, x1, y1 ->
                                val current = subjectMask ?: return@ImageEditorCanvas
                                val eraseValue = if (editState.backgroundRemoval.invertMask) 1f else 0f
                                val restoreValue = if (editState.backgroundRemoval.invertMask) 0f else 1f
                                val targetVal = if (maskBrushMode == MaskBrushMode.ERASE) eraseValue else restoreValue
                                // Mutate in place (no full-array copy per pointer event) and
                                // signal the preview through the revision counter.
                                current.paintStroke(
                                    x0, y0, x1, y1, maskBrushSize, targetVal, mutateInPlace = true
                                )
                                maskRevision++
                            },
                            onMaskBrushStrokeCancel = {
                                val prev = maskUndoStack.lastOrNull()
                                if (prev != null) {
                                    maskUndoStack = preStrokeMaskUndoStack ?: maskUndoStack.dropLast(1)
                                    subjectMask = if (preStrokeMaskWasNull) null else prev.toSubjectAlphaMask()
                                    maskRevision++
                                }
                                preStrokeMaskUndoStack = null
                                preStrokeMaskWasNull = false
                            },
                            resetViewportNonce = resetViewportNonce
                        )
                    }
                }
            }

            // Tool Tray + Bottom Studio Tab Bar
            if (loadedImage != null) {
                Surface(
                    color = Color(0xFF151820),
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "editor_tray_transition"
                        ) { tab ->
                            when (tab) {
                                ImageEditorTab.CROP -> {
                                    val bmp = loadedImage?.previewBitmap ?: return@AnimatedContent
                                    val swapped = (editState.rotationQuarterTurns % 2) != 0
                                    val rotAspect = (if (swapped) bmp.height else bmp.width).toFloat() /
                                        (if (swapped) bmp.width else bmp.height).toFloat().coerceAtLeast(1f)
                                    CropToolTray(
                                        editState = editState,
                                        onRotateLeft = {
                                            resetViewportNonce++
                                            commitEdit(ImageEditorEngine.rotateQuarterTurnsCcw(editState))
                                        },
                                        onRotateRight = {
                                            resetViewportNonce++
                                            commitEdit(ImageEditorEngine.rotateQuarterTurnsCw(editState))
                                        },
                                        onFlipHorizontal = {
                                            commitEdit(ImageEditorEngine.flipHorizontalPreservingAnnotations(editState))
                                        },
                                        onFlipVertical = {
                                            commitEdit(ImageEditorEngine.flipVerticalPreservingAnnotations(editState))
                                        },
                                        onStraightenLive = { deg -> liveEdit(editState.copy(fineRotationDegrees = deg)) },
                                        onStraightenCommit = { deg -> commitLiveEdit(editState.copy(fineRotationDegrees = deg)) },
                                        onSelectAspectRatio = { ratio ->
                                            val newRect = when (ratio) {
                                                CropAspectRatio.FREE -> editState.cropRect
                                                CropAspectRatio.ORIGINAL -> NormalizedCropRect.centeredForAspect(rotAspect, rotAspect)
                                                else -> NormalizedCropRect.centeredForAspect(rotAspect, ratio.ratio ?: rotAspect)
                                            }
                                            resetViewportNonce++
                                            commitEdit(editState.copy(cropAspectRatio = ratio, cropRect = newRect))
                                        },
                                        onResetCropTransform = {
                                            resetViewportNonce++
                                            commitEdit(ImageEditorEngine.resetCropTransformPreservingAnnotations(editState))
                                        }
                                    )
                                }

                                ImageEditorTab.CUTOUT -> {
                                    CutoutToolTray(
                                        config = editState.backgroundRemoval,
                                        isSegmenting = isSegmenting,
                                        activeEngineLabel = subjectMask?.engineLabel,
                                        errorMessage = segmentError,
                                        onRunRemoval = { mode ->
                                            maskBrushMode = MaskBrushMode.NONE
                                            maskUndoStack = emptyList()
                                            runBackgroundRemoval(mode)
                                        },
                                        onUpdateConfigLive = { cfg -> liveEdit(editState.copy(backgroundRemoval = cfg)) },
                                        onUpdateConfigCommit = { cfg -> commitLiveEdit(editState.copy(backgroundRemoval = cfg)) },
                                        onRestoreBackground = {
                                            maskBrushMode = MaskBrushMode.NONE
                                            maskUndoStack = emptyList()
                                            commitEdit(editState.copy(backgroundRemoval = editState.backgroundRemoval.copy(enabled = false)))
                                        },
                                        maskBrushMode = maskBrushMode,
                                        maskBrushSize = maskBrushSize,
                                        canUndoMaskBrush = maskUndoStack.isNotEmpty(),
                                        onSelectMaskBrush = { mode ->
                                            maskBrushMode = mode
                                            if (mode != MaskBrushMode.NONE && !editState.backgroundRemoval.enabled) {
                                                val bmp = loadedImage?.previewBitmap
                                                if (bmp != null && subjectMask == null) {
                                                    val maxD = 768
                                                    val scale = minOf(1f, maxD.toFloat() / maxOf(bmp.width, bmp.height).coerceAtLeast(1))
                                                    subjectMask = SubjectAlphaMask.createFullForeground(
                                                        (bmp.width * scale).toInt().coerceAtLeast(1),
                                                        (bmp.height * scale).toInt().coerceAtLeast(1)
                                                    )
                                                }
                                                commitEdit(editState.copy(backgroundRemoval = editState.backgroundRemoval.copy(enabled = true)))
                                            }
                                        },
                                        onMaskBrushSizeChange = { maskBrushSize = it },
                                        onUndoMaskBrush = {
                                            val prev = maskUndoStack.lastOrNull()
                                            if (prev != null) {
                                                maskUndoStack = maskUndoStack.dropLast(1)
                                                subjectMask = prev.toSubjectAlphaMask()
                                                maskRevision++
                                            }
                                        }
                                    )
                                }

                                ImageEditorTab.FILTERS -> {
                                    FilterToolTray(
                                        thumbBitmap = filterThumb,
                                        editState = editState,
                                        onSelectPreset = { preset ->
                                            commitEdit(editState.copy(filterPreset = preset, filterIntensity = 1f))
                                        },
                                        onIntensityLive = { v -> liveEdit(editState.copy(filterIntensity = v)) },
                                        onIntensityCommit = { v -> commitLiveEdit(editState.copy(filterIntensity = v)) }
                                    )
                                }

                                ImageEditorTab.ADJUST -> {
                                    AdjustToolTray(
                                        editState = editState,
                                        selectedParam = selectedAdjustParam,
                                        onSelectParam = { selectedAdjustParam = it },
                                        onValueLive = { p, v -> liveEdit(p.write(editState, v)) },
                                        onValueCommit = { p, v -> commitLiveEdit(p.write(editState, v)) }
                                    )
                                }

                                ImageEditorTab.DRAW -> {
                                    DrawToolTray(
                                        activeTool = activeDrawTool,
                                        activeColor = activeDrawColor,
                                        brushWidthFraction = activeBrushWidth,
                                        hasStrokes = editState.strokes.isNotEmpty(),
                                        onSelectTool = { activeDrawTool = it },
                                        onSelectColor = { activeDrawColor = it },
                                        onBrushSizeChange = { activeBrushWidth = it },
                                        onClearStrokes = { commitEdit(editState.copy(strokes = emptyList())) }
                                    )
                                }

                                ImageEditorTab.TEXT -> {
                                    val selectedItem = editState.textItems.firstOrNull { it.id == selectedTextId }
                                    TextToolTray(
                                        selectedItem = selectedItem,
                                        onAddTextClick = { showAddTextDialog = true },
                                        onEditSelectedText = { item -> editingTextTarget = item },
                                        onUpdateSelected = { updated ->
                                            commitEdit(
                                                editState.copy(
                                                    textItems = editState.textItems.map { if (it.id == updated.id) updated else it }
                                                )
                                            )
                                        },
                                        onDeleteSelected = { id ->
                                            selectedTextId = null
                                            commitEdit(
                                                editState.copy(
                                                    textItems = editState.textItems.filterNot { it.id == id }
                                                )
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                        // Bottom Studio Mode Selector Bar (Crop, Cutout, Filters, Adjust, Draw, Text, Collage)
                        val tabScrollState = rememberScrollState()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF101218))
                        ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(tabScrollState)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ImageEditorTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                val icon = when (tab) {
                                    ImageEditorTab.CROP -> Icons.Filled.Crop
                                    ImageEditorTab.CUTOUT -> Icons.Filled.LayersClear
                                    ImageEditorTab.FILTERS -> Icons.Filled.AutoFixHigh
                                    ImageEditorTab.ADJUST -> Icons.Filled.Tune
                                    ImageEditorTab.DRAW -> Icons.Filled.Brush
                                    ImageEditorTab.TEXT -> Icons.Filled.TextFields
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
                                        .clickable { activeTab = tab }
                                        .padding(vertical = 8.dp)
                                        .testTag("editor_tab_${tab.name.lowercase()}")
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF9EA6B8),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF9EA6B8),
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip
                                    )
                                }
                            }

                            // Photo Collage Mode Launcher inside Photo Editing Mode (20 collage layouts)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f))
                                    .clickable {
                                        val loaded = loadedImage ?: return@clickable
                                        coroutineScope.launch {
                                            val firstPhoto = if (editState.hasEdits) {
                                                val rendered = withContext(Dispatchers.Default) {
                                                    runCatching {
                                                        ImageEditorEngine.renderEditedBitmap(
                                                            loaded.previewBitmap,
                                                            editState,
                                                            100,
                                                            subjectMask
                                                        )
                                                    }.getOrNull()
                                                }
                                                CollagePhotoSource(
                                                    id = "edited_${loaded.sourceFile.absolutePath}",
                                                    displayName = sourceFileRef.displayName,
                                                    localFile = loaded.sourceFile,
                                                    preRenderedBitmap = rendered
                                                )
                                            } else {
                                                CollagePhotoSource(
                                                    id = "src_${loaded.sourceFile.absolutePath}",
                                                    displayName = sourceFileRef.displayName,
                                                    localFile = loaded.sourceFile
                                                )
                                            }
                                            collageInitialSources = listOf(firstPhoto)
                                        }
                                    }
                                    .padding(vertical = 8.dp)
                                    .testTag("editor_tab_collage")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.GridView,
                                    contentDescription = "Photo Collage",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Collage",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip
                                )
                            }
                        }
                        if (tabScrollState.canScrollForward) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(24.dp)
                                    .height(56.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color.Transparent, Color(0xFF101218))
                                        )
                                    )
                            )
                        }
                        }
                    }
                }
            }
        }
    }

    // Add New Text Dialog
    if (showAddTextDialog) {
        TextOverlayEditorDialog(
            initialText = "",
            isEditingExisting = false,
            onConfirm = { value ->
                showAddTextDialog = false
                val item = TextOverlayItem(
                    text = value,
                    colorArgb = Color.White.toArgb()
                )
                selectedTextId = item.id
                commitEdit(editState.copy(textItems = editState.textItems + item))
            },
            onDismiss = { showAddTextDialog = false }
        )
    }

    // Edit Existing Text Dialog
    editingTextTarget?.let { target ->
        TextOverlayEditorDialog(
            initialText = target.text,
            isEditingExisting = true,
            onConfirm = { value ->
                editingTextTarget = null
                commitEdit(
                    editState.copy(
                        textItems = editState.textItems.map { if (it.id == target.id) it.copy(text = value) else it }
                    )
                )
            },
            onDismiss = { editingTextTarget = null }
        )
    }

    // Save / Export Options Dialog
    val exportLoaded = loadedImage
    var oomRecoveryOptions by remember { mutableStateOf<com.example.core.image.ImageExportOptions?>(null) }

    fun triggerExport(options: com.example.core.image.ImageExportOptions) {
        val loaded = loadedImage ?: return
        if (isExporting) return
        isExporting = true
        coroutineScope.launch {
            val result = ImageEditorEngine.exportEditedImage(
                context = context,
                sourceFile = loaded.sourceFile,
                state = editState,
                options = options,
                subjectMask = subjectMask
            )
            isExporting = false
            result.onSuccess { outFile ->
                oomRecoveryOptions = null
                showExportDialog = false
                onSaved(outFile, options.overwriteOriginal)
            }.onFailure { err ->
                if (err is ImageEditorEngine.ExportOutOfMemoryException || err is OutOfMemoryError) {
                    oomRecoveryOptions = options
                } else {
                    Toast.makeText(
                        context,
                        "Save failed: ${err.message ?: "Unknown error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    if (showExportDialog && exportLoaded != null) {
        ImageExportOptionsDialog(
            originalWidth = exportLoaded.originalWidth,
            originalHeight = exportLoaded.originalHeight,
            editState = editState,
            isSvgSource = ImageEditorEngine.isSvgFile(exportLoaded.sourceFile),
            canOverwriteOriginal = canOverwriteOriginal,
            isExporting = isExporting,
            onExport = { options -> triggerExport(options) },
            onDismiss = { if (!isExporting) showExportDialog = false }
        )
    }

    oomRecoveryOptions?.let { failedOpts ->
        AlertDialog(
            onDismissRequest = { if (!isExporting) oomRecoveryOptions = null },
            title = { Text("Not enough memory to save") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Saving at ${failedOpts.scalePercent}% scale ran out of memory on this device. Choose a lower scale to save safely, or try again."
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(75, 50, 25).filter { it < failedOpts.scalePercent }.forEach { lower ->
                            TextButton(
                                onClick = {
                                    val next = failedOpts.copy(scalePercent = lower)
                                    oomRecoveryOptions = null
                                    triggerExport(next)
                                },
                                modifier = Modifier.testTag("oom_retry_scale_$lower")
                            ) {
                                Text("$lower%")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        oomRecoveryOptions = null
                        triggerExport(failedOpts)
                    },
                    modifier = Modifier.testTag("oom_retry_anyway")
                ) {
                    Text("Try anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { oomRecoveryOptions = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Discard Unsaved Changes Confirmation
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard unsaved edits?") },
            text = { Text("You have unsaved changes to this image. Discard them and return to the viewer?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    },
                    modifier = Modifier.testTag("editor_discard_confirm")
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep Editing")
                }
            }
        )
    }

    // 20-Layout Photo Collage Studio launched directly from Photo Editing Mode
    collageInitialSources?.let { initialSources ->
        val outputDir = remember(loadedImage) {
            loadedImage?.sourceFile?.parentFile?.takeIf { !it.absolutePath.contains("/cache/") }
        }
        PhotoCollageStudioScreen(
            initialPhotos = initialSources,
            suggestedSiblingPhotos = siblingImages,
            outputDirectory = outputDir,
            onSaved = { savedFile ->
                collageInitialSources = null
                onSaved(savedFile, false)
            },
            onDismiss = { collageInitialSources = null }
        )
    }
    }
}
