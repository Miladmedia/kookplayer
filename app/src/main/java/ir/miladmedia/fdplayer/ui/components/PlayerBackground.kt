package ir.miladmedia.fdplayer.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import ir.miladmedia.fdplayer.domain.model.PlayerBackgroundStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun PlayerBackground(
    style: PlayerBackgroundStyle,
    customImageUri: String?,
    artUri: String?,
    dominantColors: List<Int>,
    isPlaying: Boolean,
    micRhythmActive: Boolean,
    micAmplitude: Float,
    modifier: Modifier = Modifier
) {
    when (style) {
        PlayerBackgroundStyle.LAVA_LAMP -> {
            LavaLampBackground(
                dominantColors = dominantColors,
                isPlaying = isPlaying,
                micRhythmActive = micRhythmActive,
                micAmplitude = micAmplitude,
                modifier = modifier
            )
        }

        PlayerBackgroundStyle.STATIC_ALBUM_ART -> {
            StaticImageBackdrop(
                imageModel = artUri,
                dominantColors = dominantColors,
                blurRadius = 18.dp,
                modifier = modifier
            )
        }

        PlayerBackgroundStyle.CUSTOM_IMAGE -> {
            StaticImageBackdrop(
                imageModel = customImageUri ?: artUri,
                dominantColors = dominantColors,
                blurRadius = 0.dp,
                modifier = modifier
            )
        }

        PlayerBackgroundStyle.STATIC_GRADIENT -> {
            StaticGradientBackdrop(
                dominantColors = dominantColors,
                modifier = modifier
            )
        }

        PlayerBackgroundStyle.ANIMATED_WAVES -> {
            AnimatedWavesBackdrop(
                dominantColors = dominantColors,
                isPlaying = isPlaying,
                micAmplitude = if (micRhythmActive) micAmplitude else 0f,
                modifier = modifier
            )
        }

        PlayerBackgroundStyle.ANIMATED_AURORA -> {
            AnimatedAuroraBackdrop(
                dominantColors = dominantColors,
                isPlaying = isPlaying,
                modifier = modifier
            )
        }

        PlayerBackgroundStyle.ANIMATED_ESLIMI -> {
            AnimatedEslimiBackdrop(
                dominantColors = dominantColors,
                isPlaying = isPlaying,
                micAmplitude = if (micRhythmActive) micAmplitude else 0f,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun StaticImageBackdrop(
    imageModel: String?,
    dominantColors: List<Int>,
    blurRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    if (imageModel.isNullOrBlank()) {
        StaticGradientBackdrop(dominantColors = dominantColors, modifier = modifier)
        return
    }
    Box(modifier = modifier.fillMaxSize()) {
        SubcomposeAsyncImage(
            model = imageModel,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier),
            error = {
                StaticGradientBackdrop(dominantColors = dominantColors)
            }
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.28f),
                            Color.Black.copy(alpha = 0.65f)
                        )
                    )
                )
        )
    }
}

@Composable
private fun StaticGradientBackdrop(
    dominantColors: List<Int>,
    modifier: Modifier = Modifier
) {
    val bg = MaterialTheme.colorScheme.background
    val c1 = dominantColors.getOrNull(0)?.let { Color(it).copy(alpha = 0.55f) }
        ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val c2 = dominantColors.getOrNull(1)?.let { Color(it).copy(alpha = 0.45f) }
        ?: MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(bg, c1, c2, bg)
                )
            )
    )
}

@Composable
private fun AnimatedWavesBackdrop(
    dominantColors: List<Int>,
    isPlaying: Boolean,
    micAmplitude: Float,
    modifier: Modifier = Modifier
) {
    val bg = MaterialTheme.colorScheme.background
    val c1 = dominantColors.getOrNull(0)?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val c2 = dominantColors.getOrNull(1)?.let { Color(it) } ?: MaterialTheme.colorScheme.secondary

    val transition = rememberInfiniteTransition(label = "waves")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 4200 else 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val ampScale by animateFloatAsState(
        targetValue = (if (isPlaying) 1.0f else 0.35f) + micAmplitude * 0.9f,
        animationSpec = tween(250),
        label = "wave_amp"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
    ) {
        val w = size.width
        val h = size.height
        val layers = 4
        for (layer in 0 until layers) {
            val baseY = h * (0.45f + layer * 0.12f)
            val amplitude = h * (0.045f + layer * 0.015f) * ampScale
            val freq = 1.6f + layer * 0.5f
            val layerPhase = phase + layer * 1.1f
            val path = Path().apply {
                moveTo(0f, h)
                lineTo(0f, baseY)
                var x = 0f
                val step = 18f
                while (x <= w + step) {
                    val norm = x / w
                    val y = baseY + sin(norm * freq * 2f * PI.toFloat() + layerPhase) * amplitude
                    lineTo(x, y)
                    x += step
                }
                lineTo(w, h)
                close()
            }
            val color = if (layer % 2 == 0) c1 else c2
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        color.copy(alpha = 0.24f - layer * 0.03f),
                        color.copy(alpha = 0.04f)
                    ),
                    startY = baseY - amplitude,
                    endY = h
                )
            )
        }
    }
}

