package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Details
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Vignette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.image.CropAspectRatio
import com.example.core.image.DrawToolType
import com.example.core.image.ImageEditState
import com.example.core.image.ImageEditorEngine
import com.example.core.image.ImageExportFormat
import com.example.core.image.ImageExportOptions
import com.example.core.image.ImageFilterPreset
import com.example.core.image.TextBackgroundStyle
import com.example.core.image.TextOverlayItem
import kotlin.math.abs
import kotlin.math.roundToInt

internal val EditorColorPalette: List<Color> = listOf(
    Color(0xFFFFFFFF),
    Color(0xFF111318),
    Color(0xFFFF4D4F),
    Color(0xFFFF8C24),
    Color(0xFFFFD60A),
    Color(0xFF34C759),
    Color(0xFF00C7BE),
    Color(0xFF0A84FF),
    Color(0xFF8E63FF),
    Color(0xFFFF375F)
)

internal enum class AdjustParam(
    val label: String,
    val icon: ImageVector,
    val minVal: Float,
    val maxVal: Float
) {
    EXPOSURE("Exposure", Icons.Filled.Exposure, -1f, 1f),
    BRIGHTNESS("Brightness", Icons.Filled.LightMode, -1f, 1f),
    CONTRAST("Contrast", Icons.Filled.Contrast, -1f, 1f),
    SATURATION("Saturation", Icons.Filled.Palette, -1f, 1f),
    WARMTH("Warmth", Icons.Filled.Thermostat, -1f, 1f),
    VIGNETTE("Vignette", Icons.Filled.Vignette, 0f, 1f),
    SHARPNESS("Sharpness", Icons.Filled.Details, 0f, 1f);

    fun read(state: ImageEditState): Float = when (this) {
        EXPOSURE -> state.exposure
        BRIGHTNESS -> state.brightness
        CONTRAST -> state.contrast
        SATURATION -> state.saturation
        WARMTH -> state.warmth
        VIGNETTE -> state.vignette
        SHARPNESS -> state.sharpness
    }

    fun write(state: ImageEditState, value: Float): ImageEditState = when (this) {
        EXPOSURE -> state.copy(exposure = value)
        BRIGHTNESS -> state.copy(brightness = value)
        CONTRAST -> state.copy(contrast = value)
        SATURATION -> state.copy(saturation = value)
        WARMTH -> state.copy(warmth = value)
        VIGNETTE -> state.copy(vignette = value)
        SHARPNESS -> state.copy(sharpness = value)
    }
}

