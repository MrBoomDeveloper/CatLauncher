package com.mrboomdev.catlauncher.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.ui.theme.LocalLauncherAppearance
import com.mrboomdev.catlauncher.ui.theme.iconShape
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Apps pinned to the home screen dock.
 *
 * Normally the dock is a row along the bottom, every item getting an equal
 * share of the full width. On screens that are too short (landscape, split
 * screen) it turns into a vertical rail on the right side instead, so it does
 * not eat the little height that is left. The icon itself is capped at the
 * size used by the app drawer.
 *
 * Gestures follow the other launchers: a tap opens the app, a long press that
 * stays in place opens the app menu, and a long press that is dragged reorders
 * the dock along its axis. The dragged icon follows the finger while its
 * neighbours slide one slot aside, and the new order is committed once the
 * icon is released.
 */
@Composable
fun DockBar(
    apps: List<App>,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true,
    /** Lays the apps out bottom-to-top as a rail instead of a row. */
    vertical: Boolean = false,
    onAppClick: (App) -> Unit,
    onAppLongClick: ((App) -> Unit)? = null,
    /** Closes the menu [onAppLongClick] opened when the hold turns into a drag. */
    onAppLongClickCancel: (() -> Unit)? = null,
    onReorder: ((List<App>) -> Unit)? = null
) {
    if(apps.isEmpty()) {
        return
    }

    val appearance = LocalLauncherAppearance.current
    val viewConfiguration = LocalViewConfiguration.current
    val hapticFeedback = LocalHapticFeedback.current
    val density = LocalDensity.current
    val maxCellWidth = (appearance.iconSizeDp + 16f).dp
    val spacing = 4.dp

    val items = remember(apps) { apps.toMutableStateList() }
    val dragState = remember { DockDragState() }

    BoxWithConstraints(modifier = modifier) {
        val count = items.size.coerceAtLeast(1)

        // Cells fill the dock along its axis, the icon is capped afterwards.
        val horizontalCell = ((maxWidth - spacing * (count - 1)) / count)
            .coerceAtLeast(0.dp)

        val verticalCell = ((maxHeight - spacing * (count - 1)) / count)
            .coerceAtLeast(0.dp)

        val cellSize = if(vertical) {
            minOf(verticalCell, maxCellWidth).coerceAtLeast(40.dp)
        } else minOf(horizontalCell, maxCellWidth)

        val cellStepPx = with(density) {
            (if(vertical) cellSize else horizontalCell).toPx() + spacing.toPx()
        }

        val renderItem: @Composable (App) -> Unit = { app ->
            val index = items.indexOfFirst { it.key == app.key }
            val dragged = index == dragState.from

            // Everything between the dragged icon and its current slot moves
            // one slot towards the gap it left behind. The rail is drawn
            // bottom-to-top, so its neighbours slide the other way.
            val shiftSign = if(vertical) -1f else 1f

            val shiftTarget = when {
                dragState.from < 0 -> 0f
                dragState.from < dragState.to && index > dragState.from &&
                    index <= dragState.to -> -cellStepPx * shiftSign

                dragState.from > dragState.to && index >= dragState.to &&
                    index < dragState.from -> cellStepPx * shiftSign

                else -> 0f
            }

            // Outside of a drag the slots are not shifted at all, so the
            // animation must not replay after the order was committed.
            val shift = if(dragState.from < 0) 0f else animatedShift(shiftTarget)

            key(app.key) {
                Box(
                    modifier = Modifier
                        .then(if(vertical) Modifier.size(cellSize) else Modifier.width(horizontalCell))
                        .zIndex(if(dragged) 1f else 0f)
                        .graphicsLayer {
                            if(vertical) {
                                translationY = if(dragged) dragState.offset else shift
                            } else {
                                translationX = if(dragged) dragState.offset else shift
                            }

                            val scale = if(dragged) 1.12f else 1f
                            scaleX = scale
                            scaleY = scale
                        }
                        .dockItemGesture(
                            items = items,
                            appKey = app.key,
                            cellStepPx = cellStepPx,
                            vertical = vertical,
                            dragState = dragState,
                            viewConfiguration = viewConfiguration,
                            haptics = hapticFeedback,
                            onAppLongClick = onAppLongClick,
                            onAppLongClickCancel = onAppLongClickCancel,
                            onReorder = onReorder
                        ),

                    contentAlignment = Alignment.Center
                ) {
                    val onClick = {
                        if(dragState.longPressedKey != app.key) {
                            onAppClick(app)
                        }
                    }

                    if(vertical) {
                        // The rail has no room for labels
                        DockIcon(
                            modifier = Modifier.fillMaxSize(),
                            app = app,
                            onClick = onClick
                        )
                    } else if(showLabels) {
                        AppIcon(
                            modifier = Modifier
                                .widthIn(max = maxCellWidth)
                                .fillMaxWidth(),

                            app = app,
                            onClick = onClick
                        )
                    } else {
                        DockIcon(
                            modifier = Modifier
                                .widthIn(max = maxCellWidth)
                                .fillMaxWidth(),

                            app = app,
                            onClick = onClick
                        )
                    }
                }
            }
        }

        if(vertical) {
            // The rail grows upwards: the first dock app sits at the bottom,
            // the next ones stack above it
            Column(
                modifier = Modifier.fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for(app in items.asReversed()) {
                    renderItem(app)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for(app in items) {
                    renderItem(app)
                }
            }
        }
    }
}

/** Mutable state of the ongoing drag, shared by all dock items. */
private class DockDragState {
    var from by mutableIntStateOf(-1)
    var to by mutableIntStateOf(-1)

    /** Offset along the axis of the dock, used to move the dragged icon. */
    var offset by mutableFloatStateOf(0f)

    /** Offset in the order of the list, positive towards its end. */
    var logicalOffset by mutableFloatStateOf(0f)

    /** Key of the icon whose long press was just handled. Its own click
     * handler would otherwise open the app when the finger is lifted. */
    var longPressedKey by mutableStateOf<String?>(null)

    fun reset() {
        from = -1
        to = -1
        offset = 0f
        logicalOffset = 0f
    }
}

/**
 * Tap stays with the icon itself; this detector only takes over once the finger
 * is held long enough. Held still it opens the app menu, dragged it reorders
 * the dock along [vertical].
 */
private fun Modifier.dockItemGesture(
    items: SnapshotStateList<App>,
    appKey: String,
    cellStepPx: Float,
    vertical: Boolean,
    dragState: DockDragState,
    viewConfiguration: ViewConfiguration,
    haptics: HapticFeedback,
    onAppLongClick: ((App) -> Unit)?,
    onAppLongClickCancel: (() -> Unit)?,
    onReorder: ((List<App>) -> Unit)?
): Modifier {
    // Without a measurable cell there is no way to map the drag to a slot
    if(cellStepPx <= 0f || (onReorder == null && onAppLongClick == null)) {
        return this
    }

    return pointerInput(cellStepPx, appKey, vertical) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            dragState.longPressedKey = null

            // Wait for the long press. A tap or a swipe is left to the icon
            // and to the pager.
            val finishedEarly = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var finished = false

                while(!finished) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }

                    finished = change == null || !change.pressed ||
                        (change.position - down.position)
                            .getDistance() > viewConfiguration.touchSlop
                }

                true
            }

            // Not null means the finger was lifted or moved before the
            // timeout: not a long press
            if(finishedEarly != null) {
                return@awaitEachGesture
            }

            val from = items.indexOfFirst { it.key == appKey }

            if(from < 0) {
                return@awaitEachGesture
            }

            dragState.longPressedKey = appKey
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)

            dragState.from = from
            dragState.to = from
            dragState.offset = 0f
            dragState.logicalOffset = 0f

            // The menu opens as soon as the long press is registered, while
            // the finger is still down. Dragging afterwards reorders instead.
            if(onAppLongClick != null) {
                items.firstOrNull { it.key == appKey }?.let(onAppLongClick)
            }

            var moved = false
            var total = 0f

            while(true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                if(!change.pressed) {
                    break
                }

                val delta = if(vertical) {
                    change.positionChange().y
                } else change.positionChange().x

                total += delta

                if(!moved && abs(total) > viewConfiguration.touchSlop) {
                    moved = true
                    onAppLongClickCancel?.invoke()
                }

                if(!moved) {
                    continue
                }

                change.consume()

                // The rail is drawn bottom-to-top, so dragging up moves the
                // icon towards the end of the list
                val logicalDelta = if(vertical) -delta else delta

                dragState.logicalOffset = (dragState.logicalOffset + logicalDelta).coerceIn(
                    minimumValue = -cellStepPx * dragState.from,
                    maximumValue = cellStepPx * (items.lastIndex - dragState.from)
                )

                dragState.offset = if(vertical) {
                    -dragState.logicalOffset
                } else dragState.logicalOffset

                val target = (dragState.from +
                    (dragState.logicalOffset / cellStepPx).roundToInt())
                    .coerceIn(items.indices)

                if(target != dragState.to) {
                    dragState.to = target
                }
            }

            val fromIndex = dragState.from
            val toIndex = dragState.to

            dragState.reset()

            if(moved && onReorder != null && fromIndex != toIndex) {
                items.add(toIndex, items.removeAt(fromIndex))
                onReorder(items.toList())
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
        onAppLongClick = {},
        onReorder = {}
    )
}

@Preview(showBackground = true, backgroundColor = 0xff000000)
@Composable
private fun VerticalDockBarPreview() {
    val icon = painterResource(R.drawable.bocchi)

    DockBar(
        modifier = Modifier
            .fillMaxHeight()
            .width(72.dp)
            .padding(vertical = 8.dp),

        vertical = true,

        apps = remember {
            List(5) { index ->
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
        onAppLongClick = {},
        onReorder = {}
    )
}
