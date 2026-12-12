package com.kern.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.ScrollView
import android.widget.TextView
import com.kern.ime.KernSettings

/** Set up the keyboard, point it at a gateway, choose a few options, and reach the spike tools. Plain framework Views. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = Ui(this)
        val settings = KernSettings(this)
        val container = (application as KernApp).container
        val page = ui.page()
        page.addView(ui.title("Kern"))
        page.addView(ui.body("A keyboard with an assistant inside it. Typing needs no permission and no network."))

        page.addView(ui.heading("Set up the keyboard"))
        page.addView(ui.action("1. Turn on Kern in keyboard settings") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) })
        page.addView(ui.action("2. Choose Kern as the active keyboard") { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() })

        page.addView(ui.heading("Try it"))
        page.addView(ui.withBar(ui.field("Type here")))

        page.addView(ui.heading("Writing tools"))
        page.addView(ui.small("Fix, Rephrase, Translate and Continue send only the text you choose to a gateway. Enter its address. For development, run the gateway on your computer (see edge/README.md) and use http://<its address>:8787 on the same Wi-Fi."))
        val url = ui.field("Gateway address", settings.gatewayUrl)
        page.addView(ui.withBar(url))
        val status = ui.small("")
        page.addView(ui.action("Save the address") { settings.gatewayUrl = url.text.toString(); status.text = if (settings.gatewayUrl.isBlank()) "Cleared." else "Saved." })
        page.addView(status)

        page.addView(ui.heading("Options"))
        val hapticNames = listOf("Off", "Light", "Medium")
        val haptics = ui.action("Key feedback: ${hapticNames[settings.haptics]}") {}
        page.addView(haptics)
        (haptics as android.view.ViewGroup).setOnClickListener { settings.haptics = (settings.haptics + 1) % 3; (haptics.getChildAt(1) as TextView).text = "Key feedback: ${hapticNames[settings.haptics]}" }
        val auto = ui.action("Autocorrect: ${if (settings.autocorrect) "On" else "Off"}") {}
        page.addView(auto)
        (auto as android.view.ViewGroup).setOnClickListener { settings.autocorrect = !settings.autocorrect; (auto.getChildAt(1) as TextView).text = "Autocorrect: ${if (settings.autocorrect) "On" else "Off"}" }
        val exact = ui.action("Keep the exact text sent for 24 hours: ${if (settings.keepExactText) "Yes" else "No"}") {}
        page.addView(exact)
        (exact as android.view.ViewGroup).setOnClickListener { settings.keepExactText = !settings.keepExactText; (exact.getChildAt(1) as TextView).text = "Keep the exact text sent for 24 hours: ${if (settings.keepExactText) "Yes" else "No"}" }

        page.addView(ui.heading("What was sent"))
        page.addView(ui.small("Every request the tools make is listed here, with what was sent."))
        page.addView(ui.action("Open the ledger") { startActivity(Intent(this, LedgerActivity::class.java)) })

        page.addView(ui.heading("Spikes (debug)"))
        page.addView(ui.small("S3: type on the Kern keyboard, then read the numbers here."))
        val report = ui.body("")
        page.addView(ui.action("Show S3 latency summary") {
            val rows = container.latency.summary()
            report.text = if (rows.isEmpty()) "No samples yet. Type with the Kern keyboard first." else rows.joinToString("\n") { "%s  n=%d  p50=%.1f ms  p95=%.1f ms  max=%.1f ms".format(it.label, it.count, it.p50, it.p95, it.max) }
        })
        page.addView(ui.action("Save S3 latency CSV") { report.text = "Saved ${container.writeLatencyCsv("s3-latency.csv").absolutePath}" })
        page.addView(ui.action("Clear S3 samples") { container.latency.clear(); report.text = "Cleared." })
        page.addView(ui.action("S5: font morph test") { startActivity(Intent(this, FontMorphActivity::class.java)) })
        page.addView(report)

        setContentView(ScrollView(this).apply { setBackgroundColor(ui.theme.stock); addView(page) })
    }
}
