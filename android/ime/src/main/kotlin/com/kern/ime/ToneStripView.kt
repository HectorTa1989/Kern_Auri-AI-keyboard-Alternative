package com.kern.ime

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.kern.core.keyboard.Tone
import com.kern.core.tokens.KernTokens

/**
 * The tone strip. Drag along it and the selected label's own letterforms reshape along the variable font's width and
 * weight axes (Anybody), so "Tight" really condenses. With animations turned off the strip just snaps.
 */
class ToneStripView(context: Context, private val theme: Theme) : View(context) {
    private val tones = Tone.values()
    var selected: Tone = Tone.TIDY; set(v) { field = v; pos = v.ordinal.toFloat(); invalidate() }
    var onTone: (Tone) -> Unit = {}
    private var pos = selected.ordinal.toFloat()
    private var dragging = false
    private var lastDetent = -1
    private val voice: Typeface = Fonts.voice(context)
    private val plain = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val loud = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = voice }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private var anim: ValueAnimator? = null

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), theme.dp(40f).toInt())

    private fun axesAt(p: Float): Pair<Float, Float> {
        val lo = p.toInt().coerceIn(0, tones.size - 1); val hi = (lo + 1).coerceAtMost(tones.size - 1); val t = (p - lo).coerceIn(0f, 1f)
        val a = KernTokens.toneAxes.getValue(tones[lo].id); val b = KernTokens.toneAxes.getValue(tones[hi].id)
        return (a.wdth + (b.wdth - a.wdth) * t) to (a.wght + (b.wght - a.wght) * t)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.stock)
        val slotW = width / tones.size.toFloat()
        val nearest = Math.round(pos).coerceIn(0, tones.size - 1)
        val (wdth, wght) = axesAt(pos)
        tones.forEachIndexed { i, t ->
            val cx = slotW * (i + 0.5f)
            if (i == nearest) {
                loud.textSize = theme.sp(KernTokens.Scale.LEAD.toFloat()); loud.color = theme.key; loud.setFontVariationSettings(Fonts.axes(wdth, wght))
                canvas.drawText(t.label, cx, height / 2f + loud.textSize * 0.34f, loud)
            } else {
                plain.textSize = theme.sp(15f); plain.color = theme.withAlpha(theme.key, 150)
                canvas.drawText(t.label, cx, height / 2f + plain.textSize * 0.34f, plain)
            }
        }
        bar.color = theme.cyan                                     // a short cyan bar under the choice: it marks what you chose
        val bx = slotW * (pos + 0.5f)
        canvas.drawRect(bx - theme.dp(14f), height - theme.dp(5f), bx + theme.dp(14f), height - theme.dp(2f), bar)
    }

    private fun posFor(x: Float) = (x / (width / tones.size.toFloat()) - 0.5f).coerceIn(0f, (tones.size - 1).toFloat())

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { dragging = true; anim?.cancel(); pos = posFor(e.x); lastDetent = Math.round(pos); invalidate() }
            MotionEvent.ACTION_MOVE -> if (dragging) {
                pos = posFor(e.x); val d = Math.round(pos)
                if (d != lastDetent) { lastDetent = d; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                dragging = false
                val target = Math.round(pos).coerceIn(0, tones.size - 1)
                selected = tones[target]; onTone(tones[target])
                if (ValueAnimator.areAnimatorsEnabled()) {
                    anim?.cancel()
                    val from = pos
                    anim = ValueAnimator.ofFloat(from, target.toFloat()).apply { duration = 140; addUpdateListener { pos = it.animatedValue as Float; invalidate() }; start() }
                } else { pos = target.toFloat(); invalidate() }
            }
        }
        return true
    }
}
