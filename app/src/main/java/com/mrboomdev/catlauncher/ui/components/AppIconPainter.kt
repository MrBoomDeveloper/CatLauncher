package com.mrboomdev.catlauncher.ui.components

import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import kotlin.math.min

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
    private val drawable: Drawable
) : Painter() {
    override val intrinsicSize: Size
        get() = Size(108f, 108f)

    override fun DrawScope.onDraw() {
        val side = min(size.width, size.height)
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val saveCount = native.save()

            native.clipRect(left, top, left + side, top + side)

            if(drawable is AdaptiveIconDrawable) {
                drawAdaptive(native, drawable, left, top, side)
            } else {
                drawLegacy(native, drawable, left, top, side)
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
    }
}
