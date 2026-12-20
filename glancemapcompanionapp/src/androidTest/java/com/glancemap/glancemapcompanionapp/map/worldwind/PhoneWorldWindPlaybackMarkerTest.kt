package com.glancemap.glancemapcompanionapp.map.worldwind

import androidx.test.ext.junit.runners.AndroidJUnit4
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.render.image.ImageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneWorldWindPlaybackMarkerTest {
    @Test
    fun theFlyoverMarkerIsDrawnAfterEveryTrack() {
        val marker = phoneWorldWindPlaybackMarker(ImageSource.fromResource(1))

        assertTrue("tracks nearer the camera would cover it", marker.isAlwaysOnTop)
        assertFalse(marker.attributes.isDepthTest)
        assertEquals(AltitudeMode.CLAMP_TO_GROUND, marker.altitudeMode)
    }
}
