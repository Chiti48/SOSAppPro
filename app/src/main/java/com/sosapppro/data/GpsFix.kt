package com.sosapppro.data

import android.annotation.SuppressLint
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Called only after location permission. GPS works without Wi-Fi/cellular, but may take time. */
@SuppressLint("MissingPermission")
suspend fun LocationManager.freshGps(notBefore: Long = 0L): Fix? = suspendCancellableCoroutine { continuation ->
    val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (!location.hasAccuracy() || location.time < notBefore) return
            removeUpdates(this)
            if (continuation.isActive) continuation.resume(Fix(location.latitude, location.longitude, location.accuracy, location.time))
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {
            removeUpdates(this)
            if (continuation.isActive) continuation.resume(null)
        }
        @Deprecated("Android legacy callback") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }
    continuation.invokeOnCancellation { removeUpdates(listener) }
    if (!isProviderEnabled(LocationManager.GPS_PROVIDER)) continuation.resume(null)
    else requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, listener, Looper.getMainLooper())
}
