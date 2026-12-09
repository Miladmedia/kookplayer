package ir.miladmedia.fdplayer.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.miladmedia.fdplayer.data.preferences.PlaybackResumeStore
import ir.miladmedia.fdplayer.domain.model.PlaybackState
import ir.miladmedia.fdplayer.domain.model.RepeatModeOption
import ir.miladmedia.fdplayer.domain.model.Track
import ir.miladmedia.fdplayer.domain.repository.AudioRepository
import ir.miladmedia.fdplayer.domain.repository.PlaybackController
import ir.miladmedia.fdplayer.domain.repository.PlaylistRepository
import ir.miladmedia.fdplayer.domain.repository.SettingsRepository
import ir.miladmedia.fdplayer.util.AppLog
import ir.miladmedia.fdplayer.widget.KookPlayerWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExoPlaybackManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val resumeStore: PlaybackResumeStore,
    private val audioRepository: AudioRepository,
    private val playlistRepository: PlaylistRepository,
    private val settingsRepository: SettingsRepository,
    private val audioEffectsManager: AudioEffectsManager
) : PlaybackController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var positionTickerJob: Job? = null

    private var lastResumeSaveAt = 0L
    private var hasQueue = false
    private var isRestoring = false

    private var activeChainIds: List<Long> = emptyList()
    private var activeChainIndex: Int = -1

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus = */ true
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    init {
        AppLog.d(TAG, "player created")
        _playbackState.update { it.copy(volume = player.volume) }
        if (player.audioSessionId > 0) {
            audioEffectsManager.attachToSession(player.audioSessionId)
        }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId > 0) {
                    audioEffectsManager.attachToSession(audioSessionId)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                AppLog.d(TAG, "onIsPlayingChanged=$isPlaying")
                _playbackState.update { it.copy(isPlaying = isPlaying) }
                KookPlayerWidgetProvider.updateAllWidgets(context, _playbackState.value)
                if (isPlaying) {
                    startPositionTicker()
                } else {
                    stopPositionTicker()
                    syncPositionSnapshot()
                    persistResumeSnapshot(force = true)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                AppLog.d(TAG, "onMediaItemTransition reason=$reason uri=${mediaItem?.localConfiguration?.uri}")
                syncCurrentTrackFromPlayer()
                syncPositionSnapshot()
                persistResumeSnapshot(force = true)
                KookPlayerWidgetProvider.updateAllWidgets(context, _playbackState.value)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                AppLog.d(TAG, "onPlaybackStateChanged=${playerStateName(playbackState)}")
                syncPositionSnapshot()
                if (playbackState == Player.STATE_ENDED) {
                    advancePlaylistChainIfNeeded()
                }
            }

            override fun onPlayerErrorChanged(error: PlaybackException?) {
                if (error != null) {
                    AppLog.e(TAG, "onPlayerErrorChanged [${error.errorCodeName}]", error)
                }
            }

            override fun onVolumeChanged(volume: Float) {
                if (volume == 0f) AppLog.d(TAG, "player muted (volume=0)")
                _playbackState.update { it.copy(volume = volume) }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _playbackState.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                val mapped = when (repeatMode) {
                    Player.REPEAT_MODE_ALL -> RepeatModeOption.ALL
                    Player.REPEAT_MODE_ONE -> RepeatModeOption.ONE
                    else -> RepeatModeOption.OFF
                }
                _playbackState.update { it.copy(repeatMode = mapped) }
            }

            override fun onPlayerError(error: PlaybackException) {
                AppLog.e(TAG, "ExoPlayer playback error [${error.errorCodeName}]: ${error.message}", error)
                _playbackState.update {
                    it.copy(
                        isPlaying = false,
                        lastError = error.localizedMessage ?: error.errorCodeName
                    )
                }
                KookPlayerWidgetProvider.updateAllWidgets(context, _playbackState.value)
            }
        })

        scope.launch {
            settingsRepository.observePreferences()
                .map { Triple(it.equalizerPresetIndex, it.audioBoostLevel, it.audioQualityEnhanceEnabled) }
                .distinctUntilChanged()
                .collect { (preset, boost, quality) ->
                    audioEffectsManager.updateSettings(preset, boost, quality)
                }
        }

        scope.launch {
            try {
                val tracks = audioRepository.refreshTracks()
                if (tracks.isNotEmpty()) restoreLastSession(tracks)
            } catch (e: Throwable) {
                AppLog.e(TAG, "initial restoreLastSession failed", e)
            }
        }
    }

    override fun playTracks(tracks: List<Track>, startIndex: Int, shuffle: Boolean) {
        activeChainIds = emptyList()
        activeChainIndex = -1
        playTracksInternal(tracks, startIndex, shuffle)
    }

    override fun playPlaylistChain(playlistIds: List<Long>, startChainIndex: Int) {
        if (playlistIds.isEmpty()) return
        val safeChainIdx = startChainIndex.coerceIn(0, playlistIds.lastIndex)
        activeChainIds = playlistIds
        activeChainIndex = safeChainIdx
        scope.launch {
            playChainAt(safeChainIdx)
        }
    }

    private suspend fun playChainAt(chainIdx: Int) {
        var idx = chainIdx
        while (idx in activeChainIds.indices) {
            val playlistId = activeChainIds[idx]
            val playlist = playlistRepository.getPlaylistById(playlistId)
            val tracks = if (playlist != null && playlist.trackIds.isNotEmpty()) {
                audioRepository.getTracksByIds(playlist.trackIds)
            } else {
                emptyList()
            }
            if (tracks.isNotEmpty()) {
                activeChainIndex = idx
                playTracksInternal(tracks, startIndex = 0, shuffle = false)
                return
            }
            idx++
        }
        activeChainIds = emptyList()
        activeChainIndex = -1
    }

    private fun advancePlaylistChainIfNeeded() {
        val nextIdx = activeChainIndex + 1
        if (activeChainIds.isNotEmpty() && nextIdx in activeChainIds.indices) {
            AppLog.i(TAG, "Advancing playback chain to index=$nextIdx")
            scope.launch {
                playChainAt(nextIdx)
            }
        }
    }

    private fun playTracksInternal(tracks: List<Track>, startIndex: Int, shuffle: Boolean) {
        if (tracks.isEmpty()) return

        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val mediaItems = tracks.map { it.toMediaItem() }

        _playbackState.update {
            it.copy(
                queue = tracks,
                currentTrack = tracks[safeIndex],
                shuffleEnabled = shuffle,
                lastError = null
            )
        }

        hasQueue = true
        player.shuffleModeEnabled = shuffle
        player.setMediaItems(mediaItems, safeIndex, 0L)
        player.prepare()
        player.play()
        persistResumeSnapshot(force = true)
        KookPlayerWidgetProvider.updateAllWidgets(context, _playbackState.value)
        ensurePlaybackServiceStarted()
    }

    override fun playOrResumeCurrent() {
        if (player.mediaItemCount > 0) {
            ensurePlaybackServiceStarted()
            if (!player.isPlaying) {
                player.play()
            }
        }
    }

    override fun playRandomFromCurrentQueue() {
        val count = player.mediaItemCount
        if (count <= 0) return
        ensurePlaybackServiceStarted()
        player.shuffleModeEnabled = true
        _playbackState.update { it.copy(shuffleEnabled = true) }
        if (count > 1) {
            val randomIndex = (0 until count).random()
            player.seekTo(randomIndex, 0L)
        }
        if (!player.isPlaying) {
            player.play()
        }
        syncCurrentTrackFromPlayer()
        persistResumeSnapshot(force = true)
        KookPlayerWidgetProvider.updateAllWidgets(context, _playbackState.value)
    }

    override fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
        } else if (player.mediaItemCount > 0) {
            playOrResumeCurrent()
        } else {
            scope.launch {
                val tracks = audioRepository.refreshTracks()
                if (tracks.isNotEmpty()) {
                    if (!restoreLastSession(tracks)) {
                        playTracks(tracks, 0, false)
                    } else {
                        playOrResumeCurrent()
                    }
                }
            }
        }
    }

    override fun seekTo(positionMs: Long) {
        val duration = player.duration.coerceAtLeast(0L)
        player.seekTo(positionMs.coerceIn(0L, duration))
        syncPositionSnapshot()
        persistResumeSnapshot(force = true)
    }

    override fun skipNext() {
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else if (activeChainIds.isNotEmpty() && activeChainIndex + 1 in activeChainIds.indices) {
            advancePlaylistChainIfNeeded()
        } else if (player.mediaItemCount > 1) {
            player.seekTo(0, 0L)
        }
    }

    override fun skipPrevious() {
        if (player.currentPosition > 3000L || !player.hasPreviousMediaItem()) {
            player.seekTo(0L)
        } else {
            player.seekToPreviousMediaItem()
        }
    }

    override fun toggleShuffle() {
        setShuffle(!player.shuffleModeEnabled)
    }

    override fun setShuffle(enabled: Boolean) {
        player.shuffleModeEnabled = enabled
        _playbackState.update { it.copy(shuffleEnabled = enabled) }
    }

    override fun cycleRepeatMode() {
        val next = when (_playbackState.value.repeatMode) {
            RepeatModeOption.OFF -> RepeatModeOption.ALL
            RepeatModeOption.ALL -> RepeatModeOption.ONE
            RepeatModeOption.ONE -> RepeatModeOption.OFF
        }
        setRepeatMode(next)
    }

    override fun setRepeatMode(mode: RepeatModeOption) {
        player.repeatMode = when (mode) {
            RepeatModeOption.OFF -> Player.REPEAT_MODE_OFF
            RepeatModeOption.ALL -> Player.REPEAT_MODE_ALL
            RepeatModeOption.ONE -> Player.REPEAT_MODE_ONE
        }
    }

    override fun setVolume(volume: Float) {
        val safe = volume.coerceIn(0f, 1f)
        try {
            player.volume = safe
            _playbackState.update { it.copy(volume = safe) }
        } catch (e: Throwable) {
            AppLog.e(TAG, "setVolume failed", e)
        }
    }

    override fun updateDominantColors(colors: List<Int>) {
        _playbackState.update { it.copy(dominantColors = colors) }
    }

    override fun restoreLastSession(tracks: List<Track>): Boolean {
        if (tracks.isEmpty() || player.mediaItemCount > 0) return false
        val snapshot = resumeStore.load() ?: return false
        val byId = tracks.associateBy { it.id }
        val restored = snapshot.queueIds.mapNotNull { byId[it] }
        if (restored.isEmpty()) return false

        val safeIndex = snapshot.index.coerceIn(0, restored.lastIndex)
        val mediaItems = restored.map { it.toMediaItem() }

        _playbackState.update {
            it.copy(
                queue = restored,
                currentTrack = restored[safeIndex],
                shuffleEnabled = snapshot.shuffle,
                repeatMode = snapshot.repeatMode,
                lastError = null
            )
        }
        try {
            isRestoring = true
            player.shuffleModeEnabled = snapshot.shuffle
            player.repeatMode = when (snapshot.repeatMode) {
                RepeatModeOption.OFF -> Player.REPEAT_MODE_OFF
                RepeatModeOption.ALL -> Player.REPEAT_MODE_ALL
                RepeatModeOption.ONE -> Player.REPEAT_MODE_ONE
            }
            player.setMediaItems(
                mediaItems,
                safeIndex,
                snapshot.positionMs.coerceAtLeast(0L)
            )
            player.prepare()
            hasQueue = true
            isRestoring = false
            syncPositionSnapshot()
            lastResumeSaveAt = System.currentTimeMillis()
            KookPlayerWidgetProvider.updateAllWidgets(context, _playbackState.value)
            AppLog.i(
                TAG,
                "restored last session: ${restored.size} items, index=$safeIndex, " +
                    "position=${snapshot.positionMs}ms"
            )
            return true
        } catch (e: Throwable) {
            isRestoring = false
            AppLog.e(TAG, "restoreLastSession failed", e)
            return false
        }
    }

    fun persistResumeSnapshot(force: Boolean) {
        if (!hasQueue || isRestoring) return
        val state = _playbackState.value
        val queue = state.queue
        if (queue.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastResumeSaveAt < RESUME_SAVE_INTERVAL_MS) return
        lastResumeSaveAt = now
        try {
            resumeStore.save(
                queueIds = queue.map { it.id },
                index = player.currentMediaItemIndex.coerceIn(0, queue.lastIndex),
                positionMs = player.currentPosition.coerceAtLeast(0L),
                shuffle = state.shuffleEnabled,
                repeatMode = state.repeatMode
            )
        } catch (e: Throwable) {
            AppLog.e(TAG, "persistResumeSnapshot failed", e)
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_TRACK_URI, contentUri)
        }
        val artworkTarget = Uri.parse(albumArtUri ?: contentUri)
        val metaBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkTarget)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(extras)
        if (durationMs > 0L) {
            metaBuilder.setDurationMs(durationMs)
        }
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.parse(contentUri))
            .setMediaMetadata(metaBuilder.build())
            .build()
    }

    private fun ensurePlaybackServiceStarted() {
        val intent = Intent(context, FDPlaybackService::class.java)
        try {
            context.startService(intent)
            AppLog.d(TAG, "startService(FDPlaybackService) requested")
        } catch (e: Throwable) {
            AppLog.e(TAG, "Failed to start FDPlaybackService", e)
        }
    }

    private fun playerStateName(state: Int): String = when (state) {
        Player.STATE_IDLE -> "IDLE"
        Player.STATE_BUFFERING -> "BUFFERING"
        Player.STATE_READY -> "READY"
        Player.STATE_ENDED -> "ENDED"
        else -> "STATE_$state"
    }

    private fun syncCurrentTrackFromPlayer() {
        val index = player.currentMediaItemIndex
        val queue = _playbackState.value.queue
        if (index in queue.indices) {
            _playbackState.update { it.copy(currentTrack = queue[index]) }
        }
    }

    private fun syncPositionSnapshot() {
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
            ?: _playbackState.value.currentTrack?.durationMs
            ?: 0L
        _playbackState.update {
            it.copy(
                positionMs = pos,
                durationMs = dur
            )
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive && player.isPlaying) {
                syncPositionSnapshot()
                persistResumeSnapshot(force = false)
                delay(500L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    companion object {
        private const val TAG = "ExoPlaybackManager"
        private const val RESUME_SAVE_INTERVAL_MS = 5_000L
        const val EXTRA_TRACK_URI = "extra_track_uri"
    }
}
