package ir.miladmedia.fdplayer.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.miladmedia.fdplayer.domain.model.AppThemeMode
import ir.miladmedia.fdplayer.domain.model.PlayerBackgroundStyle
import ir.miladmedia.fdplayer.domain.model.UserPreferences
import ir.miladmedia.fdplayer.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "fd_player_settings")

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : SettingsRepository {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CUSTOM_PALETTE_INDEX = intPreferencesKey("custom_palette_index")
        val MIC_CONSENT_GRANTED = booleanPreferencesKey("mic_consent_granted")
        val MIC_RHYTHM_ENABLED = booleanPreferencesKey("mic_rhythm_enabled")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val PLAYER_BG_STYLE = stringPreferencesKey("player_bg_style")
        val CUSTOM_BG_IMAGE_URI = stringPreferencesKey("custom_bg_image_uri")
        val PERSISTENT_BT_ENABLED = booleanPreferencesKey("persistent_bt_enabled")
        val IGNORED_FOLDERS = stringSetPreferencesKey("ignored_folders")
        val EQUALIZER_PRESET = intPreferencesKey("equalizer_preset")
        val AUDIO_BOOST_LEVEL = intPreferencesKey("audio_boost_level")
        val AUDIO_QUALITY_ENHANCE = booleanPreferencesKey("audio_quality_enhance")
        val PLAYBACK_CHAIN_IDS = stringPreferencesKey("playback_chain_ids")
    }

    override fun observePreferences(): Flow<UserPreferences> {
        return context.settingsDataStore.data.map { prefs ->
            val chainRaw = prefs[Keys.PLAYBACK_CHAIN_IDS].orEmpty()
            val chainIds = if (chainRaw.isBlank()) {
                emptyList()
            } else {
                chainRaw.split(",").mapNotNull { it.trim().toLongOrNull() }
            }
            UserPreferences(
                themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
                customPaletteIndex = (prefs[Keys.CUSTOM_PALETTE_INDEX] ?: 0).coerceIn(0, 7),
                micRhythmConsentGranted = prefs[Keys.MIC_CONSENT_GRANTED] ?: false,
                micRhythmEnabled = prefs[Keys.MIC_RHYTHM_ENABLED] ?: false,
                languageTag = prefs[Keys.LANGUAGE_TAG] ?: "fa",
                playerBackgroundStyle = PlayerBackgroundStyle.fromKey(prefs[Keys.PLAYER_BG_STYLE]),
                customBackgroundImageUri = prefs[Keys.CUSTOM_BG_IMAGE_URI],
                persistentBluetoothEnabled = prefs[Keys.PERSISTENT_BT_ENABLED] ?: false,
                ignoredFolders = prefs[Keys.IGNORED_FOLDERS] ?: emptySet(),
                equalizerPresetIndex = (prefs[Keys.EQUALIZER_PRESET] ?: 0).coerceIn(0, 7),
                audioBoostLevel = (prefs[Keys.AUDIO_BOOST_LEVEL] ?: 0).coerceIn(0, 100),
                audioQualityEnhanceEnabled = prefs[Keys.AUDIO_QUALITY_ENHANCE] ?: false,
                playbackChainIds = chainIds
            )
        }
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    override suspend fun setCustomPaletteIndex(index: Int) {
        context.settingsDataStore.edit { it[Keys.CUSTOM_PALETTE_INDEX] = index.coerceIn(0, 7) }
    }

    override suspend fun setMicRhythmConsent(granted: Boolean, enabled: Boolean) {
        context.settingsDataStore.edit {
            it[Keys.MIC_CONSENT_GRANTED] = granted
            it[Keys.MIC_RHYTHM_ENABLED] = enabled
        }
    }

    override suspend fun setMicRhythmEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.MIC_RHYTHM_ENABLED] = enabled }
    }

    override suspend fun setLanguageTag(tag: String) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE_TAG] = tag }
    }

    override suspend fun setPlayerBackgroundStyle(style: PlayerBackgroundStyle) {
        context.settingsDataStore.edit { it[Keys.PLAYER_BG_STYLE] = style.key }
    }

    override suspend fun setCustomBackgroundImageUri(uri: String?) {
        context.settingsDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.CUSTOM_BG_IMAGE_URI)
            } else {
                prefs[Keys.CUSTOM_BG_IMAGE_URI] = uri
            }
        }
    }

    override suspend fun setPersistentBluetoothEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PERSISTENT_BT_ENABLED] = enabled }
    }

    override suspend fun addIgnoredFolder(folderPath: String) {
        val normalized = folderPath.trim()
        if (normalized.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.IGNORED_FOLDERS] ?: emptySet()
            prefs[Keys.IGNORED_FOLDERS] = current + normalized
        }
    }

    override suspend fun removeIgnoredFolder(folderPath: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.IGNORED_FOLDERS] ?: emptySet()
            prefs[Keys.IGNORED_FOLDERS] = current - folderPath
        }
    }

    override suspend fun setEqualizerPresetIndex(index: Int) {
        context.settingsDataStore.edit { it[Keys.EQUALIZER_PRESET] = index.coerceIn(0, 7) }
    }

    override suspend fun setAudioBoostLevel(level: Int) {
        context.settingsDataStore.edit { it[Keys.AUDIO_BOOST_LEVEL] = level.coerceIn(0, 100) }
    }

    override suspend fun setAudioQualityEnhanceEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUDIO_QUALITY_ENHANCE] = enabled }
    }

    override suspend fun setPlaybackChainIds(ids: List<Long>) {
        context.settingsDataStore.edit {
            it[Keys.PLAYBACK_CHAIN_IDS] = ids.distinct().joinToString(",")
        }
    }
}
