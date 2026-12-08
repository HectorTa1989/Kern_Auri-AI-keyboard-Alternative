package com.kern.app

import android.content.Context
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kern.core.tokens.KernTokens

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as KernApp).container
        setContent { Root(container) }
    }

    @Composable
    private fun Root(container: com.kern.core.AppContainer) {
        var showS5 by remember { mutableStateOf(false) }
        if (showS5) {
            BackHandler { showS5 = false }
            FontMorphSpike(onBack = { showS5 = false })
        } else {
            SetupScreen(container, openS5 = { showS5 = true })
        }
    }

    @Composable
    private fun SetupScreen(container: com.kern.core.AppContainer, openS5: () -> Unit) {
        val dark = isSystemInDarkTheme()
        fun ink(i: KernTokens.Ink) = Color(if (dark) i.dark else i.light)
        val body = TextStyle(color = ink(KernTokens.key), fontSize = KernTokens.Scale.BODY.sp)
        var tryText by remember { mutableStateOf("") }
        var report by remember { mutableStateOf("") }

        @Composable
        fun Action(label: String, onClick: () -> Unit) {
            Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
                Box(Modifier.width(3.dp).height(24.dp).background(ink(KernTokens.cyan)))
                BasicText(label, Modifier.padding(start = 12.dp), style = body)
            }
        }

        Column(
            Modifier.fillMaxSize().background(ink(KernTokens.stock)).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 48.dp),
        ) {
            BasicText("Kern", style = body.copy(fontSize = KernTokens.Scale.DISPLAY.sp, fontWeight = FontWeight.Bold))
            BasicText("Phase 0 build. This keyboard only types \u201Ca\u201D and backspace. It exists to measure the device.", Modifier.padding(top = 8.dp), style = body)

            BasicText("Set up the keyboard", Modifier.padding(top = 32.dp), style = body.copy(fontSize = KernTokens.Scale.LEAD.sp, fontWeight = FontWeight.Bold))
            Action("1. Turn on Kern in keyboard settings") { startActivity(android.content.Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
            Action("2. Choose Kern as the active keyboard") {
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
            }

            BasicText("Try it", Modifier.padding(top = 24.dp), style = body.copy(fontSize = KernTokens.Scale.LEAD.sp, fontWeight = FontWeight.Bold))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Box(Modifier.width(3.dp).height(48.dp).background(ink(KernTokens.cyan)))
                BasicTextField(
                    value = tryText, onValueChange = { tryText = it },
                    textStyle = body, cursorBrush = SolidColor(ink(KernTokens.key)),
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 12.dp),
                )
            }

            BasicText("Spikes (debug)", Modifier.padding(top = 32.dp), style = body.copy(fontSize = KernTokens.Scale.LEAD.sp, fontWeight = FontWeight.Bold))
            BasicText("S3: type on the Kern keyboard, then read the numbers here.", style = body)
            Action("Show S3 latency summary") {
                val rows = container.latency.summary()
                report = if (rows.isEmpty()) "No samples yet. Type with the Kern keyboard first."
                else rows.joinToString("\n") { "%s  n=%d  p50=%.1f ms  p95=%.1f ms  max=%.1f ms".format(it.label, it.count, it.p50, it.p95, it.max) }
            }
            Action("Save S3 latency CSV") {
                val f = container.writeLatencyCsv("s3-latency.csv")
                report = "Saved ${f.absolutePath}"
            }
            Action("Clear S3 samples") { container.latency.clear(); report = "Cleared." }
            Action("S5: font morph test") { openS5() }
            if (report.isNotEmpty()) BasicText(report, Modifier.padding(top = 12.dp), style = body)
        }
    }
}
