package ir.miladmedia.fdplayer.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.miladmedia.fdplayer.data.preferences.TipsPreferences
import ir.miladmedia.fdplayer.domain.model.Playlist
import ir.miladmedia.fdplayer.domain.model.Track
import ir.miladmedia.fdplayer.domain.repository.AudioRepository
import ir.miladmedia.fdplayer.domain.repository.PlaybackController
import ir.miladmedia.fdplayer.domain.repository.PlaylistRepository
import ir.miladmedia.fdplayer.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val tracks: List<Track> = emptyList(),
    val filteredTracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: Int = 0, // 0: All Songs, 1: Albums, 2: Artists, 3: Folders
    val selectedTrackIds: Set<Long> = emptySet(),
    val showFirstTimeTip: Boolean = false
) {
    val selectionMode: Boolean get() = selectedTrackIds.isNotEmpty()
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val audioRepository: AudioRepository,
    private val playlistRepository: PlaylistRepository,
    private val playbackController: PlaybackController,
    private val settingsRepository: SettingsRepository,
    private val tipsPreferences: TipsPreferences
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow(0)
    private val selectedTrackIds = MutableStateFlow<Set<Long>>(emptySet())
    private val showTip = MutableStateFlow(!tipsPreferences.isTipDismissed("library"))

    val uiState: StateFlow<LibraryUiState> = combine(
        audioRepository.observeTracks(),
        playlistRepository.observePlaylists(),
        searchQuery,
        selectedCategory,
        selectedTrackIds,
        showTip
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val tracks = values[0] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val playlists = values[1] as List<Playlist>
        val query = values[2] as String
        val category = values[3] as Int
        @Suppress("UNCHECKED_CAST")
        val selected = values[4] as Set<Long>
        val tip = values[5] as Boolean

        val filtered = if (query.isBlank()) {
            tracks
        } else {
            tracks.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true) ||
                    it.folderName.contains(query, ignoreCase = true)
            }
        }
        LibraryUiState(
            tracks = tracks,
            filteredTracks = filtered,
            playlists = playlists,
            searchQuery = query,
            selectedCategory = category,
            selectedTrackIds = selected,
            showFirstTimeTip = tip
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    init {
        refreshLibrary()
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            audioRepository.refreshTracks()
        }
    }

    fun ignoreFolder(folderKey: String) {
        viewModelScope.launch {
            settingsRepository.addIgnoredFolder(folderKey)
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onCategorySelected(index: Int) {
        selectedCategory.value = index
        clearSelection()
    }

    fun playTrackFromList(tracks: List<Track>, index: Int) {
        playbackController.playTracks(tracks, startIndex = index, shuffle = false)
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            playlistRepository.addTrackToPlaylist(playlistId, trackId)
        }
    }

    fun addSelectedTracksToPlaylist(playlistId: Long) {
        val ids = selectedTrackIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { trackId ->
                playlistRepository.addTrackToPlaylist(playlistId, trackId)
            }
            selectedTrackIds.value = emptySet()
        }
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            tracks.forEach { track ->
                playlistRepository.addTrackToPlaylist(playlistId, track.id)
            }
        }
    }

    fun toggleSelection(trackId: Long) {
        selectedTrackIds.value = selectedTrackIds.value.let { current ->
            if (current.contains(trackId)) current - trackId else current + trackId
        }
    }

    fun selectAll(tracks: List<Track>) {
        selectedTrackIds.value = tracks.map { it.id }.toSet()
    }

    fun clearSelection() {
        selectedTrackIds.value = emptySet()
    }

    fun dismissTip() {
        tipsPreferences.dismissTip("library")
        showTip.value = false
    }
}
