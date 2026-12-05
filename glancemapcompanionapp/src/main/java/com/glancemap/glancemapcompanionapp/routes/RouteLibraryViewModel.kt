package com.glancemap.glancemapcompanionapp.routes

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionJourneyDiagnostics
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
class RouteLibraryViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val repository = RouteLibraryRepository(application)
    private val _uiState = MutableStateFlow(RouteLibraryUiState())
    val uiState: StateFlow<RouteLibraryUiState> = _uiState.asStateFlow()
    private val _selectedRouteDetails = MutableStateFlow<RouteLibraryRouteDetails?>(null)
    val selectedRouteDetails: StateFlow<RouteLibraryRouteDetails?> = _selectedRouteDetails.asStateFlow()

    init {
        refresh()
        viewModelScope.launch { RouteLibraryUpdates.changes.collect { refresh() } }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, message = null)
            publishRouteState(
                runCatching {
                    withContext(Dispatchers.IO) { repository.load() }
                }.onFailure { if (it is CancellationException) throw it }.getOrElse { error ->
                    RouteLibraryUiState(
                        isLoading = false,
                        message =
                            error.message
                                ?: getApplication<android.app.Application>().getString(
                                    R.string.route_library_could_not_load_routes,
                                ),
                    )
                },
            )
        }
    }

    fun importRoute(uri: android.net.Uri) = importLibraryGpx(uri, isRecording = false)

    fun importLibraryGpx(
        uri: android.net.Uri,
        isRecording: Boolean,
        sourceExportId: String? = null,
    ) {
        CompanionJourneyDiagnostics.routeImportStarted()
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isImporting = true, message = null)
            val result =
                runCatching { withContext(Dispatchers.IO) { repository.importRoute(uri, isRecording, sourceExportId) } }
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
                                    ?: getApplication<android.app.Application>().getString(
                                        R.string.route_library_could_not_import_the_gpx_route,
                                    ),
                        )
                    }.copy(isImporting = false),
            )
        }
    }

    fun selectRoute(routeId: String) {
        viewModelScope.launch {
            publishRouteState(
                runCatching {
                    withContext(Dispatchers.IO) { repository.selectRoute(routeId) }
                }.onFailure { if (it is CancellationException) throw it }.getOrElse { error ->
                    _uiState.value.copy(
                        message =
                            error.message
                                ?: getApplication<android.app.Application>().getString(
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
        publishRouteState(withContext(Dispatchers.IO) { repository.renameRoute(routeId, newTitle) })
    }

    suspend fun deleteRoute(routeId: String) {
        publishRouteState(withContext(Dispatchers.IO) { repository.deleteRoute(routeId) })
    }

    fun selectedRouteContentUri(): android.net.Uri? {
        val selectedRoute = _uiState.value.selectedRoute
        return selectedRoute?.let { route -> repository.contentUriFor(route.id) }
    }

    fun contentUriFor(routeId: String): android.net.Uri? = repository.contentUriFor(routeId)

    suspend fun contentUriFor(day: MissionPlanDay): android.net.Uri? =
        withContext(Dispatchers.IO) {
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
                    withContext(Dispatchers.IO) { repository.routeDetails(routeId) }
                }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            if (_uiState.value.selectedRouteId == routeId) {
                _selectedRouteDetails.value = details
            }
        }
    }
}
