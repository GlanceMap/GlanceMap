package com.glancemap.glancemapcompanionapp.map.location

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind.TRACK_START
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapPickedStartMarkerTest {
    @Test
    fun aPickedStartGetsAnSPinOnlyWhileAFeatureUsesIt() {
        val point = PhoneMapCoordinate(45.0, 6.0)

        assertEquals(PhoneMapPointSelectionMarker(TRACK_START, point), phoneMapPickedStartMarker(point, inUse = true))
        assertNull(phoneMapPickedStartMarker(point, inUse = false))
        assertNull(phoneMapPickedStartMarker(null, inUse = true))
    }
}
