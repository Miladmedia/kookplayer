package ir.miladmedia.fdplayer.ui.player

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.GraphicEq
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
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import ir.miladmedia.fdplayer.domain.model.EqualizerPresetOption
import ir.miladmedia.fdplayer.domain.model.PlayerBackgroundStyle
import ir.miladmedia.fdplayer.domain.model.RepeatModeOption
import ir.miladmedia.fdplayer.ui.components.FirstTimeTipCard
import ir.miladmedia.fdplayer.ui.components.GlassCard
import ir.miladmedia.fdplayer.ui.components.PlayerBackground
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val micAmplitude by viewModel.micAmplitude.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 72.dp.toPx() }

    var showBgPicker by remember { mutableStateOf(false) }
    var showEqDialog by remember { mutableStateOf(false) }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onRecordPermissionResult(granted)
    }

    val pickBgImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {
            }
            viewModel.setCustomBackgroundImageUri(uri.toString())
        }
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
        targetValue = if (state.isDrivingMode) 110.dp else 230.dp,
        label = "album_art_size"
    )

    val artUri = state.playback.currentTrack?.albumArtUri
    val effectiveBgStyle = if (state.isDrivingMode && !artUri.isNullOrBlank()) {
        PlayerBackgroundStyle.STATIC_ALBUM_ART
    } else {
        state.backgroundStyle
    }

    val isImageBackdrop = effectiveBgStyle == PlayerBackgroundStyle.FOREST_ROAD ||
        effectiveBgStyle == PlayerBackgroundStyle.STATIC_ALBUM_ART ||
        (effectiveBgStyle == PlayerBackgroundStyle.CUSTOM_IMAGE && !state.customBackgroundImageUri.isNullOrBlank())

    val primaryText = if (isImageBackdrop) Color.White else MaterialTheme.colorScheme.onBackground
    val secondaryText = if (isImageBackdrop) {
        Color.White.copy(alpha = 0.84f)
    } else {
        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f)
    }

    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetX,
        label = "swipe_drag"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        PlayerBackground(
            style = effectiveBgStyle,
            customImageUri = state.customBackgroundImageUri,
            artUri = artUri,
            dominantColors = state.playback.dominantColors,
            isPlaying = state.playback.isPlaying,
            micRhythmActive = state.micRhythmEnabled && state.micRhythmConsentGranted,
            micAmplitude = micAmplitude
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Header: Driving Mode | Bg Style | Now Playing | Equalizer | Mic Rhythm
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsCar,
                            contentDescription = stringResource(
                                if (state.isDrivingMode) R.string.exit_driving_mode else R.string.driving_mode
                            )
                        )
                    }

                    if (!state.isDrivingMode) {
                        FilledIconButton(
                            onClick = { showBgPicker = true },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color.White.copy(alpha = 0.14f),
                                contentColor = primaryText
                            ),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Wallpaper,
                                contentDescription = stringResource(R.string.player_bg_title)
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.titleMedium,
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledIconButton(
                        onClick = { showEqDialog = true },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (state.equalizerPresetIndex != 0 ||
                                state.audioBoostLevel > 0 ||
                                state.audioQualityEnhanceEnabled
                            ) {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
                            } else {
                                Color.White.copy(alpha = 0.14f)
                            },
                            contentColor = primaryText
                        ),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = stringResource(R.string.eq_and_boost_title)
                        )
                    }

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
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (micActive) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                            contentDescription = stringResource(R.string.mic_rhythm)
                        )
                    }
                }
            }

            FirstTimeTipCard(
                visible = state.showFirstTimeTip && !state.isDrivingMode,
                tipText = stringResource(R.string.tip_player),
                onDismiss = { viewModel.dismissFirstTimeTip() }
            )

            // Swipeable area (Album Art + Track Title/Artist) for Left/Right Next/Previous
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragOffsetX < -swipeThresholdPx) {
                                    viewModel.skipNext()
                                } else if (dragOffsetX > swipeThresholdPx) {
                                    viewModel.skipPrevious()
                                }
                                dragOffsetX = 0f
                            },
                            onDragCancel = { dragOffsetX = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                dragOffsetX = (dragOffsetX + dragAmount).coerceIn(-220f, 220f)
                            }
                        )
                    }
                    .graphicsLayer {
                        translationX = animatedDragOffset * 0.35f
                    }
            ) {
                if (!state.isDrivingMode) {
                    AnimatedGlassAlbumArt(
                        artUri = artUri,
                        title = state.playback.currentTrack?.title,
                        isPlaying = state.playback.isPlaying,
                        size = artSize
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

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
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track?.artist ?: stringResource(R.string.pick_from_library),
                    style = MaterialTheme.typography.bodyMedium,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            // SeekBar + Time Display
            PlaybackSeekBar(
                positionMs = state.playback.positionMs,
                durationMs = state.playback.durationMs,
                primaryText = primaryText,
                onSeekTo = { viewModel.seekTo(it) }
            )

            // Controls (Driving Mode vs Standard Mode — all controls fit on main screen)
            if (state.isDrivingMode) {
                GlassCard(
                    cornerRadius = 28.dp,
                    contentPadding = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledIconButton(
                            onClick = { viewModel.skipPrevious() },
                            modifier = Modifier.size(76.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color.White.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.onBackground
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.previous_track),
                                modifier = Modifier.size(46.dp)
                            )
                        }

                        FilledIconButton(
                            onClick = { viewModel.togglePlayPause() },
                            modifier = Modifier.size(94.dp),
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
                                modifier = Modifier.size(50.dp)
                            )
                        }

                        FilledIconButton(
                            onClick = { viewModel.skipNext() },
                            modifier = Modifier.size(76.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color.White.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.onBackground
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.next_track),
                                modifier = Modifier.size(46.dp)
                            )
                        }
                    }
                }

                // Driving mode: Shuffle, Repeat & Volume all visible
                ShuffleRepeatRow(
                    shuffleEnabled = state.playback.shuffleEnabled,
                    repeatMode = state.playback.repeatMode,
                    onToggleShuffle = { viewModel.toggleShuffle() },
                    onCycleRepeat = { viewModel.cycleRepeatMode() },
                    large = true
                )

                VolumeRow(
                    volume = state.playback.volume,
                    onVolumeChange = { viewModel.setVolume(it) },
                    large = true
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Single unified transport row: Shuffle - Prev - Play/Pause - Next - Repeat
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.toggleShuffle() },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = stringResource(R.string.shuffle),
                                tint = if (state.playback.shuffleEnabled) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    primaryText.copy(alpha = 0.65f)
                                },
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        IconButton(
                            onClick = { viewModel.skipPrevious() },
                            modifier = Modifier.size(52.dp)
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
                                .size(70.dp)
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
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        IconButton(
                            onClick = { viewModel.skipNext() },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.next_track),
                                tint = primaryText,
                                modifier = Modifier.size(34.dp)
                            )
                        }

                        val repeatIcon = when (state.playback.repeatMode) {
                            RepeatModeOption.ONE -> Icons.Rounded.RepeatOne
                            else -> Icons.Rounded.Repeat
                        }
                        val repeatActive = state.playback.repeatMode != RepeatModeOption.OFF
                        IconButton(
                            onClick = { viewModel.cycleRepeatMode() },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = repeatIcon,
                                contentDescription = stringResource(R.string.repeat_mode),
                                tint = if (repeatActive) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    primaryText.copy(alpha = 0.65f)
                                },
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Volume control always visible on main screen
                    VolumeRow(
                        volume = state.playback.volume,
                        onVolumeChange = { viewModel.setVolume(it) },
                        large = false
                    )
                }
            }
        }
    }

    // Background Style Picker Dialog
    if (showBgPicker) {
        val bgOptions = listOf(
            PlayerBackgroundStyle.FOREST_ROAD to stringResource(R.string.bg_style_forest_road),
            PlayerBackgroundStyle.LAVA_LAMP to stringResource(R.string.bg_style_lava_lamp),
            PlayerBackgroundStyle.STATIC_ALBUM_ART to stringResource(R.string.bg_style_static_art),
            PlayerBackgroundStyle.STATIC_GRADIENT to stringResource(R.string.bg_style_static_gradient),
            PlayerBackgroundStyle.ANIMATED_WAVES to stringResource(R.string.bg_style_waves),
            PlayerBackgroundStyle.ANIMATED_AURORA to stringResource(R.string.bg_style_aurora),
            PlayerBackgroundStyle.ANIMATED_ESLIMI to stringResource(R.string.bg_style_eslimi),
            PlayerBackgroundStyle.CUSTOM_IMAGE to stringResource(R.string.bg_style_custom_image)
        )
        AlertDialog(
            onDismissRequest = { showBgPicker = false },
            title = { Text(stringResource(R.string.player_bg_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        bgOptions.forEach { (style, label) ->
                            FilterChip(
                                selected = state.backgroundStyle == style,
                                onClick = {
                                    if (style == PlayerBackgroundStyle.CUSTOM_IMAGE) {
                                        pickBgImageLauncher.launch(arrayOf("image/*"))
                                    } else {
                                        viewModel.setBackgroundStyle(style)
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    if (state.backgroundStyle == PlayerBackgroundStyle.CUSTOM_IMAGE) {
                        TextButton(onClick = { pickBgImageLauncher.launch(arrayOf("image/*")) }) {
                            Text(stringResource(R.string.pick_custom_bg_image))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBgPicker = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    // Equalizer & Audio Boost Dialog
    if (showEqDialog) {
        val eqOptions = listOf(
            EqualizerPresetOption.NORMAL to stringResource(R.string.eq_normal),
            EqualizerPresetOption.DOLBY_ATMOS to stringResource(R.string.eq_dolby_atmos),
            EqualizerPresetOption.BASS_BOOST to stringResource(R.string.eq_bass_boost),
            EqualizerPresetOption.POP to stringResource(R.string.eq_pop),
            EqualizerPresetOption.ROCK to stringResource(R.string.eq_rock),
            EqualizerPresetOption.CLASSICAL to stringResource(R.string.eq_classical),
            EqualizerPresetOption.VOCAL to stringResource(R.string.eq_vocal),
            EqualizerPresetOption.CLARITY to stringResource(R.string.eq_clarity)
        )
        AlertDialog(
            onDismissRequest = { showEqDialog = false },
            title = { Text(stringResource(R.string.eq_and_boost_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.eq_preset_label),
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        eqOptions.forEach { (preset, label) ->
                            FilterChip(
                                selected = state.equalizerPresetIndex == preset.index,
                                onClick = { viewModel.setEqualizerPreset(preset.index) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.audio_quality_enhance),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = state.audioQualityEnhanceEnabled,
                            onCheckedChange = { viewModel.setAudioQualityEnhance(it) }
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.audio_volume_boost),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "+${state.audioBoostLevel}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Slider(
                            value = state.audioBoostLevel.toFloat(),
                            onValueChange = { viewModel.setAudioBoostLevel(it.toInt()) },
                            valueRange = 0f..100f
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEqDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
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

@Composable
private fun PlaybackSeekBar(
    positionMs: Long,
    durationMs: Long,
    primaryText: Color,
    onSeekTo: (Long) -> Unit
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(0f) }

    val displayedMs = if (isDragging) {
        dragPosition.toLong()
    } else {
        positionMs.coerceIn(0L, safeDuration)
    }

    GlassCard(
        cornerRadius = 18.dp,
        contentPadding = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Slider(
                value = displayedMs.toFloat(),
                onValueChange = {
                    isDragging = true
                    dragPosition = it
                },
                onValueChangeFinished = {
                    onSeekTo(dragPosition.toLong())
                    isDragging = false
                },
                valueRange = 0f..safeDuration.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.secondary,
                    activeTrackColor = MaterialTheme.colorScheme.secondary,
                    inactiveTrackColor = primaryText.copy(alpha = 0.25f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDuration(displayedMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = formatDuration(durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
            }
        }
    }
}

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
    val scale by animateFloatAsState(
        targetValue = if (isPlaying) 1.02f else 0.96f,
        animationSpec = tween(durationMillis = 550),
        label = "art_scale"
    )

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(30.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .border(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.14f)
                    )
                ),
                shape = RoundedCornerShape(30.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!artUri.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = artUri,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = { PlaceholderArtwork() }
            )
        } else {
            PlaceholderArtwork()
        }

        if (isPlaying) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colorStops = arrayOf(
                                (sheen - 0.3f).coerceIn(0f, 1f) to Color.Transparent,
                                sheen.coerceIn(0f, 1f) to Color.White.copy(alpha = 0.14f),
                                (sheen + 0.3f).coerceIn(0f, 1f) to Color.Transparent
                            )
                        )
                    )
            )
        }
    }
}

@Composable
private fun PlaceholderArtwork() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(84.dp)
        )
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
    val iconSize = if (large) 30.dp else 22.dp
    GlassCard(
        cornerRadius = 18.dp,
        contentPadding = if (large) 10.dp else 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleShuffle)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.shuffle),
                    tint = if (shuffleEnabled) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    },
                    modifier = Modifier.size(iconSize)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.shuffle),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (shuffleEnabled) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    }
                )
            }

            val repeatIcon = when (repeatMode) {
                RepeatModeOption.ONE -> Icons.Rounded.RepeatOne
                else -> Icons.Rounded.Repeat
            }
            val repeatActive = repeatMode != RepeatModeOption.OFF
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onCycleRepeat)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = repeatIcon,
                    contentDescription = stringResource(R.string.repeat_mode),
                    tint = if (repeatActive) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    },
                    modifier = Modifier.size(iconSize)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.repeat_mode),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (repeatActive) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    }
                )
            }
        }
    }
}

@Composable
private fun VolumeRow(
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    large: Boolean = false
) {
    GlassCard(
        cornerRadius = 18.dp,
        contentPadding = if (large) 12.dp else 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.VolumeDown,
                contentDescription = stringResource(R.string.volume),
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                modifier = Modifier.size(if (large) 28.dp else 20.dp)
            )
            Slider(
                value = volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.secondary,
                    activeTrackColor = MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
                    .height(if (large) 36.dp else 28.dp)
            )
            Icon(
                imageVector = Icons.Rounded.VolumeUp,
                contentDescription = stringResource(R.string.volume),
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(if (large) 28.dp else 20.dp)
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
