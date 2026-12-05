package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapLiveElevationInputs
import com.glancemap.glancemapcompanionapp.map.overlays.rememberPhoneMapLiveElevation
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapLiveElevationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun nearbyGpsAltitudeIsShownAndClearedWhenLiveElevationIsDisabled() {
        val point = PhoneMapCoordinate(45.0, 6.0)
        val position = PhoneMapLiveMetricsPosition(target = point, userScreenPoint = null)
        val location = PhoneMapLocation(45.0, 6.0, 5f, 1L, altitudeMeters = 100.0)
        val offline = PhoneElevationRepository(emptyList())
        val online = PhoneOnlineElevationRepository(fetchTile = { null })
        var inputs by mutableStateOf(PhoneMapLiveElevationInputs(true, true, false, true, 0L))
        composeRule.setContent {
            val elevation = rememberPhoneMapLiveElevation(inputs, position, location, offline, online)
            Text(elevation?.toString() ?: "no elevation")
        }

        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("100.0").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("100.0").assertIsDisplayed()
        composeRule.runOnIdle { inputs = inputs.copy(liveElevationEnabled = false) }
        composeRule.onNodeWithText("no elevation").assertIsDisplayed()
    }
}
