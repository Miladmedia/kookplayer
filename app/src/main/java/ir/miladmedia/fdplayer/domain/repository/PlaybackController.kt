package ir.miladmedia.fdplayer.domain.repository

import ir.miladmedia.fdplayer.domain.model.PlaybackState
import ir.miladmedia.fdplayer.domain.model.RepeatModeOption
import ir.miladmedia.fdplayer.domain.model.Track
import kotlinx.coroutines.flow.StateFlow

interface PlaybackController {
    val playbackState: StateFlow<PlaybackState>
    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false)
    fun playPlaylistChain(playlistIds: List<Long>, startChainIndex: Int = 0)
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
    fun restoreLastSession(tracks: List<Track>): Boolean
}
