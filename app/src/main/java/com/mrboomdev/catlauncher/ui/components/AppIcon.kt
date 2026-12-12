package com.mrboomdev.catlauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex
import com.mrboomdev.catlauncher.ui.theme.LocalLauncherAppearance
import com.mrboomdev.catlauncher.ui.theme.iconShape

@Composable
fun AppIcon(
    app: App,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val appearance = LocalLauncherAppearance.current
    val themedIcon = rememberThemedIcon(app)

    val textMeasurer = rememberTextMeasurer()
    val maxWidthPx = with(LocalDensity.current) {
        appearance.iconSizeDp.dp.roundToPx()
    }

    val baseStyle = MaterialTheme.typography.bodySmall.copy(
        fontFamily = GoogleSansFlex.appTitle
    )

    // Word wrapping is computed manually so a long word is never split in
    // the middle ("1C:Employ" / "ee Office").
    val labelLayout = remember(app.title, maxWidthPx, appearance.fontScale, baseStyle, textMeasurer) {
        layoutAppLabel(
            title = app.title,
            maxWidthPx = maxWidthPx,
            fontScale = appearance.fontScale,
            style = baseStyle,
            measurer = textMeasurer
        )
    }

    CompositionLocalProvider(
        LocalContentColor provides Color.White
    ) {
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                ).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val shape = appearance.iconShape()

            Image(
                modifier = Modifier
                    .clip(shape)
                    .then(if(themedIcon.background != null) {
                        Modifier.background(themedIcon.background!!, shape)
                    } else Modifier)
                    .fillMaxWidth()
                    .aspectRatio(1f),
                contentScale = ContentScale.Fit,
                painter = themedIcon.painter,
                colorFilter = themedIcon.tint,
                contentDescription = null
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                for(line in labelLayout.lines) {
                    Text(
                        style = baseStyle.copy(
                            fontSize = labelLayout.fontSize,
                            lineHeight = (16f * appearance.fontScale).sp
                        ),

                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        text = line
                    )
                }
            }
        }
    }
}

/**
 * Icon painter and tint to draw an app with.
 *
 * When themed icons are enabled, adaptive icons are drawn as a monochrome
 * glyph over a tinted plate, both in the Material You colors.
 *
 * Apps that declare a monochrome layer are themed automatically; apps without
 * one are only themed when the user opted in for that app in its menu.
 */
@Composable
fun rememberThemedIcon(app: App, useThemedIcon: Boolean? = app.themedIcon): ThemedIcon {
    val appearance = LocalLauncherAppearance.current
    val painter = app.icon as? AppIconPainter
    val hasMonochrome = remember(app.icon) { painter?.hasMonochrome == true }
    val enabled = useThemedIcon ?: hasMonochrome

    val themedPainter = remember(painter, enabled) {
        if(enabled) painter?.themedPainter else null
    }

    return if(appearance.themedIcons && themedPainter != null) {
        ThemedIcon(
            painter = themedPainter,
            tint = ColorFilter.tint(
                MaterialTheme.colorScheme.onPrimaryContainer,
                BlendMode.SrcIn
            ),
            background = MaterialTheme.colorScheme.primaryContainer
        )
    } else ThemedIcon(painter = app.icon, tint = null)
}

data class ThemedIcon(
    val painter: Painter,
    /** Tint applied to the painter itself, null for the original icon. */
    val tint: ColorFilter?,
    /** Plate drawn behind the themed glyph, null for the original icon. */
    val background: Color? = null
)

@Preview(
    showBackground = true,
    backgroundColor = 0xff000000
)
@Composable
private fun AppIconPreview() {
    val icon = painterResource(R.drawable.bocchi)
    
    val app = remember {
        App(
            packageName = "",
            activityName = "",
            title = "CatLauncher",
            icon = icon,
            cats = emptyList()
        )
    }
    
    AppIcon(
        app = app,
        onClick = {}
    )
}

private data class AppLabelLayout(
    val lines: List<String>,
    val fontSize: TextUnit
)

/**
 * Picks the largest font size at which the label fits into at most two
 * lines without splitting a word. Words are moved to the next line as whole
 * units; if even the smallest font cannot fit, a single ellipsized line is used.
 */
private fun layoutAppLabel(
    title: String,
    maxWidthPx: Int,
    fontScale: Float,
    style: TextStyle,
    measurer: TextMeasurer
): AppLabelLayout {
    val minSize = 8f * fontScale
    val maxSize = 12f * fontScale
    val words = title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    if(words.isEmpty() || maxWidthPx <= 0) {
        return AppLabelLayout(listOf(title.trim()), minSize.sp)
    }

    fun widthOf(text: String, size: Float): Int {
        return measurer.measure(
            text = AnnotatedString(text),
            style = style.copy(fontSize = size.sp),
            softWrap = false,
            maxLines = 1
        ).size.width
    }

    var size = maxSize

    while(size >= minSize - 0.01f) {
        val lines = mutableListOf<String>()
        var current = words.first()
        var fits = widthOf(current, size) <= maxWidthPx

        if(fits) {
            for(index in 1 until words.size) {
                val word = words[index]
                val candidate = "$current $word"

                if(widthOf(candidate, size) <= maxWidthPx) {
                    current = candidate
                    continue
                }

                lines.add(current)

                if(lines.size == 2) {
                    // The next word would need a third line
                    fits = false
                    break
                }

                current = word

                if(widthOf(current, size) > maxWidthPx) {
                    fits = false
                    break
                }
            }
        }

        if(fits) {
            lines.add(current)

            return AppLabelLayout(
                lines = lines,
                fontSize = size.sp
            )
        }

        size -= 1f
    }

    // The label cannot fit without breaking a word: ellipsize it instead
    return AppLabelLayout(
        lines = listOf(title.trim()),
        fontSize = minSize.sp
    )
}