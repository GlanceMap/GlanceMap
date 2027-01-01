package com.glancemap.glancemapcompanionapp.map.routetools

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxToolOptions
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxToolPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.defaultPhoneHikeRouting
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.routing.BRouterRouteOutput
import com.glancemap.trailcore.routing.BRouterRoutePreset
import com.glancemap.trailcore.routing.BRouterRouteRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneRouteToolsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    /** Clears the models after each test, so none keeps running work. */
    private val viewModels = ViewModelStore()
    private val routePreferences = InMemorySharedPreferences()
    private val generalPreferences = InMemorySharedPreferences()
    private val requests = mutableListOf<BRouterRouteRequest>()
    private val saved = mutableListOf<BRouterRouteOutput>()
    private val savedActivities = mutableListOf<PhoneActivityProfile>()
    private val location = PhoneMapLocation(45.0, 6.0, accuracyMeters = 5f, fixElapsedRealtimeMillis = 0L)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
    }

    private fun model(): PhoneRouteToolsViewModel {
        val factory = viewModelFactory { initializer { newModel() } }
        return ViewModelProvider.create(viewModels, factory)[PhoneRouteToolsViewModel::class]
    }

    private fun newModel() =
        PhoneRouteToolsViewModel(
            PhoneRouteToolsDependencies(
                createRoute = { request ->
                    requests += request
                    BRouterRouteOutput("route.gpx", "Route", ByteArray(0), emptyList())
                },
                saveGeneratedRoute = { output, activity ->
                    saved += output
                    savedActivities += activity
                    RouteLibraryUiState(isLoading = false)
                },
                settings =
                    PhoneRouteToolsSettings(
                        general = PhoneGeneralSettingsPreferences(generalPreferences) { true },
                        routeTools = PhoneRouteToolsPreferences(routePreferences),
                    ),
                texts = PhoneRouteToolsTexts(text = { id -> "$id" }, textWith = { id, value -> "$id:$value" }),
                io = dispatcher,
            ),
        )

    @Test
    fun rememberedModeOpensNextTime() {
        val first = model()
        first.chooseMode(PhoneRouteCreationMode.POINT_A_TO_B)
        viewModels.clear()

        val next = model()
        next.openBuilder(emptyList())

        assertTrue(next.uiState.value.isOpen)
        assertEquals(PhoneRouteCreationMode.POINT_A_TO_B, next.uiState.value.mode)
    }

    @Test
    fun builderUsesTheGpxCreationChoices() {
        val hike = defaultPhoneHikeRouting.copy(considerForest = true)
        PhoneGpxToolPreferences(routePreferences).save(
            PhoneActivityProfile.HIKE,
            PhoneGpxToolOptions(BRouterRoutePreset.CUSTOM_HIKE, allowFerries = true, hike = hike),
        )
        val model = model()
        model.chooseMode(PhoneRouteCreationMode.POINT_A_TO_B)

        val options = model.uiState.value.options
        assertEquals(BRouterRoutePreset.CUSTOM_HIKE, options.preset)
        assertTrue(options.allowFerries)
        assertEquals(hike, options.hike)
    }

    @Test
    fun changingGpxCreationWhileARouteIsOpenRoutesItAgain() =
        runTest(dispatcher) {
            val model = model()
            model.chooseMode(PhoneRouteCreationMode.MULTI_POINT_CHAIN)
            model.selectMapPoint(GeoPoint(45.0, 6.0))
            model.selectMapPoint(GeoPoint(45.01, 6.01))
            advanceUntilIdle()
            val routed = requests.size

            // Settings > GPX creation, open beside the route: a hike tuning value and online routing.
            val gpxTools = PhoneGpxToolPreferences(routePreferences)
            val saved = gpxTools.load(PhoneActivityProfile.HIKE)
            gpxTools.save(PhoneActivityProfile.HIKE, saved.copy(hike = saved.hike.copy(considerForest = true)))
            advanceUntilIdle()
            assertTrue(model.uiState.value.options.hike.considerForest)
            assertTrue(requests.size > routed)
            assertTrue(requests.last().customHikeParams?.considerForest == true)

            PhoneGeneralSettingsPreferences(generalPreferences) { true }.setOnlineRoutingEnabled(false)
            assertFalse(model.uiState.value.onlineRouting)
        }

    @Test
    fun aRideIsRoutedAgainSavedAsOneAndRememberedForTheNextRoute() =
        runTest(dispatcher) {
            val gpxTools = PhoneGpxToolPreferences(routePreferences)
            gpxTools.save(PhoneActivityProfile.BIKE, PhoneGpxToolOptions(BRouterRoutePreset.BIKE_MTB))
            val model = model()
            model.chooseMode(PhoneRouteCreationMode.MULTI_POINT_CHAIN)
            assertEquals(PhoneActivityProfile.HIKE, model.uiState.value.activity)
            model.selectMapPoint(GeoPoint(45.0, 6.0))
            model.selectMapPoint(GeoPoint(45.01, 6.01))
            advanceUntilIdle()

            model.chooseActivity(PhoneActivityProfile.BIKE)
            advanceUntilIdle()
            assertEquals(BRouterRoutePreset.BIKE_MTB, model.uiState.value.options.preset)
            assertEquals(BRouterRoutePreset.BIKE_MTB, requests.last().preset)
            // The hike route type stays as it was.
            assertEquals(BRouterRoutePreset.BALANCED_HIKE, gpxTools.load(PhoneActivityProfile.HIKE).preset)

            model.chooseMode(PhoneRouteCreationMode.COORDINATES)
            model.updateCoordinates("45.5", "6.5")
            model.create(location)
            advanceUntilIdle()
            assertEquals(listOf(PhoneActivityProfile.BIKE), savedActivities)

            viewModels.clear()
            val next = model()
            next.openBuilder(emptyList())
            assertEquals(PhoneActivityProfile.BIKE, next.uiState.value.activity)
        }

    @Test
    fun aFirstNewRouteStartsOnTheActivityTheAppWasUsedWithBefore() {
        val general = PhoneGeneralSettingsPreferences(generalPreferences) { true }
        general.save(general.load().copy(recordingActivity = PhoneActivityProfile.BIKE))
        val model = model()

        model.openBuilder(emptyList())
        assertEquals(PhoneActivityProfile.BIKE, model.uiState.value.activity)

        // From the first choice on, Record's own switch no longer changes it.
        model.chooseActivity(PhoneActivityProfile.HIKE)
        model.openBuilder(emptyList())
        assertEquals(PhoneActivityProfile.HIKE, model.uiState.value.activity)
    }

    @Test
    fun aRouteToChangeBringsItsOwnActivity() {
        val points = listOf(TrailPoint(GeoPoint(45.0, 6.0)), TrailPoint(GeoPoint(45.01, 6.01)))
        val hike = PhoneMapGpxItem("hike", "Hike", PhoneMapGpxTrack("hike", points), enabled = true)
        val track = PhoneMapGpxTrack("ride", points)
        val ride = PhoneMapGpxItem("ride", "Ride", track, enabled = true, activity = PhoneActivityProfile.BIKE)
        val model = model()
        model.openBuilder(listOf(hike, ride))
        model.chooseMode(PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION)

        model.selectRoute("ride")
        assertEquals(PhoneActivityProfile.BIKE, model.uiState.value.activity)
        model.selectRoute("hike")
        assertEquals(PhoneActivityProfile.HIKE, model.uiState.value.activity)
        // Changing a ride is not a choice for the next new route.
        assertEquals(null, PhoneGpxToolPreferences(routePreferences).lastRouteActivity())
    }

    @Test
    fun onlineRoutingChoiceIsSaved() {
        val model = model()
        model.chooseMode(PhoneRouteCreationMode.POINT_A_TO_B)
        model.setOnlineRouting(false)

        assertFalse(model.uiState.value.onlineRouting)
        assertFalse(PhoneGeneralSettingsPreferences(generalPreferences) { true }.isOnlineRoutingEnabled())
    }

    @Test
    fun invalidCoordinatesAreRefusedWithoutRouting() =
        runTest(dispatcher) {
            val model = model()
            model.chooseMode(PhoneRouteCreationMode.COORDINATES)
            model.updateCoordinates("95", "7")
            model.create(location)
            advanceUntilIdle()

            assertEquals("${R.string.route_tools_enter_a_valid_latitude_between_90_and}", model.uiState.value.message)
            assertTrue(requests.isEmpty())
            assertTrue(saved.isEmpty())
        }

    @Test
    fun coordinatesTypedWithADecimalCommaAreAccepted() =
        runTest(dispatcher) {
            val model = model()
            model.chooseMode(PhoneRouteCreationMode.COORDINATES)
            model.updateCoordinates("45,5", "6,5")
            model.create(location)
            advanceUntilIdle()

            assertEquals(1, requests.size)
        }

    @Test
    fun validCoordinatesRouteFromTheLocationAndSave() =
        runTest(dispatcher) {
            val model = model()
            model.chooseMode(PhoneRouteCreationMode.COORDINATES)
            model.updateCoordinates("45.5", "6.5")
            model.create(location)
            advanceUntilIdle()

            assertEquals(1, requests.size)
            assertEquals(1, saved.size)
            val newGpx = "${R.string.route_tools_new_gpx}"
            assertEquals("${R.string.route_tools_route_saved_value}:$newGpx", model.uiState.value.message)
            assertFalse(model.uiState.value.isRouting)
        }
}
