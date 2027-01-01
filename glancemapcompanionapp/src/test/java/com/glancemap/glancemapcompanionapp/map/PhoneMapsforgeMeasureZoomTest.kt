package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.mapsforge.phoneMapsforgeScaleChangedForMeasure
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class PhoneMapsforgeMeasureZoomTest {
    private val zoom15 = 2.0.pow(15)

    @Test
    fun scaleBeginWithoutAZoomChangeKeepsTheMeasurePress() {
        // Mapsforge reports a zoom event from onScaleBegin before the scale moves.
        assertFalse(phoneMapsforgeScaleChangedForMeasure(zoom15, zoom15))
        assertFalse(phoneMapsforgeScaleChangedForMeasure(zoom15, zoom15 * 2.0.pow(0.01)))
    }

    @Test
    fun aRealPinchInEitherDirectionCancelsIt() {
        assertTrue(phoneMapsforgeScaleChangedForMeasure(zoom15, zoom15 * 2.0.pow(0.1)))
        assertTrue(phoneMapsforgeScaleChangedForMeasure(zoom15, zoom15 / 2.0.pow(0.1)))
    }

    @Test
    fun anUnknownScaleNeverCancels() {
        assertFalse(phoneMapsforgeScaleChangedForMeasure(0.0, zoom15))
        assertFalse(phoneMapsforgeScaleChangedForMeasure(zoom15, -1.0))
    }
}
