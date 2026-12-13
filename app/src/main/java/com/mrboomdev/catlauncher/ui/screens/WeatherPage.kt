package com.mrboomdev.catlauncher.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mrboomdev.catlauncher.R
import com.mrboomdev.catlauncher.data.currentLauncherPreferences
import com.mrboomdev.catlauncher.data.weather.DeviceLocation
import com.mrboomdev.catlauncher.data.weather.WeatherCodes
import com.mrboomdev.catlauncher.data.weather.WeatherForecast
import com.mrboomdev.catlauncher.data.weather.WeatherHour
import com.mrboomdev.catlauncher.data.weather.WeatherPlace
import com.mrboomdev.catlauncher.data.weather.WeatherProvider
import com.mrboomdev.catlauncher.data.weather.WeatherStore
import com.mrboomdev.catlauncher.ui.components.SymbolIcon
import com.mrboomdev.catlauncher.ui.theme.GoogleSansFlex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// Icon codepoints from the bundled Material Symbols catalog.
private const val ICON_SCHEDULE = 59573
private const val ICON_CALENDAR = 60364

private val DayBackground = listOf(
    Color(0xE6264E86),
    Color(0xE62C5B94),
    Color(0xF20B1524)
)

private val NightBackground = listOf(
    Color(0xF20A1226),
    Color(0xE6122440),
    Color(0xF2050912)
)

private val CardColor = Color(0xE60B131A)

