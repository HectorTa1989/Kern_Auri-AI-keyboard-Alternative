package com.kern.app

import android.content.Context
import android.view.Choreographer
import android.view.WindowManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kern.core.LatencyRecorder
import com.kern.core.tokens.KernTokens
import kotlin.math.roundToInt

/**
 * Spike S5. Does animating a variable font's width and weight stay smooth on the Redmi 10?
 * Mode A animates the axes continuously (a new typeface per step). Mode B cross-fades five pre-built
 * instances (the fallback in the plan). The screen records frame intervals so we can compare.
 * Verdict is NOT decided here. It needs numbers from the device.
 */
@Composable
fun FontMorphSpike(onBack: () -> Unit) {
    val dark = isSystemInDarkTheme()
    fun ink(i: KernTokens.Ink) = Color(if (dark) i.dark else i.light)
    val ctx = LocalContext.current
    @Suppress("DEPRECATION")
    val hz = (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.refreshRate

    var continuous by remember { mutableStateOf(true) }
    val stats = remember(continuous) { LatencyRecorder() }
    var readout by remember { mutableStateOf("") }

    // Frame interval recorder for the active mode.
    DisposableEffect(continuous) {
        val choreographer = Choreographer.getInstance()
        var last = 0L
        var running = true
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!running) return
                if (last != 0L) stats.record("frame_interval", (frameTimeNanos - last) / 1_000_000.0)
                last = frameTimeNanos
                choreographer.postFrameCallback(this)
            }
        }
        choreographer.postFrameCallback(cb)
        onDispose { running = false }
    }

    val t by rememberInfiniteTransition(label = "morph").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Reverse), label = "t",
    )
    val tight = KernTokens.toneAxes.getValue("tight")
    val wide = KernTokens.toneAxes.getValue("as_said")
    fun lerp(a: Float, b: Float) = a + (b - a) * t

    fun family(wdth: Float, wght: Int) = FontFamily(
        Font(R.font.anybody_vf, variationSettings = FontVariation.Settings(FontVariation.width(wdth), FontVariation.weight(wght)))
    )

    Column(Modifier.fillMaxSize().background(ink(KernTokens.stock)).padding(24.dp)) {
        BasicText("S5: font morph (${"%.0f".format(hz)} Hz display)", style = TextStyle(color = ink(KernTokens.key), fontSize = KernTokens.Scale.LEAD.sp))
        BasicText(
            if (continuous) "Mode A: continuous axes" else "Mode B: two static instances cross-faded",
            Modifier.padding(top = 8.dp).clickable { continuous = !continuous },
            style = TextStyle(color = ink(KernTokens.cyan), fontSize = KernTokens.Scale.BODY.sp),
        )
        BasicText("Tap the line above to switch mode. Let each mode run 30 seconds, then read the numbers.", Modifier.padding(top = 4.dp),
            style = TextStyle(color = ink(KernTokens.key), fontSize = KernTokens.Scale.CAPTION.sp))

        Box(Modifier.padding(vertical = 32.dp)) {
            val style = TextStyle(color = ink(KernTokens.key), fontSize = KernTokens.Scale.MORPH.sp)
            if (continuous) {
                BasicText("Tight", style = style.copy(fontFamily = family(lerp(tight.wdth, wide.wdth), lerp(tight.wght.toFloat(), wide.wght.toFloat()).roundToInt())))
            } else {
                val a = remember { family(tight.wdth, tight.wght) }
                val b = remember { family(wide.wdth, wide.wght) }
                BasicText("Tight", Modifier.alpha(1f - t), style = style.copy(fontFamily = a))
                BasicText("Tight", Modifier.alpha(t), style = style.copy(fontFamily = b))
            }
        }

        BasicText("Read frame intervals", Modifier.clickable {
            readout = stats.summary().joinToString("\n") { "%s  n=%d  p50=%.1f  p95=%.1f  max=%.1f ms".format(it.label, it.count, it.p50, it.p95, it.max) }
        }, style = TextStyle(color = ink(KernTokens.cyan), fontSize = KernTokens.Scale.BODY.sp))
        BasicText(readout, Modifier.padding(top = 8.dp), style = TextStyle(color = ink(KernTokens.key), fontSize = KernTokens.Scale.BODY.sp))
        BasicText("Back", Modifier.padding(top = 24.dp).clickable(onClick = onBack), style = TextStyle(color = ink(KernTokens.key), fontSize = KernTokens.Scale.BODY.sp))
    }
}
