package com.mrboomdev.catlauncher.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboomdev.catlauncher.R

/** Font that draws the bundled Material Symbols Outlined catalog. */
val MaterialSymbolsFont = FontFamily(
    Font(R.font.material_symbols_outlined)
)

/** Draws a Material Symbols glyph stored as its codepoint. */
@Composable
fun SymbolIcon(
    codepoint: Int,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color = Color.White
) {
    val density = LocalDensity.current

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // Icons must not grow with the system font scale
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, 1f)
        ) {
            Text(
                text = String(Character.toChars(codepoint)),
                color = color,
                fontSize = size.value.sp,
                fontFamily = MaterialSymbolsFont,
                maxLines = 1
            )
        }
    }
}
