package com.mrboomdev.catlauncher.data.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min

/**
 * Reads forecasts from the open weather services.
 *
 * Everything is plain HTTPS + JSON, so no SDK or API server is involved.
 * [WeatherProvider] lists the supported services; the key-less ones work
 * without any setup.
 */
class WeatherRepository {
    suspend fun searchPlaces(query: String): List<WeatherPlace> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val json = JSONObject(
            get("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=en&format=json")
        )

        val results = json.optJSONArray("results") ?: return@withContext emptyList()

        buildList {
            for(index in 0 until results.length()) {
                val item = results.getJSONObject(index)

                add(WeatherPlace(
                    name = item.optString("name"),
                    latitude = item.optDouble("latitude"),
                    longitude = item.optDouble("longitude"),
                    country = item.optString("country").ifEmpty { null },
                    region = item.optString("admin1").ifEmpty { null }
                ))
            }
        }
    }

    /** Name of the city at the coordinates, e.g. for a device location fix. */
    suspend fun resolvePlaceName(latitude: Double, longitude: Double): String? {
        return withContext(Dispatchers.IO) {
            runCatching {
                val json = JSONObject(
                    get("https://api.bigdatacloud.net/data/reverse-geocode-client" +
                        "?latitude=$latitude&longitude=$longitude&localityLanguage=en")
                )

                val city = json.optString("city").ifEmpty {
                    json.optString("locality")
                }

                val country = json.optString("countryName")

                listOf(city, country)
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(", ")
                    .ifEmpty { null }
            }.getOrNull()
        }
    }

    suspend fun forecast(
        provider: WeatherProvider,
        place: WeatherPlace,
        apiKey: String = ""
    ): WeatherForecast = withContext(Dispatchers.IO) {
        when(provider) {
            WeatherProvider.OPEN_METEO -> openMeteo(place)
            WeatherProvider.MET_NORWAY -> metNorway(place)
            WeatherProvider.WTTR_IN -> wttrIn(place)
            WeatherProvider.OPEN_WEATHER_MAP -> openWeatherMap(place, apiKey)
            WeatherProvider.WEATHER_API -> weatherApi(place, apiKey)
        }
    }

    private fun openMeteo(place: WeatherPlace): WeatherForecast {
        val url = buildString {
            append("https://api.open-meteo.com/v1/forecast?latitude=")
            append(place.latitude)
            append("&longitude=")
            append(place.longitude)
            append("&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m")
            append("&hourly=temperature_2m,weather_code")
            append("&daily=weather_code,temperature_2m_max,temperature_2m_min")
            append("&timezone=auto&forecast_days=10")
        }

        val json = JSONObject(get(url))
        val current = json.getJSONObject("current")
        val hourly = json.getJSONObject("hourly")
        val daily = json.getJSONObject("daily")

        val now = localHourNow()

        val times = hourly.getJSONArray("time")
        val temperatures = hourly.getJSONArray("temperature_2m")
        val codes = hourly.getJSONArray("weather_code")

        val hours = buildList {
            for(index in 0 until times.length()) {
                val time = times.getString(index)

                if(time < now) {
                    continue
                }

                add(WeatherHour(time, temperatures.getDouble(index), codes.getInt(index)))

                if(size == 24) {
                    break
                }
            }
        }

        val dayDates = daily.getJSONArray("time")
        val dayCodes = daily.getJSONArray("weather_code")
        val dayMax = daily.getJSONArray("temperature_2m_max")
        val dayMin = daily.getJSONArray("temperature_2m_min")

        val days = buildList {
            for(index in 0 until dayDates.length()) {
                add(WeatherDay(
                    date = dayDates.getString(index),
                    min = dayMin.getDouble(index),
                    max = dayMax.getDouble(index),
                    code = dayCodes.getInt(index)
                ))
            }
        }

        return WeatherForecast(
            place = place,
            provider = WeatherProvider.OPEN_METEO,
            current = WeatherCurrent(
                temperature = current.getDouble("temperature_2m"),
                feelsLike = current.optDouble("apparent_temperature").takeUnless { it.isNaN() },
                humidity = current.optInt("relative_humidity_2m", -1).takeIf { it >= 0 },
                windSpeed = current.optDouble("wind_speed_10m").takeUnless { it.isNaN() },
                code = current.optInt("weather_code"),
                isDay = current.optInt("is_day", 1) == 1
            ),
            hours = hours,
            days = days
        )
    }

    private fun metNorway(place: WeatherPlace): WeatherForecast {
        val url = "https://api.met.no/weatherapi/locationforecast/2.0/compact" +
            "?lat=${formatCoordinate(place.latitude)}&lon=${formatCoordinate(place.longitude)}"

        val json = JSONObject(get(url, mapOf("Accept" to "application/json")))
        val series = json.getJSONObject("properties").getJSONArray("timeseries")
        val now = System.currentTimeMillis()

        var current: WeatherCurrent? = null
        val hours = mutableListOf<WeatherHour>()
        val days = LinkedHashMap<String, WeatherDay>()

        for(index in 0 until series.length()) {
            val item = series.getJSONObject(index)
            val time = item.getString("time")
            val timestamp = parseIsoTime(time) ?: continue
            val data = item.getJSONObject("data")
            val details = data.getJSONObject("instant").getJSONObject("details")

            val temperature = details.optDouble("air_temperature", Double.NaN)

            if(temperature.isNaN()) {
                continue
            }

            val symbol = data.optJSONObject("next_1_hours")
                ?.optJSONObject("summary")?.optString("symbol_code")

            val fallbackSymbol = data.optJSONObject("next_6_hours")
                ?.optJSONObject("summary")?.optString("symbol_code")

            val code = WeatherCodes.fromMetSymbol(symbol ?: fallbackSymbol)
            val isDay = (symbol ?: fallbackSymbol)?.endsWith("_day") ?: true

            if(current == null) {
                current = WeatherCurrent(
                    temperature = temperature,
                    feelsLike = null,
                    humidity = if(details.has("relative_humidity")) {
                        details.optInt("relative_humidity")
                    } else null,
                    windSpeed = details.optDouble("wind_speed", Double.NaN)
                        .takeUnless { it.isNaN() },
                    code = code,
                    isDay = isDay
                )
            }

            if(timestamp >= now && hours.size < 24) {
                hours.add(WeatherHour(time, temperature, code))
            }

            val date = time.substring(0, 10)
            val midday = time.substring(11, 13) == "12"
            val existing = days[date]

            days[date] = when {
                existing == null -> WeatherDay(date, temperature, temperature, code)

                else -> existing.copy(
                    min = min(existing.min, temperature),
                    max = max(existing.max, temperature),
                    code = if(midday) code else existing.code
                )
            }
        }

        return WeatherForecast(
            place = place,
            provider = WeatherProvider.MET_NORWAY,
            current = current ?: throw IOException("MET Norway returned no forecast"),
            hours = hours,
            days = days.values.take(10)
        )
    }

    private fun wttrIn(place: WeatherPlace): WeatherForecast {
        val url = "https://wttr.in/${formatCoordinate(place.latitude)},${formatCoordinate(place.longitude)}?format=j1"
        val json = JSONObject(get(url))

        val currentJson = json.getJSONArray("current_condition").getJSONObject(0)
        val weather = json.getJSONArray("weather")

        val current = WeatherCurrent(
            temperature = currentJson.getDouble("temp_C"),
            feelsLike = currentJson.optDouble("FeelsLikeC").takeUnless { it.isNaN() },
            humidity = currentJson.optInt("humidity", -1).takeIf { it >= 0 },
            windSpeed = currentJson.optDouble("windspeedKmph").takeUnless { it.isNaN() },
            code = WeatherCodes.fromWw(currentJson.optInt("weatherCode", 113))
        )

        val hours = mutableListOf<WeatherHour>()
        val days = mutableListOf<WeatherDay>()

        for(dayIndex in 0 until weather.length()) {
            val day = weather.getJSONObject(dayIndex)
            val date = day.getString("date")

            var middayCode = 0

            val hourly = day.optJSONArray("hourly")

            if(hourly != null) {
                for(hourIndex in 0 until hourly.length()) {
                    val hour = hourly.getJSONObject(hourIndex)
                    val code = WeatherCodes.fromWw(hour.optInt("weatherCode", 113))
                    val hourOfDay = hour.optInt("time", 0) / 100
                    val timestamp = String.format(
                        Locale.US,
                        "%sT%02d:00",
                        date,
                        hourOfDay
                    )

                    if(hourOfDay == 12) {
                        middayCode = code
                    }

                    if(hours.size < 24) {
                        hours.add(WeatherHour(timestamp, hour.getDouble("tempC"), code))
                    }
                }
            }

            days.add(WeatherDay(
                date = date,
                min = day.getDouble("mintempC"),
                max = day.getDouble("maxtempC"),
                code = middayCode
            ))
        }

        return WeatherForecast(
            place = place,
            provider = WeatherProvider.WTTR_IN,
            current = current,
            hours = hours,
            days = days.take(5)
        )
    }

    private fun openWeatherMap(place: WeatherPlace, apiKey: String): WeatherForecast {
        if(apiKey.isBlank()) {
            throw IOException("An OpenWeatherMap API key is required")
        }

        val url = "https://api.openweathermap.org/data/2.5/forecast" +
            "?lat=${place.latitude}&lon=${place.longitude}&units=metric&appid=$apiKey"

        val json = JSONObject(get(url))
        val list = json.getJSONArray("list")

        if(list.length() == 0) {
            throw IOException("OpenWeatherMap returned no forecast")
        }

        val name = json.optJSONObject("city")?.optString("name").orEmpty()
            .ifEmpty { place.name }

        val resolvedPlace = place.copy(name = name)
        val first = list.getJSONObject(0)
        val firstWeather = first.optJSONArray("weather")?.optJSONObject(0)

        val current = WeatherCurrent(
            temperature = first.getJSONObject("main").getDouble("temp"),
            feelsLike = first.getJSONObject("main").optDouble("feels_like").takeUnless { it.isNaN() },
            humidity = first.getJSONObject("main").optInt("humidity", -1).takeIf { it >= 0 },
            windSpeed = first.optJSONObject("wind")?.optDouble("speed")?.takeUnless { it.isNaN() },
            code = WeatherCodes.fromOpenWeather(firstWeather?.optInt("id") ?: 800),
            isDay = isDayTime()
        )

        val hours = mutableListOf<WeatherHour>()
        val days = LinkedHashMap<String, WeatherDay>()

        for(index in 0 until list.length()) {
            val item = list.getJSONObject(index)
            val time = item.getString("dt_txt")
            val code = WeatherCodes.fromOpenWeather(
                item.optJSONArray("weather")?.optJSONObject(0)?.optInt("id") ?: 800
            )

            val temperature = item.getJSONObject("main").getDouble("temp")

            if(hours.size < 24) {
                hours.add(WeatherHour(time.replace(' ', 'T'), temperature, code))
            }

            val date = time.substring(0, 10)
            val existing = days[date]
            val midday = time.substring(11, 13).toIntOrNull()?.let { it in 11..14 } ?: false

            days[date] = when {
                existing == null -> WeatherDay(date, temperature, temperature, code)

                else -> existing.copy(
                    min = min(existing.min, temperature),
                    max = max(existing.max, temperature),
                    code = if(midday) code else existing.code
                )
            }
        }

        return WeatherForecast(
            place = resolvedPlace,
            provider = WeatherProvider.OPEN_WEATHER_MAP,
            current = current,
            hours = hours,
            days = days.values.take(10)
        )
    }

    private fun weatherApi(place: WeatherPlace, apiKey: String): WeatherForecast {
        if(apiKey.isBlank()) {
            throw IOException("A WeatherAPI.com API key is required")
        }

        val url = "https://api.weatherapi.com/v1/forecast.json" +
            "?key=$apiKey&q=${place.latitude},${place.longitude}&days=10&aqi=no&alerts=no"

        val json = JSONObject(get(url))
        val currentJson = json.getJSONObject("current")
        val locationName = json.optJSONObject("location")?.optString("name").orEmpty()
            .ifEmpty { place.name }

        val current = WeatherCurrent(
            temperature = currentJson.getDouble("temp_c"),
            feelsLike = currentJson.optDouble("feelslike_c").takeUnless { it.isNaN() },
            humidity = currentJson.optInt("humidity", -1).takeIf { it >= 0 },
            windSpeed = currentJson.optDouble("wind_kph").takeUnless { it.isNaN() },
            code = WeatherCodes.fromWeatherApi(currentJson.optJSONObject("condition")?.optInt("code") ?: 1000),
            isDay = currentJson.optInt("is_day", 1) == 1
        )

        val forecastDays = json.getJSONObject("forecast").getJSONArray("forecastday")
        val now = localHourNow()

        val hours = mutableListOf<WeatherHour>()
        val days = mutableListOf<WeatherDay>()

        for(dayIndex in 0 until forecastDays.length()) {
            val day = forecastDays.getJSONObject(dayIndex)
            val date = day.getString("date")
            val dayJson = day.getJSONObject("day")

            days.add(WeatherDay(
                date = date,
                min = dayJson.getDouble("mintemp_c"),
                max = dayJson.getDouble("maxtemp_c"),
                code = WeatherCodes.fromWeatherApi(dayJson.optJSONObject("condition")?.optInt("code") ?: 1000)
            ))

            val hourly = day.optJSONArray("hour")

            if(hourly == null) {
                continue
            }

            for(hourIndex in 0 until hourly.length()) {
                val hour = hourly.getJSONObject(hourIndex)
                val time = hour.getString("time").replace(' ', 'T')

                if(time < now || hours.size >= 24) {
                    continue
                }

                hours.add(WeatherHour(
                    time = time,
                    temperature = hour.getDouble("temp_c"),
                    code = WeatherCodes.fromWeatherApi(hour.optJSONObject("condition")?.optInt("code") ?: 1000)
                ))
            }
        }

        return WeatherForecast(
            place = place.copy(name = locationName),
            provider = WeatherProvider.WEATHER_API,
            current = current,
            hours = hours,
            days = days
        )
    }

    private fun get(url: String, headers: Map<String, String> = emptyMap()): String {
        val connection = URL(url).openConnection() as HttpURLConnection

        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.setRequestProperty("Accept", "application/json")

        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }

        try {
            val code = connection.responseCode

            if(code !in 200..299) {
                throw IOException("HTTP $code for $url")
            }

            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun formatCoordinate(value: Double): String {
        return String.format(Locale.US, "%.4f", value)
    }

    /** Current local hour as `yyyy-MM-ddTHH:00`, comparable with provider times. */
    private fun localHourNow(): String {
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val hour = SimpleDateFormat("HH", Locale.US).format(Date())

        return "${day}T$hour:00"
    }

    private fun isDayTime(): Boolean {
        val hour = SimpleDateFormat("H", Locale.US).format(Date()).toIntOrNull() ?: 12
        return hour in 6..18
    }

    private fun parseIsoTime(value: String): Long? {
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(value.take(19))
                ?.time
        }.getOrNull()
    }

    private companion object {
        /** MET Norway asks for an identifying User-Agent. */
        const val USER_AGENT = "CatLauncher/1.0 (https://github.com/mrboomdev/catlauncher)"
    }
}