/**
 * Weather page, placed to the left of the clock.
 *
 * It is a page of the home pager, not a separate screen: the provider, the
 * location and the whole forecast live here, and the clock stays one swipe
 * away. The location is resolved from the device only, never from the network
 * address, so a VPN cannot move the weather to another country.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherPage(
    contentPadding: PaddingValues,
    compact: Boolean = false,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val preferences = currentLauncherPreferences()
    val settings by preferences.weather.collectAsState()
    val forecast by WeatherStore.forecast.collectAsState()
    val isLoading by WeatherStore.isLoading.collectAsState()
    val error by WeatherStore.error.collectAsState()
    val lastUpdated by WeatherStore.lastUpdated.collectAsState()
    val locationUnavailable by WeatherStore.locationUnavailable.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var showProviders by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<WeatherPlace>?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var providerKeyRequest by remember { mutableStateOf<WeatherProvider?>(null) }
    var providerKeyInput by remember { mutableStateOf("") }
    var providerKeyError by remember { mutableStateOf<Int?>(null) }
    var isCheckingProvider by remember { mutableStateOf(false) }

    fun refresh() {
        coroutineScope.launch {
            WeatherStore.refresh(
                context = context,
                settings = preferences.weather.value,
                force = true
            ) { place ->
                preferences.setWeatherDetectedLocation(
                    latitude = place.latitude,
                    longitude = place.longitude,
                    name = place.name.ifBlank { place.fullName }
                )
            }
        }
    }

    // Keeps the page current while it is open. The same interval is shown at
    // the bottom of the page as the update cadence.
    LaunchedEffect(Unit) {
        while(true) {
            WeatherStore.refresh(context, preferences.weather.value) { place ->
                preferences.setWeatherDetectedLocation(
                    latitude = place.latitude,
                    longitude = place.longitude,
                    name = place.name.ifBlank { place.fullName }
                )
            }

            delay(WeatherStore.REFRESH_INTERVAL_MS)
        }
    }

    fun selectPlace(place: WeatherPlace) {
        preferences.setWeatherLocation(
            latitude = place.latitude,
            longitude = place.longitude,
            name = place.fullName
        )

        query = ""
        results = null
        searchOpen = false
        refresh()
    }

    fun closeSearch() {
        query = ""
        results = null
        searchOpen = false
    }

    suspend fun searchCity() {
        val text = query.trim()

        if(text.isEmpty()) {
            return
        }

        isSearching = true
        results = withContext(Dispatchers.IO) { WeatherStore.searchPlaces(text) }
        isSearching = false
    }

    // Suggestions follow the typed text instead of waiting for the keyboard's
    // search action. The delay keeps one request per pause, not per key.
    LaunchedEffect(query) {
        val text = query.trim()

        if(text.isEmpty()) {
            results = null
            isSearching = false
            return@LaunchedEffect
        }

        delay(300)
        searchCity()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_FINE_LOCATION] == true

        if(granted) {
            refresh()
        }
    }

    val locationSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refresh()
    }

    val isDay = forecast?.current?.isDay ?: true
    val city = forecast?.place?.fullName?.takeIf { it.isNotBlank() }
        ?: settings.locationName
        ?: stringResource(R.string.weather_title)

    // Clearing a picked city is what returns the page to the device location.
    // While a query is typed the same button clears the text.
    val clearCityIcon: (@Composable () -> Unit)? =
        if(!settings.automatic || query.isNotEmpty()) {
            {
                IconButton(onClick = {
                    // While a query is typed the button clears the text;
                    // only an empty field resets a picked city to the device.
                    if(query.isNotEmpty()) {
                        query = ""
                        results = null
                    } else if(!settings.automatic) {
                        searchOpen = false
                        preferences.setWeatherAutomatic(true)
                        refresh()
                    }
                }) {
                    SymbolIcon(
                        codepoint = 58829,
                        size = 24.dp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(if(isDay) DayBackground else NightBackground))
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),

            // The Scaffold padding already carries the system bars, including
            // the side insets of a cutout; the page adds its own margin on top.
            contentPadding = PaddingValues(
                start = contentPadding.calculateLeftPadding(layoutDirection) + 16.dp,
                end = contentPadding.calculateRightPadding(layoutDirection) +
                    if(compact) 72.dp else 16.dp,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            ),

            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                WeatherHeader(
                    city = city,
                    onBack = onBack
                )
            }

            forecast?.let { current ->
                item(key = "current") {
                    CurrentWeatherCard(current)
                }

                if(current.hours.isNotEmpty()) {
                    item(key = "hourly") {
                        HourlyWeatherCard(current)
                    }
                }

                if(current.days.isNotEmpty()) {
                    item(key = "daily") {
                        DailyWeatherCard(current)
                    }
                }
            }

            if(isLoading && forecast == null) {
                item(key = "loading") {
                    WeatherCard {
                        Text(
                            text = stringResource(R.string.weather_loading),
                            fontFamily = GoogleSansFlex.regular
                        )
                    }
                }
            }

            error?.let { message ->
                if(forecast == null && !locationUnavailable) item(key = "error") {
                    WeatherCard {
                        Text(
                            text = stringResource(R.string.weather_error),
                            fontFamily = GoogleSansFlex.regular
                        )

                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = .7f),
                            fontFamily = GoogleSansFlex.regular
                        )
                    }
                }
            }

            item(key = "settings_label") {
                Text(
                    modifier = Modifier.padding(start = 8.dp, top = 8.dp),
                    text = stringResource(R.string.weather_summary),
                    color = Color.White.copy(alpha = .65f),
                    fontFamily = GoogleSansFlex.regular
                )
            }

            if(settings.provider.requiresKey) {
                item(key = "provider_key") {
                    WeatherCard {
                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            singleLine = true,

                            label = {
                                Text(
                                    text = stringResource(R.string.weather_api_key),
                                    fontFamily = GoogleSansFlex.regular
                                )
                            },

                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Done
                            ),

                            keyboardActions = KeyboardActions(
                                onDone = {
                                    preferences.setWeatherApiKey(apiKey)
                                    refresh()
                                }
                            )
                        )

                        settings.provider.keyUrl?.let { url ->
                            TextButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }) {
                                Text(
                                    text = stringResource(R.string.weather_get_key),
                                    fontFamily = GoogleSansFlex.regular
                                )
                            }
                        }
                    }
                }
            }

            item(key = "location") {
                WeatherCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            modifier = Modifier.weight(1f),
                            text = settings.locationName
                                ?: stringResource(R.string.weather_current_location),
                            fontFamily = GoogleSansFlex.regular,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        TextButton(onClick = { showProviders = true }) {
                            Text(
                                text = settings.provider.label,
                                fontFamily = GoogleSansFlex.regular
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { searchOpen = true },

                        shape = RoundedCornerShape(28.dp),
                        color = Color.White.copy(alpha = .12f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),

                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                modifier = Modifier.size(24.dp),
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = .7f)
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            Text(
                                modifier = Modifier.weight(1f),
                                text = settings.locationName
                                    ?: stringResource(R.string.weather_search_city),
                                color = Color.White.copy(
                                    alpha = if(settings.automatic) .7f else 1f
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = GoogleSansFlex.regular
                            )

                            clearCityIcon?.invoke()
                        }
                    }
                }
            }

            item(key = "updated") {
                val updatedAt = lastUpdated?.let { timestamp ->
                    DateFormat.getTimeFormat(context).format(Date(timestamp))
                }

                Text(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 8.dp),

                    text = listOfNotNull(
                        updatedAt?.let {
                            stringResource(R.string.weather_updated_at, it)
                        },
                        stringResource(
                            R.string.weather_update_interval,
                            (WeatherStore.REFRESH_INTERVAL_MS / 60_000L).toInt()
                        )
                    ).joinToString(" · "),

                    color = Color.White.copy(alpha = .6f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    fontFamily = GoogleSansFlex.regular
                )
            }

            // The failure notice goes last: the forecast and the location card
            // stay first, the banner only explains why the place is missing.
            if(locationUnavailable && settings.automatic) {
                item(key = "location_unavailable") {
                    val hasPermission = DeviceLocation.hasPermission(context)
                    val isLocationEnabled = DeviceLocation.isLocationEnabled(context)

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.weather_location_unavailable),
                                fontFamily = GoogleSansFlex.regular
                            )

                            TextButton(
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                ),

                                onClick = {
                                    // Re-read the state on click: it may have
                                    // changed while this banner stayed composed.
                                    when {
                                        !DeviceLocation.hasPermission(context) -> {
                                            locationPermissionLauncher.launch(arrayOf(
                                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                                Manifest.permission.ACCESS_FINE_LOCATION
                                            ))
                                        }

                                        !DeviceLocation.isLocationEnabled(context) -> {
                                            locationSettingsLauncher.launch(
                                                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                            )
                                        }

                                        else -> refresh()
                                    }
                                }
                            ) {
                                Text(
                                    text = stringResource(
                                        when {
                                            !hasPermission -> R.string.weather_allow_location
                                            !isLocationEnabled -> R.string.weather_enable_location
                                            else -> R.string.weather_retry
                                        }
                                    ),

                                    fontFamily = GoogleSansFlex.regular
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // City search is a full-screen surface: the results need the whole
    // window, not a few rows squeezed into the location card. The field and
    // the list are laid out by hand, because the flexible Material search bar
    // reserves the whole height for its input and pushes the results behind
    // the keyboard.
    if(searchOpen) {
        Dialog(
            onDismissRequest = ::closeSearch,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            val searchFocusRequester = remember { FocusRequester() }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface
            ) {
                // safeDrawing already contains the keyboard inset, so the
                // results stay above the keyboard while it is open.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),

                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = ::closeSearch) {
                            Icon(
                                modifier = Modifier.size(24.dp),
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = stringResource(R.string.close)
                            )
                        }

                        TextField(
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(searchFocusRequester),

                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            shape = RoundedCornerShape(28.dp),

                            placeholder = {
                                Text(
                                    text = stringResource(R.string.weather_search_city),
                                    fontFamily = GoogleSansFlex.regular
                                )
                            },

                            trailingIcon = clearCityIcon,

                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Search
                            ),

                            keyboardActions = KeyboardActions(
                                onSearch = { coroutineScope.launch { searchCity() } }
                            ),

                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            )
                        )
                    }

                    if(isSearching) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    results?.let { places ->
                        if(places.isEmpty()) {
                            Text(
                                modifier = Modifier.padding(
                                    horizontal = 16.dp,
                                    vertical = 12.dp
                                ),
                                text = stringResource(R.string.weather_city_not_found),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontFamily = GoogleSansFlex.regular
                            )
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(
                                    items = places,
                                    key = { place -> "${place.latitude},${place.longitude}" }
                                ) { place ->
                                    Text(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectPlace(place) }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),

                                        text = place.fullName,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontFamily = GoogleSansFlex.regular
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // The keyboard and the caret are ready as soon as the surface is.
            LaunchedEffect(Unit) {
                searchFocusRequester.requestFocus()
            }
        }
    }

    if(showProviders) {
        val keyProvider = providerKeyRequest

        AlertDialog(
            onDismissRequest = {
                showProviders = false
                providerKeyRequest = null
                providerKeyError = null
                providerKeyInput = ""
            },

            title = {
                Text(
                    text = stringResource(
                        if(keyProvider != null) R.string.weather_api_key
                        else R.string.weather_provider
                    ),

                    fontFamily = GoogleSansFlex.regular
                )
            },

            text = {
                if(keyProvider == null) {
                    Column {
                        WeatherProvider.entries.forEach { provider ->
                            RadioRow(
                                label = provider.label,

                                subtitle = if(provider.requiresKey) {
                                    stringResource(R.string.weather_requires_key)
                                } else null,

                                selected = settings.provider == provider,

                                onClick = {
                                    if(provider.requiresKey) {
                                        providerKeyRequest = provider
                                        providerKeyInput = if(provider == settings.provider) {
                                            settings.apiKey
                                        } else ""
                                        providerKeyError = null
                                    } else {
                                        showProviders = false
                                        preferences.setWeatherProvider(provider)
                                        refresh()
                                    }
                                }
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.weather_api_key_for, keyProvider.label),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = GoogleSansFlex.regular
                        )

                        OutlinedTextField(
                            modifier = Modifier.fillMaxWidth(),
                            value = providerKeyInput,
                            onValueChange = { providerKeyInput = it },
                            singleLine = true,
                            isError = providerKeyError != null,

                            label = {
                                Text(
                                    text = stringResource(R.string.weather_api_key),
                                    fontFamily = GoogleSansFlex.regular
                                )
                            }
                        )

                        providerKeyError?.let { message ->
                            Text(
                                text = stringResource(message),
                                color = MaterialTheme.colorScheme.error,
                                fontFamily = GoogleSansFlex.regular
                            )
                        }

                        if(isCheckingProvider) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },

            confirmButton = {
                if(keyProvider == null) {
                    TextButton(onClick = { showProviders = false }) {
                        Text(
                            text = stringResource(R.string.close),
                            fontFamily = GoogleSansFlex.regular
                        )
                    }
                } else {
                    TextButton(
                        enabled = !isCheckingProvider,
                        onClick = {
                            val key = providerKeyInput.trim()

                            if(key.isEmpty()) {
                                providerKeyError = R.string.weather_key_missing
                                return@TextButton
                            }

                            coroutineScope.launch {
                                isCheckingProvider = true
                                providerKeyError = null

                                val valid = WeatherStore.validateProvider(keyProvider, key)
                                isCheckingProvider = false

                                // The dialog may have been dismissed while the
                                // key was being checked; do not switch then.
                                if(valid && showProviders && providerKeyRequest == keyProvider) {
                                    preferences.setWeatherProvider(keyProvider)
                                    preferences.setWeatherApiKey(key)
                                    showProviders = false
                                    providerKeyRequest = null
                                    refresh()
                                } else {
                                    providerKeyError = R.string.weather_key_invalid
                                }
                            }
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.save),
                            fontFamily = GoogleSansFlex.regular
                        )
                    }
                }
            },

            dismissButton = if(keyProvider != null) {
                {
                    TextButton(onClick = {
                        providerKeyRequest = null
                        providerKeyError = null
                        providerKeyInput = ""
                    }) {
                        Text(
                            text = stringResource(R.string.cancel),
                            fontFamily = GoogleSansFlex.regular
                        )
                    }
                }
            } else null
        )
    }
}

/** Back arrow and the city name. */
@Composable
private fun WeatherHeader(
    city: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                modifier = Modifier.size(24.dp),
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.back),
                tint = Color.White
            )
        }

        Text(
            modifier = Modifier.weight(1f),
            text = city,
            color = Color.White,
            fontSize = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            fontFamily = GoogleSansFlex.regular
        )

        // Balances the back button so the city stays optically centered
        Spacer(modifier = Modifier.width(48.dp))
    }
}

