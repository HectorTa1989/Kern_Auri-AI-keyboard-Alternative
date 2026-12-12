package com.kern.core.keyboard

/** Where a small text blob lives. A file on a device, memory in tests. */
interface TextStore { fun load(): String?; fun save(text: String) }
class MemoryTextStore(var text: String? = null) : TextStore { override fun load() = text; override fun save(text: String) { this.text = text } }
class FileTextStore(private val file: java.io.File) : TextStore {
    override fun load(): String? = if (file.exists()) file.readText() else null
    override fun save(text: String) { file.parentFile?.mkdirs(); file.writeText(text) }
}

/**
 * Words the person types that the shipped dictionary does not know. A word is trusted once it has been seen twice,
 * so a one-off typo is not learned. Nothing is recorded in private fields; the caller simply does not call [observe].
 */
class UserDictionary(private val store: TextStore, private val trustAfter: Int = 2) {
    private val counts = LinkedHashMap<String, Int>()

    init {
        store.load()?.lineSequence()?.forEach { l ->
            val p = l.split('\t'); if (p.size == 2) p[1].toIntOrNull()?.let { counts[p[0]] = it }
        }
    }

    fun observe(word: String) {
        val w = word.lowercase()
        if (w.length < 2 || w.length > 40) return
        counts[w] = (counts[w] ?: 0) + 1
        save()
    }

    /** The person explicitly accepted this word, so trust it straight away. */
    fun add(word: String) { val w = word.lowercase(); if (w.length in 2..40) { counts[w] = maxOf(counts[w] ?: 0, trustAfter); save() } }
    private fun save() = store.save(counts.entries.joinToString("\n") { "${it.key}\t${it.value}" })
    fun contains(word: String): Boolean = (counts[word.lowercase()] ?: 0) >= trustAfter
    fun trustedWords(): Map<String, Long> = counts.filterValues { it >= trustAfter }.mapValues { it.value.toLong() * 1000 }
    fun forget(word: String) { counts.remove(word.lowercase()); store.save(counts.entries.joinToString("\n") { "${it.key}\t${it.value}" }) }
    fun clear() { counts.clear(); store.save("") }
}
