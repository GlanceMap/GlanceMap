package com.glancemap.glancemapcompanionapp.discovery

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.discovery.bavaria.BavariaTrailProvider
import com.glancemap.glancemapcompanionapp.discovery.bavaria.BavariaTrails
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUpdates
import com.glancemap.glancemapcompanionapp.weather.hasValidatedInternet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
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
    /** The sources that have trails in this area, also those the hiker switched off. */
    val origins: Set<TrailOrigin> = setOf(TrailOrigin.OPEN_STREET_MAP),
    /** Sources that did not answer; the trails of the others are shown. */
    val failed: Set<TrailOrigin> = emptySet(),
    /** Sources with trails here that the hiker could download first. */
    val offers: Set<TrailOrigin> = emptySet(),
) {
    /** Whose data is shown. */
    fun creditedOrigins(): Set<TrailOrigin> =
        trails
            .map { it.trail.source.origin }
            .toSortedSet()
            .ifEmpty { origins }
}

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
    /** The sources whose trails were downloaded; the others that need it are only offered. */
    val downloaded: StateFlow<Set<TrailOrigin>> = MutableStateFlow(emptySet()),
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

    /** Left alone until [retry], so a struggling source is not asked at every map move. */
    private var failed = emptySet<TrailOrigin>()

    init {
        viewModelScope.launch {
            combine(filtering.filters, deps.downloaded) { filters, downloaded -> filters.sourcesOff to downloaded }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    // Also true while the panel is closed, when nothing is asked: the next [showArea] searches again.
                    search = null
                    retry()
                }
        }
    }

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
                mutableResults.value = found.shownIn(next)
            }
            results.value.problem != null -> Unit
            // A small move keeps the search that is already running.
            searchJob?.isActive != true || searching?.covers(next) != true -> searchArea(next)
        }
    }

    fun retry() {
        failed = emptySet()
        view?.let { if (it.isTooLarge) showArea(it) else searchArea(it) }
    }

    /** The panel closed or is covered; a half-done search is started again by the next [showArea]. */
    fun stopSearch() {
        searchJob?.cancel()
        filtering.stop()
        failed = emptySet()
        view = null
        library.forgetHike()
    }

    private fun searchArea(next: TrailMapView) {
        searchJob?.cancel()
        val (offers, covering) =
            TrailOrigin.covering(next.query()).partition { it.isDownload && it !in deps.downloaded.value }.toSets()
        val wanted = covering.without(filtering.filters.value.sourcesOff)
        if (!deps.isOnline()) {
            if (wanted.none { it.isDownload }) {
                mutableResults.value = TrailResultsState(loading = false, problem = FindTrailsProblem.OFFLINE)
                return
            }
            // Downloaded trails are found all the same; the others need a retry, as after a failure.
            failed = failed + wanted.filterNot { it.isDownload }
        }
        val asked = wanted - failed
        if (asked.isEmpty()) {
            showNoAnswer(covering, offers)
            return
        }
        searching = TrailSearch(next, TrailSearchResult())
        mutableResults.update { it.copy(loading = true, tooLarge = false, problem = null) }
        searchJob =
            viewModelScope.launch {
                attempt(
                    onFailure = {
                        failed = failed + asked
                        showNoAnswer(covering, offers)
                    },
                ) {
                    val answer = deps.repository.discover(next.query().copy(origins = asked))
                    failed = failed + answer.failed
                    val found = TrailSearch(next, answer.copy(failed = failed intersect covering), covering, offers)
                    val latest = view ?: next
                    search = found
                    mutableResults.value = found.shownIn(latest)
                    // The map moved meanwhile, in an area too crowded for one list.
                    if (!found.covers(latest)) searchArea(latest)
                }
            }
    }

    /** While a source is switched off the filters stay in reach, as it may be the one that answers. */
    private fun showNoAnswer(
        covering: Set<TrailOrigin>,
        offers: Set<TrailOrigin>,
    ) {
        val othersOff = !failed.containsAll(covering)
        mutableResults.value =
            TrailResultsState(
                loading = false,
                problem = if (othersOff) null else FindTrailsProblem.SERVICE,
                origins = covering,
                failed = failed intersect covering,
                offers = offers,
            )
    }

    fun openTrail(
        trail: PublishedTrail,
        metersAway: Double?,
    ) {
        openJob?.cancel()
        if (!trail.source.origin.isDownload && !deps.isOnline()) {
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

private fun Pair<List<TrailOrigin>, List<TrailOrigin>>.toSets() = first.toSet() to second.toSet()

private fun findTrailsDependencies(application: Application): FindTrailsDependencies {
    val library = RouteLibraryRepository(application)
    val http = TrailDiscoveryHttp()
    val bavaria = BavariaTrails.get(application)
    val heights = PhoneElevationRepository(application, logTileFailures = false, includeFine = true)
    val provider =
        CombinedTrailProvider(
            mapOf(
                TrailOrigin.OPEN_STREET_MAP to
                    WaymarkedPublishedTrailProvider(http, application.getString(R.string.trails_unnamed)),
                TrailOrigin.SWITZERLAND to
                    SwissTrailProvider(
                        http,
                        application.resources.configuration.locales[0]
                            .language,
                    ),
                TrailOrigin.BAVARIA to
                    BavariaTrailProvider(
                        file = { bavaria.state.value.file },
                        heightAt = { heights.elevationAt(it.latitude, it.longitude) },
                    ),
            ),
        )
    return FindTrailsDependencies(
        repository = TrailDiscoveryRepository(provider),
        isOnline = application::hasValidatedInternet,
        library = trailLibraryAccess(library),
        filters =
            TrailFilterPreferences(
                application.getSharedPreferences(TrailFilterPreferences.FILE, Context.MODE_PRIVATE),
            ),
        downloaded = bavaria.ready,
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
