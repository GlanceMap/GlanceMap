package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.glancemapcompanionapp.routes.TripPlanDay
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastRepository
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    private val routeReads = mutableListOf<Pair<String, TripPlanDay?>>()
    private val forecastRequests = mutableListOf<WeatherForecastLocation>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        directory = createTempDirectory(prefix = "phone-hike-vm-").toFile()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        directory.deleteRecursively()
    }

    @Test
    fun anEmptyStoreLoadsReadyWithoutATodayHike() {
        val viewModel = PhoneHikeViewModel(dependencies())

        val state = viewModel.state.value
        assertTrue(state.ready)
        assertFalse(state.loading)
        assertNull(state.data.todayId)
        assertNull(state.model)
        assertNull(state.message)
    }

    @Test
    fun aLibraryRouteIsReadThroughTheDependenciesAndBecomesTodaysHike() {
        val viewModel = PhoneHikeViewModel(dependencies())

        viewModel.useLibraryRoute(route.id)

        val state = viewModel.state.value
        assertEquals(listOf(route.id to null), routeReads)
        val model = state.model!!
        assertEquals("Lake loop", model.route.title)
        assertEquals(model.route.id, state.data.todayId)
        assertFalse(state.loading)
        assertNull(state.message)
    }

    @Test
    fun aTripDayNamesItsTabAndFollowsTheTripUntilTheGpxIsOpenedItself() {
        val viewModel = PhoneHikeViewModel(dependencies())
        val day = TripPlanDay(id = "day", dayNumber = 1, routeId = route.id, plannedDate = "2026-12-08")

        viewModel.openTripDay(day, route)
        val id =
            viewModel.state.value.data.selectedId!!
        assertEquals(PhoneHikeTabDay(1, "2026-12-08"), viewModel.state.value.data.tabDays[id])

        viewModel.nameTripDayTab(id, day.copy(dayNumber = 2, name = "Ridge"))
        assertEquals(PhoneHikeTabDay(2, "2026-12-08", "Ridge"), viewModel.state.value.data.tabDays[id])

        viewModel.useLibraryRoute(route.id)
        assertTrue(
            viewModel.state.value.data.tabDays
                .isEmpty(),
        )
    }

    @Test
    fun aBreakDraftUsesTheInjectedDefaultName() {
        val viewModel = PhoneHikeViewModel(dependencies())
        viewModel.useLibraryRoute(route.id)

        viewModel.beginBreak()

        val draft = viewModel.state.value.checkpointDraft!!
        assertEquals("Break", draft.name)
        assertTrue(draft.isBreak)
    }

    @Test
    fun weatherThatCannotLoadShowsUnavailableAndStopsLoading() {
        val viewModel = PhoneHikeViewModel(dependencies())
        viewModel.useLibraryRoute(route.id)

        viewModel.loadWeather()

        val state = viewModel.state.value
        assertTrue(forecastRequests.isNotEmpty())
        assertEquals(R.string.hike_weather_unavailable, state.message)
        assertFalse(state.weatherLoading)
        assertTrue(state.weather.isEmpty())
    }

    private fun dependencies() =
        PhoneHikeDependencies(
            store = PhoneHikeStore(directory),
            routes =
                PhoneHikeRouteSource(
                    loadLibraryRoutes = { listOf(route) },
                    readLibraryRoutePoints = { routeId, day ->
                        routeReads += routeId to day
                        listOf(TrailPoint(GeoPoint(45.0, 6.0)), TrailPoint(GeoPoint(45.01, 6.0)))
                    },
                    loadGuidanceDraft = { null },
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
            stopGuidance = {},
            dispatchers = PhoneHikeDispatchers(io = dispatcher, default = dispatcher),
        )
}
