package com.glancemap.glancemapcompanionapp.hike

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.map.*
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.MissionPlanDay
import com.glancemap.glancemapcompanionapp.routes.MissionPlanDayUi
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.weather.*
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceEtaConfig
import com.glancemap.trailcore.guidance.reverseTrailPoints
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

internal data class PhoneHikeCheckpointDraft(
    val position: PhoneHikePosition,
    val name: String,
    val placeId: String,
    val location: GeoPoint,
    val checkpointId: String? = null,
    val stopMinutes: Int = 0,
    /** A break is a timed stop at the cursor; it is saved as a checkpoint with a stop. */
    val isBreak: Boolean = false,
)

/** A close waiting for confirmation because phone guidance follows Today's hike; a null [routeId] closes all tabs. */
internal data class PhoneHikePendingClose(
    val routeId: String?,
)

internal data class PhoneHikeWeatherSample(
    val segmentIndex: Int,
    val fraction: Double,
    val forecast: WeatherForecast,
    val stale: Boolean,
)

internal data class PhoneHikeUiState(
    val data: PhoneHikeWorkspaceData = PhoneHikeWorkspaceData(),
    val model: PhoneHikeRouteModel? = null,
    val ready: Boolean = false,
    val loading: Boolean = true,
    val weatherLoading: Boolean = false,
    val weather: List<PhoneHikeWeatherSample> = emptyList(),
    val message: Int? = null,
    val pendingTodayId: String? = null,
    val pendingClose: PhoneHikePendingClose? = null,
    val checkpointDraft: PhoneHikeCheckpointDraft? = null,
    val pickingCheckpoint: Boolean = false,
    /** A short notice the map shows on top while picking, such as a tap too far from the GPX. */
    val mapNotice: Int? = null,
    val currentPosition: PhoneHikePosition? = null,
    val cursorPlannedSeconds: Double? = null,
    val currentFixElapsedMillis: Long? = null,
    val currentDeliveryIntervalMillis: Long = 3_000L,
    /** A one-shot camera move asked for by a user action; the map consumes it by token. */
    val cameraRequest: PhoneHikeCameraRequest? = null,
    val revealOnMap: Boolean = false,
) {
    val routeTitles: Map<String, String> get() = data.routeTitles
    val plan: PhoneHikePlan? get() = data.selectedPlan
    val cursor: PhoneHikePosition? get() = plan?.let { model?.position(it.cursorSegmentIndex, it.cursorFraction) }
}

