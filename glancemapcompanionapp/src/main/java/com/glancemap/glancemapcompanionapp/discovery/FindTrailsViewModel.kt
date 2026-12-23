package com.glancemap.glancemapcompanionapp.discovery

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUpdates
import com.glancemap.glancemapcompanionapp.weather.hasValidatedInternet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class FindTrailsProblem { OFFLINE, SERVICE }

/** The trails of the area on the map, or why there are none. */
internal data class TrailResultsState(
    val trails: List<NearbyTrail> = emptyList(),
    /** A search for this area is running; [trails] may still show the previous one. */
    val loading: Boolean = true,
    val tooLarge: Boolean = false,
    val problem: FindTrailsProblem? = null,
)

internal enum class OpenTrailProblem { OFFLINE, SERVICE, TOO_LONG }

/** The trail whose details are shown. */
internal data class OpenTrailState(
    val trail: PublishedTrail,
    val metersAway: Double? = null,
    val loading: Boolean = true,
    val problem: OpenTrailProblem? = null,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
)

/** Everything [FindTrailsViewModel] reads or starts outside itself; tests pass in-memory stand-ins. */
internal class FindTrailsDependencies(
    val repository: TrailDiscoveryRepository,
    val isOnline: () -> Boolean,
    val library: TrailLibraryAccess,
    val filters: TrailFilterPreferences,
)

/** Finds marked trails for the area on the map, opens one and saves it to the Library. */
internal class FindTrailsViewModel(
    private val deps: FindTrailsDependencies,
) : ViewModel() {
    private val mutableResults = MutableStateFlow(TrailResultsState())
    val results = mutableResults.asStateFlow()
    private val mutableOpen = MutableStateFlow<OpenTrailState?>(null)
    val open = mutableOpen.asStateFlow()
    val summaries = TrailSummaries(deps.repository)
    val filtering = TrailFiltering(viewModelScope, results, summaries, deps.filters)
    val onMap = TrailsOnMap(viewModelScope, filtering.shown, summaries.values)
    val library = TrailLibrary(viewModelScope, deps.library, mutableOpen)
    val placePick = TrailPlacePick()

    private var view: TrailMapView? = null
    private var search: TrailSearch? = null
    private var searching: TrailSearch? = null
    private var searchJob: Job? = null
    private var openJob: Job? = null

    /**
     * The map came to rest on [next]. Trails already found are only sorted again; another area is searched. After a
     * failure nothing is asked until [retry], so a struggling service is not asked at every map move.
     */
    fun showArea(next: TrailMapView) {
        view = next
        onMap.showScale(next.metersPerDp)
        filtering.start()
        val found = search
        when {
            next.isTooLarge -> {
                searchJob?.cancel()
                mutableResults.value = TrailResultsState(loading = false, tooLarge = true)
            }
            found != null && found.covers(next) -> {
                searchJob?.cancel()
                mutableResults.value = TrailResultsState(found.trailsIn(next), loading = false)
            }
            results.value.problem != null -> Unit
            // A small move keeps the search that is already running.
            searchJob?.isActive != true || searching?.covers(next) != true -> searchArea(next)
        }
    }

    fun retry() {
        view?.let { if (it.isTooLarge) showArea(it) else searchArea(it) }
    }

    /** The panel closed or is covered; a half-done search is started again by the next [showArea]. */
    fun stopSearch() {
        searchJob?.cancel()
        filtering.stop()
        library.forgetHike()
    }

    private fun searchArea(next: TrailMapView) {
        searchJob?.cancel()
        if (!deps.isOnline()) {
            mutableResults.value = TrailResultsState(loading = false, problem = FindTrailsProblem.OFFLINE)
            return
        }
        searching = TrailSearch(next, TrailSearchResult())
        mutableResults.update { it.copy(loading = true, tooLarge = false, problem = null) }
        searchJob =
            viewModelScope.launch {
                attempt(
                    onFailure = {
                        mutableResults.value =
                            TrailResultsState(loading = false, problem = FindTrailsProblem.SERVICE)
                    },
                ) {
                    val found = TrailSearch(next, deps.repository.discover(next.query()))
                    val latest = view ?: next
                    search = found
                    mutableResults.value = TrailResultsState(found.trailsIn(latest), loading = false)
                    // The map moved meanwhile, in an area too crowded for one list.
                    if (!found.covers(latest)) searchArea(latest)
                }
            }
    }

    fun openTrail(
        trail: PublishedTrail,
        metersAway: Double?,
    ) {
        openJob?.cancel()
        if (!deps.isOnline()) {
            mutableOpen.value = OpenTrailState(trail, metersAway, false, OpenTrailProblem.OFFLINE)
            return
        }
        mutableOpen.value = OpenTrailState(trail, metersAway)
        openJob =
            viewModelScope.launch {
                attempt(
                    onFailure = { error ->
                        val failure = (error as? TrailDiscoveryException)?.failure
                        val tooLong = failure == TrailDiscoveryFailure.RESPONSE_TOO_LARGE
                        val problem = if (tooLong) OpenTrailProblem.TOO_LONG else OpenTrailProblem.SERVICE
                        mutableOpen.value = OpenTrailState(trail, metersAway, false, problem)
                    },
                ) {
                    val detail = deps.repository.detail(trail)
                    val problem = if (detail.canSave) null else OpenTrailProblem.SERVICE
                    mutableOpen.value = OpenTrailState(detail, metersAway, false, problem)
                }
            }
    }

    fun retryTrail() {
        open.value?.let { openTrail(it.trail, it.metersAway) }
    }

    fun closeTrail() {
        openJob?.cancel()
        library.forgetHike()
        mutableOpen.value = null
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer { FindTrailsViewModel(findTrailsDependencies(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}

private fun findTrailsDependencies(application: Application): FindTrailsDependencies {
    val library = RouteLibraryRepository(application)
    val provider = WaymarkedPublishedTrailProvider(TrailDiscoveryHttp(), application.getString(R.string.trails_unnamed))
    return FindTrailsDependencies(
        repository = TrailDiscoveryRepository(provider),
        isOnline = application::hasValidatedInternet,
        library = trailLibraryAccess(library),
        filters =
            TrailFilterPreferences(
                application.getSharedPreferences(TrailFilterPreferences.FILE, Context.MODE_PRIVATE),
            ),
    )
}

private fun trailLibraryAccess(library: RouteLibraryRepository) =
    TrailLibraryAccess(
        savedRoutes = {
            val routes = withContext(Dispatchers.IO) { library.load().routes }
            routes.mapNotNull { route -> route.publishedTrailId?.let { it to route.id } }.toMap()
        },
        changes = RouteLibraryUpdates.changes,
        save = { trail ->
            withContext(Dispatchers.IO) { library.savePublishedTrail(trail) }
            RouteLibraryUpdates.notifyChanged()
        },
        route = { id -> withContext(Dispatchers.IO) { library.load().routes.firstOrNull { it.id == id } } },
    )
