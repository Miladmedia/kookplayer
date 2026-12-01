package ir.miladmedia.fdplayer.data.preferences

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.miladmedia.fdplayer.domain.model.RepeatModeOption
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the last playback session (queue, current track and position) so the app can
 * continue exactly where the user stopped, even after the process was killed.
 *
 * SharedPreferences is used on purpose: writes are cheap and synchronous enough to be
 * flushed from lifecycle callbacks (pause / task removed / service destroy) without a
 * coroutine scope that might already be cancelled.
 */
@Singleton
class PlaybackResumeStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences("playback_resume", Context.MODE_PRIVATE)

    data class Snapshot(
        val queueIds: List<Long>,
        val index: Int,
        val positionMs: Long,
        val shuffle: Boolean,
        val repeatMode: RepeatModeOption
    )

    fun save(
        queueIds: List<Long>,
        index: Int,
        positionMs: Long,
        shuffle: Boolean,
        repeatMode: RepeatModeOption
    ) {
        if (queueIds.isEmpty()) return
        prefs.edit()
            .putString(KEY_QUEUE, queueIds.joinToString(","))
            .putInt(KEY_INDEX, index.coerceIn(0, queueIds.lastIndex))
            .putLong(KEY_POSITION, positionMs.coerceAtLeast(0L))
            .putBoolean(KEY_SHUFFLE, shuffle)
            .putString(KEY_REPEAT, repeatMode.name)
            .putLong(KEY_UPDATED_AT, System.currentTimeMillis())
            .apply()
    }

    fun load(): Snapshot? {
        val rawQueue = prefs.getString(KEY_QUEUE, null) ?: return null
        val ids = rawQueue.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .distinct()
        if (ids.isEmpty()) return null
        val index = prefs.getInt(KEY_INDEX, 0).coerceIn(0, ids.lastIndex)
        val repeat = runCatching {
            RepeatModeOption.valueOf(prefs.getString(KEY_REPEAT, null) ?: RepeatModeOption.OFF.name)
        }.getOrDefault(RepeatModeOption.OFF)
        return Snapshot(
            queueIds = ids,
            index = index,
            positionMs = prefs.getLong(KEY_POSITION, 0L),
            shuffle = prefs.getBoolean(KEY_SHUFFLE, false),
            repeatMode = repeat
        )
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_QUEUE = "queue_ids"
        const val KEY_INDEX = "index"
        const val KEY_POSITION = "position_ms"
        const val KEY_SHUFFLE = "shuffle"
        const val KEY_REPEAT = "repeat_mode"
        const val KEY_UPDATED_AT = "updated_at"
    }
}
