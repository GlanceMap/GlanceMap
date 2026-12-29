package com.glancemap.glancemapcompanionapp.routes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionJourneyDiagnostics
import com.glancemap.glancemapcompanionapp.diagnostics.timedPhoneAction
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganizationStore
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A forecast on the Weather page (Here, a searched place or a map point) and its load state. */
data class RouteWeatherUiState(
    val isLoading: Boolean = false,
    val forecast: WeatherForecast? = null,
    val isCached: Boolean = false,
    val isStale: Boolean = false,
    val savedSnapshotCount: Int = 0,
    val message: String? = null,
)

@Suppress("TooManyFunctions") // Splitting this type is a separate refactor; lint cleanup keeps it intact.
class RouteLibraryViewModel internal constructor(
    deps: RouteLibraryDependencies,
) : ViewModel() {
    private val repository = deps.repository
    private val text = deps.text
    private val io = deps.io
    private val _uiState = MutableStateFlow(RouteLibraryUiState())
    val uiState: StateFlow<RouteLibraryUiState> = _uiState.asStateFlow()
    private val _selectedRouteDetails = MutableStateFlow<RouteLibraryRouteDetails?>(null)
    val selectedRouteDetails: StateFlow<RouteLibraryRouteDetails?> = _selectedRouteDetails.asStateFlow()

    init {
        refresh()
        viewModelScope.launch { RouteLibraryUpdates.changes.collect { refresh() } }
        viewModelScope.launch { deps.activityChanges.collect { refresh() } }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, message = null)
            publishRouteState(
                runCatching {
                    withContext(io) { repository.load() }
                }.onFailure { if (it is CancellationException) throw it }.getOrElse { error ->
                    RouteLibraryUiState(
                        isLoading = false,
                        message =
                            error.message
                                ?: text(
                                    R.string.route_library_could_not_load_routes,
                                ),
                    )
                },
            )
        }
    }

    /** [onImported] gets the new Library route, and is not called when the import fails. */
    fun importRoute(
        uri: android.net.Uri,
        onImported: (RouteLibraryRoute) -> Unit = {},
    ) = importLibraryGpx(uri, isRecording = false, onImported = onImported)

    fun importLibraryGpx(
        uri: android.net.Uri,
        isRecording: Boolean,
        sourceExportId: String? = null,
        onImported: (RouteLibraryRoute) -> Unit = {},
    ) {
        CompanionJourneyDiagnostics.routeImportStarted()
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isImporting = true, message = null)
            val result =
                runCatching { withContext(io) { repository.importRoute(uri, isRecording, sourceExportId) } }
            result.onFailure { error ->
                if (error !is CancellationException) CompanionJourneyDiagnostics.routeImportFailed()
            }
            publishRouteState(
                result
                    .getOrElse { error ->
                        _uiState.value.copy(
                            isImporting = false,
                            message =
                                error.message
                                    ?: text(
                                        R.string.route_library_could_not_import_the_gpx_route,
                                    ),
                        )
                    }.copy(isImporting = false),
            )
            result.getOrNull()?.selectedRoute?.let(onImported)
        }
    }

    fun selectRoute(routeId: String) {
        viewModelScope.launch {
            publishRouteState(
                runCatching {
                    withContext(io) { repository.selectRoute(routeId) }
                }.onFailure { if (it is CancellationException) throw it }.getOrElse { error ->
                    _uiState.value.copy(
                        message =
                            error.message
                                ?: text(
                                    R.string.route_library_could_not_select_the_route,
                                ),
                    )
                },
            )
        }
    }

    suspend fun renameRoute(
        routeId: String,
        newTitle: String,
    ) {
        timedPhoneAction("rename_route") {
            publishRouteState(withContext(io) { repository.renameRoute(routeId, newTitle) })
        }
    }

    suspend fun deleteRoute(routeId: String) {
        timedPhoneAction("delete_route") { publishRouteState(withContext(io) { repository.deleteRoute(routeId) }) }
    }

    fun selectedRouteContentUri(): android.net.Uri? {
        val selectedRoute = _uiState.value.selectedRoute
        return selectedRoute?.let { route -> repository.contentUriFor(route.id) }
    }

    fun contentUriFor(routeId: String): android.net.Uri? = repository.contentUriFor(routeId)

    suspend fun contentUriFor(day: TripPlanDay): android.net.Uri? =
        withContext(io) {
            repository.contentUriFor(day)
        }

    private fun publishRouteState(state: RouteLibraryUiState) {
        _uiState.value = state
        loadSelectedRouteDetails(state.selectedRoute?.id)
    }

    private fun loadSelectedRouteDetails(routeId: String?) {
        _selectedRouteDetails.value = null
        if (routeId == null) return
        viewModelScope.launch {
            val details =
                runCatching {
                    withContext(io) { repository.routeDetails(routeId) }
                }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            if (_uiState.value.selectedRouteId == routeId) {
                _selectedRouteDetails.value = details
            }
        }
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    val application = checkNotNull(this[APPLICATION_KEY])
                    RouteLibraryViewModel(
                        RouteLibraryDependencies(
                            repository = RouteLibraryRepository(application),
                            text = application::getString,
                            activityChanges = PhoneLibraryOrganizationStore(application).activityChanges,
                        ),
                    )
                }
            }
    }
}

/** What [RouteLibraryViewModel] reads outside itself; tests pass an in-memory library and a test dispatcher. */
internal class RouteLibraryDependencies(
    val repository: RouteLibrarySource,
    /** A string resource, as the app shows it. */
    val text: (Int) -> String,
    val io: CoroutineDispatcher = Dispatchers.IO,
    /** A route's Hike | Bike changed in the Library, so the times are worked out again. */
    val activityChanges: Flow<Unit> = emptyFlow(),
)
