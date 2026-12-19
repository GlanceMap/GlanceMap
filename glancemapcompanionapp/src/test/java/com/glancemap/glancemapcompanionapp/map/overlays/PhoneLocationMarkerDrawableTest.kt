package com.glancemap.glancemapcompanionapp.map.overlays

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneLocationMarkerDrawableTest {
    @Test
    fun dotShowsTheDirectionConeOnlyWhenTheCompassIsUsable() {
        assertEquals(
            R.drawable.map_location_marker_dot_compass,
            phoneLocationMarkerDrawable(PhoneMapMarkerStyle.DOT, compassRenderable = true),
        )
        assertEquals(
            R.drawable.map_location_marker_dot,
            phoneLocationMarkerDrawable(PhoneMapMarkerStyle.DOT, compassRenderable = false),
        )
    }

    @Test
    fun dotOnlyNeverShowsTheDirectionCone() {
        listOf(true, false).forEach { compass ->
            assertEquals(
                R.drawable.map_location_marker_dot,
                phoneLocationMarkerDrawable(PhoneMapMarkerStyle.DOT_ONLY, compassRenderable = compass),
            )
        }
    }

    @Test
    fun triangleIsUnchanged() {
        listOf(true, false).forEach { compass ->
            assertEquals(
                R.drawable.map_location_marker_triangle,
                phoneLocationMarkerDrawable(PhoneMapMarkerStyle.TRIANGLE, compassRenderable = compass),
            )
        }
    }
}
