package com.glancemap.glancemapcompanionapp.map.routetools

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.brouter.PhoneBRouterRoutePlanner
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.poi.PHONE_ROUTE_TOOLS_MAX_CHAIN_POINTS
import com.glancemap.glancemapcompanionapp.map.poi.parsePhonePoiAxis
import com.glancemap.glancemapcompanionapp.map.poi.undoLastMapPoint
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.routing.BRouterRouteOutput
import com.glancemap.trailcore.routing.BRouterRouteRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

internal enum class PhoneRouteCreationMode {
    CURRENT_TO_DESTINATION,
    POINT_A_TO_B,
    MULTI_POINT_CHAIN,
    EXTEND_ROUTE_TO_DESTINATION,
    COORDINATES,
    MODIFY_ROUTE,
}

internal enum class PhoneRouteToolKind {
    CREATE,
    MODIFY,
}

internal enum class PhoneRouteModificationMode {
    RESHAPE_ROUTE,
    REPLACE_SECTION_A_TO_B,
    KEEP_ONLY_A_TO_B,
    TRIM_START_TO_HERE,
    TRIM_END_FROM_HERE,
    REVERSE_GPX,
}

internal data class PhoneRouteToolsUiState(
    val isOpen: Boolean = false,
    val toolKind: PhoneRouteToolKind = PhoneRouteToolKind.CREATE,
    val mode: PhoneRouteCreationMode? = null,
    val modificationMode: PhoneRouteModificationMode = PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B,
    val pointA: GeoPoint? = null,
    val pointB: GeoPoint? = null,
    val destination: GeoPoint? = null,
    /** Where a route to a destination starts: the location when the destination was placed. */
    val origin: GeoPoint? = null,
    val chainPoints: List<GeoPoint> = emptyList(),
    val coordinateLatitude: String = "",
    val coordinateLongitude: String = "",
    val editableRoutes: List<PhoneMapGpxItem> = emptyList(),
    val selectedRouteId: String? = null,
    val isRouting: Boolean = false,
    val draft: PhoneRouteDraft? = null,
    /** This route's own Hike | Bike: it picks [options], times the route and is saved with it. */
    val activity: PhoneActivityProfile = PhoneActivityProfile.HIKE,
    val options: PhoneRouteOptions = PhoneRouteOptions(),
    val onlineRouting: Boolean = true,
    val message: String? = null,
    val savedRouteId: String? = null,
)

