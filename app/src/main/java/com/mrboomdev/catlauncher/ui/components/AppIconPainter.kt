package com.mrboomdev.catlauncher.ui.components

import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import kotlin.math.min

/** Which layer of an adaptive icon is drawn. */
enum class IconLayer {
    /** Background and foreground: the normal icon. */
    All,

    /** Foreground only, for icons without a monochrome layer. */
    Foreground,

    /** The monochrome layer the app declared for themed icons. */
    Monochrome
}

/**
 * Draws an app icon as a square, without the mask that [AdaptiveIconDrawable]
 * applies on its own.
 *
 * Adaptive icons normally let the device clip their layers with the system
 * icon mask (usually a squircle). Drawing the background and foreground layers
 * ourselves lets the launcher choose the shape. The layers are inflated by
 * [ADAPTIVE_EXTRA_INSET] exactly like AdaptiveIconDrawable does internally,
 * so the visible content keeps its intended size.
 */
class AppIconPainter(
    private val drawable: Drawable,
    private val layer: IconLayer = IconLayer.All
) : Painter() {
    override val intrinsicSize: Size
        get() = Size(108f, 108f)

    /**
     * A variant that draws a single adaptive layer, so the icon can be shown
     * as a themed glyph instead of the full icon. The monochrome layer is
     * preferred when the app declared one, the foreground is the fallback.
     * Null when the icon cannot be themed at all.
     */
    /** Whether the app itself declared a monochrome layer for themed icons. */
    val hasMonochrome: Boolean by lazy {
        (drawable as? AdaptiveIconDrawable)?.monochromeOrNull() != null
    }

    val themedPainter: AppIconPainter? by lazy {
        val icon = drawable as? AdaptiveIconDrawable ?: return@lazy null

        when {
            icon.monochromeOrNull() != null -> AppIconPainter(drawable, IconLayer.Monochrome)
            icon.foreground != null -> AppIconPainter(drawable, IconLayer.Foreground)
            else -> null
        }
    }

    override fun DrawScope.onDraw() {
        val side = min(size.width, size.height)
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val saveCount = native.save()

            native.clipRect(left, top, left + side, top + side)

            when {
                drawable is AdaptiveIconDrawable && layer != IconLayer.All -> {
                    drawAdaptiveLayer(native, drawable, layer, left, top, side)
                }

                drawable is AdaptiveIconDrawable -> drawAdaptive(native, drawable, left, top, side)
                layer == IconLayer.All -> drawLegacy(native, drawable, left, top, side)
            }

            native.restoreToCount(saveCount)
        }
    }

    private fun drawAdaptive(
        canvas: Canvas,
        icon: AdaptiveIconDrawable,
        left: Float,
        top: Float,
        side: Float
    ) {
        val background = icon.background
        val foreground = icon.foreground

        if(background == null && foreground == null) {
            drawLegacy(canvas, icon, left, top, side)
            return
        }

        val inset = side * ADAPTIVE_EXTRA_INSET

        val layerBounds = RectF(
            left - inset,
            top - inset,
            left + side + inset,
            top + side + inset
        )

        background?.let { drawLayer(canvas, it, layerBounds) }
        foreground?.let { drawLayer(canvas, it, layerBounds) }
    }

    private fun drawAdaptiveLayer(
        canvas: Canvas,
        icon: AdaptiveIconDrawable,
        layer: IconLayer,
        left: Float,
        top: Float,
        side: Float
    ) {
        val source = when(layer) {
            IconLayer.Monochrome -> icon.monochromeOrNull()
            IconLayer.Foreground -> icon.foreground
            IconLayer.All -> null
        } ?: return drawLegacy(canvas, icon, left, top, side)

        val inset = side * ADAPTIVE_EXTRA_INSET

        drawLayer(
            canvas,
            source,
            RectF(
                left - inset,
                top - inset,
                left + side + inset,
                top + side + inset
            )
        )
    }

    private fun drawLegacy(
        canvas: Canvas,
        icon: Drawable,
        left: Float,
        top: Float,
        side: Float
    ) {
        val intrinsicWidth = icon.intrinsicWidth.takeIf { it > 0 } ?: side.toInt()
        val intrinsicHeight = icon.intrinsicHeight.takeIf { it > 0 } ?: side.toInt()
        val scale = min(side / intrinsicWidth, side / intrinsicHeight)

        val width = intrinsicWidth * scale
        val height = intrinsicHeight * scale

        drawLayer(
            canvas,
            icon,
            RectF(
                left + (side - width) / 2f,
                top + (side - height) / 2f,
                left + (side + width) / 2f,
                top + (side + height) / 2f
            )
        )
    }

    private fun drawLayer(canvas: Canvas, layer: Drawable, bounds: RectF) {
        val saveCount = canvas.save()

        layer.setBounds(
            bounds.left.toInt(),
            bounds.top.toInt(),
            bounds.right.toInt(),
            bounds.bottom.toInt()
        )

        layer.draw(canvas)
        canvas.restoreToCount(saveCount)
    }

    private companion object {
        /** Same inset AdaptiveIconDrawable uses: 108dp layer canvas, 72dp viewport. */
        const val ADAPTIVE_EXTRA_INSET = 0.25f

        /** The monochrome layer only exists since Android 13. */
        fun AdaptiveIconDrawable.monochromeOrNull(): Drawable? {
            return if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                monochrome
            } else null
        }
    }
}
