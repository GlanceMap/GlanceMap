package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainViewportEffect
import com.glancemap.glancemapcompanionapp.map.worldwind.phoneWorldWindPoiViewport
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapTerrainViewportEffectTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun movingCameraCancelsPreviousViewportAndHiddenPoisDoNotRefresh() {
        var camera by mutableStateOf(defaultPhoneMapCamera)
        var visible by mutableStateOf(true)
        val published = mutableListOf<PhoneMapViewport>()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            PhoneMapTerrainViewportEffect(
                camera = camera,
                visible = visible,
                currentCamera = { camera },
                poisVisible = { visible },
                onViewportChanged = { published.add(it) },
            )
        }
        composeRule.mainClock.advanceTimeBy(150)
        val latest = defaultPhoneMapCamera.copy(latitude = 40.0, longitude = 7.0)
        composeRule.runOnUiThread { camera = latest }
        composeRule.mainClock.advanceTimeBy(150)
        composeRule.runOnIdle { assertEquals(emptyList<PhoneMapViewport>(), published) }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.runOnIdle { assertEquals(listOf(phoneWorldWindPoiViewport(latest)), published) }

        composeRule.runOnUiThread {
            visible = false
            camera = latest.copy(latitude = 41.0)
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.runOnIdle { assertEquals(1, published.size) }
    }
}
