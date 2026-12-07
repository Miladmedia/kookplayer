package ir.miladmedia.fdplayer.domain.repository

import ir.miladmedia.fdplayer.domain.model.PlaybackState
import ir.miladmedia.fdplayer.domain.model.RepeatModeOption
import ir.miladmedia.fdplayer.domain.model.Track
import kotlinx.coroutines.flow.StateFlow

interface PlaybackController {
    val playbackState: StateFlow<PlaybackState>
    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false)
    fun playOrResumeCurrent()
    fun playRandomFromCurrentQueue()
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun skipNext()
    fun skipPrevious()
    fun toggleShuffle()
    fun setShuffle(enabled: Boolean)
    fun cycleRepeatMode()
    fun setRepeatMode(mode: RepeatModeOption)
    fun setVolume(volume: Float)
    fun updateDominantColors(colors: List<Int>)

    /**
     * Restores the last playback session (queue, current track, position, shuffle and
     * repeat mode) without starting playback. Returns true when a session was restored.
     */
    fun restoreLastSession(tracks: List<Track>): Boolean
}
