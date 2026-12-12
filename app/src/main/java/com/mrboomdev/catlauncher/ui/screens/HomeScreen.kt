package com.mrboomdev.catlauncher.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.provider.AlarmClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.currentCatLauncher
import com.mrboomdev.catlauncher.data.currentLauncherPreferences
import com.mrboomdev.catlauncher.data.entity.start
import com.mrboomdev.catlauncher.ui.components.DockBar
import com.mrboomdev.catlauncher.ui.theme.LocalLauncherAppearance
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*


@OptIn(ExperimentalTextApi::class)
@Composable
fun HomeScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val catLauncher = currentCatLauncher()
    val preferences = currentLauncherPreferences()
    val dockApps by catLauncher.dockApps.collectAsState()
    val appearance by preferences.appearance.collectAsState()
    // Filled right away, so the clock is never drawn empty when the home
    // screen is composed again on the way back from the drawer
    var currentTime by remember { mutableStateOf(formatCurrentTime()) }
    var currentDate by remember { mutableStateOf(formatCurrentDate()) }

    LaunchedEffect(Unit) { 
        while(true) {
            currentDate = formatCurrentDate()
            currentTime = formatCurrentTime()

            // Align the next update with the actual start of the next minute
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    
    CompositionLocalProvider(
        LocalContentColor provides Color.White,
        LocalLauncherAppearance provides appearance
    ) {
        Column(
            modifier = Modifier
                .padding(contentPadding)
                .fillMaxSize(),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(16.dp),
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_MAIN).apply { 
                            addCategory(Intent.CATEGORY_APP_CALENDAR)
                        })
                    }
                ) {
                    Text(
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.primaryFixed,
                        textAlign = TextAlign.Center,
                        text = currentDate,

                        fontFamily = remember {
                            FontFamily(
                                Font(
                                    resId = R.font.google_sans_flex,
                                    variationSettings = FontVariation.Settings(
                                        FontVariation.width(115f),
                                        FontVariation.weight(800),
                                        FontVariation.opticalSizing(16.sp)
                                    )
                                )
                            )
                        }
                    )
                }
                
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(16.dp),
                    onClick = {
                        context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS))
                    }
                ) {
                    Text(
                        fontSize = 112.sp,
                        lineHeight = 112.sp,
                        color = MaterialTheme.colorScheme.primaryFixed,
                        textAlign = TextAlign.Center,
                        text = currentTime,

                        fontFamily = remember {
                            FontFamily(
                                Font(
                                    resId = R.font.google_sans_flex,
                                    variationSettings = FontVariation.Settings(
                                        FontVariation.width(115f),
                                        FontVariation.weight(800),
                                        FontVariation.opticalSizing(112.sp)
                                    )
                                )
                            )
                        }
                    )
                }
            }

            DockBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),

                apps = dockApps,
                showLabels = appearance.dockLabels,
                onAppClick = { app -> app.start(context) },

                onReorder = { apps ->
                    preferences.setDockOrder(apps.map { app -> app.key })
                }
            )
        }
    }
}

@SuppressLint("SimpleDateFormat")
private fun formatCurrentDate(): String {
    return SimpleDateFormat("EEE, MMM d").format(Date())
}

private fun formatCurrentTime(): String {
    val calendar = Calendar.getInstance()

    fun part(value: Int) = if(value >= 10) value.toString() else "0$value"

    return part(calendar.get(Calendar.HOUR_OF_DAY)) + "\n" + part(calendar.get(Calendar.MINUTE))
}

@Preview(
    showBackground = true,
    showSystemUi = true,
    backgroundColor = 0xff000000
)
@Composable
private fun HomeScreenPreview() {
    HomeScreen(PaddingValues())
}