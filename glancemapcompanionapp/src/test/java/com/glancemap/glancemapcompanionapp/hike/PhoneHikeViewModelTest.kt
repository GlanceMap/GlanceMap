package com.glancemap.glancemapcompanionapp.hike

import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceRouteDraft
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState
import com.glancemap.glancemapcompanionapp.map.guidance.buildPhoneGuidanceSession
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.glancemapcompanionapp.routes.TripPlanDay
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastRepository
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceEtaConfig
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneHikeViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var directory: File
    private val route =
        RouteLibraryRoute(
            id = "lake-loop",
            displayName = "Lake loop",
            storedFileName = "lake-loop.gpx",
            importedAtMillis = 1L,
            summary = RouteLibrarySummary(1_100.0, 0.0, 0.0, 900.0, 0, 1_100.0, 0.0),
        )
    private val ridge = route.copy(id = "ridge", displayName = "Ridge", storedFileName = "ridge.gpx")
    private val lake = route.copy(id = "lake", displayName = "Lake", storedFileName = "lake.gpx")
    private val points = listOf(TrailPoint(GeoPoint(45.0, 6.0)), TrailPoint(GeoPoint(45.01, 6.0)))
    private var guidanceDraft: PhoneGuidanceRouteDraft? = null

    /** What the Library says about every GPX. */
    private var libraryActivity = PhoneActivityProfile.HIKE
    private val viewModels = mutableListOf<PhoneHikeViewModel>()
    private val routeReads = mutableListOf<Pair<String, TripPlanDay?>>()
    private val forecastRequests = mutableListOf<WeatherForecastLocation>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState())
        directory = createTempDirectory(prefix = "phone-hike-vm-").toFile()
    }

    @After
    fun tearDown() {
        // Stop every view model's guidance collector before the shared store is reset and Main goes away.
        viewModels.forEach { it.viewModelScope.cancel() }
        PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState())
        Dispatchers.resetMain()
        directory.deleteRecursively()
    }

    @Test
    fun anEmptyStoreLoadsReadyWithoutAnActiveActivity() {
        val viewModel = tracked(dependencies())

        val state = viewModel.state.value
        assertTrue(state.ready)
        assertFalse(state.loading)
        assertNull(state.data.activeId)
        assertNull(state.model)
        assertNull(state.message)
    }

    @Test
    fun aLibraryRouteIsReadThroughTheDependenciesAndOpensAsAPlainTab() {
        val viewModel = tracked(dependencies())

        viewModel.open(route)

        val state = viewModel.state.value
        assertEquals(listOf(route.id to null), routeReads)
        val model = state.model!!
        assertEquals("Lake loop", model.route.title)
        assertEquals(model.route.id, state.data.selectedId)
        assertNull(state.data.activeId)
        assertFalse(state.loading)
        assertNull(state.message)
    }

    @Test
    fun aRouteIsPacedWithItsLibraryChoiceUntilItsOwnSwitchHereIsUsed() {
        val viewModel = tracked(dependencies())
        val activity = {
            viewModel.state.value.model
                ?.route
                ?.etaConfig
                ?.activityProfile
        }
        libraryActivity = PhoneActivityProfile.BIKE
        viewModel.open(route)
        assertEquals("BIKE", activity())

        // Changed in the Library and opened again.
        libraryActivity = PhoneActivityProfile.HIKE
        viewModel.open(route)
        assertEquals("HIKE", activity())

        viewModel.setActivity(PhoneActivityProfile.BIKE)
        viewModel.open(route)
        assertEquals("BIKE", activity())
    }

    @Test
    fun aTripDayNamesItsTabAndFollowsTheTripUntilTheGpxIsOpenedItself() {
        val viewModel = tracked(dependencies())
        val day = TripPlanDay(id = "day", dayNumber = 1, routeId = route.id, plannedDate = "2026-12-08")

        viewModel.openTripDay(day, route)
        val id =
            viewModel.state.value.data.selectedId!!
        assertEquals(PhoneHikeTabDay(1, "2026-12-08"), viewModel.state.value.data.tabDays[id])

        viewModel.nameTripDayTab(id, day.copy(dayNumber = 2, name = "Ridge"))
        assertEquals(PhoneHikeTabDay(2, "2026-12-08", "Ridge"), viewModel.state.value.data.tabDays[id])

        viewModel.open(route)
        assertTrue(
            viewModel.state.value.data.tabDays
                .isEmpty(),
        )
    }

    @Test
    fun aBreakDraftUsesTheInjectedDefaultName() {
        val viewModel = tracked(dependencies())
        viewModel.open(route)

        viewModel.beginBreak()

        val draft = viewModel.state.value.checkpointDraft!!
        assertEquals("Break", draft.name)
        assertTrue(draft.isBreak)
    }

    @Test
    fun weatherThatCannotLoadShowsUnavailableAndStopsLoading() {
        val viewModel = tracked(dependencies())
        viewModel.open(route)

        viewModel.loadWeather()

        val state = viewModel.state.value
        assertTrue(forecastRequests.isNotEmpty())
        assertEquals(R.string.hike_weather_unavailable, state.message)
        assertFalse(state.weatherLoading)
        assertTrue(state.weather.isEmpty())
    }

    @Test
    fun startingPhoneGuidanceMakesItsRouteActiveAndMovesItFirst() {
        val viewModel = tracked(dependencies())
        val ids = listOf(route, ridge, lake).map { viewModel.open(it) }

        guide(viewModel, ids[2])

        val data = viewModel.state.value.data
        assertEquals(ids[2], data.activeId)
        assertEquals(listOf(ids[2], ids[0], ids[1]), data.openRouteIds)
        assertEquals(ids[2], data.selectedId)
    }

    @Test
    fun sendingToTheWatchWithoutGuidanceMakesTheTabActiveAtOnce() {
        val viewModel = tracked(dependencies())
        val first = viewModel.open(route)
        val second = viewModel.open(ridge)

        viewModel.requestActivate()
        assertEquals(second, viewModel.state.value.data.activeId)
        viewModel.selectTab(first)
        viewModel.requestActivate()

        val state = viewModel.state.value
        assertEquals(first, state.data.activeId)
        assertEquals(listOf(first, second), state.data.openRouteIds)
        assertNull(state.pendingActive)
    }

    @Test
    fun switchingTheActiveActivityWhileGuidedAsksBeforeStoppingGuidance() {
        var stops = 0
        val viewModel =
            tracked(
                dependencies {
                    stops++
                    PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState())
                },
            )
        val guided = viewModel.open(route)
        val other = viewModel.open(ridge)
        guide(viewModel, guided)
        viewModel.selectTab(other)

        viewModel.requestActivate()
        assertEquals(PhoneHikePendingActive(other), viewModel.state.value.pendingActive)
        assertEquals(guided, viewModel.state.value.data.activeId)
        viewModel.dismissActivation()
        assertNull(viewModel.state.value.pendingActive)
        assertEquals(0, stops)

        viewModel.requestActivate()
        viewModel.confirmActivation()

        val state = viewModel.state.value
        assertEquals(1, stops)
        assertEquals(other, state.data.activeId)
        assertEquals(listOf(other, guided), state.data.openRouteIds)
        assertNull(state.pendingActive)
        assertNull(state.guidanceStartRequest)
    }

    @Test
    fun startOnAnotherTabWhileGuidedStopsTheOldGuidanceThenAsksTheHostToStart() {
        val viewModel = tracked(dependencies { PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState()) })
        val guided = viewModel.open(route)
        val other = viewModel.open(ridge)
        guide(viewModel, guided)
        viewModel.selectTab(other)

        viewModel.requestActivate(startGuidance = true)
        assertEquals(PhoneHikePendingActive(other, startGuidance = true), viewModel.state.value.pendingActive)
        viewModel.confirmActivation()

        assertEquals(other, viewModel.state.value.data.activeId)
        assertEquals(other, viewModel.state.value.guidanceStartRequest)
        viewModel.consumeGuidanceStart()
        assertNull(viewModel.state.value.guidanceStartRequest)
    }

    @Test
    fun aTrailOpenedFromFindTrailsKeepsThatTabAndStartsNothing() {
        val viewModel = tracked(dependencies())
        viewModel.openTrails()
        viewModel.openNewTab(PhoneLibraryItem.Gpx(route))

        val state = viewModel.state.value
        assertNotNull(state.data.selectedId)
        assertTrue(state.data.trailsOpen)
        assertNull(state.data.activeId)
        assertNull(state.guidanceStartRequest)
    }

    @Test
    fun theGuidedTabSentAgainDoesNotAsk() {
        val viewModel = tracked(dependencies())
        val guided = viewModel.open(route)
        guide(viewModel, guided)

        viewModel.requestActivate()

        assertNull(viewModel.state.value.pendingActive)
        assertEquals(guided, viewModel.state.value.data.activeId)
    }

    @Test
    fun aDaySheetOpensTheDayAsAPlainTabAndSendingItMakesItActive() {
        val viewModel = tracked(dependencies())
        val first = TripPlanDay(id = "d1", dayNumber = 1, routeId = route.id, endDistanceMeters = 500.0)
        val second = TripPlanDay(id = "d2", dayNumber = 2, routeId = route.id, startDistanceMeters = 500.0)

        viewModel.openTripDay(first, route)
        val opened = viewModel.state.value.data.selectedId!!
        assertNull(viewModel.state.value.data.activeId)

        viewModel.activateTripDay(second, route)
        val sent = viewModel.state.value.data.selectedId!!
        val data = viewModel.state.value.data
        assertEquals(sent, data.activeId)
        assertEquals(listOf(sent, opened), data.openRouteIds)
        assertEquals(2, data.tabDays[sent]?.number)
        assertEquals(listOf(route.id to first, route.id to second), routeReads)
    }

    @Test
    fun anOldTodaysActivityFollowedByGuidanceBecomesActiveOnLoad() {
        val legacy = legacyWorkspace()
        guidanceDraft = libraryDraft(route, sessionActive = true)

        val data = tracked(dependencies()).state.value.data

        assertEquals(legacy, data.activeId)
        assertEquals(listOf(legacy, otherTabId), data.openRouteIds)
        assertEquals(legacy, data.selectedId)
        assertEquals("07:15", data.plan(legacy).startTime)
        assertNull(data.todayId)
    }

    @Test
    fun anOldTodaysActivityWithoutGuidanceBecomesAPlainTabOnLoad() {
        val legacy = legacyWorkspace()
        guidanceDraft = libraryDraft(route, sessionActive = false)

        val data = tracked(dependencies()).state.value.data

        assertNull(data.activeId)
        assertEquals(listOf(legacy, otherTabId), data.openRouteIds)
        assertEquals("07:15", data.plan(legacy).startTime)
        assertEquals(1, data.plan(legacy).checkpoints.size)
    }

    private val otherTabId = "b".repeat(64)

    /** A workspace file as older versions wrote it, with Today's activity and one other tab. */
    private fun legacyWorkspace(): String {
        val legacy = phoneHikeRouteId("gpx/${route.id}", points, 0.0)
        File(directory, "workspace.json").writeText(
            """{"todayId":"$legacy","previewSelected":false,"todayChosen":true,""" +
                """"previewTabs":[{"routeId":"$otherTabId","title":"Other"}],"plans":[],""" +
                """"todayPlan":{"routeId":"$legacy","startTime":"07:15","checkpoints":[""" +
                """{"id":"c","placeId":"p","name":"Hut","latitude":45.0,"longitude":6.0,""" +
                """"segmentIndex":0,"fraction":0.5,"stopMinutes":0}]},"routeTitles":{"$legacy":"Lake loop"}}""",
        )
        return legacy
    }

    private fun libraryDraft(
        library: RouteLibraryRoute,
        sessionActive: Boolean = false,
    ) = PhoneGuidanceRouteDraft(
        "gpx/${library.id}",
        library.displayName,
        points,
        0.0,
        "HIKE",
        TrailGuidanceEtaConfig(flatSpeedMps = 1.2),
        sessionActive,
    )

    /** Opens [library] as a tab and returns its id. */
    private fun PhoneHikeViewModel.open(library: RouteLibraryRoute): String {
        openNewTab(PhoneLibraryItem.Gpx(library))
        return state.value.data.selectedId!!
    }

    /** Publishes a phone guidance session on the open tab [id]. */
    private fun guide(
        viewModel: PhoneHikeViewModel,
        id: String,
    ) {
        val library = listOf(route, ridge, lake).first { phoneHikeRouteId("gpx/${it.id}", points, 0.0) == id }
        val session = buildPhoneGuidanceSession(libraryDraft(library))
        PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState(session = session))
        assertEquals(id, viewModel.state.value.data.activeId)
    }

    private fun tracked(dependencies: PhoneHikeDependencies): PhoneHikeViewModel {
        val viewModel = PhoneHikeViewModel(dependencies)
        viewModels += viewModel
        return viewModel
    }

    private fun dependencies(stopGuidance: () -> Unit = {}) =
        PhoneHikeDependencies(
            store = PhoneHikeStore(directory),
            routes =
                PhoneHikeRouteSource(
                    loadLibraryRoutes = { listOf(route, ridge, lake) },
                    readLibraryRoutePoints = { routeId, day ->
                        routeReads += routeId to day
                        points
                    },
                    loadGuidanceDraft = { guidanceDraft },
                    activityOf = { libraryActivity },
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
                            override suspend fun forecast(location: WeatherForecastLocation): WeatherForecast {
                                forecastRequests += location
                                throw IOException("offline")
                            }
                        },
                    captureLog = {},
                ),
            stopGuidance = stopGuidance,
            dispatchers = PhoneHikeDispatchers(io = dispatcher, default = dispatcher),
        )
}
