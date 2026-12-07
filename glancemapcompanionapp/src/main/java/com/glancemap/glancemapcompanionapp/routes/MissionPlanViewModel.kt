package com.glancemap.glancemapcompanionapp.routes

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionJourneyDiagnostics
import com.glancemap.glancemapcompanionapp.diagnostics.MissionDayUpdateDiagnosticFields
import com.glancemap.glancemapcompanionapp.diagnostics.MissionDayWeatherDiagnosticSummary
import com.glancemap.glancemapcompanionapp.diagnostics.MissionPlanMutationOperation
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganizationStore
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.weather.FileWeatherForecastStore
import com.glancemap.glancemapcompanionapp.weather.OpenMeteoWeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastRepository
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastSource
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.UUID

@Suppress(
    "LongMethod",
    "TooManyFunctions",
    "LargeClass",
) // Splitting this type is a separate refactor; lint cleanup keeps it intact.
class MissionPlanViewModel internal constructor(
    private val deps: MissionPlanDependencies,
) : ViewModel() {
    private val missionPlanRepository = deps.missionPlans
    private val routeLibraryRepository = deps.routes.library
    private val weatherForecastRepository = deps.weather
    private val io = deps.io
    private val mutationMutex = Mutex()
    private val weatherRequests = Semaphore(MAX_PARALLEL_WEATHER_REQUESTS)
    private val routeDetailsCache = mutableMapOf<RouteLibraryRoute, RouteLibraryRouteDetails>()
    private val _uiState = MutableStateFlow(MissionPlanUiState())
    val uiState: StateFlow<MissionPlanUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, message = null)
            mutationMutex.withLock {
                routeDetailsCache.clear()
                updateFromRepository()
            }
        }
    }

    fun addDay(routeId: String) {
        CompanionJourneyDiagnostics.missionPlanMutationStarted(MissionPlanMutationOperation.ADD_DAY)
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.ADD_DAY) { missionPlanRepository.addDay(routeId) }
        }
    }

    fun saveAdventure(
        id: String?,
        update: MissionAdventureUpdate,
    ) {
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.UPDATE_ADVENTURE) { missionPlanRepository.saveAdventure(id, update) }
        }
    }

    fun duplicateAdventure(
        id: String,
        duplicate: MissionAdventureDuplicate,
    ) {
        CompanionJourneyDiagnostics.missionPlanMutationStarted(MissionPlanMutationOperation.DUPLICATE_ADVENTURE)
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.DUPLICATE_ADVENTURE) {
                missionPlanRepository.duplicateAdventure(id, duplicate)
            }
        }
    }

    fun deleteAdventure(id: String) = deleteAdventures(setOf(id))

    /** Deletes one or several adventures as one change; their GPX files stay in the library. */
    fun deleteAdventures(ids: Set<String>) {
        if (ids.isEmpty()) return
        CompanionJourneyDiagnostics.missionPlanMutationStarted(MissionPlanMutationOperation.DELETE_ADVENTURE)
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.DELETE_ADVENTURE) { missionPlanRepository.deleteAdventures(ids) }
        }
    }

    fun selectAdventure(id: String) = selectAdventure(id) {}

    internal fun selectAdventure(
        id: String,
        onSelected: () -> Unit,
    ) {
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.SELECT_ADVENTURE) { missionPlanRepository.selectAdventure(id) }
            if (_uiState.value.selectedAdventureId == id) onSelected()
        }
    }

    fun addBlankDay(isRestDay: Boolean) {
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.ADD_DAY) { missionPlanRepository.addDay(isRestDay = isRestDay) }
        }
    }

    fun assignRoute(
        dayId: String,
        routeId: String,
    ) {
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.ASSIGN_ROUTE) {
                missionPlanRepository.assignRoute(dayId, planInput(routeId))
            }
        }
    }

    fun importDayRoute(
        dayId: String,
        uri: Uri,
        onImported: () -> Unit,
    ) = assignDayRoute(dayId, MissionRouteSource.File(uri), onImported)

    /** Uses a GPX picked from the Library for one day; a Library file is saved as a route first. */
    internal fun assignDayRoute(
        dayId: String,
        source: MissionRouteSource,
        onAssigned: () -> Unit,
    ) {
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.ASSIGN_ROUTE) {
                missionPlanRepository.assignRoute(dayId, planInput(routeLibraryRepository.routeIdFor(source)))
            }
            onAssigned()
        }
    }

    /** Uses one library GPX for the whole adventure, split across its hiking days by the saved preference. */
    fun planAdventureRoute(
        routeId: String,
        onPlanned: () -> Unit,
    ) = planAdventureRoute({ routeId }, onPlanned)

    /** Uses one GPX picked from the Library for the whole adventure; a Library file is saved as a route first. */
    internal fun planAdventureRoute(
        source: MissionRouteSource,
        onPlanned: () -> Unit,
    ) = planAdventureRoute({ routeLibraryRepository.routeIdFor(source) }, onPlanned)

    /** Imports a GPX file and uses it for the whole adventure. */
    fun importAdventureRoute(
        uri: Uri,
        onPlanned: () -> Unit,
    ) = planAdventureRoute({ requireNotNull(routeLibraryRepository.importRoute(uri).selectedRouteId) }, onPlanned)

    /** Saves a GPX file into the Library for a new adventure; [onImported] gets its route, or null on failure. */
    internal fun importLibraryRoute(
        source: MissionRouteSource,
        onImported: (RouteLibraryRoute?) -> Unit,
    ) {
        viewModelScope.launch {
            val route =
                runCatching {
                    withContext(io) {
                        val routeId = routeLibraryRepository.routeIdFor(source)
                        routeLibraryRepository.load().routes.firstOrNull { it.id == routeId }
                    }
                }.onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
            if (route == null) {
                _uiState.value =
                    _uiState.value.copy(
                        message =
                            text(R.string.route_library_could_not_import_the_gpx_route),
                    )
            }
            onImported(route)
        }
    }

    /** Creates the adventure in [update] and splits one GPX across its days, as for a whole trip. */
    internal fun createAdventureFromRoute(
        source: MissionRouteSource,
        update: MissionAdventureUpdate,
        onCreated: (MissionAdventure) -> Unit,
    ) {
        viewModelScope.launch {
            var created: MissionAdventure? = null
            mutate(MissionPlanMutationOperation.UPDATE_ADVENTURE) {
                val routeId = planInput(routeLibraryRepository.routeIdFor(source))
                val details = requireNotNull(routeLibraryRepository.routeDetails(routeId)) { MISSING_GPX }
                val adventureId = missionPlanRepository.saveAdventure(null, update).selectedAdventureId
                missionPlanRepository.planSelectedAdventureRoute(routeId, details).also { index ->
                    created = index.adventures.firstOrNull { it.id == adventureId }
                }
            }
            created?.let(onCreated)
        }
    }

    private fun planAdventureRoute(
        route: suspend () -> String,
        onPlanned: () -> Unit,
    ) {
        viewModelScope.launch {
            var planned = false
            mutate(MissionPlanMutationOperation.UPDATE_SEGMENT) {
                val routeId = planInput(route())
                val details = requireNotNull(routeLibraryRepository.routeDetails(routeId)) { MISSING_GPX }
                val index = missionPlanRepository.planSelectedAdventureRoute(routeId, details)
                planned = true
                index
            }
            if (planned) onPlanned()
        }
    }

    /** The route a plan uses for [routeId]: a copy when it is a day GPX another mission wrote. */
    private suspend fun planInput(routeId: String): String = withContext(io) { deps.routes.planInput(routeId) }

    /** Where [point] falls on the day's GPX, within the arrivals the day can be ticked at; null when unknown. */
    @Suppress("TooGenericExceptionCaught", "SwallowedException") // An unreadable GPX reads as "no position".
    internal suspend fun arrivalNear(
        dayId: String,
        point: GeoPoint,
    ): MissionArrivalFix? {
        val state = _uiState.value
        val range = state.arrivalRange(dayId)
        val routeId = state.planDays.firstOrNull { it.id == dayId }?.routeId
        return try {
            if (range == null || routeId == null) {
                null
            } else {
                withContext(io) { routeLibraryRepository.routeDetails(routeId) }
                    ?.profile
                    ?.arrivalNear(point, range)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }
    }

    fun changeDay(
        dayId: String,
        edit: (MissionPlanDay) -> MissionPlanDayUpdate,
    ) {
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.UPDATE_DAY) { missionPlanRepository.editDay(dayId, edit) }
        }
    }

    /** Evenly re-spreads the linked stages that are not done yet; done days and booked nights stay fixed. */
    fun rebalanceRemainingDays() {
        val state = _uiState.value
        val adventureId = state.selectedAdventureId ?: return
        val routeIds =
            state.planDays
                .filter { it.stageGroupId != null }
                .mapNotNull { it.routeId }
                .distinct()
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.UPDATE_SEGMENT) {
                val profiles =
                    routeIds
                        .mapNotNull { id -> routeLibraryRepository.routeDetails(id)?.let { id to it.profile } }
                        .toMap()
                missionPlanRepository.rebalanceRemaining(adventureId, profiles)
            }
        }
    }

    fun selectDay(dayId: String) {
        CompanionJourneyDiagnostics.missionPlanMutationStarted(MissionPlanMutationOperation.SELECT_DAY)
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.SELECT_DAY) { missionPlanRepository.selectDay(dayId) }
        }
    }

    fun updateSegment(
        dayId: String,
        startDistanceMeters: Double,
        endDistanceMeters: Double?,
    ) {
        CompanionJourneyDiagnostics.missionPlanMutationStarted(MissionPlanMutationOperation.UPDATE_SEGMENT)
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.UPDATE_SEGMENT) {
                missionPlanRepository.updateSegment(dayId, startDistanceMeters, endDistanceMeters)
            }
        }
    }

    fun updateDay(
        dayId: String,
        update: MissionPlanDayUpdate,
    ) {
        CompanionJourneyDiagnostics.missionDayUpdateRequested(
            MissionDayUpdateDiagnosticFields(
                includesName = !update.name.isNullOrBlank(),
                includesDate = !update.plannedDate.isNullOrBlank(),
                includesStartTime = !update.plannedStartTime.isNullOrBlank(),
                includesOvernight = !update.overnight.isNullOrBlank(),
                includesNotes = !update.notes.isNullOrBlank(),
                includesSegment = update.startDistanceMeters > 0.0 || update.endDistanceMeters != null,
            ),
        )
        CompanionJourneyDiagnostics.missionPlanMutationStarted(MissionPlanMutationOperation.UPDATE_DAY)
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.UPDATE_DAY) { missionPlanRepository.updateDay(dayId, update) }
        }
    }

    fun moveDay(
        dayId: String,
        targetIndex: Int,
    ) {
        CompanionJourneyDiagnostics.missionPlanMutationStarted(MissionPlanMutationOperation.REORDER_DAY)
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.REORDER_DAY) { missionPlanRepository.moveDay(dayId, targetIndex) }
        }
    }

    /** Makes a planned hiking day a day off by inserting one before it; [onInserted] gets the new day's id. */
    fun insertDayOff(
        dayId: String,
        onInserted: (String) -> Unit,
    ) {
        CompanionJourneyDiagnostics.missionPlanMutationStarted(MissionPlanMutationOperation.ADD_DAY)
        val restDayId = UUID.randomUUID().toString()
        viewModelScope.launch {
            val inserted =
                mutate(MissionPlanMutationOperation.ADD_DAY) {
                    missionPlanRepository.insertRestDayBefore(dayId, restDayId)
                }
            if (inserted) onInserted(restDayId)
        }
    }

    fun removeDay(
        dayId: String,
        mode: MissionDayRemoval,
    ) {
        CompanionJourneyDiagnostics.missionPlanMutationStarted(MissionPlanMutationOperation.REMOVE_DAY)
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.REMOVE_DAY) { missionPlanRepository.removeDay(dayId, mode) }
        }
    }

    fun removeDay(dayId: String) {
        CompanionJourneyDiagnostics.missionPlanMutationStarted(MissionPlanMutationOperation.REMOVE_DAY)
        viewModelScope.launch {
            mutate(MissionPlanMutationOperation.REMOVE_DAY) { missionPlanRepository.removeDay(dayId) }
        }
    }

    fun loadDayWeather(
        dayId: String,
        forceRefresh: Boolean,
    ) {
        val day =
            _uiState.value
                .weatherPlanDay(dayId)
                ?.takeUnless { _uiState.value.weatherFor(it)?.isLoading == true } ?: return
        val plannedDate = day.plannedDate
        if (plannedDate == null) {
            CompanionJourneyDiagnostics.missionDayWeatherBlockedWithoutDate()
            updateDayWeather(
                dayId = dayId,
                weather =
                    MissionDayWeatherUiState(
                        message =
                            text(
                                R.string.mission_plan_add_a_date_to_this_day_before,
                            ),
                    ),
            )
            return
        }

        CompanionJourneyDiagnostics.missionDayWeatherRequested(
            forceRefresh = forceRefresh,
            hasStartTime = day.plannedStartTime != null,
        )
        viewModelScope.launch {
            updateDayWeather(
                dayId = dayId,
                weather =
                    MissionDayWeatherUiState(
                        plannedDate = plannedDate,
                        planKey = day.weatherKey(),
                        plannedStartTime = day.plannedStartTime,
                        isLoading = true,
                    ),
            )
            val samples =
                runCatching {
                    withContext(io) {
                        val targets =
                            if (day.isRestDay) {
                                day.weatherLocation
                                    ?.let { location ->
                                        listOf(
                                            MissionDayWeatherSampleTarget(
                                                MissionDayWeatherSamplePosition.STAY,
                                                0.0,
                                                0L,
                                                location,
                                            ),
                                        )
                                    }.orEmpty()
                            } else {
                                day.routeId
                                    ?.let { routeLibraryRepository.routeDetails(it) }
                                    ?.missionDayWeatherTargets(day)
                                    .orEmpty()
                            }
                        if (targets.isEmpty()) {
                            error(
                                text(
                                    R.string.mission_plan_this_gpx_day_has_no_route_distance,
                                ),
                            )
                        }
                        // A day's points load together; the plan-wide limit keeps "load all" polite to the API.
                        targets
                            .map { target ->
                                async { weatherRequests.withPermit { loadDayWeatherSample(target, day, forceRefresh) } }
                            }.awaitAll()
                    }
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    CompanionJourneyDiagnostics.missionDayWeatherFailed()
                    updateDayWeather(
                        dayId = dayId,
                        weather =
                            MissionDayWeatherUiState(
                                plannedDate = plannedDate,
                                planKey = day.weatherKey(),
                                plannedStartTime = day.plannedStartTime,
                                message =
                                    text(
                                        R.string.mission_plan_day_weather_is_unavailable_check_your_connection,
                                    ),
                            ),
                    )
                    return@launch
                }
            val unavailableCount = samples.count { sample -> sample.forecast == null }
            CompanionJourneyDiagnostics.missionDayWeatherCompleted(
                MissionDayWeatherDiagnosticSummary(
                    unavailableSampleCount = unavailableCount,
                    sampleCount = samples.size,
                    includesNetwork = samples.any { sample -> sample.forecast != null && !sample.isCached },
                    includesCache = samples.any(MissionDayWeatherSampleUi::isCached),
                    includesStaleCache = samples.any(MissionDayWeatherSampleUi::isStale),
                    hasScheduledOutlook = samples.any { sample -> sample.scheduledOutlook != null },
                ),
            )
            updateDayWeather(
                dayId = dayId,
                weather =
                    MissionDayWeatherUiState(
                        plannedDate = plannedDate,
                        planKey = day.weatherKey(),
                        plannedStartTime = day.plannedStartTime,
                        samples = samples,
                        message =
                            when {
                                unavailableCount == 0 -> null
                                unavailableCount == samples.size ->
                                    text(
                                        R.string.mission_plan_day_weather_is_unavailable_check_your_connection,
                                    )
                                else ->
                                    deps.texts.weatherSamplesUnavailable(unavailableCount, samples.size)
                            },
                    ),
            )
        }
    }

    /** Refreshes every day that has a date in forecast range and a weather location. */
    fun loadAllWeather() {
        val state = _uiState.value
        state.planDays
            .mapNotNull { state.weatherPlanDay(it.id) }
            .filter { day ->
                day.hasForecastDate() &&
                    if (day.isRestDay) day.weatherLocation != null else state.days.any { it.day.id == day.id }
            }.forEach { day -> loadDayWeather(day.id, forceRefresh = true) }
    }

    fun prepareDayForTransfer(
        day: MissionPlanDay,
        onPrepared: (Uri?) -> Unit,
    ) {
        CompanionJourneyDiagnostics.missionDayTransferRequested()
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isPreparingTransfer = true, message = null)
            val transferUri =
                runCatching {
                    withContext(io) { routeLibraryRepository.contentUriFor(day) }
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                }.getOrNull()
            _uiState.value =
                _uiState.value.copy(
                    isPreparingTransfer = false,
                    message =
                        if (transferUri == null) {
                            text(
                                R.string.mission_plan_could_not_prepare_this_day_s_gpx,
                            )
                        } else {
                            null
                        },
                )
            CompanionJourneyDiagnostics.missionDayTransferPrepared(success = transferUri != null)
            onPrepared(transferUri)
        }
    }

    private suspend fun mutate(
        diagnosticOperation: MissionPlanMutationOperation,
        operation: suspend () -> MissionPlanRepository.MissionPlanIndex,
    ): Boolean =
        mutationMutex.withLock {
            _uiState.value = _uiState.value.copy(message = null)
            val index =
                runCatching {
                    withContext(io) { operation() }
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    CompanionJourneyDiagnostics.missionPlanMutationFailed(diagnosticOperation)
                    _uiState.value =
                        _uiState.value.copy(
                            isLoading = false,
                            message =
                                error.message
                                    ?: text(
                                        R.string.mission_plan_could_not_update_the_mission_plan,
                                    ),
                        )
                    return@withLock false
                }
            publish(index)
            CompanionJourneyDiagnostics.missionPlanMutationSucceeded(diagnosticOperation, index.days.size)
            true
        }

    private suspend fun updateFromRepository() {
        val index =
            runCatching {
                withContext(io) { missionPlanRepository.load() }
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                _uiState.value =
                    _uiState.value.copy(
                        isLoading = false,
                        message =
                            error.message
                                ?: text(
                                    R.string.mission_plan_could_not_load_the_mission_plan,
                                ),
                    )
                return
            }
        publish(index)
    }

    private suspend fun publish(index: MissionPlanRepository.MissionPlanIndex) {
        val routeState =
            runCatching {
                withContext(io) { routeLibraryRepository.load() }
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                _uiState.value =
                    _uiState.value.copy(
                        isLoading = false,
                        message =
                            error.message
                                ?: text(
                                    R.string.mission_plan_could_not_load_routes_for_this_mission,
                                ),
                    )
                return
            }
        routeDetailsCache.keys.retainAll(routeState.routes.toSet())
        val general = withContext(io) { deps.loadGeneralSettings() }
        val routesById = routeState.routes.associateBy(RouteLibraryRoute::id)
        val planDays =
            index.days
                .filter { it.adventureId == index.selectedAdventureId }
                .sortedBy(MissionPlanDay::dayNumber)
                .withDefaultStartTime(index.selectedAdventure)
        val dayUi = mutableListOf<MissionPlanDayUi>()
        val restLocations = mutableMapOf<String, WeatherForecastLocation>()
        var previousFinish: WeatherForecastLocation? = null
        for (day in planDays) {
            if (day.isRestDay) {
                previousFinish = day.weatherLocation ?: previousFinish
                previousFinish?.let { restLocations[day.id] = it }
                continue
            }
            val route = routesById[day.routeId]
            val details = route?.let { routeDetailsOrNull(it) }
            previousFinish =
                details?.weatherLocationAt(
                    day.endDistanceFor(details.profile.totalDistanceMeters),
                    day.overnight ?: details.route.displayName,
                )
            if (details != null) {
                dayUi +=
                    MissionPlanDayUi(
                        day,
                        route,
                        details.missionPlanBriefing(day),
                        details.missionDayTimeline(day),
                        details.missionDayPlanProfile(day),
                        withContext(Dispatchers.Default) { details.missionDayEnergy(day, general) },
                        withContext(Dispatchers.Default) { details.missionDayMapPoints(day) },
                    )
            }
        }
        val nextState =
            MissionPlanUiState(
                days = dayUi,
                selectedDayId = index.selectedDayId?.takeIf { selected -> dayUi.any { it.day.id == selected } },
                adventures = index.adventures,
                adventureInfo = missionAdventureListInfo(index.days),
                libraryDays = index.days,
                selectedAdventureId = index.selectedAdventureId,
                planDays = planDays,
                restLocations = restLocations,
                restDayKcal = general.restDayKcal(),
                unavailableDayCount = planDays.count { !it.isRestDay } - dayUi.size,
                isLoading = false,
            )
        _uiState.value =
            nextState.copy(
                weatherByDayId =
                    _uiState.value.weatherByDayId.filter { (id, weather) ->
                        nextState.weatherPlanDay(id)?.let { day ->
                            day.plannedDate == weather.plannedDate &&
                                day.plannedStartTime == weather.plannedStartTime &&
                                day.weatherKey() == weather.planKey
                        } == true
                    },
            )
    }

    internal suspend fun libraryCheckpoints(
        missions: List<MissionAdventure>,
        days: List<MissionPlanDay>,
        routes: List<RouteLibraryRoute>,
    ): List<MissionLibraryCheckpoint> {
        val missionsById = missions.associateBy(MissionAdventure::id)
        val routesById = routes.associateBy(RouteLibraryRoute::id)
        return missionLibraryNightDays(days).mapNotNull { day ->
            val mission = missionsById[day.adventureId] ?: return@mapNotNull null
            val route = routesById[day.routeId] ?: return@mapNotNull null
            val details = routeDetailsOrNull(route) ?: return@mapNotNull null
            val finish = withContext(Dispatchers.Default) { details.missionDayFinish(day) } ?: return@mapNotNull null
            MissionLibraryCheckpoint(mission, day, finish)
        }
    }

    @Suppress(
        "TooGenericExceptionCaught",
        "SwallowedException",
    ) // Keep the planning visible when a GPX is missing or malformed.
    private suspend fun routeDetailsOrNull(route: RouteLibraryRoute): RouteLibraryRouteDetails? =
        try {
            routeDetailsCache[route] ?: withContext(io) { routeLibraryRepository.routeDetails(route.id) }
                ?.also { routeDetailsCache[route] = it }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }

    private suspend fun loadDayWeatherSample(
        target: MissionDayWeatherSampleTarget,
        day: MissionPlanDay,
        forceRefresh: Boolean,
    ): MissionDayWeatherSampleUi =
        try {
            // A fresh forecast saved for a point this close (the Activity's, say) is the same weather: no request.
            val result =
                (if (forceRefresh) null else weatherForecastRepository.savedNear(target.location))
                    ?.takeUnless { saved -> saved.source == WeatherForecastSource.STALE_CACHE }
                    ?: weatherForecastRepository.forecast(
                        location = target.location,
                        forceRefresh = forceRefresh,
                        requireHourlyForecast = true,
                    )
            val scheduledTime = target.plannedDateTime(day)
            MissionDayWeatherSampleUi(
                target = target,
                forecast = result.forecast,
                dailyOutlook = result.forecast.daily.firstOrNull { outlook -> outlook.date == day.plannedDate },
                scheduledOutlook = scheduledTime?.let(result.forecast::hourlyOutlookNear),
                scheduledTimeIso8601 = scheduledTime?.toString(),
                isCached = result.source != WeatherForecastSource.NETWORK,
                isStale = result.source == WeatherForecastSource.STALE_CACHE,
                savedSnapshotCount = weatherForecastRepository.history(target.location).size,
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            MissionDayWeatherSampleUi(
                target = target,
                message =
                    text(
                        R.string.map_tools_settings_sensor_unavailable,
                    ),
            )
        }

    private fun updateDayWeather(
        dayId: String,
        weather: MissionDayWeatherUiState,
    ) {
        val day = _uiState.value.weatherPlanDay(dayId) ?: return
        if (
            day.plannedDate != weather.plannedDate ||
            day.plannedStartTime != weather.plannedStartTime ||
            day.weatherKey() != weather.planKey
        ) {
            return
        }
        _uiState.value =
            _uiState.value.copy(
                weatherByDayId = _uiState.value.weatherByDayId + (dayId to weather),
            )
    }

    private fun text(resource: Int): String = deps.texts.text(resource)

    companion object {
        val Factory =
            viewModelFactory {
                initializer { MissionPlanViewModel(missionPlanDependencies(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}

/** What [MissionPlanViewModel] reads or changes outside itself. */
internal class MissionPlanDependencies(
    val missionPlans: MissionPlanRepository,
    val routes: MissionPlanRoutes,
    val weather: WeatherForecastRepository,
    /** Read again for each plan update, so unit and profile changes apply. */
    val loadGeneralSettings: () -> PhoneGeneralSettings,
    val texts: MissionPlanTexts,
    val io: CoroutineDispatcher = Dispatchers.IO,
)

/** The Library routes a plan reads, and [planInput], the route it cuts its days from for a picked one. */
internal class MissionPlanRoutes(
    val library: RouteLibraryRepository,
    /** See [missionInputRouteId]: a day GPX another mission wrote is copied first. */
    val planInput: suspend (String) -> String = { it },
)

/** The mission plan's messages. */
internal class MissionPlanTexts(
    val text: (Int) -> String,
    /** "n of m weather samples could not load". */
    val weatherSamplesUnavailable: (unavailable: Int, total: Int) -> String,
)

internal fun missionPlanDependencies(application: Application): MissionPlanDependencies {
    val routes = RouteLibraryRepository(application)
    return MissionPlanDependencies(
        missionPlans = MissionPlanRepository(application),
        routes = MissionPlanRoutes(routes, missionInputRoute(application, routes)),
        weather =
            WeatherForecastRepository(
                provider = OpenMeteoWeatherForecastProvider(),
                store = FileWeatherForecastStore(application),
            ),
        loadGeneralSettings = { PhoneGeneralSettingsPreferences(application).load() },
        texts =
            MissionPlanTexts(
                text = application::getString,
                weatherSamplesUnavailable = { unavailable, total ->
                    application.getString(
                        R.string.mission_plan_value_of_value_weather_samples_could_not,
                        unavailable,
                        total,
                    )
                },
            ),
    )
}

/** Copies a day GPX that a mission wrote before another plan uses it, named after the mission folder it is in. */
private fun missionInputRoute(
    application: Application,
    routes: RouteLibraryRepository,
): suspend (String) -> String =
    { routeId ->
        // Unreadable links also stop the mission sync, so no day file is rewritten or deleted meanwhile.
        val links = runCatching { MissionLibraryLinkStore(application).load() }.getOrDefault(emptyMap())
        val dayFiles = links.values.flatMapTo(HashSet()) { link -> link.days.values.map { it.routeId } }
        routes.missionInputRouteId(routeId, dayFiles) { route ->
            val organization = PhoneLibraryOrganizationStore(application).load()
            val folder = organization.entries[missionRouteKey(route.id)]?.folderId?.let(organization::folder)
            listOfNotNull(folder?.name, route.displayName).joinToString(" – ")
        }
    }

/** Weather requests one mission plan runs at once, across all its days. */
private const val MAX_PARALLEL_WEATHER_REQUESTS = 6
