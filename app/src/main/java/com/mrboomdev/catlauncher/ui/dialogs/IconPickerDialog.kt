package com.mrboomdev.catlauncher.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.data.MaterialSymbols
import com.mrboomdev.catlauncher.data.SymbolIcon as SymbolEntry
import com.mrboomdev.catlauncher.ui.components.SymbolIcon
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex

/**
 * Picker over the bundled Material Symbols Outlined catalog, with the same
 * keyword search as fonts.google.com/icons.
 */
@Composable
fun IconPickerDialog(
    initialSymbol: Int?,
    onDismissRequest: () -> Unit,
    onPick: (Int?) -> Unit
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var catalog by remember { mutableStateOf(emptyList<SymbolEntry>()) }

    LaunchedEffect(Unit) {
        catalog = MaterialSymbols.load(context)
    }

    val results = remember(catalog, query) {
        MaterialSymbols.search(catalog, query)
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,

        title = {
            Text(
                text = stringResource(R.string.category_icon),
                fontFamily = GoogleSansFlex.regular
            )
        },

        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = {
                        Text(
                            text = stringResource(R.string.search_icons),
                            fontFamily = GoogleSansFlex.regular
                        )
                    },
                    leadingIcon = {
                        Icon(
                            modifier = Modifier.size(24.dp),
                            painter = androidx.compose.ui.res.painterResource(R.drawable.ic_search),
                            contentDescription = null
                        )
                    }
                )

                when {
                    results.isEmpty() -> Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),

                        text = stringResource(if(catalog.isEmpty()) {
                            R.string.loading_icons
                        } else {
                            R.string.no_icons_found
                        }),
                        textAlign = TextAlign.Center,
                        fontFamily = GoogleSansFlex.regular
                    )

                    else -> LazyVerticalGrid(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),

                        columns = GridCells.Adaptive(48.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(
                            items = results,
                            key = { icon -> icon.codepoint }
                        ) { icon ->
                            Surface(
                                modifier = Modifier.size(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = if(icon.codepoint == initialSymbol) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else Color.Transparent,
                                onClick = { onPick(icon.codepoint) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    SymbolIcon(
                                        codepoint = icon.codepoint,
                                        size = 24.dp
                                    )
                                }
                            }
                        }
                    }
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
        },

        dismissButton = {
            TextButton(onClick = { onPick(null) }) {
                Text(
                    text = stringResource(R.string.default_icon),
                    fontFamily = GoogleSansFlex.regular
                )
            }
        }
    )
}
