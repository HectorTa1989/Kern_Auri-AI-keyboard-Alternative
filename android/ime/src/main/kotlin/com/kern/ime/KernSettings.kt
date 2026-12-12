package com.kern.ime

import android.content.Context
import java.util.UUID

/** Small preferences shared by the keyboard and the app (same process, one file). */
class KernSettings(context: Context) {
    private val p = context.getSharedPreferences("kern", Context.MODE_PRIVATE)
    var haptics: Int get() = p.getInt("haptics", 1); set(v) { p.edit().putInt("haptics", v).apply() }                 // 0 off, 1 light, 2 medium
    var autocorrect: Boolean get() = p.getBoolean("autocorrect", true); set(v) { p.edit().putBoolean("autocorrect", v).apply() }
    var tone: String get() = p.getString("tone", "tidy") ?: "tidy"; set(v) { p.edit().putString("tone", v).apply() }
    var translateLang: String get() = p.getString("translateLang", "en") ?: "en"; set(v) { p.edit().putString("translateLang", v).apply() }
    var toolsOpen: Boolean get() = p.getBoolean("toolsOpen", true); set(v) { p.edit().putBoolean("toolsOpen", v).apply() }
    /** Where the gateway lives. Empty until set in Kern's settings; the tools say so instead of failing quietly. */
    var gatewayUrl: String get() = p.getString("gatewayUrl", "") ?: ""; set(v) { p.edit().putString("gatewayUrl", v.trim()).apply() }
    var keepExactText: Boolean get() = p.getBoolean("keepExactText", true); set(v) { p.edit().putBoolean("keepExactText", v).apply() }
    /** A random id made once on this install. Development attestation only; real Play Integrity is not implemented. */
    val deviceHint: String get() = p.getString("deviceHint", null) ?: UUID.randomUUID().toString().also { p.edit().putString("deviceHint", it).apply() }
}
