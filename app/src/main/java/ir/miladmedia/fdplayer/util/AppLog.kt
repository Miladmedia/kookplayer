package ir.miladmedia.fdplayer.util

import android.content.Context
import android.os.Build
import android.util.Log
import ir.miladmedia.fdplayer.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Lightweight, file backed diagnostic log.
 *
 * Everything the app does around playback (service start/stop, audio focus, player errors,
 * crashes, memory pressure) is appended to `files/logs/kook_player_log.txt` so the user can
 * open it from Settings and send it back when playback dies unexpectedly.
 *
 * Writes happen on a single background thread, the file is capped at ~400 KB and rotated
 * once, so it can never grow without bound.
 */
object AppLog {

    private const val FILE_NAME = "kook_player_log.txt"
    private const val MAX_FILE_BYTES = 400 * 1024L
    private const val MAX_READ_CHARS = 120_000
    private const val MAX_SHARE_CHARS = 60_000

    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "fd-log-writer").apply { isDaemon = true }
    }

    private val timeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    }

    @Volatile
    private var logDir: File? = null

    @Volatile
    private var installed = false

    fun init(context: Context) {
        if (installed) return
        installed = true

        val appContext = context.applicationContext
        logDir = File(appContext.filesDir, "logs").apply { mkdirs() }

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                // The process is about to die: the async writer would lose this line,
                // so the crash report is written synchronously, straight to the file.
                writeNow(
                    buildLine(
                        "CRASH",
                        "Uncaught exception on thread \"${thread.name}\"",
                        throwable
                    )
                )
            } catch (_: Throwable) {
                // never mask the original crash
            }
            previousHandler?.uncaughtException(thread, throwable)
        }

        write("APP", "===== session started =====")
        write(
            "APP",
            "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • " +
                "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} " +
                "(SDK ${Build.VERSION.SDK_INT})"
        )
    }

    fun d(tag: String, message: String) = write(tag, message, null)

    /**
     * Info line written synchronously. Used for the handful of lifecycle milestones that
     * must be on disk even if the system kills the process a millisecond later (foreground
     * promotion, service start/stop). Never call this in a hot loop.
     */
    fun i(tag: String, message: String) {
        try {
            Log.println(Log.INFO, "KookPlayer", "$tag: $message")
        } catch (_: Throwable) {
        }
        writeNow(buildLine(tag, message, null))
    }

    fun e(tag: String, message: String, error: Throwable? = null) = write(tag, message, error)

    /** Cheap, non-blocking check — safe to call on the main thread. */
    fun hasContent(): Boolean {
        val dir = logDir ?: return false
        return File(dir, FILE_NAME).let { it.exists() && it.length() > 0L }
    }

    /** Full (capped) log, oldest content first. Safe to call from a background thread. */
    fun read(): String {
        val dir = logDir ?: return ""
        flushPendingWrites()
        val text = buildString {
            File(dir, "$FILE_NAME.old").takeIf { it.exists() }?.let { append(readSafely(it)) }
            File(dir, FILE_NAME).takeIf { it.exists() }?.let { append(readSafely(it)) }
        }
        return if (text.length > MAX_READ_CHARS) text.takeLast(MAX_READ_CHARS) else text
    }

    /** Compact version suitable for an Intent extra. */
    fun readForSharing(): String {
        val text = read()
        return if (text.length > MAX_SHARE_CHARS) {
            "…(trimmed)\n" + text.takeLast(MAX_SHARE_CHARS)
        } else {
            text
        }
    }

    fun clear() {
        val dir = logDir ?: return
        writer.execute {
            try {
                File(dir, FILE_NAME).delete()
                File(dir, "$FILE_NAME.old").delete()
            } catch (_: Throwable) {
            }
        }
        write("APP", "log cleared by user")
    }

    private fun readSafely(file: File): String = try {
        file.readText()
    } catch (_: Throwable) {
        ""
    }

    private fun flushPendingWrites() {
        try {
            writer.submit {}.get(2, TimeUnit.SECONDS)
        } catch (_: Throwable) {
        }
    }

    private fun buildLine(tag: String, message: String, error: Throwable?): String = buildString {
        append(timeFormat.get()?.format(Date()) ?: "")
        append(" [").append(tag).append("] ").append(message)
        if (error != null) {
            append('\n').append(Log.getStackTraceString(error))
        }
        append('\n')
    }

    private fun write(tag: String, message: String, error: Throwable? = null) {
        val line = buildLine(tag, message, error)

        try {
            Log.println(if (error == null) Log.INFO else Log.ERROR, "KookPlayer", "$tag: $message")
        } catch (_: Throwable) {
        }

        val dir = logDir ?: return

        // Errors and crashes must survive an immediate process kill, so they are written
        // synchronously (a single append, a few milliseconds). Normal tracing stays
        // asynchronous to keep the main thread free.
        if (error != null || tag == "CRASH") {
            writeNow(line)
            return
        }

        writer.execute {
            try {
                appendToFile(dir, line)
            } catch (_: Throwable) {
                // logging must never break playback
            }
        }
    }

    private fun writeNow(line: String) {
        val dir = logDir ?: return
        try {
            appendToFile(dir, line)
        } catch (_: Throwable) {
            // logging must never break playback
        }
    }

    private fun appendToFile(dir: File, line: String) {
        val file = File(dir, FILE_NAME)
        if (file.length() > MAX_FILE_BYTES) {
            val old = File(dir, "$FILE_NAME.old")
            old.delete()
            file.renameTo(old)
        }
        file.appendText(line)
    }
}