@Composable
private fun AnimatedAuroraBackdrop(
    dominantColors: List<Int>,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = MaterialTheme.colorScheme.background
    val c1 = dominantColors.getOrNull(0)?.let { Color(it) } ?: Color(0xFF48E5C2)
    val c2 = dominantColors.getOrNull(1)?.let { Color(it) } ?: Color(0xFF7F5AF0)
    val c3 = dominantColors.getOrNull(2)?.let { Color(it) } ?: MaterialTheme.colorScheme.secondary

    val transition = rememberInfiniteTransition(label = "aurora")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isPlaying) 7000 else 13000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora_drift"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
    ) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(c1.copy(alpha = 0.42f), Color.Transparent),
                center = Offset(w * (0.2f + 0.6f * drift), h * 0.25f),
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = Offset(w * (0.2f + 0.6f * drift), h * 0.25f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(c2.copy(alpha = 0.38f), Color.Transparent),
                center = Offset(w * (0.85f - 0.55f * drift), h * 0.55f),
                radius = w * 0.9f
            ),
            radius = w * 0.9f,
            center = Offset(w * (0.85f - 0.55f * drift), h * 0.55f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(c3.copy(alpha = 0.30f), Color.Transparent),
                center = Offset(w * 0.5f, h * (0.75f - 0.2f * drift)),
                radius = w * 0.8f
            ),
            radius = w * 0.8f,
            center = Offset(w * 0.5f, h * (0.75f - 0.2f * drift))
        )
    }
}

@Composable
private fun AnimatedEslimiBackdrop(
    dominantColors: List<Int>,
    isPlaying: Boolean,
    micAmplitude: Float,
    modifier: Modifier = Modifier
) {
    val bg = MaterialTheme.colorScheme.background
    val c1 = dominantColors.getOrNull(0)?.let { Color(it) } ?: Color(0xFF48E5C2)
    val c2 = dominantColors.getOrNull(1)?.let { Color(it) } ?: Color(0xFFF2C94C)

    val transition = rememberInfiniteTransition(label = "eslimi")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isPlaying) 28000 else 55000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "eslimi_rotate"
    )
    val pulse by animateFloatAsState(
        targetValue = 1f + (if (isPlaying) 0.06f else 0f) + micAmplitude * 0.14f,
        animationSpec = tween(260),
        label = "eslimi_pulse"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(c1.copy(alpha = 0.22f), bg)
                )
            )
    ) {
        val center = Offset(size.width / 2f, size.height * 0.42f)
        val baseRadius = size.minDimension * 0.42f * pulse

        rotate(degrees = angle, pivot = center) {
            val petals = 12
            for (i in 0 until petals) {
                val theta = (i * 2.0 * PI / petals)
                val px = center.x + (cos(theta) * baseRadius * 0.55f).toFloat()
                val py = center.y + (sin(theta) * baseRadius * 0.55f).toFloat()
                drawCircle(
                    color = c1.copy(alpha = 0.16f),
                    radius = baseRadius * 0.36f,
                    center = Offset(px, py),
                    style = Stroke(width = 2.5f)
                )
            }
            drawCircle(
                color = c2.copy(alpha = 0.18f),
                radius = baseRadius * 0.92f,
                center = center,
                style = Stroke(width = 3f)
            )
            drawCircle(
                color = c1.copy(alpha = 0.22f),
                radius = baseRadius * 0.62f,
                center = center,
                style = Stroke(width = 2f)
            )
        }
    }
}
