package com.mrboomdev.catlauncher.data.weather

import android.content.Context
import com.mrboomdev.catlauncher.R

/**
 * Open weather APIs the launcher can read a forecast from.
 *
 * Everything here works without a personal server: the key-less services are
 * ready to use out of the box, the two commercial ones stay available for
 * users who prefer their data and already have a key.
 */
enum class WeatherProvider(
    val id: String,
    val label: String,
    val requiresKey: Boolean = false,
    val keyUrl: String? = null
) {
    OPEN_METEO("open_meteo", "Open-Meteo"),
    MET_NORWAY("met_norway", "MET Norway"),
    WTTR_IN("wttr_in", "wttr.in"),
    OPEN_WEATHER_MAP(
        id = "open_weather_map",
        label = "OpenWeatherMap",
        requiresKey = true,
        keyUrl = "https://home.openweathermap.org/api_keys"
    ),
    WEATHER_API(
        id = "weather_api",
        label = "WeatherAPI.com",
        requiresKey = true,
        keyUrl = "https://www.weatherapi.com/my/"
    );

    companion object {
        fun fromId(id: String?): WeatherProvider {
            return entries.firstOrNull { it.id == id } ?: OPEN_METEO
        }
    }
}

/** A city the weather is shown for. */
data class WeatherPlace(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val country: String? = null,
    val region: String? = null
) {
    /** "Paris, France" without repeating the city. */
    val fullName: String
        get() = listOfNotNull(name, region?.takeIf { it != name }, country).joinToString(", ")
}

data class WeatherCurrent(
    val temperature: Double,
    val feelsLike: Double?,
    val humidity: Int?,
    val windSpeed: Double?,
    val code: Int,
    val isDay: Boolean = true
)

data class WeatherHour(
    /** ISO-ish timestamp of the hour, used only for formatting. */
    val time: String,
    val temperature: Double,
    val code: Int
)

data class WeatherDay(
    val date: String,
    val min: Double,
    val max: Double,
    val code: Int
)

data class WeatherForecast(
    val place: WeatherPlace,
    val provider: WeatherProvider,
    val current: WeatherCurrent,
    val hours: List<WeatherHour>,
    val days: List<WeatherDay>
)

/**
 * Converts the weather codes of every provider to the WMO scale, so one icon
 * and one description serve all of them.
 */
object WeatherCodes {
    /** MET Norway symbol names, e.g. `partlycloudy_day` or `heavyrainshowers`. */
    fun fromMetSymbol(symbol: String?): Int {
        val name = symbol?.lowercase() ?: return 3

        return when {
            name.startsWith("clearsky") -> 0
            name.startsWith("fair") -> 1
            name.startsWith("partlycloudy") -> 2
            name.startsWith("cloudy") -> 3
            name.startsWith("fog") -> 45
            name.contains("thunder") -> 95
            name.contains("sleet") -> 66
            name.contains("heavysnow") -> 75
            name.contains("lightsnow") -> 71
            name.contains("snow") -> 73
            name.contains("heavyrain") -> 65
            name.contains("lightrain") -> 61
            name.contains("drizzle") -> 51
            name.contains("rain") -> 63
            else -> 3
        }
    }

    /** OpenWeatherMap condition ids. */
    fun fromOpenWeather(id: Int): Int = when {
        id in 200..232 -> 95
        id in 300..321 -> 51
        id == 500 -> 61
        id in 501..502 -> 63
        id in 503..504 -> 65
        id == 511 -> 66
        id in 520..531 -> 80
        id in 600..602 -> 71
        id in 611..616 -> 66
        id in 620..622 -> 73
        id in 701..781 -> 45
        id == 800 -> 0
        id == 801 -> 1
        id == 802 -> 2
        id in 803..804 -> 3
        else -> 3
    }

    /** WeatherAPI.com condition codes. */
    fun fromWeatherApi(code: Int): Int = when(code) {
        1000 -> 0
        1003 -> 2
        1006, 1009 -> 3
        1030, 1135, 1147 -> 45
        1063, 1150, 1153, 1180, 1183 -> 61
        1186, 1189 -> 63
        1192, 1195, 1240, 1243, 1246 -> 65
        1114, 1117, 1210, 1213, 1216, 1219, 1222, 1225 -> 71
        1066, 1069, 1204, 1207, 1237, 1249, 1252, 1255, 1258, 1261, 1264 -> 66
        1087, 1273, 1276, 1279, 1282 -> 95
        else -> 3
    }

    /** WW codes used by wttr.in. */
    fun fromWw(code: Int): Int = when(code) {
        113 -> 0
        116 -> 2
        119, 122 -> 3
        143, 248, 260 -> 45
        176, 263, 266, 293, 296 -> 61
        299, 302 -> 63
        305, 308, 356, 359 -> 65
        179, 182, 185, 281, 284, 311, 314, 317, 320, 362, 365 -> 66
        323, 326, 329, 332, 335, 338, 368, 371, 374, 377 -> 71
        350, 227, 230, 392, 395 -> 95
        else -> 3
    }

    /** Translation for the WMO 4677 scale used by Open-Meteo. */
    fun descriptionRes(code: Int): Int = when(code) {
        0 -> R.string.weather_clear
        1 -> R.string.weather_mainly_clear
        2 -> R.string.weather_partly_cloudy
        3 -> R.string.weather_overcast
        45, 48 -> R.string.weather_fog
        51, 53, 55, 56, 57 -> R.string.weather_drizzle
        61, 63, 65 -> R.string.weather_rain
        66, 67 -> R.string.weather_freezing_rain
        71, 73, 75, 77 -> R.string.weather_snow
        80, 81, 82 -> R.string.weather_showers
        85, 86 -> R.string.weather_snow_showers
        95, 96, 99 -> R.string.weather_thunderstorm
        else -> R.string.weather_unknown
    }
}

/** Material Symbols codepoints used for the weather. */
object WeatherIcons {
    private const val CLEAR_DAY = 59418
    private const val CLEAR_NIGHT = 61812
    private const val PARTLY_CLOUDY = 61810
    private const val CLOUD = 58045
    private const val FOG = 59416
    private const val DRIZZLE = 63006
    private const val RAIN = 61814
    private const val HEAVY_RAIN = 63007
    private const val SNOW = 59407
    private const val THUNDERSTORM = 60379

    fun symbol(code: Int, isDay: Boolean = true): Int = when(code) {
        0, 1 -> if(isDay) CLEAR_DAY else CLEAR_NIGHT
        2 -> if(isDay) PARTLY_CLOUDY else CLEAR_NIGHT
        3 -> CLOUD
        45, 48 -> FOG
        51, 53, 55, 56, 57 -> DRIZZLE
        61, 63, 80, 81 -> RAIN
        65, 66, 67, 82 -> HEAVY_RAIN
        71, 73, 75, 77, 85, 86 -> SNOW
        95, 96, 99 -> THUNDERSTORM
        else -> CLOUD
    }
}
