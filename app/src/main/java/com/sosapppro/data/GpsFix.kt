package com.sosapppro.data

import android.annotation.SuppressLint
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** Ignore stale callbacks before completing the request, so a fresh update can still arrive. */
internal fun Location.usableFix(notBefore: Long = 0L, maxAgeMillis: Long = 30_000L): Fix? {
    val age = System.currentTimeMillis() - time
    val elapsedAge = SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos
    if (!hasAccuracy() || !accuracy.isFinite() || accuracy < 0 || time < notBefore ||
        age !in 0..maxAgeMillis || elapsedRealtimeNanos <= 0 || elapsedAge !in 0..maxAgeMillis * 1_000_000 ||
        !latitude.isFinite() || latitude !in -90.0..90.0 || !longitude.isFinite() || longitude !in -180.0..180.0) return null
    return Fix(latitude, longitude, accuracy, time)
}

/** Foreground one-shot lookup. GPS remains available offline; network/fused can help indoors. */
@SuppressLint("MissingPermission")
suspend fun LocationManager.freshLocation(notBefore: Long = 0L): Fix? = withContext(Dispatchers.Main.immediate) {
    val providers = getProviders(true).filter { it in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused") }
    val cached = providers.mapNotNull { provider ->
        try { getLastKnownLocation(provider)?.usableFix(notBefore) }
        catch (_: SecurityException) { null }
        catch (_: IllegalArgumentException) { null }
    }.maxByOrNull { it.capturedAt }
    if (cached != null) return@withContext cached
    var listener: LocationListener? = null
    try {
        suspendCancellableCoroutine<Fix?> { continuation ->
            val activeProviders = providers.toMutableSet()
            val callback = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    val fix = location.usableFix(notBefore) ?: return
                    if (continuation.isActive) continuation.resume(fix)
                }
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {
                    activeProviders.remove(provider)
                    if (activeProviders.isEmpty() && continuation.isActive) continuation.resume(null)
                }
                @Deprecated("Android legacy callback")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }
            listener = callback
            for (provider in providers) {
                try { requestLocationUpdates(provider, 1_000L, 0f, callback, Looper.getMainLooper()) }
                catch (_: SecurityException) { activeProviders.remove(provider) }
                catch (_: IllegalArgumentException) { activeProviders.remove(provider) }
            }
            if (activeProviders.isEmpty() && continuation.isActive) continuation.resume(null)
        }
    } finally {
        // Main-thread cleanup also runs on timeout/cancellation, after registration has finished.
        listener?.let { removeUpdates(it) }
    }
}
