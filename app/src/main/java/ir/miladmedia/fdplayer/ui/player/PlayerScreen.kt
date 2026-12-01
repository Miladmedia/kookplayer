package ir.miladmedia.fdplayer.ui.player

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import ir.miladmedia.fdplayer.R
import ir.miladmedia.fdplayer.domain.model.RepeatModeOption
import ir.miladmedia.fdplayer.ui.components.FirstTimeTipCard
import ir.miladmedia.fdplayer.ui.components.GlassCard
import ir.miladmedia.fdplayer.ui.components.LavaLampBackground
import java.util.Locale

@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val micAmplitude by viewModel.micAmplitude.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var controlsExpanded by rememberSaveable { mutableStateOf(false) }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onRecordPermissionResult(granted)
    }

    // Keep screen awake in Driving Mode
    DisposableEffect(state.isDrivingMode) {
        val window = (context as? Activity)?.window
        if (state.isDrivingMode) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val artSize by animateDpAsState(
        targetValue = if (state.isDrivingMode) 120.dp else 280.dp,
        label = "album_art_size"
    )

    val artUri = state.playback.currentTrack?.albumArtUri

    Box(modifier = Modifier.fillMaxSize()) {
        // Driving mode: the album art itself becomes the full-screen backdrop.
        if (state.isDrivingMode && !artUri.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = artUri,
                contentDescription = state.playback.currentTrack?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = {
                    LavaLampBackground(
                        dominantColors = state.playback.dominantColors,
                        isPlaying = state.playback.isPlaying,
                        micRhythmActive = state.micRhythmEnabled && state.micRhythmConsentGranted,
                        micAmplitude = micAmplitude
                    )
                }
            )
            // Scrim keeps the controls readable over any artwork.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Black.copy(alpha = 0.30f),
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
        } else {
            LavaLampBackground(
                dominantColors = state.playback.dominantColors,
                isPlaying = state.playback.isPlaying,
                micRhythmActive = state.micRhythmEnabled && state.micRhythmConsentGranted,
                micAmplitude = micAmplitude
            )
        }

        val onBackdrop = state.isDrivingMode && !artUri.isNullOrBlank()
        val primaryText = if (onBackdrop) Color.White else MaterialTheme.colorScheme.onBackground
        val secondaryText = if (onBackdrop) {
            Color.White.copy(alpha = 0.82f)
        } else {
            MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Header with Corner IconButtons (Driving Mode & Mic Rhythm)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Driving Mode corner button
                FilledIconButton(
                    onClick = { viewModel.toggleDrivingMode() },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (state.isDrivingMode) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        },
                        contentColor = if (state.isDrivingMode) {
                            MaterialTheme.colorScheme.onSecondary
                        } else {
                            primaryText
                        }
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DirectionsCar,
                        contentDescription = stringResource(
                            if (state.isDrivingMode) R.string.exit_driving_mode else R.string.driving_mode
                        )
                    )
                }

                Text(
                    text = stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.titleMedium,
                    color = primaryText
                )

                // Mic Rhythm corner button
                val micActive = state.micRhythmEnabled && state.micRhythmConsentGranted
                FilledIconButton(
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        viewModel.onMicButtonClicked(hasPerm) {
                            recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (micActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        },
                        contentColor = if (micActive) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            primaryText
                        }
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = if (micActive) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        contentDescription = stringResource(R.string.mic_rhythm)
                    )
                }
            }

            FirstTimeTipCard(
                visible = state.showFirstTimeTip && !state.isDrivingMode,
                tipText = stringResource(R.string.tip_player),
                onDismiss = { viewModel.dismissFirstTimeTip() }
            )

            // Frosted Glass Album Art Frame.
            // In driving mode the art is the full-screen backdrop, so the frame
            // is hidden and the layout gives all the space to the controls.
            if (!state.isDrivingMode) {
                AnimatedGlassAlbumArt(
                    artUri = artUri,
                    title = state.playback.currentTrack?.title,
                    isPlaying = state.playback.isPlaying,
                    size = artSize
                )
            }

            // Track Title & Artist
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                val track = state.playback.currentTrack
                Text(
                    text = track?.title ?: stringResource(R.string.no_track_playing),
                    style = if (state.isDrivingMode) {
                        MaterialTheme.typography.headlineMedium
                    } else {
                        MaterialTheme.typography.titleLarge
                    },
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = track?.artist ?: stringResource(R.string.pick_from_library),
                    style = MaterialTheme.typography.bodyMedium,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            // Time Display (replacing SeekBar per spec)
            GlassCard(
                cornerRadius = 18.dp,
                contentPadding = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatDuration(state.playback.positionMs),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "FD PLAYER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                    Text(
                        text = formatDuration(state.playback.durationMs),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Playback Controls (Expanded to ~50% height with 52dp icons in Driving Mode)
            if (state.isDrivingMode) {
                GlassCard(
                    cornerRadius = 30.dp,
                    contentPadding = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledIconButton(
                            onClick = { viewModel.skipPrevious() },
                            modifier = Modifier.size(84.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color.White.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.onBackground
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.previous_track),
                                modifier = Modifier.size(52.dp)
                            )
                        }

                        FilledIconButton(
                            onClick = { viewModel.togglePlayPause() },
                            modifier = Modifier.size(104.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = if (state.playback.isPlaying) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = stringResource(R.string.play_pause),
                                modifier = Modifier.size(52.dp)
                            )
                        }

                        FilledIconButton(
                            onClick = { viewModel.skipNext() },
                            modifier = Modifier.size(84.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color.White.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.onBackground
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.next_track),
                                modifier = Modifier.size(52.dp)
                            )
                        }
                    }
                }

                // Shuffle / Repeat stay reachable in driving mode too.
                ShuffleRepeatRow(
                    shuffleEnabled = state.playback.shuffleEnabled,
                    repeatMode = state.playback.repeatMode,
                    onToggleShuffle = { viewModel.toggleShuffle() },
                    onCycleRepeat = { viewModel.cycleRepeatMode() },
                    large = true
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.skipPrevious() },
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.previous_track),
                                tint = primaryText,
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.secondary
                                        )
                                    )
                                )
                                .border(2.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                .clickable { viewModel.togglePlayPause() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.playback.isPlaying) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = stringResource(R.string.play_pause),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(40.dp)
                            )
                        }

                        IconButton(
                            onClick = { viewModel.skipNext() },
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.next_track),
                                tint = primaryText,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    // Shuffle & Repeat are always visible on the player now.
                    ShuffleRepeatRow(
                        shuffleEnabled = state.playback.shuffleEnabled,
                        repeatMode = state.playback.repeatMode,
                        onToggleShuffle = { viewModel.toggleShuffle() },
                        onCycleRepeat = { viewModel.cycleRepeatMode() },
                        large = false
                    )

                    // Volume control
                    VolumeRow(
                        volume = state.playback.volume,
                        onVolumeChange = { viewModel.setVolume(it) }
                    )

                    // Collapsible extra options row
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { controlsExpanded = !controlsExpanded }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (controlsExpanded) {
                                Icons.Rounded.ExpandLess
                            } else {
                                Icons.Rounded.ExpandMore
                            },
                            contentDescription = stringResource(R.string.more_options),
                            tint = primaryText.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.more_options),
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryText.copy(alpha = 0.7f)
                        )
                    }

                    AnimatedVisibility(visible = controlsExpanded) {
                        GlassCard(
                            cornerRadius = 18.dp,
                            contentPadding = 8.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { viewModel.toggleShuffle() }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = stringResource(R.string.shuffle),
                                        tint = if (state.playback.shuffleEnabled) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                        }
                                    )
                                }

                                IconButton(onClick = { viewModel.cycleRepeatMode() }) {
                                    val icon = when (state.playback.repeatMode) {
                                        RepeatModeOption.ONE -> Icons.Rounded.RepeatOne
                                        else -> Icons.Rounded.Repeat
                                    }
                                    val active = state.playback.repeatMode != RepeatModeOption.OFF
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = stringResource(R.string.repeat_mode),
                                        tint = if (active) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Microphone Consent Dialog
    if (state.showMicConsentDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.onMicConsentDismissed() },
            title = { Text(text = stringResource(R.string.mic_consent_title)) },
            text = { Text(text = stringResource(R.string.mic_consent_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        viewModel.onMicConsentAccepted(hasPerm) {
                            recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                ) {
                    Text(text = stringResource(R.string.allow_and_enable))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.onMicConsentDismissed() }) {
                    Text(text = stringResource(R.string.not_now))
                }
            }
        )
    }
}

