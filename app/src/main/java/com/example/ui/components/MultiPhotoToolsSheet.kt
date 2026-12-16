package com.example.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.automirrored.filled.BrandingWatermark
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.ViewComfy
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.image.CollagePhotoSource
import com.example.core.image.ImageExportFormat
import com.example.core.image.ImageFilterPreset
import com.example.core.image.MultiPhotoBatchEngine
import com.example.core.image.PdfMarginOption
import com.example.core.image.PdfOrientationOption
import com.example.core.image.PdfPageSizeOption
import com.example.core.image.PdfQualityOption
import com.example.core.image.PhotosToPdfOptions
import com.example.core.image.StitchDirection
import com.example.core.image.WatermarkPosition
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

private enum class ActiveMultiPhotoDialog {
    PDF,
    STITCH,
    CONTACT_SHEET,
    CONVERT_RESIZE,
    ROTATE,
    FILTER,
    WATERMARK
}

/**
 * Utility helper that returns true if a [FileReference] represents an image file.
 */
fun isPhotoFileReference(item: FileReference): Boolean {
    if (item.isDirectory) return false
    val ext = item.extension.lowercase()
    if (ext in FileCategory.IMAGES.extensions) return true
    return item.mimeType?.startsWith("image/", ignoreCase = true) == true
}

/**
 * Converts a [FileReference] list into [CollagePhotoSource] items ready for Collage or Batch engines.
 */
fun List<FileReference>.toCollagePhotoSources(): List<CollagePhotoSource> = mapIndexed { idx, ref ->
    val localFile = File(ref.uriOrPath).takeIf { it.exists() && it.isFile }
        ?: ref.metadata["localBackingPath"]?.let { File(it) }?.takeIf { it.exists() && it.isFile }
    CollagePhotoSource(
        id = "${ref.uriOrPath}_$idx",
        displayName = ref.displayName,
        localFile = localFile,
        contentUri = if (localFile == null && ref.uriOrPath.startsWith("content://")) Uri.parse(ref.uriOrPath) else null
    )
}

