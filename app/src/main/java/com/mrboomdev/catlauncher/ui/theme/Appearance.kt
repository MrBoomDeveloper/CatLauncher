package com.mrboomdev.catlauncher.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.mrboomdev.catlauncher.data.LauncherAppearance

val LocalLauncherAppearance = staticCompositionLocalOf { LauncherAppearance() }

/**
 * 0% is a full circle, 100% is a square without rounded corners.
 * The radius is derived from the current icon size, so the same percentage
 * looks identical at every icon size.
 */
fun LauncherAppearance.iconShape(): Shape {
    val fraction = iconShapePercent.coerceIn(0, 100) / 100f
    val cornerRadius = iconSizeDp / 2f * (1f - fraction)

    return RoundedCornerShape(cornerRadius.dp)
}
