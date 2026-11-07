package com.sosapppro

import android.Manifest.permission
import com.sosapppro.relay.requiredNearbyPermissions
import org.junit.Assert.assertEquals
import org.junit.Test

class NearbyPermissionsTest {
    @Test fun onlyPermissionsRequiredForDiscoveryGateTheRelay() {
        val coarse = setOf(permission.ACCESS_COARSE_LOCATION)
        val location = coarse + permission.ACCESS_FINE_LOCATION
        val bluetooth = setOf(permission.BLUETOOTH_SCAN, permission.BLUETOOTH_CONNECT, permission.BLUETOOTH_ADVERTISE)
        for (sdk in 26..36) {
            val expected = when (sdk) {
                in 26..28 -> coarse
                in 29..30 -> location
                in 31..32 -> location + bluetooth
                else -> bluetooth + permission.NEARBY_WIFI_DEVICES
            }
            assertEquals("API $sdk", expected, requiredNearbyPermissions(sdk).toSet())
        }
    }
}
