package com.mrboomdev.catlauncher.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.currentCatLauncher
import com.mrboomdev.catlauncher.data.currentLauncherPreferences
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.ui.components.SymbolIcon
import com.mrboomdev.catlauncher.ui.components.defaultIcon
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex
import kotlin.math.roundToInt

/** Height of one category row; drag maths rely on it being constant. */
private val RowHeight = 56.dp

/**
 * Lets the user arrange the categories of the app drawer by dragging them.
 * The new order is stored right away and applied to the drawer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesOrderScreen(onBack: () -> Unit) {
    val catLauncher = currentCatLauncher()
    val preferences = currentLauncherPreferences()
    val cats by catLauncher.orderedCats.collectAsState()
    val catsWithApps by catLauncher.catsWithApps.collectAsState()

    // Categories without apps are not shown at all, and the dock is not a
    // drawer section, so it has no place in this list either.
    val visibleCats = remember(cats, catsWithApps) {
        val nonEmptyIds = catsWithApps
            .filter { (_, apps) -> apps.isNotEmpty() }
            .mapTo(HashSet()) { (cat, _) -> cat.id }

        cats.filter { cat ->
            cat.id != DBCat.DOCK &&
                cat.id != DBCat.UNCATEGORIZED &&
                cat.id in nonEmptyIds
        }
    }

    val items = remember(visibleCats) { visibleCats.toMutableStateList() }

    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragTo by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    val rowHeightPx = with(LocalDensity.current) { RowHeight.toPx() }
    val scrollState = rememberScrollState()

    fun resetDrag() {
        dragFrom = -1
        dragTo = -1
        dragOffset = 0f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF2000000))
    ) {
        Scaffold(
            containerColor = Color.Transparent,

            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.categories_order),
                            fontFamily = GoogleSansFlex.regular
                        )
                    },

                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                modifier = Modifier.size(24.dp),
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    },

                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White
                    )
                )
            }
        ) { contentPadding ->
            if(items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding),

                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.no_categories_yet),
                        color = Color.White.copy(alpha = .7f),
                        fontFamily = GoogleSansFlex.regular
                    )
                }

                return@Scaffold
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    // Scrolling would fight the drag, so it pauses while a
                    // row is being moved
                    .verticalScroll(scrollState, enabled = dragFrom < 0)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .pointerInput(rowHeightPx, items.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                val index = (offset.y / rowHeightPx)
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

                                dragOffset = (dragOffset + amount.y).coerceIn(
                                    minimumValue = -rowHeightPx * dragFrom,
                                    maximumValue = rowHeightPx * (items.lastIndex - dragFrom)
                                )

                                val target = (dragFrom + (dragOffset / rowHeightPx).roundToInt())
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
                                    preferences.setCatsOrder(items.map { cat -> cat.id })
                                }
                            },

                            onDragCancel = { resetDrag() }
                        )
                    }
            ) {
                for(index in items.indices) {
                    val cat = items[index]
                    val dragged = index == dragFrom

                    val shiftTarget = when {
                        dragFrom < 0 -> 0f
                        dragFrom < dragTo && index > dragFrom && index <= dragTo -> -rowHeightPx
                        dragFrom > dragTo && index >= dragTo && index < dragFrom -> rowHeightPx
                        else -> 0f
                    }

                    val shift = if(dragFrom < 0) 0f else animatedShift(shiftTarget)

                    key(cat.id) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(RowHeight)
                                .zIndex(if(dragged) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if(dragged) dragOffset else shift

                                    val scale = if(dragged) 1.03f else 1f
                                    scaleX = scale
                                    scaleY = scale
                                },

                            contentAlignment = Alignment.CenterStart
                        ) {
                            CategoryOrderRow(cat = cat)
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
        label = "category-shift"
    )

    return shift
}

@Composable
private fun CategoryOrderRow(cat: DBCat) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),

        shape = RoundedCornerShape(20.dp),
        color = Color(0x99000000)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),

            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if(cat.symbol != null) {
                SymbolIcon(
                    codepoint = cat.symbol,
                    size = 24.dp,
                    color = Color.White
                )
            } else {
                Icon(
                    modifier = Modifier.size(24.dp),
                    painter = painterResource(cat.icon ?: cat.defaultIcon),
                    contentDescription = null,
                    tint = Color.White
                )
            }

            Text(
                modifier = Modifier.weight(1f),
                text = cat.name,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = GoogleSansFlex.regular
            )

            Icon(
                modifier = Modifier.size(24.dp),
                painter = painterResource(R.drawable.ic_reorder),
                contentDescription = stringResource(R.string.drag_to_reorder),
                tint = Color.White.copy(alpha = .7f)
            )
        }
    }
}
