package com.glancemap.glancemapcompanionapp.routes

import android.net.Uri
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RouteLibraryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val lake = route("lake-loop", importedAtMillis = 2L)
    private val ridge = route("ridge", importedAtMillis = 1L)
    private val activityChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val library = FakeRouteLibrary(RouteLibraryUiState(listOf(lake, ridge), selectedRouteId = "ridge"))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startsByLoadingTheLibraryAndTheSelectedRouteDetails() {
        val viewModel = viewModel()

        val state = viewModel.uiState.value
        assertEquals(listOf("lake-loop", "ridge"), state.routes.map { it.id })
        assertEquals("ridge", state.selectedRouteId)
        assertFalse(state.isLoading)
        assertEquals(listOf("ridge"), library.detailRequests)
    }

    @Test
    fun aLoadFailureWithoutMessageShowsTheFallbackText() {
        library.loadFailure = IllegalStateException()

        val state = viewModel().uiState.value

        assertEquals("text:${R.string.route_library_could_not_load_routes}", state.message)
        assertFalse(state.isLoading)
    }

    @Test
    fun selectingARoutePublishesItAndAsksForItsDetails() {
        val viewModel = viewModel()

        viewModel.selectRoute("lake-loop")

        assertEquals("lake-loop", viewModel.uiState.value.selectedRouteId)
        assertEquals(listOf("ridge", "lake-loop"), library.detailRequests)
        assertNull(viewModel.selectedRouteDetails.value)
    }

    @Test
    fun aFailedSelectionKeepsTheRoutesAndShowsTheError() {
        val viewModel = viewModel()
        library.selectFailure = IllegalArgumentException("Route gone")

        viewModel.selectRoute("lake-loop")

        val state = viewModel.uiState.value
        assertEquals("ridge", state.selectedRouteId)
        assertEquals("Route gone", state.message)
    }

    @Test
    fun aRouteSetToBikeInTheLibraryIsReadAgainWithItsNewTime() {
        val viewModel = viewModel()
        val ride = lake.copy(summary = lake.summary.copy(estimatedDurationSeconds = 60.0))
        library.state = library.state.copy(routes = listOf(ride, ridge))

        activityChanges.tryEmit(Unit)

        val shown = viewModel.uiState.value
        assertEquals(ride, shown.routes.first())
    }

    private fun viewModel(): RouteLibraryViewModel {
        val text = { id: Int -> "text:$id" }
        val deps = RouteLibraryDependencies(library, text, io = dispatcher, activityChanges = activityChanges)
        return RouteLibraryViewModel(deps)
    }

    private fun route(
        id: String,
        importedAtMillis: Long,
    ) = RouteLibraryRoute(
        id = id,
        displayName = id,
        storedFileName = "$id.gpx",
        importedAtMillis = importedAtMillis,
        summary = RouteLibrarySummary(1_000.0, 0.0, 0.0, 900.0, 0, 1_000.0, 0.0),
    )

    private class FakeRouteLibrary(
        var state: RouteLibraryUiState,
    ) : RouteLibrarySource {
        var loadFailure: Throwable? = null
        var selectFailure: Throwable? = null
        val detailRequests = mutableListOf<String>()

        override suspend fun load(): RouteLibraryUiState {
            loadFailure?.let { throw it }
            return state.copy(isLoading = false)
        }

        override suspend fun importRoute(
            uri: Uri,
            isRecording: Boolean,
            sourceExportId: String?,
        ): RouteLibraryUiState = error("not used")

        override suspend fun selectRoute(routeId: String): RouteLibraryUiState {
            selectFailure?.let { throw it }
            state = state.copy(selectedRouteId = routeId, isLoading = false)
            return state
        }

        override suspend fun renameRoute(
            routeId: String,
            newTitle: String,
        ): RouteLibraryUiState = error("not used")

        override suspend fun deleteRoute(routeId: String): RouteLibraryUiState = error("not used")

        override fun contentUriFor(routeId: String): Uri? = null

        override suspend fun contentUriFor(day: TripPlanDay): Uri? = null

        override suspend fun routeDetails(routeId: String): RouteLibraryRouteDetails? {
            detailRequests += routeId
            return null
        }
    }
}
