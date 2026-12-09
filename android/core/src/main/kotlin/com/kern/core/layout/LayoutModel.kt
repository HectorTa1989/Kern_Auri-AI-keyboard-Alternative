package com.kern.core.layout

/** Layout data model. The data itself is generated into Layouts.kt from the JSON files in spec/layouts. */
sealed interface Key { val width: Double }
data class CharKey(val c: String, val shift: String?, val alternates: List<String>, override val width: Double) : Key
data class ShiftKey(override val width: Double) : Key
data class BackspaceKey(override val width: Double) : Key
data class SpaceKey(override val width: Double) : Key
data class ReturnKey(override val width: Double) : Key
data class NextKeyboardKey(override val width: Double) : Key
data class SpacerKey(override val width: Double) : Key
data class LayerKey(val to: String, val label: String, override val width: Double) : Key

data class Row(val inset: Double, val keys: List<Key>) {
    val totalWidth: Double get() = 2 * inset + keys.sumOf { it.width }
}

data class Layout(val id: String, val locale: String, val kind: String, val width: Double, val layers: Map<String, List<Row>>)
