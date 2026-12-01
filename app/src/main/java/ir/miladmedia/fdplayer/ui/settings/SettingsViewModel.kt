package ir.miladmedia.fdplayer.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.miladmedia.fdplayer.data.preferences.TipsPreferences
import ir.miladmedia.fdplayer.domain.model.AppThemeMode
import ir.miladmedia.fdplayer.domain.model.UserPreferences
import ir.miladmedia.fdplayer.domain.repository.SettingsRepository
import ir.miladmedia.fdplayer.util.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val showGuideDialog: Boolean = false,
    val showFirstTimeTip: Boolean = false,
    val showLogDialog: Boolean = false,
    val logText: String = "",
    val logEmpty: Boolean = true
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val tipsPreferences: TipsPreferences
) : ViewModel() {

    private val showGuideDialog = MutableStateFlow(false)
    private val showTip = MutableStateFlow(!tipsPreferences.isTipDismissed("settings"))
    private val logDialog = MutableStateFlow(false)
    private val logText = MutableStateFlow("")
    private val logEmpty = MutableStateFlow(!AppLog.hasContent())

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.observePreferences(),
        showGuideDialog,
        showTip
    ) { prefs, guide, tip ->
        SettingsUiState(
            preferences = prefs,
            showGuideDialog = guide,
            showFirstTimeTip = tip
        )
    }.combine(logDialog) { state, dialog ->
        state.copy(showLogDialog = dialog)
    }.combine(logText) { state, text ->
        state.copy(logText = text)
    }.combine(logEmpty) { state, empty ->
        state.copy(logEmpty = empty)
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

    fun setLanguage(tag: String) {
        viewModelScope.launch {
            settingsRepository.setLanguageTag(tag)
            val appLocales = LocaleListCompat.forLanguageTags(tag)
            AppCompatDelegate.setApplicationLocales(appLocales)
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
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                AppLog.read()
            }
            logText.value = text
            logEmpty.value = text.isBlank()
            logDialog.value = true
        }
    }

    /** Reads the log off the main thread, then hands the text back for sharing. */
    fun prepareLogForSharing(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                AppLog.readForSharing()
            }
            onReady(text)
        }
    }

    fun closeLogDialog() {
        logDialog.value = false
    }

    fun clearLog() {
        AppLog.clear()
        logText.value = ""
        logEmpty.value = true
        logDialog.value = false
    }

    /** Re-checks whether the log has content (used after returning to the screen). */
    fun refreshLogState() {
        logEmpty.value = !AppLog.hasContent()
    }

    fun dismissTip() {
        tipsPreferences.dismissTip("settings")
        showTip.value = false
    }
}
