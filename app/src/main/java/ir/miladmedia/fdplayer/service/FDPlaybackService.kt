package ir.miladmedia.fdplayer.service

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import dagger.hilt.android.AndroidEntryPoint
import ir.miladmedia.fdplayer.MainActivity
import ir.miladmedia.fdplayer.R
import ir.miladmedia.fdplayer.util.AppLog
import java.util.concurrent.Executors
import javax.inject.Inject

@AndroidEntryPoint
class FDPlaybackService : MediaSessionService() {

    @Inject
    lateinit var playbackManager: ExoPlaybackManager

    private var mediaSession: MediaSession? = null
    private val bitmapExecutor: ListeningExecutorService =
        MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        AppLog.i(TAG, "onCreate")
        try {
            val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
                .build()
                .apply {
                    setSmallIcon(R.drawable.ic_stat_player)
                }
            setMediaNotificationProvider(notificationProvider)

            val sessionActivityIntent = PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val fallbackLoader = DataSourceBitmapLoader(this)
            val customBitmapLoader = object : BitmapLoader {
                override fun supportsMimeType(mimeType: String): Boolean =
                    fallbackLoader.supportsMimeType(mimeType)

                override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
                    fallbackLoader.decodeBitmap(data)

                override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
                    return bitmapExecutor.submit<Bitmap> {
                        loadArtworkBitmapSafely(uri)
                    }
                }
            }

            val sessionCallback = object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    val base = super.onConnect(session, controller)
                    val playerCommands = base.availablePlayerCommands.buildUpon()
                        .add(Player.COMMAND_PLAY_PAUSE)
                        .add(Player.COMMAND_STOP)
                        .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .add(Player.COMMAND_SEEK_TO_NEXT)
                        .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
                        .add(Player.COMMAND_GET_METADATA)
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(base.availableSessionCommands)
                        .setAvailablePlayerCommands(playerCommands)
                        .build()
                }
            }

            mediaSession = MediaSession.Builder(this, playbackManager.player)
                .setSessionActivity(sessionActivityIntent)
                .setBitmapLoader(customBitmapLoader)
                .setCallback(sessionCallback)
                .build()
            AppLog.d(TAG, "media session created with custom artwork loader & controls")
        } catch (e: Throwable) {
            AppLog.e(TAG, "Failed to create media session", e)
            stopSelf()
        }
    }

    private fun loadArtworkBitmapSafely(uri: Uri): Bitmap {
        try {
            contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)?.let { return it }
            }
        } catch (_: Throwable) {
        }

        val trackUriStr = playbackManager.playbackState.value.currentTrack?.contentUri
        val candidateUris = listOfNotNull(
            trackUriStr?.let(Uri::parse),
            uri
        ).distinct()

        for (candidate in candidateUris) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    return contentResolver.loadThumbnail(candidate, Size(512, 512), null)
                } catch (_: Throwable) {
                }
            }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(this, candidate)
                val embedded = retriever.embeddedPicture
                if (embedded != null) {
                    BitmapFactory.decodeByteArray(embedded, 0, embedded.size)?.let { return it }
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Throwable) {
                }
            }
        }

        return BitmapFactory.decodeResource(resources, R.drawable.ic_stat_player)
            ?: Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppLog.i(TAG, "onStartCommand startId=$startId action=${intent?.action}")
        return try {
            super.onStartCommand(intent, flags, startId)
        } catch (e: Throwable) {
            AppLog.e(TAG, "onStartCommand failed (sdk=${Build.VERSION.SDK_INT})", e)
            try {
                stopSelf(startId)
            } catch (_: Throwable) {
            }
            START_NOT_STICKY
        }
    }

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
        bitmapExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PlaybackService"
    }
}
