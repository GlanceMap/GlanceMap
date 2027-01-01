package com.glancemap.glancemapcompanionapp.map.maplibre

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapLibrePlaybackMarkerTest {
    @Test
    fun theMarkerReachesTheScreenInTheSameFrameAsTheCamera() {
        assertEquals(true, playbackMarkerSourceOptions()["synchronousUpdate"])
    }
}
