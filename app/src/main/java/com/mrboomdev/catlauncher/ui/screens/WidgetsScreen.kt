package com.mrboomdev.catlauncher.ui.screens

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.view.View
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.data.WidgetProvider
import com.mrboomdev.catlauncher.data.Widgets
import com.mrboomdev.catlauncher.data.currentLauncherPreferences
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Host id the widgets of this launcher are bound to, must stay stable. */
private const val WIDGET_HOST_ID = 0xCA7

/**
 * Page next to the clock with the widgets of other apps.
 *
 * Widgets are hosted by a single [AppWidgetHost]; the ids of the placed ones
 * are stored in the preferences so they survive restarts. The picker shows the
 * preview and the name of every widget offered by the installed apps and can
 * search through them.
 */
@Composable
fun WidgetsScreen(
    contentPadding: PaddingValues,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val preferences = currentLauncherPreferences()
    val widgetIds by preferences.widgets.collectAsState()

    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    val host = remember(context) { AppWidgetHost(context, WIDGET_HOST_ID) }

    var providers by remember { mutableStateOf<List<WidgetProvider>?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    DisposableEffect(host) {
        host.startListening()

        onDispose { host.stopListening() }
    }

    LaunchedEffect(Unit) {
        providers = withContext(Dispatchers.IO) { Widgets.providers(context) }
    }

    // Id and provider of the widget a system screen is processing right now
    var pendingWidgetId by remember { mutableStateOf<Int?>(null) }
    var pendingWidgetInfo by remember { mutableStateOf<AppWidgetProviderInfo?>(null) }

    fun addBoundWidget(id: Int) {
        preferences.addWidget(id)
        Toast.makeText(context, R.string.widget_added, Toast.LENGTH_SHORT).show()
    }

    // Providers that need setup, like the clock app, show their own screen
    // before the widget is placed. Cancelling that screen drops the widget.
    val configureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        pendingWidgetId = null
        pendingWidgetInfo = null

        if(id == null) {
            return@rememberLauncherForActivityResult
        }

        if(result.resultCode == Activity.RESULT_OK) {
            addBoundWidget(id)
        } else {
            host.deleteAppWidgetId(id)
        }
    }

    /** Opens the configuration screen of the provider, or adds it right away. */
    fun finishWidget(id: Int, info: AppWidgetProviderInfo?) {
        if(info?.configure != null) {
            pendingWidgetId = id
            pendingWidgetInfo = info

            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                component = info.configure
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            }

            val launched = runCatching { configureLauncher.launch(intent) }.isSuccess

            if(!launched) {
                pendingWidgetId = null
                pendingWidgetInfo = null
                host.deleteAppWidgetId(id)
                Toast.makeText(context, R.string.widget_add_failed, Toast.LENGTH_SHORT).show()
            }

            return
        }

        addBoundWidget(id)
    }

    val bindLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        val info = pendingWidgetInfo
        pendingWidgetId = null
        pendingWidgetInfo = null

        if(id == null) {
            return@rememberLauncherForActivityResult
        }

        val pickedId = result.data
            ?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1

        val isBound = runCatching {
            manager.getAppWidgetInfo(id) != null
        }.getOrDefault(false)

        if(result.resultCode == Activity.RESULT_OK && (pickedId == id || isBound)) {
            finishWidget(id, info)
        } else {
            // Denied or cancelled: the id stays unbound and must not leak
            host.deleteAppWidgetId(id)
        }
    }

    fun addWidget(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()

        // Only the default launcher may bind silently. Everything else has to
        // ask the user through the system's bind permission dialog, otherwise
        // the widget is allocated but never receives any data.
        val bound = runCatching {
            manager.bindAppWidgetIdIfAllowed(id, info.provider)
        }.getOrDefault(false)

        if(bound) {
            finishWidget(id, info)
            return
        }

        pendingWidgetId = id
        pendingWidgetInfo = info

        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
        }

        val launched = runCatching { bindLauncher.launch(intent) }.isSuccess

        if(!launched) {
            pendingWidgetId = null
            pendingWidgetInfo = null
            host.deleteAppWidgetId(id)
            Toast.makeText(context, R.string.widget_add_failed, Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0x99000000))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(start = 16.dp, end = if(compact) 72.dp else 16.dp)
                .verticalScroll(rememberScrollState()),

            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if(widgetIds.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp, bottom = 24.dp),

                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.no_widgets),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = GoogleSansFlex.regular
                    )

                    Text(
                        text = stringResource(R.string.no_widgets_hint),
                        color = Color.White.copy(alpha = .7f),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        fontFamily = GoogleSansFlex.regular
                    )
                }
            }

            for(id in widgetIds) {
                key(id) {
                    WidgetCard(
                        host = host,
                        widgetId = id,
                        manager = manager,
                        onMove = { direction -> preferences.moveWidget(id, direction) },
                        onRemove = {
                            host.deleteAppWidgetId(id)
                            preferences.removeWidget(id)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(96.dp))
        }

        ExtendedFloatingActionButton(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(contentPadding)
                .padding(start = 16.dp, end = if(compact) 72.dp else 16.dp)
                .padding(vertical = 16.dp),

            onClick = { showPicker = true },

            icon = {
                Icon(
                    modifier = Modifier.size(24.dp),
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null
                )
            },

            text = {
                Text(
                    text = stringResource(R.string.add_widget),
                    fontFamily = GoogleSansFlex.regular
                )
            }
        )
    }

    if(showPicker) {
        WidgetPickerSheet(
            providers = providers.orEmpty(),
            onDismissRequest = { showPicker = false },

            onPick = { info ->
                showPicker = false
                addWidget(info)
            }
        )
    }
}

