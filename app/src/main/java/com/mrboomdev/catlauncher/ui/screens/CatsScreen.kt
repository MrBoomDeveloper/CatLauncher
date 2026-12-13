package com.mrboomdev.catlauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.currentCatLauncher
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.data.entity.start
import com.mrboomdev.catlauncher.ui.components.AppIcon
import com.mrboomdev.catlauncher.ui.components.CatHeader
import com.mrboomdev.catlauncher.ui.dialogs.CategoryNameDialog
import com.mrboomdev.catlauncher.ui.dialogs.CustomizeAppDialog
import com.mrboomdev.catlauncher.ui.dialogs.DeleteCategoryDialog
import com.mrboomdev.catlauncher.ui.dialogs.IconPickerDialog
import com.mrboomdev.catlauncher.ui.dialogs.UngroupCategoryDialog
import com.mrboomdev.catlauncher.ui.theme.LocalLauncherAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun CatsScreen(
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues,
    catsWithApps: List<Pair<DBCat, List<App>>>
) {
    val context = LocalContext.current
    val catLauncher = currentCatLauncher()
    val coroutineScope = rememberCoroutineScope()
    val allCats by catLauncher.cats.collectAsState()

    var selectedApp by remember { mutableStateOf<App?>(null) }
    var catToRename by remember { mutableStateOf<DBCat?>(null) }
    var catToDelete by remember { mutableStateOf<DBCat?>(null) }
    var catToSetIcon by remember { mutableStateOf<DBCat?>(null) }
    var catToUngroup by remember { mutableStateOf<DBCat?>(null) }

    selectedApp?.let { app ->
        CustomizeAppDialog(
            onDismissRequest = { selectedApp = null },
            app = app
        )
    }

    catToRename?.let { cat ->
        CategoryNameDialog(
            title = stringResource(R.string.rename_category),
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

    catToSetIcon?.let { cat ->
        IconPickerDialog(
            initialSymbol = cat.symbol,
            onDismissRequest = { catToSetIcon = null },

            onPick = { symbol ->
                catToSetIcon = null

                coroutineScope.launch(Dispatchers.IO) {
                    catLauncher.setCatIcon(cat, symbol)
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

    catToUngroup?.let { cat ->
        UngroupCategoryDialog(
            cat = cat,
            onDismissRequest = { catToUngroup = null },

            onConfirm = {
                catToUngroup = null

                coroutineScope.launch(Dispatchers.IO) {
                    catLauncher.ungroupCat(cat)
                }
            }
        )
    }

    val appearance = LocalLauncherAppearance.current
    val cellWidth = (appearance.iconSizeDp + 16f).dp

    BoxWithConstraints(
        modifier = Modifier
            .background(Color(0x99000000))
            .fillMaxSize()
    ) {
        val columns = drawerColumns(maxWidth, appearance.iconSizeDp)
        val rows = remember(catsWithApps, columns) { buildDrawerRows(catsWithApps, columns) }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = contentPadding,
            overscrollEffect = null
        ) {
            items(
                items = rows,
                key = { it.key },
                contentType = { if(it is CategoryHeaderRow) "header" else "apps" }
            ) { row ->
                val outerModifier = Modifier
                    .padding(horizontal = 4.dp)
                    .padding(top = row.topSpacing)

                when(row) {
                    is CategoryHeaderRow -> Surface(
                        modifier = outerModifier.fillMaxWidth(),
                        shape = row.shape,
                        color = Color(0x99000000)
                    ) {
                        CatHeader(
                            modifier = Modifier.fillMaxWidth(),

                            cat = row.cat,
                            appCount = row.appCount,
                            backgroundColor = Color.Transparent,

                            onSetIcon = if(row.cat.id > 0) {
                                { catToSetIcon = row.cat }
                            } else null,

                            onRename = if(row.cat.id > 0) {
                                { catToRename = row.cat }
                            } else null,

                            onDelete = if(row.cat.id > 0) {
                                { catToDelete = row.cat }
                            } else null,

                            // System categories cannot be renamed or removed, but
                            // their apps can be released into Uncategorized
                            onUngroup = if(row.cat.id < 0) {
                                { catToUngroup = row.cat }
                            } else null
                        )
                    }

                    is CategoryAppsRow -> Surface(
                        modifier = outerModifier.fillMaxWidth(),
                        shape = row.shape,
                        color = Color(0x99000000)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for(app in row.apps) {
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    AppIcon(
                                        modifier = Modifier.width(cellWidth),
                                        app = app,
                                        onClick = { app.start(context) },
                                        onLongClick = { selectedApp = app }
                                    )
                                }
                            }

                            // Keep the last row aligned with the full ones
                            repeat(columns - row.apps.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Number of app icons one drawer row fits at [width]. Card paddings and
 * inter-cell spacing are subtracted so a row of full-width cells never
 * overflows its card.
 */
internal fun drawerColumns(width: Dp, iconSizeDp: Float): Int {
    val cellWidth = (iconSizeDp + 16f).dp
    return ((width - 20.dp) / (cellWidth + 4.dp)).toInt().coerceAtLeast(1)
}

/**
 * One visual card per category, laid out as flat list rows: the header is
 * one row and every line of apps is another. This keeps huge categories
 * (like "Uncategorized") lazy instead of composing all of their icons at
 * once, while the shapes still make the rows read as a single card.
 */
private sealed class DrawerRow(
    val key: String,
    val topSpacing: Dp,
    open val shape: Shape
)

private class CategoryHeaderRow(
    val cat: DBCat,
    val appCount: Int,
    key: String,
    topSpacing: Dp,
    override val shape: Shape
) : DrawerRow(key, topSpacing, shape)

private class CategoryAppsRow(
    val apps: List<App>,
    key: String,
    override val shape: Shape
) : DrawerRow(key, 0.dp, shape)

private fun buildDrawerRows(
    catsWithApps: List<Pair<DBCat, List<App>>>,
    columns: Int
): List<DrawerRow> {
    val rows = ArrayList<DrawerRow>()
    val topShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val bottomShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
    val cardShape = RoundedCornerShape(24.dp)

    for((cat, apps) in catsWithApps) {
        val appRows = if(apps.isEmpty()) emptyList() else apps.chunked(columns)

        rows.add(CategoryHeaderRow(
            cat = cat,
            appCount = apps.size,
            key = "cat:${cat.id}",
            topSpacing = if(rows.isEmpty()) 0.dp else 8.dp,
            shape = if(appRows.isEmpty()) cardShape else topShape
        ))

        appRows.forEachIndexed { index, rowApps ->
            rows.add(CategoryAppsRow(
                apps = rowApps,
                key = "cat:${cat.id}:apps:$index",
                shape = if(index == appRows.lastIndex) bottomShape else RectangleShape
            ))
        }
    }

    return rows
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