/** Owns the phone route flow while keeping BRouter work off the Compose/map thread. */
@Suppress(
    "TooManyFunctions",
    "LargeClass",
) // Creation, modification, and draft state transitions share one view-model boundary.
internal class PhoneRouteToolsViewModel(
    private val deps: PhoneRouteToolsDependencies,
) : ViewModel() {
    private val generalSettings = deps.settings.general
    private val preferences = deps.settings.routeTools
    private val io = deps.io
    private val _uiState = MutableStateFlow(PhoneRouteToolsUiState())
    val uiState: StateFlow<PhoneRouteToolsUiState> = _uiState.asStateFlow()
    private var gpxSettings = PhoneMapGpxSettings()
    private val draftRouter =
        PhoneRouteDraftRouter(
            scope = viewModelScope,
            route = ::routeLeg,
            summarize = { points ->
                val activity = _uiState.value.activity
                withContext(Dispatchers.Default) {
                    buildPhoneRoutedRouteSelectionPreview(points, gpxSettings, activity)
                }
            },
            errorMessage = { error ->
                error.message?.takeIf(String::isNotBlank) ?: text(R.string.map_route_tools_preview_failed)
            },
            onChanged = { draft -> _uiState.value = _uiState.value.copy(draft = draft) },
        )

    init {
        // Settings > GPX creation stays open beside a route on the map; the route follows each change at once.
        val stops =
            listOf(
                preferences.observeChanges(::reloadSavedOptions),
                generalSettings.observeOnlineRouting(::reloadSavedOptions),
            )
        addCloseable { stops.forEach { stop -> stop() } }
    }

    /** Starts the last used map mode, or returns to the unfinished route that is still on the map. */
    fun openBuilder(editableRoutes: List<PhoneMapGpxItem>) {
        if (_uiState.value.isMapBuilder()) {
            updateEditableRoutes(editableRoutes)
        } else {
            startMode(preferences.loadMode(), editableRoutes)
        }
    }

    fun updateEditableRoutes(editableRoutes: List<PhoneMapGpxItem>) {
        val state = _uiState.value
        if (state.isOpen && state.editableRoutes != editableRoutes) {
            _uiState.value = state.copy(editableRoutes = editableRoutes)
            refreshDraft()
        }
    }

    fun chooseMode(mode: PhoneRouteCreationMode) {
        if (_uiState.value.isRouting) return
        preferences.saveMode(mode)
        startMode(mode, _uiState.value.editableRoutes)
    }

    private fun startMode(
        mode: PhoneRouteCreationMode,
        editableRoutes: List<PhoneMapGpxItem>,
    ) {
        draftRouter.clear()
        val activity = preferences.loadActivity(generalSettings)
        _uiState.value =
            PhoneRouteToolsUiState(
                isOpen = true,
                toolKind =
                    if (mode == PhoneRouteCreationMode.MODIFY_ROUTE) {
                        PhoneRouteToolKind.MODIFY
                    } else {
                        PhoneRouteToolKind.CREATE
                    },
                mode = mode,
                editableRoutes = editableRoutes,
                activity = activity,
                options = preferences.loadOptions(activity),
                onlineRouting = generalSettings.isOnlineRoutingEnabled(),
            )
    }

    fun chooseToolKind(kind: PhoneRouteToolKind) {
        val state = _uiState.value
        if (!state.isOpen || state.isRouting) return
        val mode =
            if (kind == PhoneRouteToolKind.MODIFY) PhoneRouteCreationMode.MODIFY_ROUTE else preferences.loadMode()
        startMode(mode, state.editableRoutes)
    }

    fun chooseModificationMode(mode: PhoneRouteModificationMode) {
        val state = _uiState.value
        if (!state.isOpen || state.mode != PhoneRouteCreationMode.MODIFY_ROUTE || state.isRouting) return
        _uiState.value =
            state.copy(
                modificationMode = mode,
                pointA = null,
                pointB = null,
                destination = null,
                message = null,
            )
    }

    /** The saved routing choices changed: an open route takes them and is routed again. */
    private fun reloadSavedOptions() {
        val state = _uiState.value
        if (!state.isOpen || state.isRouting) return
        val options = preferences.loadOptions(state.activity)
        val online = generalSettings.isOnlineRoutingEnabled()
        if (options == state.options && online == state.onlineRouting) return
        _uiState.value = state.copy(options = options, onlineRouting = online, message = null)
        refreshDraft()
    }

    fun setOnlineRouting(enabled: Boolean) {
        if (_uiState.value.isRouting) return
        generalSettings.setOnlineRoutingEnabled(enabled)
        _uiState.value = _uiState.value.copy(onlineRouting = enabled, message = null)
        refreshDraft()
    }

    /** Pace settings change the estimated time. */
    fun updatePacing(settings: PhoneMapGpxSettings) {
        gpxSettings = settings
        val state = _uiState.value
        if (state.isOpen && !state.isRouting) refreshDraft()
    }

    /** Hike | Bike for this route, which is routed and timed again; the next new route starts on it too. */
    fun chooseActivity(activity: PhoneActivityProfile) {
        val state = _uiState.value
        if (!state.isOpen || state.isRouting || state.activity == activity) return
        _uiState.value = state.withActivity(activity)
        preferences.saveActivity(activity)
        refreshDraft()
    }

    private fun PhoneRouteToolsUiState.withActivity(activity: PhoneActivityProfile): PhoneRouteToolsUiState {
        val options = preferences.loadOptions(activity)
        return copy(activity = activity, options = options, message = null)
    }

    fun retryDraft() = refreshDraft()

    /** Adds the first point again at the end, so the route returns to where it starts. */
    fun returnToStart() = updateChain { it.returningToStart() }

    fun reverseDraft() = updateChain { it.asReversed().toList() }

    private fun updateChain(change: (List<GeoPoint>) -> List<GeoPoint>) {
        val state = _uiState.value
        if (!state.isMapBuilder() || state.isRouting || state.mode != PhoneRouteCreationMode.MULTI_POINT_CHAIN) return
        _uiState.value = state.copy(chainPoints = change(state.chainPoints), message = null)
        refreshDraft()
    }

    private fun refreshDraft() {
        val state = _uiState.value
        if (state.isRouting) return
        if (!state.isMapBuilder()) {
            if (state.draft != null) draftRouter.clear()
            return
        }
        draftRouter.update(
            PhoneRouteDraftRequest(
                waypoints = state.mapRouteCreationPoints(),
                options = state.options,
                online = state.onlineRouting,
                existingPoints = state.extendedRoutePoints(),
            ),
        )
    }

    /** Reads the section back from its GPX, which can carry turn hints that the plain points do not. */
    private suspend fun routeLeg(leg: PhoneRouteLeg): List<TrailPoint> =
        withContext(io) {
            val output = deps.createRoute(routeRequest(leg.origin, leg.destination, options = leg.options))
            runCatching {
                output.gpxBytes
                    .inputStream()
                    .use(CompanionGpxRouteParser::parse)
                    .points
            }.getOrDefault(output.points)
                .also { points -> require(points.size >= 2) { text(R.string.map_route_tools_preview_empty) } }
        }

    private fun text(resource: Int): String = deps.texts.text(resource)

    fun updateCoordinates(
        latitude: String,
        longitude: String,
    ) {
        val state = _uiState.value
        if (!state.isOpen || state.isRouting) return
        _uiState.value =
            state.copy(
                coordinateLatitude = latitude,
                coordinateLongitude = longitude,
                message = null,
            )
    }

    fun selectRoute(routeId: String) {
        val state = _uiState.value
        if (state.isRouting) return
        val route = state.editableRoutes.firstOrNull { it.id == routeId && it.isEditable } ?: return
        _uiState.value =
            if (state.selectedRouteId == routeId) {
                state.copy(message = null)
            } else {
                // Its own Hike | Bike comes with it; the last choice for new routes stays as it was.
                state.withActivity(route.activity).copy(
                    selectedRouteId = routeId,
                    pointA = null,
                    pointB = null,
                    destination = null,
                )
            }
        refreshDraft()
    }

    @Suppress(
        "CyclomaticComplexMethod",
        "LongMethod",
        "NestedBlockDepth",
    ) // Point selection is a finite mode/state transition and is kept atomic.
    fun selectMapPoint(
        point: GeoPoint,
        currentLocation: GeoPoint? = null,
    ) {
        val state = _uiState.value
        if (!state.isOpen || state.isRouting) return
        _uiState.value =
            when (state.mode) {
                PhoneRouteCreationMode.CURRENT_TO_DESTINATION ->
                    state.copy(origin = currentLocation, destination = point, message = null)

                PhoneRouteCreationMode.POINT_A_TO_B ->
                    when {
                        state.pointA == null -> state.copy(pointA = point, message = null)
                        state.pointB == null -> state.copy(pointB = point, message = null)
                        else -> state
                    }

                PhoneRouteCreationMode.MULTI_POINT_CHAIN ->
                    when {
                        state.chainPoints.size >= PHONE_ROUTE_TOOLS_MAX_CHAIN_POINTS -> state
                        // A second press at the same place adds nothing.
                        state.chainPoints.lastOrNull() == point -> state
                        else -> state.copy(chainPoints = state.chainPoints + point, message = null)
                    }

                PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION ->
                    if (state.selectedRouteId == null) {
                        state
                    } else {
                        state.copy(destination = point, message = null)
                    }

                PhoneRouteCreationMode.MODIFY_ROUTE ->
                    if (state.selectedRouteId == null) {
                        state
                    } else {
                        when (state.modificationMode) {
                            PhoneRouteModificationMode.RESHAPE_ROUTE ->
                                when {
                                    state.pointA == null -> state.copy(pointA = point, message = null)
                                    state.destination == null -> state.copy(destination = point, message = null)
                                    else -> state
                                }

                            PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B,
                            PhoneRouteModificationMode.KEEP_ONLY_A_TO_B,
                            ->
                                when {
                                    state.pointA == null -> state.copy(pointA = point, message = null)
                                    state.pointB == null -> state.copy(pointB = point, message = null)
                                    else -> state
                                }

                            PhoneRouteModificationMode.TRIM_START_TO_HERE ->
                                if (state.pointA == null) {
                                    state.copy(pointA = point, message = null)
                                } else {
                                    state
                                }

                            PhoneRouteModificationMode.TRIM_END_FROM_HERE ->
                                if (state.pointB == null) {
                                    state.copy(pointB = point, message = null)
                                } else {
                                    state
                                }

                            PhoneRouteModificationMode.REVERSE_GPX -> state
                        }
                    }

                PhoneRouteCreationMode.COORDINATES -> state
                null -> state
            }
        refreshDraft()
    }

    /** A destination placed before the first GPS fix starts from that fix once it arrives. */
    fun updateCurrentLocation(location: GeoPoint) {
        val state = _uiState.value
        val waitsForLocation =
            state.mode == PhoneRouteCreationMode.CURRENT_TO_DESTINATION &&
                state.destination != null &&
                state.origin == null
        if (!state.isOpen || state.isRouting || !waitsForLocation) return
        _uiState.value = state.copy(origin = location)
        refreshDraft()
    }

    fun resetMapPoints() {
        val state = _uiState.value
        if (!state.isOpen || state.isRouting) return
        _uiState.value =
            state.copy(
                pointA = null,
                pointB = null,
                destination = null,
                origin = null,
                chainPoints = emptyList(),
                coordinateLatitude = "",
                coordinateLongitude = "",
                message = null,
            )
        refreshDraft()
    }

    fun undoLastMapPoint() {
        val state = _uiState.value
        if (!state.isOpen || state.isRouting) return
        _uiState.value = state.undoLastMapPoint()
        refreshDraft()
    }

    fun create(currentLocation: PhoneMapLocation?) {
        val state = _uiState.value
        val isIncompleteDraft = state.isMapBuilder() && state.draft?.isReady != true
        if (!state.isOpen || state.isRouting || isIncompleteDraft) return
        val validationError = validate(state, currentLocation)
        if (validationError != null) {
            _uiState.value = state.copy(message = validationError)
            return
        }

        // Exactly the route shown on the map is saved; routing it again could give another one.
        val draftPoints = draftRouter.routePoints().takeIf { state.isMapBuilder() }
        _uiState.value =
            state.copy(
                isRouting = true,
                message = null,
                savedRouteId = null,
            )
        viewModelScope.launch {
            val result =
                runCatching { withContext(io) { createAndSave(state, currentLocation, draftPoints) } }
                    .onFailure { if (it is CancellationException) throw it }
            result
                .onSuccess { saved ->
                    draftRouter.clear()
                    _uiState.value =
                        PhoneRouteToolsUiState(
                            message =
                                deps.texts.textWith(
                                    R.string.route_tools_route_saved_value,
                                    saved.selectedRoute?.displayName
                                        ?: text(R.string.route_tools_new_gpx),
                                ),
                            savedRouteId = saved.selectedRouteId,
                        )
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    _uiState.value =
                        state.copy(
                            isRouting = false,
                            message =
                                error.message
                                    ?: text(
                                        R.string.route_tools_could_not_create_route,
                                    ),
                        )
                }
        }
    }

    private fun validate(
        state: PhoneRouteToolsUiState,
        currentLocation: PhoneMapLocation?,
    ): String? =
        runCatching {
            val text: (Int) -> String = deps.texts.text
            when (state.mode) {
                PhoneRouteCreationMode.CURRENT_TO_DESTINATION -> {
                    requireNotNull(state.origin) {
                        text(R.string.map_route_tools_current_location_missing)
                    }
                    requireNotNull(state.destination) {
                        text(R.string.route_tools_pick_a_destination_first)
                    }
                }

                PhoneRouteCreationMode.POINT_A_TO_B -> {
                    requireNotNull(state.pointA) {
                        text(R.string.route_tools_pick_point_a_first)
                    }
                    requireNotNull(state.pointB) {
                        text(R.string.route_tools_pick_point_b_first)
                    }
                }

                PhoneRouteCreationMode.MULTI_POINT_CHAIN ->
                    require(state.chainPoints.size >= MIN_CHAIN_POINTS) {
                        text(R.string.route_tools_pick_at_least_two_points_first)
                    }

                PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION -> {
                    val route = selectedEditableRoute(state)
                    require(route.track.points.size >= 2) {
                        text(R.string.route_tools_the_selected_gpx_has_no_editable_route)
                    }
                    requireNotNull(state.destination) {
                        text(R.string.route_tools_pick_a_destination_first)
                    }
                }

                PhoneRouteCreationMode.COORDINATES -> {
                    requireNotNull(currentLocation) {
                        text(R.string.map_route_tools_current_location_missing)
                    }
                    state.coordinatesDestination()
                }

                PhoneRouteCreationMode.MODIFY_ROUTE -> validateModification(state)

                null ->
                    error(
                        text(R.string.route_tools_choose_a_route_type_first),
                    )
            }
        }.exceptionOrNull()?.message

    private fun validateModification(state: PhoneRouteToolsUiState) {
        val text: (Int) -> String = deps.texts.text
        val route = selectedEditableRoute(state)
        require(route.track.points.size >= 2) {
            text(R.string.route_tools_the_selected_gpx_has_no_editable_route)
        }
        when (state.modificationMode) {
            PhoneRouteModificationMode.RESHAPE_ROUTE -> {
                val anchor =
                    requireNotNull(state.pointA) {
                        text(R.string.route_tools_select_a_route_point_first)
                    }
                val bend =
                    requireNotNull(state.destination) {
                        text(R.string.route_tools_pick_the_new_bend_point_first)
                    }
                require(anchor != bend) {
                    text(R.string.route_tools_select_two_different_points)
                }
                requireNearRoute(route, anchor)
            }

            PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B,
            PhoneRouteModificationMode.KEEP_ONLY_A_TO_B,
            -> {
                val pointA =
                    requireNotNull(state.pointA) {
                        text(R.string.route_tools_pick_point_a_on_the_route_first)
                    }
                val pointB =
                    requireNotNull(state.pointB) {
                        text(R.string.route_tools_pick_point_b_on_the_route_first)
                    }
                require(pointA != pointB) {
                    text(R.string.route_tools_select_two_different_points_on_the_route)
                }
                requireNearRoute(route, pointA)
                requireNearRoute(route, pointB)
                requireDifferentRoutePoints(route, pointA, pointB)
            }

            PhoneRouteModificationMode.TRIM_START_TO_HERE ->
                requireNotNull(state.pointA) {
                    text(R.string.route_tools_pick_the_new_start_first)
                }

            PhoneRouteModificationMode.TRIM_END_FROM_HERE ->
                requireNotNull(state.pointB) {
                    text(R.string.route_tools_pick_the_new_end_first)
                }

            PhoneRouteModificationMode.REVERSE_GPX -> Unit
        }
    }

    private suspend fun createAndSave(
        state: PhoneRouteToolsUiState,
        currentLocation: PhoneMapLocation?,
        draftPoints: List<TrailPoint>?,
    ): RouteLibraryUiState {
        val generated =
            when (state.mode) {
                PhoneRouteCreationMode.CURRENT_TO_DESTINATION,
                PhoneRouteCreationMode.POINT_A_TO_B,
                PhoneRouteCreationMode.MULTI_POINT_CHAIN,
                -> newRouteOutput(checkNotNull(draftPoints))

                PhoneRouteCreationMode.COORDINATES ->
                    deps.createRoute(
                        routeRequest(
                            origin = requireNotNull(currentLocation).toGeoPoint(),
                            destination = state.coordinatesDestination(),
                        ),
                    )

                PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION ->
                    editedOutput(
                        route = selectedEditableRoute(state),
                        points = checkNotNull(draftPoints),
                        suffix = "extended",
                    )

                PhoneRouteCreationMode.MODIFY_ROUTE -> createModifiedRoute(state)
                null ->
                    error(
                        text(R.string.route_tools_choose_a_route_type_first),
                    )
            }
        return deps.saveGeneratedRoute(generated, state.activity)
    }

    private fun newRouteOutput(points: List<TrailPoint>): BRouterRouteOutput {
        val now = Date()
        val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(now)
        val title = deps.texts.textWith(R.string.route_builder_new_route_name, date)
        return BRouterRouteOutput(
            fileName = "route-${now.time}.gpx",
            title = title,
            gpxBytes = encodePhoneRouteGpx(title, points, includeGuidanceHints = true),
            points = points,
        )
    }

    private suspend fun createModifiedRoute(state: PhoneRouteToolsUiState): BRouterRouteOutput {
        val route = selectedEditableRoute(state)
        val original = route.track.points
        val points =
            when (state.modificationMode) {
                PhoneRouteModificationMode.RESHAPE_ROUTE -> reshapeRoute(route, state)

                PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B -> {
                    val output =
                        deps.createRoute(
                            routeRequest(
                                origin = routePoint(route, requireNotNull(state.pointA)),
                                destination = routePoint(route, requireNotNull(state.pointB)),
                            ),
                        )
                    replacePhoneRouteSection(
                        original = original,
                        pointA = checkNotNull(state.pointA),
                        pointB = checkNotNull(state.pointB),
                        replacement = output.points,
                    )
                }

                PhoneRouteModificationMode.KEEP_ONLY_A_TO_B ->
                    keepPhoneRouteSection(
                        original = original,
                        pointA = checkNotNull(state.pointA),
                        pointB = checkNotNull(state.pointB),
                    )

                PhoneRouteModificationMode.TRIM_START_TO_HERE ->
                    trimStartRoute(route, checkNotNull(state.pointA))

                PhoneRouteModificationMode.TRIM_END_FROM_HERE ->
                    trimEndRoute(route, checkNotNull(state.pointB))

                PhoneRouteModificationMode.REVERSE_GPX -> reversePhoneRoute(original)
            }
        val suffix =
            when (state.modificationMode) {
                PhoneRouteModificationMode.RESHAPE_ROUTE -> "reshaped"
                PhoneRouteModificationMode.REPLACE_SECTION_A_TO_B -> "rerouted"
                PhoneRouteModificationMode.KEEP_ONLY_A_TO_B -> "trimmed"
                PhoneRouteModificationMode.TRIM_START_TO_HERE -> "start-changed"
                PhoneRouteModificationMode.TRIM_END_FROM_HERE -> "end-changed"
                PhoneRouteModificationMode.REVERSE_GPX -> "reversed"
            }
        return editedOutput(route, points, suffix)
    }

    private suspend fun trimStartRoute(
        route: PhoneMapGpxItem,
        target: GeoPoint,
    ): List<TrailPoint> {
        val original = route.track.points
        val nearestIndex = nearestPhoneRoutePointIndex(original, target)
        val nearestPoint = original[nearestIndex].location
        val distance = haversineDistanceMeters(nearestPoint, target)
        if (distance <= ROUTE_ENDPOINT_SNAP_THRESHOLD_METERS) {
            return trimPhoneRouteStart(original, target)
        }
        val routed = deps.createRoute(routeRequest(origin = target, destination = nearestPoint))
        return mergePhoneRoutePoints(routed.points, original.drop(nearestIndex))
    }

    private suspend fun trimEndRoute(
        route: PhoneMapGpxItem,
        target: GeoPoint,
    ): List<TrailPoint> {
        val original = route.track.points
        val nearestIndex = nearestPhoneRoutePointIndex(original, target)
        val nearestPoint = original[nearestIndex].location
        val distance = haversineDistanceMeters(nearestPoint, target)
        if (distance <= ROUTE_ENDPOINT_SNAP_THRESHOLD_METERS) {
            return trimPhoneRouteEnd(original, target)
        }
        val routed = deps.createRoute(routeRequest(origin = nearestPoint, destination = target))
        return mergePhoneRoutePoints(original.take(nearestIndex + 1), routed.points)
    }

    private suspend fun reshapeRoute(
        route: PhoneMapGpxItem,
        state: PhoneRouteToolsUiState,
    ): List<TrailPoint> {
        val original = route.track.points
        val anchor = checkNotNull(state.pointA)
        val bend = checkNotNull(state.destination)
        val anchorIndex = nearestPhoneRoutePointIndex(original, anchor)
        val rejoinIndex =
            original.indices
                .filter { index -> index > anchorIndex }
                .minByOrNull { index -> haversineDistanceMeters(original[index].location, bend) }
                ?: error(
                    text(R.string.route_tools_pick_a_route_point_before_the_end),
                )
        require(rejoinIndex > anchorIndex) {
            text(R.string.route_tools_pick_a_route_point_before_the_end)
        }
        val firstLeg =
            deps.createRoute(
                routeRequest(
                    origin = original[anchorIndex].location,
                    destination = bend,
                ),
            )
        val secondLeg =
            deps.createRoute(
                routeRequest(
                    origin = bend,
                    destination = original[rejoinIndex].location,
                ),
            )
        return mergePhoneRoutePoints(
            original.take(anchorIndex),
            firstLeg.points,
            secondLeg.points,
            original.drop(rejoinIndex + 1),
        )
    }

    private fun editedOutput(
        route: PhoneMapGpxItem,
        points: List<TrailPoint>,
        suffix: String,
    ): BRouterRouteOutput {
        val title = "${route.displayName} $suffix"
        return BRouterRouteOutput(
            fileName = "${route.id}-$suffix.gpx",
            title = title,
            gpxBytes = encodePhoneRouteGpx(title, points),
            points = points,
        )
    }

    private fun routeRequest(
        origin: GeoPoint,
        destination: GeoPoint,
        options: PhoneRouteOptions = _uiState.value.options,
    ): BRouterRouteRequest =
        BRouterRouteRequest(
            origin = origin,
            destination = destination,
            preset = options.preset,
            useElevation = options.useElevation,
            allowFerries = options.allowFerries,
            customHikeParams = options.hike,
        )

    private fun selectedEditableRoute(state: PhoneRouteToolsUiState): PhoneMapGpxItem =
        state.editableRoutes
            .firstOrNull { route -> route.id == state.selectedRouteId && route.isEditable }
            ?: error(
                text(R.string.route_tools_choose_an_editable_gpx_route),
            )

    private fun requireNearRoute(
        route: PhoneMapGpxItem,
        target: GeoPoint,
    ) {
        val distance =
            route.track.points.minOfOrNull { point -> haversineDistanceMeters(point.location, target) }
                ?: error(
                    text(R.string.route_tools_the_selected_gpx_has_no_route_points),
                )
        require(distance <= ROUTE_POINT_MATCH_THRESHOLD_METERS) {
            text(R.string.route_tools_move_the_selected_point_closer_to_the)
        }
    }

    private fun requireDifferentRoutePoints(
        route: PhoneMapGpxItem,
        first: GeoPoint,
        second: GeoPoint,
    ) {
        require(
            nearestPhoneRoutePointIndex(route.track.points, first) !=
                nearestPhoneRoutePointIndex(route.track.points, second),
        ) {
            text(R.string.route_tools_select_two_different_points_on_the_route)
        }
    }

    private fun routePoint(
        route: PhoneMapGpxItem,
        target: GeoPoint,
    ): GeoPoint = route.track.points[nearestPhoneRoutePointIndex(route.track.points, target)].location

    private fun PhoneRouteToolsUiState.coordinatesDestination(): GeoPoint {
        val latitude = parsePhonePoiAxis(coordinateLatitude, latitude = true)
        val longitude = parsePhonePoiAxis(coordinateLongitude, latitude = false)
        require(latitude != null) {
            text(R.string.route_tools_enter_a_valid_latitude_between_90_and)
        }
        require(longitude != null) {
            text(R.string.route_tools_enter_a_valid_longitude_between_180_and)
        }
        return GeoPoint(latitude = latitude, longitude = longitude)
    }

    fun cancel() {
        draftRouter.clear()
        _uiState.value = PhoneRouteToolsUiState()
    }

    fun dismissMessage() {
        _uiState.value = _uiState.value.copy(message = null)
    }

    private fun PhoneMapLocation.toGeoPoint(): GeoPoint = GeoPoint(latitude = latitude, longitude = longitude)

    companion object {
        private const val MIN_CHAIN_POINTS = 2
        private const val ROUTE_POINT_MATCH_THRESHOLD_METERS = 250.0
        private const val ROUTE_ENDPOINT_SNAP_THRESHOLD_METERS = 60.0

        val Factory =
            viewModelFactory {
                initializer {
                    PhoneRouteToolsViewModel(phoneRouteToolsDependencies(checkNotNull(this[APPLICATION_KEY])))
                }
            }
    }
}

