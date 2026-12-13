package com.mrboomdev.catlauncher.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.currentCatLauncher
import com.mrboomdev.catlauncher.data.AppLocale
import com.mrboomdev.catlauncher.data.IconPack
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.ui.components.SymbolIcon
import com.mrboomdev.catlauncher.ui.components.defaultIcon
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Language picker of the launcher itself, like the per-app language screen of
 * Android 13. The empty tag follows the system language.
 */
@Composable
fun LanguageDialog(
    current: String,
    onDismissRequest: () -> Unit,
    onPick: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,

        title = {
            Text(
                text = stringResource(R.string.language),
                fontFamily = GoogleSansFlex.regular
            )
        },

        text = {
            Column {
                AppLocale.SUPPORTED.forEach { tag ->
                    RadioRow(
                        label = if(tag.isEmpty()) {
                            stringResource(R.string.language_system)
                        } else {
                            Locale.forLanguageTag(tag)
                                .getDisplayName(Locale.forLanguageTag(tag))
                        },

                        selected = current == tag,
                        onClick = { onPick(tag) }
                    )
                }
            }
        },

        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(
                    text = stringResource(R.string.close),
                    fontFamily = GoogleSansFlex.regular
                )
            }
        }
    )
}

/** Picks the icon pack applied to the whole app drawer. */
@Composable
fun IconPackDialog(
    current: String?,
    onDismissRequest: () -> Unit,
    onPick: (String?) -> Unit
) {
    val catLauncher = currentCatLauncher()
    var packs by remember { mutableStateOf<List<IconPack>?>(null) }

    LaunchedEffect(Unit) {
        packs = withContext(Dispatchers.IO) {
            catLauncher.iconPacks.packs()
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,

        title = {
            Text(
                text = stringResource(R.string.icon_packs),
                fontFamily = GoogleSansFlex.regular
            )
        },

        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                RadioRow(
                    label = stringResource(R.string.icon_pack_none),
                    subtitle = stringResource(R.string.icon_pack_none_summary),
                    selected = current == null,
                    onClick = { onPick(null) }
                )

                packs?.forEach { pack ->
                    RadioRow(
                        label = pack.label,
                        subtitle = stringResource(R.string.icon_count, pack.icons.size),
                        selected = current == pack.packageName,
                        onClick = { onPick(pack.packageName) }
                    )
                }

                when {
                    packs == null -> Text(
                        modifier = Modifier.padding(vertical = 8.dp),
                        text = stringResource(R.string.app_icons_loading),
                        fontFamily = GoogleSansFlex.regular
                    )

                    packs?.isEmpty() == true -> Text(
                        modifier = Modifier.padding(vertical = 8.dp),
                        text = stringResource(R.string.icon_packs_none_found),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = GoogleSansFlex.regular
                    )
                }
            }
        },

        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(
                    text = stringResource(R.string.close),
                    fontFamily = GoogleSansFlex.regular
                )
            }
        }
    )
}

/** One radio entry of the pickers above. */
@Composable
fun RadioRow(
    label: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),

        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick
        )

        Column {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = GoogleSansFlex.regular
            )

            if(subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = GoogleSansFlex.regular
                )
            }
        }
    }
}

/**
 * Leading icon of a category row: the icon the user picked, or the default
 * one. Clicking it opens the icon picker.
 */
@Composable
fun CategoryIconButton(
    cat: DBCat,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.size(40.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            if(cat.symbol != null) {
                SymbolIcon(
                    codepoint = cat.symbol,
                    size = 24.dp
                )
            } else {
                Icon(
                    modifier = Modifier.size(24.dp),
                    painter = painterResource(cat.icon ?: cat.defaultIcon),
                    contentDescription = stringResource(R.string.category_icon),
                    tint = Color.White
                )
            }
        }
    }
}

/** Name of the language currently applied to the launcher. */
@Composable
fun languageLabel(tag: String): String {
    return if(tag.isEmpty()) {
        stringResource(R.string.language_system)
    } else Locale.forLanguageTag(tag).getDisplayName(Locale.forLanguageTag(tag))
}
