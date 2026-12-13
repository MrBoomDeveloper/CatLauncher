package com.mrboomdev.catlauncher.data.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Reads the position of the device itself, used by the weather page.
 *
 * The fused provider of Google Play Services is preferred: it merges Wi-Fi,
 * cell and GPS fixes and is much more reliable than a single platform
 * provider. Devices without Play Services fall back to [LocationManager].
 *
 * Nothing here guesses the place from the network address: a VPN on the phone
 * or on the router would silently move the weather to another country.
 */
object DeviceLocation {
    private const val FIX_TIMEOUT_MS = 8_000L

    fun hasPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    /** Whether the system location switch is on for this user. */
    fun isLocationEnabled(context: Context): Boolean {
        val manager = context.getSystemService(LocationManager::class.java) ?: return false

        return if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ||
                @Suppress("DEPRECATION")
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }
    }

    private fun hasFinePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun current(context: Context): Pair<Double, Double>? {
        if(!hasPermission(context)) {
            return null
        }

        fusedLocation(context)?.let { return it }

        return platformLocation(context)
    }

    /** Fused fix, null when Play Services is missing or has no answer. */
    @SuppressLint("MissingPermission")
    private suspend fun fusedLocation(context: Context): Pair<Double, Double>? {
        val available = runCatching {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        }.getOrDefault(false)

        if(!available) {
            return null
        }

        val client = runCatching {
            LocationServices.getFusedLocationProviderClient(context)
        }.getOrNull() ?: return null

        val lastKnown = runCatching { await(client.lastLocation) }.getOrNull()

        if(lastKnown != null) {
            return lastKnown.latitude to lastKnown.longitude
        }

        val token = CancellationTokenSource()

        val fix = withTimeoutOrNull(FIX_TIMEOUT_MS) {
            runCatching {
                await(client.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    token.token
                ))
            }.getOrNull()
        }

        token.cancel()

        return fix?.let { location -> location.latitude to location.longitude }
    }

    /** Platform fallback for devices without Google Play Services. */
    @SuppressLint("MissingPermission")
    private suspend fun platformLocation(context: Context): Pair<Double, Double>? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null

        lastKnown(context, manager)?.let { location ->
            return location.latitude to location.longitude
        }

        val providers = buildList {
            add(LocationManager.NETWORK_PROVIDER)

            // GPS needs the fine permission, coarse alone cannot use it
            if(hasFinePermission(context)) {
                add(LocationManager.GPS_PROVIDER)
            }
        }.filter { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }

        for(provider in providers) {
            val location = withTimeoutOrNull(FIX_TIMEOUT_MS) {
                awaitLocation(context, manager, provider)
            }

            if(location != null) {
                return location.latitude to location.longitude
            }
        }

        return null
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(context: Context, manager: LocationManager): Location? {
        val providers = if(hasFinePermission(context)) {
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
        } else listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )

        return providers
            .mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }
            .maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    private suspend fun awaitLocation(
        context: Context,
        manager: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { continuation ->
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val signal = CancellationSignal()

            manager.getCurrentLocation(provider, signal, context.mainExecutor) { location ->
                if(continuation.isActive) {
                    continuation.resume(location)
                }
            }

            continuation.invokeOnCancellation { signal.cancel() }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if(continuation.isActive) {
                        continuation.resume(location)
                    }
                }

                override fun onProviderEnabled(provider: String) {}

                override fun onProviderDisabled(provider: String) {}

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }

            manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            continuation.invokeOnCancellation { manager.removeUpdates(listener) }
        }
    }

    private suspend fun await(task: Task<Location>): Location? {
        return suspendCancellableCoroutine { continuation ->
            task.addOnSuccessListener { location ->
                if(continuation.isActive) {
                    continuation.resume(location)
                }
            }.addOnFailureListener {
                if(continuation.isActive) {
                    continuation.resume(null)
                }
            }.addOnCanceledListener {
                if(continuation.isActive) {
                    continuation.resume(null)
                }
            }
        }
    }
}
