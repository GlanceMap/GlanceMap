package com.glancemap.glancemapcompanionapp.map.source

import android.hardware.SensorManager
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassState
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapMarkerTrustTest {
    private val fix = PhoneMapLocation(46.0, 7.0, 5f, fixElapsedRealtimeMillis = 90_000L)
    private val compass =
        PhoneCompassState(
            headingDegrees = 90f,
            isRenderable = true,
            accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
            hasSample = true,
            sampleElapsedRealtimeMillis = 95_000L,
        )

    @Test
    fun theCompassGetsOldBeforeTheFix() {
        assertEquals(PhoneMapMarkerTrust(true, true), trustAt(95_000L))
        assertEquals(96_501L, nextChangeAfter(95_000L))

        assertEquals(PhoneMapMarkerTrust(true, true), trustAt(96_500L))
        assertEquals(PhoneMapMarkerTrust(true, false), trustAt(96_501L))
        assertEquals(100_001L, nextChangeAfter(96_501L))

        assertEquals(PhoneMapMarkerTrust(true, false), trustAt(100_000L))
        assertEquals(PhoneMapMarkerTrust(false, false), trustAt(100_001L))
        assertNull(nextChangeAfter(100_001L))
    }

    @Test
    fun aNewSampleOnlyMovesTheNextCheck() {
        val later = compass.copy(headingDegrees = 200f, sampleElapsedRealtimeMillis = 95_060L)

        assertEquals(trustAt(95_060L), phoneMapMarkerTrust(fix, INTERVAL, later, 95_060L))
        assertEquals(96_561L, nextPhoneMapMarkerTrustChangeMillis(fix, INTERVAL, later, 95_060L))
    }

    @Test
    fun nothingToTrustNeedsNoCheck() {
        assertEquals(
            PhoneMapMarkerTrust(false, false),
            phoneMapMarkerTrust(null, INTERVAL, PhoneCompassState(), 95_000L),
        )
        assertNull(nextPhoneMapMarkerTrustChangeMillis(null, INTERVAL, PhoneCompassState(), 95_000L))
    }

    private fun trustAt(now: Long) = phoneMapMarkerTrust(fix, INTERVAL, compass, now)

    private fun nextChangeAfter(now: Long) = nextPhoneMapMarkerTrustChangeMillis(fix, INTERVAL, compass, now)

    private companion object {
        const val INTERVAL = 2_000L
    }
}
