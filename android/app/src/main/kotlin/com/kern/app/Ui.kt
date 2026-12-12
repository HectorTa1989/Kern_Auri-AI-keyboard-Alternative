package com.kern.app

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.kern.ime.Fonts
import com.kern.ime.Theme

/** Small helpers so the app's screens follow the same rules as the keyboard: tokens only, no cards, ink bars, sentence case. */
class Ui(val context: Context) {
    val theme = Theme(context)
    private fun px(dp: Float) = theme.dp(dp).toInt()

    fun page(): LinearLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(theme.stock); setPadding(px(24f), px(48f), px(24f), px(24f)) }

    fun title(text: String) = TextView(context).apply { this.text = text; textSize = 44f; setTextColor(theme.key); typeface = Fonts.voice(context); setFontVariationSettings(Fonts.axes(100f, 600f)) }
    fun heading(text: String) = TextView(context).apply { this.text = text; textSize = 22f; setTextColor(theme.key); typeface = Typeface.DEFAULT_BOLD; setPadding(0, px(28f), 0, px(6f)) }
    fun body(text: CharSequence) = TextView(context).apply { this.text = text; textSize = 17f; setTextColor(theme.key); typeface = Fonts.page(context); setFontVariationSettings("'opsz' 16, 'wght' 400"); setLineSpacing(0f, 1.2f) }
    fun small(text: CharSequence) = TextView(context).apply { this.text = text; textSize = 13f; setTextColor(theme.withAlpha(theme.key, 170)) }

    /** A tappable line with a short cyan bar on its left (cyan marks what you chose or said). */
    fun action(label: String, onClick: () -> Unit): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, px(10f), 0, px(10f)); isClickable = true
        addView(View(context).apply { setBackgroundColor(theme.cyan); layoutParams = LinearLayout.LayoutParams(px(3f), px(24f)) })
        addView(TextView(context).apply { text = label; textSize = 17f; setTextColor(theme.key); setPadding(px(12f), 0, 0, 0); contentDescription = label })
        setOnClickListener { onClick() }
    }

    fun field(hint: String, value: String = ""): EditText = EditText(context).apply {
        setText(value); this.hint = hint; textSize = 17f; setTextColor(theme.key); setHintTextColor(theme.withAlpha(theme.key, 120)); background = null
        setPadding(px(12f), px(10f), px(4f), px(10f))
    }

    fun withBar(v: View): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(View(context).apply { setBackgroundColor(theme.cyan); layoutParams = LinearLayout.LayoutParams(px(3f), LinearLayout.LayoutParams.MATCH_PARENT) })
        addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    }
}
