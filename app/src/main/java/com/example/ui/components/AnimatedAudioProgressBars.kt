package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.datastore.ProgressBarPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private val EQ_BASE_WEIGHTS = floatArrayOf(
    0.35f, 0.62f, 0.88f, 0.50f, 0.94f, 0.42f, 0.78f, 0.98f,
    0.58f, 0.84f, 0.46f, 0.92f, 0.68f, 0.52f, 0.88f, 0.44f,
    0.76f, 0.96f, 0.60f, 0.82f, 0.48f, 0.72f, 0.86f, 0.54f,
    0.74f, 0.40f, 0.64f, 0.36f
)

/**
 * Full-width interactive animated audio progress scrubber supporting all 10 kinetic & cute
 * CodeMyUI / Anime.js-inspired ProgressBarPreset styles with spring thumb feedback.
 */
@Composable
fun StyledAudioProgressBar(
    progress: Float,
    preset: ProgressBarPreset,
    accentColor: Color,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true
) {
    val clamped = progress.coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentEnabled by rememberUpdatedState(enabled)

    val infiniteTransition = rememberInfiniteTransition(label = "audio_progress_kinetic")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "progress_phase"
    )
    val slowWavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "progress_slow_wave_phase"
    )
    val slowPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "progress_slow_phase"
    )

    val motionStrength by animateFloatAsState(
        targetValue = if (isPlaying || isDragging) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "motion_strength"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.28f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "thumb_spring_scale"
    )

    val horizontalInsetDp = 12.dp

    Box(
        modifier = modifier
            .height(42.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
                if (enabled) {
                    setProgress { target ->
                        val next = target.coerceIn(0f, 1f)
                        currentOnValueChange(next)
                        currentOnFinished()
                        true
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (!currentEnabled) return@detectTapGestures
                    val insetPx = horizontalInsetDp.toPx()
                    val usable = (size.width - insetPx * 2f).coerceAtLeast(1f)
                    val frac = ((offset.x - insetPx) / usable).coerceIn(0f, 1f)
                    currentOnValueChange(frac)
                    currentOnFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        if (!currentEnabled) return@detectHorizontalDragGestures
                        isDragging = true
                        val insetPx = horizontalInsetDp.toPx()
                        val usable = (size.width - insetPx * 2f).coerceAtLeast(1f)
                        val frac = ((startOffset.x - insetPx) / usable).coerceIn(0f, 1f)
                        currentOnValueChange(frac)
                    },
                    onHorizontalDrag = { change, _ ->
                        if (!currentEnabled) return@detectHorizontalDragGestures
                        change.consume()
                        val insetPx = horizontalInsetDp.toPx()
                        val usable = (size.width - insetPx * 2f).coerceAtLeast(1f)
                        val frac = ((change.position.x - insetPx) / usable).coerceIn(0f, 1f)
                        currentOnValueChange(frac)
                    },
                    onDragEnd = {
                        if (isDragging) {
                            isDragging = false
                            currentOnFinished()
                        }
                    },
                    onDragCancel = {
                        if (isDragging) {
                            isDragging = false
                            currentOnFinished()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawStyledProgressBar(
                preset = preset,
                progress = clamped,
                accentColor = accentColor,
                phase = phase,
                slowWavePhase = slowWavePhase,
                slowPhase = slowPhase,
                motionStrength = motionStrength,
                thumbScale = thumbScale,
                horizontalInsetPx = horizontalInsetDp.toPx(),
                isMiniPreview = false
            )
        }
    }
}

/**
 * Live animated miniature preview card for Settings -> Music Studio and in-player Studio sheet.
 */
@Composable
fun MiniProgressBarPreview(
    preset: ProgressBarPreset,
    accent: Color,
    modifier: Modifier = Modifier,
    height: Dp = 24.dp,
    sampleProgress: Float = 0.64f
) {
    val infiniteTransition = rememberInfiniteTransition(label = "mini_preview_${preset.name}")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mini_phase"
    )
    val slowWavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mini_slow_wave_phase"
    )
    val slowPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mini_slow_phase"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        drawStyledProgressBar(
            preset = preset,
            progress = sampleProgress,
            accentColor = accent,
            phase = phase,
            slowWavePhase = slowWavePhase,
            slowPhase = slowPhase,
            motionStrength = 0.85f,
            thumbScale = 1f,
            horizontalInsetPx = 8.dp.toPx(),
            isMiniPreview = true
        )
    }
}