/** The saved hike and disposable preview have independent identities and planning metadata. */
@Suppress(
    "LargeClass",
    "TooManyFunctions",
) // Splitting this type is a separate refactor; lint cleanup keeps it intact.
internal class PhoneHikeViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val store = PhoneHikeStore(File(application.filesDir, "hikes"))
    private val routes = RouteLibraryRepository(application)
    private val weatherRepository =
        WeatherForecastRepository(OpenMeteoWeatherForecastProvider(), FileWeatherForecastStore(application))
    private val saveLock = Mutex()
    private val models = mutableMapOf<String, PhoneHikeRouteModel>()
    private val forecasts = mutableMapOf<String, List<PhoneHikeWeatherSample>>()
    private val mutableState = MutableStateFlow(PhoneHikeUiState())
    val state = mutableState.asStateFlow()
    private var generation = 0L
    private var selectionGeneration = 0L
    private var weatherGeneration = 0L
    private var saveGeneration = 0L
    private var cursorSave: Job? = null
    private var locationJob: Job? = null
    private var weatherJob: Job? = null
    private var checkpointJob: Job? = null
    private var latestLocation: PhoneMapLocation? = null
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
                        Dispatchers.Default,
                    ) { phoneHikeRouteId(session.trackId, canonical, session.routeOffsetMeters) }
                guidanceRouteId = id
                if (lastGuidanceKey == "$id:${session.reversed}") return@collect
                lastGuidanceKey = "$id:${session.reversed}"
                guarded {
                    val draft = withContext(Dispatchers.IO) { PhoneGuidanceDraftStore(application).loadRoute() }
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
                val data = withContext(Dispatchers.IO) { store.load() }
                mutableState.value = state.value.copy(data = data, ready = true, loading = false)
                showSelected()
            }
        }

    fun seedToday(
        routeId: String,
        day: MissionPlanDayUi? = null,
    ) {
        if (!state.value.canSeedToday()) return
        viewModelScope.launch {
            guarded {
                val route = withContext(Dispatchers.IO) { routes.load().routes.firstOrNull { it.id == routeId } }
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

    fun setMissionDay(day: MissionPlanDayUi) = prepare(PhoneLibraryItem.Gpx(day.route), day.day, today = true)

    /** Opens a mission stage in its own tab, cut to its GPX section, without changing Today's hike. */
    fun openMissionDay(day: MissionPlanDayUi) = openMissionDay(day.day, day.route)

    fun openMissionDay(
        day: MissionPlanDay,
        route: RouteLibraryRoute,
    ) = prepare(PhoneLibraryItem.Gpx(route), day, today = false)

    fun useLibraryRoute(routeId: String) =
        viewModelScope.launch {
            guarded {
                val route = withContext(Dispatchers.IO) { routes.load().routes.firstOrNull { it.id == routeId } }
                if (route != null) prepare(PhoneLibraryItem.Gpx(route), null, today = true)
            }
        }

    @Suppress("CyclomaticComplexMethod", "LongMethod") // Keeps the existing branch order unchanged.
    private fun prepare(
        item: PhoneLibraryItem,
        day: MissionPlanDay?,
        today: Boolean,
    ) {
        if (!state.value.ready) return
        val token = ++generation
        mutableState.value = state.value.copy(loading = true, message = null)
        viewModelScope.launch {
            guarded {
                val draft =
                    withContext(Dispatchers.IO) {
                        val points =
                            when (item) {
                                is PhoneLibraryItem.Gpx -> {
                                    val uri =
                                        if (day !=
                                            null
                                        ) {
                                            routes.contentUriFor(day)
                                        } else {
                                            routes.contentUriFor(item.route.id)
                                        }
                                    requireNotNull(uri)
                                    getApplication<Application>()
                                        .contentResolver
                                        .openInputStream(uri)
                                        ?.use(CompanionGpxRouteParser::parse)
                                        ?.points ?: error("Missing route")
                                }
                                is PhoneLibraryItem.FolderGpx -> item.item.track.points
                                is PhoneLibraryItem.ReceivedGpx ->
                                    item.file
                                        .inputStream()
                                        .use(CompanionGpxRouteParser::parse)
                                        .points
                                else -> error("Unsupported route")
                            }
                        require(points.size >= 2)
                        defaultDraft(
                            item.key,
                            if (day ==
                                null
                            ) {
                                item.title
                            } else {
                                day.name ?: item.title
                            },
                            points,
                            day?.startDistanceMeters ?: 0.0,
                        )
                    }
                if (token != generation) return@guarded
                val route =
                    withContext(Dispatchers.Default) {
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
                updateData(data.openTab(route.id, route.title))
                mutableState.value = state.value.copy(revealOnMap = true)
                // A mission day brings its planned date and start, whether it opens as Today's hike or in a tab.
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

    private fun etaConfigFor(profile: PhoneActivityProfile): TrailGuidanceEtaConfig {
        val app = getApplication<Application>()
        return phoneGuidanceEtaConfig(
            PhoneMapGpxSettingsPreferences(app).load(),
            PhoneGeneralSettingsPreferences(app).load(),
            profile,
        )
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
        val app = getApplication<Application>()
        val general = PhoneGeneralSettingsPreferences(app).load()
        return PhoneGuidanceRouteDraft(
            trackId,
            title,
            points,
            offset,
            general.activityProfile.storageValue,
            phoneGuidanceEtaConfig(PhoneMapGpxSettingsPreferences(app).load(), general),
        )
    }

    private suspend fun installRoute(
        route: PhoneHikeRoute,
        reversed: Boolean = false,
    ) {
        val model = withContext(Dispatchers.Default) { PhoneHikeRouteModel(route, reversed) }
        require(model.totalDistanceMeters > 0.0)
        withContext(Dispatchers.IO) { store.saveRoute(route) }
        models[route.id] = model
        mutableState.value =
            state.value.copy(
                data = state.value.data.copy(routeTitles = state.value.routeTitles + (route.id to route.title)),
            )
    }

    fun selectToday() {
        val data = state.value.data.selectToday()
        if (data == state.value.data) return
        ++generation
        updateData(data)
        mutableState.value = state.value.copy(revealOnMap = true)
        viewModelScope.launch { guarded { showSelected(frameCamera = true) } }
    }

    fun selectPreviewTab(routeId: String) {
        val data = state.value.data.selectPreviewTab(routeId)
        if (data === state.value.data) return
        ++generation
        updateData(data)
        mutableState.value = state.value.copy(revealOnMap = true)
        viewModelScope.launch { guarded { showSelected(frameCamera = true) } }
    }

    /** Opens an adventure as the Mission tab; its content comes from the Mission Plan state, not a route model. */
    fun openMission(
        adventureId: String,
        title: String,
    ) = changeMissionTab { it.openMission(adventureId, title) }

    fun selectMission() = changeMissionTab(PhoneHikeWorkspaceData::selectMission)

    fun closeMission() = changeMissionTab(PhoneHikeWorkspaceData::closeMission)

    private fun changeMissionTab(change: (PhoneHikeWorkspaceData) -> PhoneHikeWorkspaceData) {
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
                    PhoneRecordingService.request(getApplication(), PhoneRecordingService.ACTION_GUIDANCE_STOP)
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
                    PhoneRecordingService.request(getApplication(), PhoneRecordingService.ACTION_GUIDANCE_STOP)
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
                models[it] ?: withContext(Dispatchers.IO) { store.loadRoute(it) }?.let { route ->
                    withContext(Dispatchers.Default) { PhoneHikeRouteModel(route) }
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
                        getApplication<Application>().getString(R.string.hike_break_default),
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
     * Borrows the map's checkpoint pick for another panel (the Mission tab): the next tapped point goes to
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
                val hit = withContext(Dispatchers.Default) { model.nearest(point, previous) } ?: return@launch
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

    @Suppress("ComplexCondition", "ReturnCount") // Keeps the existing branch order, early exits unchanged.
    fun saveCheckpoint(
        name: String,
        stopMinutes: Int,
    ) {
        val draft = state.value.checkpointDraft ?: return
        val plan = state.value.plan ?: return
        if (plan.checkpoints.any {
                it.id != draft.checkpointId &&
                    it.placeId == draft.placeId &&
                    it.segmentIndex == draft.position.segmentIndex &&
                    kotlin.math.abs(it.fraction - draft.position.fraction) < 0.0001
            }
        ) {
            cancelCheckpoint()
            return
        }
        val checkpoint =
            PhoneHikeCheckpoint(
                draft.checkpointId ?: UUID.randomUUID().toString(),
                draft.placeId,
                name.trim().take(100).ifBlank {
                    getApplication<Application>().getString(
                        R.string.hike_checkpoint_default,
                        plan.checkpoints.size + 1,
                    )
                },
                draft.location.latitude,
                draft.location.longitude,
                draft.position.segmentIndex,
                draft.position.fraction,
                stopMinutes.coerceIn(0, 1_440),
            )
        updatePlan(plan.copy(checkpoints = plan.checkpoints.filterNot { it.id == checkpoint.id } + checkpoint))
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

    fun updateLocation(location: PhoneMapLocation?) {
        latestLocation = location
        locationJob?.cancel()
        val model = state.value.model ?: return
        val guidance = PhoneGuidanceSessionStore.state.value
        val interval = guidance.guidance?.alertGpsDeliveryIntervalMs ?: 3_000L
        mutableState.value =
            state.value.copy(
                currentFixElapsedMillis = location?.fixElapsedRealtimeMillis,
                currentDeliveryIntervalMillis = interval,
            )
        locationJob =
            viewModelScope.launch {
                val position =
                    withContext(Dispatchers.Default) {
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
        "LongMethod",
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
                try {
                    val positions = phoneHikeWeatherPositions(model, plan)
                    val semaphore = Semaphore(2)
                    val samples =
                        coroutineScope {
                            positions
                                .map { point ->
                                    async {
                                        semaphore.withPermit {
                                            try {
                                                val result =
                                                    weatherRepository.forecast(
                                                        WeatherForecastLocation(
                                                            point.coordinate.latitude,
                                                            point.coordinate.longitude,
                                                            point.elevationMeters,
                                                            "Route forecast",
                                                        ),
                                                        forceRefresh,
                                                        requireHourlyForecast = true,
                                                    )
                                                PhoneHikeWeatherSample(
                                                    point.segmentIndex,
                                                    point.fraction,
                                                    result.forecast,
                                                    result.source == WeatherForecastSource.STALE_CACHE,
                                                )
                                            } catch (error: Exception) {
                                                if (error is CancellationException) throw error
                                                null
                                            }
                                        }
                                    }
                                }.awaitAll()
                                .filterNotNull()
                        }
                    if (token != weatherGeneration || state.value.data.selectedId != id) return@launch
                    check(samples.isNotEmpty())
                    forecasts[id] = samples
                    mutableState.value =
                        state.value.copy(
                            weather = samples,
                            message =
                                if (samples.size <
                                    positions.size
                                ) {
                                    R.string.hike_weather_partial
                                } else {
                                    null
                                },
                        )
                    PhoneDebugCapture.log("PhoneHike", "event=weather_loaded samples=${samples.size}")
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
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
                    if (token == saveGeneration) guarded { withContext(Dispatchers.IO) { store.save(data) } }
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
}

/** Today's hike is seeded once, after loading, and only while the user has not chosen one. */
private fun PhoneHikeUiState.canSeedToday(): Boolean = ready && data.todayId == null && !data.todayChosen && !loading