/** Condition, huge temperature and today's range. */
@Composable
private fun CurrentWeatherCard(forecast: WeatherForecast) {
    val current = forecast.current
    val today = forecast.days.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp),

        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(WeatherCodes.descriptionRes(current.code)),
            color = Color.White,
            fontSize = 24.sp,
            textAlign = TextAlign.Center,
            fontFamily = GoogleSansFlex.regular
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = formatTemperature(current.temperature),
                color = Color.White,
                fontSize = 96.sp,
                lineHeight = 100.sp,
                fontFamily = GoogleSansFlex.regular
            )

            Text(
                modifier = Modifier.padding(start = 4.dp),
                text = WeatherArt.of(current.code, current.isDay),
                fontSize = 76.sp,
                lineHeight = 84.sp
            )
        }

        current.feelsLike?.let {
            Text(
                text = stringResource(R.string.weather_feels_like, formatTemperature(it)),
                color = Color.White.copy(alpha = .9f),
                fontSize = 17.sp,
                fontFamily = GoogleSansFlex.regular
            )
        }

        today?.let {
            Text(
                text = stringResource(
                    R.string.weather_high_low,
                    formatTemperature(it.max),
                    formatTemperature(it.min)
                ),

                color = Color.White.copy(alpha = .75f),
                fontSize = 16.sp,
                fontFamily = GoogleSansFlex.regular
            )
        }

        val details = listOfNotNull(
            current.humidity?.let { stringResource(R.string.weather_humidity, it) },
            current.windSpeed?.let {
                stringResource(
                    R.string.weather_wind,
                    "${it.roundToInt()} ${windUnit(forecast.provider)}"
                )
            }
        )

        if(details.isNotEmpty()) {
            Text(
                modifier = Modifier.padding(top = 4.dp),
                text = details.joinToString("  ·  "),
                color = Color.White.copy(alpha = .65f),
                fontSize = 14.sp,
                fontFamily = GoogleSansFlex.regular
            )
        }
    }
}

