package id.agy.terminal

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.widget.TextView

object Ui {
    const val BG = 0xFF0B0F14.toInt()
    const val SURFACE = 0xFF121821.toInt()
    const val SURFACE2 = 0xFF1B2431.toInt()
    const val ACCENT = 0xFF7CC4FF.toInt()
    const val TEXT = 0xFFE6EDF3.toInt()
    const val MUTED = 0xFF8B98A5.toInt()
    const val DANGER = 0xFFFF7B72.toInt()

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun rounded(c: Context, color: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(c, radiusDp).toFloat() }

    private fun withRipple(base: GradientDrawable) =
        RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), base, null)

    /** Tombol kecil bulat (extra keys, ikon top bar). */
    fun chip(c: Context, text: String, onClick: () -> Unit) = TextView(c).apply {
        this.text = text; setTextColor(TEXT); textSize = 14f; gravity = Gravity.CENTER
        minWidth = dp(c, 44); minHeight = dp(c, 38)
        setPadding(dp(c, 12), 0, dp(c, 12), 0)
        background = withRipple(rounded(c, SURFACE2, 10))
        isClickable = true
        setOnClickListener { onClick() }
    }

    /** Tombol utama (aksen). */
    fun primary(c: Context, text: String, onClick: () -> Unit) = TextView(c).apply {
        this.text = text; setTextColor(0xFF06121F.toInt()); textSize = 15f; typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; minHeight = dp(c, 46)
        setPadding(dp(c, 18), 0, dp(c, 18), 0)
        background = withRipple(rounded(c, ACCENT, 12))
        isClickable = true
        setOnClickListener { onClick() }
    }

    /** Baris menu drawer. */
    fun item(c: Context, text: String, onClick: () -> Unit) = TextView(c).apply {
        this.text = text; setTextColor(TEXT); textSize = 15f; gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(c, 48)
        setPadding(dp(c, 16), 0, dp(c, 16), 0)
        background = withRipple(rounded(c, 0x00000000, 10))
        isClickable = true
        setOnClickListener { onClick() }
    }
}
