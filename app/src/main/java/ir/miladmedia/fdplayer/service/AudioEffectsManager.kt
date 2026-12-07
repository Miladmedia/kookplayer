package ir.miladmedia.fdplayer.service

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import ir.miladmedia.fdplayer.domain.model.EqualizerPresetOption
import ir.miladmedia.fdplayer.util.AppLog
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages Android Equalizer presets, LoudnessEnhancer (volume/gain boost), and
 * BassBoost/clarity enhancement attached to the ExoPlayer audio session ID.
 * Every native AudioEffect call is guarded with try/catch because OEM audio HALs
 * vary across devices.
 */
@Singleton
class AudioEffectsManager @Inject constructor() {

    private var currentSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var bassBoost: BassBoost? = null

    private var desiredPreset: EqualizerPresetOption = EqualizerPresetOption.NORMAL
    private var desiredBoostLevel: Int = 0
    private var desiredQualityEnhance: Boolean = false

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return
        releaseEffects()
        currentSessionId = audioSessionId
        try {
            equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
        } catch (e: Throwable) {
            AppLog.e(TAG, "Equalizer init failed for session=$audioSessionId", e)
            equalizer = null
        }
        try {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
        } catch (e: Throwable) {
            AppLog.e(TAG, "LoudnessEnhancer init failed for session=$audioSessionId", e)
            loudnessEnhancer = null
        }
        try {
            bassBoost = BassBoost(0, audioSessionId)
        } catch (e: Throwable) {
            AppLog.e(TAG, "BassBoost init failed for session=$audioSessionId", e)
            bassBoost = null
        }
        applyAllSettings()
    }

    fun updateSettings(
        presetIndex: Int,
        boostLevel: Int,
        qualityEnhanceEnabled: Boolean
    ) {
        desiredPreset = EqualizerPresetOption.fromIndex(presetIndex)
        desiredBoostLevel = boostLevel.coerceIn(0, 100)
        desiredQualityEnhance = qualityEnhanceEnabled
        applyAllSettings()
    }

    private fun applyAllSettings() {
        applyEqualizerPreset()
        applyLoudnessAndQuality()
    }

    private fun applyEqualizerPreset() {
        val eq = equalizer ?: return
        try {
            val numBands = eq.numberOfBands.toInt()
            if (numBands <= 0) return
            val range = eq.bandLevelRange
            val minLevel = range[0].toInt()
            val maxLevel = range[1].toInt()
            val span = (maxLevel - minLevel).coerceAtLeast(1)

            // Normalized curve (-1.0 .. +1.0) across up to 5 bands
            val curve: FloatArray = when (desiredPreset) {
                EqualizerPresetOption.NORMAL -> floatArrayOf(0f, 0f, 0f, 0f, 0f)
                EqualizerPresetOption.BASS_BOOST -> floatArrayOf(0.85f, 0.55f, 0.05f, 0.1f, 0.15f)
                EqualizerPresetOption.POP -> floatArrayOf(0.25f, 0.45f, 0.15f, 0.35f, 0.45f)
                EqualizerPresetOption.ROCK -> floatArrayOf(0.55f, 0.25f, -0.1f, 0.4f, 0.65f)
                EqualizerPresetOption.CLASSICAL -> floatArrayOf(0.35f, 0.15f, -0.1f, 0.25f, 0.5f)
                EqualizerPresetOption.VOCAL -> floatArrayOf(-0.15f, 0.2f, 0.65f, 0.55f, 0.2f)
                EqualizerPresetOption.CLARITY -> floatArrayOf(0.15f, 0.05f, 0.35f, 0.65f, 0.8f)
            }

            // If quality enhancement is on and preset is NORMAL, apply a gentle clarity/warmth lift
            val qualityLift = if (desiredQualityEnhance) 0.18f else 0f

            for (band in 0 until numBands) {
                val pos = if (numBands == 1) 0f else band.toFloat() / (numBands - 1).toFloat()
                val curveIdx = (pos * (curve.size - 1)).toInt().coerceIn(0, curve.lastIndex)
                val factor = (curve[curveIdx] + qualityLift).coerceIn(-1f, 1f)
                val targetLevel = (factor * (span / 2f)).toInt().coerceIn(minLevel, maxLevel).toShort()
                eq.setBandLevel(band.toShort(), targetLevel)
            }
            eq.enabled = desiredPreset != EqualizerPresetOption.NORMAL || desiredQualityEnhance
        } catch (e: Throwable) {
            AppLog.e(TAG, "applyEqualizerPreset failed", e)
        }
    }

    private fun applyLoudnessAndQuality() {
        try {
            val le = loudnessEnhancer
            if (le != null) {
                val gainMb = (desiredBoostLevel * 15) + if (desiredQualityEnhance) 200 else 0
                le.setTargetGain(gainMb.coerceIn(0, 1800))
                le.enabled = gainMb > 0
            }
        } catch (e: Throwable) {
            AppLog.e(TAG, "applyLoudness failed", e)
        }

        try {
            val bb = bassBoost
            if (bb != null && bb.strengthSupported) {
                val strength: Short = when {
                    desiredPreset == EqualizerPresetOption.BASS_BOOST -> 650
                    desiredQualityEnhance -> 320
                    else -> 0
                }
                bb.setStrength(strength)
                bb.enabled = strength > 0
            }
        } catch (e: Throwable) {
            AppLog.e(TAG, "applyBassBoost failed", e)
        }
    }

    fun releaseEffects() {
        try {
            equalizer?.release()
        } catch (_: Throwable) {
        }
        try {
            loudnessEnhancer?.release()
        } catch (_: Throwable) {
        }
        try {
            bassBoost?.release()
        } catch (_: Throwable) {
        }
        equalizer = null
        loudnessEnhancer = null
        bassBoost = null
        currentSessionId = 0
    }

    companion object {
        private const val TAG = "AudioEffects"
    }
}
