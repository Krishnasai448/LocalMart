package com.example.utils

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.example.data.models.UserLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Free native Android location helper (uses LocationManager + optional Geocoder).
 * Zero paid Google Maps APIs or billing required.
 */
object LocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun getLastKnownLocation(context: Context): UserLocation? = withContext(Dispatchers.IO) {
        if (!hasLocationPermission(context)) return@withContext null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext null

        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (p in providers) {
            try {
                if (!manager.isProviderEnabled(p)) continue
                val loc = manager.getLastKnownLocation(p) ?: continue
                if (best == null || loc.accuracy < best.accuracy) {
                    best = loc
                }
            } catch (_: SecurityException) {
                return@withContext null
            } catch (_: Exception) {
                // try next provider
            }
        }
        val chosen = best ?: return@withContext null
        reverseGeocode(context, chosen.latitude, chosen.longitude)
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocode(context: Context, lat: Double, lon: Double): UserLocation {
        return try {
            if (!Geocoder.isPresent()) {
                return UserLocation(latitude = lat, longitude = lon, isGps = true)
            }
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            val addr = addresses?.firstOrNull()
            UserLocation(
                state = addr?.adminArea.orEmpty(),
                city = addr?.locality ?: addr?.subAdminArea.orEmpty(),
                locality = addr?.subLocality ?: addr?.featureName.orEmpty(),
                latitude = lat,
                longitude = lon,
                isGps = true
            )
        } catch (_: Exception) {
            UserLocation(latitude = lat, longitude = lon, isGps = true)
        }
    }
}
