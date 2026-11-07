package com.sosapppro.relay

import android.Manifest.permission
import android.annotation.SuppressLint
import android.os.Build

@SuppressLint("InlinedApi") // Permission names are constants. The SDK argument selects which ones to request.
internal fun requiredNearbyPermissions(sdk: Int = Build.VERSION.SDK_INT): List<String> = buildList {
    if (sdk <= 32) add(permission.ACCESS_COARSE_LOCATION)
    if (sdk in 29..32) add(permission.ACCESS_FINE_LOCATION)
    if (sdk >= 31) {
        add(permission.BLUETOOTH_SCAN)
        add(permission.BLUETOOTH_CONNECT)
        add(permission.BLUETOOTH_ADVERTISE)
    }
    if (sdk >= 33) add(permission.NEARBY_WIFI_DEVICES)
}
