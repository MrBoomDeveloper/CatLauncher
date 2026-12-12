package com.mrboomdev.catlauncher.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.currentCatLauncher
import com.mrboomdev.catlauncher.data.LauncherAppearance
import com.mrboomdev.catlauncher.data.LauncherPreferences
import com.mrboomdev.catlauncher.data.currentLauncherPreferences
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.ui.components.AppIcon
import com.mrboomdev.catlauncher.ui.dialogs.CategoryNameDialog
import com.mrboomdev.catlauncher.ui.dialogs.DeleteCategoryDialog
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex
import com.mrboomdev.catlauncher.ui.theme.LocalLauncherAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenHiddenApps: () -> Unit,
    onOpenCategoriesOrder: () -> Unit
) {
    val context = LocalContext.current
    val catLauncher = currentCatLauncher()
    val preferences = currentLauncherPreferences()
    val cats by catLauncher.orderedCats.collectAsState()
    val hiddenApps by catLauncher.hiddenApps.collectAsState()
    val appearance by preferences.appearance.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    val customCats = remember(cats) {
        cats.filter { it.id > 0 }
    }

    val usedNames = remember(cats) {
        cats.mapTo(HashSet()) { it.name }
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var catToRename by remember { mutableStateOf<DBCat?>(null) }
    var catToDelete by remember { mutableStateOf<DBCat?>(null) }

    if(showAddDialog) {
        CategoryNameDialog(
            title = "New category",
            existingNames = usedNames,
            onDismissRequest = { showAddDialog = false },

            onConfirm = { name ->
                showAddDialog = false

                coroutineScope.launch(Dispatchers.IO) {
                    catLauncher.createCat(name)
                }
            }
        )
    }

    catToRename?.let { cat ->
        CategoryNameDialog(
            title = "Rename category",
            initialName = cat.name,
            existingNames = usedNames,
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF2000000))
    ) {
        Scaffold(
            containerColor = Color.Transparent,

            topBar = {
                SettingsTopBar(
                    title = "Settings",
                    onBack = onBack
                )
            }
        ) { contentPadding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),

                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 24.dp
                ),

                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "appearance_section") {
                    SectionLabel("Appearance")
                }

                item(key = "appearance_controls") {
                    AppearanceControls(
                        appearance = appearance,
                        preferences = preferences
                    )
                }

                item(key = "appearance_preview") {
                    AppearancePreview(appearance = appearance)
                }

                item(key = "apps_section") {
                    SectionLabel("Apps")
                }

                item(key = "hidden_apps") {
                    SettingsRow(
                        icon = R.drawable.ic_block,
                        title = "Hidden apps",
                        subtitle = when(hiddenApps.size) {
                            0 -> "No hidden apps"
                            1 -> "1 app is hidden"
                            else -> "${hiddenApps.size} apps are hidden"
                        },
                        onClick = onOpenHiddenApps
                    )
                }

                item(key = "default_launcher") {
                    SettingsRow(
                        icon = R.drawable.ic_settings_outlined,
                        title = "Default launcher",
                        subtitle = "Open the system screen to pick the home app",
                        onClick = { openHomeSettings(context) }
                    )
                }

                item(key = "developer_section") {
                    SectionLabel("Developer")
                }

                item(key = "developer_mode") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0x99000000)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            SwitchRow(
                                title = "Developer mode",
                                checked = appearance.developerMode,
                                onCheckedChange = preferences::setDeveloperMode
                            )
                        }
                    }
                }

                item(key = "categories_section") {
                    SectionLabel("Categories")
                }

                item(key = "categories_order") {
                    SettingsRow(
                        icon = R.drawable.ic_reorder,
                        title = "Categories order",
                        subtitle = "Drag categories to change how they are listed",
                        onClick = onOpenCategoriesOrder
                    )
                }

                items(customCats, key = { cat -> "cat:${cat.id}" }) { cat ->
                    SettingsRow(
                        icon = cat.icon ?: R.drawable.ic_label_outlined,
                        title = cat.name,
                        subtitle = "Custom category",

                        actions = {
                            IconButton(onClick = { catToRename = cat }) {
                                Icon(
                                    modifier = Modifier.size(24.dp),
                                    painter = painterResource(R.drawable.ic_label_outlined),
                                    contentDescription = "Rename ${cat.name}"
                                )
                            }

                            IconButton(onClick = { catToDelete = cat }) {
                                Icon(
                                    modifier = Modifier.size(24.dp),
                                    painter = painterResource(R.drawable.ic_delete_outlined),
                                    contentDescription = "Delete ${cat.name}"
                                )
                            }
                        }
                    )
                }

                if(customCats.isEmpty()) {
                    item(key = "no_categories") {
                        Text(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            text = "No custom categories yet. Create one to group apps however you like.",
                            color = Color.White.copy(alpha = .7f),
                            fontFamily = GoogleSansFlex.regular
                        )
                    }
                }

                item(key = "add_category") {
                    SettingsRow(
                        icon = R.drawable.ic_add,
                        title = "New category",
                        onClick = { showAddDialog = true }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenAppsScreen(onBack: () -> Unit) {
    val catLauncher = currentCatLauncher()
    val hiddenApps by catLauncher.hiddenApps.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF2000000))
    ) {
        Scaffold(
            containerColor = Color.Transparent,

            topBar = {
                SettingsTopBar(
                    title = "Hidden apps",
                    onBack = onBack
                )
            }
        ) { contentPadding ->
            if(hiddenApps.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        modifier = Modifier.size(48.dp),
                        painter = painterResource(R.drawable.ic_block),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = .6f)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "No hidden apps",
                        color = Color.White,
                        fontFamily = GoogleSansFlex.regular
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Hide an app from its long-press menu to see it here.",
                        color = Color.White.copy(alpha = .7f),
                        fontFamily = GoogleSansFlex.regular
                    )
                }

                return@Scaffold
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),

                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 24.dp
                ),

                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(hiddenApps, key = { app -> app.key }) { app ->
                    HiddenAppRow(
                        app = app,
                        onUnhide = {
                            coroutineScope.launch(Dispatchers.IO) {
                                catLauncher.setAppHidden(app, hidden = false)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HiddenAppRow(
    app: App,
    onUnhide: () -> Unit
) {
    Surface(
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
            Image(
                modifier = Modifier.size(40.dp),
                contentScale = ContentScale.Fit,
                painter = app.icon,
                contentDescription = null
            )

            Text(
                modifier = Modifier.weight(1f),
                text = app.title,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = GoogleSansFlex.regular
            )

            TextButton(onClick = onUnhide) {
                Text(
                    text = "Unhide",
                    fontFamily = GoogleSansFlex.regular
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTopBar(
    title: String,
    onBack: () -> Unit
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                fontFamily = GoogleSansFlex.regular
            )
        },

        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    modifier = Modifier.size(24.dp),
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = "Back"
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

@Composable
private fun SectionLabel(text: String) {
    Text(
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
        text = text,
        color = MaterialTheme.colorScheme.primary,
        fontFamily = GoogleSansFlex.regular
    )
}

@Composable
private fun SettingsRow(
    icon: Int,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    val shape = RoundedCornerShape(20.dp)
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),

            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                modifier = Modifier.size(24.dp),
                painter = painterResource(icon),
                contentDescription = null,
                tint = Color.White
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = GoogleSansFlex.regular
                )

                if(subtitle != null) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = .7f),
                        fontFamily = GoogleSansFlex.regular
                    )
                }
            }

            if(actions != null) {
                actions()
            }
        }
    }

    if(onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = Color(0x99000000),
            contentColor = Color.White
        ) {
            content()
        }
    } else {
        Surface(
            shape = shape,
            color = Color(0x99000000),
            contentColor = Color.White
        ) {
            content()
        }
    }
}

