package ir.miladmedia.fdplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import android.widget.RemoteViews
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import ir.miladmedia.fdplayer.MainActivity
import ir.miladmedia.fdplayer.R
import ir.miladmedia.fdplayer.domain.model.PlaybackState
import ir.miladmedia.fdplayer.domain.repository.PlaybackController
import ir.miladmedia.fdplayer.util.AppLog

class KookPlayerWidgetProvider : AppWidgetProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun playbackController(): PlaybackController
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        try {
            val controller = getController(context)
            val state = controller.playbackState.value
            for (widgetId in appWidgetIds) {
                val views = buildRemoteViews(context, state)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        } catch (e: Throwable) {
            AppLog.e(TAG, "onUpdate failed", e)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action != ACTION_PLAY_PAUSE && action != ACTION_NEXT && action != ACTION_PREV) {
            return
        }
        try {
            val controller = getController(context)
            when (action) {
                ACTION_PLAY_PAUSE -> controller.togglePlayPause()
                ACTION_NEXT -> controller.skipNext()
                ACTION_PREV -> controller.skipPrevious()
            }
            updateAllWidgets(context, controller.playbackState.value)
        } catch (e: Throwable) {
            AppLog.e(TAG, "onReceive action=$action failed", e)
        }
    }

    private fun getController(context: Context): PlaybackController {
        val appContext = context.applicationContext
        val entryPoint = EntryPointAccessors.fromApplication(appContext, WidgetEntryPoint::class.java)
        return entryPoint.playbackController()
    }

    companion object {
        private const val TAG = "KookWidget"
        const val ACTION_PLAY_PAUSE = "ir.miladmedia.fdplayer.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "ir.miladmedia.fdplayer.widget.ACTION_NEXT"
        const val ACTION_PREV = "ir.miladmedia.fdplayer.widget.ACTION_PREV"

        fun updateAllWidgets(context: Context, state: PlaybackState) {
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val component = ComponentName(context, KookPlayerWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return
                val views = buildRemoteViews(context, state)
                for (id in ids) {
                    manager.updateAppWidget(id, views)
                }
            } catch (e: Throwable) {
                AppLog.e(TAG, "updateAllWidgets failed", e)
            }
        }

        private fun buildRemoteViews(context: Context, state: PlaybackState): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_kook_player)
            val track = state.currentTrack

            views.setTextViewText(
                R.id.widget_title,
                track?.title ?: context.getString(R.string.app_name)
            )
            views.setTextViewText(
                R.id.widget_artist,
                track?.artist ?: context.getString(R.string.pick_from_library)
            )

            val playIcon = if (state.isPlaying) {
                android.R.drawable.ic_media_pause
            } else {
                android.R.drawable.ic_media_play
            }
            views.setImageViewResource(R.id.widget_btn_play_pause, playIcon)

            val artBitmap = loadSmallArtwork(context, track?.albumArtUri, track?.contentUri)
            if (artBitmap != null) {
                views.setImageViewBitmap(R.id.widget_album_art, artBitmap)
            } else {
                views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_stat_player)
            }

            val openAppIntent = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)

            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                actionPendingIntent(context, ACTION_PREV, 11)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                actionPendingIntent(context, ACTION_PLAY_PAUSE, 12)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                actionPendingIntent(context, ACTION_NEXT, 13)
            )

            return views
        }

        private fun actionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, KookPlayerWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        private fun loadSmallArtwork(
            context: Context,
            albumArtUriStr: String?,
            contentUriStr: String?
        ): Bitmap? {
            if (!albumArtUriStr.isNullOrBlank()) {
                try {
                    context.contentResolver.openInputStream(Uri.parse(albumArtUriStr))?.use { stream ->
                        BitmapFactory.decodeStream(stream)?.let { return it }
                    }
                } catch (_: Throwable) {
                }
            }
            if (!contentUriStr.isNullOrBlank()) {
                val trackUri = Uri.parse(contentUriStr)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        return context.contentResolver.loadThumbnail(trackUri, Size(192, 192), null)
                    } catch (_: Throwable) {
                    }
                }
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, trackUri)
                    val embedded = retriever.embeddedPicture
                    if (embedded != null) {
                        return BitmapFactory.decodeByteArray(embedded, 0, embedded.size)
                    }
                } catch (_: Throwable) {
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Throwable) {
                    }
                }
            }
            return null
        }
    }
}
