package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.apps.AppIconOption

private enum class LauncherPreviewShape(val label: String) {
    SQUIRCLE("Squircle"),
    CIRCLE("Circle"),
    ROUNDED("Rounded")
}

private enum class LauncherPreviewBackdrop(val label: String) {
    DEFAULT("Auto"),
    DARK("OLED"),
    LIGHT("Light"),
    GRID("Alpha")
}

private fun LauncherPreviewShape.toComposeShape(large: Boolean): Shape = when (this) {
    LauncherPreviewShape.SQUIRCLE -> RoundedCornerShape(if (large) 22.dp else 18.dp)
    LauncherPreviewShape.CIRCLE -> CircleShape
    LauncherPreviewShape.ROUNDED -> RoundedCornerShape(if (large) 14.dp else 12.dp)
}

/**
 * Interactive App Icon Gallery & Live Home-Screen Preview inside Settings -> Appearance.
 * Allows users to inspect all curated icons across adaptive launcher shapes before applying.
 */
@Composable
fun AppIconPickerSection(
    activeIcon: AppIconOption,
    onApplyIcon: (AppIconOption) -> Unit,
    modifier: Modifier = Modifier
) {
    var previewedIcon by rememberSaveable { mutableStateOf(activeIcon) }
    var previewShape by rememberSaveable { mutableStateOf(LauncherPreviewShape.SQUIRCLE) }
    var previewBackdrop by rememberSaveable { mutableStateOf(LauncherPreviewBackdrop.DEFAULT) }

    LaunchedEffect(activeIcon) {
        previewedIcon = activeIcon
    }

    val isAlreadyActive = previewedIcon == activeIcon

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("app_icon_picker_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section Header + Shape Mask Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "App Icon",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Preview and switch your home screen launcher icon",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Live Home Screen Preview Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(previewedIcon.accentHex).copy(alpha = 0.20f),
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                            )
                        )
                    )
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Simulated Home Screen Launcher Icon + Label
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val iconShape = previewShape.toComposeShape(large = true)
                        val isCutout = previewedIcon == AppIconOption.BORDERLESS_CUTOUT
                        val backdropColor = when (previewBackdrop) {
                            LauncherPreviewBackdrop.DEFAULT -> Color.Transparent
                            LauncherPreviewBackdrop.DARK -> Color(0xFF0A0A0D)
                            LauncherPreviewBackdrop.LIGHT -> Color(0xFFF3F4F6)
                            LauncherPreviewBackdrop.GRID -> Color(0xFF2B2F3A)
                        }
                        val previewLabelColor = when (previewBackdrop) {
                            LauncherPreviewBackdrop.DARK, LauncherPreviewBackdrop.GRID -> Color.White
                            LauncherPreviewBackdrop.LIGHT -> Color(0xFF1F2937)
                            LauncherPreviewBackdrop.DEFAULT -> MaterialTheme.colorScheme.onSurface
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .then(
                                    if (previewBackdrop != LauncherPreviewBackdrop.DEFAULT) {
                                        Modifier
                                            .background(backdropColor)
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .then(
                                            if (isCutout) Modifier.clipToBounds()
                                            else Modifier
                                                .shadow(8.dp, iconShape, clip = false)
                                                .clip(iconShape)
                                                .border(
                                                    width = 1.dp,
                                                    color = Color.White.copy(alpha = 0.24f),
                                                    shape = iconShape
                                                )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (previewBackdrop == LauncherPreviewBackdrop.GRID) {
                                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                            val tile = 8.dp.toPx()
                                            val cols = (size.width / tile).toInt() + 1
                                            val rows = (size.height / tile).toInt() + 1
                                            for (r in 0 until rows) {
                                                for (c in 0 until cols) {
                                                    drawRect(
                                                        color = if ((r + c) % 2 == 0) Color(0xFF3E4452) else Color(0xFF252932),
                                                        topLeft = androidx.compose.ui.geometry.Offset(c * tile, r * tile),
                                                        size = androidx.compose.ui.geometry.Size(tile, tile)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Image(
                                        painter = painterResource(id = previewedIcon.previewDrawableRes),
                                        contentDescription = "${previewedIcon.label} preview",
                                        contentScale = if (isCutout) ContentScale.Fit else ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Text(
                                    text = "OpenFile",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = previewLabelColor
                                )
                            }
                        }
                    }

                    // Preview Details & Apply Action
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = previewedIcon.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isAlreadyActive) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "Active",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = previewedIcon.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        // Preview Mask Shape Chips
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LauncherPreviewShape.entries.forEach { shapeOpt ->
                                val isSel = previewShape == shapeOpt
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSel) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { previewShape = shapeOpt }
                                        .testTag("icon_shape_chip_${shapeOpt.name}")
                                ) {
                                    Text(
                                        text = shapeOpt.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSel) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        // Preview Backdrop Chips (to verify cutout transparency & contrast)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            LauncherPreviewBackdrop.entries.forEach { bgOpt ->
                                val isSel = previewBackdrop == bgOpt
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSel) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { previewBackdrop = bgOpt }
                                        .testTag("icon_backdrop_chip_${bgOpt.name}")
                                ) {
                                    Text(
                                        text = bgOpt.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSel) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Button(
                            onClick = { onApplyIcon(previewedIcon) },
                            enabled = !isAlreadyActive,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("apply_app_icon_button")
                        ) {
                            Icon(
                                imageVector = if (isAlreadyActive) Icons.Filled.CheckCircle else Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAlreadyActive) "Currently Applied" else "Apply App Icon",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Responsive Visual Grid of All Curated Icons
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 520.dp) 4 else 3
            val rows = AppIconOption.entries.chunked(columns)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { option ->
                            AppIconGridTile(
                                option = option,
                                isPreviewed = previewedIcon == option,
                                isActive = activeIcon == option,
                                shape = previewShape.toComposeShape(large = false),
                                onClick = { previewedIcon = option },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("app_icon_tile_${option.name}")
                            )
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Text(
            text = "Tap any icon to preview it above, then press Apply App Icon. Note: stock launchers (such as One UI) may still apply their own mask/fill over transparent icons.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun AppIconGridTile(
    option: AppIconOption,
    isPreviewed: Boolean,
    isActive: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = when {
            isPreviewed -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            isActive -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        label = "icon_tile_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isPreviewed -> MaterialTheme.colorScheme.primary
            isActive -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        },
        label = "icon_tile_border"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(width = if (isPreviewed) 1.75.dp else 1.dp, color = borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            if (isActive) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(18.dp)
                        .align(Alignment.TopEnd)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Active icon",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val isTileCutout = option == AppIconOption.BORDERLESS_CUTOUT
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .then(
                            if (isTileCutout) Modifier
                            else Modifier
                                .shadow(4.dp, shape, clip = false)
                                .clip(shape)
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.22f),
                                    shape = shape
                                )
                        )
                ) {
                    Image(
                        painter = painterResource(id = option.previewDrawableRes),
                        contentDescription = option.label,
                        contentScale = if (isTileCutout) ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isPreviewed || isActive) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 14.sp
                )

                if (option.badge != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = option.badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }
    }
}