/**
 * Album art inside a frosted glass frame with a slow glassy sheen sweeping
 * across it and a gentle breathing scale while music plays.
 */
@Composable
private fun AnimatedGlassAlbumArt(
    artUri: String?,
    title: String?,
    isPlaying: Boolean,
    size: androidx.compose.ui.unit.Dp
) {
    val transition = rememberInfiniteTransition(label = "album_art")
    val sheen by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "art_sheen"
    )
    val breathe by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isPlaying) 2600 else 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "art_breathe"
    )
    val scale by animateFloatAsState(
        targetValue = if (isPlaying) breathe else 1f,
        label = "art_scale"
    )

    GlassCard(
        cornerRadius = 36.dp,
        contentPadding = 10.dp,
        modifier = Modifier.size(size + 20.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!artUri.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = artUri,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    error = { MusicNoteFallback(isDriving = false) }
                )
                // Moving glass highlight.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0f),
                                    Color.White.copy(alpha = 0.22f),
                                    Color.White.copy(alpha = 0f)
                                ),
                                start = androidx.compose.ui.geometry.Offset(
                                    x = sheen * 900f,
                                    y = 0f
                                ),
                                end = androidx.compose.ui.geometry.Offset(
                                    x = sheen * 900f + 380f,
                                    y = 900f
                                )
                            )
                        )
                )
            } else {
                MusicNoteFallback(isDriving = false)
            }
        }
    }
}

