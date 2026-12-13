package com.mrboomdev.catlauncher.ui.dialogs

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.currentCatLauncher
import com.mrboomdev.catlauncher.data.IconCatalogEntry
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Catalog of every icon of every installed icon pack, with search.
 *
 * The list of names is small compared to the drawables, so it is loaded once
 * and the icons themselves are decoded only for the visible grid cells.
 */
@Composable
fun IconCatalogDialog(
    onDismissRequest: () -> Unit,
    onPick: (String?) -> Unit
) {
    val context = LocalContext.current
    val catLauncher = currentCatLauncher()
    val repository = catLauncher.iconPacks

    var query by rememberSaveable { mutableStateOf("") }
    var catalog by remember { mutableStateOf<List<IconCatalogEntry>?>(null) }
    var hasPacks by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { repository.catalog() }

        hasPacks = withContext(Dispatchers.IO) { repository.packs().isNotEmpty() }
        catalog = loaded
    }

    val entries = remember(catalog, query) {
        repository.search(catalog.orEmpty(), query)
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(12.dp),

            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        modifier = Modifier.weight(1f),
                        text = stringResource(R.string.icon_catalog),
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = GoogleSansFlex.regular
                    )

                    IconButton(onClick = onDismissRequest) {
                        Icon(
                            modifier = Modifier.size(24.dp),
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.close)
                        )
                    }
                }

                OutlinedTextField(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),

                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,

                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_icons),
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

                val currentCatalog = catalog

                when {
                    currentCatalog == null -> CenteredMessage(stringResource(R.string.app_icons_loading))

                    !hasPacks -> CenteredMessage(stringResource(R.string.no_icon_packs), stringResource(R.string.icon_packs_none_found))

                    entries.isEmpty() -> CenteredMessage(stringResource(R.string.no_icons_found))

                    else -> LazyVerticalGrid(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),

                        columns = GridCells.Adaptive(56.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(
                            items = entries,
                            key = { entry -> entry.spec }
                        ) { entry ->
                            IconCell(
                                entry = entry,
                                loadPainter = { spec -> repository.loadDrawable(spec) },
                                onClick = { onPick(entry.spec) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),

                    horizontalArrangement = Arrangement.Start
                ) {
                    TextButton(onClick = { onPick(null) }) {
                        Text(
                            text = stringResource(R.string.default_icon),
                            fontFamily = GoogleSansFlex.regular
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IconCell(
    entry: IconCatalogEntry,
    loadPainter: (String) -> Drawable?,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val sizePx = with(density) { 40.dp.roundToPx() }

    val painter = remember(entry.spec) {
        loadPainter(entry.spec)?.toBitmapPainter(sizePx)
    }

    Surface(
        modifier = Modifier
            .size(56.dp)
            .clickable(onClick = onClick),

        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if(painter != null) {
                Image(
                    modifier = Modifier.size(32.dp),
                    painter = painter,
                    contentScale = ContentScale.Fit,
                    contentDescription = entry.name
                )
            } else {
                Box(modifier = Modifier.size(32.dp))
            }

            Text(
                modifier = Modifier.fillMaxWidth(),
                text = entry.name.replace('_', ' '),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                fontFamily = GoogleSansFlex.regular
            )
        }
    }
}

@Composable
private fun CenteredMessage(title: String, subtitle: String? = null) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),

        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = GoogleSansFlex.regular
            )

            if(subtitle != null) {
                Text(
                    modifier = Modifier.padding(top = 8.dp),
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    fontFamily = GoogleSansFlex.regular
                )
            }
        }
    }
}

/** Rasterizes a pack drawable, Compose has no built-in Drawable painter. */
fun Drawable.toBitmapPainter(sizePx: Int): Painter? {
    if(sizePx <= 0) {
        return null
    }

    return runCatching {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        setBounds(0, 0, sizePx, sizePx)
        draw(canvas)

        BitmapPainter(bitmap.asImageBitmap())
    }.getOrNull()
}
