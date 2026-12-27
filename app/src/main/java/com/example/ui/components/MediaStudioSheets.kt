package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SpatialAudio
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.core.media.EqualizerBand
import com.example.core.datastore.PlayerUiTuning
import com.example.core.media.EqualizerEngine
import com.example.core.media.EqualizerPreset
import com.example.core.media.EqualizerUiState
import com.example.core.media.LrcLine
import com.example.core.media.LrcParser
import com.example.ui.theme.OpenFileDarkroomTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerStudioSheet(
    onDismiss: () -> Unit,
    translucent: Boolean = true,
    transparency: Float = PlayerUiTuning.DEFAULT_TRANSPARENCY
) {
    val eqState by EqualizerEngine.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val surfaceAlpha = PlayerUiTuning.surfaceAlpha(translucent, transparency)
    val scrimAlpha = PlayerUiTuning.scrimAlpha(translucent, transparency)

    OpenFileDarkroomTheme(forceSystemBarsDark = false) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val eqSheetAlpha = if (followGlobal) maxOf(surfaceAlpha, 0.97f) else maxOf(surfaceAlpha, 0.94f)
    val eqBg = (if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF14161B)).copy(alpha = eqSheetAlpha)
    val eqFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else Color.White
    val eqAccent = if (followGlobal) MaterialTheme.colorScheme.primary else Color(0xFF64B5F6)
    val eqTrackActive = if (followGlobal) MaterialTheme.colorScheme.primary else Color(0xFF1976D2)
    val eqMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF8E95A5)
    val eqIconMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFB0B0B0)
    val eqDisabled = if (followGlobal) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f) else Color(0xFFB0B5C0)
    val eqDisabledIcon = if (followGlobal) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f) else Color(0xFF7A808D)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = eqBg,
        scrimColor = Color.Black.copy(alpha = scrimAlpha),
        contentColor = eqFg
    ) {
        com.example.ui.theme.ForceSheetLightStatusBarIcons(
            isDarkSheet = eqBg.luminance() < 0.5f
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            // Header: Title + Master Switch + Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = if (eqState.enabled) eqAccent else eqDisabled,
                        modifier = Modifier.size(26.dp)
                    )
                    Column {
                        Text(
                            text = "Studio Equalizer & DSP",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = eqFg
                        )
                        Text(
                            text = if (eqState.enabled) "Active • ${eqState.selectedPreset}" else "Bypassed",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (eqState.enabled) eqAccent else eqMuted
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { EqualizerEngine.resetToFlat() },
                        enabled = eqState.enabled
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Reset to Flat",
                            tint = if (eqState.enabled) eqIconMuted else eqDisabledIcon
                        )
                    }
                    Switch(
                        checked = eqState.enabled,
                        onCheckedChange = { EqualizerEngine.setEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = if (followGlobal) MaterialTheme.colorScheme.onPrimary else Color.White,
                            checkedTrackColor = eqTrackActive,
                            uncheckedThumbColor = if (followGlobal) MaterialTheme.colorScheme.outline else Color.Gray,
                            uncheckedTrackColor = if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHighest else Color(0xFF2C2F38)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Presets Horizontal Scroller with subtle right-edge fade hint when scrollable
            val presetListState = rememberLazyListState()
            Box(modifier = Modifier.fillMaxWidth()) {
                LazyRow(
                    state = presetListState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(start = 2.dp, end = 24.dp)
                ) {
                    items(EqualizerUiState.BUILTIN_PRESETS) { preset ->
                        val isSelected = eqState.enabled && eqState.selectedPreset == preset.name
                        FilterChip(
                            selected = isSelected,
                            onClick = { EqualizerEngine.applyPreset(preset) },
                            label = { Text(preset.name, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = if (followGlobal) MaterialTheme.colorScheme.surfaceContainer else Color(0xFF20232B),
                                labelColor = if (followGlobal) MaterialTheme.colorScheme.onSurface else Color(0xFFC0C0C0),
                                selectedContainerColor = if (followGlobal) MaterialTheme.colorScheme.primary else Color(0xFF1976D2),
                                selectedLabelColor = if (followGlobal) MaterialTheme.colorScheme.onPrimary else Color.White
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = if (followGlobal) {
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                } else {
                                    if (isSelected) Color(0xFF64B5F6) else Color(0xFF333842)
                                }
                            )
                        )
                    }
                }
                if (presetListState.canScrollForward) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(24.dp)
                            .height(40.dp)
                            .background(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    listOf(Color.Transparent, eqBg)
                                )
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val eqCardBg = if (followGlobal) MaterialTheme.colorScheme.surfaceContainer else Color(0xFF1C1F26)
            // 5-Band Equalizer Sliders
            Card(
                colors = CardDefaults.cardColors(containerColor = eqCardBg),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "FREQUENCY BANDS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = eqMuted,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        eqState.bands.forEach { band ->
                            VerticalEqBandColumn(
                                band = band,
                                enabled = eqState.enabled,
                                onLevelChanged = { newMb ->
                                    EqualizerEngine.setBandLevel(band.index, newMb)
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Hardware DSP Knobs: Bass Boost, Virtualizer, Preamp (Loudness Enhancer)
            Card(
                colors = CardDefaults.cardColors(containerColor = eqCardBg),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ACOUSTIC ENHANCEMENTS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = eqMuted,
                        letterSpacing = 1.sp
                    )

                    // Bass Boost
                    DspEffectSliderRow(
                        icon = Icons.Default.SurroundSound,
                        name = "Bass Boost",
                        value = eqState.bassBoostStrength,
                        max = 1000,
                        unit = "%",
                        valueDisplay = "${eqState.bassBoostStrength / 10}%",
                        enabled = eqState.enabled,
                        onValueChange = { EqualizerEngine.setBassBoost(it) }
                    )

                    // 3D Virtualizer
                    DspEffectSliderRow(
                        icon = Icons.Default.SpatialAudio,
                        name = "3D Virtualizer",
                        value = eqState.virtualizerStrength,
                        max = 1000,
                        unit = "%",
                        valueDisplay = "${eqState.virtualizerStrength / 10}%",
                        enabled = eqState.enabled,
                        onValueChange = { EqualizerEngine.setVirtualizer(it) }
                    )

                    // Preamp / Loudness Enhancer
                    DspEffectSliderRow(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        name = "Preamp Boost",
                        value = eqState.loudnessGainMb,
                        max = 1500,
                        unit = "dB",
                        valueDisplay = "+${String.format(java.util.Locale.US, "%.1f", eqState.loudnessGainMb / 100f)} dB",
                        enabled = eqState.enabled,
                        onValueChange = { EqualizerEngine.setLoudnessGain(it) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
    }
}

@Composable
private fun VerticalEqBandColumn(
    band: EqualizerBand,
    enabled: Boolean,
    onLevelChanged: (Int) -> Unit
) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val eqAccent = if (followGlobal) MaterialTheme.colorScheme.primary else Color(0xFF64B5F6)
    val eqActiveFill = if (followGlobal) MaterialTheme.colorScheme.primary else Color(0xFF1976D2)
    val eqBtnBg = if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHighest else Color(0xFF282D37)
    val eqBtnFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else Color.White
    val eqTrackBg = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color(0xFF2E333F)
    val eqTrackDisabled = if (followGlobal) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f) else Color.DarkGray
    val eqMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF8E95A5)
    val eqDisabled = if (followGlobal) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f) else Color.Gray
    val eqThumbEnabled = if (followGlobal) MaterialTheme.colorScheme.surface else Color.White
    val eqThumbDisabled = if (followGlobal) MaterialTheme.colorScheme.outline else Color(0xFF6B7280)
    val eqThumbBorderDisabled = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color(0xFF3E4451)
    val eqNotch = if (followGlobal) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.25f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxHeight()
    ) {
        // Gain display in dB
        val gainText = if (band.levelDb > 0) "+${String.format(java.util.Locale.US, "%.1f", band.levelDb)}"
        else String.format(java.util.Locale.US, "%.1f", band.levelDb)
        Text(
            text = gainText,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled && band.levelMb != 0) eqAccent else eqDisabled,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )

        // Touch-friendly vertical slider supporting direct drag, tap-to-set, and +/- fine tuning
        val latestOnLevelChanged by rememberUpdatedState(onLevelChanged)
        val latestBand by rememberUpdatedState(band)
        var trackHeightPx by remember { mutableIntStateOf(1) }
        val thumbSizePx = with(LocalDensity.current) { 16.dp.roundToPx() }
        val currentFraction = ((band.levelMb - band.minLevelMb).toFloat() /
            (band.maxLevelMb - band.minLevelMb).coerceAtLeast(1)).coerceIn(0f, 1f)

        fun updateFromY(yPx: Float) {
            val usableHeight = (trackHeightPx - thumbSizePx).coerceAtLeast(1)
            val fractionFromBottom = (1f - ((yPx - thumbSizePx / 2f) / usableHeight)).coerceIn(0f, 1f)
            val range = (latestBand.maxLevelMb - latestBand.minLevelMb).coerceAtLeast(1)
            val rawMb = latestBand.minLevelMb + (fractionFromBottom * range).roundToInt()
            // Snap cleanly to 50 mB (0.5 dB) increments
            val snappedMb = ((rawMb / 50f).roundToInt() * 50)
                .coerceIn(latestBand.minLevelMb, latestBand.maxLevelMb)
            latestOnLevelChanged(snappedMb)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .width(46.dp)
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = eqBtnBg,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(enabled = enabled) {
                        onLevelChanged((band.levelMb + 100).coerceAtMost(band.maxLevelMb))
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("+", color = if (enabled) eqBtnFg else eqDisabled, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1) }
                    .pointerInput(band.index, enabled) {
                        if (!enabled) return@pointerInput
                        detectTapGestures { offset ->
                            updateFromY(offset.y)
                        }
                    }
                    .pointerInput(band.index, enabled) {
                        if (!enabled) return@pointerInput
                        detectVerticalDragGestures(
                            onDragStart = { offset -> updateFromY(offset.y) },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                updateFromY(change.position.y)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                // Vertical track bar with center 0dB marker
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(eqTrackBg)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(currentFraction)
                            .align(Alignment.BottomCenter)
                            .background(if (enabled) eqActiveFill else eqTrackDisabled)
                    )
                    // 0 dB center notch
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .align(Alignment.Center)
                            .background(eqNotch)
                    )
                }

                // Draggable thumb positioned accurately along the track
                val usableHeight = (trackHeightPx - thumbSizePx).coerceAtLeast(0)
                val thumbTopOffsetPx = ((1f - currentFraction) * usableHeight).roundToInt() - (usableHeight / 2)
                Box(
                    modifier = Modifier
                        .offset { IntOffset(0, thumbTopOffsetPx) }
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(if (enabled) eqThumbEnabled else eqThumbDisabled)
                        .border(2.dp, if (enabled) eqAccent else eqThumbBorderDisabled, CircleShape)
                )
            }

            Surface(
                shape = CircleShape,
                color = eqBtnBg,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(enabled = enabled) {
                        onLevelChanged((band.levelMb - 100).coerceAtLeast(band.minLevelMb))
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("-", color = if (enabled) eqBtnFg else eqDisabled, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Center frequency & Role
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = band.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (enabled) eqBtnFg else eqDisabled,
                fontSize = 11.sp
            )
            Text(
                text = band.roleLabel,
                style = MaterialTheme.typography.labelSmall,
                color = eqMuted,
                fontSize = 9.sp
            )
        }
    }
}

@Composable
private fun DspEffectSliderRow(
    icon: ImageVector,
    name: String,
    value: Int,
    max: Int,
    unit: String,
    valueDisplay: String,
    enabled: Boolean,
    onValueChange: (Int) -> Unit
) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val dspAccent = if (followGlobal) MaterialTheme.colorScheme.primary else Color(0xFF64B5F6)
    val dspTrackActive = if (followGlobal) MaterialTheme.colorScheme.primary else Color(0xFF1976D2)
    val dspTrackInactive = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color(0xFF2C2F38)
    val dspThumb = if (followGlobal) MaterialTheme.colorScheme.primary else Color.White
    val dspFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else Color.White
    val dspDisabled = if (followGlobal) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f) else Color(0xFFB0B5C0)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = if (enabled && value > 0) dspAccent else dspDisabled, modifier = Modifier.size(18.dp))
                Text(name, style = MaterialTheme.typography.bodyMedium, color = if (enabled) dspFg else dspDisabled)
            }
            Text(
                text = valueDisplay,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (enabled && value > 0) dspAccent else dspDisabled
            )
        }

        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toInt()) },
            valueRange = 0f..max.toFloat(),
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = dspThumb,
                activeTrackColor = dspTrackActive,
                inactiveTrackColor = dspTrackInactive
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SynchronizedLyricsSheet(
    lyrics: List<LrcLine>,
    currentPositionMs: Long,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit,
    translucent: Boolean = true,
    transparency: Float = PlayerUiTuning.DEFAULT_TRANSPARENCY
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val surfaceAlpha = PlayerUiTuning.surfaceAlpha(translucent, transparency)
    val scrimAlpha = PlayerUiTuning.scrimAlpha(translucent, transparency)
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val currentLineIndex = remember(lyrics, currentPositionMs) {
        LrcParser.findCurrentLineIndex(lyrics, currentPositionMs)
    }

    // Auto-scroll to active lyric line
    LaunchedEffect(currentLineIndex) {
        if (currentLineIndex >= 0 && currentLineIndex < lyrics.size) {
            val target = (currentLineIndex - 2).coerceAtLeast(0)
            runCatching {
                listState.animateScrollToItem(target)
            }
        }
    }

    OpenFileDarkroomTheme(forceSystemBarsDark = false) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val lyrSheetAlpha = if (followGlobal) maxOf(surfaceAlpha, 0.94f) else surfaceAlpha
    val lyrBg = (if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF121418)).copy(alpha = lyrSheetAlpha)
    val lyrFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else Color.White
    val lyrAccent = if (followGlobal) MaterialTheme.colorScheme.primary else Color(0xFF64B5F6)
    val lyrMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF707787)
    val lyrDivider = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color(0xFF262A34)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = lyrBg,
        scrimColor = Color.Black.copy(alpha = scrimAlpha),
        contentColor = lyrFg
    ) {
        com.example.ui.theme.ForceSheetLightStatusBarIcons(
            isDarkSheet = lyrBg.luminance() < 0.5f
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lyrics,
                        contentDescription = null,
                        tint = lyrAccent,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "Synchronized Lyrics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = lyrFg
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = lyrMuted)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = lyrDivider)

            if (lyrics.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else Color(0xFF555B6A),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Synchronized Lyrics Found",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (followGlobal) lyrFg else Color(0xFFB0B0B0)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Place a matching .lrc file in the same folder with the same name as the song.",
                            style = MaterialTheme.typography.bodySmall,
                            color = lyrMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(lyrics) { index, line ->
                        val isCurrent = index == currentLineIndex
                        val textColor by animateColorAsState(
                            targetValue = if (isCurrent) lyrFg else if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF6C7383),
                            label = "lyric_color"
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (isCurrent) 1.08f else 1.0f,
                            label = "lyric_scale"
                        )

                        Text(
                            text = line.text,
                            style = if (isCurrent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Normal,
                            color = textColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer(scaleX = scale, scaleY = scale)
                                .clickable { onSeekTo(line.timeMs) }
                                .padding(vertical = 4.dp, horizontal = 12.dp)
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
fun ABRepeatBar(
    pointA: Long?,
    pointB: Long?,
    currentPositionMs: Long,
    onSetPointA: () -> Unit,
    onSetPointB: () -> Unit,
    onClearLoop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val barSurface = if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF1E222B)
    val barBorder = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color(0xFF333845)
    val barLabel = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF8E95A5)
    val activeChipBg = if (followGlobal) MaterialTheme.colorScheme.primary else Color(0xFF1976D2)
    val activeChipFg = if (followGlobal) MaterialTheme.colorScheme.onPrimary else Color.White
    val inactiveChipBg = if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHighest else Color(0xFF2B303C)
    val inactiveChipFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else Color.White
    Surface(
        color = barSurface,
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, barBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "A-B LOOP:",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = barLabel
            )

            // Point A Button
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (pointA != null) activeChipBg else inactiveChipBg,
                modifier = Modifier.clickable { onSetPointA() }
            ) {
                Text(
                    text = if (pointA != null) "A: ${formatMediaDuration(pointA)}" else "Set A",
                    color = if (pointA != null) activeChipFg else inactiveChipFg,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Point B Button
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (pointB != null) activeChipBg else inactiveChipBg,
                modifier = Modifier.clickable { onSetPointB() }
            ) {
                Text(
                    text = if (pointB != null) "B: ${formatMediaDuration(pointB)}" else "Set B",
                    color = if (pointB != null) activeChipFg else inactiveChipFg,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (pointA != null || pointB != null) {
                IconButton(
                    onClick = onClearLoop,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear A-B Loop",
                        tint = barLabel,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
