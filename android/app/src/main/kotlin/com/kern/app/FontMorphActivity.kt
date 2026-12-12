package com.kern.app

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.Choreographer
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.kern.core.LatencyRecorder
import com.kern.core.tokens.KernTokens
import com.kern.ime.Fonts
import com.kern.ime.Theme

/**
 * Spike S5. Animates the voice face's width and weight. Mode A sets new axes every frame; mode B cross-fades two fixed
 * instances. Frame intervals are recorded for each mode so the two can be compared on the phone.
 */
class FontMorphActivity : Activity() {
    private class MorphView(context: Context, private val theme: Theme) : View(context) {
        var continuous = true
        var t = 0f
        private val a = Paint(Paint.ANTI_ALIAS_FLAG)
        private val b = Paint(Paint.ANTI_ALIAS_FLAG)
        private val tight = KernTokens.toneAxes.getValue("tight"); private val wide = KernTokens.toneAxes.getValue("as_said")
        init {
            for (p in listOf(a, b)) { p.typeface = Fonts.voice(context); p.textSize = theme.sp(KernTokens.Scale.MORPH.toFloat()); p.color = theme.key }
            a.setFontVariationSettings(Fonts.axes(tight.wdth, tight.wght.toFloat())); b.setFontVariationSettings(Fonts.axes(wide.wdth, wide.wght.toFloat()))
        }
        override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), theme.dp(140f).toInt())
        override fun onDraw(canvas: Canvas) {
            val y = height * 0.65f
            if (continuous) {
                a.setFontVariationSettings(Fonts.axes(tight.wdth + (wide.wdth - tight.wdth) * t, tight.wght + (wide.wght - tight.wght) * t)); a.alpha = 255
                canvas.drawText("Tight", 0f, y, a)
            } else {
                a.setFontVariationSettings(Fonts.axes(tight.wdth, tight.wght.toFloat())); a.alpha = (255 * (1 - t)).toInt(); b.alpha = (255 * t).toInt()
                canvas.drawText("Tight", 0f, y, a); canvas.drawText("Tight", 0f, y, b)
            }
        }
    }

    private var stats = LatencyRecorder()
    private var frameCallback: Choreographer.FrameCallback? = null
    private var animator: ValueAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = Ui(this)
        val morph = MorphView(this, ui.theme)
        @Suppress("DEPRECATION") val hz = windowManager.defaultDisplay.refreshRate
        val page = ui.page()
        page.addView(ui.heading("S5: font morph (${"%.0f".format(hz)} Hz display)"))
        val mode = ui.action("Mode A: continuous axes. Tap to switch.") {}
        page.addView(mode)
        page.addView(ui.small("Let each mode run 30 seconds, then read the numbers."))
        page.addView(morph)
        val readout = ui.body("")
        page.addView(ui.action("Read frame intervals") {
            readout.text = stats.summary().joinToString("\n") { "%s  n=%d  p50=%.1f  p95=%.1f  max=%.1f ms".format(it.label, it.count, it.p50, it.p95, it.max) }
        })
        page.addView(readout)
        (mode as android.view.ViewGroup).setOnClickListener {
            morph.continuous = !morph.continuous; stats = LatencyRecorder()
            (mode.getChildAt(1) as TextView).text = if (morph.continuous) "Mode A: continuous axes. Tap to switch." else "Mode B: two fixed instances cross-faded. Tap to switch."
        }
        setContentView(android.widget.ScrollView(this).apply { setBackgroundColor(ui.theme.stock); addView(page) })

        animator = ValueAnimator.ofFloat(0f, 1f).apply { duration = 2400; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE; addUpdateListener { morph.t = it.animatedValue as Float; morph.invalidate() }; start() }
        var last = 0L
        frameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (last != 0L) stats.record("frame_interval", (frameTimeNanos - last) / 1_000_000.0)
                last = frameTimeNanos; Choreographer.getInstance().postFrameCallback(this)
            }
        }
        Choreographer.getInstance().postFrameCallback(frameCallback!!)
    }

    override fun onDestroy() { animator?.cancel(); frameCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }; super.onDestroy() }
}
