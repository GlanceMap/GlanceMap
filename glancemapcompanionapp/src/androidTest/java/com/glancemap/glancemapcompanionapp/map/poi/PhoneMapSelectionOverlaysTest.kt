package com.glancemap.glancemapcompanionapp.map.poi

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapSelectionOverlaysTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun weatherUsesThePointerAndSearchHidesItWithTheWeatherCard() {
        val point = PhoneMapCoordinate(46.0, 7.0)
        var searchOpen by mutableStateOf(false)
        val events = mutableListOf<String>()
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneMapSelectionOverlays(
                        state = PhoneMapSelectionOverlayState(false, true, searchOpen, false, false, false, { point }),
                        actions = PhoneMapSelectionOverlayActions({}, {}, { events += "weather:$it" }, {}),
                    )
                }
            }
        }
        val context = compose.activity
        val pointer = compose.onNodeWithContentDescription(context.getString(R.string.map_pointer_content_description))
        pointer.assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.weather_choose_location)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.discovery_use_center)).performClick()
        compose.runOnIdle {
            assertEquals(listOf("weather:$point"), events)
            searchOpen = true
        }
        pointer.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.weather_choose_location)).assertDoesNotExist()
        compose.runOnIdle { searchOpen = false }
        pointer.assertIsDisplayed()
    }

    @Test
    fun searchHidesThePointerAndThePoiPromptUntilItCloses() {
        val point = PhoneMapCoordinate(46.0, 7.0)
        var searchOpen by mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneMapSelectionOverlays(
                        state = PhoneMapSelectionOverlayState(false, false, searchOpen, true, false, true, { point }),
                        actions = PhoneMapSelectionOverlayActions({}, {}, {}, {}),
                    )
                }
            }
        }
        val context = compose.activity
        val pointer = compose.onNodeWithContentDescription(context.getString(R.string.map_pointer_content_description))
        pointer.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.map_poi_use_pointer)).assertDoesNotExist()
        compose.runOnIdle { searchOpen = false }
        pointer.assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.map_poi_use_pointer)).assertIsDisplayed()
    }

    @Test
    fun terrainHidesWeatherPointerButStillAllowsPoiSelection() {
        val point = PhoneMapCoordinate(46.0, 7.0)
        var poiCreation by mutableStateOf(false)
        var selected: PhoneMapCoordinate? = null
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneMapSelectionOverlays(
                        state = PhoneMapSelectionOverlayState(true, true, false, true, true, poiCreation, { point }),
                        actions = PhoneMapSelectionOverlayActions({ selected = it }, {}, {}, {}),
                    )
                }
            }
        }
        val context = compose.activity
        val pointer = compose.onNodeWithContentDescription(context.getString(R.string.map_pointer_content_description))
        pointer.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.weather_choose_location)).assertDoesNotExist()
        compose.runOnIdle { poiCreation = true }
        pointer.assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.map_poi_use_pointer)).performClick()
        compose.runOnIdle { assertEquals(point, selected) }
    }
}
