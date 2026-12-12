package com.kern.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import com.kern.core.net.Tool

/** Fix, Rephrase, Translate, Continue. In private fields it shows why the tools are off instead of buttons. */
class ToolRowView(context: Context, private val theme: Theme) : View(context) {
    private val tools = listOf(Tool.FIX to "Fix", Tool.REPHRASE to "Rephrase", Tool.TRANSLATE to "Translate", Tool.CONTINUE to "Continue")
    var enabledForField = true; set(v) { field = v; invalidate() }
    var activeTool: Tool? = null; set(v) { field = v; invalidate() }
    var onTool: (Tool) -> Unit = {}
    private val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), theme.dp(36f).toInt())

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.stock)
        p.textSize = theme.sp(16f)
        if (!enabledForField) { p.color = theme.withAlpha(theme.key, 170); canvas.drawText("AI is off in password fields.", width / 2f, height / 2f + p.textSize * 0.34f, p); return }
        val w = width / tools.size.toFloat()
        tools.forEachIndexed { i, (tool, label) ->
            p.color = theme.key; p.isFakeBoldText = tool == activeTool
            canvas.drawText(label, w * (i + 0.5f), height / 2f + p.textSize * 0.34f, p)
            if (tool == activeTool) { bar.color = theme.cyan; canvas.drawRect(w * (i + 0.5f) - theme.dp(14f), height - theme.dp(4f), w * (i + 0.5f) + theme.dp(14f), height - theme.dp(1.5f), bar) }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP && enabledForField) { val i = (e.x / (width / tools.size.toFloat())).toInt().coerceIn(0, tools.size - 1); onTool(tools[i].first) }
        return true
    }
}
