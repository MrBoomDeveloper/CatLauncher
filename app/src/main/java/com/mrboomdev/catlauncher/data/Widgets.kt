package com.mrboomdev.catlauncher.data

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt

/** A widget offered by an installed app. */
data class WidgetProvider(
    val label: String,
    val packageName: String,
    val info: AppWidgetProviderInfo
)

/** Discovers the widgets of the installed apps and renders their previews. */
object Widgets {
    fun providers(context: Context): List<WidgetProvider> {
        val manager = AppWidgetManager.getInstance(context)
        val packageManager = context.packageManager

        return runCatching {
            manager.installedProviders.map { info ->
                WidgetProvider(
                    label = info.loadLabel(packageManager),
                    packageName = info.provider.packageName,
                    info = info
                )
            }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        }.getOrDefault(emptyList())
    }

    /** Preview image of a widget, falling back to the icon of its app. */
    fun preview(context: Context, info: AppWidgetProviderInfo): ImageBitmap? {
        return runCatching {
            val drawable = info.loadPreviewImage(
                context,
                context.resources.displayMetrics.densityDpi
            )
                ?: context.packageManager.getApplicationIcon(info.provider.packageName)

            drawable.toImageBitmap()
        }.getOrNull()
    }

    /**
     * Renders the drawable at its own proportions instead of stretching it
     * into a square: widget previews are wide or tall depending on the
     * default cell span of the widget.
     */
    private fun Drawable.toImageBitmap(maxSize: Int = 192): ImageBitmap {
        val sourceWidth = intrinsicWidth.takeIf { it > 0 } ?: maxSize
        val sourceHeight = intrinsicHeight.takeIf { it > 0 } ?: maxSize
        val scale = maxSize.toFloat() / maxOf(sourceWidth, sourceHeight)

        val width = (sourceWidth * scale).roundToInt().coerceAtLeast(1)
        val height = (sourceHeight * scale).roundToInt().coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        setBounds(0, 0, width, height)
        draw(canvas)

        return bitmap.asImageBitmap()
    }
}