/** What [PhoneRouteToolsViewModel] reads or changes outside itself; tests pass stand-ins. */
internal class PhoneRouteToolsDependencies(
    /** Routes one request with BRouter, online or from the offline segments. */
    val createRoute: suspend (BRouterRouteRequest) -> BRouterRouteOutput,
    /** Saves a finished route into the route library, under its Hike | Bike. */
    val saveGeneratedRoute: suspend (BRouterRouteOutput, PhoneActivityProfile) -> RouteLibraryUiState,
    val settings: PhoneRouteToolsSettings,
    val texts: PhoneRouteToolsTexts,
    val io: CoroutineDispatcher = Dispatchers.IO,
)

/** The saved choices the route tools read and change. */
internal class PhoneRouteToolsSettings(
    val general: PhoneGeneralSettingsPreferences,
    val routeTools: PhoneRouteToolsPreferences,
)

/** The route tools' messages and names. */
internal class PhoneRouteToolsTexts(
    val text: (Int) -> String,
    /** A string resource with one text argument. */
    val textWith: (Int, String) -> String,
)

internal fun phoneRouteToolsDependencies(application: Application): PhoneRouteToolsDependencies {
    val planner = PhoneBRouterRoutePlanner(application)
    val repository = RouteLibraryRepository(application)
    return PhoneRouteToolsDependencies(
        createRoute = planner::createRoute,
        saveGeneratedRoute = repository::saveGeneratedRoute,
        settings =
            PhoneRouteToolsSettings(
                general = PhoneGeneralSettingsPreferences(application),
                routeTools = PhoneRouteToolsPreferences(application),
            ),
        texts =
            PhoneRouteToolsTexts(
                text = application::getString,
                textWith = { id, value -> application.getString(id, value) },
            ),
    )
}
