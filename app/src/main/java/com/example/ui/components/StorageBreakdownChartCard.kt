package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.FileModifiedRangeBucket
import com.example.core.model.FileSizeRangeBucket
import com.example.core.model.StorageAnalysisReport
import com.example.core.model.formatByteSize
import com.example.core.storage.StorageAnalyzerEngine
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class BreakdownChartDimension(
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    TYPE("By Type", Icons.Filled.PieChart, "chart_mode_type"),
    SIZE("By Size", Icons.Filled.BarChart, "chart_mode_size"),
    DATE("By Date", Icons.Filled.Schedule, "chart_mode_date")
}

private enum class BreakdownChartMetric(val label: String) {
    BYTES("Storage"),
    FILES("Files")
}

@Immutable
private data class ChartPointDatum(
    val key: String,
    val shortLabel: String,
    val fullLabel: String,
    val bytesUsed: Long,
    val fileCount: Int,
    val fractionOfBytes: Float,
    val fractionOfFiles: Float,
    val color: Color
) {
    fun valueFor(metric: BreakdownChartMetric): Long = when (metric) {
        BreakdownChartMetric.BYTES -> bytesUsed
        BreakdownChartMetric.FILES -> fileCount.toLong()
    }

    fun fractionFor(metric: BreakdownChartMetric): Float = when (metric) {
        BreakdownChartMetric.BYTES -> fractionOfBytes
        BreakdownChartMetric.FILES -> fractionOfFiles
    }
}

