package com.mrboomdev.catlauncher.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.ui.theme.LocalLauncherAppearance
import com.mrboomdev.catlauncher.ui.theme.iconShape
import kotlin.math.roundToInt

/**
 * Apps pinned to the home screen dock.
 *
 * Every item gets an equal share of the full width, so the row always fills
 * the dock no matter how many apps it holds, but the icon itself is capped at
 * the size used by the app drawer. The dock is transparent, it only lays the
 * icons out.
 *
 * Long pressing an icon and dragging it sideways reorders the row right on
 * the home screen. The dragged icon follows the finger while its neighbours
 * slide one slot aside, and the new order is committed once the icon is
 * released, so nothing jumps around mid gesture.
 */
@Composable
fun DockBar(
    apps: List<App>,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
    onAppClick: (App) -> Unit,
    onReorder: ((List<App>) -> Unit)? = null
) {
    if(apps.isEmpty()) {
        return
    }

    val appearance = LocalLauncherAppearance.current
    val maxCellWidth = (appearance.iconSizeDp + 16f).dp

    val items = remember(apps) { apps.toMutableStateList() }

    // Index the dragged icon started at, the slot it is hovering over now,
    // and how far it moved from its own slot in pixels.
    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragTo by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    fun resetDrag() {
        dragFrom = -1
        dragTo = -1
        dragOffset = 0f
    }

    BoxWithConstraints(modifier = modifier) {
        val cellWidth = constraints.maxWidth.toFloat() / items.size.coerceAtLeast(1)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if(onReorder == null || items.size < 2) Modifier else Modifier.pointerInput(cellWidth, items.size) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            val index = (offset.x / cellWidth)
                                .toInt()
                                .coerceIn(items.indices)

                            dragOffset = 0f
                            dragTo = index
                            dragFrom = index
                        },

                        onDrag = { change, amount ->
                            if(dragFrom < 0) {
                                return@detectDragGesturesAfterLongPress
                            }

                            change.consume()

                            dragOffset = (dragOffset + amount.x).coerceIn(
                                minimumValue = -cellWidth * dragFrom,
                                maximumValue = cellWidth * (items.lastIndex - dragFrom)
                            )

                            val target = (dragFrom + (dragOffset / cellWidth).roundToInt())
                                .coerceIn(items.indices)

                            if(target != dragTo) {
                                dragTo = target
                            }
                        },

                        onDragEnd = {
                            val from = dragFrom
                            val to = dragTo

                            resetDrag()

                            if(from >= 0 && to >= 0 && from != to) {
                                items.add(to, items.removeAt(from))
                                onReorder?.invoke(items.toList())
                            }
                        },

                        onDragCancel = { resetDrag() }
                    )
                }),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for(index in items.indices) {
                val app = items[index]
                val dragged = index == dragFrom

                // Everything between the dragged icon and its current slot
                // moves one slot towards the gap it left behind.
                val shiftTarget = when {
                    dragFrom < 0 -> 0f
                    dragFrom < dragTo && index > dragFrom && index <= dragTo -> -cellWidth
                    dragFrom > dragTo && index >= dragTo && index < dragFrom -> cellWidth
                    else -> 0f
                }

                // Outside of a drag the slots are not shifted at all, so the
                // animation must not replay after the order was committed.
                val shift = if(dragFrom < 0) 0f else animatedShift(shiftTarget)

                key(app.key) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .zIndex(if(dragged) 1f else 0f)
                            .graphicsLayer {
                                translationX = if(dragged) dragOffset else shift

                                val scale = if(dragged) 1.12f else 1f
                                scaleX = scale
                                scaleY = scale
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val itemModifier = Modifier
                            .widthIn(max = maxCellWidth)
                            .fillMaxWidth()

                        if(showLabels) {
                            AppIcon(
                                modifier = itemModifier,
                                app = app,
                                onClick = { onAppClick(app) }
                            )
                        } else {
                            DockIcon(
                                modifier = itemModifier,
                                app = app,
                                onClick = { onAppClick(app) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun animatedShift(target: Float): Float {
    val shift by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 140),
        label = "dock-shift"
    )

    return shift
}

@Composable
private fun DockIcon(
    app: App,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalLauncherAppearance.current
    val themedIcon = rememberThemedIcon(app)
    val shape = appearance.iconShape()

    Image(
        modifier = modifier
            .padding(8.dp)
            .clickable(onClick = onClick)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .then(if(themedIcon.background != null) {
                Modifier.background(themedIcon.background!!, shape)
            } else Modifier),

        contentScale = ContentScale.Fit,
        painter = themedIcon.painter,
        colorFilter = themedIcon.tint,
        contentDescription = app.title
    )
}

@Preview(showBackground = true, backgroundColor = 0xff000000)
@Composable
private fun DockBarPreview() {
    val icon = painterResource(R.drawable.bocchi)

    DockBar(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),

        apps = remember {
            List(4) { index ->
                App(
                    packageName = "",
                    activityName = "app$index",
                    title = "App $index",
                    icon = icon,
                    cats = emptyList()
                )
            }
        },
        onAppClick = {},
        onReorder = {}
    )
}