@Composable
private fun AppearanceControls(
    appearance: LauncherAppearance,
    preferences: LauncherPreferences
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0x99000000)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SliderRow(
                title = "Font size",
                valueText = "${(appearance.fontScale * 100).roundToInt()}%",
                value = appearance.fontScale,
                valueRange = LauncherPreferences.MIN_FONT_SCALE..LauncherPreferences.MAX_FONT_SCALE,
                steps = 6,
                onValueChange = preferences::setFontScale
            )

            SliderRow(
                title = "Icon size",
                valueText = "${appearance.iconSizeDp.roundToInt()} dp",
                value = appearance.iconSizeDp,
                valueRange = LauncherPreferences.MIN_ICON_SIZE..LauncherPreferences.MAX_ICON_SIZE,
                steps = 6,
                onValueChange = preferences::setIconSize
            )

            SliderRow(
                title = "Icon shape",
                valueText = "${appearance.iconShapePercent}%",
                value = appearance.iconShapePercent.toFloat(),
                valueRange = LauncherPreferences.MIN_SHAPE_PERCENT.toFloat()..LauncherPreferences.MAX_SHAPE_PERCENT.toFloat(),
                steps = 99,
                onValueChange = {
                    preferences.setIconShapePercent(it.roundToInt())
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Circle",
                    color = Color.White.copy(alpha = .7f),
                    fontFamily = GoogleSansFlex.regular
                )

                Text(
                    text = "Square",
                    color = Color.White.copy(alpha = .7f),
                    fontFamily = GoogleSansFlex.regular
                )
            }

            SwitchRow(
                title = "Dock labels",
                checked = appearance.dockLabels,
                onCheckedChange = preferences::setDockLabels
            )

            SwitchRow(
                title = "Snow",
                checked = appearance.snowEnabled,
                onCheckedChange = preferences::setSnowEnabled
            )

            SwitchRow(
                title = "Themed icons",
                checked = appearance.themedIcons,
                onCheckedChange = preferences::setThemedIcons
            )
        }
    }
}

/** Opens the system screen where the default home app is chosen. */
private fun openHomeSettings(context: Context) {
    val candidates = listOf(
        Intent(Settings.ACTION_HOME_SETTINGS),
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    )

    for(intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if(intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            return
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = Color.White,
            fontFamily = GoogleSansFlex.regular
        )

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun SliderRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = Color.White,
                fontFamily = GoogleSansFlex.regular
            )

            Text(
                text = valueText,
                color = Color.White.copy(alpha = .7f),
                fontFamily = GoogleSansFlex.regular
            )
        }

        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps
        )
    }
}

@Composable
private fun AppearancePreview(appearance: LauncherAppearance) {
    val icon = painterResource(R.drawable.bocchi)
    val scrollState = rememberScrollState()
    val titles = remember { listOf("Music", "Notes", "Camera") }

    CompositionLocalProvider(LocalLauncherAppearance provides appearance) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0x99000000)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Live preview",
                    color = Color.White.copy(alpha = .7f),
                    fontFamily = GoogleSansFlex.regular
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scrollState),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    titles.forEach { title ->
                        AppIcon(
                            modifier = Modifier.width((appearance.iconSizeDp + 16f).dp),

                            app = remember(title) {
                                App(
                                    packageName = "",
                                    activityName = title,
                                    title = title,
                                    icon = icon,
                                    cats = emptyList()
                                )
                            },

                            onClick = {}
                        )
                    }
                }
            }
        }
    }
}
