package com.kern.core.ledger

import com.kern.core.json.Json
import com.kern.core.keyboard.TextStore

data class LedgerEntry(
    val id: String, val ts: Long, val task: String, val chars: Int, val context: Boolean, val memory: Boolean,
    val outcome: String, val sentText: String?,
)

/**
 * The local record of everything that leaves the device: what task, how many characters, whether context or memory went
 * along, and (for [keepExactMs]) the exact text. [begin] is called BEFORE the request is made, so a crash cannot hide a
 * request. Stored as JSON lines through a [TextStore].
 */
class Ledger(
    private val store: TextStore,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val keepExactMs: Long = 24L * 3600 * 1000,
    private val keepEntryMs: Long = 30L * 24 * 3600 * 1000,
    private val storeExactText: Boolean = true,
) {
    private val entries = ArrayList<LedgerEntry>()
    private var seq = 0

    init {
        store.load()?.lineSequence()?.filter { it.isNotBlank() }?.forEach { l ->
            runCatching {
                val m = Json.parse(l) as Map<*, *>
                entries.add(LedgerEntry(m["id"] as String, m["ts"] as Long, m["task"] as String, (m["chars"] as Long).toInt(),
                    m["context"] as Boolean, m["memory"] as Boolean, m["outcome"] as String, m["text"] as String?))
            }
        }
        purge()
    }

    fun begin(task: String, chars: Int, context: Boolean, memory: Boolean, exactText: String?): String {
        val now = clock()
        val id = "$now-${seq++}"
        entries.add(LedgerEntry(id, now, task, chars, context, memory, "sent", if (storeExactText) exactText else null))
        save()
        return id
    }

    fun finish(id: String, outcome: String) {
        val i = entries.indexOfFirst { it.id == id }
        if (i >= 0) { entries[i] = entries[i].copy(outcome = outcome); save() }
    }

    fun recent(n: Int): List<LedgerEntry> = entries.takeLast(n).reversed()

    /** Drops exact text older than the retention window, and whole entries older than the entry window. */
    fun purge() {
        val now = clock()
        var changed = entries.removeAll { now - it.ts > keepEntryMs }
        for (i in entries.indices) if (entries[i].sentText != null && now - entries[i].ts > keepExactMs) { entries[i] = entries[i].copy(sentText = null); changed = true }
        if (changed) save()
    }

    fun clear() { entries.clear(); save() }

    private fun save() {
        store.save(entries.joinToString("\n") { e ->
            Json.write(linkedMapOf("id" to e.id, "ts" to e.ts, "task" to e.task, "chars" to e.chars, "context" to e.context,
                "memory" to e.memory, "outcome" to e.outcome, "text" to e.sentText))
        })
    }
}
