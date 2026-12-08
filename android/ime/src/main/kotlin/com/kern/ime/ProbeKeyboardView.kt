package com.kern.ime

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.MotionEvent
import android.view.View
import android.view.Window
import com.kern.core.LatencyRecorder
import com.kern.core.tokens.KernTokens

enum class ProbeKey { A, BACKSPACE }

/**
 * Two keys drawn on a Canvas with our own hit-testing. Records two numbers for spike S3:
 *  - touch_to_ondraw: MotionEvent.eventTime to the start of onDraw (CPU side only, not display time)
 *  - frame_total: FrameMetrics.TOTAL_DURATION for frames drawn shortly after a touch
 * Neither is photon latency. They are comparable across builds and devices, which is what S3 needs.
 */
class ProbeKeyboardView(
    context: Context,
    private val latency: LatencyRecorder,
    private val onKey: (ProbeKey) -> Unit,
) : View(context) {

    private val dark get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private fun ink(i: KernTokens.Ink) = (if (dark) i.dark else i.light).toInt()
    private val density = resources.displayMetrics.density
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    private val rects = mapOf(ProbeKey.A to RectF(), ProbeKey.BACKSPACE to RectF())
    private var pressed: ProbeKey? = null
    private var pendingEventTime = 0L
    private var touchActiveUntil = 0L

    private val frameListener = Window.OnFrameMetricsAvailableListener { _, fm, _ ->
        if (SystemClock.uptimeMillis() < touchActiveUntil) {
            latency.record("frame_total", fm.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000.0)
        }
    }
    private var metricsWindow: Window? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        metricsWindow = (context as? InputMethodService)?.window?.window?.also {
            it.addOnFrameMetricsAvailableListener(frameListener, Handler(Looper.getMainLooper()))
        }
    }

    override fun onDetachedFromWindow() {
        metricsWindow?.removeOnFrameMetricsAvailableListener(frameListener)
        metricsWindow = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val gap = 6 * density
        val keyW = (w - 3 * gap) / 2f
        rects.getValue(ProbeKey.A).set(gap, gap, gap + keyW, h - gap)
        rects.getValue(ProbeKey.BACKSPACE).set(2 * gap + keyW, gap, 2 * gap + 2 * keyW, h - gap)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pendingEventTime = e.eventTime
                touchActiveUntil = SystemClock.uptimeMillis() + 300
                pressed = rects.entries.firstOrNull { it.value.contains(e.x, e.y) }?.key
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                pressed?.let(onKey)
                pressed = null
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { pressed = null; invalidate() }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        if (pendingEventTime != 0L) {
            latency.record("touch_to_ondraw", (SystemClock.uptimeMillis() - pendingEventTime).toDouble())
            pendingEventTime = 0L
        }
        bg.color = ink(KernTokens.stock)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)
        val radius = KernTokens.Shape.KEY * density
        text.textSize = KernTokens.Scale.LEAD * density
        text.color = ink(KernTokens.key)
        for ((key, r) in rects) {
            fill.color = ink(KernTokens.key)
            fill.alpha = if (key == pressed) 56 else 24
            canvas.drawRoundRect(r, radius, radius, fill)
            val label = if (key == ProbeKey.A) "a" else "\u232B"
            canvas.drawText(label, r.centerX(), r.centerY() + text.textSize / 3f, text)
        }
    }
}
