package com.mrboomdev.catlauncher.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.sp
import com.mrboomdev.catlauncher.R

object GoogleSansFlex {
    @OptIn(ExperimentalTextApi::class)
    val regular = FontFamily(
        Font(
            resId = R.font.google_sans_flex,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(500),
            )
        )
    )

    /**
     * Hoisted on purpose: creating a [FontFamily] for every app icon adds up
     * quickly when hundreds of icons are on screen.
     */
    @OptIn(ExperimentalTextApi::class)
    val appTitle = FontFamily(
        Font(
            resId = R.font.google_sans_flex,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(400),
                FontVariation.opticalSizing(12.sp)
            )
        )
    )
}