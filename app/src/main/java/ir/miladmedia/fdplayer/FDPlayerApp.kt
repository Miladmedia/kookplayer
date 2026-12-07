package ir.miladmedia.fdplayer

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import ir.miladmedia.fdplayer.util.AppLog
import javax.inject.Inject

@HiltAndroidApp
class FDPlayerApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        AppLog.d("APP", "FDPlayerApp.onCreate")
        // NOTE: the Bluetooth autoplay service is intentionally NOT started from here.
        // Application.onCreate also runs when the process is created in the background,
        // and starting a foreground service from the background throws
        // ForegroundServiceStartNotAllowedException on Android 12+ (and is what produced
        // the back-to-back startId=1 / startId=2 pair). It is started from
        // MainActivity.onResume() and after Bluetooth rules change instead.
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            AppLog.d("MEMORY", "onTrimMemory level=$level")
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        AppLog.e("MEMORY", "onLowMemory fired")
    }
}
