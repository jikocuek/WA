package id.agy.terminal

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

/** Input API key manual + deteksi akun otomatis (clipboard & verifikasi ke API). */
class SetupActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var forceBtn: Button
    private lateinit var list: LinearLayout
    private var lastChecked = ""
    private var busy = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(20))
            setBackgroundColor(0xFF0B0F14.toInt())
        }
        col.addView(TextView(this).apply {
            text = "Antigravity"; textSize = 26f; setTextColor(Color.WHITE)
        })
        col.addView(TextView(this).apply {
            text = "Masukkan Gemini API key. Key yang valid terdeteksi otomatis (dari clipboard atau ketikan) lalu diverifikasi dan disimpan terenkripsi di perangkat."
            setTextColor(0xFF9AA7B4.toInt()); setPadding(0, dp(8), 0, dp(16))
        })
        input = EditText(this).apply {
            hint = "AIza…"
            setTextColor(Color.WHITE); setHintTextColor(0xFF5B6773.toInt())
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
        }
        col.addView(input, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(Button(this).apply {
            text = "Tempel"
            setOnClickListener { pasteFromClipboard(force = true) }
        })
        row.addView(Button(this).apply {
            text = "Verifikasi & Simpan"
            setOnClickListener { verify(input.text.toString().trim()) }
        })
        col.addView(row)

        status = TextView(this).apply { setTextColor(0xFF9AA7B4.toInt()); setPadding(0, dp(12), 0, dp(4)) }
        col.addView(status)
        forceBtn = Button(this).apply {
            text = "Simpan tanpa verifikasi"; visibility = View.GONE
            setOnClickListener { saveUnverified(input.text.toString().trim()) }
        }
        col.addView(forceBtn)

        col.addView(TextView(this).apply {
            text = "Akun tersimpan"; setTextColor(Color.WHITE); textSize = 16f; setPadding(0, dp(20), 0, dp(6))
        })
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(list)

        setContentView(ScrollView(this).apply { addView(col); setBackgroundColor(0xFF0B0F14.toInt()); isFillViewport = true })

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val t = s.toString().trim()
                if (AccountDetector.KEY_REGEX.matches(t) && t != lastChecked) verify(t)
            }
        })
        refreshList()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && input.text.isNullOrEmpty()) pasteFromClipboard(force = false)
    }

    private fun clipKey(): String? {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val txt = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString() ?: return null
        return AccountDetector.KEY_REGEX.find(txt)?.value
    }

    private fun pasteFromClipboard(force: Boolean) {
        val k = clipKey()
        if (k != null) {
            status.text = "API key terdeteksi di clipboard."
            input.setText(k)
        } else if (force) {
            status.text = "Tidak ada API key (AIza…) di clipboard."
        }
    }

    private fun verify(key: String) {
        if (busy) return
        if (!AccountDetector.KEY_REGEX.matches(key)) {
            status.text = "Format key tidak dikenali (harus berawalan AIza dan 39 karakter)."
            forceBtn.visibility = View.VISIBLE
            return
        }
        busy = true; lastChecked = key; forceBtn.visibility = View.GONE
        status.text = "Mendeteksi akun…"
        thread {
            val r = AccountDetector.detect(key)
            ui.post {
                busy = false
                status.text = r.message
                if (r.ok && r.account != null) {
                    Store.save(this, r.account)
                    goMain()
                } else if (r.network) {
                    forceBtn.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun saveUnverified(key: String) {
        if (key.length < 20) { status.text = "Key terlalu pendek."; return }
        val acc = Account(AccountDetector.idOf(key), "Gemini API ••••${key.takeLast(4)}", "belum diverifikasi", key)
        Store.save(this, acc)
        goMain()
    }

    private fun refreshList() {
        list.removeAllViews()
        val accs = Store.accounts(this)
        val active = Store.active(this)?.id
        if (accs.isEmpty()) {
            list.addView(TextView(this).apply { text = "Belum ada."; setTextColor(0xFF5B6773.toInt()) })
            return
        }
        accs.forEach { a ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            r.addView(TextView(this).apply {
                text = (if (a.id == active) "● " else "○ ") + a.label + "\n" + a.detail
                setTextColor(Color.WHITE)
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            r.addView(Button(this).apply {
                text = "Pakai"
                setOnClickListener { Store.setActive(this@SetupActivity, a.id); goMain() }
            })
            r.addView(Button(this).apply {
                text = "Hapus"
                setOnClickListener {
                    Store.remove(this@SetupActivity, a.id)
                    if (Store.accounts(this@SetupActivity).isEmpty()) SessionHost.stop()
                    refreshList()
                }
            })
            list.addView(r)
        }
    }

    private fun goMain() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}