@Composable
private fun ShuffleRepeatRow(
    shuffleEnabled: Boolean,
    repeatMode: RepeatModeOption,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    large: Boolean
) {
    val iconSize = if (large) 30.dp else 24.dp
    val buttonSize = if (large) 52.dp else 44.dp
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onToggleShuffle, modifier = Modifier.size(buttonSize)) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.shuffle),
                tint = if (shuffleEnabled) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
                },
                modifier = Modifier.size(iconSize)
            )
        }
        Spacer(modifier = Modifier.width(28.dp))
        IconButton(onClick = onCycleRepeat, modifier = Modifier.size(buttonSize)) {
            val icon = when (repeatMode) {
                RepeatModeOption.ONE -> Icons.Rounded.RepeatOne
                else -> Icons.Rounded.Repeat
            }
            Icon(
                imageVector = icon,
                contentDescription = stringResource(R.string.repeat_mode),
                tint = if (repeatMode != RepeatModeOption.OFF) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
                },
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
private fun VolumeRow(
    volume: Float,
    onVolumeChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (volume <= 0.01f) Icons.Rounded.VolumeDown else Icons.Rounded.VolumeUp,
            contentDescription = stringResource(R.string.volume),
            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Slider(
            value = volume.coerceIn(0f, 1f),
            onValueChange = onVolumeChange,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.secondary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
private fun MusicNoteFallback(isDriving: Boolean) {
    Icon(
        imageVector = Icons.Rounded.MusicNote,
        contentDescription = null,
        tint = Color.White.copy(alpha = 0.85f),
        modifier = Modifier.size(if (isDriving) 56.dp else 112.dp)
    )
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