/**
 * Interactive multi-dimensional Disk Usage Breakdown chart card for the Storage Analyzer.
 * Supports switching between Type (Donut Chart), Size Tier (Cartesian Bar Chart), and
 * Modification Date (Smooth Area Trend Chart) with live tap-to-inspect tooltips and
 * direct drill-down filtering into the Largest Files list.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiskUsageBreakdownChartCard(
    report: StorageAnalysisReport,
    onFilterByCategory: (String) -> Unit,
    onFilterBySizeRange: (FileSizeRangeBucket) -> Unit,
    onFilterByModifiedRange: (FileModifiedRangeBucket) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeDimension by remember { mutableStateOf(BreakdownChartDimension.TYPE) }
    var activeMetric by remember { mutableStateOf(BreakdownChartMetric.BYTES) }

    val totalScannedFiles = remember(report) { report.scannedFilesCount.coerceAtLeast(1) }
    val totalScannedBytes = remember(report) {
        report.categoryBuckets.sumOf { it.bytesUsed }.coerceAtLeast(1L)
    }

    val typeData = remember(report, totalScannedFiles) {
        report.categoryBuckets.map { bucket ->
            ChartPointDatum(
                key = bucket.categoryName,
                shortLabel = bucket.categoryName,
                fullLabel = bucket.categoryName,
                bytesUsed = bucket.bytesUsed,
                fileCount = bucket.fileCount,
                fractionOfBytes = bucket.fractionOfTotal,
                fractionOfFiles = (bucket.fileCount.toFloat() / totalScannedFiles.toFloat()).coerceIn(0f, 1f),
                color = Color(bucket.colorHex)
            )
        }
    }

    val effectiveSizeBuckets = remember(report) {
        report.sizeBuckets.ifEmpty {
            if (report.largestFiles.isNotEmpty()) {
                StorageAnalyzerEngine.buildBreakdownBuckets(report.largestFiles, report.scannedAtMs).sizeBuckets
            } else emptyList()
        }
    }

    val effectiveDateBuckets = remember(report) {
        report.modifiedDateBuckets.ifEmpty {
            if (report.largestFiles.isNotEmpty()) {
                StorageAnalyzerEngine.buildBreakdownBuckets(report.largestFiles, report.scannedAtMs).modifiedDateBuckets
            } else emptyList()
        }
    }

    val sizeData = remember(effectiveSizeBuckets) {
        effectiveSizeBuckets.map { bucket ->
            ChartPointDatum(
                key = bucket.range.name,
                shortLabel = bucket.range.shortLabel,
                fullLabel = bucket.range.displayLabel,
                bytesUsed = bucket.bytesUsed,
                fileCount = bucket.fileCount,
                fractionOfBytes = bucket.fractionOfBytes,
                fractionOfFiles = bucket.fractionOfFiles,
                color = Color(bucket.range.colorHex)
            )
        }
    }

    val dateData = remember(effectiveDateBuckets) {
        effectiveDateBuckets.map { bucket ->
            ChartPointDatum(
                key = bucket.range.name,
                shortLabel = bucket.range.shortLabel,
                fullLabel = bucket.range.displayLabel,
                bytesUsed = bucket.bytesUsed,
                fileCount = bucket.fileCount,
                fractionOfBytes = bucket.fractionOfBytes,
                fractionOfFiles = bucket.fractionOfFiles,
                color = Color(bucket.range.colorHex)
            )
        }
    }

    val currentData = when (activeDimension) {
        BreakdownChartDimension.TYPE -> typeData
        BreakdownChartDimension.SIZE -> sizeData
        BreakdownChartDimension.DATE -> dateData
    }

    // Default active index picks the highest-impact bucket for the active dimension/metric
    val defaultSelectionIndex = remember(currentData, activeMetric) {
        currentData.indices.maxByOrNull { currentData[it].valueFor(activeMetric) } ?: -1
    }
    var selectedIndex by remember(activeDimension, report) { mutableIntStateOf(defaultSelectionIndex) }
    val safeSelectedIndex = selectedIndex.takeIf { it in currentData.indices } ?: defaultSelectionIndex
    val selectedDatum = currentData.getOrNull(safeSelectedIndex)

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("storage_breakdown_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header + Metric Switcher (Storage vs Files)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Disk Usage Breakdown",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Tap any segment or point to inspect",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                MetricTogglePill(
                    activeMetric = activeMetric,
                    onSelectMetric = { activeMetric = it }
                )
            }

            // Dimension Selector Chips: By Type / By Size / By Date
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BreakdownChartDimension.entries.forEach { dim ->
                    FilterChip(
                        selected = activeDimension == dim,
                        onClick = { activeDimension = dim },
                        leadingIcon = {
                            Icon(
                                imageVector = dim.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(dim.label) },
                        modifier = Modifier.testTag(dim.testTag)
                    )
                }
            }

            if (report.scannedFilesCount == 0 || currentData.isEmpty()) {
                EmptyChartPlaceholder()
            } else {
                // Animated Chart Canvas Viewport
                AnimatedContent(
                    targetState = activeDimension,
                    transitionSpec = {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                    },
                    label = "breakdown_chart_transition"
                ) { dimension ->
                    when (dimension) {
                        BreakdownChartDimension.TYPE -> InteractiveDonutBreakdownChart(
                            data = typeData,
                            metric = activeMetric,
                            totalScannedBytes = totalScannedBytes,
                            totalScannedFiles = report.scannedFilesCount,
                            selectedIndex = safeSelectedIndex,
                            onSelectIndex = { selectedIndex = it }
                        )

                        BreakdownChartDimension.SIZE -> InteractiveCartesianBarChart(
                            data = sizeData,
                            metric = activeMetric,
                            selectedIndex = safeSelectedIndex,
                            onSelectIndex = { selectedIndex = it }
                        )

                        BreakdownChartDimension.DATE -> InteractiveAreaTimelineChart(
                            data = dateData,
                            metric = activeMetric,
                            selectedIndex = safeSelectedIndex,
                            onSelectIndex = { selectedIndex = it }
                        )
                    }
                }

                // Interactive Tooltip / Inspector Card for the selected data point
                if (selectedDatum != null) {
                    ActiveDatumTooltipCard(
                        datum = selectedDatum,
                        metric = activeMetric,
                        canFilter = selectedDatum.fileCount > 0,
                        onViewFiles = {
                            when (activeDimension) {
                                BreakdownChartDimension.TYPE -> onFilterByCategory(selectedDatum.key)
                                BreakdownChartDimension.SIZE -> FileSizeRangeBucket.entries
                                    .firstOrNull { it.name == selectedDatum.key }
                                    ?.let(onFilterBySizeRange)
                                BreakdownChartDimension.DATE -> FileModifiedRangeBucket.entries
                                    .firstOrNull { it.name == selectedDatum.key }
                                    ?.let(onFilterByModifiedRange)
                            }
                        }
                    )
                }

                // Compact Legend Chips for quick tap-selection
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    currentData.forEachIndexed { idx, datum ->
                        val isSelected = idx == safeSelectedIndex
                        val pct = (datum.fractionFor(activeMetric) * 100f).roundToInt()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) {
                                datum.color.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f)
                            },
                            border = if (isSelected) {
                                BorderStroke(1.dp, datum.color.copy(alpha = 0.7f))
                            } else {
                                null
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedIndex = idx }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(datum.color)
                                )
                                Text(
                                    text = "${datum.shortLabel} $pct%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTogglePill(
    activeMetric: BreakdownChartMetric,
    onSelectMetric: (BreakdownChartMetric) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.testTag("chart_metric_toggle")
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BreakdownChartMetric.entries.forEach { metric ->
                val selected = activeMetric == metric
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onSelectMetric(metric) }
                ) {
                    Text(
                        text = metric.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractiveDonutBreakdownChart(
    data: List<ChartPointDatum>,
    metric: BreakdownChartMetric,
    totalScannedBytes: Long,
    totalScannedFiles: Int,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    val revealProgress = remember(data, metric) { Animatable(0f) }
    LaunchedEffect(data, metric) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(1f, animationSpec = tween(520, easing = FastOutSlowInEasing))
    }

    val activeExpand by animateFloatAsState(
        targetValue = if (selectedIndex in data.indices) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "donut_active_expand"
    )

    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    val selectedDatum = data.getOrNull(selectedIndex)

    // Precompute angle ranges for accurate hit-testing
    val sliceAngles = remember(data, metric) {
        val total = data.sumOf { it.valueFor(metric) }.coerceAtLeast(1L).toFloat()
        var start = -90f
        data.map { datum ->
            val sweep = ((datum.valueFor(metric).toFloat() / total) * 360f).coerceAtLeast(
                if (datum.valueFor(metric) > 0L) 3f else 0f
            )
            val range = start to sweep
            start += sweep
            range
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .semantics {
                contentDescription = "Disk usage donut chart by file type"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(196.dp)
                .pointerInput(sliceAngles) {
                    detectTapGestures { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = hypot(dx, dy)
                        val outerR = minOf(cx, cy)
                        val innerR = outerR * 0.42f
                        if (dist in innerR..outerR) {
                            var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            if (deg < -90f) deg += 360f
                            val hitIdx = sliceAngles.indexOfFirst { (start, sweep) ->
                                sweep > 0f && deg >= start && deg < start + sweep
                            }
                            if (hitIdx >= 0) onSelectIndex(hitIdx)
                        }
                    }
                }
        ) {
            val baseStrokePx = 22.dp.toPx()
            val activeStrokePx = baseStrokePx + (6.dp.toPx() * activeExpand)
            val inset = activeStrokePx / 2f + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Subtle base track
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = baseStrokePx)
            )

            val progress = revealProgress.value
            val gapDeg = if (data.count { it.valueFor(metric) > 0L } > 1) 2.2f else 0f

            data.forEachIndexed { idx, datum ->
                val (start, rawSweep) = sliceAngles[idx]
                if (rawSweep <= 0f) return@forEachIndexed
                val isSelected = idx == selectedIndex
                val animatedSweep = (rawSweep * progress - gapDeg).coerceAtLeast(1f)
                val strokeW = if (isSelected) activeStrokePx else baseStrokePx

                if (isSelected) {
                    // Outer halo ring echoing Recharts activeShape
                    val haloInset = inset - 6.dp.toPx()
                    drawArc(
                        color = datum.color.copy(alpha = 0.25f),
                        startAngle = start + gapDeg / 2f,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        topLeft = Offset(haloInset, haloInset),
                        size = Size(size.width - haloInset * 2f, size.height - haloInset * 2f),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                drawArc(
                    color = if (selectedIndex >= 0 && !isSelected) datum.color.copy(alpha = 0.72f) else datum.color,
                    startAngle = start + gapDeg / 2f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                )
            }
        }

        // Center Callout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(108.dp)
        ) {
            if (selectedDatum != null) {
                val pct = (selectedDatum.fractionFor(metric) * 100f).roundToInt()
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFamily,
                    color = selectedDatum.color
                )
                Text(
                    text = selectedDatum.shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = formatMetricValue(selectedDatum, metric),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = JetBrainsMonoFamily,
                    maxLines = 1
                )
            } else {
                Text(
                    text = if (metric == BreakdownChartMetric.BYTES) {
                        formatByteSize(totalScannedBytes)
                    } else {
                        formatCompactCount(totalScannedFiles.toLong())
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFamily
                )
                Text(
                    text = "Scanned",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun InteractiveCartesianBarChart(
    data: List<ChartPointDatum>,
    metric: BreakdownChartMetric,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    val revealProgress = remember(data, metric) { Animatable(0f) }
    LaunchedEffect(data, metric) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(1f, animationSpec = tween(480, easing = FastOutSlowInEasing))
    }

    val maxValue = remember(data, metric) {
        data.maxOfOrNull { it.valueFor(metric) }?.coerceAtLeast(1L) ?: 1L
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val cursorBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Disk usage bar chart by file size range" },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(178.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Y-Axis Ticks (100%, 50%, 0)
            Column(
                modifier = Modifier
                    .width(52.dp)
                    .fillMaxSize()
                    .padding(end = 6.dp, top = 4.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = formatAxisTick(maxValue, metric),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = axisLabelColor,
                    maxLines = 1
                )
                Text(
                    text = formatAxisTick(maxValue / 2L, metric),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = axisLabelColor,
                    maxLines = 1
                )
                Text(
                    text = "0",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = axisLabelColor
                )
            }

            // Cartesian Grid + Bars
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .pointerInput(data) {
                        detectTapGestures { offset ->
                            if (data.isNotEmpty() && size.width > 0) {
                                val slotW = size.width.toFloat() / data.size.toFloat()
                                val tapped = (offset.x / slotW).toInt().coerceIn(0, data.lastIndex)
                                onSelectIndex(tapped)
                            }
                        }
                    }
            ) {
                val topPad = 8.dp.toPx()
                val bottomPad = 4.dp.toPx()
                val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                // Horizontal dashed gridlines
                for (step in 0..2) {
                    val y = topPad + chartHeight * (step / 2f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (step < 2) dashEffect else null
                    )
                }

                if (data.isEmpty()) return@Canvas
                val slotWidth = size.width / data.size.toFloat()
                val barWidth = (slotWidth * 0.56f).coerceIn(14.dp.toPx(), 40.dp.toPx())
                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                val progress = revealProgress.value

                data.forEachIndexed { idx, datum ->
                    val slotLeft = idx * slotWidth
                    val isSelected = idx == selectedIndex

                    // Recharts-style column hover/selection cursor backdrop
                    if (isSelected) {
                        drawRoundRect(
                            color = cursorBg,
                            topLeft = Offset(slotLeft + 2.dp.toPx(), topPad),
                            size = Size(slotWidth - 4.dp.toPx(), chartHeight),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }

                    val value = datum.valueFor(metric)
                    val ratio = (value.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f) * progress
                    val rawH = chartHeight * ratio
                    val barH = if (value > 0L) rawH.coerceAtLeast(5.dp.toPx()) else 2.dp.toPx()
                    val barLeft = slotLeft + (slotWidth - barWidth) / 2f
                    val barTop = topPad + (chartHeight - barH)

                    val barBrush = Brush.verticalGradient(
                        colors = listOf(
                            datum.color.copy(alpha = if (isSelected || selectedIndex < 0) 1f else 0.72f),
                            datum.color.copy(alpha = if (isSelected || selectedIndex < 0) 0.78f else 0.45f)
                        ),
                        startY = barTop,
                        endY = topPad + chartHeight
                    )

                    drawRoundRect(
                        brush = barBrush,
                        topLeft = Offset(barLeft, barTop),
                        size = Size(barWidth, barH),
                        cornerRadius = corner
                    )

                    if (isSelected) {
                        drawRoundRect(
                            color = datum.color,
                            topLeft = Offset(barLeft, barTop),
                            size = Size(barWidth, barH),
                            cornerRadius = corner,
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                    }
                }
            }
        }

        // X-Axis Labels aligned with columns
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp)
        ) {
            data.forEachIndexed { idx, datum ->
                val isSelected = idx == selectedIndex
                Text(
                    text = datum.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) datum.color else axisLabelColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectIndex(idx) }
                        .padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun InteractiveAreaTimelineChart(
    data: List<ChartPointDatum>,
    metric: BreakdownChartMetric,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    val revealProgress = remember(data, metric) { Animatable(0f) }
    LaunchedEffect(data, metric) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(1f, animationSpec = tween(520, easing = FastOutSlowInEasing))
    }

    val maxValue = remember(data, metric) {
        data.maxOfOrNull { it.valueFor(metric) }?.coerceAtLeast(1L) ?: 1L
    }
    val strokeAccent = MaterialTheme.colorScheme.primary
    val surfaceBg = MaterialTheme.colorScheme.surfaceContainerLow
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Disk usage area chart by modification date" },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(178.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Y-Axis Ticks
            Column(
                modifier = Modifier
                    .width(52.dp)
                    .fillMaxSize()
                    .padding(end = 6.dp, top = 4.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = formatAxisTick(maxValue, metric),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = axisLabelColor,
                    maxLines = 1
                )
                Text(
                    text = formatAxisTick(maxValue / 2L, metric),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = axisLabelColor,
                    maxLines = 1
                )
                Text(
                    text = "0",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = axisLabelColor
                )
            }

            // Smooth Recharts-Style Area + Line + Active Cursor
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .pointerInput(data) {
                        detectTapGestures { offset ->
                            if (data.isNotEmpty() && size.width > 0) {
                                val slotW = size.width.toFloat() / data.size.toFloat()
                                val tapped = (offset.x / slotW).toInt().coerceIn(0, data.lastIndex)
                                onSelectIndex(tapped)
                            }
                        }
                    }
            ) {
                val topPad = 12.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val baselineY = topPad + chartHeight
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                for (step in 0..2) {
                    val y = topPad + chartHeight * (step / 2f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (step < 2) dashEffect else null
                    )
                }

                if (data.isEmpty()) return@Canvas
                val slotWidth = size.width / data.size.toFloat()
                val progress = revealProgress.value

                val points = data.mapIndexed { idx, datum ->
                    val x = idx * slotWidth + slotWidth / 2f
                    val ratio = (datum.valueFor(metric).toFloat() / maxValue.toFloat()).coerceIn(0f, 1f) * progress
                    val y = baselineY - chartHeight * ratio
                    Offset(x, y)
                }

                // Smooth monotone-like cubic Bezier line & gradient area fill
                val linePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.lastIndex) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val midX = (p0.x + p1.x) / 2f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }

                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(points.last().x, baselineY)
                    lineTo(points.first().x, baselineY)
                    close()
                }

                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            strokeAccent.copy(alpha = 0.34f),
                            strokeAccent.copy(alpha = 0.03f)
                        ),
                        startY = topPad,
                        endY = baselineY
                    )
                )

                drawPath(
                    path = linePath,
                    color = strokeAccent,
                    style = Stroke(
                        width = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // Active vertical hairline cursor
                if (selectedIndex in points.indices) {
                    val activePt = points[selectedIndex]
                    val activeColor = data[selectedIndex].color
                    drawLine(
                        color = activeColor.copy(alpha = 0.65f),
                        start = Offset(activePt.x, topPad),
                        end = Offset(activePt.x, baselineY),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                // Data points
                points.forEachIndexed { idx, pt ->
                    val pointColor = data[idx].color
                    val isSelected = idx == selectedIndex
                    if (isSelected) {
                        drawCircle(
                            color = pointColor.copy(alpha = 0.25f),
                            radius = 11.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = surfaceBg,
                            radius = 6.5.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = pointColor,
                            radius = 4.5.dp.toPx(),
                            center = pt
                        )
                    } else {
                        drawCircle(
                            color = surfaceBg,
                            radius = 4.5.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = pointColor,
                            radius = 3.dp.toPx(),
                            center = pt
                        )
                    }
                }
            }
        }

        // X-Axis Date Buckets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp)
        ) {
            data.forEachIndexed { idx, datum ->
                val isSelected = idx == selectedIndex
                Text(
                    text = datum.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) datum.color else axisLabelColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectIndex(idx) }
                        .padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveDatumTooltipCard(
    datum: ChartPointDatum,
    metric: BreakdownChartMetric,
    canFilter: Boolean,
    onViewFiles: () -> Unit
) {
    val pct = (datum.fractionFor(metric) * 100f).roundToInt()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, datum.color.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chart_active_tooltip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(datum.color)
                )
                Column {
                    Text(
                        text = datum.fullLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatByteSize(datum.bytesUsed)} • ${datum.fileCount} ${if (datum.fileCount == 1) "file" else "files"} ($pct%)",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (canFilter) {
                TextButton(
                    onClick = onViewFiles,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("chart_filter_files_button")
                ) {
                    Text(
                        text = "View",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Filter files by ${datum.fullLabel}",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyChartPlaceholder() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.FolderOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(36.dp)
        )
        Text(
            text = "No files found in this location",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatMetricValue(datum: ChartPointDatum, metric: BreakdownChartMetric): String {
    return when (metric) {
        BreakdownChartMetric.BYTES -> formatByteSize(datum.bytesUsed)
        BreakdownChartMetric.FILES -> "${formatCompactCount(datum.fileCount.toLong())} files"
    }
}

private fun formatAxisTick(value: Long, metric: BreakdownChartMetric): String {
    if (value <= 0L) return "0"
    return when (metric) {
        BreakdownChartMetric.BYTES -> formatByteSize(value).replace(" ", "")
        BreakdownChartMetric.FILES -> formatCompactCount(value)
    }
}

private fun formatCompactCount(count: Long): String {
    return when {
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0)
        else -> count.toString()
    }
}
