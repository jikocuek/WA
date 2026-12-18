package id.agy.terminal

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var termView: TerminalView
    private lateinit var status: TextView
    private lateinit var ctrlBtn: Button
    private var ctrl = false
    private var account: Account? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val acc = Store.active(this)
        if (acc == null) {
            startActivity(Intent(this, SetupActivity::class.java))
            finish()
            return
        }
        account = acc
        buildUi(acc)
        prepareAndAttach(acc)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate() // ambil akun aktif terbaru
    }

    // ---------------------------------------------------------------- UI
    private fun buildUi(acc: Account) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0B0F14.toInt())
            fitsSystemWindows = true
        }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, 0, 0) }
        bar.addView(TextView(this).apply {
            text = "Antigravity · ${acc.label}"; setTextColor(0xFF9AA7B4.toInt()); textSize = 13f; maxLines = 1
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val menu = Button(this).apply { text = "⋮"; setOnClickListener { showMenu(it) } }
        bar.addView(menu, LinearLayout.LayoutParams(dp(56), dp(44)))
        root.addView(bar)

        status = TextView(this).apply { setTextColor(0xFFFFCC66.toInt()); setPadding(dp(12), dp(4), dp(12), dp(4)); visibility = View.GONE }
        root.addView(status)

        termView = TerminalView(this, null).apply {
            setTerminalViewClient(viewClient)
            isFocusable = true
            isFocusableInTouchMode = true
            setTextSize(dp(14))
        }
        root.addView(termView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val keys = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun key(label: String, seq: String? = null, action: (() -> Unit)? = null) {
            keys.addView(Button(this).apply {
                text = label; isAllCaps = false; minWidth = dp(48); minimumWidth = dp(48)
                setOnClickListener { if (action != null) action() else SessionHost.session?.write(seq ?: "") ; termView.requestFocus() }
            }, LinearLayout.LayoutParams(WRAP_CONTENT, dp(44)))
        }
        key("ESC", "\u001b")
        key("TAB", "\t")
        keys.addView(Button(this).apply {
            text = "CTRL"; minWidth = dp(56); minimumWidth = dp(56)
            ctrlBtn = this
            setOnClickListener { ctrl = !ctrl; updateCtrl(); termView.requestFocus() }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, dp(44)))
        key("^C", "\u0003")
        key("↑", "\u001b[A"); key("↓", "\u001b[B"); key("←", "\u001b[D"); key("→", "\u001b[C")
        key("/", "/"); key("-", "-"); key("|", "|"); key("~", "~")
        key("⌨") { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(termView, 0) }
        root.addView(HorizontalScrollView(this).apply { addView(keys); isHorizontalScrollBarEnabled = false })

        setContentView(root)
    }

    private fun updateCtrl() {
        ctrlBtn.text = if (ctrl) "CTRL•" else "CTRL"
    }

    private fun showMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, "Ganti API key / akun")
            menu.add(0, 2, 1, "Mulai ulang sesi")
            if (BuildConfig.GITHUB_REPO.isNotEmpty()) menu.add(0, 3, 2, "Rilis GitHub (${BuildConfig.GITHUB_REPO})")
            menu.add(0, 4, 3, "Tentang")
            setOnMenuItemClickListener {
                when (it.itemId) {
                    1 -> startActivity(Intent(this@MainActivity, SetupActivity::class.java))
                    2 -> { SessionHost.stop(); account?.let { a -> attach(a) } }
                    3 -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.GITHUB_REPO}/releases")))
                    4 -> Toast.makeText(this@MainActivity, "Antigravity CLI v${BuildConfig.AGY_VERSION} (port Android native)", Toast.LENGTH_LONG).show()
                }
                true
            }
            show()
        }
    }

    // ---------------------------------------------------------------- engine + sesi
    private fun prepareAndAttach(acc: Account) {
        status.visibility = View.VISIBLE
        status.text = "Menyiapkan engine…"
        thread {
            try {
                EngineInstaller.ensure(this) { msg -> ui.post { status.text = msg } }
                ui.post { attach(acc) }
            } catch (e: Exception) {
                ui.post { status.text = "Gagal menyiapkan engine: ${e.message}" }
            }
        }
    }

    private fun hasLse(): Boolean = try {
        File("/proc/cpuinfo").readText().lineSequence()
            .any { it.startsWith("Features") && Regex("\\batomics\\b").containsMatchIn(it) }
    } catch (e: Exception) { true }

    private fun attach(acc: Account) {
        if (Build.SUPPORTED_ABIS.none { it == "arm64-v8a" }) {
            status.visibility = View.VISIBLE
            status.text = "Perangkat bukan arm64 — engine tidak bisa jalan."
            return
        }
        if (!hasLse()) {
            status.visibility = View.VISIBLE
            status.text = "CPU tanpa LSE (ARMv8.1 atomics): agy mungkin crash 'Illegal instruction'."
        } else status.visibility = View.GONE

        val s = SessionHost.ensure(this, acc, sessionClient)
        termView.attachSession(s)
        termView.requestFocus()
        val svc = Intent(this, KeepAliveService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc) else startService(svc)
    }

    // ---------------------------------------------------------------- Termux clients
    private val sessionClient = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) { termView.onScreenUpdated() }
        override fun onTitleChanged(changedSession: TerminalSession) {}
        override fun onSessionFinished(finishedSession: TerminalSession) {
            ui.post {
                status.visibility = View.VISIBLE
                status.text = "Sesi selesai (kode ${finishedSession.exitStatus}). Menu ⋮ → Mulai ulang sesi."
            }
        }
        override fun onCopyTextToClipboard(session: TerminalSession, text: String?) {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("agy", text))
        }
        override fun onPasteTextFromClipboard(session: TerminalSession?) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val t = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString()
            if (t != null) session?.emulator?.paste(t)
        }
        override fun onBell(session: TerminalSession) {}
        override fun onColorsChanged(session: TerminalSession) { termView.invalidate() }
        override fun onTerminalCursorStateChange(state: Boolean) {}
        override fun setTerminalShellPid(session: TerminalSession, pid: Int) {}
        override fun getTerminalCursorStyle(): Int? = null
        override fun logError(tag: String?, message: String?) {}
        override fun logWarn(tag: String?, message: String?) {}
        override fun logInfo(tag: String?, message: String?) {}
        override fun logDebug(tag: String?, message: String?) {}
        override fun logVerbose(tag: String?, message: String?) {}
        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {}
        override fun logStackTrace(tag: String?, e: Exception?) {}
    }

    private val viewClient = object : TerminalViewClient {
        override fun onScale(scale: Float): Float = 1.0f
        override fun onSingleTapUp(e: MotionEvent) {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(termView, 0)
        }
        override fun shouldBackButtonBeMappedToEscape(): Boolean = false
        override fun shouldEnforceCharBasedInput(): Boolean = true
        override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
        override fun isTerminalViewSelected(): Boolean = true
        override fun copyModeChanged(copyMode: Boolean) {}
        override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean = false
        override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false
        override fun onLongPress(event: MotionEvent): Boolean = false
        override fun readControlKey(): Boolean = ctrl
        override fun readAltKey(): Boolean = false
        override fun readShiftKey(): Boolean = false
        override fun readFnKey(): Boolean = false
        override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean {
            if (ctrl) { ctrl = false; ui.post { updateCtrl() } }
            return false
        }
        override fun onEmulatorSet() {}
        override fun logError(tag: String?, message: String?) {}
        override fun logWarn(tag: String?, message: String?) {}
        override fun logInfo(tag: String?, message: String?) {}
        override fun logDebug(tag: String?, message: String?) {}
        override fun logVerbose(tag: String?, message: String?) {}
        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {}
        override fun logStackTrace(tag: String?, e: Exception?) {}
    }
}
