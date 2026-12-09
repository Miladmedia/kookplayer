package ir.miladmedia.fdplayer.domain.repository

import ir.miladmedia.fdplayer.domain.model.AppThemeMode
import ir.miladmedia.fdplayer.domain.model.PlayerBackgroundStyle
import ir.miladmedia.fdplayer.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun observePreferences(): Flow<UserPreferences>
    suspend fun setThemeMode(mode: AppThemeMode)
    suspend fun setCustomPaletteIndex(index: Int)
    suspend fun setMicRhythmConsent(granted: Boolean, enabled: Boolean)
    suspend fun setMicRhythmEnabled(enabled: Boolean)
    suspend fun setLanguageTag(tag: String)
    suspend fun setPlayerBackgroundStyle(style: PlayerBackgroundStyle)
    suspend fun setCustomBackgroundImageUri(uri: String?)
    suspend fun setPersistentBluetoothEnabled(enabled: Boolean)
    suspend fun addIgnoredFolder(folderPath: String)
    suspend fun removeIgnoredFolder(folderPath: String)
    suspend fun setEqualizerPresetIndex(index: Int)
    suspend fun setAudioBoostLevel(level: Int)
    suspend fun setAudioQualityEnhanceEnabled(enabled: Boolean)
    suspend fun setPlaybackChainIds(ids: List<Long>)
}
