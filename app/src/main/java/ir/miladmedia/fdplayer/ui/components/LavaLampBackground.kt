package ir.miladmedia.fdplayer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import ir.miladmedia.fdplayer.ui.theme.LavaAmber
import ir.miladmedia.fdplayer.ui.theme.LavaCoral
import ir.miladmedia.fdplayer.ui.theme.LavaCyan
import ir.miladmedia.fdplayer.ui.theme.LavaViolet
import kotlin.math.cos
import kotlin.math.sin

/**
 * Living lava-lamp backdrop.
 *
 * Five independently drifting blobs (instead of three) plus a slow rotating
 * sheen make the surface feel alive even when the palette has few colors.
 * Everything speeds up and breathes while music is playing, and reacts to the
 * microphone amplitude when that mode is enabled.
 */
@Composable
fun LavaLampBackground(
    dominantColors: List<Int>,
    isPlaying: Boolean,
    micRhythmActive: Boolean,
    micAmplitude: Float,
    modifier: Modifier = Modifier
) {
    val bgBase = MaterialTheme.colorScheme.background
    val paletteColors = if (dominantColors.size >= 3) {
        dominantColors.take(5).map { Color(it) }
    } else {
        listOf(LavaViolet, LavaCoral, LavaCyan, LavaAmber, LavaViolet)
    }

    // Playing makes the lamp noticeably livelier (faster drift + stronger pulse).
    val speedFactor = if (isPlaying) 1f else 1.7f

    val infiniteTransition = rememberInfiniteTransition(label = "lava_lamp")
    val phase1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween((9000 * speedFactor).toInt(), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase1"
    )
    val phase2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween((13000 * speedFactor).toInt(), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase2"
    )
    val phase3 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween((17000 * speedFactor).toInt(), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase3"
    )
    val sheen by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sheen"
    )
    val simulatedPulse by infiniteTransition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isPlaying) 1500 else 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "simulated_pulse"
    )

    val smoothedMicScale by animateFloatAsState(
        targetValue = if (micRhythmActive) (0.82f + micAmplitude * 0.75f) else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "mic_scale"
    )

    val dynamicScale = when {
        micRhythmActive -> smoothedMicScale
        isPlaying -> simulatedPulse
        else -> 0.94f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBase)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val baseRadius = minOf(w, h) * 0.46f * dynamicScale

            fun blob(
                center: Offset,
                color: Color,
                radius: Float,
                alpha: Float
            ) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            color.copy(alpha = alpha),
                            color.copy(alpha = alpha * 0.35f),
                            color.copy(alpha = 0f)
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }

            // 1 — top-left, slow orbit
            blob(
                center = Offset(
                    x = w * 0.28f + cos(phase1) * (w * 0.16f),
                    y = h * 0.24f + sin(phase1) * (h * 0.13f)
                ),
                color = paletteColors[0],
                radius = baseRadius * 1.2f,
                alpha = 0.60f
            )

            // 2 — center-right, warm core
            blob(
                center = Offset(
                    x = w * 0.74f + sin(phase2) * (w * 0.17f),
                    y = h * 0.42f + cos(phase1) * (h * 0.16f)
                ),
                color = paletteColors.getOrElse(1) { LavaCoral },
                radius = baseRadius * 1.05f,
                alpha = 0.55f
            )

            // 3 — lower-center, glow accent
            blob(
                center = Offset(
                    x = w * 0.48f + cos(phase2) * (w * 0.20f),
                    y = h * 0.74f + sin(phase3) * (h * 0.11f)
                ),
                color = paletteColors.getOrElse(2) { LavaCyan },
                radius = baseRadius * 1.25f,
                alpha = 0.50f
            )

            // 4 — bottom-left counter-drift (new)
            blob(
                center = Offset(
                    x = w * 0.14f + sin(phase3) * (w * 0.12f),
                    y = h * 0.86f + cos(phase2) * (h * 0.09f)
                ),
                color = paletteColors.getOrElse(3) { LavaAmber },
                radius = baseRadius * 0.85f,
                alpha = 0.42f
            )

            // 5 — top-right highlight (new)
            blob(
                center = Offset(
                    x = w * 0.88f + cos(phase3) * (w * 0.10f),
                    y = h * 0.10f + sin(phase2) * (h * 0.08f)
                ),
                color = paletteColors.getOrElse(4) { LavaViolet },
                radius = baseRadius * 0.75f,
                alpha = 0.38f
            )

            // Slow rotating sheen adds a glassy "liquid" highlight.
            val sheenAngle = sheen * 2f * Math.PI.toFloat()
            val sheenCenter = Offset(
                x = w * (0.5f + 0.35f * cos(sheenAngle)),
                y = h * (0.5f + 0.35f * sin(sheenAngle))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isPlaying) 0.10f else 0.05f),
                        Color.White.copy(alpha = 0f)
                    ),
                    center = sheenCenter,
                    radius = baseRadius * 1.6f
                ),
                radius = baseRadius * 1.6f,
                center = sheenCenter
            )
        }
    }
}
