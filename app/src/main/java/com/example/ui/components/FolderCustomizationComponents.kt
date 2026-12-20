package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.datastore.FolderCollageStyle
import com.example.core.datastore.FolderCustomization
import com.example.core.media.FolderCollageCache
import com.example.core.media.FolderCollageSummary
import com.example.core.media.FolderCollageTile
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.ui.theme.FolderAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class FolderColorSwatch(
    val name: String,
    val colorHex: Long?,
    val displayColor: Color
)

data class FolderIconChoice(
    val key: String?,
    val label: String,
    val icon: ImageVector
)

object FolderCustomizationCatalog {
    val colorSwatches: List<FolderColorSwatch> = listOf(
        FolderColorSwatch("Default", null, FolderAmber),
        FolderColorSwatch("Terracotta", 0xFFB85A17, Color(0xFFB85A17)),
        FolderColorSwatch("Slate", 0xFF94A3B8, Color(0xFF94A3B8)),
        FolderColorSwatch("Ocean", 0xFF2563EB, Color(0xFF2563EB)),
        FolderColorSwatch("Emerald", 0xFF10B981, Color(0xFF10B981)),
        FolderColorSwatch("Violet", 0xFF7C3AED, Color(0xFF7C3AED)),
        FolderColorSwatch("Rose", 0xFFEC4899, Color(0xFFEC4899)),
        FolderColorSwatch("Crimson", 0xFFDC2626, Color(0xFFDC2626)),
        FolderColorSwatch("Teal", 0xFF0D9488, Color(0xFF0D9488)),
        FolderColorSwatch("Gold", 0xFFD97706, Color(0xFFD97706)),
        FolderColorSwatch("Indigo", 0xFF4F46E5, Color(0xFF4F46E5)),
        FolderColorSwatch("Charcoal", 0xFF475569, Color(0xFF475569))
    )

    val iconChoices: List<FolderIconChoice> = listOf(
        FolderIconChoice(null, "Default", Icons.Filled.Folder),
        FolderIconChoice("star", "Star", Icons.Filled.Star),
        FolderIconChoice("favorite", "Heart", Icons.Filled.Favorite),
        FolderIconChoice("camera", "Photos", Icons.Filled.CameraAlt),
        FolderIconChoice("movie", "Videos", Icons.Filled.Movie),
        FolderIconChoice("music", "Music", Icons.Filled.MusicNote),
        FolderIconChoice("work", "Work", Icons.Filled.Work),
        FolderIconChoice("code", "Code", Icons.Filled.Code),
        FolderIconChoice("download", "Downloads", Icons.Filled.Download),
        FolderIconChoice("archive", "Archive", Icons.Filled.FolderZip),
        FolderIconChoice("docs", "Docs", Icons.Filled.Description),
        FolderIconChoice("lock", "Private", Icons.Filled.Lock),
        FolderIconChoice("games", "Games", Icons.Filled.SportsEsports),
        FolderIconChoice("travel", "Travel", Icons.Filled.Public),
        FolderIconChoice("cloud", "Cloud", Icons.Filled.Cloud),
        FolderIconChoice("bookmark", "Saved", Icons.Filled.Bookmark)
    )

    fun resolveColor(customization: FolderCustomization?): Color =
        customization?.colorHex?.let { Color(it.toInt()) } ?: FolderAmber

    fun resolveIcon(iconKey: String?): ImageVector =
        iconChoices.firstOrNull { it.key == iconKey }?.icon ?: Icons.Filled.Folder
}

/**
 * Renders a folder grid card visual according to the user's chosen FolderCollageStyle
 * (Scrapbook Polaroid Folder, Clean Grid, or Peeking Pocket) and per-folder customization.
 */
