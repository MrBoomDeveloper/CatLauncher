package com.mrboomdev.catlauncher.data

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.mrboomdev.catlauncher.CatApplication
import com.mrboomdev.catlauncher.data.weather.WeatherProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LauncherAppearance(
    /** Multiplier applied to app label text. */
    val fontScale: Float = 1f,
    /** Size of an app icon in dp. */
    val iconSizeDp: Float = 56f,
    /** 0 = circle, 100 = square without rounded corners. */
    val iconShapePercent: Int = 0,
    /** Whether dock items show their labels. */
    val dockLabels: Boolean = true,
    /** Whether the clock screen shows the full weekday date instead of a short one. */
    val fullDate: Boolean = false,
    /** Whether the home screen gets the falling snow effect. */
    val snowEnabled: Boolean = true,
    /** Whether app icons are recolored with the system (Material You) tone. */
    val themedIcons: Boolean = false,
    /** Whether developer-only details are shown in the app menus. */
    val developerMode: Boolean = false
)

/** Where the weather comes from and which place it is shown for. */
data class WeatherSettings(
    val provider: WeatherProvider = WeatherProvider.OPEN_METEO,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationName: String? = null,
    /** Resolve the location automatically instead of using a picked city. */
    val automatic: Boolean = true,
    val apiKey: String = ""
)

class LauncherPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _appearance = MutableStateFlow(read())
    val appearance = _appearance.asStateFlow()

    /** Keys of the dock apps in the order the user arranged them in. */
    private val _dockOrder = MutableStateFlow(readDockOrder())
    val dockOrder = _dockOrder.asStateFlow()

    /** Ids of the drawer categories in the order the user arranged them in. */
    private val _catsOrder = MutableStateFlow(readCatsOrder())
    val catsOrder = _catsOrder.asStateFlow()

    /** Package name of the icon pack applied to the whole drawer, null for the app icons. */
    private val _iconPack = MutableStateFlow(prefs.getString(KEY_ICON_PACK, null))
    val iconPack = _iconPack.asStateFlow()

    private val _weather = MutableStateFlow(readWeather())
    val weather = _weather.asStateFlow()

    /** App widget ids placed on the widgets page, in the order they were added. */
    private val _widgets = MutableStateFlow(readWidgets())
    val widgets = _widgets.asStateFlow()

    fun addWidget(id: Int) {
        setWidgets(_widgets.value + id)
    }

    fun removeWidget(id: Int) {
        setWidgets(_widgets.value - id)
    }

    /** Moves a placed widget one slot up or down on the widgets page. */
    fun moveWidget(id: Int, by: Int) {
        val current = _widgets.value
        val index = current.indexOf(id)

        if(index < 0) {
            return
        }

        val target = (index + by).coerceIn(0, current.lastIndex)

        if(target == index) {
            return
        }

        setWidgets(current.toMutableList().apply {
            add(target, removeAt(index))
        })
    }

    private fun setWidgets(ids: List<Int>) {
        _widgets.value = ids

        prefs.edit()
            .putString(KEY_WIDGETS, ids.joinToString(","))
            .apply()
    }

    private fun readWidgets(): List<Int> {
        return prefs.getString(KEY_WIDGETS, null)
            ?.split(',')
            ?.mapNotNull { it.toIntOrNull() }
            ?: emptyList()
    }

    fun setIconPack(packageName: String?) {
        if(packageName == _iconPack.value) {
            return
        }

        _iconPack.value = packageName

        prefs.edit()
            .putString(KEY_ICON_PACK, packageName)
            .apply()
    }

    fun setWeatherProvider(provider: WeatherProvider) {
        updateWeather(_weather.value.copy(provider = provider))
    }

    fun setWeatherLocation(latitude: Double, longitude: Double, name: String) {
        updateWeather(_weather.value.copy(
            latitude = latitude,
            longitude = longitude,
            locationName = name,
            automatic = false
        ))
    }

    /**
     * Remembers the place resolved from the device location for the search
     * placeholder, while keeping the location automatic.
     */
    fun setWeatherDetectedLocation(latitude: Double, longitude: Double, name: String) {
        updateWeather(_weather.value.copy(
            latitude = latitude,
            longitude = longitude,
            locationName = name.ifBlank { null },
            automatic = true
        ))
    }

    /** Forgets the picked city, so the place is detected automatically again. */
    fun setWeatherAutomatic(automatic: Boolean) {
        updateWeather(if(automatic) {
            _weather.value.copy(
                latitude = null,
                longitude = null,
                locationName = null,
                automatic = true
            )
        } else _weather.value.copy(automatic = false))
    }

    fun setWeatherApiKey(apiKey: String) {
        updateWeather(_weather.value.copy(apiKey = apiKey.trim()))
    }

    private fun updateWeather(value: WeatherSettings) {
        if(value == _weather.value) {
            return
        }

        _weather.value = value

        prefs.edit()
            .putString(KEY_WEATHER_PROVIDER, value.provider.id)
            .putString(KEY_WEATHER_LATITUDE, value.latitude?.toString())
            .putString(KEY_WEATHER_LONGITUDE, value.longitude?.toString())
            .putString(KEY_WEATHER_LOCATION_NAME, value.locationName)
            .putBoolean(KEY_WEATHER_AUTOMATIC, value.automatic)
            .putString(KEY_WEATHER_API_KEY, value.apiKey)
            .apply()
    }

    private fun readWeather(): WeatherSettings {
        return WeatherSettings(
            provider = WeatherProvider.fromId(prefs.getString(KEY_WEATHER_PROVIDER, null)),
            latitude = prefs.getString(KEY_WEATHER_LATITUDE, null)?.toDoubleOrNull(),
            longitude = prefs.getString(KEY_WEATHER_LONGITUDE, null)?.toDoubleOrNull(),
            locationName = prefs.getString(KEY_WEATHER_LOCATION_NAME, null),
            automatic = prefs.getBoolean(KEY_WEATHER_AUTOMATIC, true),
            apiKey = prefs.getString(KEY_WEATHER_API_KEY, null).orEmpty()
        )
    }

    fun setFontScale(value: Float) = update(
        _appearance.value.copy(
            fontScale = value.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        )
    )

    fun setIconSize(value: Float) = update(
        _appearance.value.copy(
            iconSizeDp = value.coerceIn(MIN_ICON_SIZE, MAX_ICON_SIZE)
        )
    )

    fun setIconShapePercent(value: Int) = update(
        _appearance.value.copy(
            iconShapePercent = value.coerceIn(MIN_SHAPE_PERCENT, MAX_SHAPE_PERCENT)
        )
    )

    fun setDockLabels(value: Boolean) = update(
        _appearance.value.copy(
            dockLabels = value
        )
    )

    fun setFullDate(value: Boolean) = update(
        _appearance.value.copy(
            fullDate = value
        )
    )

    fun setSnowEnabled(value: Boolean) = update(
        _appearance.value.copy(
            snowEnabled = value
        )
    )

    fun setThemedIcons(value: Boolean) = update(
        _appearance.value.copy(
            themedIcons = value
        )
    )

    fun setDeveloperMode(value: Boolean) = update(
        _appearance.value.copy(
            developerMode = value
        )
    )

    fun setCatsOrder(ids: List<Int>) {
        if(ids == _catsOrder.value) {
            return
        }

        _catsOrder.value = ids

        prefs.edit()
            .putString(KEY_CATS_ORDER, ids.joinToString(","))
            .apply()
    }

    fun setDockOrder(keys: List<String>) {
        if(keys == _dockOrder.value) {
            return
        }

        _dockOrder.value = keys

        prefs.edit()
            .putString(KEY_DOCK_ORDER, keys.joinToString("\n"))
            .apply()
    }

    private fun update(value: LauncherAppearance) {
        if(value == _appearance.value) {
            return
        }

        _appearance.value = value

        prefs.edit()
            .putFloat(KEY_FONT_SCALE, value.fontScale)
            .putFloat(KEY_ICON_SIZE, value.iconSizeDp)
            .putInt(KEY_ICON_SHAPE_PERCENT, value.iconShapePercent)
            .putBoolean(KEY_DOCK_LABELS, value.dockLabels)
            .putBoolean(KEY_FULL_DATE, value.fullDate)
            .putBoolean(KEY_SNOW_ENABLED, value.snowEnabled)
            .putBoolean(KEY_THEMED_ICONS, value.themedIcons)
            .putBoolean(KEY_DEVELOPER_MODE, value.developerMode)
            .remove(LEGACY_KEY_ICON_SHAPE)
            .apply()
    }

    private fun read(): LauncherAppearance {
        return LauncherAppearance(
            fontScale = prefs.getFloat(KEY_FONT_SCALE, 1f)
                .coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE),

            iconSizeDp = prefs.getFloat(KEY_ICON_SIZE, 56f)
                .coerceIn(MIN_ICON_SIZE, MAX_ICON_SIZE),

            iconShapePercent = readShapePercent(),
            dockLabels = prefs.getBoolean(KEY_DOCK_LABELS, true),
            fullDate = prefs.getBoolean(KEY_FULL_DATE, false),
            snowEnabled = prefs.getBoolean(KEY_SNOW_ENABLED, true),
            themedIcons = prefs.getBoolean(KEY_THEMED_ICONS, false),
            developerMode = prefs.getBoolean(KEY_DEVELOPER_MODE, false)
        )
    }

    private fun readCatsOrder(): List<Int> {
        return prefs.getString(KEY_CATS_ORDER, null)
            ?.split(',')
            ?.mapNotNull { it.toIntOrNull() }
            ?: emptyList()
    }

    private fun readDockOrder(): List<String> {
        return prefs.getString(KEY_DOCK_ORDER, null)
            ?.split('\n')
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
    }

    private fun readShapePercent(): Int {
        if(prefs.contains(KEY_ICON_SHAPE_PERCENT)) {
            return prefs.getInt(KEY_ICON_SHAPE_PERCENT, MIN_SHAPE_PERCENT)
                .coerceIn(MIN_SHAPE_PERCENT, MAX_SHAPE_PERCENT)
        }

        // Migrate the old Circle/Rounded/Square preference
        return when(prefs.getString(LEGACY_KEY_ICON_SHAPE, null)) {
            // Old "Rounded" was a 30% corner radius of the side, which is 40%
            // on this circle-to-square scale
            "Rounded" -> 40
            "Square" -> MAX_SHAPE_PERCENT
            else -> MIN_SHAPE_PERCENT
        }
    }

    companion object {
        const val MIN_FONT_SCALE = 0.8f
        const val MAX_FONT_SCALE = 1.5f
        const val MIN_ICON_SIZE = 40f
        const val MAX_ICON_SIZE = 96f
        const val MIN_SHAPE_PERCENT = 0
        const val MAX_SHAPE_PERCENT = 100

        private const val PREFS_NAME = "launcher_appearance"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_ICON_SIZE = "icon_size"
        private const val KEY_ICON_SHAPE_PERCENT = "icon_shape_percent"
        private const val KEY_DOCK_LABELS = "dock_labels"
        private const val KEY_FULL_DATE = "full_date"
        private const val KEY_SNOW_ENABLED = "snow_enabled"
        private const val KEY_THEMED_ICONS = "themed_icons"
        private const val KEY_DEVELOPER_MODE = "developer_mode"
        private const val KEY_DOCK_ORDER = "dock_order"
        private const val KEY_CATS_ORDER = "cats_order"
        private const val KEY_ICON_PACK = "icon_pack"
        private const val KEY_WEATHER_PROVIDER = "weather_provider"
        private const val KEY_WEATHER_LATITUDE = "weather_latitude"
        private const val KEY_WEATHER_LONGITUDE = "weather_longitude"
        private const val KEY_WEATHER_LOCATION_NAME = "weather_location_name"
        private const val KEY_WEATHER_AUTOMATIC = "weather_automatic"
        private const val KEY_WEATHER_API_KEY = "weather_api_key"
        private const val KEY_WIDGETS = "home_widgets"
        private const val LEGACY_KEY_ICON_SHAPE = "icon_shape"
    }
}

@Composable
fun currentLauncherPreferences(): LauncherPreferences {
    val context = LocalContext.current.applicationContext

    return remember(context) {
        (context as? CatApplication)?.preferences ?: LauncherPreferences(context)
    }
}
