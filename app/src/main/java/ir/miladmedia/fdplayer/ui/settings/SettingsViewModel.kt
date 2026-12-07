package ir.miladmedia.fdplayer.ui.settings

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.miladmedia.fdplayer.data.preferences.TipsPreferences
import ir.miladmedia.fdplayer.domain.model.AppThemeMode
import ir.miladmedia.fdplayer.domain.model.PlayerBackgroundStyle
import ir.miladmedia.fdplayer.domain.model.UserPreferences
import ir.miladmedia.fdplayer.domain.repository.SettingsRepository
import ir.miladmedia.fdplayer.service.BluetoothAutoplayService
import ir.miladmedia.fdplayer.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val showFirstTimeTip: Boolean = false,
    val showGuideDialog: Boolean = false,
    val showLogDialog: Boolean = false,
    val logText: String = "",
    val hasLogContent: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val tipsPreferences: TipsPreferences
) : ViewModel() {

    private val showTip = MutableStateFlow(!tipsPreferences.isTipDismissed("settings"))
    private val showGuideDialog = MutableStateFlow(false)
    private val showLogDialog = MutableStateFlow(false)
    private val logText = MutableStateFlow("")
    private val hasLogContent = MutableStateFlow(AppLog.hasContent())

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.observePreferences(),
        showTip,
        showGuideDialog,
        showLogDialog,
        logText,
        hasLogContent
    ) { flows ->
        SettingsUiState(
            preferences = flows[0] as UserPreferences,
            showFirstTimeTip = flows[1] as Boolean,
            showGuideDialog = flows[2] as Boolean,
            showLogDialog = flows[3] as Boolean,
            logText = flows[4] as String,
            hasLogContent = flows[5] as Boolean
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(mode)
        }
    }

    fun setCustomPaletteIndex(index: Int) {
        viewModelScope.launch {
            settingsRepository.setCustomPaletteIndex(index)
        }
    }

    fun setPlayerBackgroundStyle(style: PlayerBackgroundStyle) {
        viewModelScope.launch {
            settingsRepository.setPlayerBackgroundStyle(style)
        }
    }

    fun setCustomBackgroundImageUri(uri: String?) {
        viewModelScope.launch {
            settingsRepository.setCustomBackgroundImageUri(uri)
            if (!uri.isNullOrBlank()) {
                settingsRepository.setPlayerBackgroundStyle(PlayerBackgroundStyle.CUSTOM_IMAGE)
            }
        }
    }

    fun setEqualizerPreset(index: Int) {
        viewModelScope.launch {
            settingsRepository.setEqualizerPresetIndex(index)
        }
    }

    fun setAudioBoostLevel(level: Int) {
        viewModelScope.launch {
            settingsRepository.setAudioBoostLevel(level)
        }
    }

    fun setAudioQualityEnhance(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAudioQualityEnhanceEnabled(enabled)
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

    fun restoreIgnoredFolder(folderPath: String) {
        viewModelScope.launch {
            settingsRepository.removeIgnoredFolder(folderPath)
        }
    }

    fun setLanguage(tag: String) {
        viewModelScope.launch {
            settingsRepository.setLanguageTag(tag)
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }
    }

    fun openGuideDialog() {
        showGuideDialog.value = true
    }

    fun closeGuideDialog() {
        showGuideDialog.value = false
    }

    fun openLogDialog() {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) { AppLog.read() }
            logText.value = content
            hasLogContent.value = content.isNotBlank()
            showLogDialog.value = true
        }
    }

    fun closeLogDialog() {
        showLogDialog.value = false
    }

    fun prepareLogForSharing(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) { AppLog.readForSharing() }
            onReady(content)
        }
    }

    fun clearLog() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AppLog.clear() }
            logText.value = ""
            hasLogContent.value = false
        }
    }

    fun dismissTip() {
        tipsPreferences.dismissTip("settings")
        showTip.value = false
    }
}
