package ir.miladmedia.fdplayer.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import ir.miladmedia.fdplayer.MainActivity
import ir.miladmedia.fdplayer.R
import ir.miladmedia.fdplayer.domain.repository.AudioRepository
import ir.miladmedia.fdplayer.domain.repository.BluetoothRuleRepository
import ir.miladmedia.fdplayer.domain.repository.PlaybackController
import ir.miladmedia.fdplayer.domain.repository.PlaylistRepository
import ir.miladmedia.fdplayer.domain.usecase.MatchBluetoothRuleUseCase
import ir.miladmedia.fdplayer.util.AppLog
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@AndroidEntryPoint
class BluetoothAutoplayService : Service() {

    @Inject lateinit var bluetoothRuleRepository: BluetoothRuleRepository
    @Inject lateinit var playlistRepository: PlaylistRepository
    @Inject lateinit var audioRepository: AudioRepository
    @Inject lateinit var playbackController: PlaybackController
    @Inject lateinit var matchBluetoothRuleUseCase: MatchBluetoothRuleUseCase

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        AppLog.e(TAG, "Unhandled error in BluetoothAutoplayService scope", throwable)
        isAutoplayInProgress.set(false)
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
    private val isAutoplayInProgress = AtomicBoolean(false)
    private var lastHandledAddress: String? = null
    private var lastHandledTimestampMs: Long = 0L
    private var autoplayJob: Job? = null
    private var receiverRegistered = false

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            try {
                if (!hasBluetoothConnectPermission(context)) {
                    stopSelf()
                    return
                }

                when (intent.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> {
                        val device: BluetoothDevice? = extractBluetoothDevice(intent)
                        device?.let { onDeviceConnected(it) }
                    }

                    BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                        val state = intent.getIntExtra(
                            BluetoothProfile.EXTRA_STATE,
                            BluetoothProfile.STATE_DISCONNECTED
                        )
                        val device: BluetoothDevice? = extractBluetoothDevice(intent)
                        if (state == BluetoothProfile.STATE_CONNECTED && device != null) {
                            onDeviceConnected(device)
                        } else if (state == BluetoothProfile.STATE_DISCONNECTED &&
                            device?.address == lastHandledAddress
                        ) {
                            lastHandledAddress = null
                        }
                    }

                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        val device: BluetoothDevice? = extractBluetoothDevice(intent)
                        if (device?.address == lastHandledAddress) {
                            lastHandledAddress = null
                        }
                    }

                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        val adapterState = intent.getIntExtra(
                            BluetoothAdapter.EXTRA_STATE,
                            BluetoothAdapter.ERROR
                        )
                        if (adapterState == BluetoothAdapter.STATE_OFF) {
                            lastHandledAddress = null
                            isAutoplayInProgress.set(false)
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.e(TAG, "Error inside Bluetooth broadcast receiver", e)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        AppLog.i(TAG, "onCreate")
        try {
            // Permission first: on Android 14+ startForeground() with the connectedDevice
            // type is rejected outright when BLUETOOTH_CONNECT is missing, so there is no
            // point trying to promote the service in that state. We are always started with
            // startService() (never startForegroundService()), so stopping here does not
            // break the 5-second foreground contract and cannot kill the process.
            if (!hasBluetoothConnectPermission(this)) {
                AppLog.i(TAG, "onCreate: no BLUETOOTH_CONNECT permission, stopping")
                stopSelf()
                return
            }

            if (!promoteToForegroundSafely()) {
                AppLog.e(TAG, "onCreate: could not go foreground, stopping")
                isServiceAlive.set(false)
                stopSelf()
                return
            }
            isServiceAlive.set(true)

            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            }
            ContextCompat.registerReceiver(
                this,
                btReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
            AppLog.d(TAG, "receiver registered, service ready")
        } catch (e: Throwable) {
            AppLog.e(TAG, "onCreate failed, stopping service", e)
            isServiceAlive.set(false)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppLog.i(TAG, "onStartCommand startId=$startId action=${intent?.action}")
        return try {
            if (!hasBluetoothConnectPermission(this)) {
                AppLog.i(TAG, "onStartCommand: no BLUETOOTH_CONNECT permission, stopping")
                stopSelf()
                return START_NOT_STICKY
            }
            if (!promoteToForegroundSafely()) {
                AppLog.e(TAG, "onStartCommand: could not go foreground, stopping")
                isServiceAlive.set(false)
                stopSelf()
                return START_NOT_STICKY
            }
            // NOT sticky: the service is (re)started from MainActivity.onResume() and after
            // Bluetooth rules change. A background restart on Android 12+ would only be
            // refused (ForegroundServiceStartNotAllowedException) and would risk the
            // process being killed, so we opt out of automatic restarts.
            START_NOT_STICKY
        } catch (e: Throwable) {
            // Never let a service start failure escape as an uncaught exception:
            // that is what closes the whole app right after playback starts.
            AppLog.e(TAG, "onStartCommand failed, stopping service", e)
            isServiceAlive.set(false)
            stopSelf()
            START_NOT_STICKY
        }
    }

    private fun promoteToForegroundSafely(): Boolean {
        return try {
            createNotificationChannel()
            val notification = buildForegroundNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            AppLog.i(
                TAG,
                "foreground started sdk=${Build.VERSION.SDK_INT} " +
                    "type=connectedDevice notificationsEnabled=${areNotificationsEnabled()}"
            )
            true
        } catch (e: Throwable) {
            AppLog.e(
                TAG,
                "Unable to promote BluetoothAutoplayService to foreground " +
                    "(sdk=${Build.VERSION.SDK_INT})",
                e
            )
            false
        }
    }

    private fun areNotificationsEnabled(): Boolean = try {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.areNotificationsEnabled() ?: false
    } catch (_: Throwable) {
        false
    }

    private fun onDeviceConnected(device: BluetoothDevice) {
        val address = try {
            device.address
        } catch (e: SecurityException) {
            AppLog.e(TAG, "device.address unavailable", e)
            stopSelf()
            return
        }

        val now = System.currentTimeMillis()
        if (isAutoplayInProgress.get() && address == lastHandledAddress) {
            return
        }
        if (address == lastHandledAddress && (now - lastHandledTimestampMs) < DUPLICATE_COOLDOWN_MS) {
            return
        }

        lastHandledAddress = address
        lastHandledTimestampMs = now
        isAutoplayInProgress.set(true)

        autoplayJob?.cancel()
        autoplayJob = serviceScope.launch {
            try {
                val activeRules = bluetoothRuleRepository.getActiveRules()
                val matchedRule = matchBluetoothRuleUseCase(activeRules, address)

                val extraDelayMs = (matchedRule?.latencySec ?: 0).coerceAtLeast(0) * 1000L
                delay(BASE_STABILIZATION_DELAY_MS + extraDelayMs)

                if (matchedRule != null) {
                    val targetPlaylistId = matchedRule.playlistId
                    if (targetPlaylistId != null) {
                        val playlist = playlistRepository.getPlaylistById(targetPlaylistId)
                        val tracks = if (playlist != null && playlist.trackIds.isNotEmpty()) {
                            audioRepository.getTracksByIds(playlist.trackIds)
                        } else {
                            emptyList()
                        }

                        if (tracks.isNotEmpty()) {
                            playbackController.playTracks(
                                tracks = tracks,
                                startIndex = 0,
                                shuffle = matchedRule.shuffle
                            )
                            return@launch
                        }
                    }
                    if (matchedRule.shuffle) {
                        playbackController.toggleShuffle()
                    }
                    resumeOrFallbackToLibrary()
                } else {
                    resumeOrFallbackToLibrary()
                }
            } catch (e: Exception) {
                AppLog.e(TAG, "Autoplay execution failed", e)
            } finally {
                isAutoplayInProgress.set(false)
            }
        }
    }

    private suspend fun resumeOrFallbackToLibrary() {
        val currentState = playbackController.playbackState.value
        if (currentState.queue.isNotEmpty()) {
            playbackController.playOrResumeCurrent()
        } else {
            val allTracks = audioRepository.refreshTracks()
            if (allTracks.isNotEmpty()) {
                playbackController.playTracks(allTracks, startIndex = 0, shuffle = false)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_bt_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildForegroundNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_player)
            .setContentTitle(getString(R.string.notif_bt_title))
            .setContentText(getString(R.string.notif_bt_text))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        AppLog.i(TAG, "onDestroy")
        isServiceAlive.set(false)
        startRequested.set(false)
        autoplayJob?.cancel()
        if (receiverRegistered) {
            try {
                unregisterReceiver(btReceiver)
            } catch (_: IllegalArgumentException) {
            }
            receiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "BT_AUTO"
        private const val CHANNEL_ID = "fd_bluetooth_autoplay_channel"
        private const val NOTIFICATION_ID = 2042
        private const val BASE_STABILIZATION_DELAY_MS = 2500L
        private const val DUPLICATE_COOLDOWN_MS = 10_000L

        /** Avoid re-starting the foreground service on every Activity.onResume(). */
        private val isServiceAlive = AtomicBoolean(false)

        /**
         * Set the moment a start is requested. `isServiceAlive` only becomes true once
         * `onCreate` has run, so two quick calls (Application + Activity) would otherwise
         * both queue a start and deliver startId=1 and startId=2 back to back.
         */
        private val startRequested = AtomicBoolean(false)

        /** Timestamp of the last start request, used to recover from a refused start. */
        @Volatile
        private var startRequestedAtMs = 0L
        private const val START_RETRY_WINDOW_MS = 15_000L

        fun hasBluetoothConnectPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun startIfPermitted(context: Context) {
            if (!hasBluetoothConnectPermission(context)) return
            if (isServiceAlive.get()) return
            val now = System.currentTimeMillis()
            if (startRequested.get() &&
                now - startRequestedAtMs < START_RETRY_WINDOW_MS
            ) {
                return
            }
            startRequested.set(true)
            startRequestedAtMs = now
            try {
                val intent = Intent(context, BluetoothAutoplayService::class.java)
                // startService(), not startForegroundService(): all call sites run while an
                // Activity is visible, so a plain start is allowed, and it does not put the
                // service under the 5-second "must call startForeground()" contract. The
                // service promotes itself to the foreground in onCreate(). If that promotion
                // ever fails we simply stop — instead of the system killing the process for
                // a missed deadline.
                context.startService(intent)
                AppLog.d(TAG, "startService requested")
            } catch (e: Throwable) {
                startRequested.set(false)
                AppLog.e(TAG, "Skipped starting BluetoothAutoplayService", e)
            }
        }
    }
}
