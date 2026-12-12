package com.kern.app

import android.app.Activity
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import com.kern.core.keyboard.FileTextStore
import com.kern.core.ledger.Ledger
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Everything that left the device, newest first. Tap an entry to see the exact text sent, while it is still kept. */
class LedgerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = Ui(this)
        val ledger = Ledger(FileTextStore(File(filesDir, "ledger.jsonl")))
        val page = ui.page()
        page.addView(ui.title("Ledger"))
        page.addView(ui.small("What the writing tools sent, and when. Exact text is kept for 24 hours; the rest of an entry for 30 days."))
        val entries = ledger.recent(100)
        if (entries.isEmpty()) page.addView(ui.body("Nothing has been sent yet."))
        val fmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        for (e in entries) {
            val summary = "${fmt.format(Date(e.ts))}   ${e.task}   ${e.chars} characters   ${e.outcome}" +
                (if (e.context) "   with context" else "") + (if (e.memory) "   with memory" else "")
            val exact = ui.body(e.sentText ?: "The exact text is no longer kept.").also { it.visibility = android.view.View.GONE }
            val line = ui.action(summary) { exact.visibility = if (exact.visibility == android.view.View.GONE) android.view.View.VISIBLE else android.view.View.GONE }
            page.addView(line); page.addView(ui.withBar(exact))
        }
        page.addView(ui.heading(""))
        page.addView(ui.action("Clear the ledger") { ledger.clear(); recreate() })
        setContentView(ScrollView(this).apply { setBackgroundColor(ui.theme.stock); addView(page) })
    }
}
