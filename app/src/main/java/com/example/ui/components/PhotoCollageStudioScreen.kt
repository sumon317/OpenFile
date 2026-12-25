package com.example.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.image.CollageAspectRatio
import com.example.core.image.CollageFitMode
import com.example.core.image.CollageLayoutPreset
import com.example.core.image.CollagePhotoSource
import com.example.core.image.CollageStyleConfig
import com.example.core.image.ImageExportFormat
import com.example.core.image.PhotoCollageEngine
import com.example.core.model.FileReference
import com.example.ui.theme.OpenFileDarkroomTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private enum class CollageStudioTab(val label: String, val icon: ImageVector) {
    LAYOUTS("Layouts (20)", Icons.Filled.GridView),
    FRAME("Frame", Icons.Filled.AspectRatio),
    BACKGROUND("Backdrop", Icons.Filled.Palette),
    PHOTOS("Photos", Icons.Filled.PhotoLibrary)
}

/**
 * Full-screen Darkroom Photo Collage Studio featuring 20 distinct collage templates,
 * live interactive slot swapping, zero-permission Android Photo Picker integration,
 * sibling-folder quick add, spacing/corner/backdrop/aspect controls, and HD export.
 */
@Composable
fun PhotoCollageStudioScreen(
    initialPhotos: List<CollagePhotoSource>,
    suggestedSiblingPhotos: List<FileReference> = emptyList(),
    outputDirectory: File? = null,
    onSaved: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var photos by remember(initialPhotos) { mutableStateOf(initialPhotos) }
    var config by remember(initialPhotos) {
        mutableStateOf(
            CollageStyleConfig(
                layout = CollageLayoutPreset.recommendedForCount(initialPhotos.size)
            )
        )
    }
    var activeTab by remember { mutableStateOf(CollageStudioTab.LAYOUTS) }
    var layoutCategoryFilter by remember { mutableStateOf("All") }
    var selectedSlotIndex by remember { mutableIntStateOf(-1) }
    var replaceTargetSlot by remember { mutableIntStateOf(-1) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRenderingPreview by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportFormat by remember { mutableStateOf(ImageExportFormat.JPEG) }

    // Zero-permission Android Photo Picker for adding multiple photos
    val pickMultipleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val picked = uris.mapIndexed { idx, uri ->
                CollagePhotoSource(
                    id = "picked_${UUID.randomUUID()}_$idx",
                    displayName = "Photo_${photos.size + idx + 1}.jpg",
                    contentUri = uri
                )
            }
            photos = (photos + picked).take(9)
            selectedSlotIndex = -1
        }
    }

    // Zero-permission single photo picker for replacing or filling a specific tapped slot
    val pickSingleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val slot = replaceTargetSlot
        replaceTargetSlot = -1
        if (uri != null) {
            val newItem = CollagePhotoSource(
                id = "slot_${UUID.randomUUID()}",
                displayName = "Photo_${slot + 1}.jpg",
                contentUri = uri
            )
            val mutable = photos.toMutableList()
            if (slot in mutable.indices) {
                mutable[slot] = newItem
            } else {
                mutable.add(newItem)
            }
            photos = mutable.take(9)
            selectedSlotIndex = -1
        }
    }

    // Debounced live collage preview rendering (never recycle bitmaps held in Compose state)
    LaunchedEffect(photos, config) {
        isRenderingPreview = true
        if (previewBitmap != null) {
            delay(28L)
        }
        val rendered = PhotoCollageEngine.renderCollageBitmap(
            context = context,
            photos = photos,
            config = config,
            targetLongEdgePx = 1024
        ).getOrNull()
        if (rendered != null) {
            previewBitmap = rendered
        }
        isRenderingPreview = false
    }

    BackHandler {
        if (!isExporting) onDismiss()
    }

    OpenFileDarkroomTheme {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("photo_collage_studio_screen"),
        color = Color(0xFF0B0C10)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Studio Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = { if (!isExporting) onDismiss() },
                        modifier = Modifier.testTag("collage_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close collage studio", tint = Color.White)
                    }
                    Column {
                        Text(
                            text = "Photo Collage",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${config.layout.displayName} • ${photos.size}/${config.layout.slotCount} photos",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9EA6B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (photos.size >= 2) {
                                photos = photos.shuffled()
                                selectedSlotIndex = -1
                            }
                        },
                        enabled = photos.size >= 2 && !isExporting,
                        modifier = Modifier.testTag("collage_shuffle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = "Shuffle photos",
                            tint = if (photos.size >= 2) Color.White else Color.Gray
                        )
                    }

                    IconButton(
                        onClick = {
                            pickMultipleLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isExporting,
                        modifier = Modifier.testTag("collage_add_photos_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = "Add photos from gallery",
                            tint = Color.White
                        )
                    }

                    Button(
                        onClick = {
                            if (isExporting || photos.isEmpty()) return@Button
                            isExporting = true
                            coroutineScope.launch {
                                val res = PhotoCollageEngine.exportCollage(
                                    context = context,
                                    photos = photos,
                                    config = config,
                                    outputDir = outputDirectory,
                                    format = exportFormat,
                                    quality = 94,
                                    longEdgePx = 2160
                                )
                                isExporting = false
                                res.onSuccess { savedFile ->
                                    onSaved(savedFile)
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        "Collage save failed: ${err.message ?: "Unknown error"}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        },
                        enabled = photos.isNotEmpty() && !isExporting,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("collage_save_button")
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save")
                        }
                    }
                }
            }

            // Live Interactive Collage Canvas Viewport
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                val aspect = config.aspectRatio.ratio.coerceIn(0.45f, 2.2f)
                val maxW = maxWidth
                val maxH = maxHeight
                val canvasModifier = if (maxW / maxH > aspect) {
                    Modifier.fillMaxHeight().aspectRatio(aspect)
                } else {
                    Modifier.fillMaxWidth().aspectRatio(aspect)
                }

                Box(
                    modifier = canvasModifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF181B23))
                        .pointerInput(config, photos, selectedSlotIndex) {
                            detectTapGestures { tap ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val hitIdx = config.layout.slots.indexOfLast { slot ->
                                    val r = PhotoCollageEngine.computeSlotPixelRect(
                                        slot = slot,
                                        canvasWidth = w,
                                        canvasHeight = h,
                                        outerPaddingFraction = config.outerPaddingFraction,
                                        spacingFraction = config.spacingFraction
                                    )
                                    tap.x in r.left..r.right && tap.y in r.top..r.bottom
                                }
                                if (hitIdx < 0) {
                                    selectedSlotIndex = -1
                                    return@detectTapGestures
                                }
                                if (hitIdx >= photos.size) {
                                    replaceTargetSlot = hitIdx
                                    pickSingleLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                } else if (selectedSlotIndex == -1) {
                                    selectedSlotIndex = hitIdx
                                } else if (selectedSlotIndex == hitIdx) {
                                    selectedSlotIndex = -1
                                } else {
                                    // Swap the two tapped photo slots!
                                    val mutable = photos.toMutableList()
                                    val tmp = mutable[selectedSlotIndex]
                                    mutable[selectedSlotIndex] = mutable[hitIdx]
                                    mutable[hitIdx] = tmp
                                    photos = mutable
                                    selectedSlotIndex = -1
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Live photo collage preview",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Overlay slot selection indicator & empty slot plus markers
                    val accentColor = MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        config.layout.slots.forEachIndexed { idx, slot ->
                            val r = PhotoCollageEngine.computeSlotPixelRect(
                                slot = slot,
                                canvasWidth = size.width,
                                canvasHeight = size.height,
                                outerPaddingFraction = config.outerPaddingFraction,
                                spacingFraction = config.spacingFraction
                            )
                            if (idx == selectedSlotIndex) {
                                drawRoundRect(
                                    color = accentColor,
                                    topLeft = Offset(r.left, r.top),
                                    size = Size(r.width(), r.height()),
                                    cornerRadius = CornerRadius(12f, 12f),
                                    style = Stroke(width = 6f)
                                )
                            } else if (idx >= photos.size) {
                                val cx = r.centerX()
                                val cy = r.centerY()
                                val arm = (minOf(r.width(), r.height()) * 0.14f).coerceIn(14f, 34f)
                                drawCircle(
                                    color = Color.Black.copy(alpha = 0.42f),
                                    radius = arm * 1.4f,
                                    center = Offset(cx, cy)
                                )
                                drawLine(
                                    color = Color.White,
                                    start = Offset(cx - arm, cy),
                                    end = Offset(cx + arm, cy),
                                    strokeWidth = 4f
                                )
                                drawLine(
                                    color = Color.White,
                                    start = Offset(cx, cy - arm),
                                    end = Offset(cx, cy + arm),
                                    strokeWidth = 4f
                                )
                            }
                        }
                    }

                    if (isRenderingPreview && bmp == null) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Contextual Slot Action Strip (shown when a slot is tapped)
            if (selectedSlotIndex in photos.indices) {
                Surface(
                    color = Color(0xFF1A1E29),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.SwapHoriz,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Slot ${selectedSlotIndex + 1} • Tap another slot to swap",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    replaceTargetSlot = selectedSlotIndex
                                    pickSingleLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text("Replace", style = MaterialTheme.typography.labelMedium)
                            }
                            if (photos.size > 1) {
                                TextButton(
                                    onClick = {
                                        val idx = selectedSlotIndex
                                        selectedSlotIndex = -1
                                        photos = photos.filterIndexed { i, _ -> i != idx }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Text("Remove", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Control Tray
            Surface(
                color = Color(0xFF141720),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    when (activeTab) {
                        CollageStudioTab.LAYOUTS -> {
                            val categories = listOf("All", "2 Photos", "3 Photos", "4 Photos", "5 Photos", "6 Photos", "9 Photos")
                            val visibleLayouts = remember(layoutCategoryFilter) {
                                if (layoutCategoryFilter == "All") CollageLayoutPreset.entries
                                else CollageLayoutPreset.entries.filter { it.category == layoutCategoryFilter }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    categories.forEach { cat ->
                                        val selected = layoutCategoryFilter == cat
                                        val label = if (cat == "All") "All (${CollageLayoutPreset.entries.size})" else cat
                                        FilterChip(
                                            selected = selected,
                                            onClick = { layoutCategoryFilter = cat },
                                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = Color(0xFF1D2230),
                                                labelColor = Color(0xFFC5CCE0),
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                            )
                                        )
                                    }
                                }

                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.testTag("collage_layouts_row")
                                ) {
                                    items(visibleLayouts, key = { it.name }) { preset ->
                                        CollageLayoutThumbnailItem(
                                            preset = preset,
                                            isSelected = config.layout == preset,
                                            onClick = {
                                                selectedSlotIndex = -1
                                                config = config.copy(layout = preset)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        CollageStudioTab.FRAME -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CollageAspectRatio.entries.forEach { ratio ->
                                        FilterChip(
                                            selected = config.aspectRatio == ratio,
                                            onClick = { config = config.copy(aspectRatio = ratio) },
                                            label = { Text(ratio.label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    CollageFitMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = config.fitMode == mode,
                                            onClick = { config = config.copy(fitMode = mode) },
                                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }

                                CollageSliderRow(
                                    label = "Gap",
                                    value = config.spacingFraction,
                                    range = 0f..0.06f,
                                    onValueChange = { config = config.copy(spacingFraction = it) }
                                )
                                CollageSliderRow(
                                    label = "Border",
                                    value = config.outerPaddingFraction,
                                    range = 0f..0.08f,
                                    onValueChange = { config = config.copy(outerPaddingFraction = it) }
                                )
                                CollageSliderRow(
                                    label = "Corners",
                                    value = config.cornerRadiusFraction,
                                    range = 0f..0.10f,
                                    onValueChange = { config = config.copy(cornerRadiusFraction = it) }
                                )
                            }
                        }

                        CollageStudioTab.BACKGROUND -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(PhotoCollageEngine.BACKGROUND_PRESETS, key = { it.first }) { (name, pair) ->
                                        val (primaryArgb, secondaryArgb) = pair
                                        val selected = config.backgroundColorArgb == primaryArgb &&
                                            config.gradientSecondaryArgb == secondaryArgb
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    config = config.copy(
                                                        backgroundColorArgb = primaryArgb,
                                                        gradientSecondaryArgb = secondaryArgb
                                                    )
                                                }
                                                .padding(4.dp)
                                        ) {
                                            val bgMod = if (secondaryArgb != null) {
                                                Modifier.background(
                                                    Brush.linearGradient(
                                                        listOf(Color(primaryArgb), Color(secondaryArgb))
                                                    )
                                                )
                                            } else {
                                                Modifier.background(Color(primaryArgb))
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .then(bgMod)
                                                    .border(
                                                        width = if (selected) 2.5.dp else 1.dp,
                                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                                        shape = CircleShape
                                                    )
                                            )
                                            Text(
                                                text = name,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFFB5BCD0)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Export:",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color(0xFFB5BCD0)
                                    )
                                    ImageExportFormat.entries.forEach { fmt ->
                                        FilterChip(
                                            selected = exportFormat == fmt,
                                            onClick = { exportFormat = fmt },
                                            label = { Text(fmt.label, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }

                        CollageStudioTab.PHOTOS -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    item {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    pickMultipleLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                }
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    Icons.Filled.AddPhotoAlternate,
                                                    contentDescription = "Add photos",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Text(
                                                    text = "Add",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }

                                    itemsIndexed(photos, key = { _, item -> item.id }) { idx, source ->
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .border(
                                                    width = if (idx == selectedSlotIndex) 2.dp else 1.dp,
                                                    color = if (idx == selectedSlotIndex) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f),
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .clickable { selectedSlotIndex = idx }
                                        ) {
                                            val pre = source.preRenderedBitmap
                                            if (pre != null && !pre.isRecycled) {
                                                Image(
                                                    bitmap = pre.asImageBitmap(),
                                                    contentDescription = source.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                AsyncImage(
                                                    model = source.localFile ?: source.contentUri,
                                                    contentDescription = source.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            if (photos.size > 1) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(3.dp)
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.Black.copy(alpha = 0.7f))
                                                        .clickable {
                                                            selectedSlotIndex = -1
                                                            photos = photos.filterIndexed { i, _ -> i != idx }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription = "Remove photo",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Quick-add strip from sibling folder images (especially useful from Photo Editing Mode!)
                                val addableSiblings = remember(suggestedSiblingPhotos, photos) {
                                    val existingPaths = photos.mapNotNull { it.localFile?.absolutePath }.toSet()
                                    suggestedSiblingPhotos.filter { ref ->
                                        !ref.isDirectory && ref.uriOrPath !in existingPaths
                                    }.take(16)
                                }
                                if (addableSiblings.isNotEmpty()) {
                                    Text(
                                        text = "Quick add from this folder:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF9EA6B8),
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(addableSiblings, key = { it.uriOrPath }) { ref ->
                                            val f = File(ref.uriOrPath)
                                            Box(
                                                modifier = Modifier
                                                    .size(50.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        if (photos.size < 9) {
                                                            photos = photos + CollagePhotoSource(
                                                                id = "sib_${ref.uriOrPath}_${UUID.randomUUID()}",
                                                                displayName = ref.displayName,
                                                                localFile = f.takeIf { it.exists() },
                                                                contentUri = if (!f.exists()) android.net.Uri.parse(ref.uriOrPath) else null
                                                            )
                                                        }
                                                    }
                                            ) {
                                                AsyncImage(
                                                    model = if (f.exists()) f else ref.uriOrPath,
                                                    contentDescription = "Add ${ref.displayName}",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Bottom Tab Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF101218))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CollageStudioTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
                                    .clickable { activeTab = tab }
                                    .padding(vertical = 8.dp)
                                    .testTag("collage_tab_${tab.name.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = tab.icon,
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
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun CollageLayoutThumbnailItem(
    preset: CollageLayoutPreset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val activeColor = MaterialTheme.colorScheme.primary
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) activeColor.copy(alpha = 0.16f) else Color(0xFF1B1F2B))
            .border(
                width = if (isSelected) 1.6.dp else 1.dp,
                color = if (isSelected) activeColor else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(6.dp)
            .testTag("collage_layout_${preset.name.lowercase()}")
    ) {
        Canvas(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF0E1016))
        ) {
            val pad = 3.dp.toPx()
            val gap = 2.dp.toPx()
            val w = size.width - pad * 2f
            val h = size.height - pad * 2f
            val cellColor = if (isSelected) activeColor else Color(0xFF8893AD)

            preset.slots.forEach { slot ->
                val l = pad + slot.left * w + if (slot.left > 0.001f) gap / 2f else 0f
                val t = pad + slot.top * h + if (slot.top > 0.001f) gap / 2f else 0f
                val r = pad + slot.right * w - if (slot.right < 0.999f) gap / 2f else 0f
                val b = pad + slot.bottom * h - if (slot.bottom < 0.999f) gap / 2f else 0f
                val cw = (r - l).coerceAtLeast(2f)
                val ch = (b - t).coerceAtLeast(2f)

                if (slot.isCircle) {
                    drawCircle(
                        color = Color(0xFF0E1016),
                        radius = minOf(cw, ch) / 2f + 1.5f,
                        center = Offset(l + cw / 2f, t + ch / 2f)
                    )
                    drawCircle(
                        color = cellColor,
                        radius = minOf(cw, ch) / 2f,
                        center = Offset(l + cw / 2f, t + ch / 2f)
                    )
                } else {
                    drawRoundRect(
                        color = cellColor.copy(alpha = if (slot.isPolaroid) 0.95f else 0.85f),
                        topLeft = Offset(l, t),
                        size = Size(cw, ch),
                        cornerRadius = CornerRadius(2.5f, 2.5f)
                    )
                }
            }
        }
        Text(
            text = preset.displayName,
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) activeColor else Color(0xFFD0D6E5),
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CollageSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFFC5CCE0),
            modifier = Modifier.width(58.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
        )
    }
}