/** Horizontally scrolling next hours, with the current hour highlighted. */
@Composable
private fun HourlyWeatherCard(forecast: WeatherForecast) {
    val context = LocalContext.current

    WeatherCard(
        titleIcon = ICON_SCHEDULE,
        title = stringResource(R.string.weather_hourly_forecast)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(forecast.hours) { index, hour ->
                HourlyWeatherItem(
                    context = context,
                    hour = hour,
                    isNow = index == 0
                )
            }
        }
    }
}

@Composable
private fun HourlyWeatherItem(
    context: Context,
    hour: WeatherHour,
    isNow: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if(isNow) MaterialTheme.colorScheme.primary else Color.Transparent
        ) {
            Text(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                text = formatTemperature(hour.temperature),
                color = if(isNow) {
                    MaterialTheme.colorScheme.onPrimary
                } else Color.White,

                fontSize = 15.sp,
                fontFamily = GoogleSansFlex.regular
            )
        }

        Text(
            text = WeatherArt.of(hour.code),
            fontSize = 26.sp,
            lineHeight = 30.sp
        )

        Text(
            text = if(isNow) {
                stringResource(R.string.weather_now)
            } else formatHour(context, hour.time),

            color = Color.White.copy(alpha = .7f),
            fontSize = 13.sp,
            fontFamily = GoogleSansFlex.regular
        )
    }
}

