package com.mrboomdev.catlauncher.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.currentCatLauncher
import com.mrboomdev.catlauncher.data.LauncherAppearance
import com.mrboomdev.catlauncher.data.LauncherPreferences
import com.mrboomdev.catlauncher.data.currentLauncherPreferences
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.data.AppLocale
import com.mrboomdev.catlauncher.data.Backup
import com.mrboomdev.catlauncher.data.IconPack
import com.mrboomdev.catlauncher.ui.components.AppIcon
import com.mrboomdev.catlauncher.ui.components.SymbolIcon
import com.mrboomdev.catlauncher.ui.components.defaultIcon
import com.mrboomdev.catlauncher.ui.dialogs.CategoryNameDialog
import com.mrboomdev.catlauncher.ui.dialogs.DeleteCategoryDialog
import com.mrboomdev.catlauncher.ui.dialogs.IconPickerDialog
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex
import com.mrboomdev.catlauncher.ui.theme.LocalLauncherAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    listState: LazyListState = rememberLazyListState(),
    onBack: () -> Unit,
    onOpenHiddenApps: () -> Unit,
    onOpenCategoriesOrder: () -> Unit,
    onOpenWeather: () -> Unit
) {
    val context = LocalContext.current
    val catLauncher = currentCatLauncher()
    val preferences = currentLauncherPreferences()
    val cats by catLauncher.orderedCats.collectAsState()
    val hiddenApps by catLauncher.hiddenApps.collectAsState()
    val apps by catLauncher.customApps.collectAsState()
    val appearance by preferences.appearance.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    val createBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if(uri == null) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val created = runCatching {
                withContext(Dispatchers.IO) {
                    Backup.write(context, preferences, catLauncher, uri)
                }
            }.isSuccess

            Toast.makeText(
                context,
                if(created) R.string.backup_created else R.string.backup_failed,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if(uri == null) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val restored = runCatching {
                withContext(Dispatchers.IO) {
                    Backup.restore(context, preferences, catLauncher, uri)
                }
            }.isSuccess

            Toast.makeText(
                context,
                if(restored) R.string.backup_restored else R.string.backup_failed,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val customCats = remember(cats) {
        cats.filter { it.id > 0 }
    }

    val usedNames = remember(cats) {
        cats.mapTo(HashSet()) { it.name }
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var catToRename by remember { mutableStateOf<DBCat?>(null) }
    var catToDelete by remember { mutableStateOf<DBCat?>(null) }
    var catToSetIcon by remember { mutableStateOf<DBCat?>(null) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showIconPackDialog by remember { mutableStateOf(false) }

    val iconPack by preferences.iconPack.collectAsState()
    val languageTag = remember(context) { AppLocale.readTag(context) }
    var iconPackLabel by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(iconPack) {
        iconPackLabel = withContext(Dispatchers.IO) {
            iconPack?.let { packageName ->
                catLauncher.iconPacks.getPack(packageName)?.label
            }
        }
    }

    if(showAddDialog) {
        CategoryNameDialog(
            title = stringResource(R.string.new_category),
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

    if(showLanguageDialog) {
        LanguageDialog(
            current = languageTag,
            onDismissRequest = { showLanguageDialog = false },

            onPick = { tag ->
                showLanguageDialog = false
                AppLocale.apply(context, tag)

                // Android 13+ recreates the activity on its own, older versions
                // need a nudge to pick the wrapped context up again.
                (context as? Activity)?.recreate()
            }
        )
    }

    if(showIconPackDialog) {
        IconPackDialog(
            current = iconPack,
            onDismissRequest = { showIconPackDialog = false },

            onPick = { packageName ->
                showIconPackDialog = false
                preferences.setIconPack(packageName)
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

    catToRename?.let { cat ->
        CategoryNameDialog(
            title = stringResource(R.string.rename_category),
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
                    title = stringResource(R.string.settings),
                    onBack = onBack
                )
            }
        ) { contentPadding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,

                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 24.dp
                ),

                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "appearance_section") {
                    SectionLabel(stringResource(R.string.settings_appearance))
                }

                item(key = "appearance_controls") {
                    AppearanceControls(
                        appearance = appearance,
                        preferences = preferences
                    )
                }

                item(key = "appearance_preview") {
                    AppearancePreview(
                        appearance = appearance,
                        apps = apps
                    )
                }

                item(key = "apps_section") {
                    SectionLabel(stringResource(R.string.settings_apps))
                }

                item(key = "hidden_apps") {
                    SettingsRow(
                        icon = R.drawable.ic_block,
                        title = stringResource(R.string.hidden_apps),
                        subtitle = when(hiddenApps.size) {
                            0 -> stringResource(R.string.hidden_apps_none)
                            1 -> stringResource(R.string.hidden_apps_one)
                            else -> stringResource(R.string.hidden_apps_many, hiddenApps.size)
                        },
                        onClick = onOpenHiddenApps
                    )
                }

                item(key = "default_launcher") {
                    SettingsRow(
                        icon = R.drawable.ic_settings_outlined,
                        title = stringResource(R.string.default_launcher),
                        subtitle = stringResource(R.string.default_launcher_summary),
                        onClick = { openHomeSettings(context) }
                    )
                }

                item(key = "weather") {
                    SettingsRow(
                        icon = R.drawable.ic_cloud,
                        title = stringResource(R.string.weather),
                        subtitle = stringResource(R.string.weather_summary),
                        onClick = onOpenWeather
                    )
                }

                item(key = "icon_pack") {
                    SettingsRow(
                        icon = R.drawable.ic_image_outlined,
                        title = stringResource(R.string.icon_pack),
                        subtitle = iconPackLabel ?: stringResource(R.string.icon_pack_none),
                        onClick = { showIconPackDialog = true }
                    )
                }

                item(key = "language") {
                    SettingsRow(
                        icon = R.drawable.ic_translate,
                        title = stringResource(R.string.language),
                        subtitle = languageLabel(languageTag),
                        onClick = { showLanguageDialog = true }
                    )
                }

                item(key = "developer_section") {
                    SectionLabel(stringResource(R.string.settings_developer))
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
                                title = stringResource(R.string.developer_mode),
                                checked = appearance.developerMode,
                                onCheckedChange = preferences::setDeveloperMode
                            )
                        }
                    }
                }

                item(key = "categories_section") {
                    SectionLabel(stringResource(R.string.settings_categories))
                }

                item(key = "categories_order") {
                    SettingsRow(
                        icon = R.drawable.ic_reorder,
                        title = stringResource(R.string.categories_order),
                        subtitle = stringResource(R.string.categories_order_summary),
                        onClick = onOpenCategoriesOrder
                    )
                }

                items(customCats, key = { cat -> "cat:${cat.id}" }) { cat ->
                    SettingsRow(
                        icon = cat.icon ?: R.drawable.ic_label_outlined,
                        title = cat.name,
                        subtitle = stringResource(R.string.custom_category),

                        // The icon of the category opens the icon picker, the
                        // actions stay at the end of the row.
                        leading = {
                            CategoryIconButton(
                                cat = cat,
                                onClick = { catToSetIcon = cat }
                            )
                        },

                        actions = {
                            IconButton(onClick = { catToRename = cat }) {
                                Icon(
                                    modifier = Modifier.size(24.dp),
                                    painter = painterResource(R.drawable.ic_label_outlined),
                                    contentDescription = stringResource(
                                        R.string.rename_category_action,
                                        cat.name
                                    )
                                )
                            }

                            IconButton(onClick = { catToDelete = cat }) {
                                Icon(
                                    modifier = Modifier.size(24.dp),
                                    painter = painterResource(R.drawable.ic_delete_outlined),
                                    contentDescription = stringResource(
                                        R.string.delete_category_action,
                                        cat.name
                                    )
                                )
                            }
                        }
                    )
                }

                if(customCats.isEmpty()) {
                    item(key = "no_categories") {
                        Text(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            text = stringResource(R.string.no_custom_categories),
                            color = Color.White.copy(alpha = .7f),
                            fontFamily = GoogleSansFlex.regular
                        )
                    }
                }

                item(key = "add_category") {
                    SettingsRow(
                        icon = R.drawable.ic_add,
                        title = stringResource(R.string.new_category),
                        onClick = { showAddDialog = true }
                    )
                }

                item(key = "backup_section") {
                    SectionLabel(stringResource(R.string.settings_backup))
                }

                item(key = "create_backup") {
                    SettingsRow(
                        icon = R.drawable.ic_backup,
                        title = stringResource(R.string.create_backup),
                        subtitle = stringResource(R.string.create_backup_summary),
                        onClick = { createBackupLauncher.launch("catlauncher-backup.json") }
                    )
                }

                item(key = "restore_backup") {
                    SettingsRow(
                        icon = R.drawable.ic_restore,
                        title = stringResource(R.string.restore_backup),
                        subtitle = stringResource(R.string.restore_backup_summary),
                        onClick = {
                            restoreBackupLauncher.launch(arrayOf(
                                "application/json",
                                "text/plain",
                                "application/octet-stream"
                            ))
                        }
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
                    title = stringResource(R.string.hidden_apps),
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
                        text = stringResource(R.string.hidden_apps_none),
                        color = Color.White,
                        fontFamily = GoogleSansFlex.regular
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = stringResource(R.string.hidden_apps_empty_hint),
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
                    text = stringResource(R.string.unhide),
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
    leading: (@Composable () -> Unit)? = null,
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
            if(leading != null) {
                leading()
            } else {
                Icon(
                    modifier = Modifier.size(24.dp),
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = Color.White
                )
            }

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
                title = stringResource(R.string.font_size),
                valueText = "${(appearance.fontScale * 100).roundToInt()}%",
                value = appearance.fontScale,
                valueRange = LauncherPreferences.MIN_FONT_SCALE..LauncherPreferences.MAX_FONT_SCALE,
                steps = 6,
                onValueChange = preferences::setFontScale
            )

            SliderRow(
                title = stringResource(R.string.icon_size),
                valueText = "${appearance.iconSizeDp.roundToInt()} dp",
                value = appearance.iconSizeDp,
                valueRange = LauncherPreferences.MIN_ICON_SIZE..LauncherPreferences.MAX_ICON_SIZE,
                steps = 6,
                onValueChange = preferences::setIconSize
            )

            SliderRow(
                title = stringResource(R.string.icon_shape),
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
                    text = stringResource(R.string.circle),
                    color = Color.White.copy(alpha = .7f),
                    fontFamily = GoogleSansFlex.regular
                )

                Text(
                    text = stringResource(R.string.square),
                    color = Color.White.copy(alpha = .7f),
                    fontFamily = GoogleSansFlex.regular
                )
            }

            SwitchRow(
                title = stringResource(R.string.dock_labels),
                checked = appearance.dockLabels,
                onCheckedChange = preferences::setDockLabels
            )

            SwitchRow(
                title = stringResource(R.string.full_date),
                checked = appearance.fullDate,
                onCheckedChange = preferences::setFullDate
            )

            SwitchRow(
                title = stringResource(R.string.snow),
                checked = appearance.snowEnabled,
                onCheckedChange = preferences::setSnowEnabled
            )

            SwitchRow(
                title = stringResource(R.string.themed_icons),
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
private fun AppearancePreview(
    appearance: LauncherAppearance,
    apps: List<App>
) {
    val context = LocalContext.current
    val shuffledApps = remember(apps) { apps.shuffled() }
    val fallbackIcon = painterResource(R.drawable.bocchi)
    val cellWidth = (appearance.iconSizeDp + 16f).dp

    CompositionLocalProvider(LocalLauncherAppearance provides appearance) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = Color(0x99000000)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                // Same row math as the app drawer, but against the width this
                // card really has. The screen width is wider than the card by
                // the settings paddings, so it used to fit one icon too many.
                val columns = drawerColumns(maxWidth, appearance.iconSizeDp)
                val previewApps = remember(shuffledApps, columns) {
                    shuffledApps.take(columns)
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        modifier = Modifier.padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = 16.dp
                        ),
                        text = stringResource(R.string.live_preview),
                        color = Color.White.copy(alpha = .7f),
                        fontFamily = GoogleSansFlex.regular
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // The drawer row has 4 dp on each side and no extra
                    // horizontal padding around the icons.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if(previewApps.isEmpty()) {
                            // Before the app list is loaded there is nothing real
                            // to show, so the launcher itself stands in.
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                AppIcon(
                                    modifier = Modifier.width(cellWidth),
                                    app = remember(fallbackIcon, context) {
                                        App(
                                            packageName = context.packageName,
                                            activityName = "",
                                            title = "CatLauncher",
                                            icon = fallbackIcon,
                                            cats = emptyList()
                                        )
                                    },
                                    onClick = {}
                                )
                            }
                        } else {
                            previewApps.forEach { app ->
                                // Every cell gets the same share of the row,
                                // exactly like a line of the app drawer.
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    AppIcon(
                                        modifier = Modifier.width(cellWidth),
                                        app = app,
                                        onClick = {}
                                    )
                                }
                            }
                        }

                        // Keep the last row aligned exactly like the drawer
                        repeat((columns - previewApps.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}