private fun DrawScope.drawStyledProgressBar(
    preset: ProgressBarPreset,
    progress: Float,
    accentColor: Color,
    phase: Float,
    slowWavePhase: Float,
    slowPhase: Float,
    motionStrength: Float,
    thumbScale: Float,
    horizontalInsetPx: Float,
    isMiniPreview: Boolean
) {
    val startX = horizontalInsetPx
    val endX = (size.width - horizontalInsetPx).coerceAtLeast(startX + 1f)
    val trackW = (endX - startX).coerceAtLeast(1f)
    val cy = size.height / 2f
    val activeW = (trackW * progress).coerceIn(0f, trackW)
    val headX = startX + activeW
    val scale = if (isMiniPreview) 0.72f else 1f
    val inactiveColor = Color.White.copy(alpha = 0.18f)

    when (preset) {
        ProgressBarPreset.WAVE_PILL -> {
            // 1. Liquid Squiggle — Android/CodeMyUI animated sine-wave ribbon that flattens when paused
            val strokeW = (4.2f * scale).dp.toPx()
            // Inactive straight dashed/subtle rail ahead of playhead
            if (headX < endX) {
                drawLine(
                    color = inactiveColor,
                    start = Offset(headX, cy),
                    end = Offset(endX, cy),
                    strokeWidth = (3f * scale).dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            if (activeW > 1f) {
                val amplitude = (4.8f * scale).dp.toPx() * motionStrength
                val wavelength = (22f * scale).dp.toPx().coerceAtLeast(8f)
                val step = 3f
                val path = Path()
                var x = startX
                var first = true
                while (x <= headX) {
                    val distFromEdge = minOf(x - startX, headX - x)
                    val edgeTaper = (distFromEdge / (8f * scale).dp.toPx()).coerceIn(0f, 1f)
                    val y = cy + sin(((x - startX) / wavelength) * 2.0 * PI - phase).toFloat() * amplitude * edgeTaper
                    if (first) {
                        path.moveTo(x, y)
                        first = false
                    } else {
                        path.lineTo(x, y)
                    }
                    x += step
                }
                path.lineTo(headX, cy)
                // Soft glow behind wave
                drawPath(
                    path = path,
                    color = accentColor.copy(alpha = 0.30f),
                    style = Stroke(width = strokeW * 2.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(accentColor.copy(alpha = 0.75f), accentColor, Color.White.copy(alpha = 0.92f)),
                        startX = startX,
                        endX = endX
                    ),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            // Capsule pill playhead with spring pop
            val pillW = (6f * scale * thumbScale).dp.toPx()
            val pillH = (18f * scale * thumbScale).dp.toPx()
            drawRoundRect(
                color = accentColor.copy(alpha = 0.35f),
                topLeft = Offset(headX - pillW * 0.85f, cy - pillH * 0.62f),
                size = Size(pillW * 1.7f, pillH * 1.24f),
                cornerRadius = CornerRadius(pillW, pillW)
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(headX - pillW / 2f, cy - pillH / 2f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillW / 2f, pillW / 2f)
            )
        }

        ProgressBarPreset.CUTE_CAT_WALK -> {
            // 2. Kawaii Cat Walk — Cute kitty face riding along a soft pastel paw-print trail!
            val pastelPink = Color(0xFFFF9EC4)
            val creamWhite = Color(0xFFFFF8FA)
            val railH = (3.5f * scale).dp.toPx()
            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(startX, cy - railH / 2f),
                size = Size(trackW, railH),
                cornerRadius = CornerRadius(railH / 2f, railH / 2f)
            )
            if (activeW > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(pastelPink, accentColor),
                        startX = startX,
                        endX = endX
                    ),
                    topLeft = Offset(startX, cy - railH / 2f),
                    size = Size(activeW, railH),
                    cornerRadius = CornerRadius(railH / 2f, railH / 2f)
                )
            }
            // Tiny glowing paw prints behind the kitty
            val pawStep = (20f * scale).dp.toPx().coerceAtLeast(12f)
            var px = startX + pawStep * 0.5f
            var pawIdx = 0
            while (px < headX - (12f * scale).dp.toPx()) {
                val py = cy + if (pawIdx % 2 == 0) -(4.2f * scale).dp.toPx() else (4.2f * scale).dp.toPx()
                val padR = (2.1f * scale).dp.toPx()
                val pawAlpha = (0.45f + 0.45f * sin(phase - pawIdx * 0.7f).coerceAtLeast(0f)).coerceIn(0.35f, 0.95f)
                val pawColor = pastelPink.copy(alpha = pawAlpha)
                drawCircle(pawColor, radius = padR, center = Offset(px, py))
                val toeR = (1.0f * scale).dp.toPx()
                drawCircle(pawColor, radius = toeR, center = Offset(px - padR * 0.9f, py - padR * 0.9f))
                drawCircle(pawColor, radius = toeR, center = Offset(px, py - padR * 1.25f))
                drawCircle(pawColor, radius = toeR, center = Offset(px + padR * 0.9f, py - padR * 0.9f))
                px += pawStep
                pawIdx++
            }

            // Bouncing Kawaii Kitty Head at playhead
            val bounceY = -abs(sin(phase)) * (3.2f * scale).dp.toPx() * motionStrength
            val headR = (8.8f * scale * thumbScale).dp.toPx()
            val ky = cy + bounceY
            val earWiggle = sin(phase * 2f) * (1.2f * scale).dp.toPx() * motionStrength

            // Soft aura behind kitty
            drawCircle(
                color = pastelPink.copy(alpha = 0.28f),
                radius = headR * 1.38f,
                center = Offset(headX, ky)
            )
            // Left & Right triangular cat ears
            val leftEar = Path().apply {
                moveTo(headX - headR * 0.82f, ky - headR * 0.15f)
                lineTo(headX - headR * 0.88f + earWiggle * 0.35f, ky - headR * 1.22f)
                lineTo(headX - headR * 0.12f, ky - headR * 0.72f)
                close()
            }
            val rightEar = Path().apply {
                moveTo(headX + headR * 0.82f, ky - headR * 0.15f)
                lineTo(headX + headR * 0.88f - earWiggle * 0.35f, ky - headR * 1.22f)
                lineTo(headX + headR * 0.12f, ky - headR * 0.72f)
                close()
            }
            drawPath(leftEar, color = creamWhite)
            drawPath(rightEar, color = creamWhite)

            // Inner pink ears
            val leftInnerEar = Path().apply {
                moveTo(headX - headR * 0.66f, ky - headR * 0.30f)
                lineTo(headX - headR * 0.72f + earWiggle * 0.25f, ky - headR * 0.95f)
                lineTo(headX - headR * 0.28f, ky - headR * 0.64f)
                close()
            }
            val rightInnerEar = Path().apply {
                moveTo(headX + headR * 0.66f, ky - headR * 0.30f)
                lineTo(headX + headR * 0.72f - earWiggle * 0.25f, ky - headR * 0.95f)
                lineTo(headX + headR * 0.28f, ky - headR * 0.64f)
                close()
            }
            drawPath(leftInnerEar, color = pastelPink)
            drawPath(rightInnerEar, color = pastelPink)

            // Kitty head oval
            drawCircle(color = creamWhite, radius = headR, center = Offset(headX, ky))
            drawCircle(
                color = pastelPink.copy(alpha = 0.85f),
                radius = headR,
                center = Offset(headX, ky),
                style = Stroke(width = (1.3f * scale).dp.toPx())
            )
            // Rosy cheeks
            drawCircle(
                color = pastelPink.copy(alpha = 0.55f),
                radius = headR * 0.22f,
                center = Offset(headX - headR * 0.52f, ky + headR * 0.18f)
            )
            drawCircle(
                color = pastelPink.copy(alpha = 0.55f),
                radius = headR * 0.22f,
                center = Offset(headX + headR * 0.52f, ky + headR * 0.18f)
            )
            // Cute eyes (blink briefly near end of cycle)
            val isBlinking = slowPhase > 0.90f && slowPhase < 0.96f
            val eyeColor = Color(0xFF2B2230)
            if (isBlinking) {
                drawLine(
                    color = eyeColor,
                    start = Offset(headX - headR * 0.45f, ky - headR * 0.05f),
                    end = Offset(headX - headR * 0.18f, ky - headR * 0.05f),
                    strokeWidth = (1.3f * scale).dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = eyeColor,
                    start = Offset(headX + headR * 0.18f, ky - headR * 0.05f),
                    end = Offset(headX + headR * 0.45f, ky - headR * 0.05f),
                    strokeWidth = (1.3f * scale).dp.toPx(),
                    cap = StrokeCap.Round
                )
            } else {
                drawCircle(eyeColor, radius = headR * 0.14f, center = Offset(headX - headR * 0.32f, ky - headR * 0.08f))
                drawCircle(eyeColor, radius = headR * 0.14f, center = Offset(headX + headR * 0.32f, ky - headR * 0.08f))
                // Tiny eye catchlights
                drawCircle(Color.White, radius = headR * 0.05f, center = Offset(headX - headR * 0.36f, ky - headR * 0.12f))
                drawCircle(Color.White, radius = headR * 0.05f, center = Offset(headX + headR * 0.28f, ky - headR * 0.12f))
            }
            // Tiny pink nose
            drawCircle(Color(0xFFFF6B9D), radius = headR * 0.10f, center = Offset(headX, ky + headR * 0.16f))
        }

        ProgressBarPreset.STAR_HOPPER -> {
            // 3. Starlight Hopper — Bouncing pastel star buddy along a rainbow cloud ribbon!
            val rainbowColors = listOf(
                Color(0xFFFF8FAB),
                Color(0xFFFFC875),
                Color(0xFFA0E7E5),
                Color(0xFFB4A7FF)
            )
            val railH = (6.5f * scale).dp.toPx()
            val railR = CornerRadius(railH / 2f, railH / 2f)
            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(startX, cy - railH / 2f),
                size = Size(trackW, railH),
                cornerRadius = railR
            )
            if (activeW > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = rainbowColors,
                        startX = startX,
                        endX = endX
                    ),
                    topLeft = Offset(startX, cy - railH / 2f),
                    size = Size(activeW, railH),
                    cornerRadius = railR
                )
                // Glossy top highlight strip
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.35f),
                    topLeft = Offset(startX + 2f, cy - railH * 0.32f),
                    size = Size((activeW - 4f).coerceAtLeast(0f), railH * 0.26f),
                    cornerRadius = railR
                )
            }
            // Twinkling trailing mini stars behind playhead (strictly integer harmonics for seamless motion)
            for (s in 1..4) {
                val sx = headX - s * (16f * scale).dp.toPx()
                if (sx > startX + 4f) {
                    val waveY = 0.7f * sin(phase + s * 1.5f) + 0.3f * sin(slowWavePhase + s * 2.1f)
                    val sy = cy + waveY * (6.2f * scale).dp.toPx() * motionStrength
                    val twinkle = (0.48f + 0.52f * abs(sin(phase + s * 1.1f)))
                    val miniR = (2.6f * scale).dp.toPx() * twinkle
                    drawFourPointSparkle(
                        center = Offset(sx, sy),
                        radius = miniR,
                        color = Color(0xFFFFF5B8).copy(alpha = twinkle)
                    )
                }
            }
            // Elastic bouncing 5-point kawaii star at playhead (integer harmonic -> zero loop snap)
            val hopY = -abs(sin(phase)) * (4.5f * scale).dp.toPx() * motionStrength
            val starCenter = Offset(headX, cy + hopY)
            val starOuterR = (10.5f * scale * thumbScale).dp.toPx()
            val starInnerR = starOuterR * 0.48f
            val spinOffset = sin(slowWavePhase) * 0.24f * motionStrength
            // Halo glow
            drawCircle(
                color = Color(0xFFFFE57F).copy(alpha = 0.32f),
                radius = starOuterR * 1.32f,
                center = starCenter
            )
            val starPath = buildStarPath(starCenter, starOuterR, starInnerR, 5, spinOffset)
            drawPath(
                path = starPath,
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFFDE7), Color(0xFFFFD54F), Color(0xFFFFA726)),
                    center = starCenter,
                    radius = starOuterR * 1.1f
                )
            )
            drawPath(
                path = starPath,
                color = Color.White.copy(alpha = 0.9f),
                style = Stroke(width = (1.1f * scale).dp.toPx(), join = StrokeJoin.Round)
            )
            // Tiny happy eyes on the star buddy
            drawCircle(Color(0xFF3E2723), radius = starOuterR * 0.09f, center = Offset(starCenter.x - starOuterR * 0.18f, starCenter.y - starOuterR * 0.02f))
            drawCircle(Color(0xFF3E2723), radius = starOuterR * 0.09f, center = Offset(starCenter.x + starOuterR * 0.18f, starCenter.y - starOuterR * 0.02f))
        }

        ProgressBarPreset.AUDIO_WAVEFORM -> {
            // 4. Dancing Equalizer — Anime.js staggered bars that bounce vibrantly near the playhead!
            val count = if (isMiniPreview) 16 else EQ_BASE_WEIGHTS.size
            val gap = (2.6f * scale).dp.toPx()
            val barW = ((trackW - gap * (count - 1)) / count).coerceAtLeast(2f)
            val maxH = size.height * (if (isMiniPreview) 0.85f else 0.72f)
            val r = CornerRadius(barW / 2f, barW / 2f)
            for (i in 0 until count) {
                val x = startX + i * (barW + gap)
                val barFrac = (i + 0.5f) / count.toFloat()
                val baseW = EQ_BASE_WEIGHTS[i % EQ_BASE_WEIGHTS.size]
                val distToHead = abs(barFrac - progress)
                val proximityBoost = exp((-distToHead * distToHead) / 0.025f)
                val harmonicWave = 0.65f * sin(phase - i * 0.55f) + 0.35f * sin(slowWavePhase * 2f + i * 1.15f)
                val liveDance = (0.72f + 0.28f * harmonicWave) * motionStrength + (1f - motionStrength) * 0.82f
                val barH = (maxH * (baseW * 0.72f + proximityBoost * 0.42f) * liveDance)
                    .coerceIn((4f * scale).dp.toPx(), maxH)
                val isFilled = barFrac <= progress
                val color = if (isFilled) {
                    if (distToHead < 0.08f) Color.White else accentColor.copy(alpha = (0.72f + proximityBoost * 0.28f).coerceIn(0f, 1f))
                } else {
                    Color.White.copy(alpha = 0.20f)
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, cy - barH / 2f),
                    size = Size(barW, barH),
                    cornerRadius = r
                )
            }
            // Crisp vertical studio playhead needle
            val needleW = (3.2f * scale * thumbScale).dp.toPx()
            val needleH = (24f * scale * thumbScale).dp.toPx()
            drawRoundRect(
                color = accentColor.copy(alpha = 0.42f),
                topLeft = Offset(headX - needleW * 1.2f, cy - needleH * 0.56f),
                size = Size(needleW * 2.4f, needleH * 1.12f),
                cornerRadius = CornerRadius(needleW, needleW)
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(headX - needleW / 2f, cy - needleH / 2f),
                size = Size(needleW, needleH),
                cornerRadius = CornerRadius(needleW / 2f, needleW / 2f)
            )
        }

        ProgressBarPreset.NEON_GLOW -> {
            // 5. Lightsaber Laser (CodeMyUI-inspired!) — Metallic hilt + pulsing dual-core neon plasma blade
            val hiltW = (18f * scale).dp.toPx()
            val hiltH = (9f * scale).dp.toPx()
            val bladeStartX = startX + hiltW * 0.85f
            val bladeEndX = endX
            val bladeTrackW = (bladeEndX - bladeStartX).coerceAtLeast(1f)
            val bladeActiveW = (bladeTrackW * progress).coerceIn(0f, bladeTrackW)
            val bladeHeadX = bladeStartX + bladeActiveW

            // Subtle unlit track
            val trackH = (3.5f * scale).dp.toPx()
            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(bladeStartX, cy - trackH / 2f),
                size = Size(bladeTrackW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )

            // Pulsing plasma blade
            if (bladeActiveW > 1f) {
                val pulse = 1f + 0.18f * sin(phase * 3f) * motionStrength
                val outerGlowH = (15f * scale).dp.toPx() * pulse
                val midGlowH = (8.5f * scale).dp.toPx() * pulse
                val coreH = (3.6f * scale).dp.toPx()

                drawRoundRect(
                    color = accentColor.copy(alpha = 0.24f),
                    topLeft = Offset(bladeStartX, cy - outerGlowH / 2f),
                    size = Size(bladeActiveW, outerGlowH),
                    cornerRadius = CornerRadius(outerGlowH / 2f, outerGlowH / 2f)
                )
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.62f),
                    topLeft = Offset(bladeStartX, cy - midGlowH / 2f),
                    size = Size(bladeActiveW, midGlowH),
                    cornerRadius = CornerRadius(midGlowH / 2f, midGlowH / 2f)
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(bladeStartX, cy - coreH / 2f),
                    size = Size(bladeActiveW, coreH),
                    cornerRadius = CornerRadius(coreH / 2f, coreH / 2f)
                )

                // Sparkling plasma tip
                val tipR = (5.5f * scale * thumbScale).dp.toPx() * pulse
                drawCircle(accentColor.copy(alpha = 0.45f), radius = tipR * 1.8f, center = Offset(bladeHeadX, cy))
                drawCircle(Color.White, radius = tipR * 0.65f, center = Offset(bladeHeadX, cy))
                // Flying laser sparks
                for (i in 0..2) {
                    val sparkProgress = ((slowPhase + i * 0.33f) % 1f)
                    val sx = bladeHeadX - sparkProgress * (16f * scale).dp.toPx()
                    val sy = cy + sin(phase * 2f + i * 2.1f) * (7f * scale).dp.toPx() * sparkProgress * motionStrength
                    val sAlpha = (1f - sparkProgress) * motionStrength
                    if (sx > bladeStartX && sAlpha > 0.05f) {
                        drawCircle(
                            color = Color.White.copy(alpha = sAlpha),
                            radius = (1.6f * scale).dp.toPx(),
                            center = Offset(sx, sy)
                        )
                    }
                }
            }

            // Metallic Lightsaber Hilt on left
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFFD1D5DB), Color(0xFF4B5563), Color(0xFF9CA3AF))),
                topLeft = Offset(startX, cy - hiltH / 2f),
                size = Size(hiltW, hiltH),
                cornerRadius = CornerRadius((2.5f * scale).dp.toPx(), (2.5f * scale).dp.toPx())
            )
            // Dark grip stripes on hilt
            val stripeW = (2.2f * scale).dp.toPx()
            for (g in 0..2) {
                val gx = startX + (3.2f * scale).dp.toPx() + g * (3.8f * scale).dp.toPx()
                drawRect(
                    color = Color(0xFF1F2937),
                    topLeft = Offset(gx, cy - hiltH * 0.42f),
                    size = Size(stripeW, hiltH * 0.84f)
                )
            }
            // Glowing activation button on hilt
            drawCircle(
                color = accentColor,
                radius = (1.8f * scale).dp.toPx(),
                center = Offset(startX + hiltW * 0.78f, cy)
            )
        }

        ProgressBarPreset.DOTTED_BEADS -> {
            // 6. Gooey Jelly Beads — Anime.js metaball droplets that elastic-swell with a wave!
            val count = if (isMiniPreview) 13 else 19
            val step = trackW / (count - 1).coerceAtLeast(1)
            // Thin connective goo bridge behind active beads
            if (activeW > 0f) {
                val bridgeH = (2.8f * scale).dp.toPx()
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.35f),
                    topLeft = Offset(startX, cy - bridgeH / 2f),
                    size = Size(activeW, bridgeH),
                    cornerRadius = CornerRadius(bridgeH / 2f, bridgeH / 2f)
                )
            }
            for (i in 0 until count) {
                val cx = startX + i * step
                val frac = i / (count - 1).toFloat()
                val filled = frac <= progress
                val dist = abs(frac - progress)
                val swell = exp((-dist * dist) / 0.015f)
                val jellyPulse = 1f + (0.11f * sin(phase - i * 0.6f) + 0.06f * sin(slowWavePhase + i * 0.9f)) * motionStrength
                val baseR = if (filled) (4.2f * scale).dp.toPx() else (2.4f * scale).dp.toPx()
                val r = baseR * (1f + swell * 0.55f) * (if (filled) jellyPulse else 1f)
                val c = if (filled) accentColor else inactiveColor
                if (filled && swell > 0.25f) {
                    drawCircle(color = accentColor.copy(alpha = 0.28f), radius = r * 1.6f, center = Offset(cx, cy))
                }
                drawCircle(color = c, radius = r, center = Offset(cx, cy))
                if (filled) {
                    // Glossy jelly highlight dot
                    drawCircle(
                        color = Color.White.copy(alpha = 0.55f),
                        radius = r * 0.32f,
                        center = Offset(cx - r * 0.28f, cy - r * 0.28f)
                    )
                }
            }
            // Glossy elastic orb thumb
            val orbR = (7.2f * scale * thumbScale).dp.toPx()
            drawCircle(accentColor.copy(alpha = 0.35f), radius = orbR * 1.45f, center = Offset(headX, cy))
            drawCircle(Color.White, radius = orbR, center = Offset(headX, cy))
            drawCircle(accentColor, radius = orbR * 0.62f, center = Offset(headX, cy))
            drawCircle(Color.White.copy(alpha = 0.8f), radius = orbR * 0.22f, center = Offset(headX - orbR * 0.22f, cy - orbR * 0.22f))
        }

        ProgressBarPreset.RETRO_TAPE -> {
            // 7. Candy Barberpole (CodeMyUI animated scrolling diagonal candy stripes!)
            val barH = (11f * scale).dp.toPx()
            val corner = CornerRadius(barH / 2f, barH / 2f)
            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(startX, cy - barH / 2f),
                size = Size(trackW, barH),
                cornerRadius = corner
            )
            if (activeW > 2f) {
                val activeRect = Rect(startX, cy - barH / 2f, headX, cy + barH / 2f)
                val clip = Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            left = activeRect.left,
                            top = activeRect.top,
                            right = activeRect.right,
                            bottom = activeRect.bottom,
                            cornerRadius = corner
                        )
                    )
                }
                clipPath(clip) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(accentColor, accentColor.copy(alpha = 0.82f), Color(0xFFFF8FAB)),
                            startX = startX,
                            endX = endX
                        ),
                        topLeft = activeRect.topLeft,
                        size = activeRect.size
                    )
                    // Scrolling animated diagonal stripes
                    val stripeSpacing = (14f * scale).dp.toPx()
                    val offsetPx = if (motionStrength > 0.35f) (slowPhase * stripeSpacing) else 0f
                    var sx = startX - barH - stripeSpacing + offsetPx
                    while (sx < headX + barH + stripeSpacing) {
                        val stripePath = Path().apply {
                            moveTo(sx, activeRect.bottom + 2f)
                            lineTo(sx + barH * 0.65f, activeRect.top - 2f)
                            lineTo(sx + barH * 0.65f + stripeSpacing * 0.42f, activeRect.top - 2f)
                            lineTo(sx + stripeSpacing * 0.42f, activeRect.bottom + 2f)
                            close()
                        }
                        drawPath(stripePath, color = Color.White.copy(alpha = 0.30f))
                        sx += stripeSpacing
                    }
                    // Glossy candy shine along top edge
                    drawRect(
                        color = Color.White.copy(alpha = 0.25f),
                        topLeft = Offset(activeRect.left, activeRect.top + 1f),
                        size = Size(activeRect.width, barH * 0.30f)
                    )
                }
            }
            // Cute candy-coated pill thumb
            val thumbR = (7.5f * scale * thumbScale).dp.toPx()
            drawCircle(Color.White, radius = thumbR, center = Offset(headX, cy))
            drawCircle(accentColor, radius = thumbR, center = Offset(headX, cy), style = Stroke(width = (2.4f * scale).dp.toPx()))
        }

        ProgressBarPreset.SEGMENTED -> {
            // 8. Cyber LED Matrix — Cascading illuminated arcade power cells
            val count = if (isMiniPreview) 14 else 22
            val gap = (3f * scale).dp.toPx()
            val segW = ((trackW - gap * (count - 1)) / count).coerceAtLeast(2f)
            val segH = (11f * scale).dp.toPx()
            val r = CornerRadius((2.8f * scale).dp.toPx(), (2.8f * scale).dp.toPx())
            val scanPos = slowPhase
            for (i in 0 until count) {
                val x = startX + i * (segW + gap)
                val frac = (i + 0.5f) / count.toFloat()
                val isFilled = frac <= progress
                val shimmer = if (isFilled) {
                    val d = abs(frac - scanPos * progress.coerceAtLeast(0.05f))
                    exp((-d * d) / 0.008f) * motionStrength
                } else 0f
                if (isFilled) {
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.26f + shimmer * 0.35f),
                        topLeft = Offset(x - 1f, cy - segH * 0.64f),
                        size = Size(segW + 2f, segH * 1.28f),
                        cornerRadius = r
                    )
                    drawRoundRect(
                        color = if (shimmer > 0.55f) Color.White else accentColor,
                        topLeft = Offset(x, cy - segH / 2f),
                        size = Size(segW, segH),
                        cornerRadius = r
                    )
                } else {
                    drawRoundRect(
                        color = inactiveColor,
                        topLeft = Offset(x, cy - segH * 0.38f),
                        size = Size(segW, segH * 0.76f),
                        cornerRadius = r
                    )
                }
            }
            val capW = (6.5f * scale * thumbScale).dp.toPx()
            val capH = (18f * scale * thumbScale).dp.toPx()
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(headX - capW / 2f, cy - capH / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(capW / 2f, capW / 2f)
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(headX - capW / 2f, cy - capH / 2f),
                size = Size(capW, capH),
                cornerRadius = CornerRadius(capW / 2f, capW / 2f),
                style = Stroke(width = (1.5f * scale).dp.toPx())
            )
        }

        ProgressBarPreset.STANDARD -> {
            // 9. Elastic Comet — Sleek gradient beam with glowing meteor tail & twinkling sparks
            val h = (4.8f * scale).dp.toPx()
            val r = CornerRadius(h / 2f, h / 2f)
            drawRoundRect(inactiveColor, Offset(startX, cy - h / 2f), Size(trackW, h), r)
            if (activeW > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(accentColor.copy(alpha = 0.35f), accentColor, Color.White.copy(alpha = 0.95f)),
                        startX = startX,
                        endX = headX.coerceAtLeast(startX + 1f)
                    ),
                    topLeft = Offset(startX, cy - h / 2f),
                    size = Size(activeW, h),
                    cornerRadius = r
                )
                // Trailing comet sparks
                for (i in 0..3) {
                    val t = ((slowPhase + i * 0.25f) % 1f)
                    val sx = headX - t * (26f * scale).dp.toPx()
                    val sy = cy + cos(phase * 2f + i * 1.7f) * (5.5f * scale).dp.toPx() * t * motionStrength
                    val alpha = (1f - t) * 0.9f * motionStrength
                    if (sx > startX && alpha > 0.05f) {
                        drawFourPointSparkle(
                            center = Offset(sx, sy),
                            radius = (2.4f * scale).dp.toPx() * (1f - t * 0.5f),
                            color = Color.White.copy(alpha = alpha)
                        )
                    }
                }
            }
            val orbR = (7.2f * scale * thumbScale).dp.toPx()
            drawCircle(accentColor.copy(alpha = 0.34f), radius = orbR * 1.65f, center = Offset(headX, cy))
            drawCircle(Color.White, radius = orbR, center = Offset(headX, cy))
            drawCircle(accentColor, radius = orbR, center = Offset(headX, cy), style = Stroke(width = (2.2f * scale).dp.toPx()))
        }

        ProgressBarPreset.MINIMAL_THIN -> {
            // 10. Heartbeat Pulse — Ultra-clean minimalist rail with animated ECG/audio-pulse wave
            val h = (2.4f * scale).dp.toPx()
            drawLine(inactiveColor, Offset(startX, cy), Offset(endX, cy), strokeWidth = h, cap = StrokeCap.Round)
            if (activeW > 1f) {
                val pulseSpan = (18f * scale).dp.toPx()
                val sweepStart = startX - pulseSpan
                val sweepEnd = headX + pulseSpan
                val pulseCenterX = sweepStart + slowPhase * (sweepEnd - sweepStart)
                // Smooth fade-in at track start and fade-out into playhead so the pulse never snaps on wrap
                val sweepEnvelope = sin(PI * slowPhase.toDouble()).toFloat().coerceIn(0f, 1f)
                val path = Path()
                var x = startX
                var first = true
                while (x <= headX) {
                    val d = (x - pulseCenterX) / (pulseSpan * 0.35f)
                    val ecg = if (abs(x - pulseCenterX) < pulseSpan && motionStrength > 0.05f) {
                        (sin(d * 2.4f) * exp(-d * d * 0.7f)) * (7.5f * scale).dp.toPx() * motionStrength * sweepEnvelope
                    } else 0f
                    val y = cy - ecg
                    if (first) {
                        path.moveTo(x, y)
                        first = false
                    } else {
                        path.lineTo(x, y)
                    }
                    x += 2.5f
                }
                path.lineTo(headX, cy)
                drawPath(
                    path = path,
                    color = accentColor.copy(alpha = 0.32f),
                    style = Stroke(width = h * 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(accentColor, Color.White),
                        startX = startX,
                        endX = endX
                    ),
                    style = Stroke(width = h * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            val dotR = (5.2f * scale * thumbScale).dp.toPx()
            val ringR = dotR * (1.25f + 0.35f * sin(phase) * motionStrength)
            drawCircle(accentColor.copy(alpha = 0.32f), radius = ringR, center = Offset(headX, cy))
            drawCircle(Color.White, radius = dotR, center = Offset(headX, cy))
        }
    }
}

private fun DrawScope.drawFourPointSparkle(
    center: Offset,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}

private fun buildStarPath(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    points: Int,
    rotationRad: Float
): Path {
    val path = Path()
    val totalVertices = points * 2
    val startAngle = -PI / 2.0 + rotationRad
    for (i in 0 until totalVertices) {
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val angle = startAngle + i * (PI / points)
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/**
 * Evaluates the normalized periodic wave displacement for styles that animate continuously.
 * All phase multipliers are strictly integer harmonics of 2*PI so f(0) == f(2*PI) with zero loop snap.
 */
internal fun seamlessProgressWaveSample(
    preset: ProgressBarPreset,
    phase: Float,
    slowWavePhase: Float,
    elementIndex: Int = 0
): Float = when (preset) {
    ProgressBarPreset.STAR_HOPPER -> -abs(sin(phase))
    ProgressBarPreset.AUDIO_WAVEFORM ->
        0.65f * sin(phase - elementIndex * 0.55f) + 0.35f * sin(slowWavePhase * 2f + elementIndex * 1.15f)
    ProgressBarPreset.DOTTED_BEADS ->
        0.11f * sin(phase - elementIndex * 0.6f) + 0.06f * sin(slowWavePhase + elementIndex * 0.9f)
    ProgressBarPreset.MINIMAL_THIN -> sin(phase)
    else -> sin(phase)
}
