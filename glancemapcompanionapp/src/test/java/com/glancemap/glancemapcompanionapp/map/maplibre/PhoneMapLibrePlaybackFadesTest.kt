package com.glancemap.glancemapcompanionapp.map.maplibre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.maplibre.android.style.layers.TransitionOptions

class PhoneMapLibrePlaybackFadesTest {
    @Test
    fun aFlyoverTurnsOffOnlyPlacementFades() {
        val earlier = TransitionOptions(300, 40, true)

        val during = earlier.withoutPlacementFades()

        assertFalse(during.isEnablePlacementTransitions)
        assertEquals(300, during.duration)
        assertEquals(40, during.delay)
    }
}
