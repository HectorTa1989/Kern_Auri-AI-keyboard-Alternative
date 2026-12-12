package com.kern.ime

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.kern.core.keyboard.TranslateLanguages
import com.kern.core.net.ToolState
import com.kern.core.redline.RedlineRender
import com.kern.core.redline.RedlineSession
import com.kern.core.redline.Segment

/**
 * The sheet that covers the keys while a tool works: waiting (three ink layers out of register), the redline, a
 * replacement, a message, or the language list. It only draws what [ToolState] says and reports button presses.
 */
class SheetView(context: Context, private val theme: Theme) : LinearLayout(context) {
    var onApply: () -> Unit = {}
    var onReject: () -> Unit = {}
    private var ghostAnimator: ValueAnimator? = null
    private val page = Fonts.page(context)

    init { orientation = VERTICAL; setBackgroundColor(theme.stock); visibility = GONE; isClickable = true; setPadding(px(16f), px(12f), px(16f), px(8f)) }

    private fun px(dp: Float) = theme.dp(dp).toInt()

    fun hide() { ghostAnimator?.cancel(); removeAllViews(); visibility = GONE }

    private fun reset(): SheetView { ghostAnimator?.cancel(); removeAllViews(); visibility = VISIBLE; return this }

    private fun body(text: CharSequence, sizeSp: Float = 17f, color: Int = theme.key): TextView = TextView(context).apply {
        this.text = text; textSize = sizeSp; setTextColor(color); typeface = page; setFontVariationSettings("'opsz' 16, 'wght' 400"); setLineSpacing(0f, 1.25f)
        highlightColor = Color.TRANSPARENT
    }

    private fun label(text: String) = TextView(context).apply { this.text = text; textSize = 13f; setTextColor(theme.withAlpha(theme.key, 160)); setPadding(0, px(6f), 0, px(2f)) }

    private fun button(label: String, primary: Boolean, onClick: () -> Unit) = TextView(context).apply {
        text = label; textSize = 16f; setTextColor(theme.key); typeface = if (primary) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        gravity = Gravity.CENTER; setPadding(px(16f), px(10f), px(16f), px(10f)); setOnClickListener { onClick() }
        contentDescription = label
    }

    private fun footer(left: View?, right: View): LinearLayout = LinearLayout(context).apply {
        orientation = HORIZONTAL; gravity = Gravity.END or Gravity.CENTER_VERTICAL
        left?.let { addView(it) }; addView(right)
    }

    private fun scroll(v: View) = ScrollView(context).apply { addView(v); layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) }

    fun render(state: ToolState) {
        when (state) {
            is ToolState.Idle -> hide()
            is ToolState.Waiting -> showWaiting(state.original)
            is ToolState.Redline -> if (state.session.heavy) showBeforeAfter(state.session) else showRedline(state.session)
            is ToolState.Replacement -> showReplacement(state)
            is ToolState.Message -> showMessage(state.text)
        }
    }

    // ----------------------------------------------------------------------------------------------------------

    private fun showWaiting(original: String) {
        reset()
        val shown = original.take(240)
        val stack = FrameLayout(context)
        fun layer(color: Int, alpha: Float): TextView = body(shown, 17f, color).also { it.alpha = alpha; stack.addView(it) }
        val cyan = layer(theme.cyan, 0.7f); val magenta = layer(theme.magenta, 0.7f); layer(theme.key, 1f)
        addView(scroll(stack))
        if (ValueAnimator.areAnimatorsEnabled()) {
            // Printing out of register that settles: the ghosts drift apart and back, then the redline replaces them.
            ghostAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 900; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE
                addUpdateListener { val t = it.animatedValue as Float; val o = theme.dp(5f) * t; cyan.translationX = -o; cyan.translationY = -o * 0.5f; magenta.translationX = o; magenta.translationY = o * 0.5f }
                start()
            }
        } else { cyan.visibility = GONE; magenta.visibility = GONE }
        addView(footer(null, button("Cancel", false) { onReject() }))
    }

    private fun showRedline(s: RedlineSession) {
        reset()
        val tv = body("")
        val primary = button(s.primaryLabel(), true) { onApply() }
        fun rebuild() {
            val b = SpannableStringBuilder()
            for (seg in RedlineRender.segments(s)) {
                val start = b.length; b.append(seg.text); val end = b.length
                if (seg.kind == Segment.Kind.PLAIN || start == end) continue
                when (seg.kind) {
                    Segment.Kind.DELETED -> { b.setSpan(StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); b.setSpan(ForegroundColorSpan(theme.magenta), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
                    Segment.Kind.INSERTED -> { b.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); b.setSpan(ForegroundColorSpan(theme.magenta), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
                    else -> {}
                }
                val hunk = seg.hunk
                b.setSpan(object : ClickableSpan() { override fun onClick(w: View) { s.toggle(hunk); rebuild(); primary.text = s.primaryLabel(); primary.contentDescription = s.primaryLabel() }; override fun updateDrawState(ds: TextPaint) {} },
                    start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            tv.text = b
        }
        tv.movementMethod = LinkMovementMethod.getInstance()
        rebuild()
        addView(scroll(tv))
        addView(label(if (s.hunks.size == 1) "1 change. Tap it to choose." else "${s.hunks.size} changes. Tap one to choose just that."))
        addView(footer(button("Reject", false) { onReject() }, primary))
    }

    private fun showBeforeAfter(s: RedlineSession) {
        reset()
        val col = LinearLayout(context).apply { orientation = VERTICAL }
        col.addView(label("Before")); col.addView(body(s.target.original))
        col.addView(label("After")); col.addView(body(com.kern.core.redline.Redline.apply(s.target.original, s.hunks, s.hunks.indices.toSet())))
        addView(scroll(col))
        addView(footer(button("Keep original", false) { onReject() }, button("Replace", true) { onApply() }))
    }

    private fun showReplacement(st: ToolState.Replacement) {
        reset()
        val col = LinearLayout(context).apply { orientation = VERTICAL }
        col.addView(body(st.session.replacement)); col.addView(label("Original")); col.addView(body(st.session.target.original, 14f, theme.withAlpha(theme.key, 170)))
        addView(scroll(col))
        addView(footer(button("Reject", false) { onReject() }, button("Replace", true) { onApply() }))
    }

    fun showMessage(text: String) {
        reset()
        addView(body(text).also { it.layoutParams = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f); it.gravity = Gravity.CENTER_VERTICAL })
        addView(footer(null, button("Close", true) { onReject() }))
    }

    fun showLanguages(current: String, onPick: (String) -> Unit) {
        reset()
        addView(label("Translate into"))
        val col = LinearLayout(context).apply { orientation = VERTICAL }
        for ((code, name) in TranslateLanguages.all) col.addView(button(if (code == current) "$name  (last used)" else name, code == current) { onPick(code) }.also { it.gravity = Gravity.START or Gravity.CENTER_VERTICAL })
        addView(scroll(col))
        addView(footer(null, button("Cancel", false) { onReject() }))
    }
}
