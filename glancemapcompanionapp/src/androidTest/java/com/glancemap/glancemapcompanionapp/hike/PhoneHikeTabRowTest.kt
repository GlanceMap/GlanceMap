package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastRepository
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceEtaConfig
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.IOException

/** The selected tab is brought into view, also when tabs open and change faster than a scroll could follow. */
class PhoneHikeTabRowTest {
    @get:Rule val compose = createComposeRule()

    private val directory =
        File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "tab-row-${System.nanoTime()}")
    private val routes =
        (1..8).map { number ->
            val points = listOf(TrailPoint(GeoPoint(45.0, 6.0)), TrailPoint(GeoPoint(45.01, 6.0)))
            val trackId = "gpx/route-$number"
            val id = phoneHikeRouteId(trackId, points, 0.0)
            PhoneHikeRoute(id, trackId, "Route $number", points, 0.0, TrailGuidanceEtaConfig(flatSpeedMps = 1.2))
        }
    private lateinit var controller: PhoneHikeViewModel

    @Before
    fun setUp() {
        val store = PhoneHikeStore(directory)
        routes.forEach(store::saveRoute)
        store.save(
            PhoneHikeWorkspaceData(
                previewTabs = routes.map { PhoneHikePreviewTab(it.id, it.title) },
                previewSelected = true,
                selectedPreviewTabId = routes.last().id,
            ),
        )
        controller = PhoneHikeViewModel(dependencies(store))
        compose.setContent { MaterialTheme { PhoneHikeTabRow(controller, PhoneHikeTabActions({}, {}, false, {})) } }
        compose.waitUntil(5_000) { controller.state.value.ready }
    }

    @After
    fun tearDown() {
        controller.viewModelScope.cancel()
        directory.deleteRecursively()
    }

    @Test
    fun openingFindTrailsFromTheLastTabShowsItsTab() {
        compose.onNodeWithText("Route 8").assertIsDisplayed()

        compose.runOnIdle { controller.openTrails() }

        compose.onNodeWithTag("hike-trails-tab").assertIsDisplayed()
    }

    @Test
    fun switchingTabsBeforeTheRowSettlesEndsOnTheLastChoice() {
        compose.mainClock.autoAdvance = false
        repeat(20) { turn ->
            compose.runOnUiThread {
                if (turn % 2 == 0) controller.openTrails() else controller.selectTab(routes.last().id)
            }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.autoAdvance = true

        compose.onNodeWithText("Route 8").assertIsDisplayed()
    }

    private fun dependencies(store: PhoneHikeStore) =
        PhoneHikeDependencies(
            store = store,
            routes =
                PhoneHikeRouteSource(
                    loadLibraryRoutes = { emptyList() },
                    readLibraryRoutePoints = { _, _ -> emptyList() },
                    loadGuidanceDraft = { null },
                    activityOf = { PhoneActivityProfile.HIKE },
                ),
            defaults =
                PhoneHikeDefaults(
                    loadGpxSettings = { PhoneMapGpxSettings() },
                    loadGeneralSettings = { PhoneGeneralSettings() },
                    breakName = { "Break" },
                    checkpointName = { number -> "Checkpoint $number" },
                ),
            weatherRepository =
                WeatherForecastRepository(
                    provider =
                        object : WeatherForecastProvider {
                            override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast = throw IOException("offline")
                        },
                    captureLog = {},
                ),
            stopGuidance = {},
        )
}
