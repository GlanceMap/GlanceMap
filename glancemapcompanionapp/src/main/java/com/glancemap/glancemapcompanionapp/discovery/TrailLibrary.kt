package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTripRequest
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A found trail, now in the Library, to open as an activity, or to plan as [trip]. */
internal data class TrailHike(
    val route: RouteLibraryRoute,
    val trip: PhoneHikeTripRequest? = null,
)

/** The phone's route Library, as far as found trails need it. */
internal class TrailLibraryAccess(
    /** The saved trails still in the Library: published trail ID to route ID. */
    val savedRoutes: suspend () -> Map<String, String>,
    val changes: Flow<Unit>,
    /** Saves the trail to the Library and tells the other screens. */
    val save: suspend (PublishedTrail) -> Unit,
    /** The saved route with this ID, while it is in the Library. */
    val route: suspend (routeId: String) -> RouteLibraryRoute?,
)

/** Saves the open trail to the Library, on its own or on the way to its activity. */
internal class TrailLibrary(
    private val scope: CoroutineScope,
    private val library: TrailLibraryAccess,
    private val open: MutableStateFlow<OpenTrailState?>,
) {
    private val mutableSaved = MutableStateFlow(emptyMap<String, String>())

    /** The saved trails still in the Library: published trail ID to route ID. */
    val saved = mutableSaved.asStateFlow()
    private val mutableHike = MutableStateFlow<TrailHike?>(null)

    /** Set until the panel has opened it. */
    val hike = mutableHike.asStateFlow()

    /** Counts what the hiker asked for or left, so a slow save never opens an activity they no longer wait for. */
    private var request = 0

    init {
        scope.launch {
            refresh()
            library.changes.collect { refresh() }
        }
    }

    /** Routes can be deleted from the Library while this screen is away. */
    suspend fun refresh() = attempt(onFailure = {}) { mutableSaved.value = library.savedRoutes() }

    fun save() {
        val trail = open.value?.trail ?: return
        if (trail.id !in saved.value) keep {}
    }

    /** Opens the open trail as an activity, or plans it as [trip], saving it first if needed. */
    fun hike(trip: PhoneHikeTripRequest? = null) {
        val asked = ++request
        keep { routeId ->
            val route = checkNotNull(library.route(routeId))
            if (asked == request) mutableHike.value = TrailHike(route, trip)
        }
    }

    fun hikeOpened() {
        mutableHike.value = null
    }

    /** The panel is away. The trail is still saved, but not opened. */
    fun forgetHike() {
        request++
        mutableHike.value = null
    }

    private fun keep(next: suspend (routeId: String) -> Unit) {
        val state = open.value ?: return
        if (!state.trail.canSave || state.saving) return
        open.change(state.trail) { it.copy(saving = true, saveFailed = false) }
        scope.launch {
            attempt(onFailure = { open.change(state.trail) { it.copy(saving = false, saveFailed = true) } }) {
                if (state.trail.id !in saved.value) {
                    library.save(state.trail)
                    refresh()
                }
                next(saved.value.getValue(state.trail.id))
                open.change(state.trail) { it.copy(saving = false) }
            }
        }
    }
}

/** Another trail may have been opened meanwhile. */
private fun MutableStateFlow<OpenTrailState?>.change(
    trail: PublishedTrail,
    change: (OpenTrailState) -> OpenTrailState,
) = update { if (it?.trail?.id == trail.id) change(it) else it }

@Suppress("TooGenericExceptionCaught") // Failures are shown as a known problem, without remote details.
internal suspend fun attempt(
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
