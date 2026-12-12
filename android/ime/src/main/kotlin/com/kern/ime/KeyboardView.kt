package com.kern.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import com.kern.core.LatencyRecorder
import com.kern.core.field.ReturnAction
import com.kern.core.keyboard.KeyGeometry
import com.kern.core.keyboard.KeyRect
import com.kern.core.keyboard.KeyboardController
import com.kern.core.layout.*

/**
 * Draws the keys and turns touches into [KeyboardController] calls. Each finger is tracked on its own, so fast typing with
 * two thumbs works. Letters type on release; backspace acts on press and repeats. Long-press on a key with alternates opens
 * a bar above it; slide to choose. Timing numbers go to [latency] for spike S3.
 */
class KeyboardView(
    context: Context,
    private val theme: Theme,
    private val controller: () -> KeyboardController,
    private val latency: LatencyRecorder?,
) : View(context) {

    private class Press(var rect: KeyRect) { var popup: Popup? = null; var longPress: Runnable? = null; var repeat: Runnable? = null }
    private class Popup(val key: CharKey, val items: List<String>, var selected: Int, var bounds: RectF = RectF())

    private val handler = Handler(Looper.getMainLooper())
    private val presses = HashMap<Int, Press>()
    private var rects: List<KeyRect> = emptyList()
    private var geometryFor: Triple<Int, Int, Any?>? = null
    private var pendingEventTime = 0L
    private var touchActiveUntil = 0L
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    var rowHeightDp = 46f
    var hapticLevel: () -> Int = { 1 }
    var onLayoutChanged: () -> Unit = {}

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = controller().rows.size
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (theme.dp(rowHeightDp) * rows + theme.dp(8f)).toInt())
    }

    private fun geometry(): List<KeyRect> {
        val c = controller()
        val sig = Triple(width, height, c.rows)
        if (geometryFor != sig) { rects = KeyGeometry.layout(c.rows, c.layoutWidth, width.toFloat(), height.toFloat(), gap = theme.dp(6f), padding = theme.dp(3f)); geometryFor = sig }
        return rects
    }

    /** Call when the layer or layout changes so the next draw recomputes key positions and the height. */
    fun layoutChanged() { geometryFor = null; requestLayout(); invalidate(); onLayoutChanged() }

    // ---------------------------------------------------------------------------------------------------- touch

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> { val i = e.actionIndex; down(e.getPointerId(i), e.getX(i), e.getY(i), e.eventTime) }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) move(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> { val i = e.actionIndex; up(e.getPointerId(i)) }
            MotionEvent.ACTION_CANCEL -> { presses.keys.toList().forEach { release(it) }; invalidate() }
        }
        return true
    }

    private fun down(id: Int, x: Float, y: Float, eventTime: Long) {
        pendingEventTime = eventTime; touchActiveUntil = SystemClock.uptimeMillis() + 300
        val r = KeyGeometry.hit(geometry(), x, y) ?: return
        val p = Press(r); presses[id] = p
        when (val k = r.key) {
            is BackspaceKey -> {
                controller().backspace()
                p.repeat = object : Runnable { override fun run() { controller().backspace(); handler.postDelayed(this, 45) } }
                handler.postDelayed(p.repeat!!, 400)
            }
            is CharKey -> if (k.alternates.isNotEmpty()) {
                p.longPress = Runnable { showPopup(p, k) }
                handler.postDelayed(p.longPress!!, 350)
            }
            else -> {}
        }
        invalidate()
    }

    private fun move(id: Int, x: Float, y: Float) {
        val p = presses[id] ?: return
        val pop = p.popup
        if (pop != null) {
            val i = ((x - pop.bounds.left) / (pop.bounds.width() / pop.items.size)).toInt().coerceIn(0, pop.items.size - 1)
            if (i != pop.selected) { pop.selected = i; invalidate() }
            return
        }
        if (p.rect.key is BackspaceKey) return
        val r = KeyGeometry.hit(geometry(), x, y) ?: return
        if (r !== p.rect && (r.row != p.rect.row || r.index != p.rect.index)) {
            p.longPress?.let(handler::removeCallbacks); p.longPress = null
            p.rect = r; invalidate()
        }
    }

    private fun up(id: Int) {
        val p = presses[id] ?: return
        val pop = p.popup
        release(id)
        if (pop != null) controller().chooseAlternate(pop.items[pop.selected])
        else if (p.rect.key !is BackspaceKey) controller().tap(p.rect.key)
        invalidate()
    }

    private fun release(id: Int) {
        val p = presses.remove(id) ?: return
        p.longPress?.let(handler::removeCallbacks); p.repeat?.let(handler::removeCallbacks)
    }

    private fun showPopup(p: Press, k: CharKey) {
        val items = controller().alternates(k)
        if (items.isEmpty()) return
        val itemW = maxOf(theme.dp(44f), p.rect.right - p.rect.left)
        val w = itemW * items.size
        val left = (p.rect.centerX - w / 2).coerceIn(0f, maxOf(0f, width - w))
        val h = theme.dp(46f)
        val top = maxOf(0f, p.rect.top - h - theme.dp(4f))
        p.popup = Popup(k, items, 0, RectF(left, top, left + w, top + h))
        hapticTick()
        invalidate()
    }

    private fun hapticTick() {
        val level = hapticLevel()
        if (level > 0) performHapticFeedback(if (level >= 2) HapticFeedbackConstants.VIRTUAL_KEY else HapticFeedbackConstants.KEYBOARD_TAP)
    }

    // --------------------------------------------------------------------------------------------------- drawing

    override fun onDraw(canvas: Canvas) {
        if (pendingEventTime != 0L) { latency?.record("touch_to_ondraw", (SystemClock.uptimeMillis() - pendingEventTime).toDouble()); pendingEventTime = 0L }
        val c = controller()
        canvas.drawColor(theme.stock)
        val pressed = presses.values.map { it.rect.row to it.rect.index }.toSet()
        for (r in geometry()) {
            val k = r.key
            if (k is SpacerKey) continue
            val isPressed = (r.row to r.index) in pressed
            val special = k !is CharKey && k !is SpaceKey
            val shiftOn = k is ShiftKey && c.shift.mode != ShiftMode.LOWER
            fill.color = when {
                shiftOn -> theme.withAlpha(theme.key, 200)
                isPressed -> theme.keyFill(64)
                special -> theme.keyFill(14)
                else -> theme.keyFill(26)
            }
            canvas.drawRoundRect(r.left, r.top, r.right, r.bottom, theme.keyRadius, theme.keyRadius, fill)
            drawLegend(canvas, c, r, if (shiftOn) theme.stock else theme.key)
        }
        for (p in presses.values) p.popup?.let { drawPopup(canvas, it) }
    }

    private fun drawLegend(canvas: Canvas, c: KeyboardController, r: KeyRect, color: Int) {
        val cx = r.centerX; val cy = (r.top + r.bottom) / 2; val h = r.bottom - r.top
        text.color = color; icon.color = color; icon.strokeWidth = theme.dp(2f)
        when (val k = r.key) {
            is CharKey -> { text.textSize = minOf(h * 0.46f, theme.sp(24f)); canvas.drawText(c.label(k), cx, cy + text.textSize * 0.35f, text) }
            is LayerKey -> { text.textSize = theme.sp(15f); canvas.drawText(k.label, cx, cy + text.textSize * 0.35f, text) }
            is SpaceKey -> { text.textSize = theme.sp(13f); text.color = theme.withAlpha(color, 140); canvas.drawText("space", cx, cy + text.textSize * 0.35f, text) }
            is ReturnKey -> { text.textSize = theme.sp(15f); canvas.drawText(returnLabel(c.kind.returnAction), cx, cy + text.textSize * 0.35f, text) }
            is ShiftKey -> {
                val s = theme.dp(9f); path.reset(); path.moveTo(cx, cy - s); path.lineTo(cx + s, cy + s * 0.1f); path.lineTo(cx + s * 0.4f, cy + s * 0.1f)
                path.lineTo(cx + s * 0.4f, cy + s); path.lineTo(cx - s * 0.4f, cy + s); path.lineTo(cx - s * 0.4f, cy + s * 0.1f); path.lineTo(cx - s, cy + s * 0.1f); path.close()
                canvas.drawPath(path, icon)
                if (c.shift.mode == ShiftMode.CAPS) canvas.drawLine(cx - s * 0.6f, cy + s * 1.4f, cx + s * 0.6f, cy + s * 1.4f, icon)
            }
            is BackspaceKey -> {
                val s = theme.dp(10f); path.reset(); path.moveTo(cx - s, cy); path.lineTo(cx - s * 0.4f, cy - s * 0.8f); path.lineTo(cx + s, cy - s * 0.8f)
                path.lineTo(cx + s, cy + s * 0.8f); path.lineTo(cx - s * 0.4f, cy + s * 0.8f); path.close(); canvas.drawPath(path, icon)
                canvas.drawLine(cx - s * 0.1f, cy - s * 0.35f, cx + s * 0.5f, cy + s * 0.35f, icon); canvas.drawLine(cx + s * 0.5f, cy - s * 0.35f, cx - s * 0.1f, cy + s * 0.35f, icon)
            }
            is NextKeyboardKey -> {
                val s = theme.dp(9f); canvas.drawCircle(cx, cy, s, icon); canvas.drawOval(cx - s * 0.45f, cy - s, cx + s * 0.45f, cy + s, icon)
                canvas.drawLine(cx - s, cy, cx + s, cy, icon)
            }
            is SpacerKey -> {}
        }
    }

    private fun returnLabel(a: ReturnAction) = when (a) {
        ReturnAction.NEWLINE -> "return"; ReturnAction.GO -> "go"; ReturnAction.SEARCH -> "search"; ReturnAction.SEND -> "send"
        ReturnAction.NEXT -> "next"; ReturnAction.DONE -> "done"; ReturnAction.PREVIOUS -> "prev"
    }

    private fun drawPopup(canvas: Canvas, p: Popup) {
        fill.color = theme.stock; canvas.drawRoundRect(p.bounds, theme.keyRadius, theme.keyRadius, fill)
        fill.color = theme.keyFill(40); canvas.drawRoundRect(p.bounds, theme.keyRadius, theme.keyRadius, fill)
        val w = p.bounds.width() / p.items.size
        text.textSize = theme.sp(22f)
        p.items.forEachIndexed { i, s ->
            val cx = p.bounds.left + w * (i + 0.5f)
            if (i == p.selected) { fill.color = theme.cyan; canvas.drawRect(cx - w * 0.35f, p.bounds.bottom - theme.dp(7f), cx + w * 0.35f, p.bounds.bottom - theme.dp(4f), fill) }
            text.color = theme.key; canvas.drawText(s, cx, p.bounds.centerY() + text.textSize * 0.3f, text)
        }
    }

    // ----------------------------------------------------------------------------------- frame timing (spike S3)

    private val frameListener = Window.OnFrameMetricsAvailableListener { _, fm, _ ->
        if (SystemClock.uptimeMillis() < touchActiveUntil) latency?.record("frame_total", fm.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000.0)
    }
    private var metricsWindow: Window? = null
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        metricsWindow = (context as? android.inputmethodservice.InputMethodService)?.window?.window?.also { it.addOnFrameMetricsAvailableListener(frameListener, handler) }
    }
    override fun onDetachedFromWindow() {
        metricsWindow?.removeOnFrameMetricsAvailableListener(frameListener); metricsWindow = null
        presses.keys.toList().forEach { release(it) }
        super.onDetachedFromWindow()
    }

    // ----------------------------------------------------------------------------------------- accessibility

    private fun describe(k: Key): String = when (k) {
        is CharKey -> controller().label(k); is ShiftKey -> "Shift"; is BackspaceKey -> "Delete"; is SpaceKey -> "Space"
        is ReturnKey -> returnLabel(controller().kind.returnAction).replaceFirstChar { it.uppercase() }; is NextKeyboardKey -> "Next keyboard"
        is LayerKey -> when (k.to) { "letters" -> "Letters"; "numbers" -> "Numbers"; "symbols" -> "Symbols"; else -> k.label }
        is SpacerKey -> ""
    }

    private val a11y = object : AccessibilityNodeProvider() {
        override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? {
            val keys = geometry()
            if (virtualViewId == HOST_VIEW_ID) {
                val info = AccessibilityNodeInfo.obtain(this@KeyboardView); onInitializeAccessibilityNodeInfo(info)
                keys.indices.filter { keys[it].key !is SpacerKey }.forEach { info.addChild(this@KeyboardView, it) }
                return info
            }
            val r = keys.getOrNull(virtualViewId) ?: return null
            val info = AccessibilityNodeInfo.obtain(this@KeyboardView, virtualViewId)
            info.setParent(this@KeyboardView); info.className = "android.widget.Button"; info.contentDescription = describe(r.key)
            val inParent = Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()); info.setBoundsInParent(inParent)
            val loc = IntArray(2); getLocationOnScreen(loc); info.setBoundsInScreen(Rect(inParent).apply { offset(loc[0], loc[1]) })
            info.isClickable = true; info.isEnabled = true; info.isVisibleToUser = true
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
            return info
        }
        override fun performAction(virtualViewId: Int, action: Int, arguments: android.os.Bundle?): Boolean {
            if (virtualViewId == HOST_VIEW_ID) return false
            val r = geometry().getOrNull(virtualViewId) ?: return false
            if (action == AccessibilityNodeInfo.ACTION_CLICK) { controller().tap(r.key); sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED); return true }
            return false
        }
    }
    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = a11y
}
