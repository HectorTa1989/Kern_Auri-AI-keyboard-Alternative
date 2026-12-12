package com.kern.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View

/** Three slots for suggestions or clipboard items, with a small chevron on the left that opens and closes the tools. */
class StripView(context: Context, private val theme: Theme) : View(context) {
    data class Item(val text: String, val emphasis: Boolean = false)
    var items: List<Item> = emptyList(); set(v) { field = v; invalidate() }
    var toolsOpen = true; set(v) { field = v; invalidate() }
    var onTap: (Int) -> Unit = {}
    var onToggleTools: () -> Unit = {}
    private val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chevronW get() = theme.dp(40f)

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), theme.dp(36f).toInt())

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.stock)
        line.color = theme.key; line.strokeWidth = theme.dp(2f); line.strokeCap = Paint.Cap.ROUND
        val cx = chevronW / 2; val cy = height / 2f; val s = theme.dp(5f)
        val dir = if (toolsOpen) -1 else 1                        // points down to collapse, up to expand
        canvas.drawLine(cx - s, cy + dir * -s * 0.4f, cx, cy + dir * s * 0.4f, line); canvas.drawLine(cx, cy + dir * s * 0.4f, cx + s, cy + dir * -s * 0.4f, line)
        val slots = 3; val slotW = (width - chevronW) / slots
        p.textSize = theme.sp(17f)
        items.take(slots).forEachIndexed { i, it ->
            p.color = theme.key; p.isFakeBoldText = it.emphasis
            val label = TextUtils.ellipsize(it.text, p, slotW - theme.dp(12f), TextUtils.TruncateAt.END).toString()
            canvas.drawText(label, chevronW + slotW * (i + 0.5f), height / 2f + p.textSize * 0.34f, p)
            if (i > 0) { line.color = theme.withAlpha(theme.key, 40); line.strokeWidth = theme.dp(1f); canvas.drawLine(chevronW + slotW * i, height * 0.25f, chevronW + slotW * i, height * 0.75f, line) }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            if (e.x < chevronW) onToggleTools()
            else { val i = ((e.x - chevronW) / ((width - chevronW) / 3)).toInt(); if (i in items.indices && i < 3) onTap(i) }
        }
        return true
    }
}
