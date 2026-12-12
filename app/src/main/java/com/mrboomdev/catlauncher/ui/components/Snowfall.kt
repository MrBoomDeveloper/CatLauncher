package com.mrboomdev.catlauncher.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mrboomdev.catlauncher.R
import kotlin.math.sin
import kotlin.random.Random

/** Pixels of screen area per snowflake, same density as the old effect. */
private const val AREA_PER_FLAKE = 20_000f
private const val FLAKE_ALPHA = 0.65f

/** Full screens per second. */
private const val MIN_SPEED = 0.008f
private const val MAX_SPEED = 0.03f

private const val CYCLE_SECONDS = 3_600f
private const val TWO_PI = 6.2831855f

/**
 * Falling snow, drawn without recomposing or allocating per frame.
 *
 * The flake images are rasterized once, the particle state lives in plain
 * arrays and every position is derived from a single clock, so a frame only
 * runs a few dozen `drawImage` calls. The animation progress is read inside
 * the draw phase, which invalidates drawing alone.
 */
@Composable
fun Snowfall(modifier: Modifier = Modifier) {
    val painters = listOf(
        painterResource(R.drawable.flake_1),
        painterResource(R.drawable.flake_2),
        painterResource(R.drawable.flake_3),
        painterResource(R.drawable.flake_4),
        painterResource(R.drawable.flake_5),
        painterResource(R.drawable.flake_6),
        painterResource(R.drawable.flake_7),
        painterResource(R.drawable.flake_8),
        painterResource(R.drawable.flake_9),
        painterResource(R.drawable.flake_10)
    )

    val density = LocalDensity.current
    val flakeSizePx = with(density) { 24.dp.toPx() }.toInt().coerceAtLeast(1)

    val flakes = remember(painters, flakeSizePx, density) {
        painters.map { painter -> painter.rasterize(flakeSizePx, density) }
    }

    BoxWithConstraints(modifier = modifier) {
        val widthPx = constraints.maxWidth
        val heightPx = constraints.maxHeight

        val particles = remember(widthPx, heightPx, flakes.size) {
            val count = (widthPx * heightPx / AREA_PER_FLAKE)
                .toInt()
                .coerceIn(20, 220)

            SnowParticles(count, flakes.size)
        }

        val time = rememberInfiniteTransition(label = "snow").animateFloat(
            initialValue = 0f,
            targetValue = CYCLE_SECONDS,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = (CYCLE_SECONDS * 1000).toInt(),
                    easing = LinearEasing
                )
            ),
            label = "snow-time"
        )

        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .drawBehind {
                    val seconds = time.value
                    val width = size.width
                    val height = size.height + flakeSizePx
                    val x = particles.x
                    val speed = particles.speed
                    val amplitude = particles.swayAmplitude
                    val swaySpeed = particles.swaySpeed
                    val phase = particles.phase
                    val flake = particles.flake

                    for(index in 0 until particles.count) {
                        val y = ((particles.startY[index] + speed[index] * seconds) % 1f) * height - flakeSizePx
                        val sway = sin(seconds * swaySpeed[index] + phase[index])
                        val left = (x[index] + sway * amplitude[index]) * width

                        drawImage(
                            image = flakes[flake[index]],
                            topLeft = Offset(left, y),
                            alpha = FLAKE_ALPHA
                        )
                    }
                }
        )
    }
}

/**
 * Plain arrays instead of per-flake objects: deterministic, cheap to iterate
 * and free of allocations while animating.
 */
private class SnowParticles(
    val count: Int,
    flakeCount: Int
) {
    val x = FloatArray(count)
    val startY = FloatArray(count)
    val speed = FloatArray(count)
    val swayAmplitude = FloatArray(count)
    val swaySpeed = FloatArray(count)
    val phase = FloatArray(count)
    val flake = IntArray(count)

    init {
        val random = Random(count)

        for(index in 0 until count) {
            x[index] = random.nextFloat()
            startY[index] = random.nextFloat()
            speed[index] = MIN_SPEED + random.nextFloat() * (MAX_SPEED - MIN_SPEED)
            swayAmplitude[index] = 0.01f + random.nextFloat() * 0.04f
            swaySpeed[index] = 0.3f + random.nextFloat() * 0.7f
            phase[index] = random.nextFloat() * TWO_PI
            flake[index] = index % flakeCount
        }
    }
}

/** Draws the vector flake into a bitmap once, so frames only blit pixels. */
private fun Painter.rasterize(sizePx: Int, density: Density): ImageBitmap {
    val bitmap = ImageBitmap(sizePx, sizePx)
    val canvas = Canvas(bitmap)
    val size = Size(sizePx.toFloat(), sizePx.toFloat())

    CanvasDrawScope().draw(density, LayoutDirection.Ltr, canvas, size) {
        with(this@rasterize) { draw(size) }
    }

    return bitmap
}