/**
 * Multi-Photo Studio Bottom Sheet shown when 2+ photos are selected.
 * Offers: Transform to PDF, Make Photo Collage (20 layouts), Stitch Long Image,
 * Contact Sheet, Batch Convert & Resize, Batch Rotate, Batch Filter, and Batch Watermark.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiPhotoToolsBottomSheet(
    selectedPhotos: List<FileReference>,
    outputDirectory: File? = null,
    onLaunchCollage: (List<FileReference>) -> Unit,
    onOperationSuccess: (createdFiles: List<File>, summary: String, openFirstImmediately: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var activeDialog by remember { mutableStateOf<ActiveMultiPhotoDialog?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf("") }
    var progressFraction by remember { mutableFloatStateOf(0f) }

    val photoSources = remember(selectedPhotos) { selectedPhotos.toCollagePhotoSources() }

    if (activeDialog == null) {
        ModalBottomSheet(
            onDismissRequest = { if (!isProcessing) onDismiss() },
            sheetState = sheetState,
            modifier = Modifier.testTag("multi_photo_tools_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Photo Studio Tools",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${selectedPhotos.size} photos selected • Choose a transformation",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Selected Photos Filmstrip Preview
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(selectedPhotos.take(12), key = { it.uriOrPath }) { ref ->
                        val localF = File(ref.uriOrPath)
                        AsyncImage(
                            model = if (localF.exists()) localF else ref.uriOrPath,
                            contentDescription = ref.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        )
                    }
                    if (selectedPhotos.size > 12) {
                        item {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+${selectedPhotos.size - 12}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                // Primary Featured Duo: Transform to PDF & Make Photo Collage
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PhotoStudioActionCard(
                        icon = Icons.Filled.PictureAsPdf,
                        title = "Convert to PDF",
                        subtitle = "Multi-page A4 / Letter",
                        accentColor = Color(0xFFE53935),
                        testTag = "photo_tool_to_pdf",
                        modifier = Modifier.weight(1f),
                        onClick = { activeDialog = ActiveMultiPhotoDialog.PDF }
                    )
                    PhotoStudioActionCard(
                        icon = Icons.Filled.GridView,
                        title = "Make Collage",
                        subtitle = "20 layouts & frames",
                        accentColor = Color(0xFF1E88E5),
                        testTag = "photo_tool_make_collage",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onLaunchCollage(selectedPhotos)
                        }
                    )
                }

                // Creative & Batch Tools Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PhotoStudioActionCard(
                        icon = Icons.Filled.ViewStream,
                        title = "Stitch Long Image",
                        subtitle = "Vertical or panorama",
                        accentColor = Color(0xFF00897B),
                        testTag = "photo_tool_stitch",
                        modifier = Modifier.weight(1f),
                        onClick = { activeDialog = ActiveMultiPhotoDialog.STITCH }
                    )
                    PhotoStudioActionCard(
                        icon = Icons.Filled.ViewComfy,
                        title = "Contact Sheet",
                        subtitle = "Labeled proof grid",
                        accentColor = Color(0xFF5E35B1),
                        testTag = "photo_tool_contact_sheet",
                        modifier = Modifier.weight(1f),
                        onClick = { activeDialog = ActiveMultiPhotoDialog.CONTACT_SHEET }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PhotoStudioActionCard(
                        icon = Icons.Filled.Transform,
                        title = "Convert & Resize",
                        subtitle = "JPG / PNG / WebP",
                        accentColor = Color(0xFFFB8C00),
                        testTag = "photo_tool_convert",
                        modifier = Modifier.weight(1f),
                        onClick = { activeDialog = ActiveMultiPhotoDialog.CONVERT_RESIZE }
                    )
                    PhotoStudioActionCard(
                        icon = Icons.AutoMirrored.Filled.RotateRight,
                        title = "Batch Rotate",
                        subtitle = "90° / 180° / 270°",
                        accentColor = Color(0xFF039BE5),
                        testTag = "photo_tool_rotate",
                        modifier = Modifier.weight(1f),
                        onClick = { activeDialog = ActiveMultiPhotoDialog.ROTATE }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PhotoStudioActionCard(
                        icon = Icons.Filled.AutoFixHigh,
                        title = "Batch Filter",
                        subtitle = "Uniform look & tone",
                        accentColor = Color(0xFF8E24AA),
                        testTag = "photo_tool_filter",
                        modifier = Modifier.weight(1f),
                        onClick = { activeDialog = ActiveMultiPhotoDialog.FILTER }
                    )
                    PhotoStudioActionCard(
                        icon = Icons.AutoMirrored.Filled.BrandingWatermark,
                        title = "Batch Watermark",
                        subtitle = "Stamp text or brand",
                        accentColor = Color(0xFF43A047),
                        testTag = "photo_tool_watermark",
                        modifier = Modifier.weight(1f),
                        onClick = { activeDialog = ActiveMultiPhotoDialog.WATERMARK }
                    )
                }
            }
        }
    }

    // --- Interactive Tool Configuration Dialogs ---

    when (activeDialog) {
        ActiveMultiPhotoDialog.PDF -> {
            var fileName by remember { mutableStateOf("Photos_${System.currentTimeMillis() / 1000}") }
            var pageSize by remember { mutableStateOf(PdfPageSizeOption.A4) }
            var orientation by remember { mutableStateOf(PdfOrientationOption.AUTO) }
            var margin by remember { mutableStateOf(PdfMarginOption.COMPACT) }
            var quality by remember { mutableStateOf(PdfQualityOption.HIGH) }

            AlertDialog(
                onDismissRequest = { if (!isProcessing) activeDialog = null },
                title = { Text("Transform ${selectedPhotos.size} Photos to PDF") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        OutlinedTextField(
                            value = fileName,
                            onValueChange = { fileName = it },
                            label = { Text("PDF File Name") },
                            singleLine = true,
                            enabled = !isProcessing,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Page Size", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PdfPageSizeOption.entries.forEach { opt ->
                                FilterChip(
                                    selected = pageSize == opt,
                                    onClick = { if (!isProcessing) pageSize = opt },
                                    label = { Text(opt.label) }
                                )
                            }
                        }
                        if (pageSize != PdfPageSizeOption.FIT_IMAGE) {
                            Text("Orientation", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PdfOrientationOption.entries.forEach { opt ->
                                    FilterChip(
                                        selected = orientation == opt,
                                        onClick = { if (!isProcessing) orientation = opt },
                                        label = { Text(opt.label) }
                                    )
                                }
                            }
                            Text("Margins", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PdfMarginOption.entries.forEach { opt ->
                                    FilterChip(
                                        selected = margin == opt,
                                        onClick = { if (!isProcessing) margin = opt },
                                        label = { Text(opt.label) }
                                    )
                                }
                            }
                        }
                        Text("Resolution", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PdfQualityOption.entries.forEach { opt ->
                                FilterChip(
                                    selected = quality == opt,
                                    onClick = { if (!isProcessing) quality = opt },
                                    label = { Text(opt.label) }
                                )
                            }
                        }
                        if (isProcessing) {
                            BatchProgressBlock(progressText, progressFraction)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isProcessing && fileName.isNotBlank(),
                        onClick = {
                            isProcessing = true
                            progressText = "Building PDF..."
                            progressFraction = 0f
                            scope.launch {
                                val res = MultiPhotoBatchEngine.exportPhotosToPdf(
                                    context = context,
                                    photos = photoSources,
                                    options = PhotosToPdfOptions(
                                        fileNameBase = fileName.trim(),
                                        pageSize = pageSize,
                                        orientation = orientation,
                                        margin = margin,
                                        quality = quality
                                    ),
                                    outputDir = outputDirectory,
                                    onProgress = { cur, tot ->
                                        progressText = "Rendering page $cur of $tot..."
                                        progressFraction = cur.toFloat() / tot.coerceAtLeast(1).toFloat()
                                    }
                                )
                                isProcessing = false
                                res.onSuccess { pdfFile ->
                                    activeDialog = null
                                    onOperationSuccess(listOf(pdfFile), "Saved PDF: ${pdfFile.name}", true)
                                }.onFailure { err ->
                                    Toast.makeText(context, "PDF failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.testTag("confirm_photos_to_pdf")
                    ) {
                        Text("Create PDF")
                    }
                },
                dismissButton = {
                    TextButton(enabled = !isProcessing, onClick = { activeDialog = null }) { Text("Cancel") }
                }
            )
        }

        ActiveMultiPhotoDialog.STITCH -> {
            var direction by remember { mutableStateOf(StitchDirection.VERTICAL) }
            var spacing by remember { mutableIntStateOf(8) }
            AlertDialog(
                onDismissRequest = { if (!isProcessing) activeDialog = null },
                title = { Text("Stitch ${selectedPhotos.size} Photos") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Direction", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StitchDirection.entries.forEach { dir ->
                                FilterChip(
                                    selected = direction == dir,
                                    onClick = { if (!isProcessing) direction = dir },
                                    label = { Text(dir.label) }
                                )
                            }
                        }
                        Text("Spacing: ${spacing}px", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = spacing.toFloat(),
                            onValueChange = { if (!isProcessing) spacing = it.roundToInt() },
                            valueRange = 0f..32f
                        )
                        if (isProcessing) BatchProgressBlock(progressText, progressFraction)
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isProcessing,
                        onClick = {
                            isProcessing = true
                            scope.launch {
                                val res = MultiPhotoBatchEngine.stitchPhotos(
                                    context = context,
                                    photos = photoSources,
                                    direction = direction,
                                    spacingPx = spacing,
                                    outputDir = outputDirectory,
                                    onProgress = { c, t ->
                                        progressText = "Stitching $c of $t..."
                                        progressFraction = c.toFloat() / t.coerceAtLeast(1).toFloat()
                                    }
                                )
                                isProcessing = false
                                res.onSuccess { out ->
                                    activeDialog = null
                                    onOperationSuccess(listOf(out), "Stitched image saved: ${out.name}", true)
                                }.onFailure { err ->
                                    Toast.makeText(context, "Stitch failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    ) { Text("Stitch") }
                },
                dismissButton = {
                    TextButton(enabled = !isProcessing, onClick = { activeDialog = null }) { Text("Cancel") }
                }
            )
        }

        ActiveMultiPhotoDialog.CONTACT_SHEET -> {
            var title by remember { mutableStateOf("Photo Contact Sheet") }
            var cols by remember { mutableIntStateOf(3) }
            AlertDialog(
                onDismissRequest = { if (!isProcessing) activeDialog = null },
                title = { Text("Create Contact Sheet") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Sheet Header Title") },
                            singleLine = true,
                            enabled = !isProcessing,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Columns", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2, 3, 4).forEach { c ->
                                FilterChip(
                                    selected = cols == c,
                                    onClick = { if (!isProcessing) cols = c },
                                    label = { Text("$c Columns") }
                                )
                            }
                        }
                        if (isProcessing) BatchProgressBlock(progressText, progressFraction)
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isProcessing,
                        onClick = {
                            isProcessing = true
                            scope.launch {
                                val res = MultiPhotoBatchEngine.exportContactSheet(
                                    context = context,
                                    photos = photoSources,
                                    columns = cols,
                                    title = title.ifBlank { "Photo Contact Sheet" },
                                    outputDir = outputDirectory,
                                    onProgress = { c, t ->
                                        progressText = "Laying out $c of $t..."
                                        progressFraction = c.toFloat() / t.coerceAtLeast(1).toFloat()
                                    }
                                )
                                isProcessing = false
                                res.onSuccess { out ->
                                    activeDialog = null
                                    onOperationSuccess(listOf(out), "Contact sheet saved: ${out.name}", true)
                                }.onFailure { err ->
                                    Toast.makeText(context, "Contact sheet failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    ) { Text("Generate") }
                },
                dismissButton = {
                    TextButton(enabled = !isProcessing, onClick = { activeDialog = null }) { Text("Cancel") }
                }
            )
        }

        ActiveMultiPhotoDialog.CONVERT_RESIZE -> {
            var format by remember { mutableStateOf(ImageExportFormat.JPEG) }
            var quality by remember { mutableIntStateOf(88) }
            var maxDim by remember { mutableStateOf<Int?>(null) }
            val resizeChoices = listOf(null to "Original", 2048 to "2048px", 1280 to "1280px", 800 to "800px")
            AlertDialog(
                onDismissRequest = { if (!isProcessing) activeDialog = null },
                title = { Text("Batch Convert & Resize (${selectedPhotos.size})") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Output Format", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ImageExportFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = format == fmt,
                                    onClick = { if (!isProcessing) format = fmt },
                                    label = { Text(fmt.label) }
                                )
                            }
                        }
                        if (format != ImageExportFormat.PNG) {
                            Text("Quality: $quality%", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = quality.toFloat(),
                                onValueChange = { if (!isProcessing) quality = it.roundToInt() },
                                valueRange = 55f..100f
                            )
                        }
                        Text("Max Resolution", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            resizeChoices.forEach { (px, label) ->
                                FilterChip(
                                    selected = maxDim == px,
                                    onClick = { if (!isProcessing) maxDim = px },
                                    label = { Text(label) }
                                )
                            }
                        }
                        if (isProcessing) BatchProgressBlock(progressText, progressFraction)
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isProcessing,
                        onClick = {
                            isProcessing = true
                            scope.launch {
                                val res = MultiPhotoBatchEngine.batchConvertAndResize(
                                    context = context,
                                    photos = photoSources,
                                    format = format,
                                    quality = quality,
                                    maxDimensionPx = maxDim,
                                    outputDir = outputDirectory,
                                    onProgress = { c, t ->
                                        progressText = "Converting $c of $t..."
                                        progressFraction = c.toFloat() / t.coerceAtLeast(1).toFloat()
                                    }
                                )
                                isProcessing = false
                                res.onSuccess { batch ->
                                    activeDialog = null
                                    onOperationSuccess(batch.outputFiles, batch.summaryMessage, false)
                                }.onFailure { err ->
                                    Toast.makeText(context, "Convert failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    ) { Text("Convert All") }
                },
                dismissButton = {
                    TextButton(enabled = !isProcessing, onClick = { activeDialog = null }) { Text("Cancel") }
                }
            )
        }

        ActiveMultiPhotoDialog.ROTATE -> {
            var degrees by remember { mutableIntStateOf(90) }
            val angles = listOf(90 to "90° Right", 270 to "90° Left", 180 to "180° Flip")
            AlertDialog(
                onDismissRequest = { if (!isProcessing) activeDialog = null },
                title = { Text("Batch Rotate (${selectedPhotos.size} Photos)") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            angles.forEach { (deg, label) ->
                                FilterChip(
                                    selected = degrees == deg,
                                    onClick = { if (!isProcessing) degrees = deg },
                                    label = { Text(label) }
                                )
                            }
                        }
                        if (isProcessing) BatchProgressBlock(progressText, progressFraction)
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isProcessing,
                        onClick = {
                            isProcessing = true
                            scope.launch {
                                val res = MultiPhotoBatchEngine.batchRotatePhotos(
                                    context = context,
                                    photos = photoSources,
                                    degrees = degrees,
                                    outputDir = outputDirectory,
                                    onProgress = { c, t ->
                                        progressText = "Rotating $c of $t..."
                                        progressFraction = c.toFloat() / t.coerceAtLeast(1).toFloat()
                                    }
                                )
                                isProcessing = false
                                res.onSuccess { batch ->
                                    activeDialog = null
                                    onOperationSuccess(batch.outputFiles, batch.summaryMessage, false)
                                }.onFailure { err ->
                                    Toast.makeText(context, "Rotate failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    ) { Text("Rotate All") }
                },
                dismissButton = {
                    TextButton(enabled = !isProcessing, onClick = { activeDialog = null }) { Text("Cancel") }
                }
            )
        }

        ActiveMultiPhotoDialog.FILTER -> {
            var preset by remember { mutableStateOf(ImageFilterPreset.VIVID) }
            val presets = remember { ImageFilterPreset.entries.filter { it != ImageFilterPreset.ORIGINAL } }
            AlertDialog(
                onDismissRequest = { if (!isProcessing) activeDialog = null },
                title = { Text("Batch Apply Filter (${selectedPhotos.size})") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            presets.forEach { p ->
                                FilterChip(
                                    selected = preset == p,
                                    onClick = { if (!isProcessing) preset = p },
                                    label = { Text(p.label) }
                                )
                            }
                        }
                        if (isProcessing) BatchProgressBlock(progressText, progressFraction)
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isProcessing,
                        onClick = {
                            isProcessing = true
                            scope.launch {
                                val res = MultiPhotoBatchEngine.batchApplyFilter(
                                    context = context,
                                    photos = photoSources,
                                    preset = preset,
                                    outputDir = outputDirectory,
                                    onProgress = { c, t ->
                                        progressText = "Filtering $c of $t..."
                                        progressFraction = c.toFloat() / t.coerceAtLeast(1).toFloat()
                                    }
                                )
                                isProcessing = false
                                res.onSuccess { batch ->
                                    activeDialog = null
                                    onOperationSuccess(batch.outputFiles, batch.summaryMessage, false)
                                }.onFailure { err ->
                                    Toast.makeText(context, "Filter failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    ) { Text("Apply Filter") }
                },
                dismissButton = {
                    TextButton(enabled = !isProcessing, onClick = { activeDialog = null }) { Text("Cancel") }
                }
            )
        }

        ActiveMultiPhotoDialog.WATERMARK -> {
            var text by remember { mutableStateOf("© OpenFile") }
            var position by remember { mutableStateOf(WatermarkPosition.BOTTOM_RIGHT) }
            var opacity by remember { mutableFloatStateOf(0.72f) }
            AlertDialog(
                onDismissRequest = { if (!isProcessing) activeDialog = null },
                title = { Text("Batch Watermark (${selectedPhotos.size})") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            label = { Text("Watermark Text") },
                            singleLine = true,
                            enabled = !isProcessing,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Placement", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WatermarkPosition.entries.forEach { pos ->
                                FilterChip(
                                    selected = position == pos,
                                    onClick = { if (!isProcessing) position = pos },
                                    label = { Text(pos.label) }
                                )
                            }
                        }
                        Text("Opacity: ${(opacity * 100f).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = opacity,
                            onValueChange = { if (!isProcessing) opacity = it },
                            valueRange = 0.2f..1f
                        )
                        if (isProcessing) BatchProgressBlock(progressText, progressFraction)
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isProcessing && text.isNotBlank(),
                        onClick = {
                            isProcessing = true
                            scope.launch {
                                val res = MultiPhotoBatchEngine.batchApplyWatermark(
                                    context = context,
                                    photos = photoSources,
                                    watermarkText = text,
                                    position = position,
                                    opacityFraction = opacity,
                                    outputDir = outputDirectory,
                                    onProgress = { c, t ->
                                        progressText = "Watermarking $c of $t..."
                                        progressFraction = c.toFloat() / t.coerceAtLeast(1).toFloat()
                                    }
                                )
                                isProcessing = false
                                res.onSuccess { batch ->
                                    activeDialog = null
                                    onOperationSuccess(batch.outputFiles, batch.summaryMessage, false)
                                }.onFailure { err ->
                                    Toast.makeText(context, "Watermark failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    ) { Text("Stamp All") }
                },
                dismissButton = {
                    TextButton(enabled = !isProcessing, onClick = { activeDialog = null }) { Text("Cancel") }
                }
            )
        }

        null -> Unit
    }
}

@Composable
private fun PhotoStudioActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .defaultMinSize(minHeight = 84.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BatchProgressBlock(text: String, fraction: Float) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Text(text = text, style = MaterialTheme.typography.bodySmall)
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
