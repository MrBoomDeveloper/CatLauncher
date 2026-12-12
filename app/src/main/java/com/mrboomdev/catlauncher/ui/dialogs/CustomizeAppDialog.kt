package com.mrboomdev.catlauncher.ui.dialogs

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.FileProvider
import com.dokar.chiptextfield.Chip
import com.dokar.chiptextfield.m3.OutlinedChipTextField
import com.dokar.chiptextfield.rememberChipTextFieldState
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.currentCatLauncher
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.ui.components.AppIconPainter
import com.mrboomdev.catlauncher.ui.components.rememberThemedIcon
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex
import com.mrboomdev.catlauncher.ui.theme.LocalLauncherAppearance
import com.mrboomdev.catlauncher.ui.theme.iconShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalMaterial3Api::class, ExperimentalTextApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CustomizeAppDialog(
    onDismissRequest: () -> Unit,
    app: App
) {
    val context = LocalContext.current
    val catLauncher = currentCatLauncher()
    val coroutineScope = rememberCoroutineScope()
    val selectedCatsState = rememberChipTextFieldState<Chip>()
    val newTitle = rememberTextFieldState(if(app.title != app.ogTitle) app.title else "")
    val allCats by catLauncher.cats.collectAsState()
    val appearance = LocalLauncherAppearance.current
    val iconPainter = app.icon as? AppIconPainter
    val hasMonochrome = remember(app.icon) { iconPainter?.hasMonochrome == true }
    val isThemable = remember(app.icon) { iconPainter?.themedPainter != null }
    var themedIcon by remember { mutableStateOf(app.themedIcon ?: hasMonochrome) }
    val headerIcon = rememberThemedIcon(app, useThemedIcon = themedIcon)
    val headerShape = appearance.iconShape()
    // Categories created from this dialog; their id may not have reached
    // [allCats] yet when the dialog is dismissed.
    val createdCats = remember { mutableStateMapOf<String, Int>() }
    var isLoading by remember { mutableStateOf(false) }
    var newCat by remember { mutableStateOf("") }
    var chipsInitialized by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }

    val font = remember {
        FontFamily(
            Font(
                resId = R.font.google_sans_flex,
                variationSettings = FontVariation.Settings(
                    FontVariation.width(115f),
                    FontVariation.weight(600),
                    FontVariation.opticalSizing(22.sp)
                )
            )
        )
    }

    // Chips can only be created once the categories have been loaded.
    LaunchedEffect(allCats) {
        if(chipsInitialized || allCats.isEmpty()) {
            return@LaunchedEffect
        }

        allCats.filter { it.id in app.cats }.forEach { cat ->
            selectedCatsState.addChip(Chip(cat.name))
        }

        chipsInitialized = true
    }

    fun persistAndDismiss(hidden: Boolean? = null) {
        if(finished) {
            return
        }

        finished = true

        val titleText = newTitle.text.toString().trim()
        val customTitle = titleText.takeIf { title ->
            title.isNotBlank() && title != app.ogTitle
        }

        val selectedIds = selectedCatsState.chips.mapNotNull { chip ->
            allCats.firstOrNull { it.name.equals(chip.text, ignoreCase = true) }?.id
                ?: createdCats[chip.text.lowercase()]
        }.distinct()

        // Never touch categories before they were loaded from the database
        val currentIds = app.cats.filter { it != DBCat.UNCATEGORIZED }.toSet()
        val categoriesChanged = chipsInitialized && selectedIds.toSet() != currentIds
        val titleChanged = customTitle != app.title.takeIf { app.title != app.ogTitle }

        if(!titleChanged && !categoriesChanged && hidden == null) {
            onDismissRequest()
            return
        }

        coroutineScope.launch(Dispatchers.IO) {
            try {
                catLauncher.saveAppCustomization(
                    app = app,
                    customTitle = customTitle,
                    categoryIds = if(categoriesChanged) selectedIds else null,
                    hidden = hidden
                )
            } catch(t: Throwable) {
                Log.e("CustomizeAppDialog", "Failed to save app changes", t)
            } finally {
                withContext(Dispatchers.Main) {
                    onDismissRequest()
                }
            }
        }
    }

    if(isLoading) {
        Dialog({}) {
            LoadingIndicator()
        }
    }

    ModalBottomSheet(
        onDismissRequest = { persistAndDismiss() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                modifier = Modifier
                    .size(48.dp)
                    .clip(headerShape)
                    .then(if(headerIcon.background != null) {
                        Modifier.background(headerIcon.background!!, headerShape)
                    } else Modifier),

                contentScale = ContentScale.Fit,
                painter = headerIcon.painter,
                colorFilter = headerIcon.tint,
                contentDescription = null
            )

            OutlinedTextField(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 1.dp),
                state = newTitle,
                lineLimits = TextFieldLineLimits.SingleLine,
                shape = RoundedCornerShape(8.dp),

                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Done
                ),

                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = font
                ),

                contentPadding = OutlinedTextFieldDefaults.contentPadding(
                    top = 12.dp,
                    bottom = 12.dp
                ),

                placeholder = {
                    Text(
                        style = MaterialTheme.typography.bodyMedium,
                        text = app.title,
                        fontFamily = font
                    )
                }
            )
        }

        Text(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp, bottom = 8.dp),
            text = "Categories",
            color = Color.White,

            fontFamily = remember {
                FontFamily(
                    Font(
                        resId = R.font.google_sans_flex,
                        variationSettings = FontVariation.Settings(
                            FontVariation.width(115f),
                            FontVariation.weight(600),
                            FontVariation.opticalSizing(12.sp)
                        )
                    )
                )
            }
        )

        Box {
            val matchingCats = allCats.filter { cat ->
                newCat.isNotBlank() &&
                    cat.name.contains(newCat.trim(), ignoreCase = true) &&
                    selectedCatsState.chips.none { it.text.equals(cat.name, ignoreCase = true) }
            }

            OutlinedChipTextField(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(8.dp),
                state = selectedCatsState,
                value = newCat,

                placeholder = {
                    Text(
                        text = "Add to category",
                        fontFamily = GoogleSansFlex.regular
                    )
                },

                onValueChange = {
                    newCat = it
                },

                onSubmit = { value ->
                    val name = value.trim()

                    when {
                        name.isEmpty() -> null

                        selectedCatsState.chips.any { it.text.equals(name, ignoreCase = true) } -> {
                            newCat = ""
                            null
                        }

                        else -> {
                            val existing = allCats.firstOrNull { it.name.equals(name, ignoreCase = true) }

                            if(existing == null) {
                                // A brand new custom category
                                coroutineScope.launch(Dispatchers.IO) {
                                    val id = catLauncher.createCat(name)

                                    withContext(Dispatchers.Main) {
                                        createdCats[name.lowercase()] = id
                                    }
                                }
                            }

                            newCat = ""
                            Chip(existing?.name ?: name)
                        }
                    }
                }
            )

            DropdownMenu(
                expanded = newCat.isNotBlank() && matchingCats.isNotEmpty(),

                properties = PopupProperties(
                    dismissOnBackPress = true,
                    dismissOnClickOutside = true,
                    focusable = false
                ),

                onDismissRequest = {

                }
            ) {
                matchingCats.forEach { cat ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = cat.name,
                                fontFamily = GoogleSansFlex.regular
                            )
                        },

                        onClick = {
                            newCat = ""
                            selectedCatsState.addChip(Chip(cat.name))
                        }
                    )
                }
            }
        }

        if(appearance.themedIcons && isThemable) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Themed icon",
                        fontFamily = GoogleSansFlex.regular
                    )

                    Text(
                        text = if(hasMonochrome) {
                            "Monochrome icon provided by the app"
                        } else {
                            "Use the icon in the system color"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = GoogleSansFlex.regular
                    )
                }

                Switch(
                    checked = themedIcon,
                    onCheckedChange = { value ->
                        themedIcon = value

                        coroutineScope.launch(Dispatchers.IO) {
                            catLauncher.setAppThemedIcon(app, value)
                        }
                    }
                )
            }
        }

        if(appearance.developerMode) SelectionContainer(
            modifier = Modifier
                .padding(
                    horizontal = 16.dp,
                    vertical = 8.dp
                )
        ) {
            Text(
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = GoogleSansFlex.regular,
                text = buildAnnotatedString {
                    append("Class: ")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.secondary)) {
                        append(app.packageName)
                        append("/")

                        if(app.activityName.startsWith(app.packageName)) {
                            append(app.activityName.substringAfter(app.packageName))
                        } else {
                            append(app.activityName)
                        }
                    }

                    append("\nVersion: ")
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.secondary)) {
                        append(app.version)
                    }
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val buttonFont = remember {
                FontFamily(
                    Font(
                        resId = R.font.google_sans_flex,
                        variationSettings = FontVariation.Settings(
                            FontVariation.width(115f),
                            FontVariation.weight(500),
                            FontVariation.opticalSizing(16.sp)
                        )
                    )
                )
            }

            val actions = buildList<Triple<Int, String, () -> Unit>> {
                add(Triple(
                    R.drawable.ic_settings_outlined,
                    "Settings"
                ) {
                    context.startActivity(Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", app.packageName, null)
                    ))
                })

                add(Triple(
                    R.drawable.ic_share_outlined,
                    "Share"
                ) {
                    coroutineScope.launch {
                        val intent = withContext(Dispatchers.IO) {
                            createShareIntent(context, app.packageName)
                        }

                        context.startActivity(intent)
                    }
                })

                if(app.isUninstallable) {
                    // Preinstalled apps that cannot be removed get no uninstall button
                    add(Triple(
                        R.drawable.ic_delete_outlined,
                        "Uninstall"
                    ) {
                        context.startActivity(Intent(
                            Intent.ACTION_DELETE,
                            Uri.fromParts("package", app.packageName, null)
                        ))
                    })
                }

                add(Triple(
                    R.drawable.ic_block,
                    "Hide"
                ) {
                    isLoading = true
                    persistAndDismiss(hidden = true)
                })
            }

            for(action in actions) {
                Surface(
                    modifier = Modifier.weight(1f),
                    color = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(16.dp),
                    onClick = action.third
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            modifier = Modifier.size(24.dp),
                            painter = painterResource(action.first),
                            contentDescription = null,
                        )

                        Text(
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = buttonFont,
                            text = action.second
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

private fun createShareIntent(context: Context, packageName: String): Intent {
    val pm = context.packageManager
    val appInfo = pm.getApplicationInfo(packageName, 0)
    val splits = appInfo.splitSourceDirs

    val outputFile: File
    val mimeType: String

    if(!splits.isNullOrEmpty()) {
        outputFile = File(context.cacheDir, "${packageName}.apks")
        val allPaths = listOf(appInfo.sourceDir) + splits
        zipFiles(allPaths, outputFile)
        mimeType = "application/octet-stream"
    } else {
        outputFile = File(context.cacheDir, "${packageName}.apk")
        File(appInfo.sourceDir).inputStream().use { input ->
            outputFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }

        mimeType = "application/vnd.android.package-archive"
    }

    return Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            outputFile
        ))
    }, "Share App")
}

private fun zipFiles(srcFilePaths: List<String>, destFile: File) {
    ZipOutputStream(FileOutputStream(destFile)).use { zipOut ->
        srcFilePaths.forEach { path ->
            val file = File(path)
            FileInputStream(file).use { fis ->
                zipOut.putNextEntry(ZipEntry(file.name))
                fis.copyTo(zipOut)
                zipOut.closeEntry()
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CustomizeAppDialogPreview() {
    val icon = painterResource(R.drawable.bocchi)

    val app = remember {
        App(
            packageName = "",
            activityName = "",
            title = "CatLauncher",
            icon = icon,
            cats = emptyList()
        )
    }

    CustomizeAppDialog(
        onDismissRequest = {},
        app = app
    )
}
