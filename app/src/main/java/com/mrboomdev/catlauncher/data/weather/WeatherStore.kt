package com.mrboomdev.catlauncher.data.weather

import android.content.Context
import android.util.Log
import com.mrboomdev.catlauncher.data.WeatherSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of the weather shown on the home screen and on the weather
 * page, so both share one request and one cached forecast.
 */
object WeatherStore {
    private const val TAG = "WeatherStore"

    /** How often the forecast is reloaded while the weather page is open. */
    const val REFRESH_INTERVAL_MS = 15 * 60 * 1000L

    private val repository = WeatherRepository()

    private val _forecast = MutableStateFlow<WeatherForecast?>(null)
    val forecast = _forecast.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    /** Wall-clock time of the last successful load, null until one happens. */
    private val _lastUpdated = MutableStateFlow<Long?>(null)
    val lastUpdated = _lastUpdated.asStateFlow()

    /** True when the automatic place could not be resolved from the device. */
    private val _locationUnavailable = MutableStateFlow(false)
    val locationUnavailable = _locationUnavailable.asStateFlow()

    private var lastKey: String? = null
    private var lastFetch: Long = 0

    suspend fun refresh(
        context: Context,
        settings: WeatherSettings,
        force: Boolean = false,
        onPlaceDetected: (WeatherPlace) -> Unit = {}
    ) {
        val place = resolvePlace(context, settings, onPlaceDetected)

        if(place == null) {
            _locationUnavailable.value = true
            _error.value = "No location"
            return
        }

        _locationUnavailable.value = false

        val key = listOf(
            settings.provider.id,
            place.latitude,
            place.longitude,
            settings.apiKey
        ).joinToString(":")

        val fresh = key == lastKey &&
            System.currentTimeMillis() - lastFetch < REFRESH_INTERVAL_MS

        if(fresh && !force) {
            return
        }

        _isLoading.value = true
        _error.value = null

        try {
            _forecast.value = repository.forecast(
                provider = settings.provider,
                place = place,
                apiKey = settings.apiKey
            )

            lastKey = key
            lastFetch = System.currentTimeMillis()
            _lastUpdated.value = lastFetch
        } catch(t: Throwable) {
            Log.e(TAG, "Failed to load the weather", t)
            _error.value = t.message ?: "Failed to load the weather"
        } finally {
            _isLoading.value = false
        }
    }

    suspend fun resolvePlaceName(latitude: Double, longitude: Double): String? {
        return repository.resolvePlaceName(latitude, longitude)
    }

    suspend fun searchPlaces(query: String): List<WeatherPlace> {
        return repository.searchPlaces(query)
    }

    /**
     * Checks that the provider accepts the key before it is made active.
     * A fixed place is used, so a missing location cannot look like a bad key.
     */
    suspend fun validateProvider(
        provider: WeatherProvider,
        apiKey: String
    ): Boolean = runCatching {
        repository.forecast(
            provider = provider,
            place = WeatherPlace(
                name = "London",
                latitude = 51.5072,
                longitude = -0.1276
            ),
            apiKey = apiKey
        )
    }.isSuccess

    private suspend fun resolvePlace(
        context: Context,
        settings: WeatherSettings,
        onPlaceDetected: (WeatherPlace) -> Unit
    ): WeatherPlace? {
        // A picked city stays put; the automatic mode always asks the device
        // again, so the weather follows the user instead of freezing on the
        // coordinates of the first fix.
        if(!settings.automatic) {
            val latitude = settings.latitude
            val longitude = settings.longitude

            if(latitude != null && longitude != null) {
                return WeatherPlace(
                    name = settings.locationName ?: "",
                    latitude = latitude,
                    longitude = longitude
                )
            }

            return null
        }

        // Only the device location is trusted here: an address lookup would
        // follow a VPN instead of the place the user is actually in.
        val coordinates = DeviceLocation.current(context)

        if(coordinates == null) {
            // The location switch may be off or there may be no fresh fix:
            // keep the weather on the last place the device reported instead
            // of dropping the whole page.
            val latitude = settings.latitude
            val longitude = settings.longitude

            if(latitude != null && longitude != null) {
                return WeatherPlace(
                    name = settings.locationName ?: "",
                    latitude = latitude,
                    longitude = longitude
                )
            }

            return null
        }

        val name = repository.resolvePlaceName(coordinates.first, coordinates.second)

        val place = WeatherPlace(
            name = name ?: "",
            latitude = coordinates.first,
            longitude = coordinates.second
        )

        onPlaceDetected(place)
        return place
    }
}
