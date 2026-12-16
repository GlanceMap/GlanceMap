package com.glancemap.glancemapcompanionapp.hike

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.captureErrorClass
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.map.*
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceRouteDraft
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.guidance.phoneGuidanceEtaConfig
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.TripPlanDay
import com.glancemap.glancemapcompanionapp.routes.TripPlanDayUi
import com.glancemap.glancemapcompanionapp.weather.*
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceEtaConfig
import com.glancemap.trailcore.guidance.reverseTrailPoints
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/** The saved hike and disposable preview have independent identities and planning metadata. */
@Suppress(
    "LargeClass",
    "TooManyFunctions",
) // Splitting this type is a separate refactor; lint cleanup keeps it intact.
internal class PhoneHikeViewModel(
    private val deps: PhoneHikeDependencies,
) : ViewModel() {
    private val store = deps.store
    private val weatherRepository = deps.weatherRepository
    private val saveLock = Mutex()
    private val models = mutableMapOf<String, PhoneHikeRouteModel>()
    private val forecasts = mutableMapOf<String, List<PhoneHikeWeatherSample>>()
    private val mutableState = MutableStateFlow(PhoneHikeUiState())
    val state = mutableState.asStateFlow()
    val playbackMap = ActivityPlaybackMapState()
    private var generation = 0L
    private var selectionGeneration = 0L
    private var weatherGeneration = 0L
    private var saveGeneration = 0L
    private var cursorSave: Job? = null
    private var locationJob: Job? = null
    private var weatherJob: Job? = null
    private var checkpointJob: Job? = null
    private var latestLocation: PhoneMapLocation? = null
    private var latestIntervalMillis = PHONE_HIKE_DEFAULT_GPS_INTERVAL_MILLIS
    private var lastGuidanceKey: String? = null
    private var guidanceRouteId: String? = null
    private var cameraToken = 0L

    /** Survives a selection superseded by a refresh, so a user's pick still frames its route once loaded. */
    private var framePending = false

    init {
        reload()
        viewModelScope.launch {
            state.first { it.ready }
            PhoneGuidanceSessionStore.state.map { it.session }.distinctUntilChanged().collect { session ->
                if (session == null) {
                    lastGuidanceKey = null
                    guidanceRouteId = null
                    updateLocation(latestLocation)
                    return@collect
                }
                val canonical = if (session.reversed) reverseTrailPoints(session.trackPoints) else session.trackPoints
                val id =
                    withContext(
                        deps.dispatchers.default,
                    ) { phoneHikeRouteId(session.trackId, canonical, session.routeOffsetMeters) }
                guidanceRouteId = id
                if (lastGuidanceKey == "$id:${session.reversed}") return@collect
                lastGuidanceKey = "$id:${session.reversed}"
                guarded {
                    val draft = withContext(deps.dispatchers.io) { deps.routes.loadGuidanceDraft() }
                    val config =
                        draft?.etaConfig
                            ?: defaultDraft(
                                session.trackId,
                                session.trackTitle,
                                canonical,
                                session.routeOffsetMeters,
                            ).etaConfig
                    installRoute(
                        PhoneHikeRoute(
                            id,
                            session.trackId,
                            session.trackTitle,
                            canonical,
                            session.routeOffsetMeters,
                            config,
                        ),
                        session.reversed,
                    )
                    if (state.value.data.todayId != id) updateData(state.value.data.makeToday(id))
                    showSelected()
                }
            }
        }
    }

    fun reload() =
        viewModelScope.launch {
            guarded {
                val data = withContext(deps.dispatchers.io) { store.load() }
                mutableState.value = state.value.copy(data = data, ready = true, loading = false)
                showSelected()
            }
        }

    fun seedToday(
        routeId: String,
        day: TripPlanDayUi? = null,
    ) {
        if (!state.value.canSeedToday()) return
        viewModelScope.launch {
            guarded {
                val route = libraryRoute(routeId)
                if (route != null &&
                    state.value.data.todayId == null
                ) {
                    prepare(PhoneLibraryItem.Gpx(route), day?.day, today = true)
                }
            }
        }
    }

    /** A GPX tapped in the Library becomes Today's hike; the previous one stays open as a tab. */
    fun openFromLibrary(item: PhoneLibraryItem) = prepare(item, null, today = true)

    /** A map GPX opened for analysis goes into its own tab without touching Today's hike. */
    fun preview(item: PhoneMapGpxItem) = prepare(PhoneLibraryItem.FolderGpx(item), null, today = false)

    fun openNewTab(item: PhoneLibraryItem) = prepare(item, null, today = false)

    fun setTripDay(day: TripPlanDayUi) = prepare(PhoneLibraryItem.Gpx(day.route), day.day, today = true)

    /** Opens a trip stage in its own tab, cut to its GPX section, without changing Today's hike. */
    fun openTripDay(
        day: TripPlanDay,
        route: RouteLibraryRoute,
    ) = prepare(PhoneLibraryItem.Gpx(route), day, today = false)

    /** Keeps [routeId]'s tab named after [day] when the trip renames, renumbers or moves it. */
    fun nameTripDayTab(
        routeId: String,
        day: TripPlanDay,
    ) {
        val data = state.value.data.withTabDay(routeId, day.tabDay())
        if (state.value.ready && data != state.value.data) updateData(data)
    }

    fun useLibraryRoute(routeId: String) =
        viewModelScope.launch {
            guarded {
                val route = libraryRoute(routeId)
                if (route != null) prepare(PhoneLibraryItem.Gpx(route), null, today = true)
            }
        }

    private fun prepare(
        item: PhoneLibraryItem,
        day: TripPlanDay?,
        today: Boolean,
    ) {
        if (!state.value.ready) return
        val token = ++generation
        mutableState.value = state.value.copy(loading = true, message = null)
        viewModelScope.launch {
            guarded {
                val draft = withContext(deps.dispatchers.io) { loadDraft(item, day) }
                if (token != generation) return@guarded
                val route =
                    withContext(deps.dispatchers.default) {
                        val id = phoneHikeRouteId(draft.trackId, draft.points, draft.routeOffsetMeters)
                        PhoneHikeRoute(
                            id,
                            draft.trackId,
                            draft.trackTitle,
                            draft.points,
                            draft.routeOffsetMeters,
                            state.value.data
                                .plan(id)
                                .activityProfile
                                ?.let { etaConfigFor(PhoneActivityProfile.fromStorageValue(it)) }
                                ?: draft.etaConfig,
                        )
                    }
                installRoute(route)
                if (token != generation) return@guarded
                val data = state.value.data
                updateData(data.withTabDay(route.id, day?.tabDay()).openTab(route.id, route.title))
                mutableState.value = state.value.copy(revealOnMap = true)
                // A trip day brings its planned date and start, whether it opens as Today's hike or in a tab.
                // Its checkpoints and breaks stay; a day with no start time keeps the one set here. Any other
                // route, recordings included, starts now unless it already has a start today or later.
                val plan = data.plan(route.id)
                val openedPlan =
                    if (day != null) {
                        plan.copy(
                            date = day.plannedDate ?: plan.date,
                            startTime = day.plannedStartTime ?: plan.startTime,
                        )
                    } else {
                        phoneHikePlanStartingNow(plan, Instant.now(), ZoneId.systemDefault())
                    }
                if (openedPlan != plan) updatePlan(openedPlan)
                showSelected(frameCamera = true)
                if (today && token == generation) requestUseForToday()
                PhoneDebugCapture.log("PhoneHike", "event=route_preview_loaded")
            }
        }
    }

    /** Reads the GPX of [item], or only [day]'s section of it, as a guidance draft. Call on IO. */
    private suspend fun loadDraft(
        item: PhoneLibraryItem,
        day: TripPlanDay?,
    ): PhoneGuidanceRouteDraft {
        val points =
            when (item) {
                is PhoneLibraryItem.Gpx -> deps.routes.readLibraryRoutePoints(item.route.id, day)
                is PhoneLibraryItem.FolderGpx -> item.item.track.points
                is PhoneLibraryItem.ReceivedGpx ->
                    item.file
                        .inputStream()
                        .use(CompanionGpxRouteParser::parse)
                        .points
                else -> error("Unsupported route")
            }
        require(points.size >= 2)
        val title = if (day == null) item.title else day.name ?: item.title
        return defaultDraft(item.key, title, points, day?.startDistanceMeters ?: 0.0)
    }

    private suspend fun libraryRoute(routeId: String): RouteLibraryRoute? {
        val routes = withContext(deps.dispatchers.io) { deps.routes.loadLibraryRoutes() }
        return routes.firstOrNull { it.id == routeId }
    }

    private fun etaConfigFor(profile: PhoneActivityProfile): TrailGuidanceEtaConfig {
        val defaults = deps.defaults
        return phoneGuidanceEtaConfig(defaults.loadGpxSettings(), defaults.loadGeneralSettings(), profile)
    }

    /** Re-times the selected route with hike or bike pacing and remembers the choice for this plan. */
    fun setActivity(profile: PhoneActivityProfile) {
        val model = state.value.model
        val plan = state.value.plan
        val unchanged =
            model?.route?.etaConfig?.activityProfile == profile.storageValue &&
                plan?.activityProfile == profile.storageValue
        if (model == null || plan == null || unchanged) return
        viewModelScope.launch {
            guarded {
                val route = model.route.copy(etaConfig = etaConfigFor(profile))
                installRoute(route, model.reversed)
                if (state.value.model !== model) return@guarded
                updatePlan(plan.copy(activityProfile = profile.storageValue))
                mutableState.value = state.value.copy(model = models[route.id])
            }
        }
    }

    private fun defaultDraft(
        trackId: String,
        title: String,
        points: List<TrailPoint>,
        offset: Double,
    ): PhoneGuidanceRouteDraft {
        val general = deps.defaults.loadGeneralSettings()
        return PhoneGuidanceRouteDraft(
            trackId,
            title,
            points,
            offset,
            general.activityProfile.storageValue,
            phoneGuidanceEtaConfig(deps.defaults.loadGpxSettings(), general),
        )
    }

    private suspend fun installRoute(
        route: PhoneHikeRoute,
        reversed: Boolean = false,
    ) {
        val model = withContext(deps.dispatchers.default) { PhoneHikeRouteModel(route, reversed) }
        require(model.totalDistanceMeters > 0.0)
        withContext(deps.dispatchers.io) { store.saveRoute(route) }
        models[route.id] = model
        mutableState.value =
            state.value.copy(
                data = state.value.data.copy(routeTitles = state.value.routeTitles + (route.id to route.title)),
            )
    }

    fun selectToday() {
        val data = state.value.data.selectToday()
        if (data == state.value.data) {
            // The tab is already selected: tapping its title again centres the map on the GPX start.
            val request = PhoneHikeCameraRequest(++cameraToken, PhoneHikeCameraTarget.START)
            mutableState.value = state.value.copy(revealOnMap = true, cameraRequest = request)
            return
        }
        ++generation
        updateData(data)
        mutableState.value = state.value.copy(revealOnMap = true)
        viewModelScope.launch { guarded { showSelected(frameCamera = true) } }
    }

    fun selectPreviewTab(routeId: String) {
        val data = state.value.data.selectPreviewTab(routeId)
        if (data == state.value.data) {
            // The tab is already selected: tapping its title again centres the map on the GPX start.
            val request = PhoneHikeCameraRequest(++cameraToken, PhoneHikeCameraTarget.START)
            mutableState.value = state.value.copy(revealOnMap = true, cameraRequest = request)
            return
        }
        ++generation
        updateData(data)
        mutableState.value = state.value.copy(revealOnMap = true)
        viewModelScope.launch { guarded { showSelected(frameCamera = true) } }
    }

    /** Opens a trip as the Trip tab; its content comes from the Trip Plan state, not a route model. */
    fun openTrip(
        tripId: String,
        title: String,
    ) = changeTripTab { it.openTrip(tripId, title) }

    fun selectTrip() = changeTripTab(PhoneHikeWorkspaceData::selectTrip)

    fun closeTrip() = changeTripTab(PhoneHikeWorkspaceData::closeTrip)

    private fun changeTripTab(change: (PhoneHikeWorkspaceData) -> PhoneHikeWorkspaceData) {
        if (!state.value.ready) return
        val data = change(state.value.data)
        if (data == state.value.data) return
        ++generation
        updateData(data)
        viewModelScope.launch { guarded { showSelected() } }
    }

    /** Closes a tab; closing Today's hike while phone guidance follows it asks first. */
    fun requestCloseTab(routeId: String) {
        if (routeId == state.value.data.todayId && todayGuided()) {
            mutableState.value = state.value.copy(pendingClose = PhoneHikePendingClose(routeId))
        } else {
            closeTab(routeId)
        }
    }

    fun requestCloseAllTabs() {
        if (todayGuided()) {
            mutableState.value = state.value.copy(pendingClose = PhoneHikePendingClose(null))
        } else {
            closeTabs(state.value.data.closeAllTabs())
        }
    }

    fun dismissClose() {
        mutableState.value = state.value.copy(pendingClose = null)
    }

    fun confirmClose() =
        viewModelScope.launch {
            guarded {
                val pending = state.value.pendingClose ?: return@guarded
                mutableState.value = state.value.copy(pendingClose = null)
                if (todayGuided()) {
                    deps.stopGuidance()
                    withTimeout(10_000L) { PhoneGuidanceSessionStore.state.first { it.session == null } }
                }
                pending.routeId?.let(::closeTab) ?: closeTabs(state.value.data.closeAllTabs())
            }
        }

    private fun todayGuided(): Boolean =
        state.value.data.todayId
            ?.let { models[it] }
            ?.let(::matchesGuidance) == true

    private fun closeTab(routeId: String) = closeTabs(state.value.data.closeTab(routeId))

    private fun closeTabs(next: PhoneHikeWorkspaceData) {
        val current = state.value.data
        val data = next
        if (data === current) return
        ++generation
        updateData(data)
        val selectionChanged = data.selectedId != current.selectedId
        if (selectionChanged) {
            mutableState.value = state.value.copy(revealOnMap = true)
        }
        viewModelScope.launch { guarded { showSelected(frameCamera = selectionChanged) } }
    }

    /**
     * Makes the selected tab Today's hike. Nothing is lost (the previous Today's hike stays open in a tab), so this
     * only asks first when phone guidance is following another route and would stop.
     */
    fun requestUseForToday() {
        val data = state.value.data
        val id = data.selectedId ?: return
        if (id == data.todayId) return
        if (PhoneGuidanceSessionStore.state.value.session != null && !matchesGuidance(state.value.model)) {
            mutableState.value = state.value.copy(pendingTodayId = id)
        } else {
            promote(id)
        }
    }

    fun dismissPromotion() {
        mutableState.value = state.value.copy(pendingTodayId = null)
    }

    fun confirmPromotion() =
        viewModelScope.launch {
            guarded {
                val id = state.value.pendingTodayId ?: return@guarded
                if (PhoneGuidanceSessionStore.state.value.session != null && !matchesGuidance(models[id])) {
                    deps.stopGuidance()
                    withTimeout(10_000L) { PhoneGuidanceSessionStore.state.first { it.session == null } }
                }
                promote(id)
            }
        }

    private fun promote(id: String) {
        updateData(state.value.data.makeToday(id))
        mutableState.value = state.value.copy(pendingTodayId = null)
        viewModelScope.launch { guarded { showSelected() } }
    }

    /**
     * Loads the selected tab's route. Only a user's selection frames it on the map ([frameCamera]); refreshes from
     * startup, guidance-session changes and tab bookkeeping update the data without moving the camera.
     */
    private suspend fun showSelected(frameCamera: Boolean = false) {
        if (frameCamera) framePending = true
        val token = ++selectionGeneration
        ++weatherGeneration
        weatherJob?.cancel()
        checkpointJob?.cancel()
        val id = state.value.data.selectedId
        val model =
            id?.let {
                models[it] ?: withContext(deps.dispatchers.io) { store.loadRoute(it) }?.let { route ->
                    withContext(deps.dispatchers.default) { PhoneHikeRouteModel(route) }
                }
            }
        if (token != selectionGeneration || id != state.value.data.selectedId) return
        if (id != null && model != null) models[id] = model
        val retained =
            listOfNotNull(state.value.data.todayId, state.value.data.previewId)
                .plus(
                    state.value.data.previewTabs
                        .map(PhoneHikePreviewTab::routeId),
                ).toSet()
        models.keys.retainAll(retained)
        forecasts.keys.retainAll(retained)
        mutableState.value =
            state.value.copy(
                model = model,
                loading = false,
                weatherLoading = false,
                weather = forecasts[id].orEmpty(),
                message =
                    if (id !=
                        null &&
                        model == null
                    ) {
                        R.string.hike_load_failed
                    } else {
                        null
                    },
                checkpointDraft = null,
                pendingTodayId = null,
                pickingCheckpoint = false,
                currentPosition = null,
                cursorPlannedSeconds = null,
                cameraRequest =
                    if (framePending) {
                        PhoneHikeCameraRequest(++cameraToken, PhoneHikeCameraTarget.ROUTE)
                    } else {
                        state.value.cameraRequest
                    },
            )
        framePending = false
        updateLocation(latestLocation)
        showSavedWeather(id, model)
    }

    /** Shows the forecasts already saved along the route (a trip's download, say), without any request. */
    private fun showSavedWeather(
        id: String?,
        model: PhoneHikeRouteModel?,
    ) {
        if (id == null || model == null || forecasts[id] != null) return
        val plan = state.value.plan ?: return
        val token = weatherGeneration
        weatherJob =
            viewModelScope.launch {
                val positions = phoneHikeWeatherPositions(model, plan)
                val samples = savedPhoneHikeWeatherSamples(positions, weatherRepository.savedNearReader())
                PhoneDebugCapture.log("PhoneHike", "event=weather_saved samples=${samples.size}/${positions.size}")
                val current = token == weatherGeneration && state.value.data.selectedId == id
                if (samples.isEmpty() || !current) return@launch
                forecasts[id] = samples
                mutableState.value = state.value.copy(weather = samples)
            }
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun inspect(distanceMeters: Double) {
        val model = state.value.model ?: return
        val point = model.atDistance(distanceMeters) ?: return
        updatePlan(
            (state.value.plan ?: return).copy(
                cursorSegmentIndex = point.segmentIndex,
                cursorFraction = point.fraction,
                inspecting = true,
            ),
            debounce = true,
        )
        mutableState.value = state.value.copy(cursorPlannedSeconds = null)
    }

    fun inspectPlannedTime(seconds: Double) {
        val model = state.value.model ?: return
        val plan = state.value.plan ?: return
        val timeline = PhoneHikeTimeline(model, plan)
        val time = seconds.coerceIn(0.0, timeline.totalSeconds)
        val point = timeline.atSeconds(time)
        updatePlan(
            plan.copy(cursorSegmentIndex = point.segmentIndex, cursorFraction = point.fraction, inspecting = true),
            debounce = true,
        )
        mutableState.value = state.value.copy(cursorPlannedSeconds = time)
    }

    fun returnToLive() {
        val plan = state.value.plan ?: return
        updatePlan(plan.copy(inspecting = false))
        val request = PhoneHikeCameraRequest(++cameraToken, PhoneHikeCameraTarget.RETURN_TO_LIVE)
        mutableState.value = state.value.copy(cameraRequest = request)
    }

    /** The map calls this before acting, so a request moves the camera at most once, even if the map recomposes. */
    fun consumeCameraRequest(token: Long) {
        if (state.value.cameraRequest?.token == token) mutableState.value = state.value.copy(cameraRequest = null)
    }

    /** Clears the profile cursor and its map marker without moving the camera. */
    fun stopInspecting() {
        val plan = state.value.plan ?: return
        if (plan.inspecting) updatePlan(plan.copy(inspecting = false))
    }

    fun beginCheckpoint() {
        val ui = state.value
        val position =
            (if (ui.plan?.inspecting == true) ui.cursor else ui.currentPosition) ?: ui.model?.atDistance(0.0) ?: return
        beginCheckpoint(position, "", UUID.randomUUID().toString(), position.coordinate)
    }

    /** Starts a break draft at the profile cursor, or at the live position when not inspecting. */
    fun beginBreak() {
        val ui = state.value
        val position =
            (if (ui.plan?.inspecting == true) ui.cursor else ui.currentPosition) ?: ui.model?.atDistance(0.0) ?: return
        mutableState.value =
            ui.copy(
                checkpointDraft =
                    PhoneHikeCheckpointDraft(
                        position,
                        deps.defaults.breakName(),
                        UUID.randomUUID().toString(),
                        position.coordinate,
                        stopMinutes = PHONE_HIKE_DEFAULT_BREAK_MINUTES,
                        isBreak = true,
                    ),
                pickingCheckpoint = false,
            )
    }

    private fun beginCheckpoint(
        position: PhoneHikePosition,
        name: String,
        placeId: String,
        point: GeoPoint,
    ) {
        mutableState.value =
            state.value.copy(
                checkpointDraft = PhoneHikeCheckpointDraft(position, name, placeId, point),
                pickingCheckpoint = false,
                mapNotice = null,
            )
    }

    /** A map tap requested through [pickMapPoint]; not saved, so it ends with the process. */
    private var mapPointRequest: ((GeoPoint) -> Unit)? = null

    fun pickCheckpointOnMap() {
        mutableState.value = state.value.copy(pickingCheckpoint = true)
    }

    /**
     * Borrows the map's checkpoint pick for another panel (the Trip tab): the next tapped point goes to
     * [onPicked] instead of becoming a checkpoint.
     */
    fun pickMapPoint(onPicked: (GeoPoint) -> Unit) {
        mapPointRequest = onPicked
        mutableState.value = state.value.copy(pickingCheckpoint = true)
    }

    fun cancelMapPoint() {
        if (mapPointRequest != null) cancelCheckpoint()
    }

    fun cancelCheckpoint() {
        mapPointRequest = null
        checkpointJob?.cancel()
        mutableState.value = state.value.copy(checkpointDraft = null, pickingCheckpoint = false, mapNotice = null)
    }

    fun dismissMapNotice() {
        mutableState.value = state.value.copy(mapNotice = null)
    }

    fun checkpointAt(
        point: GeoPoint,
        name: String = "",
        placeId: String = UUID.randomUUID().toString(),
        requireOnRoute: Boolean = true,
    ) {
        mapPointRequest?.let { onPicked ->
            cancelCheckpoint()
            onPicked(point)
            return
        }
        val model = state.value.model ?: return
        if (state.value.mapNotice != null) dismissMapNotice()
        val previous =
            (
                if (state.value.plan?.inspecting ==
                    true
                ) {
                    state.value.cursor
                } else {
                    state.value.currentPosition
                }
            )?.distanceMeters
        checkpointJob?.cancel()
        checkpointJob =
            viewModelScope.launch {
                val hit = withContext(deps.dispatchers.default) { model.nearest(point, previous) } ?: return@launch
                if (state.value.model !== model) return@launch
                if (requireOnRoute && hit.second > 75.0) {
                    // Shown on the map, where the user is tapping; picking stays on so the next tap can retry.
                    mutableState.value = state.value.copy(mapNotice = R.string.hike_checkpoint_near_route)
                } else {
                    beginCheckpoint(hit.first, name, placeId, point)
                }
            }
    }

    fun editCheckpoint(checkpoint: PhoneHikeCheckpoint) {
        val position = state.value.model?.position(checkpoint.segmentIndex, checkpoint.fraction) ?: return
        mutableState.value =
            state.value.copy(
                checkpointDraft =
                    PhoneHikeCheckpointDraft(
                        position,
                        checkpoint.name,
                        checkpoint.placeId,
                        GeoPoint(checkpoint.latitude, checkpoint.longitude),
                        checkpoint.id,
                        checkpoint.stopMinutes,
                    ),
            )
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun saveCheckpoint(
        name: String,
        stopMinutes: Int,
    ) {
        val draft = state.value.checkpointDraft ?: return
        val plan = state.value.plan ?: return
        if (plan.repeatsCheckpoint(draft)) {
            cancelCheckpoint()
            return
        }
        val checkpoint =
            draft.toCheckpoint(
                name,
                stopMinutes,
                newId = { UUID.randomUUID().toString() },
                defaultName = { deps.defaults.checkpointName(plan.checkpoints.size + 1) },
            )
        updatePlan(plan.withCheckpoint(checkpoint))
        cancelCheckpoint()
        PhoneDebugCapture.log("PhoneHike", "event=checkpoint_saved count=${plan.checkpoints.size + 1}")
    }

    fun deleteCheckpoint(id: String) {
        state.value.plan?.let {
            updatePlan(
                it.copy(
                    checkpoints =
                        it.checkpoints.filterNot { checkpoint ->
                            checkpoint.id ==
                                id
                        },
                ),
            )
        }
    }

    fun inspectCheckpoint(
        routeId: String,
        checkpoint: PhoneHikeCheckpoint,
    ) {
        ++generation
        mutableState.value = state.value.copy(revealOnMap = true)
        val opened = state.value.data.openTab(routeId, state.value.data.tabTitle(routeId))
        val plan = opened.selectedPlan ?: opened.plan(routeId)
        updateData(
            opened.updateSelectedPlan(
                plan.copy(
                    cursorSegmentIndex = checkpoint.segmentIndex,
                    cursorFraction = checkpoint.fraction,
                    inspecting = true,
                ),
            ),
        )
        viewModelScope.launch { guarded { showSelected(frameCamera = true) } }
    }

    fun saveSchedule(
        date: String,
        time: String,
        zoneId: String?,
    ) {
        LocalDate.parse(date)
        LocalTime.parse(time)
        zoneId?.let(ZoneId::of)
        state.value.plan?.let { updatePlan(it.copy(date = date, startTime = time, zoneId = zoneId)) }
    }

    /** Saves a start moved on the timeline graph, keeping the plan's explicit time zone if it has one. */
    fun shiftDeparture(
        departure: Instant,
        zone: ZoneId,
    ) {
        val plan = state.value.plan ?: return
        val local = departure.atZone(plan.zoneId?.let(ZoneId::of) ?: zone)
        saveSchedule(local.toLocalDate().toString(), local.toLocalTime().format(HIKE_TIME_FORMAT), plan.zoneId)
    }

    fun consumeMapReveal() {
        mutableState.value = state.value.copy(revealOnMap = false)
    }

    fun updateLocation(
        location: PhoneMapLocation?,
        expectedIntervalMillis: Long = latestIntervalMillis,
    ) {
        latestLocation = location
        latestIntervalMillis = expectedIntervalMillis
        locationJob?.cancel()
        val model = state.value.model ?: return
        val guidance = PhoneGuidanceSessionStore.state.value
        mutableState.value =
            state.value.copy(
                currentFixElapsedMillis = location?.fixElapsedRealtimeMillis,
                currentExpectedIntervalMillis = expectedIntervalMillis,
            )
        locationJob =
            viewModelScope.launch {
                val position =
                    withContext(deps.dispatchers.default) {
                        when {
                            location == null -> null
                            matchesGuidance(model) && (guidance.guidance?.offRoute == true || guidance.paused) -> null
                            matchesGuidance(
                                model,
                            ) &&
                                guidance.message == PhoneGuidanceMessage.ACTIVE ->
                                guidance.guidance
                                    ?.distanceFromStartMeters
                                    ?.let(
                                        model::atDistance,
                                    )
                            else ->
                                model
                                    .nearest(
                                        GeoPoint(location.latitude, location.longitude),
                                        state.value.currentPosition?.distanceMeters,
                                    )?.takeIf {
                                        it.second <=
                                            40.0
                                    }?.first
                        }
                    }
                if (state.value.model === model) mutableState.value = state.value.copy(currentPosition = position)
            }
    }

    fun matchesGuidance(model: PhoneHikeRouteModel?): Boolean {
        val session = PhoneGuidanceSessionStore.state.value.session ?: return false
        return model != null && model.route.id == guidanceRouteId && session.reversed == model.reversed
    }

    @Suppress(
        "InstanceOfCheckForException",
        "ReturnCount",
        "TooGenericExceptionCaught",
    ) // Keeps the existing failure handling, branch order, early exits unchanged.
    fun loadWeather(forceRefresh: Boolean = false) {
        val model = state.value.model ?: return
        val plan = state.value.plan ?: return
        val id = model.route.id
        if (state.value.weatherLoading) return
        val token = ++weatherGeneration
        mutableState.value = state.value.copy(weatherLoading = true, message = null)
        weatherJob =
            viewModelScope.launch {
                val startedAt = System.nanoTime()
                try {
                    val positions = phoneHikeWeatherPositions(model, plan)
                    PhoneDebugCapture.log(
                        "PhoneHike",
                        "event=weather_load_started points=${positions.size} refresh=$forceRefresh",
                    )
                    val samples =
                        fetchPhoneHikeWeatherSamples(positions) { location ->
                            weatherRepository.forecast(location, forceRefresh, requireHourlyForecast = true)
                        }
                    if (token != weatherGeneration || state.value.data.selectedId != id) return@launch
                    check(samples.isNotEmpty())
                    forecasts[id] = samples
                    mutableState.value =
                        state.value.copy(
                            weather = samples,
                            message = phoneHikeWeatherLoadedMessage(samples.size, positions.size),
                        )
                    PhoneDebugCapture.log(
                        "PhoneHike",
                        "event=weather_loaded samples=${samples.size}/${positions.size} " +
                            "duration_ms=${(System.nanoTime() - startedAt) / NANOS_PER_MILLI}",
                    )
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    PhoneDebugCapture.log(
                        "PhoneHike",
                        "event=weather_load_failed duration_ms=${(System.nanoTime() - startedAt) / NANOS_PER_MILLI} " +
                            "exception=${captureErrorClass(error)}",
                    )
                    if (token == weatherGeneration &&
                        state.value.data.selectedId == id
                    ) {
                        mutableState.value =
                            state.value.copy(message = R.string.hike_weather_unavailable)
                    }
                } finally {
                    if (token == weatherGeneration) mutableState.value = state.value.copy(weatherLoading = false)
                }
            }
    }

    private fun updatePlan(
        plan: PhoneHikePlan,
        debounce: Boolean = false,
    ) {
        updateData(state.value.data.updateSelectedPlan(plan), debounce)
    }

    private fun updateData(
        data: PhoneHikeWorkspaceData,
        debounce: Boolean = false,
    ) {
        mutableState.value = state.value.copy(data = data, message = null)
        if (!state.value.ready) return
        val token = ++saveGeneration
        cursorSave?.cancel()
        cursorSave =
            viewModelScope.launch {
                if (debounce) delay(400L)
                saveLock.withLock {
                    if (token == saveGeneration) guarded { withContext(deps.dispatchers.io) { store.save(data) } }
                }
            }
    }

    @Suppress(
        "InstanceOfCheckForException",
        "TooGenericExceptionCaught",
    ) // Keeps the existing failure handling unchanged.
    private suspend fun guarded(action: suspend () -> Unit) {
        try {
            action()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            mutableState.value = state.value.copy(loading = false, message = R.string.hike_load_failed)
            PhoneDebugCapture.log("PhoneHike", "event=operation_failed")
        }
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer { PhoneHikeViewModel(phoneHikeDependencies(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}

private const val NANOS_PER_MILLI = 1_000_000L
