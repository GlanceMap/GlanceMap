package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneWorldWindAccuracyCircleTest {
    private val fix =
        PhoneMapLocation(
            latitude = 46.5,
            longitude = 8.1,
            accuracyMeters = 20f,
            fixElapsedRealtimeMillis = 1_000L,
        )
    private val enabled = PhoneMapSettings(gpsAccuracyCircleEnabled = true)

    @Test
    fun theCircleIsCentredOnTheFixWithItsAccuracy() {
        assertEquals(PhoneWorldWindAccuracyCircle(46.5, 8.1, 20f), phoneWorldWindAccuracyCircle(fix, enabled))
    }

    @Test
    fun aNewTimestampAloneKeepsTheSameCircle() {
        // The layer rebuilds its shape only when this value changes.
        assertEquals(
            phoneWorldWindAccuracyCircle(fix, enabled),
            phoneWorldWindAccuracyCircle(fix.copy(fixElapsedRealtimeMillis = 2_000L, altitudeMeters = 900.0), enabled),
        )
    }

    @Test
    fun nothingIsDrawnWhenOffOrWithoutAnAccuracy() {
        assertNull(phoneWorldWindAccuracyCircle(fix, PhoneMapSettings()))
        assertNull(phoneWorldWindAccuracyCircle(null, enabled))
        assertNull(phoneWorldWindAccuracyCircle(fix.copy(accuracyMeters = null), enabled))
        assertNull(phoneWorldWindAccuracyCircle(fix.copy(accuracyMeters = 0f), enabled))
    }
}
