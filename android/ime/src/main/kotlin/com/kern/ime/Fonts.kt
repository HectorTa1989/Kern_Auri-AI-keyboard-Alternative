package com.kern.ime

import android.content.Context
import android.graphics.Typeface

/** The two open-source variable faces from the design tokens (both SIL OFL; see THIRD_PARTY_LICENSES.md). */
object Fonts {
    private var voice: Typeface? = null
    private var page: Typeface? = null
    fun voice(c: Context): Typeface = voice ?: load(c, "fonts/anybody_vf.ttf", Typeface.DEFAULT_BOLD).also { voice = it }
    fun page(c: Context): Typeface = page ?: load(c, "fonts/literata_vf.ttf", Typeface.SERIF).also { page = it }
    private fun load(c: Context, path: String, fallback: Typeface) = try { Typeface.createFromAsset(c.assets, path) } catch (e: Exception) { fallback }
    fun axes(wdth: Float, wght: Float) = "'wdth' ${"%.1f".format(java.util.Locale.ROOT, wdth)}, 'wght' ${"%.0f".format(java.util.Locale.ROOT, wght)}"
}
