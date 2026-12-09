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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withInfiniteAnimationFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import ir.miladmedia.fdplayer.domain.model.PlayerBackgroundStyle
import java.util.Calendar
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
        PlayerBackgroundStyle.FOREST_ROAD -> {
            ForestRoadBackdrop(
                dominantColors = dominantColors,
                isPlaying = isPlaying,
                micAmplitude = if (micRhythmActive) micAmplitude else 0f,
                modifier = modifier
            )
        }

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
private fun ForestRoadBackdrop(
    dominantColors: List<Int>,
    isPlaying: Boolean,
    micAmplitude: Float,
    modifier: Modifier = Modifier
) {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val isNight = hour >= 20 || hour < 5
    val isTwilight = hour == 5 || hour in 18..19

    val artAccent = dominantColors.getOrNull(0)?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val artSecondary = dominantColors.getOrNull(1)?.let { Color(it) } ?: MaterialTheme.colorScheme.secondary

    var roadDistance by remember { mutableFloatStateOf(0f) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, micAmplitude) {
        var lastMs = 0L
        while (true) {
            withInfiniteAnimationFrameMillis { frameMs ->
                if (lastMs == 0L) lastMs = frameMs
                val dt = ((frameMs - lastMs) / 1000f).coerceIn(0f, 0.05f)
                lastMs = frameMs
                elapsedSec += dt
                val pulse = if (isPlaying) {
                    val beat = (sin(elapsedSec * 2.8f) * 0.5f + 0.5f) * 0.45f +
                        (sin(elapsedSec * 5.6f) * 0.5f + 0.5f) * 0.25f
                    0.55f + beat + micAmplitude * 1.4f
                } else {
                    0.06f
                }
                roadDistance = (roadDistance + dt * pulse * 1.35f) % 1000f
            }
        }
    }

    val skyTop = when {
        isNight -> lerp(Color(0xFF070B19), artAccent, 0.18f)
        isTwilight -> lerp(Color(0xFF2B1B3D), artAccent, 0.25f)
        else -> lerp(Color(0xFF1D4E78), artAccent, 0.22f)
    }
    val skyHorizon = when {
        isNight -> lerp(Color(0xFF162447), artSecondary, 0.25f)
        isTwilight -> lerp(Color(0xFFE07A5F), artSecondary, 0.30f)
        else -> lerp(Color(0xFF7EC8E3), artSecondary, 0.28f)
    }
    val hillColorFar = when {
        isNight -> lerp(Color(0xFF0E1D26), artAccent, 0.20f)
        isTwilight -> lerp(Color(0xFF28363D), artAccent, 0.22f)
        else -> lerp(Color(0xFF2D6A4F), artAccent, 0.22f)
    }
    val terrainColor = when {
        isNight -> lerp(Color(0xFF0A171C), artAccent, 0.14f)
        isTwilight -> lerp(Color(0xFF1B2E28), artAccent, 0.16f)
        else -> lerp(Color(0xFF1B4332), artAccent, 0.16f)
    }
    val treeColor = when {
        isNight -> lerp(Color(0xFF102A2E), artSecondary, 0.22f)
        isTwilight -> lerp(Color(0xFF1F3D34), artSecondary, 0.20f)
        else -> lerp(Color(0xFF2D6A4F), artSecondary, 0.24f)
    }
    val asphaltColor = if (isNight) Color(0xFF141720) else Color(0xFF252932)
    val stripeColor = if (isNight) {
        lerp(Color(0xFFF2C94C), artSecondary, 0.45f)
    } else {
        Color.White.copy(alpha = 0.85f)
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Rhythm-driven hill (uphill/downhill) and curve (left/right)
        val rhythmIntensity = if (isPlaying) (0.7f + micAmplitude * 1.1f) else 0.18f
        val hillShift = sin(elapsedSec * 0.65f) * 0.045f * rhythmIntensity
        val curveShift = (sin(elapsedSec * 0.48f) * 0.16f + cos(elapsedSec * 0.92f) * 0.06f) * rhythmIntensity

        val horizonY = h * (0.41f + hillShift)
        val vanishX = w * (0.5f + curveShift)

        // 1. Sky
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(skyTop, skyHorizon),
                startY = 0f,
                endY = horizonY
            ),
            size = androidx.compose.ui.geometry.Size(w, horizonY + 12f)
        )

        // 2. Stars & Moon (Night) or Sun (Day/Twilight)
        if (isNight) {
            for (i in 0 until 26) {
                val sx = ((i * 137.5f) % 100f) / 100f * w
                val sy = ((i * 73.1f) % 100f) / 100f * (horizonY * 0.78f)
                val twinkle = 0.35f + 0.55f * (sin(elapsedSec * 2.2f + i) * 0.5f + 0.5f)
                drawCircle(
                    color = Color.White.copy(alpha = twinkle),
                    radius = if (i % 4 == 0) 2.6f else 1.5f,
                    center = Offset(sx, sy)
                )
            }
            val moonCenter = Offset(w * 0.80f, horizonY * 0.30f)
            drawCircle(
                color = Color(0xFFFFF3C4).copy(alpha = 0.92f),
                radius = 28f,
                center = moonCenter
            )
            drawCircle(
                color = skyTop,
                radius = 24f,
                center = Offset(moonCenter.x + 10f, moonCenter.y - 6f)
            )
        } else {
            val sunCenter = Offset(w * 0.76f, horizonY * (if (isTwilight) 0.72f else 0.34f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFE699).copy(alpha = 0.85f),
                        skyHorizon.copy(alpha = 0f)
                    ),
                    center = sunCenter,
                    radius = 95f
                ),
                radius = 95f,
                center = sunCenter
            )
            drawCircle(
                color = Color(0xFFFFF1B8),
                radius = 26f,
                center = sunCenter
            )
        }

        // 3. Distant forest hills
        val hillPath = Path().apply {
            moveTo(0f, horizonY + 8f)
            quadraticTo(w * 0.25f, horizonY - h * 0.06f, w * 0.52f, horizonY - h * 0.01f)
            quadraticTo(w * 0.78f, horizonY - h * 0.07f, w, horizonY + 8f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(hillPath, color = hillColorFar)

        // 4. Forest ground
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(terrainColor, terrainColor.copy(alpha = 0.95f)),
                startY = horizonY,
                endY = h
            ),
            topLeft = Offset(0f, horizonY),
            size = androidx.compose.ui.geometry.Size(w, h - horizonY)
        )

        // 5. Perspective curved asphalt road
        val roadTopHalf = w * 0.025f
        val roadBottomHalf = w * 0.44f
        val ctrlX = w * 0.5f + curveShift * w * 0.35f
        val ctrlY = horizonY + (h - horizonY) * 0.48f

        val roadPath = Path().apply {
            moveTo(vanishX - roadTopHalf, horizonY)
            quadraticTo(ctrlX - roadBottomHalf * 0.42f, ctrlY, w * 0.5f - roadBottomHalf, h)
            lineTo(w * 0.5f + roadBottomHalf, h)
            quadraticTo(ctrlX + roadBottomHalf * 0.42f, ctrlY, vanishX + roadTopHalf, horizonY)
            close()
        }
        drawPath(roadPath, color = asphaltColor)

        // Road shoulder edges
        val leftEdge = Path().apply {
            moveTo(vanishX - roadTopHalf, horizonY)
            quadraticTo(ctrlX - roadBottomHalf * 0.42f, ctrlY, w * 0.5f - roadBottomHalf, h)
        }
        val rightEdge = Path().apply {
            moveTo(vanishX + roadTopHalf, horizonY)
            quadraticTo(ctrlX + roadBottomHalf * 0.42f, ctrlY, w * 0.5f + roadBottomHalf, h)
        }
        val edgeColor = artSecondary.copy(alpha = if (isNight) 0.55f else 0.45f)
        drawPath(leftEdge, color = edgeColor, style = Stroke(width = 3.5f))
        drawPath(rightEdge, color = edgeColor, style = Stroke(width = 3.5f))

        // 6. Animated dashed center-line stripes + perspective forest trees
        val numSegments = 9
        for (i in 0 until numSegments) {
            val rawT = ((i.toFloat() / numSegments) + (roadDistance * 0.38f % 1f)) % 1f
            // Quadratic depth mapping for realistic perspective acceleration
            val t = rawT * rawT
            val nextRaw = ((rawT + 0.045f)).coerceAtMost(1f)
            val tNext = nextRaw * nextRaw

            val cx1 = bezierX(vanishX, ctrlX, w * 0.5f, t)
            val cy1 = bezierY(horizonY, ctrlY, h, t)
            val cx2 = bezierX(vanishX, ctrlX, w * 0.5f, tNext)
            val cy2 = bezierY(horizonY, ctrlY, h, tNext)

            if (tNext > t) {
                drawLine(
                    color = stripeColor.copy(alpha = (0.25f + t * 0.75f).coerceIn(0f, 1f)),
                    start = Offset(cx1, cy1),
                    end = Offset(cx2, cy2),
                    strokeWidth = (2f + t * 8f)
                )
            }

            // Trees on left and right side of the road
            val halfRoadAtT = roadTopHalf + (roadBottomHalf - roadTopHalf) * t
            val treeScale = 0.16f + t * 1.15f
            val treeHeight = h * 0.13f * treeScale
            val treeWidth = w * 0.085f * treeScale
            val offsetOut = halfRoadAtT + treeWidth * 0.85f

            drawSimplePineTree(
                cx = cx1 - offsetOut,
                baseY = cy1 + 4f,
                width = treeWidth,
                height = treeHeight,
                foliageColor = treeColor,
                alpha = (0.35f + t * 0.65f).coerceIn(0f, 1f)
            )
            drawSimplePineTree(
                cx = cx1 + offsetOut,
                baseY = cy1 + 4f,
                width = treeWidth,
                height = treeHeight,
                foliageColor = treeColor,
                alpha = (0.35f + t * 0.65f).coerceIn(0f, 1f)
            )
        }

        // Subtle readability scrim so foreground UI controls stay crisp
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.25f),
                    Color.Black.copy(alpha = 0.12f),
                    Color.Black.copy(alpha = 0.42f)
                )
            )
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSimplePineTree(
    cx: Float,
    baseY: Float,
    width: Float,
    height: Float,
    foliageColor: Color,
    alpha: Float
) {
    val trunkH = height * 0.22f
    val trunkW = width * 0.18f
    drawRect(
        color = Color(0xFF3E2723).copy(alpha = alpha),
        topLeft = Offset(cx - trunkW / 2f, baseY - trunkH),
        size = androidx.compose.ui.geometry.Size(trunkW, trunkH)
    )
    val crownBase = baseY - trunkH * 0.7f
    val lowerCrown = Path().apply {
        moveTo(cx, crownBase - height * 0.62f)
        lineTo(cx - width * 0.55f, crownBase)
        lineTo(cx + width * 0.55f, crownBase)
        close()
    }
    drawPath(lowerCrown, color = foliageColor.copy(alpha = alpha))

    val upperCrown = Path().apply {
        moveTo(cx, crownBase - height * 0.92f)
        lineTo(cx - width * 0.40f, crownBase - height * 0.36f)
        lineTo(cx + width * 0.40f, crownBase - height * 0.36f)
        close()
    }
    drawPath(upperCrown, color = foliageColor.copy(alpha = (alpha * 1.1f).coerceAtMost(1f)))
}

private fun bezierX(p0: Float, p1: Float, p2: Float, t: Float): Float {
    val u = 1f - t
    return u * u * p0 + 2f * u * t * p1 + t * t * p2
}

private fun bezierY(p0: Float, p1: Float, p2: Float, t: Float): Float {
    val u = 1f - t
    return u * u * p0 + 2f * u * t * p1 + t * t * p2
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
