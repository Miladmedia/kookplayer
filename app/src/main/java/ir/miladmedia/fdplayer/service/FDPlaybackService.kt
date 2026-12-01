package ir.miladmedia.fdplayer.service

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import ir.miladmedia.fdplayer.MainActivity
import ir.miladmedia.fdplayer.util.AppLog
import javax.inject.Inject

@AndroidEntryPoint
class FDPlaybackService : MediaSessionService() {

    @Inject
    lateinit var playbackManager: ExoPlaybackManager

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        AppLog.i(TAG, "onCreate")
        try {
            val sessionActivityIntent = PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            mediaSession = MediaSession.Builder(this, playbackManager.player)
                .setSessionActivity(sessionActivityIntent)
                .build()
            AppLog.d(TAG, "media session created")
        } catch (e: Throwable) {
            AppLog.e(TAG, "Failed to create media session", e)
            stopSelf()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppLog.i(TAG, "onStartCommand startId=$startId action=${intent?.action}")
        return try {
            super.onStartCommand(intent, flags, startId)
        } catch (e: Throwable) {
            // Media3 promotes the service to the foreground here. On Android 12+ that can
            // fail (background start restrictions / missing type / revoked notification
            // permission). Rethrowing would kill the whole process, so we log and give up
            // on this start instead of taking the app down with us.
            AppLog.e(TAG, "onStartCommand failed (sdk=${android.os.Build.VERSION.SDK_INT})", e)
            try {
                stopSelf(startId)
            } catch (_: Throwable) {
            }
            START_NOT_STICKY
        }
    }

    /**
     * Media3's default implementation stops the service as soon as the task is swiped away,
     * which on many OEM ROMs (MIUI / ColorOS / OneUI) tears down the media playback
     * foreground service while audio is still playing -> "app closes after ~30 s".
     * Keep the session alive whenever the player is actually playing.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        try {
            val player = mediaSession?.player
            val stillPlaying = player != null &&
                (player.isPlaying || player.playbackState == Player.STATE_BUFFERING)
            AppLog.d(TAG, "onTaskRemoved stillPlaying=$stillPlaying")
            playbackManager.persistResumeSnapshot(force = true)
            if (stillPlaying) {
                return
            }
            super.onTaskRemoved(rootIntent)
        } catch (e: Throwable) {
            AppLog.e(TAG, "onTaskRemoved failed", e)
        }
    }

    override fun onDestroy() {
        AppLog.i(TAG, "onDestroy isPlaying=${mediaSession?.player?.isPlaying}")
        try {
            playbackManager.persistResumeSnapshot(force = true)
        } catch (e: Throwable) {
            AppLog.e(TAG, "persistResumeSnapshot on destroy failed", e)
        }
        mediaSession?.run {
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PlaybackService"
    }
}
