package com.glancemap.glancemapcompanionapp.map.popups

import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeRouteModel
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.hike.hikeRoute
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapPlaceOverlayInputsTest {
    private val withRoute = PhoneHikeUiState(model = PhoneHikeRouteModel(hikeRoute()))

    @Test
    fun checkpointsAreOfferedOnlyWhenTheActivityRouteIsOnTheMap() {
        assertTrue(inputs(withRoute, routeOnMap = true).checkpointsAvailable)
        assertFalse(inputs(withRoute, routeOnMap = false).checkpointsAvailable)
        assertFalse(inputs(PhoneHikeUiState(), routeOnMap = true).checkpointsAvailable)
    }

    private fun inputs(
        hike: PhoneHikeUiState,
        routeOnMap: Boolean,
    ) = PhoneMapPlaceOverlayInputs(
        isMetric = true,
        hikeController = null,
        hike = hike,
        camera = { defaultPhoneMapCamera },
        viewport = { IntSize(400, 400) },
        routeOnMap = routeOnMap,
    )
}