@Composable
internal fun CropToolTray(
    editState: ImageEditState,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
    onStraightenLive: (Float) -> Unit,
    onStraightenCommit: (Float) -> Unit,
    onSelectAspectRatio: (CropAspectRatio) -> Unit,
    onResetCropTransform: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("editor_tray_crop"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Straighten slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Straighten",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFB8C0D0)
            )
            Slider(
                value = editState.fineRotationDegrees,
                onValueChange = onStraightenLive,
                onValueChangeFinished = { onStraightenCommit(editState.fineRotationDegrees) },
                valueRange = -45f..45f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                )
            )
            Text(
                text = "${editState.fineRotationDegrees.roundToInt()}°",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (abs(editState.fineRotationDegrees) > 0.5f) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier.width(38.dp)
            )
        }

        // Quick geometry buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompactToolAction(
                icon = Icons.AutoMirrored.Filled.RotateLeft,
                label = "-90°",
                onClick = onRotateLeft,
                testTag = "editor_rotate_left"
            )
            CompactToolAction(
                icon = Icons.AutoMirrored.Filled.RotateRight,
                label = "+90°",
                onClick = onRotateRight,
                testTag = "editor_rotate_right"
            )
            val quarterSwapped = ((editState.rotationQuarterTurns % 2) + 2) % 2 == 1
            val isScreenFlipH = if (quarterSwapped) editState.flipVertical else editState.flipHorizontal
            val isScreenFlipV = if (quarterSwapped) editState.flipHorizontal else editState.flipVertical
            CompactToolAction(
                icon = Icons.Filled.Flip,
                label = "Flip H",
                active = isScreenFlipH,
                onClick = onFlipHorizontal,
                testTag = "editor_flip_h"
            )
            CompactToolAction(
                icon = Icons.Filled.Flip,
                label = "Flip V",
                active = isScreenFlipV,
                iconRotation = 90f,
                onClick = onFlipVertical,
                testTag = "editor_flip_v"
            )
            CompactToolAction(
                icon = Icons.Filled.Refresh,
                label = "Reset",
                onClick = onResetCropTransform,
                testTag = "editor_reset_crop"
            )
        }

        // Aspect ratio presets
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(CropAspectRatio.entries) { ratio ->
                val selected = editState.cropAspectRatio == ratio
                FilterChip(
                    selected = selected,
                    onClick = { onSelectAspectRatio(ratio) },
                    label = { Text(ratio.label, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(0xFF1F232D),
                        labelColor = Color(0xFFD0D6E2),
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    border = null,
                    modifier = Modifier.testTag("editor_aspect_${ratio.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
internal fun FilterToolTray(
    thumbBitmap: Bitmap?,
    editState: ImageEditState,
    onSelectPreset: (ImageFilterPreset) -> Unit,
    onIntensityLive: (Float) -> Unit,
    onIntensityCommit: (Float) -> Unit
) {
    val thumbImage = remember(thumbBitmap) {
        thumbBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("editor_tray_filters"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (editState.filterPreset != ImageFilterPreset.ORIGINAL) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Strength",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFB8C0D0)
                )
                Slider(
                    value = editState.filterIntensity,
                    onValueChange = onIntensityLive,
                    onValueChangeFinished = { onIntensityCommit(editState.filterIntensity) },
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    )
                )
                Text(
                    text = "${(editState.filterIntensity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.width(42.dp)
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            items(ImageFilterPreset.entries) { preset ->
                val selected = editState.filterPreset == preset
                val filterMatrix = remember(preset) {
                    ColorFilter.colorMatrix(ColorMatrix(ImageEditorEngine.presetMatrixValues(preset)))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectPreset(preset) }
                        .padding(2.dp)
                        .testTag("editor_filter_${preset.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF20242E))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp)
                            )
                    ) {
                        if (thumbImage != null) {
                            Image(
                                bitmap = thumbImage,
                                contentDescription = preset.label,
                                contentScale = ContentScale.Crop,
                                colorFilter = filterMatrix,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFFD0D6E2),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun AdjustToolTray(
    editState: ImageEditState,
    selectedParam: AdjustParam,
    onSelectParam: (AdjustParam) -> Unit,
    onValueLive: (AdjustParam, Float) -> Unit,
    onValueCommit: (AdjustParam, Float) -> Unit
) {
    val currentVal = selectedParam.read(editState)
    val displayInt = (currentVal * 100f).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("editor_tray_adjust"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Active parameter slider row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = selectedParam.label,
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFD0D6E2),
                modifier = Modifier.width(74.dp)
            )
            Slider(
                value = currentVal,
                onValueChange = { onValueLive(selectedParam, it) },
                onValueChangeFinished = { onValueCommit(selectedParam, selectedParam.read(editState)) },
                valueRange = selectedParam.minVal..selectedParam.maxVal,
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor_adjust_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                )
            )
            Text(
                text = if (displayInt > 0 && selectedParam.minVal < 0f) "+$displayInt" else "$displayInt",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (abs(currentVal) > 0.01f) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier.width(38.dp)
            )
            if (abs(currentVal) > 0.01f) {
                IconButton(
                    onClick = { onValueCommit(selectedParam, 0f) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Reset ${selectedParam.label}",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Parameter pills
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 14.dp)
        ) {
            items(AdjustParam.entries) { param ->
                val selected = param == selectedParam
                val isModified = abs(param.read(editState)) > 0.01f
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF1F232D),
                    border = if (isModified && !selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)) else null,
                    modifier = Modifier
                        .clickable { onSelectParam(param) }
                        .testTag("editor_adjust_${param.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = param.icon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD0D6E2),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = param.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD0D6E2),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DrawToolTray(
    activeTool: DrawToolType,
    activeColor: Color,
    brushWidthFraction: Float,
    hasStrokes: Boolean,
    onSelectTool: (DrawToolType) -> Unit,
    onSelectColor: (Color) -> Unit,
    onBrushSizeChange: (Float) -> Unit,
    onClearStrokes: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("editor_tray_draw"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Draw tools row with subtle right-edge fade hint when scrollable
        val drawRowState = rememberLazyListState()
        Box(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                state = drawRowState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 14.dp, end = 24.dp)
            ) {
                items(DrawToolType.entries) { tool ->
                    val selected = tool == activeTool
                    val icon = when (tool) {
                        DrawToolType.PEN -> Icons.Filled.Brush
                        DrawToolType.HIGHLIGHTER -> Icons.Filled.BorderColor
                        DrawToolType.ARROW -> Icons.AutoMirrored.Filled.TrendingFlat
                        DrawToolType.RECTANGLE -> Icons.Filled.CropSquare
                        DrawToolType.OVAL -> Icons.Filled.Circle
                        DrawToolType.PIXELATE -> Icons.Filled.BlurOn
                        DrawToolType.HEAL -> Icons.Filled.AutoFixHigh
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTool(tool) },
                        label = { Text(tool.label, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color(0xFF1F232D),
                            labelColor = Color(0xFFD0D6E2),
                            iconColor = Color(0xFFD0D6E2),
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        border = null,
                        modifier = Modifier.testTag("editor_draw_${tool.name.lowercase()}")
                    )
                }
            }
            if (drawRowState.canScrollForward) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(24.dp)
                        .height(40.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, Color(0xFF151820))
                            )
                        )
                )
            }
        }

        // Color swatches + Clear strokes
        if (activeTool != DrawToolType.PIXELATE && activeTool != DrawToolType.HEAL) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(EditorColorPalette) { color ->
                    ColorSwatchCircle(
                        color = color,
                        selected = color.toArgb() == activeColor.toArgb(),
                        onClick = { onSelectColor(color) }
                    )
                }
            }
        }

        // Brush size slider + clear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = when (activeTool) {
                    DrawToolType.PIXELATE -> "Block Size"
                    DrawToolType.HEAL -> "Heal Size"
                    else -> "Size"
                },
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFB8C0D0)
            )
            Slider(
                value = brushWidthFraction,
                onValueChange = onBrushSizeChange,
                valueRange = 0.005f..0.045f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                )
            )
            if (hasStrokes) {
                TextButton(onClick = onClearStrokes) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear", color = Color(0xFFFF6B6B), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun TextToolTray(
    selectedItem: TextOverlayItem?,
    onAddTextClick: () -> Unit,
    onEditSelectedText: (TextOverlayItem) -> Unit,
    onUpdateSelected: (TextOverlayItem) -> Unit,
    onDeleteSelected: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("editor_tray_text"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (selectedItem == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tap Add Text, then drag on image to position",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB8C0D0),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                FilledTonalButton(
                    onClick = onAddTextClick,
                    modifier = Modifier.testTag("editor_add_text_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Text")
                }
            }
        } else {
            // Action buttons row for active sticker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onAddTextClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { onEditSelectedText(selectedItem) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit", style = MaterialTheme.typography.labelMedium)
                }
                FilterChip(
                    selected = selectedItem.isBold,
                    onClick = { onUpdateSelected(selectedItem.copy(isBold = !selectedItem.isBold)) },
                    label = { Icon(Icons.Filled.FormatBold, contentDescription = "Bold", modifier = Modifier.size(16.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(0xFF1F232D),
                        labelColor = Color.White,
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    border = null
                )
                // Cycle background pill style
                val nextBg = when (selectedItem.backgroundStyle) {
                    TextBackgroundStyle.NONE -> TextBackgroundStyle.TRANSLUCENT
                    TextBackgroundStyle.TRANSLUCENT -> TextBackgroundStyle.SOLID
                    TextBackgroundStyle.SOLID -> TextBackgroundStyle.NONE
                }
                FilterChip(
                    selected = selectedItem.backgroundStyle != TextBackgroundStyle.NONE,
                    onClick = { onUpdateSelected(selectedItem.copy(backgroundStyle = nextBg)) },
                    label = { Text(selectedItem.backgroundStyle.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(0xFF1F232D),
                        labelColor = Color.White,
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    border = null
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = { onDeleteSelected(selectedItem.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete text", tint = Color(0xFFFF6B6B))
                }
            }

            // Color palette
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(EditorColorPalette) { color ->
                    ColorSwatchCircle(
                        color = color,
                        selected = color.toArgb() == selectedItem.colorArgb,
                        onClick = { onUpdateSelected(selectedItem.copy(colorArgb = color.toArgb())) }
                    )
                }
            }

            // Text size slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Size", style = MaterialTheme.typography.labelMedium, color = Color(0xFFB8C0D0))
                Slider(
                    value = selectedItem.sizeFraction,
                    onValueChange = { onUpdateSelected(selectedItem.copy(sizeFraction = it)) },
                    valueRange = 0.035f..0.14f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    )
                )
            }
        }
    }
}