@Composable
fun StyledFolderCollageView(
    style: FolderCollageStyle,
    tiles: List<FolderCollageTile>,
    folderName: String,
    customization: FolderCustomization?,
    modifier: Modifier = Modifier
) {
    val folderColor = FolderCustomizationCatalog.resolveColor(customization)
    val customIconKey = customization?.iconKey
    val customIcon = FolderCustomizationCatalog.resolveIcon(customIconKey)

    when (style) {
        FolderCollageStyle.POLAROID_FOLDER -> {
            PolaroidFolderCollage(
                tiles = tiles,
                folderColor = folderColor,
                customIconKey = customIconKey,
                customIcon = customIcon,
                contentDescription = folderName,
                modifier = modifier
            )
        }
        FolderCollageStyle.PEEKING_FOLDER -> {
            PeekingFolderCollage(
                tiles = tiles,
                folderColor = folderColor,
                customIconKey = customIconKey,
                customIcon = customIcon,
                contentDescription = folderName,
                modifier = modifier
            )
        }
        FolderCollageStyle.GRID -> {
            Box(
                modifier = modifier
                    .background(folderColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                if (tiles.isNotEmpty()) {
                    FolderCollageGrid(
                        tiles = tiles,
                        contentDescription = folderName,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(5.dp)
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        Icon(
                            imageVector = customIcon,
                            contentDescription = null,
                            tint = folderColor,
                            modifier = Modifier
                                .padding(4.dp)
                                .size(15.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = folderName,
                            tint = folderColor,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        )
                        if (!customIconKey.isNullOrBlank()) {
                            Icon(
                                imageVector = customIcon,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier
                                    .size(28.dp)
                                    .offset(y = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Issue #11 Scrapbook / Polaroid Folder style:
 * Layered folder silhouette (back tab + subtle paper lip + front body with shoulder notch)
 * with up to 4 tilted white-bordered photo prints pinned on the front.
 */
@Composable
private fun PolaroidFolderCollage(
    tiles: List<FolderCollageTile>,
    folderColor: Color,
    customIconKey: String?,
    customIcon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(horizontal = 6.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        FolderSilhouetteCanvas(
            folderColor = folderColor,
            showPaperSheet = tiles.isNotEmpty(),
            modifier = Modifier.fillMaxSize()
        )

        if (tiles.isEmpty()) {
            // Empty folder: show clean emblem or full folder silhouette
            if (!customIconKey.isNullOrBlank()) {
                Icon(
                    imageVector = customIcon,
                    contentDescription = contentDescription,
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier
                        .size(34.dp)
                        .offset(y = 8.dp)
                )
            }
        } else {
            val items = tiles.take(4)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 7.dp, end = 7.dp, top = 22.dp, bottom = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                when (items.size) {
                    1 -> {
                        PolaroidTileCard(
                            tile = items[0],
                            contentDescription = contentDescription,
                            rotationDeg = -3.2f,
                            modifier = Modifier
                                .fillMaxWidth(0.74f)
                                .fillMaxHeight(0.84f)
                        )
                    }
                    2 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PolaroidTileCard(
                                tile = items[0],
                                contentDescription = contentDescription,
                                rotationDeg = -4.2f,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(0.82f)
                            )
                            PolaroidTileCard(
                                tile = items[1],
                                contentDescription = contentDescription,
                                rotationDeg = 3.5f,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(0.82f)
                            )
                        }
                    }
                    3 -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                PolaroidTileCard(
                                    tile = items[0],
                                    contentDescription = contentDescription,
                                    rotationDeg = -4.0f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                                PolaroidTileCard(
                                    tile = items[1],
                                    contentDescription = contentDescription,
                                    rotationDeg = 3.2f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                PolaroidTileCard(
                                    tile = items[2],
                                    contentDescription = contentDescription,
                                    rotationDeg = -2.2f,
                                    modifier = Modifier
                                        .fillMaxWidth(0.56f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                PolaroidTileCard(
                                    tile = items[0],
                                    contentDescription = contentDescription,
                                    rotationDeg = -4.5f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                                PolaroidTileCard(
                                    tile = items[1],
                                    contentDescription = contentDescription,
                                    rotationDeg = 2.8f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                PolaroidTileCard(
                                    tile = items[2],
                                    contentDescription = contentDescription,
                                    rotationDeg = 2.6f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                                PolaroidTileCard(
                                    tile = items[3],
                                    contentDescription = contentDescription,
                                    rotationDeg = -3.4f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                }
            }

            if (!customIconKey.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = folderColor,
                    border = BorderStroke(1.5.dp, Color.White),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                ) {
                    Icon(
                        imageVector = customIcon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .padding(3.dp)
                            .size(13.dp)
                    )
                }
            }
        }
    }
}

/**
 * Peeking Pocket Folder style:
 * Photos fanned out and peeking from inside the top pocket of the folder sleeve.
 */
@Composable
private fun PeekingFolderCollage(
    tiles: List<FolderCollageTile>,
    folderColor: Color,
    customIconKey: String?,
    customIcon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val backColor = lerp(folderColor, Color.Black, 0.24f)
    val frontTop = lerp(folderColor, Color.White, 0.08f)
    val frontBottom = lerp(folderColor, Color.Black, 0.14f)

    Box(
        modifier = modifier.padding(horizontal = 6.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        // Layer 1: Back folder tab & wall
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = w * 0.06f
            val tabW = w * 0.44f
            val tabH = h * 0.14f
            val backPath = Path().apply {
                moveTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                lineTo(tabW - r, 0f)
                lineTo(tabW + w * 0.07f, tabH)
                lineTo(w - r, tabH)
                quadraticTo(w, tabH, w, tabH + r)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                close()
            }
            drawPath(backPath, color = backColor)
        }

        // Layer 2: Fanned photos peeking out of the folder sleeve
        val items = tiles.take(3)
        if (items.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.66f)
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp, start = 8.dp, end = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                when (items.size) {
                    1 -> {
                        PolaroidTileCard(
                            tile = items[0],
                            contentDescription = contentDescription,
                            rotationDeg = -4f,
                            modifier = Modifier
                                .fillMaxWidth(0.58f)
                                .fillMaxHeight(0.88f)
                        )
                    }
                    2 -> {
                        PolaroidTileCard(
                            tile = items[0],
                            contentDescription = contentDescription,
                            rotationDeg = -10f,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = 6.dp)
                                .fillMaxWidth(0.52f)
                                .fillMaxHeight(0.86f)
                        )
                        PolaroidTileCard(
                            tile = items[1],
                            contentDescription = contentDescription,
                            rotationDeg = 9f,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .offset(x = (-6).dp)
                                .fillMaxWidth(0.52f)
                                .fillMaxHeight(0.86f)
                        )
                    }
                    else -> {
                        PolaroidTileCard(
                            tile = items[0],
                            contentDescription = contentDescription,
                            rotationDeg = -12f,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxWidth(0.46f)
                                .fillMaxHeight(0.82f)
                        )
                        PolaroidTileCard(
                            tile = items[2],
                            contentDescription = contentDescription,
                            rotationDeg = 12f,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxWidth(0.46f)
                                .fillMaxHeight(0.82f)
                        )
                        PolaroidTileCard(
                            tile = items[1],
                            contentDescription = contentDescription,
                            rotationDeg = 0f,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(0.48f)
                                .fillMaxHeight(0.86f)
                        )
                    }
                }
            }
        }

        // Layer 3: Front sleeve pocket covering the lower 54% of the folder
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val pocketTop = if (items.isEmpty()) h * 0.22f else h * 0.46f
            val r = w * 0.06f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(frontTop, frontBottom),
                    startY = pocketTop,
                    endY = h
                ),
                topLeft = Offset(0f, pocketTop),
                size = Size(w, h - pocketTop),
                cornerRadius = CornerRadius(r, r)
            )
            // Crisp top highlight rim on front sleeve
            drawLine(
                color = Color.White.copy(alpha = 0.28f),
                start = Offset(r, pocketTop + 1.5f),
                end = Offset(w - r, pocketTop + 1.5f),
                strokeWidth = 2f
            )
        }

        // Optional custom icon centered on front pocket
        if (!customIconKey.isNullOrBlank()) {
            Icon(
                imageVector = customIcon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .size(24.dp)
            )
        }
    }
}

/**
 * Draws the layered classic folder silhouette (back flap + optional white paper sheet + front body
 * with diagonal shoulder cutout & subtle bottom depth rim).
 */
@Composable
private fun FolderSilhouetteCanvas(
    folderColor: Color,
    showPaperSheet: Boolean,
    modifier: Modifier = Modifier
) {
    val backFlapColor = lerp(folderColor, Color.Black, 0.22f)
    val frontTopColor = lerp(folderColor, Color.White, 0.06f)
    val frontBottomColor = lerp(folderColor, Color.Black, 0.14f)
    val bottomEdgeColor = lerp(folderColor, Color.Black, 0.30f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val r = w * 0.055f
        val tabW = w * 0.44f
        val tabH = h * 0.13f

        // 1. Back folder flap
        val backPath = Path().apply {
            moveTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            lineTo(tabW - r * 0.5f, 0f)
            lineTo(tabW + w * 0.07f, tabH)
            lineTo(w - r, tabH)
            quadraticTo(w, tabH, w, tabH + r)
            lineTo(w, h - r)
            quadraticTo(w, h, w - r, h)
            lineTo(r, h)
            quadraticTo(0f, h, 0f, h - r)
            close()
        }
        drawPath(backPath, color = backFlapColor)

        // 2. Subtle light paper sheet peeking out behind the front flap (like image_a2511b)
        if (showPaperSheet) {
            val paperTop = tabH * 0.52f
            drawRoundRect(
                color = Color(0xFFF3F4F6).copy(alpha = 0.90f),
                topLeft = Offset(w * 0.05f, paperTop),
                size = Size(w * 0.90f, h * 0.32f),
                cornerRadius = CornerRadius(r * 0.5f, r * 0.5f)
            )
        }

        // 3. Front folder body with angled shoulder cutout
        val frontLowY = h * 0.23f
        val frontHighY = h * 0.17f
        val notchStartX = w * 0.36f
        val notchEndX = w * 0.45f
        val frontPath = Path().apply {
            moveTo(0f, frontLowY + r * 0.5f)
            quadraticTo(0f, frontLowY, r * 0.5f, frontLowY)
            lineTo(notchStartX, frontLowY)
            lineTo(notchEndX, frontHighY)
            lineTo(w - r * 0.6f, frontHighY)
            quadraticTo(w, frontHighY, w, frontHighY + r * 0.6f)
            lineTo(w, h - r)
            quadraticTo(w, h, w - r, h)
            lineTo(r, h)
            quadraticTo(0f, h, 0f, h - r)
            close()
        }
        drawPath(
            path = frontPath,
            brush = Brush.verticalGradient(
                colors = listOf(frontTopColor, frontBottomColor),
                startY = frontHighY,
                endY = h
            )
        )

        // 4. Subtle bottom depth rim
        drawRoundRect(
            color = bottomEdgeColor.copy(alpha = 0.45f),
            topLeft = Offset(r * 0.4f, h - 3.dp.toPx()),
            size = Size(w - r * 0.8f, 3.dp.toPx()),
            cornerRadius = CornerRadius(r, r)
        )
    }
}

/**
 * Single tilted white-bordered photo/icon print used inside PolaroidFolderCollage & PeekingFolderCollage.
 */
@Composable
private fun PolaroidTileCard(
    tile: FolderCollageTile,
    contentDescription: String,
    rotationDeg: Float,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.rotate(rotationDeg),
        shape = RoundedCornerShape(3.dp),
        color = Color.White,
        border = BorderStroke(1.8.dp, Color.White),
        shadowElevation = 3.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(1.5.dp)
                .clip(RoundedCornerShape(2.dp)),
            contentAlignment = Alignment.Center
        ) {
            when (tile) {
                is FolderCollageTile.Thumbnail -> {
                    Image(
                        bitmap = tile.bitmap,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                is FolderCollageTile.Subfolder -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(FolderAmber.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = tile.name,
                            tint = FolderAmber,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                        )
                    }
                }
                is FolderCollageTile.FileIcon -> {
                    val ext = tile.extension.lowercase()
                    val (icon, tint) = when {
                        ext == "apk" -> Icons.Filled.Android to Color(0xFF4CAF50)
                        ext in FileCategory.ARCHIVES.extensions -> Icons.Filled.FolderZip to Color(0xFFFF9800)
                        ext in FileCategory.AUDIO.extensions -> Icons.Filled.AudioFile to Color(0xFFAB47BC)
                        ext in FileCategory.VIDEOS.extensions -> Icons.Filled.PlayArrow to Color(0xFFEF5350)
                        ext in FileCategory.DOCUMENTS.extensions -> Icons.Filled.Description to Color(0xFF42A5F5)
                        else -> Icons.AutoMirrored.Filled.InsertDriveFile to Color(0xFF607D8B)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(tint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tile.displayName,
                            tint = tint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Miniature style preview card for Settings -> Folder Collage Style.
 */
@Composable
fun FolderStyleMiniPreview(
    style: FolderCollageStyle,
    modifier: Modifier = Modifier
) {
    val sampleColorHex: Long? = when (style) {
        FolderCollageStyle.POLAROID_FOLDER -> 0xFFB85A17L
        FolderCollageStyle.GRID -> null
        FolderCollageStyle.PEEKING_FOLDER -> 0xFF64748BL
    }
    val demoTiles = remember {
        listOf(
            FolderCollageTile.FileIcon("jpg", "Photo 1"),
            FolderCollageTile.FileIcon("mp4", "Video 1"),
            FolderCollageTile.FileIcon("mp3", "Audio 1"),
            FolderCollageTile.Subfolder("Sub")
        )
    }
    StyledFolderCollageView(
        style = style,
        tiles = demoTiles,
        folderName = style.label,
        customization = sampleColorHex?.let { FolderCustomization(colorHex = it) },
        modifier = modifier
    )
}

/**
 * Bottom sheet ("Customize Folder") opened from any folder's 3-dot menu.
 * Lets users pick custom folder color, custom folder icon, and up to 4 cover photos
 * (from inside the folder or picked from anywhere on the device) with a live preview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizeFolderBottomSheet(
    folder: FileReference,
    collageStyle: FolderCollageStyle,
    currentCustomization: FolderCustomization?,
    onDismiss: () -> Unit,
    onSave: (FolderCustomization?) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedColorHex by remember(folder.uriOrPath, currentCustomization) {
        mutableStateOf(currentCustomization?.colorHex)
    }
    var selectedIconKey by remember(folder.uriOrPath, currentCustomization) {
        mutableStateOf(currentCustomization?.iconKey)
    }
    val selectedPhotoPaths = remember(folder.uriOrPath, currentCustomization) {
        mutableStateListOf<String>().apply {
            addAll(currentCustomization?.customPhotoPaths.orEmpty().take(4))
        }
    }

    var folderMediaFiles by remember(folder.uriOrPath) { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(folder.uriOrPath) {
        folderMediaFiles = withContext(Dispatchers.IO) {
            FolderCollageCache.listSelectableMediaInFolder(folder.uriOrPath, maxItems = 60)
        }
    }

    // Live preview collage summary updated whenever selectedPhotoPaths changes
    val previewPhotosKey = selectedPhotoPaths.toList()
    var previewSummary by remember(folder.uriOrPath, previewPhotosKey) {
        mutableStateOf<FolderCollageSummary?>(null)
    }
    LaunchedEffect(folder.uriOrPath, previewPhotosKey) {
        previewSummary = withContext(Dispatchers.IO) {
            FolderCollageCache.loadSummary(
                context = context,
                folder = folder,
                showHiddenFiles = false,
                targetPx = 160,
                customPhotoPaths = previewPhotosKey
            )
        }
    }

    // Device gallery photo picker (allows pinning any device photos even on non-photo/empty folders)
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val cappedUris = uris.distinctBy { it.toString() }.take(4)
            for (uri in cappedUris) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            val uriStrings = cappedUris.map { it.toString() }
            selectedPhotoPaths.clear()
            selectedPhotoPaths.addAll(uriStrings)
        }
    }

    val draftCustomization = FolderCustomization(
        colorHex = selectedColorHex,
        iconKey = selectedIconKey,
        customPhotoPaths = selectedPhotoPaths.toList()
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Customize Folder",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = folder.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (draftCustomization.isCustomized) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            selectedColorHex = null
                            selectedIconKey = null
                            selectedPhotoPaths.clear()
                        },
                        label = { Text("Reset") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }

            // Live Preview Card
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(width = 148.dp, height = 124.dp)
                ) {
                    StyledFolderCollageView(
                        style = collageStyle,
                        tiles = previewSummary?.tiles.orEmpty(),
                        folderName = folder.displayName,
                        customization = draftCustomization.takeIf { it.isCustomized },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                    )
                }
            }

            // 1. Folder Color Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Folder Color",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(FolderCustomizationCatalog.colorSwatches) { swatch ->
                        val isSelected = selectedColorHex == swatch.colorHex
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable { selectedColorHex = swatch.colorHex }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(swatch.displayColor)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = swatch.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2. Folder Icon Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Folder Icon",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                val activeTint = FolderCustomizationCatalog.resolveColor(draftCustomization.takeIf { it.isCustomized })
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(FolderCustomizationCatalog.iconChoices) { choice ->
                        val isSelected = selectedIconKey == choice.key
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) activeTint.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) activeTint else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.clickable { selectedIconKey = choice.key }
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(56.dp)
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = choice.icon,
                                    contentDescription = choice.label,
                                    tint = if (isSelected) activeTint else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = choice.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // 3. Cover Photos Picker (up to 4)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Cover Photos (${selectedPhotoPaths.size}/4)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (selectedPhotoPaths.isNotEmpty()) {
                            FilterChip(
                                selected = false,
                                onClick = { selectedPhotoPaths.clear() },
                                label = { Text("Auto", fontSize = 11.sp) }
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = { galleryPickerLauncher.launch(arrayOf("image/*")) },
                            label = { Text("Pick Photos", fontSize = 11.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                    }
                }

                // Show currently pinned external photos if they aren't in folderMediaFiles
                val folderPathSet = remember(folderMediaFiles) { folderMediaFiles.map { it.absolutePath }.toSet() }
                val externalPinned = selectedPhotoPaths.filter { it !in folderPathSet }
                val allSelectablePaths = externalPinned + folderMediaFiles.map { it.absolutePath }

                if (allSelectablePaths.isEmpty()) {
                    Text(
                        text = "No photos inside this folder yet. Tap \"Pick Photos\" to pin up to 4 images from your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(allSelectablePaths, key = { it }) { itemPath ->
                            val orderIndex = selectedPhotoPaths.indexOf(itemPath)
                            val isSelected = orderIndex >= 0
                            val model: Any = if (itemPath.startsWith("content://")) Uri.parse(itemPath) else File(itemPath)
                            val request = remember(itemPath, context) {
                                ImageRequest.Builder(context)
                                    .data(model)
                                    .size(160, 160)
                                    .bitmapConfig(Bitmap.Config.RGB_565)
                                    .crossfade(false)
                                    .build()
                            }
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        if (isSelected) {
                                            selectedPhotoPaths.remove(itemPath)
                                        } else if (selectedPhotoPaths.size < 4) {
                                            selectedPhotoPaths.add(itemPath)
                                        }
                                    }
                            ) {
                                AsyncImage(
                                    model = request,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(20.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${orderIndex + 1}",
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(draftCustomization.takeIf { it.isCustomized })
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Changes")
                }
            }
        }
    }
}
