package dev.vexia.alpineterm

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.termux.terminal.KeyHandler
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), TerminalService.UiHost, TerminalViewClient {

    private lateinit var terminalView: TerminalView
    private lateinit var loadingStatus: TextView

    private var service: TerminalService? = null
    private var session: TerminalSession? = null
    private var bound = false

    // One-shot modifier state driven by the CTRL / ALT extra keys.
    private var ctrlActive = false
    private var altActive = false

    // Command prefilled via the alpineterm://run deep link from Vexia Dash.
    private var pendingCommand: String? = null

    // Tracked text size in pixels for pinch-to-zoom.
    private var textSizePx = 0

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val svc = (binder as TerminalService.LocalBinder).service
            service = svc
            // Delivers onSessionReady immediately when a session already exists.
            svc.setUiHost(this@MainActivity)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        window.statusBarColor = ContextCompat.getColor(this, R.color.bg)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.bg)

        terminalView = findViewById(R.id.terminal_view)
        loadingStatus = findViewById(R.id.loading_status)

        terminalView.setTerminalViewClient(this)

        // TerminalView requires an explicit text size: it creates its
        // renderer lazily inside setTextSize().
        textSizePx = (14f * resources.displayMetrics.scaledDensity).roundToInt()
        terminalView.setTextSize(textSizePx)

        wireExtraKeys()
        requestNotificationPermissionIfNeeded()
        consumeDeepLink(intent)

        if (RootfsInstaller.isInstalled(this)) {
            openTerminal()
        } else {
            beginRootfsInstall()
        }
    }

    override fun onStart() {
        super.onStart()
        if (!bound && service == null && RootfsInstaller.isInstalled(this)) {
            bindTerminalService()
        }
    }

    override fun onStop() {
        super.onStop()
        // Keep the session running in the service; only detach the UI host.
        service?.setUiHost(null)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (bound) {
            unbindService(connection)
            bound = false
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeDeepLink(intent)
        deliverPendingCommand()
    }

    /** Captures `alpineterm://run?cmd=<command>` from Vexia Dash. */
    private fun consumeDeepLink(intent: Intent?) {
        val cmd = intent?.data
            ?.takeIf { it.scheme == "alpineterm" }
            ?.getQueryParameter("cmd")
        if (!cmd.isNullOrBlank()) pendingCommand = cmd
    }

    /** Types the prefilled command into the live session, once it exists. */
    private fun deliverPendingCommand() {
        val cmd = pendingCommand ?: return
        val session = this.session ?: return
        pendingCommand = null
        val bytes = ("$cmd\n").toByteArray(Charsets.UTF_8)
        session.write(bytes, 0, bytes.size)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Minimize instead of destroying: the terminal keeps running.
        moveTaskToBack(true)
    }

    // ---------------------------------------------------------------- boot flow

    private fun beginRootfsInstall() {
        loadingStatus.visibility = TextView.VISIBLE
        loadingStatus.text = getString(R.string.preparing_rootfs)
        Thread({
            val ok = RootfsInstaller.install(this) { message ->
                runOnUiThread { loadingStatus.text = message }
            }
            runOnUiThread {
                if (ok) {
                    loadingStatus.visibility = TextView.GONE
                    openTerminal()
                } else {
                    loadingStatus.text = getString(R.string.install_failed)
                }
            }
        }, "rootfs-installer").start()
    }

    private fun openTerminal() {
        loadingStatus.visibility = TextView.GONE
        bindTerminalService()
    }

    private fun bindTerminalService() {
        val intent = Intent(this, TerminalService::class.java)
        ContextCompat.startForegroundService(this, intent)
        bindService(intent, connection, Context.BIND_AUTO_CREATE)
        bound = true
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_POST_NOTIFICATIONS
            )
        }
    }

    // ---------------------------------------------------------------- extra keys

    private fun wireExtraKeys() {
        findViewById<Button>(R.id.key_esc).setOnClickListener {
            terminalView.handleKeyCode(KeyEvent.KEYCODE_ESCAPE, 0)
            clearModifiers()
        }
        findViewById<Button>(R.id.key_tab).setOnClickListener {
            terminalView.handleKeyCode(KeyEvent.KEYCODE_TAB, 0)
            clearModifiers()
        }
        findViewById<Button>(R.id.key_ctrl).setOnClickListener {
            ctrlActive = !ctrlActive
            refreshModifierUi()
        }
        findViewById<Button>(R.id.key_alt).setOnClickListener {
            altActive = !altActive
            refreshModifierUi()
        }
        findViewById<Button>(R.id.key_up).setOnClickListener {
            terminalView.handleKeyCode(KeyEvent.KEYCODE_DPAD_UP, keyMod())
            clearModifiers()
        }
        findViewById<Button>(R.id.key_down).setOnClickListener {
            terminalView.handleKeyCode(KeyEvent.KEYCODE_DPAD_DOWN, keyMod())
            clearModifiers()
        }
        findViewById<Button>(R.id.key_left).setOnClickListener {
            terminalView.handleKeyCode(KeyEvent.KEYCODE_DPAD_LEFT, keyMod())
            clearModifiers()
        }
        findViewById<Button>(R.id.key_right).setOnClickListener {
            terminalView.handleKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT, keyMod())
            clearModifiers()
        }
        findViewById<Button>(R.id.key_minus).setOnClickListener {
            terminalView.inputCodePoint('-'.code, false, false)
            clearModifiers()
        }
        findViewById<Button>(R.id.key_slash).setOnClickListener {
            terminalView.inputCodePoint('/'.code, false, false)
            clearModifiers()
        }
        findViewById<Button>(R.id.key_pipe).setOnClickListener {
            terminalView.inputCodePoint('|'.code, false, false)
            clearModifiers()
        }
    }

    private fun keyMod(): Int {
        var mod = 0
        if (ctrlActive) mod = mod or KeyHandler.KEYMOD_CTRL
        if (altActive) mod = mod or KeyHandler.KEYMOD_ALT
        return mod
    }

    private fun clearModifiers() {
        if (ctrlActive || altActive) {
            ctrlActive = false
            altActive = false
            refreshModifierUi()
        }
    }

    private fun refreshModifierUi() {
        val ctrlButton = findViewById<Button>(R.id.key_ctrl)
        val altButton = findViewById<Button>(R.id.key_alt)

        val activeBg = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.key_bg_active))
        val idleBg = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.key_bg))
        val activeText = ContextCompat.getColor(this, R.color.key_text_active)
        val idleText = ContextCompat.getColor(this, R.color.key_text)

        ctrlButton.backgroundTintList = if (ctrlActive) activeBg else idleBg
        ctrlButton.setTextColor(if (ctrlActive) activeText else idleText)

        altButton.backgroundTintList = if (altActive) activeBg else idleBg
        altButton.setTextColor(if (altActive) activeText else idleText)
    }

    // ---------------------------------------------------------------- UiHost

    override fun onSessionReady(session: TerminalSession) {
        this.session = session
        terminalView.attachSession(session)
        deliverPendingCommand()
    }

    override fun onSessionTextChanged() {
        terminalView.onScreenUpdated()
    }

    override fun onSessionFinished() {
        session = null
        loadingStatus.visibility = TextView.VISIBLE
        loadingStatus.text = getString(R.string.session_ended)
    }

    override fun onCopyTextToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Terminal", text))
    }

    override fun onPasteTextFromClipboard(session: TerminalSession) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = clipboard.primaryClip ?: return
        if (clip.itemCount <= 0) return
        val text = clip.getItemAt(0).coerceToText(this)?.toString() ?: return
        if (text.isEmpty()) return
        val bytes = text.toByteArray(Charsets.UTF_8)
        session.write(bytes, 0, bytes.size)
    }

    override fun onBell() {
        // Intentionally silent: no audio files, and the chime is reserved
        // for in-app alert flows.
    }

    override fun onTitleChanged() {
        // The activity title is static.
    }

    override fun onColorsChanged() {
        terminalView.invalidate()
    }

    override fun onCursorStateChange(state: Boolean) {
        // Cursor blink handled inside TerminalView.
    }

    // ---------------------------------------------------------------- TerminalViewClient

    override fun onScale(scale: Float): Float {
        // Pinch-to-zoom: grow or shrink the terminal font, clamped to sane bounds.
        textSizePx = (textSizePx * scale).roundToInt().coerceIn(MIN_TEXT_SIZE_PX, MAX_TEXT_SIZE_PX)
        terminalView.setTextSize(textSizePx)
        // Report the gesture as fully consumed so sizes do not compound.
        return 1f
    }

    override fun onSingleTapUp(e: MotionEvent?) {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(terminalView, 0)
    }

    override fun shouldBackButtonBeMappedToEscape(): Boolean = false

    override fun shouldEnforceCharBasedInput(): Boolean = false

    override fun shouldUseCtrlSpaceWorkaround(): Boolean = false

    override fun isTerminalViewSelected(): Boolean = false

    override fun copyModeChanged(copyMode: Boolean) {
        // No copy-mode chrome in this app.
    }

    override fun onKeyDown(keyCode: Int, e: KeyEvent?, session: TerminalSession?): Boolean {
        // Honor one-shot CTRL/ALT toggles on hardware/IME key events.
        if (!ctrlActive && !altActive) return false
        if (keyCode < KeyEvent.KEYCODE_A || keyCode > KeyEvent.KEYCODE_Z || session == null) return false

        val letter = 'a'.code + (keyCode - KeyEvent.KEYCODE_A)
        if (ctrlActive) {
            session.writeCodePoint(altActive, letter - 'a'.code + 1)
        } else {
            session.writeCodePoint(true, letter)
        }
        clearModifiers()
        return true
    }

    override fun onKeyUp(keyCode: Int, e: KeyEvent?): Boolean = false

    override fun onLongPress(event: MotionEvent?): Boolean = false

    override fun readControlKey(): Boolean = ctrlActive

    override fun readAltKey(): Boolean = altActive

    override fun readShiftKey(): Boolean = false

    override fun readFnKey(): Boolean = false

    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession?): Boolean {
        // Modifiers are one-shot: reset after any typed character. The
        // captured ctrlDown/altDown values are already applied upstream.
        clearModifiers()
        return false
    }

    override fun onEmulatorSet() {
        Log.d(TAG, "Terminal emulator attached")
    }

    // ---------------------------------------------------------------- logging (TerminalViewClient)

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

    companion object {
        private const val TAG = "VexiaAlpine"
        private const val REQUEST_POST_NOTIFICATIONS = 1001
        private const val MIN_TEXT_SIZE_PX = 12
        private const val MAX_TEXT_SIZE_PX = 90
    }
}
