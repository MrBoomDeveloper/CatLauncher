package com.mrboomdev.catlauncher.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.text.format.DateFormat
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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.currentCatLauncher
import com.mrboomdev.catlauncher.data.currentLauncherPreferences
import com.mrboomdev.catlauncher.data.entity.App
import com.mrboomdev.catlauncher.data.entity.start
import com.mrboomdev.catlauncher.ui.components.DockBar
import com.mrboomdev.catlauncher.ui.dialogs.CustomizeAppDialog
import com.mrboomdev.catlauncher.ui.theme.LocalLauncherAppearance
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*


@OptIn(ExperimentalTextApi::class)
@Composable
fun HomeScreen(
    contentPadding: PaddingValues,
    /** Short screens get the dock and the search bar on the right side. */
    compact: Boolean = false
) {
    val context = LocalContext.current
    val catLauncher = currentCatLauncher()
    val preferences = currentLauncherPreferences()
    val dockApps by catLauncher.dockApps.collectAsState()
    val appearance by preferences.appearance.collectAsState()
    // Filled right away, so the clock is never drawn empty when the home
    // screen is composed again on the way back from the drawer
    var currentTime by remember { mutableStateOf(formatCurrentTime()) }
    var currentDate by remember { mutableStateOf(formatCurrentDate(appearance.fullDate)) }
    var selectedApp by remember { mutableStateOf<App?>(null) }

    LaunchedEffect(Unit) {
        while(true) {
            currentDate = formatCurrentDate(appearance.fullDate)
            currentTime = formatCurrentTime()

            // Align the next update with the actual start of the next minute
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }

    // The date style can be switched while the clock is on screen, so the
    // label is refreshed without waiting for the next minute tick.
    LaunchedEffect(appearance.fullDate) {
        currentDate = formatCurrentDate(appearance.fullDate)
    }

    selectedApp?.let { app ->
        CustomizeAppDialog(
            onDismissRequest = { selectedApp = null },
            app = app
        )
    }

    val dockReorder: (List<App>) -> Unit = { apps ->
        preferences.setDockOrder(apps.map { app -> app.key })
    }

    CompositionLocalProvider(
        LocalContentColor provides Color.White,
        LocalLauncherAppearance provides appearance
    ) {
        if(compact) {
            // Not enough height for a bottom dock: the apps become a rail on
            // the right, next to the clock.
            Row(
                modifier = Modifier
                    .padding(contentPadding)
                    // Room for the vertical search bar on the right edge
                    .padding(end = 56.dp)
                    .fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 16.dp),

                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DateBadge(date = currentDate)

                    ClockText(
                        time = currentTime,
                        fontSize = 88.sp
                    )
                }

                DockBar(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width((appearance.iconSizeDp + 16f).dp)
                        .padding(vertical = 8.dp),

                    vertical = true,
                    apps = dockApps,
                    showLabels = appearance.dockLabels,
                    onAppClick = { app -> app.start(context) },
                    onAppLongClick = { app -> selectedApp = app },
                    onAppLongClickCancel = { selectedApp = null },
                    onReorder = dockReorder
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .padding(contentPadding)
                    .fillMaxSize(),

                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DateBadge(date = currentDate)

                ClockText(
                    time = currentTime,
                    fontSize = 112.sp
                )

                DockBar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),

                    apps = dockApps,
                    showLabels = appearance.dockLabels,
                    onAppClick = { app -> app.start(context) },
                    onAppLongClick = { app -> selectedApp = app },
                    onAppLongClickCancel = { selectedApp = null },
                    onReorder = dockReorder
                )
            }
        }
    }
}

/** Date that opens the calendar. */
@OptIn(ExperimentalTextApi::class)
@Composable
private fun DateBadge(date: String) {
    val context = LocalContext.current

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
            text = date,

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
}

/** Clock that opens the alarms. */
@OptIn(ExperimentalTextApi::class)
@Composable
private fun ClockText(
    time: String,
    fontSize: TextUnit
) {
    val context = LocalContext.current

    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(16.dp),
        onClick = { context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
    ) {
        Text(
            fontSize = fontSize,
            lineHeight = fontSize,
            color = MaterialTheme.colorScheme.primaryFixed,
            textAlign = TextAlign.Center,
            text = time,

            fontFamily = remember(fontSize) {
                FontFamily(
                    Font(
                        resId = R.font.google_sans_flex,
                        variationSettings = FontVariation.Settings(
                            FontVariation.width(115f),
                            FontVariation.weight(800),
                            FontVariation.opticalSizing(fontSize)
                        )
                    )
                )
            }
        )
    }
}

@SuppressLint("SimpleDateFormat")
private fun formatCurrentDate(full: Boolean = false): String {
    val locale = Locale.getDefault()

    if(!full) {
        return SimpleDateFormat("EEE, MMM d", locale).format(Date())
    }

    // Let the locale decide where the weekday and the month go, then make the
    // first letter upper case like a standalone date line.
    val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd")
    val formatted = SimpleDateFormat(pattern, locale).format(Date())

    return formatted.replaceFirstChar { character ->
        if(character.isLowerCase()) character.titlecase(locale) else character.toString()
    }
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

@Preview(
    widthDp = 640,
    heightDp = 360,
    showBackground = true,
    showSystemUi = true,
    backgroundColor = 0xff000000
)
@Composable
private fun CompactHomeScreenPreview() {
    HomeScreen(
        contentPadding = PaddingValues(),
        compact = true
    )
}
