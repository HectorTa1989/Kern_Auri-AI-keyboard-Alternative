package com.kern.core.clipboard

/** Recent clipboard text for the strip above the keys. In memory only, small, and never fed in private fields. */
class ClipboardHistory(private val max: Int = 8, private val maxChars: Int = 500) {
    private val items = ArrayList<String>()

    fun add(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t.length > maxChars) return false
        items.remove(t)
        items.add(0, t)
        while (items.size > max) items.removeAt(items.size - 1)
        return true
    }

    fun items(): List<String> = items.toList()
    fun remove(text: String) { items.remove(text) }
    fun clear() = items.clear()
}
