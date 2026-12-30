package com.glancemap.glancemapcompanionapp.map.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxToolPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxToolsSettings
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneMapNavigationDialog
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneMapNavigationRequest
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneMapNavigationTarget
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteActivityChoice
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteActivityMenu
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteOptions
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteToolsUiState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneWeightSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.routing.BRouterRoutePreset
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Each Hike | Bike of the phone app changes only what it sits over. */
@RunWith(AndroidJUnit4::class)
class PhoneActivityChoiceUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()
    private val routes by lazy { PhoneGpxToolPreferences(composeRule.activity) }
    private var before = PhoneActivityProfile.HIKE

    @Before
    fun startOnHike() {
        before = routes.lastRouteActivity() ?: PhoneActivityProfile.HIKE
        routes.saveLastRouteActivity(PhoneActivityProfile.HIKE)
    }

    @After
    fun restore() = routes.saveLastRouteActivity(before)

    @Test
    fun theProfileShowsTheWeightsThatCountForEachActivity() {
        var changes = 0
        show { PhoneWeightSettings(PhoneGeneralSettings(), onSettingsChanged = { changes += 1 }) }
        text(R.string.map_tools_settings_backpack_weight).assertIsDisplayed()
        text(R.string.map_tools_settings_luggage_weight).assertDoesNotExist()
        text(R.string.map_tools_settings_bike_weight).assertDoesNotExist()

        composeRule.onNodeWithTag("profile-weights-BIKE").performClick()

        text(R.string.map_tools_settings_backpack_weight).assertIsDisplayed()
        text(R.string.map_tools_settings_luggage_weight).assertIsDisplayed()
        text(R.string.map_tools_settings_luggage_weight_hint).assertIsDisplayed()
        text(R.string.map_tools_settings_bike_weight).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(0, changes) }
    }

    @Test
    fun routeCreationShowsForestAndAdvancedForHikesOnly() {
        show { PhoneGpxToolsSettings(onOpenAdvanced = {}) }
        text(R.string.phone_route_forest).assertIsDisplayed()

        composeRule.onNodeWithTag("route-creation-BIKE").performClick()

        text(R.string.phone_route_forest).assertDoesNotExist()
        text(R.string.phone_route_advanced_hike).assertDoesNotExist()
        // Looking at the bike settings is not a choice for the next route.
        assertEquals(PhoneActivityProfile.HIKE, routes.lastRouteActivity())
    }

    @Test
    fun aNewRouteShowsItsRouteTypeAndReportsTheOtherActivity() {
        val chosen = mutableListOf<PhoneActivityProfile>()
        val options = PhoneRouteOptions(preset = BRouterRoutePreset.BALANCED_HIKE)
        show { PhoneRouteActivityChoice(PhoneRouteToolsUiState(options = options)) { chosen += it } }
        composeRule.onNodeWithTag("route-tools-HIKE").assertIsSelected()
        composeRule.onNodeWithTag("route-tools-type").assertIsDisplayed()

        composeRule.onNodeWithTag("route-tools-BIKE").performClick()

        composeRule.runOnIdle { assertEquals(listOf(PhoneActivityProfile.BIKE), chosen) }
    }

    @Test
    fun theMapCardChoosesHikeOrBikeFromOneIcon() {
        val chosen = mutableListOf<PhoneActivityProfile>()
        show { PhoneRouteActivityMenu(PhoneRouteToolsUiState()) { chosen += it } }
        composeRule.onNodeWithTag("route-builder-BIKE").assertDoesNotExist()

        composeRule.onNodeWithTag("route-builder-activity").performClick()
        composeRule.onNodeWithTag("route-builder-HIKE").assertIsSelected()
        composeRule.onNodeWithTag("route-builder-BIKE").performClick()

        composeRule.runOnIdle { assertEquals(listOf(PhoneActivityProfile.BIKE), chosen) }
        composeRule.onNodeWithTag("route-builder-BIKE").assertDoesNotExist()
    }

    @Test
    fun navigateAsksForHikeOrBikeAndRemembersIt() {
        val started = mutableListOf<PhoneActivityProfile>()
        val target = PhoneMapNavigationTarget("Refuge du Lac", GeoPoint(45.0, 6.0))
        show {
            PhoneMapNavigationDialog(PhoneMapNavigationRequest(target, null), onDismiss = {}) { started += it }
        }
        composeRule.onNodeWithText("Refuge du Lac").assertIsDisplayed()

        composeRule.onNodeWithTag("navigate-BIKE").performClick()
        text(R.string.phone_rec_start).performClick()

        composeRule.runOnIdle { assertEquals(listOf(PhoneActivityProfile.BIKE), started) }
        assertEquals(PhoneActivityProfile.BIKE, routes.lastRouteActivity())
    }

    private fun show(content: @Composable () -> Unit) = composeRule.setContent { MaterialTheme { Column { content() } } }

    private fun text(id: Int) = composeRule.onNodeWithText(composeRule.activity.getString(id))
}
