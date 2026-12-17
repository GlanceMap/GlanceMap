package com.glancemap.glancemapcompanionapp.discovery

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUpdates
import com.glancemap.glancemapcompanionapp.weather.hasValidatedInternet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
    /** The saved trails still in the Library: published trail ID to route ID. */
    val savedRoutes: suspend () -> Map<String, String>,
    val libraryChanges: Flow<Unit>,
    /** Saves the trail to the Library and tells the other screens. */
    val save: suspend (PublishedTrail) -> Unit,
)

/** Finds marked trails for the area on the map, opens one and saves it to the Library. */
internal class FindTrailsViewModel(
    private val deps: FindTrailsDependencies,
) : ViewModel() {
    private val mutableResults = MutableStateFlow(TrailResultsState())
    val results = mutableResults.asStateFlow()
    private val mutableOpen = MutableStateFlow<OpenTrailState?>(null)
    val open = mutableOpen.asStateFlow()
    private val mutableSummaries = MutableStateFlow(emptyMap<String, TrailSummary>())
    val summaries = mutableSummaries.asStateFlow()
    private val mutableSavedRoutes = MutableStateFlow(emptyMap<String, String>())
    val savedRoutes = mutableSavedRoutes.asStateFlow()

    private var view: TrailMapView? = null
    private var search: TrailSearch? = null
    private var searching: TrailSearch? = null
    private var searchJob: Job? = null
    private var openJob: Job? = null
    private val summaryRequests = Semaphore(SUMMARY_REQUESTS)

    init {
        viewModelScope.launch {
            refreshSavedRoutes()
            deps.libraryChanges.collect { refreshSavedRoutes() }
        }
    }

    /**
     * The map came to rest on [next]. Trails already found are only sorted again; another area is searched. After a
     * failure nothing is asked until [retry], so a struggling service is not asked at every map move.
     */
    fun showArea(next: TrailMapView) {
        view = next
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

    /**
     * Reads a listed trail's length and difficulty. Called by its row while that is on screen, after a pause, so
     * scrolling past asks for nothing. Long-distance trails are skipped: they are large downloads for one line.
     */
    suspend fun loadSummary(trail: PublishedTrail) {
        if (trail.longDistance || trail.id in summaries.value) return
        delay(SUMMARY_DELAY_MILLIS)
        val summary = summaryRequests.withPermit { deps.repository.summary(trail) } ?: return
        mutableSummaries.update { it + (trail.id to summary) }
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
        mutableOpen.value = null
    }

    fun saveTrail() {
        val state = open.value ?: return
        if (!state.trail.canSave || state.saving || state.trail.id in savedRoutes.value) return
        mutableOpen.change(state.trail) { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            attempt(onFailure = { mutableOpen.change(state.trail) { it.copy(saving = false, saveFailed = true) } }) {
                deps.save(state.trail)
                refreshSavedRoutes()
                mutableOpen.change(state.trail) { it.copy(saving = false) }
            }
        }
    }

    /** Routes can be deleted from the Library while this screen is away. */
    suspend fun refreshSavedRoutes() = attempt(onFailure = {}) { mutableSavedRoutes.value = deps.savedRoutes() }

    companion object {
        private const val SUMMARY_REQUESTS = 2
        private const val SUMMARY_DELAY_MILLIS = 400L

        val Factory =
            viewModelFactory {
                initializer { FindTrailsViewModel(findTrailsDependencies(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}

/** Another trail may have been opened meanwhile. */
private fun MutableStateFlow<OpenTrailState?>.change(
    trail: PublishedTrail,
    change: (OpenTrailState) -> OpenTrailState,
) = update { if (it?.trail?.id == trail.id) change(it) else it }

@Suppress("TooGenericExceptionCaught") // Failures are shown as a known problem, without remote details.
private suspend fun attempt(
    onFailure: (Exception) -> Unit,
    action: suspend () -> Unit,
) {
    try {
        action()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        onFailure(error)
    }
}

private fun findTrailsDependencies(application: Application): FindTrailsDependencies {
    val library = RouteLibraryRepository(application)
    val provider = WaymarkedPublishedTrailProvider(TrailDiscoveryHttp(), application.getString(R.string.trails_unnamed))
    return FindTrailsDependencies(
        repository = TrailDiscoveryRepository(provider),
        isOnline = application::hasValidatedInternet,
        savedRoutes = {
            val routes = withContext(Dispatchers.IO) { library.load().routes }
            routes.mapNotNull { route -> route.publishedTrailId?.let { it to route.id } }.toMap()
        },
        libraryChanges = RouteLibraryUpdates.changes,
        save = { trail ->
            withContext(Dispatchers.IO) { library.savePublishedTrail(trail) }
            RouteLibraryUpdates.notifyChanged()
        },
    )
}
