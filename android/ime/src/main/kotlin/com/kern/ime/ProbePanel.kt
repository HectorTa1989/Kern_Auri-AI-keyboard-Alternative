package com.kern.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kern.core.tokens.KernTokens

/** S3: proves Compose renders and recomposes inside the IME. The real tone strip comes in Phase 1. */
@Composable
fun ProbePanel() {
    val dark = isSystemInDarkTheme()
    fun ink(i: KernTokens.Ink) = Color(if (dark) i.dark else i.light)
    val tones = listOf("As said", "Tidy", "Tight", "Easy", "Formal")
    var selected by remember { mutableIntStateOf(1) }
    Row(Modifier.background(ink(KernTokens.stock)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        tones.forEachIndexed { i, label ->
            BasicText(
                text = label,
                modifier = Modifier.clickable { selected = i }.padding(end = 18.dp),
                style = TextStyle(
                    color = ink(KernTokens.key),
                    fontSize = KernTokens.Scale.BODY.sp,
                    fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                ),
            )
        }
    }
}
