package com.glancemap.glancemapcompanionapp.map.camera

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The very first start: the map is covered from the location question on, never showing the world view first. */
@RunWith(AndroidJUnit4::class)
class PhoneMapStartCoverUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var permission by mutableStateOf(false)
    private var expected by mutableStateOf(true)
    private var location by mutableStateOf<PhoneMapLocation?>(null)
    private var camera by mutableStateOf(defaultPhoneMapCamera)
    private var tracks: PhoneMapCoordinate? = null
    private val ui = mutableStateOf(PhoneMapUiState())
    private val fallback = mutableStateOf(PhoneMapStartupFallback.WAITING)

    @Test
    fun aYesKeepsTheCoverUntilTheMapShowsThePosition() {
        showStart()
        composeRule.mainClock.advanceTimeBy(60_000L)
        assertCovered(true)

        composeRule.runOnUiThread { permission = true }
        composeRule.mainClock.advanceTimeBy(5_000L)
        assertCovered(true)

        composeRule.runOnUiThread { location = PhoneMapLocation(46.0, 7.0, 5f, 1L) }
        composeRule.mainClock.advanceTimeBy(500L)
        assertCovered(true)
        composeRule.runOnIdle { assertEquals(false, requireNotNull(ui.value.cameraCommand).keepZoom) }

        composeRule.runOnUiThread { camera = PhoneMapCameraSnapshot(46.0, 7.0, 14.5) }
        composeRule.mainClock.advanceTimeBy(500L)
        assertCovered(false)
    }

    @Test
    fun aNoShowsTheWorldAtOnce() {
        showStart()
        composeRule.runOnUiThread { expected = false }
        composeRule.mainClock.advanceTimeBy(1_000L)

        assertCovered(false)
        composeRule.runOnIdle { assertNull(ui.value.cameraCommand) }
    }

    @Test
    fun aNoGoesToTheShownTracksAtAUsefulScale() {
        tracks = PhoneMapCoordinate(45.0, 6.0)
        showStart()
        composeRule.runOnUiThread { expected = false }
        composeRule.mainClock.advanceTimeBy(200L)

        composeRule.runOnIdle {
            val command = requireNotNull(ui.value.cameraCommand)
            assertEquals(tracks, command.target)
            assertEquals(false, command.keepZoom)
        }
    }

    private fun showStart() {
        composeRule.mainClock.autoAdvance = false
        val memory = mutableStateOf(PhoneMapStartCenterMemory())
        composeRule.setContent {
            val inputs =
                PhoneMapStartCenterInputs(
                    PhoneMapStartLocationInputs(true, location, false, permission, permission || expected),
                    PhoneMapStartCenterContext(true, "gpx=", tracks, tracks != null) { camera },
                )
            PhoneMapStartCenterEffects(inputs, ui, memory, fallback)
            PhoneMapStartCover(inputs, ui.value.mapMode, fallback.value)
        }
        composeRule.mainClock.advanceTimeBy(500L)
        assertCovered(true)
    }

    private fun assertCovered(covered: Boolean) {
        composeRule.onAllNodesWithTag("map-start-cover").assertCountEquals(if (covered) 1 else 0)
    }
}
