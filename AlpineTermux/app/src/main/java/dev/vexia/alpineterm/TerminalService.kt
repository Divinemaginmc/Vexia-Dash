package dev.vexia.alpineterm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import java.io.File

/**
 * Foreground service owning the [TerminalSession].
 *
 * The session runs here — not in the activity — so Alpine processes
 * (daemons, servers, long scripts) survive when the user leaves the app.
 * A persistent notification keeps the service alive and offers an
 * "Exit" action to cleanly kill the session.
 */
class TerminalService : Service() {

    /** Bridge used by the activity to receive session callbacks on the main thread. */
    interface UiHost {
        fun onSessionReady(session: TerminalSession)
        fun onSessionTextChanged()
        fun onSessionFinished()
        fun onCopyTextToClipboard(text: String)
        fun onPasteTextFromClipboard(session: TerminalSession)
        fun onBell()
        fun onTitleChanged()
        fun onColorsChanged()
        fun onCursorStateChange(state: Boolean)
    }

    inner class LocalBinder : Binder() {
        val service: TerminalService
            get() = this@TerminalService
    }

    private inner class SessionClient : TerminalSessionClient {

        private val mainHandler = Handler(Looper.getMainLooper())

        override fun onTextChanged(changedSession: TerminalSession) {
            mainHandler.post { uiHost?.onSessionTextChanged() }
        }

        override fun onTitleChanged(changedSession: TerminalSession) {
            mainHandler.post { uiHost?.onTitleChanged() }
        }

        override fun onSessionFinished(finishedSession: TerminalSession) {
            mainHandler.post {
                uiHost?.onSessionFinished()
                stopAndExit()
            }
        }

        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
            mainHandler.post { uiHost?.onCopyTextToClipboard(text) }
        }

        override fun onPasteTextFromClipboard(session: TerminalSession) {
            mainHandler.post { uiHost?.onPasteTextFromClipboard(session) }
        }

        override fun onBell(session: TerminalSession) {
            mainHandler.post { uiHost?.onBell() }
        }

        override fun onColorsChanged(session: TerminalSession) {
            mainHandler.post { uiHost?.onColorsChanged() }
        }

        override fun onTerminalCursorStateChange(state: Boolean) {
            mainHandler.post { uiHost?.onCursorStateChange(state) }
        }

        override fun getTerminalCursorStyle(): Integer = Integer.valueOf(CURSOR_STYLE_BLOCK)

        override fun logError(tag: String, message: String) {
            Log.e(tag, message)
        }

        override fun logWarn(tag: String, message: String) {
            Log.w(tag, message)
        }

        override fun logInfo(tag: String, message: String) {
            Log.i(tag, message)
        }

        override fun logDebug(tag: String, message: String) {
            Log.d(tag, message)
        }

        override fun logVerbose(tag: String, message: String) {
            Log.v(tag, message)
        }

        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {
            Log.e(tag, message, e)
        }

        override fun logStackTrace(tag: String, e: Exception) {
            Log.e(tag, "stack trace", e)
        }
    }

    private val binder = LocalBinder()
    private val sessionClient = SessionClient()

    var session: TerminalSession? = null
        private set

    private var uiHost: UiHost? = null
    private var wakeLock: PowerManager.WakeLock? = null

    fun setUiHost(host: UiHost?) {
        uiHost = host
        if (host != null) {
            session?.let { host.onSessionReady(it) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_EXIT) {
            stopAndExit()
            return START_NOT_STICKY
        }

        startForegroundCompat()
        acquireWakeLock()
        ensureSession()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        uiHost = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    /** Creates and spawns the proot session exactly once. */
    private fun ensureSession() {
        if (session != null) return

        val proot = File(applicationInfo.nativeLibraryDir, "libproot.so")
        if (!proot.isFile) {
            Log.e(TAG, "libproot.so missing from ${applicationInfo.nativeLibraryDir}")
            stopAndExit()
            return
        }
        val rootfs = RootfsInstaller.rootfsDir(this)
        if (!RootfsInstaller.isInstalled(this)) {
            Log.e(TAG, "Rootfs is not installed yet")
            stopAndExit()
            return
        }

        val env = arrayOf(
            "HOME=/root",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "TERM=xterm-256color",
            "TMPDIR=/tmp",
            "PROOT_TMP_DIR=/tmp",
            "LD_LIBRARY_PATH=/usr/lib:/lib"
        )

        // JNI.createSubprocess() runs execvp(shellPath, argv) where argv is
        // exactly the args array — argv[0] must therefore be provided here.
        val argv = arrayOf(
            "proot",
            "--link2symlink",
            "-0",
            "-r", rootfs.absolutePath,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-w", "/root",
            "/bin/sh", "--login"
        )

        val newSession = TerminalSession(
            proot.absolutePath,
            filesDir.absolutePath,
            argv,
            env,
            Integer.valueOf(TRANSCRIPT_ROWS),
            sessionClient
        )
        session = newSession

        // Spawn the shell immediately at a default size so background work
        // starts even if no UI is attached; TerminalView resizes on attach.
        newSession.initializeEmulator(DEFAULT_COLUMNS, DEFAULT_ROWS)

        uiHost?.onSessionReady(newSession)
    }

    private fun startForegroundCompat() {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val exitIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TerminalService::class.java).setAction(ACTION_EXIT),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.notif_action_exit),
                exitIntent
            )
            .build()

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            channel.setShowBadge(false)
            channel.setSound(null, null)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vexia:terminal").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    /** Kill the session cleanly and tear the service down. */
    private fun stopAndExit() {
        session?.let { current ->
            try {
                if (current.isRunning) current.finishIfRunning()
            } catch (e: Exception) {
                Log.w(TAG, "Error while finishing session", e)
            }
        }
        session = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val TAG = "TerminalService"

        const val ACTION_EXIT = "dev.vexia.alpineterm.action.EXIT"
        const val CHANNEL_ID = "terminal_session"
        const val NOTIFICATION_ID = 7402

        private const val TRANSCRIPT_ROWS = 2000
        private const val DEFAULT_COLUMNS = 80
        private const val DEFAULT_ROWS = 25
        private const val CURSOR_STYLE_BLOCK = 0

        @Volatile
        var instance: TerminalService? = null
            private set
    }
}
