package com.kern.core.keyboard

import com.kern.core.layout.Key
import com.kern.core.layout.Row
import com.kern.core.layout.SpacerKey

data class KeyRect(val key: Key, val row: Int, val index: Int, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val centerX: Float get() = (left + right) / 2
}

/** Turns layout rows into pixel rectangles and answers "which key did this touch mean?". No Android types. */
object KeyGeometry {
    fun layout(rows: List<Row>, layoutWidth: Double, width: Float, height: Float, gap: Float = 0f, padding: Float = 0f): List<KeyRect> {
        if (rows.isEmpty()) return emptyList()
        val unit = ((width - 2 * padding) / layoutWidth).toFloat()
        val rowH = (height - 2 * padding) / rows.size
        val out = ArrayList<KeyRect>()
        rows.forEachIndexed { r, row ->
            var x = padding + row.inset.toFloat() * unit
            val top = padding + r * rowH
            row.keys.forEachIndexed { i, k ->
                val w = k.width.toFloat() * unit
                out.add(KeyRect(k, r, i, x + gap / 2, top + gap / 2, x + w - gap / 2, top + rowH - gap / 2))
                x += w
            }
        }
        return out
    }

    /**
     * Nearest-key hit test with no dead zones: the touch snaps to the closest row, then to the closest tappable key in it,
     * so a thumb landing in a gap or just outside the board still types something sensible. Spacers are never hit.
     */
    fun hit(rects: List<KeyRect>, x: Float, y: Float): KeyRect? {
        val tappable = rects.filter { it.key !is SpacerKey }
        if (tappable.isEmpty()) return null
        val rows = tappable.groupBy { it.row }
        val row = rows.minByOrNull { (_, ks) -> val t = ks.minOf { it.top }; val b = ks.maxOf { it.bottom }; if (y < t) t - y else if (y > b) y - b else 0f }!!.value
        return row.minByOrNull { if (x < it.left) it.left - x else if (x > it.right) x - it.right else 0f }
    }
}
