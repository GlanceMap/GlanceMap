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
import com.glancemap.glancemapcompanionapp.diagnostics.TripDayUpdateDiagnosticFields
import com.glancemap.glancemapcompanionapp.diagnostics.TripDayWeatherDiagnosticSummary
import com.glancemap.glancemapcompanionapp.diagnostics.TripPlanMutationOperation
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganizationStore
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.weather.FileWeatherForecastStore
import com.glancemap.glancemapcompanionapp.weather.OpenMeteoWeatherForecastProvider
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastRepository
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastSource
import com.glancemap.glancemapcompanionapp.weather.hasValidatedInternet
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
class TripPlanViewModel internal constructor(
    private val deps: TripPlanDependencies,
) : ViewModel() {
    private val tripPlanRepository = deps.tripPlans
    private val routeLibraryRepository = deps.routes.library
    private val weatherForecastRepository = deps.weather
    private val io = deps.io
    private val mutationMutex = Mutex()
    private val weatherRequests = Semaphore(MAX_PARALLEL_WEATHER_REQUESTS)
    private val routeDetailsCache = mutableMapOf<RouteLibraryRoute, RouteLibraryRouteDetails>()
    private val dayEdits = TripPendingDayEdits()
    private var lastPublished: TripPublishedPlan? = null
    private val _uiState = MutableStateFlow(TripPlanUiState())
    val uiState: StateFlow<TripPlanUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, message = null)
            mutationMutex.withLock {
                routeDetailsCache.clear()
                lastPublished = null
                updateFromRepository()
            }
        }
    }

    fun addDay(routeId: String) {
        CompanionJourneyDiagnostics.tripPlanMutationStarted(TripPlanMutationOperation.ADD_DAY)
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.ADD_DAY) { tripPlanRepository.addDay(routeId) }
        }
    }

    fun saveTrip(
        id: String?,
        update: TripUpdate,
    ) {
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.UPDATE_TRIP) { tripPlanRepository.saveTrip(id, update) }
        }
    }

    fun duplicateTrip(
        id: String,
        duplicate: TripDuplicate,
    ) {
        CompanionJourneyDiagnostics.tripPlanMutationStarted(TripPlanMutationOperation.DUPLICATE_TRIP)
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.DUPLICATE_TRIP) {
                tripPlanRepository.duplicateTrip(id, duplicate)
            }
        }
    }

    fun deleteTrip(id: String) = deleteTrips(setOf(id))

    /** Deletes one or several trips as one change; their GPX files stay in the library. */
    fun deleteTrips(ids: Set<String>) {
        if (ids.isEmpty()) return
        CompanionJourneyDiagnostics.tripPlanMutationStarted(TripPlanMutationOperation.DELETE_TRIP)
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.DELETE_TRIP) { tripPlanRepository.deleteTrips(ids) }
        }
    }

    fun selectTrip(id: String) = selectTrip(id) {}

    internal fun selectTrip(
        id: String,
        onSelected: () -> Unit,
    ) {
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.SELECT_TRIP) { tripPlanRepository.selectTrip(id) }
            if (_uiState.value.selectedTripId == id) onSelected()
        }
    }

    fun addBlankDay(isRestDay: Boolean) {
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.ADD_DAY) { tripPlanRepository.addDay(isRestDay = isRestDay) }
        }
    }

    fun assignRoute(
        dayId: String,
        routeId: String,
    ) {
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.ASSIGN_ROUTE) {
                tripPlanRepository.assignRoute(dayId, planInput(routeId))
            }
        }
    }

    fun importDayRoute(
        dayId: String,
        uri: Uri,
        onImported: () -> Unit,
    ) = assignDayRoute(dayId, TripRouteSource.File(uri), onImported)

    /** Uses a GPX picked from the Library for one day; a Library file is saved as a route first. */
    internal fun assignDayRoute(
        dayId: String,
        source: TripRouteSource,
        onAssigned: () -> Unit,
    ) {
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.ASSIGN_ROUTE) {
                tripPlanRepository.assignRoute(dayId, planInput(routeLibraryRepository.routeIdFor(source)))
            }
            onAssigned()
        }
    }

    /** Uses one library GPX for the whole trip, split across its hiking days by the saved preference. */
    fun planTripRoute(
        routeId: String,
        onPlanned: () -> Unit,
    ) = planTripRoute({ routeId }, onPlanned)

    /** Uses one GPX picked from the Library for the whole trip; a Library file is saved as a route first. */
    internal fun planTripRoute(
        source: TripRouteSource,
        onPlanned: () -> Unit,
    ) = planTripRoute({ routeLibraryRepository.routeIdFor(source) }, onPlanned)

    /** Imports a GPX file and uses it for the whole trip. */
    fun importTripRoute(
        uri: Uri,
        onPlanned: () -> Unit,
    ) = planTripRoute({ requireNotNull(routeLibraryRepository.importRoute(uri).selectedRouteId) }, onPlanned)

    /** Saves a GPX file into the Library for a new trip; [onImported] gets its route, or null on failure. */
    internal fun importLibraryRoute(
        source: TripRouteSource,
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

    /**
     * Creates the trip in [update] with its GPX: one is split across its days, as for a whole trip; several
     * follow each other, each over its own days.
     */
    internal fun createTripFromRoute(
        routes: List<TripNewRoute>,
        update: TripUpdate,
        onCreated: (Trip) -> Unit,
    ) {
        viewModelScope.launch {
            var created: Trip? = null
            mutate(TripPlanMutationOperation.UPDATE_TRIP) {
                val planned =
                    routes.map { route ->
                        val routeId = planInput(routeLibraryRepository.routeIdFor(route.source))
                        val details = requireNotNull(routeLibraryRepository.routeDetails(routeId)) { MISSING_GPX }
                        TripPlannedRoute(routeId, route.days, details)
                    }
                checkNewTripRoutes(planned, update)
                val tripId = tripPlanRepository.saveTrip(null, update).selectedTripId
                tripPlanRepository.planNewTripRoutes(planned).also { index ->
                    created = index.trips.firstOrNull { it.id == tripId }
                }
            }
            created?.let(onCreated)
        }
    }

    private fun planTripRoute(
        route: suspend () -> String,
        onPlanned: () -> Unit,
    ) {
        viewModelScope.launch {
            var planned = false
            mutate(TripPlanMutationOperation.UPDATE_SEGMENT) {
                val routeId = planInput(route())
                val details = requireNotNull(routeLibraryRepository.routeDetails(routeId)) { MISSING_GPX }
                val index = tripPlanRepository.planSelectedTripRoute(routeId, details)
                planned = true
                index
            }
            if (planned) onPlanned()
        }
    }

    /** The route a plan uses for [routeId]: a copy when it is a day GPX another trip wrote. */
    private suspend fun planInput(routeId: String): String = withContext(io) { deps.routes.planInput(routeId) }

    /** Where [point] falls on the day's GPX, within the arrivals the day can be ticked at; null when unknown. */
    @Suppress("TooGenericExceptionCaught", "SwallowedException") // An unreadable GPX reads as "no position".
    internal suspend fun arrivalNear(
        dayId: String,
        point: GeoPoint,
    ): TripArrivalFix? {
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

    /** A meal or night edit shows at once and is rolled back if its save fails; see [TripPendingDayEdits]. */
    fun changeDay(
        dayId: String,
        edit: (TripPlanDay) -> TripPlanDayUpdate,
    ) {
        val shown = dayEdits.begin(dayId, edit, _uiState.value)
        if (shown != null) _uiState.value = dayEdits.shown(_uiState.value)
        viewModelScope.launch {
            val saved =
                mutate(TripPlanMutationOperation.UPDATE_DAY, onSaved = { shown?.let(dayEdits::end) }) {
                    tripPlanRepository.editDay(dayId, edit)
                }
            if (!saved && shown != null) {
                dayEdits.end(shown)
                _uiState.value = dayEdits.shown(_uiState.value)
            }
        }
    }

    /** Evenly re-spreads the linked stages that are not done yet; done days and booked nights stay fixed. */
    fun rebalanceRemainingDays(split: TripStageSplit) {
        val state = _uiState.value
        val tripId = state.selectedTripId ?: return
        val routeIds = state.planDays.rebalanceRouteIds()
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.UPDATE_SEGMENT) {
                val profiles =
                    routeIds
                        .mapNotNull { id -> routeLibraryRepository.routeDetails(id)?.let { id to it.profile } }
                        .toMap()
                tripPlanRepository.rebalanceRemaining(tripId, profiles, split)
            }
        }
    }

    fun selectDay(dayId: String) {
        CompanionJourneyDiagnostics.tripPlanMutationStarted(TripPlanMutationOperation.SELECT_DAY)
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.SELECT_DAY) { tripPlanRepository.selectDay(dayId) }
        }
    }

    fun updateSegment(
        dayId: String,
        startDistanceMeters: Double,
        endDistanceMeters: Double?,
    ) {
        CompanionJourneyDiagnostics.tripPlanMutationStarted(TripPlanMutationOperation.UPDATE_SEGMENT)
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.UPDATE_SEGMENT) {
                tripPlanRepository.updateSegment(dayId, startDistanceMeters, endDistanceMeters)
            }
        }
    }

    fun updateDay(
        dayId: String,
        update: TripPlanDayUpdate,
    ) {
        CompanionJourneyDiagnostics.tripDayUpdateRequested(
            TripDayUpdateDiagnosticFields(
                includesName = !update.name.isNullOrBlank(),
                includesDate = !update.plannedDate.isNullOrBlank(),
                includesStartTime = !update.plannedStartTime.isNullOrBlank(),
                includesOvernight = !update.overnight.isNullOrBlank(),
                includesNotes = !update.notes.isNullOrBlank(),
                includesSegment = update.startDistanceMeters > 0.0 || update.endDistanceMeters != null,
            ),
        )
        CompanionJourneyDiagnostics.tripPlanMutationStarted(TripPlanMutationOperation.UPDATE_DAY)
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.UPDATE_DAY) { tripPlanRepository.updateDay(dayId, update) }
        }
    }

    fun moveDay(
        dayId: String,
        targetIndex: Int,
    ) {
        CompanionJourneyDiagnostics.tripPlanMutationStarted(TripPlanMutationOperation.REORDER_DAY)
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.REORDER_DAY) { tripPlanRepository.moveDay(dayId, targetIndex) }
        }
    }

    /** Makes a planned hiking day a day off by inserting one before it; [onInserted] gets the new day's id. */
    fun insertDayOff(
        dayId: String,
        onInserted: (String) -> Unit,
    ) {
        CompanionJourneyDiagnostics.tripPlanMutationStarted(TripPlanMutationOperation.ADD_DAY)
        val restDayId = UUID.randomUUID().toString()
        viewModelScope.launch {
            val inserted =
                mutate(TripPlanMutationOperation.ADD_DAY) {
                    tripPlanRepository.insertRestDayBefore(dayId, restDayId)
                }
            if (inserted) onInserted(restDayId)
        }
    }

    fun removeDay(
        dayId: String,
        mode: TripDayRemoval,
    ) {
        CompanionJourneyDiagnostics.tripPlanMutationStarted(TripPlanMutationOperation.REMOVE_DAY)
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.REMOVE_DAY) { tripPlanRepository.removeDay(dayId, mode) }
        }
    }

    fun removeDay(dayId: String) {
        CompanionJourneyDiagnostics.tripPlanMutationStarted(TripPlanMutationOperation.REMOVE_DAY)
        viewModelScope.launch {
            mutate(TripPlanMutationOperation.REMOVE_DAY) { tripPlanRepository.removeDay(dayId) }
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
            CompanionJourneyDiagnostics.tripDayWeatherBlockedWithoutDate()
            updateDayWeather(
                dayId = dayId,
                weather =
                    TripDayWeatherUiState(
                        message =
                            text(
                                R.string.trip_plan_add_a_date_to_this_day_before,
                            ),
                    ),
            )
            return
        }

        CompanionJourneyDiagnostics.tripDayWeatherRequested(
            forceRefresh = forceRefresh,
            hasStartTime = day.plannedStartTime != null,
        )
        viewModelScope.launch {
            updateDayWeather(
                dayId = dayId,
                weather =
                    TripDayWeatherUiState(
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
                                            TripDayWeatherSampleTarget(
                                                TripDayWeatherSamplePosition.STAY,
                                                0.0,
                                                0L,
                                                location,
                                            ),
                                        )
                                    }.orEmpty()
                            } else {
                                day.routeId
                                    ?.let { routeLibraryRepository.routeDetails(it) }
                                    ?.tripDayWeatherTargets(day)
                                    .orEmpty()
                            }
                        if (targets.isEmpty()) {
                            error(
                                text(
                                    R.string.trip_plan_this_gpx_day_has_no_route_distance,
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
                    CompanionJourneyDiagnostics.tripDayWeatherFailed()
                    updateDayWeather(
                        dayId = dayId,
                        weather =
                            TripDayWeatherUiState(
                                plannedDate = plannedDate,
                                planKey = day.weatherKey(),
                                plannedStartTime = day.plannedStartTime,
                                message =
                                    text(
                                        R.string.trip_plan_day_weather_is_unavailable_check_your_connection,
                                    ),
                            ),
                    )
                    return@launch
                }
            val unavailableCount = samples.count { sample -> sample.forecast == null }
            CompanionJourneyDiagnostics.tripDayWeatherCompleted(
                TripDayWeatherDiagnosticSummary(
                    unavailableSampleCount = unavailableCount,
                    sampleCount = samples.size,
                    includesNetwork = samples.any { sample -> sample.forecast != null && !sample.isCached },
                    includesCache = samples.any(TripDayWeatherSampleUi::isCached),
                    includesStaleCache = samples.any(TripDayWeatherSampleUi::isStale),
                    hasScheduledOutlook = samples.any { sample -> sample.scheduledOutlook != null },
                ),
            )
            updateDayWeather(
                dayId = dayId,
                weather =
                    TripDayWeatherUiState(
                        plannedDate = plannedDate,
                        planKey = day.weatherKey(),
                        plannedStartTime = day.plannedStartTime,
                        samples = samples,
                        message =
                            when {
                                unavailableCount == 0 -> null
                                unavailableCount == samples.size ->
                                    text(
                                        R.string.trip_plan_day_weather_is_unavailable_check_your_connection,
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
        day: TripPlanDay,
        onPrepared: (Uri?) -> Unit,
    ) {
        CompanionJourneyDiagnostics.tripDayTransferRequested()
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
                                R.string.trip_plan_could_not_prepare_this_day_s_gpx,
                            )
                        } else {
                            null
                        },
                )
            CompanionJourneyDiagnostics.tripDayTransferPrepared(success = transferUri != null)
            onPrepared(transferUri)
        }
    }

    private suspend fun mutate(
        diagnosticOperation: TripPlanMutationOperation,
        /** Runs once the change is saved, before the plan is published. */
        onSaved: () -> Unit = {},
        operation: suspend () -> TripPlanRepository.TripPlanIndex,
    ): Boolean =
        mutationMutex.withLock {
            _uiState.value = _uiState.value.copy(message = null)
            val index =
                runCatching {
                    withContext(io) { operation() }
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    CompanionJourneyDiagnostics.tripPlanMutationFailed(diagnosticOperation)
                    _uiState.value =
                        _uiState.value.copy(
                            isLoading = false,
                            message =
                                error.message
                                    ?: text(
                                        R.string.trip_plan_could_not_update_the_trip_plan,
                                    ),
                        )
                    return@withLock false
                }
            onSaved()
            publish(index)
            CompanionJourneyDiagnostics.tripPlanMutationSucceeded(diagnosticOperation, index.days.size)
            true
        }

    private suspend fun updateFromRepository() {
        val index =
            runCatching {
                withContext(io) { tripPlanRepository.load() }
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                _uiState.value =
                    _uiState.value.copy(
                        isLoading = false,
                        message =
                            error.message
                                ?: text(
                                    R.string.trip_plan_could_not_load_the_trip_plan,
                                ),
                    )
                return
            }
        publish(index)
    }

    private suspend fun publish(index: TripPlanRepository.TripPlanIndex) {
        // A day-only edit (meals, night) keeps every route and day UI: nothing is read or built again.
        val previous = lastPublished?.takeIf { index.keepsRouteWorkOf(it.index) }
        val routes =
            previous?.routes ?: runCatching {
                withContext(io) { routeLibraryRepository.load().routes }
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                _uiState.value =
                    _uiState.value.copy(
                        isLoading = false,
                        message =
                            error.message
                                ?: text(
                                    R.string.trip_plan_could_not_load_routes_for_this_trip,
                                ),
                    )
                return
            }
        routeDetailsCache.keys.retainAll(routes.toSet())
        val general = withContext(io) { deps.loadGeneralSettings() }
        val routesById = routes.associateBy(RouteLibraryRoute::id)
        val planDays =
            index.days
                .filter { it.tripId == index.selectedTripId }
                .sortedBy(TripPlanDay::dayNumber)
                .withDefaultStartTime(index.selectedTrip)
        val dayUi = mutableListOf<TripPlanDayUi>()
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
                dayUi += lastPublished?.reusableDayUi(day, route, general)
                    ?: TripPlanDayUi(
                        day,
                        route,
                        details.tripPlanBriefing(day),
                        details.tripDayTimeline(day),
                        details.tripDayPlanProfile(day),
                        withContext(Dispatchers.Default) { details.tripDayEnergy(day, general) },
                        withContext(Dispatchers.Default) { details.tripDayMapPoints(day) },
                    )
            }
        }
        val nextState =
            TripPlanUiState(
                days = dayUi,
                selectedDayId = index.selectedDayId?.takeIf { selected -> dayUi.any { it.day.id == selected } },
                trips = index.trips,
                tripInfo = tripListInfo(index.days),
                libraryDays = index.days,
                selectedTripId = index.selectedTripId,
                planDays = planDays,
                restLocations = restLocations,
                restDayKcal = general.restDayKcal(),
                unavailableDayCount = planDays.count { !it.isRestDay } - dayUi.size,
                isLoading = false,
            )
        lastPublished = TripPublishedPlan(index, routes, general, dayUi.associateBy { it.day.id })
        _uiState.value =
            dayEdits.published(
                nextState.copy(
                    weatherByDayId =
                        _uiState.value.weatherByDayId.filter { (id, weather) ->
                            nextState.weatherPlanDay(id)?.let { day ->
                                day.plannedDate == weather.plannedDate &&
                                    day.plannedStartTime == weather.plannedStartTime &&
                                    day.weatherKey() == weather.planKey
                            } == true
                        },
                ),
            )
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
        target: TripDayWeatherSampleTarget,
        day: TripPlanDay,
        forceRefresh: Boolean,
    ): TripDayWeatherSampleUi =
        try {
            // A forecast saved for a point this close (the Activity's, say) is the same weather.
            val result = weatherForecastRepository.tripDayForecast(target.location, forceRefresh)
            val scheduledTime = target.plannedDateTime(day)
            TripDayWeatherSampleUi(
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
            TripDayWeatherSampleUi(
                target = target,
                message =
                    text(
                        R.string.map_tools_settings_sensor_unavailable,
                    ),
            )
        }

    private fun updateDayWeather(
        dayId: String,
        weather: TripDayWeatherUiState,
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
                initializer { TripPlanViewModel(tripPlanDependencies(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}

/** What [TripPlanViewModel] reads or changes outside itself. */
internal class TripPlanDependencies(
    val tripPlans: TripPlanRepository,
    val routes: TripPlanRoutes,
    val weather: WeatherForecastRepository,
    /** Read again for each plan update, so unit and profile changes apply. */
    val loadGeneralSettings: () -> PhoneGeneralSettings,
    val texts: TripPlanTexts,
    val io: CoroutineDispatcher = Dispatchers.IO,
)

/** The Library routes a plan reads, and [planInput], the route it cuts its days from for a picked one. */
internal class TripPlanRoutes(
    val library: RouteLibraryRepository,
    /** See [tripInputRouteId]: a day GPX another trip wrote is copied first. */
    val planInput: suspend (String) -> String = { it },
)

/** The trip plan's messages. */
internal class TripPlanTexts(
    val text: (Int) -> String,
    /** "n of m weather samples could not load". */
    val weatherSamplesUnavailable: (unavailable: Int, total: Int) -> String,
)

internal fun tripPlanDependencies(application: Application): TripPlanDependencies {
    val routes = RouteLibraryRepository(application)
    return TripPlanDependencies(
        tripPlans = TripPlanRepository(application),
        routes = TripPlanRoutes(routes, tripInputRoute(application, routes)),
        weather =
            WeatherForecastRepository(
                provider = OpenMeteoWeatherForecastProvider(),
                store = FileWeatherForecastStore(application),
                isOnline = application::hasValidatedInternet,
            ),
        loadGeneralSettings = { PhoneGeneralSettingsPreferences(application).load() },
        texts =
            TripPlanTexts(
                text = application::getString,
                weatherSamplesUnavailable = { unavailable, total ->
                    application.getString(
                        R.string.trip_plan_value_of_value_weather_samples_could_not,
                        unavailable,
                        total,
                    )
                },
            ),
    )
}

/** Copies a day GPX that a trip wrote before another plan uses it, named after the trip folder it is in. */
private fun tripInputRoute(
    application: Application,
    routes: RouteLibraryRepository,
): suspend (String) -> String =
    { routeId ->
        // Unreadable links also stop the trip sync, so no day file is rewritten or deleted meanwhile.
        val links = runCatching { TripLibraryLinkStore(application).load() }.getOrDefault(emptyMap())
        val dayFiles = links.values.flatMapTo(HashSet()) { link -> link.days.values.map { it.routeId } }
        routes.tripInputRouteId(routeId, dayFiles) { route ->
            val organization = PhoneLibraryOrganizationStore(application).load()
            val folder = organization.entries[tripRouteKey(route.id)]?.folderId?.let(organization::folder)
            listOfNotNull(folder?.name, route.displayName).joinToString(" – ")
        }
    }

/** Weather requests one trip plan runs at once, across all its days. */
private const val MAX_PARALLEL_WEATHER_REQUESTS = 6
