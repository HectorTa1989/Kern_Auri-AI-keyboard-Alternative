package com.kern.core

/**
 * Collects timing samples (milliseconds) by label and reports nearest-rank percentiles.
 * Pure Kotlin on purpose: no Android imports, so it is unit-testable on the JVM.
 */
class LatencyRecorder {
    data class Summary(val label: String, val count: Int, val p50: Double, val p95: Double, val max: Double)

    private val samples = LinkedHashMap<String, MutableList<Double>>()

    @Synchronized
    fun record(label: String, ms: Double) {
        require(ms.isFinite() && ms >= 0.0) { "ms must be finite and non-negative" }
        samples.getOrPut(label) { ArrayList() }.add(ms)
    }

    @Synchronized
    fun count(label: String): Int = samples[label]?.size ?: 0

    /** Nearest-rank percentile; null when there are no samples. p is in (0, 100]. */
    @Synchronized
    fun percentile(label: String, p: Double): Double? {
        require(p > 0.0 && p <= 100.0) { "p must be in (0, 100]" }
        val list = samples[label]?.takeIf { it.isNotEmpty() } ?: return null
        val sorted = list.sorted()
        val rank = Math.ceil(p / 100.0 * sorted.size).toInt().coerceIn(1, sorted.size)
        return sorted[rank - 1]
    }

    @Synchronized
    fun summary(): List<Summary> = samples.keys.map { label ->
        val list = samples.getValue(label)
        Summary(label, list.size, percentile(label, 50.0)!!, percentile(label, 95.0)!!, list.max())
    }

    @Synchronized
    fun toCsv(): String = buildString {
        appendLine("label,count,p50_ms,p95_ms,max_ms")
        for (s in summary()) appendLine("${s.label},${s.count},${"%.2f".format(java.util.Locale.ROOT, s.p50)},${"%.2f".format(java.util.Locale.ROOT, s.p95)},${"%.2f".format(java.util.Locale.ROOT, s.max)}")
    }

    @Synchronized
    fun clear() = samples.clear()
}
