package com.mrboomdev.catlauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.data.entity.DBCat
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex

@OptIn(ExperimentalTextApi::class)
@Composable
fun CatHeader(
    modifier: Modifier = Modifier,
    cat: DBCat,
    appCount: Int,
    /** Transparent when the header sits inside a card of its own category. */
    backgroundColor: Color = Color(0x99000000),
    onSetIcon: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(backgroundColor)
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if(cat.symbol != null) {
            SymbolIcon(
                codepoint = cat.symbol,
                size = 24.dp,
                color = Color.White
            )
        } else {
            Icon(
                modifier = Modifier.size(24.dp),
                painter = painterResource(cat.icon ?: cat.defaultIcon),
                contentDescription = null,
                tint = Color.White
            )
        }

        Text(
            modifier = Modifier.weight(1f),
            text = cat.name,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,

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

        if(appCount == 0) {
            Text(
                text = "No apps",
                color = Color.White.copy(alpha = .6f),
                fontFamily = GoogleSansFlex.regular
            )
        }

        if(onSetIcon != null || onRename != null || onDelete != null) {
            Box {
                var showOptions by remember { mutableStateOf(false) }

                CompositionLocalProvider(
                    LocalContentColor provides Color.White
                ) {
                    IconButton(onClick = { showOptions = true }) {
                        Icon(
                            modifier = Modifier.size(24.dp),
                            painter = painterResource(R.drawable.ic_more_vert),
                            contentDescription = "Category options"
                        )
                    }
                }

                DropdownMenu(
                    expanded = showOptions,
                    onDismissRequest = { showOptions = false },
                    shape = RoundedCornerShape(32.dp)
                ) {
                    if(onSetIcon != null) {
                        DropdownMenuItem(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 32.dp
                            ),

                            leadingIcon = {
                                Icon(
                                    modifier = Modifier.size(24.dp),
                                    painter = painterResource(R.drawable.ic_image_outlined),
                                    contentDescription = null
                                )
                            },

                            text = {
                                Text(
                                    fontFamily = GoogleSansFlex.regular,
                                    text = "Icon"
                                )
                            },

                            onClick = {
                                showOptions = false
                                onSetIcon()
                            }
                        )
                    }

                    if(onRename != null) {
                        DropdownMenuItem(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 32.dp
                            ),

                            leadingIcon = {
                                Icon(
                                    modifier = Modifier.size(24.dp),
                                    painter = painterResource(R.drawable.ic_label_outlined),
                                    contentDescription = null
                                )
                            },

                            text = {
                                Text(
                                    fontFamily = GoogleSansFlex.regular,
                                    text = "Rename"
                                )
                            },

                            onClick = {
                                showOptions = false
                                onRename()
                            }
                        )
                    }

                    if(onDelete != null) {
                        DropdownMenuItem(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 32.dp
                            ),

                            leadingIcon = {
                                Icon(
                                    modifier = Modifier.size(24.dp),
                                    painter = painterResource(R.drawable.ic_delete_outlined),
                                    contentDescription = null
                                )
                            },

                            text = {
                                Text(
                                    fontFamily = GoogleSansFlex.regular,
                                    text = "Delete"
                                )
                            },

                            onClick = {
                                showOptions = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        } else {
            // Keep the title aligned with headers that do have a menu
            Spacer(modifier = Modifier.size(48.dp))
        }
    }
}

/**
 * System categories have no stored icon, so map them from their fixed ids.
 */
val DBCat.defaultIcon: Int
    get() = when(id) {
        DBCat.SYSTEM_ACCESSIBILITY -> R.drawable.ic_accessibility
        DBCat.SYSTEM_AUDIO -> R.drawable.ic_headphones_outlined
        DBCat.SYSTEM_GAMES -> R.drawable.ic_videogame_asset_outlined
        DBCat.SYSTEM_IMAGES -> R.drawable.ic_image_outlined
        DBCat.SYSTEM_MAPS -> R.drawable.ic_location_on_outlined
        DBCat.SYSTEM_NEWS -> R.drawable.ic_newspaper_outlined
        DBCat.SYSTEM_PRODUCTIVITY -> R.drawable.ic_checklist
        DBCat.SYSTEM_SOCIAL -> R.drawable.ic_chat_outlined
        DBCat.SYSTEM_VIDEOS -> R.drawable.ic_movie_outlined
        else -> R.drawable.ic_label_outlined
    }

@Preview(showBackground = true, backgroundColor = 0xff000000)
@Composable
private fun CatHeaderPreview() {
    CatHeader(
        modifier = Modifier.fillMaxWidth(),
        cat = DBCat(
            id = 1,
            name = "Chat"
        ),
        appCount = 15,
        onSetIcon = {},
        onRename = {},
        onDelete = {}
    )
}