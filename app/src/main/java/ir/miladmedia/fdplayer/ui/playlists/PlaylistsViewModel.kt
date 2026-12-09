package ir.miladmedia.fdplayer.ui.playlists

import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.miladmedia.fdplayer.data.preferences.TipsPreferences
import ir.miladmedia.fdplayer.domain.model.BluetoothRule
import ir.miladmedia.fdplayer.domain.model.Playlist
import ir.miladmedia.fdplayer.domain.model.Track
import ir.miladmedia.fdplayer.domain.repository.AudioRepository
import ir.miladmedia.fdplayer.domain.repository.BluetoothRuleRepository
import ir.miladmedia.fdplayer.domain.repository.PlaybackController
import ir.miladmedia.fdplayer.domain.repository.PlaylistRepository
import ir.miladmedia.fdplayer.domain.repository.SettingsRepository
import ir.miladmedia.fdplayer.domain.model.UserPreferences
import ir.miladmedia.fdplayer.service.BluetoothAutoplayService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PairedBtDevice(
    val address: String,
    val name: String
)

data class PlaylistsUiState(
    val playlists: List<Playlist> = emptyList(),
    val allTracks: List<Track> = emptyList(),
    val rules: List<BluetoothRule> = emptyList(),
    val pairedDevices: List<PairedBtDevice> = emptyList(),
    val hasBluetoothPermission: Boolean = false,
    val chainPlaylists: List<Playlist> = emptyList(),
    val persistentBluetoothEnabled: Boolean = false,
    val showFirstTimeTip: Boolean = false
)

@HiltViewModel
class PlaylistsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playlistRepository: PlaylistRepository,
    private val audioRepository: AudioRepository,
    private val bluetoothRuleRepository: BluetoothRuleRepository,
    private val playbackController: PlaybackController,
    private val settingsRepository: SettingsRepository,
    private val tipsPreferences: TipsPreferences
) : ViewModel() {

    private val pairedDevices = MutableStateFlow<List<PairedBtDevice>>(emptyList())
    private val hasBtPermission = MutableStateFlow(
        BluetoothAutoplayService.hasBluetoothConnectPermission(context)
    )
    private val showTip = MutableStateFlow(!tipsPreferences.isTipDismissed("playlists"))

    val uiState: StateFlow<PlaylistsUiState> = combine(
        playlistRepository.observePlaylists(),
        audioRepository.observeTracks(),
        bluetoothRuleRepository.observeRules(),
        pairedDevices,
        hasBtPermission,
        settingsRepository.observePreferences(),
        showTip
    ) { flows ->
        @Suppress("UNCHECKED_CAST")
        val playlistsList = flows[0] as List<Playlist>
        val prefs = flows[5] as UserPreferences
        val playlistMap = playlistsList.associateBy { it.id }
        val resolvedChain = prefs.playbackChainIds.mapNotNull { playlistMap[it] }
        PlaylistsUiState(
            playlists = playlistsList,
            allTracks = flows[1] as List<Track>,
            rules = flows[2] as List<BluetoothRule>,
            pairedDevices = flows[3] as List<PairedBtDevice>,
            hasBluetoothPermission = flows[4] as Boolean,
            chainPlaylists = resolvedChain,
            persistentBluetoothEnabled = prefs.persistentBluetoothEnabled,
            showFirstTimeTip = flows[6] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlaylistsUiState()
    )

    init {
        refreshPairedDevices()
    }

    fun onBluetoothPermissionUpdated(granted: Boolean) {
        hasBtPermission.value = granted
        if (granted) {
            refreshPairedDevices()
            BluetoothAutoplayService.startIfPermitted(context)
        }
    }

    fun refreshPairedDevices() {
        if (!BluetoothAutoplayService.hasBluetoothConnectPermission(context)) {
            hasBtPermission.value = false
            pairedDevices.value = emptyList()
            return
        }
        hasBtPermission.value = true
        try {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val bonded = manager?.adapter?.bondedDevices.orEmpty()
            pairedDevices.value = bonded.map { device ->
                PairedBtDevice(
                    address = device.address,
                    name = device.name?.takeIf { it.isNotBlank() } ?: device.address
                )
            }
        } catch (_: SecurityException) {
            pairedDevices.value = emptyList()
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            playlistRepository.createPlaylist(name.trim())
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            playlistRepository.deletePlaylist(id)
            val current = settingsRepository.observePreferences().first().playbackChainIds
            if (id in current) {
                settingsRepository.setPlaybackChainIds(current.filterNot { it == id })
            }
        }
    }

    fun addPlaylistToChain(playlistId: Long) {
        viewModelScope.launch {
            val current = settingsRepository.observePreferences().first().playbackChainIds
            if (playlistId !in current) {
                settingsRepository.setPlaybackChainIds(current + playlistId)
            }
        }
    }

    fun removePlaylistFromChain(playlistId: Long) {
        viewModelScope.launch {
            val current = settingsRepository.observePreferences().first().playbackChainIds
            settingsRepository.setPlaybackChainIds(current.filterNot { it == playlistId })
        }
    }

    fun setPlaybackChainOrder(ids: List<Long>) {
        viewModelScope.launch {
            settingsRepository.setPlaybackChainIds(ids)
        }
    }

    fun moveChainItem(fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            val current = settingsRepository.observePreferences().first().playbackChainIds.toMutableList()
            if (fromIndex in current.indices && toIndex in current.indices && fromIndex != toIndex) {
                val moved = current.removeAt(fromIndex)
                current.add(toIndex, moved)
                settingsRepository.setPlaybackChainIds(current)
            }
        }
    }

    fun playChain() {
        viewModelScope.launch {
            val ids = uiState.value.chainPlaylists.map { it.id }
            if (ids.isNotEmpty()) {
                playbackController.playPlaylistChain(ids, startChainIndex = 0)
            }
        }
    }

    fun playPlaylist(playlist: Playlist) {
        viewModelScope.launch {
            val tracks = audioRepository.getTracksByIds(playlist.trackIds)
            if (tracks.isNotEmpty()) {
                playbackController.playTracks(tracks, startIndex = 0, shuffle = false)
            }
        }
    }

    fun saveBluetoothRule(rule: BluetoothRule) {
        viewModelScope.launch {
            bluetoothRuleRepository.saveRule(rule)
            BluetoothAutoplayService.startIfPermitted(context)
        }
    }

    fun toggleBluetoothRule(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            bluetoothRuleRepository.toggleRule(id, enabled)
            if (enabled) {
                BluetoothAutoplayService.startIfPermitted(context)
            }
        }
    }

    fun deleteBluetoothRule(id: Long) {
        viewModelScope.launch {
            bluetoothRuleRepository.deleteRule(id)
        }
    }

    fun setPersistentBluetoothEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPersistentBluetoothEnabled(enabled)
            if (enabled) {
                BluetoothAutoplayService.startIfPermitted(context)
            }
        }
    }

    fun dismissTip() {
        tipsPreferences.dismissTip("playlists")
        showTip.value = false
    }
}