@Composable
private fun WidgetCard(
    host: AppWidgetHost,
    widgetId: Int,
    manager: AppWidgetManager,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit
) {
    val exists = remember(widgetId) { manager.getAppWidgetInfo(widgetId) != null }

    if(!exists) {
        LaunchedEffect(widgetId) { onRemove() }
        return
    }

    var dragOffset by remember(widgetId) { mutableFloatStateOf(0f) }
    var dragAccumulator by remember(widgetId) { mutableFloatStateOf(0f) }
    var showMenu by remember { mutableStateOf(false) }
    val moveThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    val viewConfiguration = LocalViewConfiguration.current
    val haptics = LocalHapticFeedback.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if(dragOffset != 0f) 1f else 0f)
            .graphicsLayer { translationY = dragOffset }

            // Same rule as the dock icons and Launcher3: holding the card
            // opens its menu, dragging it after the long press reorders.
            .pointerInput(widgetId) {
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial
                    )

                    // A tap or a swipe is left to the widget itself.
                    val finishedEarly = withTimeoutOrNull(
                        viewConfiguration.longPressTimeoutMillis
                    ) {
                        var finished = false

                        while(!finished) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }

                            finished = change == null || !change.pressed ||
                                (change.position - down.position)
                                    .getDistance() > viewConfiguration.touchSlop
                        }

                        true
                    }

                    if(finishedEarly != null) {
                        return@awaitEachGesture
                    }

                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)

                    // The menu opens on the long-press threshold, not when the
                    // finger is lifted: the popup is already there while the
                    // card is still held.
                    showMenu = true

                    var moved = false
                    var total = 0f

                    while(true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break

                        if(!change.pressed) {
                            // After a long press the widget must not also get
                            // the release as a click, neither for the menu nor
                            // for the end of a reorder drag.
                            change.consume()
                            break
                        }

                        val delta = change.positionChange().y
                        total += delta

                        if(!moved && abs(total) > viewConfiguration.touchSlop) {
                            moved = true

                            // Moving after the hold reorders instead; the menu
                            // would otherwise stay over the dragged card.
                            showMenu = false
                        }

                        if(!moved) {
                            continue
                        }

                        change.consume()

                        dragOffset += delta
                        dragAccumulator += delta

                        when {
                            dragAccumulator >= moveThreshold -> {
                                onMove(1)
                                dragAccumulator = 0f
                                dragOffset = 0f
                            }

                            dragAccumulator <= -moveThreshold -> {
                                onMove(-1)
                                dragAccumulator = 0f
                                dragOffset = 0f
                            }
                        }
                    }

                    dragOffset = 0f
                    dragAccumulator = 0f
                }
            },

        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),

                factory = { ctx ->
                    runCatching {
                        host.createView(ctx, widgetId, manager.getAppWidgetInfo(widgetId))
                    }.getOrNull() ?: View(ctx)
                }
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.remove_widget),
                                fontFamily = GoogleSansFlex.regular
                            )
                        },

                        leadingIcon = {
                            Icon(
                                modifier = Modifier.size(20.dp),
                                painter = painterResource(R.drawable.ic_delete_outlined),
                                contentDescription = null
                            )
                        },

                        onClick = {
                            showMenu = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}

