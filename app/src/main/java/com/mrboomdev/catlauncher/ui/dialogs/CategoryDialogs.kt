package com.mrboomdev.catlauncher.ui.dialogs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex

@Composable
fun CategoryNameDialog(
    title: String,
    initialName: String = "",
    existingNames: Set<String> = emptySet(),
    onDismissRequest: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    val trimmed = name.trim()

    val isDuplicate = existingNames.any { existing ->
        existing.equals(trimmed, ignoreCase = true) &&
            !existing.equals(initialName.trim(), ignoreCase = true)
    }

    val isValid = trimmed.isNotEmpty() && !isDuplicate

    AlertDialog(
        onDismissRequest = onDismissRequest,

        title = {
            Text(
                text = title,
                fontFamily = GoogleSansFlex.regular
            )
        },

        text = {
            Column {
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    isError = isDuplicate,
                    label = {
                        Text(
                            text = "Name",
                            fontFamily = GoogleSansFlex.regular
                        )
                    },
                    supportingText = {
                        if(isDuplicate) {
                            Text(
                                text = "A category with this name already exists",
                                fontFamily = GoogleSansFlex.regular
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Done
                    )
                )
            }
        },

        confirmButton = {
            TextButton(
                enabled = isValid,
                onClick = { onConfirm(trimmed) }
            ) {
                Text(
                    text = "Save",
                    fontFamily = GoogleSansFlex.regular
                )
            }
        },

        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(
                    text = "Cancel",
                    fontFamily = GoogleSansFlex.regular
                )
            }
        }
    )
}

@Composable
fun DeleteCategoryDialog(
    cat: DBCat,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,

        title = {
            Text(
                text = "Delete \"${cat.name}\"?",
                fontFamily = GoogleSansFlex.regular
            )
        },

        text = {
            Text(
                text = "Apps that are only in this category will become uncategorized.",
                fontFamily = GoogleSansFlex.regular
            )
        },

        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Delete",
                    fontFamily = GoogleSansFlex.regular
                )
            }
        },

        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(
                    text = "Cancel",
                    fontFamily = GoogleSansFlex.regular
                )
            }
        }
    )
}
