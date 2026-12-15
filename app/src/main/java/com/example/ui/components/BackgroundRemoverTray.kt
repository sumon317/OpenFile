package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.image.BackgroundFillMode
import com.example.core.image.BackgroundRemovalConfig
import com.example.core.image.BackgroundRemovalMode
import com.example.core.image.MaskBrushMode
import kotlin.math.roundToInt

private val BackdropReplacementColors: List<Color> = listOf(
    Color(0xFFFFFFFF),
    Color(0xFF101218),
    Color(0xFFECEFF4),
    Color(0xFFDBEAFE),
    Color(0xFFD1FAE5),
    Color(0xFFFEF3C7),
    Color(0xFFFFE4E6),
    Color(0xFF4F46E5),
    Color(0xFF0EA5E9),
    Color(0xFF10B981)
)

@Composable
internal fun CutoutToolTray(
    config: BackgroundRemovalConfig,
    isSegmenting: Boolean,
    activeEngineLabel: String?,
    errorMessage: String?,
    onRunRemoval: (BackgroundRemovalMode) -> Unit,
    onUpdateConfigLive: (BackgroundRemovalConfig) -> Unit,
    onUpdateConfigCommit: (BackgroundRemovalConfig) -> Unit,
    onRestoreBackground: () -> Unit,
    maskBrushMode: MaskBrushMode = MaskBrushMode.NONE,
    maskBrushSize: Float = 0.06f,
    canUndoMaskBrush: Boolean = false,
    onSelectMaskBrush: (MaskBrushMode) -> Unit = {},
    onMaskBrushSizeChange: (Float) -> Unit = {},
    onUndoMaskBrush: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("editor_tray_cutout"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row 1: Segmentation Mode chips + Engine indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BackgroundRemovalMode.entries.forEach { mode ->
                val selected = config.mode == mode
                val icon = when (mode) {
                    BackgroundRemovalMode.AUTO_SUBJECT -> Icons.Filled.AutoAwesome
                    BackgroundRemovalMode.PORTRAIT -> Icons.Filled.Person
                    BackgroundRemovalMode.SMART_COLOR -> Icons.Filled.Wallpaper
                }
                FilterChip(
                    selected = selected,
                    onClick = {
                        if (config.enabled) {
                            onRunRemoval(mode)
                        } else {
                            onUpdateConfigCommit(config.copy(mode = mode))
                        }
                    },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(0xFF1F232D),
                        labelColor = Color(0xFFD0D6E2),
                        iconColor = Color(0xFFD0D6E2),
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    border = null,
                    modifier = Modifier.testTag("editor_bg_mode_${mode.name.lowercase()}")
                )
            }
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFFF8A80),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        if (!config.enabled) {
            // Primary one-tap CTA before cutout is active
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when (config.mode) {
                        BackgroundRemovalMode.AUTO_SUBJECT -> "Isolate any subject on-device"
                        BackgroundRemovalMode.PORTRAIT -> "Offline AI person & portrait cutout"
                        BackgroundRemovalMode.SMART_COLOR -> "Remove solid or studio backdrops"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB8C0D0),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(10.dp))
                OutlinedButton(
                    onClick = { onSelectMaskBrush(MaskBrushMode.ERASE) },
                    enabled = !isSegmenting,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("editor_bg_manual_erase_start")
                ) {
                    Icon(Icons.Filled.AutoFixNormal, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Manual", style = MaterialTheme.typography.labelSmall)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = { onRunRemoval(config.mode) },
                    enabled = !isSegmenting,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("editor_remove_bg_button")
                ) {
                    if (isSegmenting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Removing...")
                    } else {
                        Icon(Icons.Filled.LayersClear, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remove BG")
                    }
                }
            }
        } else {
            // Active cutout controls: Backdrop style selector (Transparent, Blur BG, Solid Colors)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    val selected = config.fillMode == BackgroundFillMode.TRANSPARENT
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdateConfigCommit(config.copy(fillMode = BackgroundFillMode.TRANSPARENT)) },
                        label = { Text("PNG Clear", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Filled.GridOn, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color(0xFF1F232D),
                            labelColor = Color.White,
                            iconColor = Color.White,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        border = null,
                        modifier = Modifier.testTag("editor_bg_fill_transparent")
                    )
                }
                item {
                    val selected = config.fillMode == BackgroundFillMode.BLUR_BG
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdateConfigCommit(config.copy(fillMode = BackgroundFillMode.BLUR_BG)) },
                        label = { Text("Blur BG", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Filled.BlurOn, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color(0xFF1F232D),
                            labelColor = Color.White,
                            iconColor = Color.White,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        border = null,
                        modifier = Modifier.testTag("editor_bg_fill_blur")
                    )
                }
                items(BackdropReplacementColors) { swatch ->
                    val selected = config.fillMode == BackgroundFillMode.SOLID_COLOR &&
                        config.fillColorArgb == swatch.toArgb()
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                                shape = CircleShape
                            )
                            .clickable {
                                onUpdateConfigCommit(
                                    config.copy(
                                        fillMode = BackgroundFillMode.SOLID_COLOR,
                                        fillColorArgb = swatch.toArgb()
                                    )
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Selected backdrop color",
                                tint = if (swatch == Color(0xFF101218) || swatch == Color(0xFF4F46E5)) Color.White else Color.Black,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            // Precision refinement slider row (Cutoff + Edge Softness or Blur Radius)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Edge",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFB8C0D0),
                    modifier = Modifier.width(36.dp)
                )
                Slider(
                    value = config.threshold,
                    onValueChange = { onUpdateConfigLive(config.copy(threshold = it)) },
                    onValueChangeFinished = { onUpdateConfigCommit(config) },
                    valueRange = 0.12f..0.88f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_bg_threshold_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    )
                )
                if (config.fillMode == BackgroundFillMode.BLUR_BG) {
                    Text(
                        text = "Blur",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB8C0D0),
                        modifier = Modifier.width(30.dp)
                    )
                    Slider(
                        value = config.blurRadius.toFloat(),
                        onValueChange = { onUpdateConfigLive(config.copy(blurRadius = it.roundToInt())) },
                        onValueChangeFinished = { onUpdateConfigCommit(config) },
                        valueRange = 4f..28f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.secondary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        )
                    )
                } else {
                    Text(
                        text = "Soft",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB8C0D0),
                        modifier = Modifier.width(30.dp)
                    )
                    Slider(
                        value = config.feather,
                        onValueChange = { onUpdateConfigLive(config.copy(feather = it)) },
                        onValueChangeFinished = { onUpdateConfigCommit(config) },
                        valueRange = 0f..0.32f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.secondary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        )
                    )
                }
            }

            // Manual Brush Refinement Strip: Erase (remove parts) & Restore (bring back cut parts)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = maskBrushMode == MaskBrushMode.ERASE,
                    onClick = {
                        onSelectMaskBrush(if (maskBrushMode == MaskBrushMode.ERASE) MaskBrushMode.NONE else MaskBrushMode.ERASE)
                    },
                    label = { Text("Erase", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Filled.AutoFixNormal, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(0xFF1F232D),
                        labelColor = Color.White,
                        iconColor = Color(0xFFFF8A80),
                        selectedContainerColor = Color(0xFFD32F2F),
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White
                    ),
                    border = null,
                    modifier = Modifier.testTag("editor_bg_brush_erase")
                )
                FilterChip(
                    selected = maskBrushMode == MaskBrushMode.RESTORE,
                    onClick = {
                        onSelectMaskBrush(if (maskBrushMode == MaskBrushMode.RESTORE) MaskBrushMode.NONE else MaskBrushMode.RESTORE)
                    },
                    label = { Text("Restore", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Filled.Brush, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(0xFF1F232D),
                        labelColor = Color.White,
                        iconColor = Color(0xFF81C784),
                        selectedContainerColor = Color(0xFF2E7D32),
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White
                    ),
                    border = null,
                    modifier = Modifier.testTag("editor_bg_brush_restore")
                )
                if (maskBrushMode != MaskBrushMode.NONE) {
                    Slider(
                        value = maskBrushSize,
                        onValueChange = onMaskBrushSizeChange,
                        valueRange = 0.02f..0.18f,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_bg_brush_size_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = if (maskBrushMode == MaskBrushMode.ERASE) Color(0xFFEF5350) else Color(0xFF66BB6A),
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        )
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                if (canUndoMaskBrush) {
                    OutlinedButton(
                        onClick = onUndoMaskBrush,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("editor_bg_brush_undo")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo brush stroke", modifier = Modifier.size(15.dp))
                    }
                }
            }

            // Action strip: Engine badge + Invert + Re-detect + Restore BG
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!activeEngineLabel.isNullOrBlank()) {
                    Surface(
                        color = Color(0xFF1F232D),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = if (isSegmenting) "Updating..." else activeEngineLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                FilterChip(
                    selected = config.invertMask,
                    onClick = { onUpdateConfigCommit(config.copy(invertMask = !config.invertMask)) },
                    label = { Text("Invert", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Filled.InvertColors, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(0xFF1F232D),
                        labelColor = Color.White,
                        iconColor = Color.White,
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    border = null,
                    modifier = Modifier.testTag("editor_bg_invert")
                )
                OutlinedButton(
                    onClick = { onRunRemoval(config.mode) },
                    enabled = !isSegmenting,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    if (isSegmenting) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    }
                }
                OutlinedButton(
                    onClick = onRestoreBackground,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("editor_bg_restore")
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Restore", color = Color(0xFFFF8A80), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