@Composable
internal fun TextOverlayEditorDialog(
    initialText: String,
    isEditingExisting: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditingExisting) "Edit Text Label" else "Add Text Label") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Type caption or annotation...") },
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_text_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("editor_text_confirm")
            ) {
                Text(if (isEditingExisting) "Update" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImageExportOptionsDialog(
    originalWidth: Int,
    originalHeight: Int,
    editState: ImageEditState,
    isSvgSource: Boolean = false,
    canOverwriteOriginal: Boolean,
    isExporting: Boolean,
    onExport: (ImageExportOptions) -> Unit,
    onDismiss: () -> Unit
) {
    var format by remember(editState.hasTransparentBackground) {
        mutableStateOf(if (editState.hasTransparentBackground) ImageExportFormat.PNG else ImageExportFormat.JPEG)
    }
    var quality by remember { mutableStateOf(92f) }
    var scalePercent by remember { mutableStateOf(100) }
    var overwriteOriginal by remember { mutableStateOf(false) }

    val (outW, outH) = remember(originalWidth, originalHeight, editState, scalePercent, isSvgSource) {
        ImageEditorEngine.computeExportDimensions(originalWidth, originalHeight, editState, scalePercent, isSvgSource)
    }
    val hasTransformOrColor = editState.flipHorizontal || editState.flipVertical ||
        editState.rotationQuarterTurns % 4 != 0 ||
        kotlin.math.abs(editState.fineRotationDegrees) > 0.05f ||
        !editState.cropRect.isFull ||
        editState.filterPreset != ImageFilterPreset.ORIGINAL ||
        kotlin.math.abs(editState.exposure) > 0.005f ||
        kotlin.math.abs(editState.brightness) > 0.005f ||
        kotlin.math.abs(editState.contrast) > 0.005f ||
        kotlin.math.abs(editState.saturation) > 0.005f ||
        kotlin.math.abs(editState.warmth) > 0.005f
    val estimatedBytes = remember(outW, outH, editState, hasTransformOrColor) {
        com.example.core.image.BackgroundRemoverEngine.estimateExportWorkingSetBytes(
            width = outW,
            height = outH,
            hasBackgroundRemoval = editState.backgroundRemoval.enabled,
            hasBlurBackground = editState.backgroundRemoval.fillMode == com.example.core.image.BackgroundFillMode.BLUR_BG,
            hasTransform = hasTransformOrColor
        )
    }
    val exceedsMemoryBudget = remember(estimatedBytes) {
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        !com.example.core.image.BackgroundRemoverEngine.fitsInHeapBudget(
            estimatedBytes = estimatedBytes,
            maxHeapBytes = rt.maxMemory(),
            usedHeapBytes = used
        )
    }
    val showMemoryWarning = exceedsMemoryBudget

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        title = { Text("Save Edited Image", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Output Resolution: $outW × $outH px",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                // Format selection
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Format", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ImageExportFormat.entries.forEach { f ->
                            val selected = format == f
                            FilterChip(
                                selected = selected,
                                onClick = { format = f },
                                label = { Text(f.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    selectedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier.testTag("export_format_${f.name.lowercase()}")
                            )
                        }
                    }
                    if (editState.hasTransparentBackground) {
                        Text(
                            text = if (format == ImageExportFormat.JPEG) {
                                "JPEG does not support transparency (transparent areas will become white). Use PNG or WebP to keep transparency."
                            } else {
                                "${format.label} preserves your transparent cutout background."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (format == ImageExportFormat.JPEG) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Quality slider (for lossy formats)
                if (format != ImageExportFormat.PNG) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Quality", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${quality.roundToInt()}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Slider(
                            value = quality,
                            onValueChange = { quality = it },
                            valueRange = 50f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        )
                    }
                }

                // Resize presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Resize Scale", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(100, 75, 50, 25).forEach { pct ->
                            val selected = scalePercent == pct
                            FilterChip(
                                selected = selected,
                                onClick = { scalePercent = pct },
                                label = { Text("$pct%") },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    selectedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier.testTag("export_scale_$pct")
                            )
                        }
                    }
                }

                if (showMemoryWarning) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_memory_guard_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val estMb = (estimatedBytes / (1024L * 1024L)).coerceAtLeast(1L)
                            Text(
                                text = "High memory usage (~${estMb} MB estimated). Saving at a lower scale prevents OutOfMemoryError on this device.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(75, 50, 25).filter { it < scalePercent }.forEach { lower ->
                                    TextButton(
                                        onClick = { scalePercent = lower },
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                                        ),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier
                                            .height(34.dp)
                                            .testTag("export_guard_scale_$lower")
                                    ) {
                                        Text("Save at $lower%", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                if (canOverwriteOriginal) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Overwrite Original", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (overwriteOriginal) "Replaces the original image file" else "Saves a new _edited copy alongside original",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = overwriteOriginal,
                            onCheckedChange = { overwriteOriginal = it },
                            modifier = Modifier.testTag("export_overwrite_switch")
                        )
                    }
                }

                if (isExporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Rendering & saving high-resolution image...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onExport(
                        ImageExportOptions(
                            format = format,
                            quality = quality.roundToInt(),
                            scalePercent = scalePercent,
                            overwriteOriginal = overwriteOriginal && canOverwriteOriginal
                        )
                    )
                },
                enabled = !isExporting,
                modifier = Modifier.testTag("export_confirm_save")
            ) {
                Text(
                    when {
                        showMemoryWarning -> "Try anyway"
                        overwriteOriginal && canOverwriteOriginal -> "Overwrite"
                        else -> "Save Copy"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isExporting
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun CompactToolAction(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    iconRotation: Float = 0f,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) MaterialTheme.colorScheme.primary else Color.White,
            modifier = Modifier
                .size(22.dp)
                .rotate(iconRotation)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) MaterialTheme.colorScheme.primary else Color(0xFFB8C0D0)
        )
    }
}

@Composable
private fun ColorSwatchCircle(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "Selected color",
                tint = if (color == Color.White || color == Color(0xFFFFD60A)) Color.Black else Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
