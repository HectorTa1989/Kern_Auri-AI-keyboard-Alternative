package com.kern.ime

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import com.kern.core.tokens.KernTokens

/** Colours and sizes from the generated design tokens. Follows the system light and dark setting. */
class Theme(val context: Context) {
    val dark: Boolean = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private fun c(i: KernTokens.Ink) = (if (dark) i.dark else i.light).toInt()
    val stock = c(KernTokens.stock)
    val key = c(KernTokens.key)
    val cyan = c(KernTokens.cyan)
    val magenta = c(KernTokens.magenta)
    val yellow = c(KernTokens.yellow)
    val density: Float = context.resources.displayMetrics.density
    val scaledDensity: Float = context.resources.displayMetrics.scaledDensity
    fun dp(v: Float) = v * density
    fun sp(v: Float) = v * scaledDensity
    fun keyFill(strength: Int) = withAlpha(key, strength)
    fun withAlpha(color: Int, alpha: Int) = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    val keyRadius get() = dp(KernTokens.Shape.KEY.toFloat())
}