/** The coming days as vertical pills. */
@Composable
private fun DailyWeatherCard(forecast: WeatherForecast) {
    WeatherCard(
        titleIcon = ICON_CALENDAR,
        title = stringResource(
            R.string.weather_daily_forecast,
            forecast.days.size
        )
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(forecast.days) { index, day ->
                Surface(
                    modifier = Modifier.width(76.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = Color.White.copy(alpha = .08f)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatTemperature(day.max),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontFamily = GoogleSansFlex.regular
                        )

                        Text(
                            text = formatTemperature(day.min),
                            color = Color.White.copy(alpha = .6f),
                            fontSize = 14.sp,
                            fontFamily = GoogleSansFlex.regular
                        )

                        Text(
                            text = WeatherArt.of(day.code),
                            fontSize = 30.sp,
                            lineHeight = 34.sp
                        )

                        Text(
                            text = if(index == 0) {
                                stringResource(R.string.weather_today)
                            } else formatWeekday(day.date),

                            color = Color.White,
                            fontSize = 14.sp,
                            fontFamily = GoogleSansFlex.regular
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherCard(
    titleIcon: Int? = null,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = CardColor,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),

            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if(title != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    titleIcon?.let { codepoint ->
                        SymbolIcon(
                            codepoint = codepoint,
                            size = 20.dp,
                            color = Color.White.copy(alpha = .9f)
                        )
                    }

                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontFamily = GoogleSansFlex.regular
                    )
                }
            }

            content()
        }
    }
}

/**
 * Colorful weather glyphs for the whole page. Emoji shapes are drawn by the
 * system emoji font, so the page needs no artwork of its own.
 */
private object WeatherArt {
    fun of(code: Int, isDay: Boolean = true): String = when(code) {
        0 -> if(isDay) "☀️" else "🌙"
        1 -> if(isDay) "🌤️" else "🌙"
        2 -> if(isDay) "⛅" else "☁️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        51, 53, 55, 56, 57 -> "🌦️"
        61, 63, 80, 81 -> "🌧️"
        65, 66, 67, 82 -> "⛈️"
        71, 73, 75, 77, 85, 86 -> "❄️"
        95, 96, 99 -> "⛈️"
        else -> "☁️"
    }
}

private fun formatTemperature(value: Double): String {
    return "${value.roundToInt()}°"
}

private fun formatHour(context: Context, time: String): String {
    val raw = time.substringAfter('T', "").take(5)

    val parsed = runCatching {
        SimpleDateFormat("HH:mm", Locale.US).parse(raw)
    }.getOrNull() ?: return raw

    return runCatching {
        DateFormat.getTimeFormat(context).format(parsed)
    }.getOrDefault(raw)
}

private fun formatWeekday(date: String): String {
    return runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)

        if(parsed == null) date else {
            SimpleDateFormat("EEE", Locale.getDefault()).format(parsed)
        }
    }.getOrDefault(date)
}

private fun windUnit(provider: WeatherProvider): String = when(provider) {
    WeatherProvider.MET_NORWAY, WeatherProvider.OPEN_WEATHER_MAP -> "m/s"
    else -> "km/h"
}
