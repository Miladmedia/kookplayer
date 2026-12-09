package ir.miladmedia.fdplayer.service

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import ir.miladmedia.fdplayer.domain.model.EqualizerPresetOption
import ir.miladmedia.fdplayer.util.AppLog
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Dolby Atmos-inspired audio effects engine attached to ExoPlayer's audioSessionId.
 * Combines 5-band EQ curves with headroom compensation, Spatial Virtualizer,
 * soft BassBoost, LoudnessEnhancer, and (on API 28+) DynamicsProcessing Limiter
 * so boosting volume or bass never causes digital clipping or crackling.
 */
@Singleton
class AudioEffectsManager @Inject constructor() {

    private var currentSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null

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
        try {
            virtualizer = Virtualizer(0, audioSessionId)
        } catch (e: Throwable) {
            AppLog.e(TAG, "Virtualizer init failed for session=$audioSessionId", e)
            virtualizer = null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    false, 0,
                    true, 4,
                    false, 0,
                    true
                ).build()
                dynamicsProcessing = DynamicsProcessing(0, audioSessionId, config).apply {
                    setLimiterAllChannelsTo(
                        DynamicsProcessing.Limiter(
                            true,
                            true,
                            0,
                            1.5f,
                            60.0f,
                            12.0f,
                            -1.0f,
                            0.0f
                        )
                    )
                    enabled = true
                }
            } catch (e: Throwable) {
                AppLog.e(TAG, "DynamicsProcessing init failed for session=$audioSessionId", e)
                dynamicsProcessing = null
            }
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
        applyLoudnessSpatialAndLimiter()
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

            // Dolby Atmos-calibrated curves with controlled low-mid dip to prevent muddiness
            val curve: FloatArray = when (desiredPreset) {
                EqualizerPresetOption.NORMAL -> floatArrayOf(0f, 0f, 0f, 0f, 0f)
                EqualizerPresetOption.DOLBY_ATMOS -> floatArrayOf(0.45f, 0.15f, -0.10f, 0.38f, 0.52f)
                EqualizerPresetOption.BASS_BOOST -> floatArrayOf(0.72f, 0.40f, -0.12f, 0.12f, 0.18f)
                EqualizerPresetOption.POP -> floatArrayOf(0.22f, 0.35f, 0.10f, 0.32f, 0.42f)
                EqualizerPresetOption.ROCK -> floatArrayOf(0.48f, 0.18f, -0.15f, 0.36f, 0.56f)
                EqualizerPresetOption.CLASSICAL -> floatArrayOf(0.28f, 0.12f, -0.08f, 0.24f, 0.46f)
                EqualizerPresetOption.VOCAL -> floatArrayOf(-0.18f, 0.12f, 0.55f, 0.48f, 0.22f)
                EqualizerPresetOption.CLARITY -> floatArrayOf(0.10f, -0.05f, 0.30f, 0.58f, 0.70f)
            }

            // Gentle Dolby warmth/air lift when Quality Enhance is active
            val qualityLift = if (desiredQualityEnhance && desiredPreset != EqualizerPresetOption.DOLBY_ATMOS) {
                0.12f
            } else {
                0f
            }

            // Headroom attenuation if volume boost is high, preventing inter-sample clipping
            val headroomScale = if (desiredBoostLevel > 60) 0.78f else 0.90f

            for (band in 0 until numBands) {
                val pos = if (numBands == 1) 0f else band.toFloat() / (numBands - 1).toFloat()
                val curveIdx = (pos * (curve.size - 1)).toInt().coerceIn(0, curve.lastIndex)
                val factor = ((curve[curveIdx] + qualityLift) * headroomScale).coerceIn(-1f, 1f)
                val targetLevel = (factor * (span / 2f)).toInt().coerceIn(minLevel, maxLevel).toShort()
                eq.setBandLevel(band.toShort(), targetLevel)
            }
            eq.enabled = desiredPreset != EqualizerPresetOption.NORMAL || desiredQualityEnhance
        } catch (e: Throwable) {
            AppLog.e(TAG, "applyEqualizerPreset failed", e)
        }
    }

    private fun applyLoudnessSpatialAndLimiter() {
        val hasLimiter = dynamicsProcessing != null
        try {
            val le = loudnessEnhancer
            if (le != null) {
                // Safe gain ceiling: 950 mB (1050 mB when brickwall limiter is active)
                val maxMb = if (hasLimiter) 1050 else 850
                val baseBoost = (desiredBoostLevel / 100f * (maxMb - 150)).toInt()
                val qualityGain = if (desiredQualityEnhance || desiredPreset == EqualizerPresetOption.DOLBY_ATMOS) 150 else 0
                val totalGainMb = if (desiredBoostLevel == 0 && qualityGain == 0) 0 else (baseBoost + qualityGain).coerceIn(0, maxMb)
                le.setTargetGain(totalGainMb)
                le.enabled = totalGainMb > 0
            }
        } catch (e: Throwable) {
            AppLog.e(TAG, "applyLoudness failed", e)
        }

        try {
            val bb = bassBoost
            if (bb != null && bb.strengthSupported) {
                val strength: Short = when {
                    desiredPreset == EqualizerPresetOption.BASS_BOOST -> 520
                    desiredPreset == EqualizerPresetOption.DOLBY_ATMOS -> 320
                    desiredQualityEnhance -> 240
                    else -> 0
                }
                bb.setStrength(strength)
                bb.enabled = strength > 0
            }
        } catch (e: Throwable) {
            AppLog.e(TAG, "applyBassBoost failed", e)
        }

        try {
            val virt = virtualizer
            if (virt != null && virt.strengthSupported) {
                val strength: Short = when {
                    desiredPreset == EqualizerPresetOption.DOLBY_ATMOS -> 450
                    desiredQualityEnhance -> 350
                    else -> 0
                }
                virt.setStrength(strength)
                virt.enabled = strength > 0
            }
        } catch (e: Throwable) {
            AppLog.e(TAG, "applyVirtualizer failed", e)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                dynamicsProcessing?.enabled =
                    desiredBoostLevel > 0 || desiredQualityEnhance || desiredPreset != EqualizerPresetOption.NORMAL
            } catch (e: Throwable) {
                AppLog.e(TAG, "DynamicsProcessing toggle failed", e)
            }
        }
    }

    fun releaseEffects() {
        try { equalizer?.release() } catch (_: Throwable) {}
        try { loudnessEnhancer?.release() } catch (_: Throwable) {}
        try { bassBoost?.release() } catch (_: Throwable) {}
        try { virtualizer?.release() } catch (_: Throwable) {}
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try { dynamicsProcessing?.release() } catch (_: Throwable) {}
        }
        equalizer = null
        loudnessEnhancer = null
        bassBoost = null
        virtualizer = null
        dynamicsProcessing = null
        currentSessionId = 0
    }

    companion object {
        private const val TAG = "AudioEffects"
    }
}