/** Bottom sheet with the available widgets, one row per widget. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetPickerSheet(
    providers: List<WidgetProvider>,
    onDismissRequest: () -> Unit,
    onPick: (AppWidgetProviderInfo) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    val filtered = remember(providers, query) {
        val text = query.trim()

        if(text.isEmpty()) {
            providers
        } else providers.filter { provider ->
            provider.label.contains(text, ignoreCase = true) ||
                provider.packageName.contains(text, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(.92f)
        ) {
            Text(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                text = stringResource(R.string.add_widget),
                style = MaterialTheme.typography.titleLarge,
                fontFamily = GoogleSansFlex.regular
            )

            OutlinedTextField(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),

                value = query,
                onValueChange = { query = it },
                singleLine = true,

                placeholder = {
                    Text(
                        text = stringResource(R.string.search),
                        fontFamily = GoogleSansFlex.regular
                    )
                },

                leadingIcon = {
                    Icon(
                        modifier = Modifier.size(24.dp),
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null
                    )
                }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    providers.isEmpty() -> CenteredHint(
                        stringResource(R.string.no_widget_providers)
                    )

                    filtered.isEmpty() -> CenteredHint(
                        stringResource(R.string.nothing_found)
                    )

                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),

                        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            items = filtered,
                            key = { provider -> provider.info.provider.flattenToString() }
                        ) { provider ->
                            WidgetProviderRow(
                                provider = provider,
                                onClick = { onPick(provider.info) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetProviderRow(
    provider: WidgetProvider,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var preview by remember(provider.info.provider) {
        mutableStateOf<ImageBitmap?>(null)
    }

    // The preview keeps the default size of the widget, so a 4x1 clock is
    // not drawn as a square next to a 2x2 one.
    val aspectRatio = remember(provider.info.provider) {
        val width = provider.info.minWidth.takeIf { it > 0 } ?: 1
        val height = provider.info.minHeight.takeIf { it > 0 } ?: 1
        width.toFloat() / height
    }

    val previewWidth = minOf(168.dp, 72.dp * aspectRatio)
    val previewHeight = previewWidth / aspectRatio

    LaunchedEffect(provider.info.provider) {
        preview = withContext(Dispatchers.IO) {
            Widgets.preview(context, provider.info)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),

        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = .06f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),

            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(previewWidth)
                    .height(previewHeight)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = .2f)),

                contentAlignment = Alignment.Center
            ) {
                preview?.let { bitmap ->
                    Image(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp),

                        painter = remember(bitmap) { BitmapPainter(bitmap) },
                        contentScale = ContentScale.Fit,
                        contentDescription = null
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = provider.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = GoogleSansFlex.regular
                )

                Text(
                    text = provider.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = GoogleSansFlex.regular
                )
            }
        }
    }
}

@Composable
private fun CenteredHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),

        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            fontFamily = GoogleSansFlex.regular
        )
    }
}
