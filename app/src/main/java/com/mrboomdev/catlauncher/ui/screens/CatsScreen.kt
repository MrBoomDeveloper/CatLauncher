package com.mrboomdev.catlauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.currentCatLauncher
import com.mrboomdev.catlauncher.data.currentLauncherPreferences
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.data.entity.start
import com.mrboomdev.catlauncher.ui.components.AppIcon
import com.mrboomdev.catlauncher.ui.components.CatHeader
import com.mrboomdev.catlauncher.ui.dialogs.CategoryNameDialog
import com.mrboomdev.catlauncher.ui.dialogs.CustomizeAppDialog
import com.mrboomdev.catlauncher.ui.dialogs.DeleteCategoryDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun CatsScreen(
    gridState: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues,
    catsWithApps: List<Pair<DBCat, List<App>>>
) {
    val context = LocalContext.current
    val catLauncher = currentCatLauncher()
    val coroutineScope = rememberCoroutineScope()
    val allCats by catLauncher.cats.collectAsState()
    val appearance by currentLauncherPreferences().appearance.collectAsState()

    var selectedApp by remember { mutableStateOf<App?>(null) }
    var catToRename by remember { mutableStateOf<DBCat?>(null) }
    var catToDelete by remember { mutableStateOf<DBCat?>(null) }

    selectedApp?.let { app ->
        CustomizeAppDialog(
            onDismissRequest = { selectedApp = null },
            app = app
        )
    }

    catToRename?.let { cat ->
        CategoryNameDialog(
            title = "Rename category",
            initialName = cat.name,
            existingNames = allCats.mapTo(HashSet()) { it.name },
            onDismissRequest = { catToRename = null },

            onConfirm = { name ->
                catToRename = null

                coroutineScope.launch(Dispatchers.IO) {
                    catLauncher.renameCat(cat, name)
                }
            }
        )
    }

    catToDelete?.let { cat ->
        DeleteCategoryDialog(
            cat = cat,
            onDismissRequest = { catToDelete = null },

            onConfirm = {
                catToDelete = null

                coroutineScope.launch(Dispatchers.IO) {
                    catLauncher.deleteCat(cat)
                }
            }
        )
    }

    LazyVerticalGrid(
        modifier = Modifier
            .background(Color(0x99000000))
            .fillMaxSize(),

        columns = GridCells.Adaptive(minSize = (appearance.iconSizeDp + 16f).dp),
        state = gridState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        overscrollEffect = null
    ) {
        for((cat, apps) in catsWithApps) {
            item(
                key = "cat:${cat.id}",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "header"
            ) {
                CatHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp),

                    cat = cat,
                    appCount = apps.size,

                    onRename = if(cat.id > 0) {
                        { catToRename = cat }
                    } else null,

                    onDelete = if(cat.id > 0) {
                        { catToDelete = cat }
                    } else null
                )
            }

            items(
                items = apps,

                key = { app -> "cat:${cat.id}:${app.key}" },
                contentType = { "app" }
            ) { app ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    AppIcon(
                        modifier = Modifier.width((appearance.iconSizeDp + 16f).dp),
                        app = app,

                        onClick = {
                            app.start(context)
                        },

                        onLongClick = {
                            selectedApp = app
                        }
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CatsScreenPreview() {
    val icon = painterResource(R.drawable.bocchi)

    val catsWithApps = remember {
        List(5) { listIndex ->
            DBCat(
                id = listIndex,
                name = "Cat $listIndex"
            ) to List(15) { appIndex ->
                App(
                    packageName = "",
                    activityName = "",
                    title = "App $appIndex",
                    icon = icon,
                    cats = emptyList()
                )
            }
        }
    }

    CatsScreen(
        contentPadding = PaddingValues(8.dp),
        catsWithApps = catsWithApps
    )
}
