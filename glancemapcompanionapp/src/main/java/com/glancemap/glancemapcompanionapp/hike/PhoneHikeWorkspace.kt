@file:Suppress("TooManyFunctions") // Splitting or renaming this file is a separate refactor.

package com.glancemap.glancemapcompanionapp.hike

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.map.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.PhoneGuidancePanel
import com.glancemap.glancemapcompanionapp.map.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.isPhoneGuidanceFixFresh
import com.glancemap.glancemapcompanionapp.routes.MissionLibraryCheckpoint
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
@Suppress("FunctionNaming", "CyclomaticComplexMethod", "LongMethod") // Compose UI functions use uppercase names.
internal fun PhoneHikeWorkspace(
    controller: PhoneHikeViewModel,
    start: PhoneHikeStartAction? = null,
    routeActions: PhoneHikeRouteActions = PhoneHikeRouteActions(),
    footer: @Composable () -> Unit = {},
) {
    val ui by controller.state.collectAsState()
    val guidance by PhoneGuidanceSessionStore.state.collectAsState()
    val lifecycle = LocalLifecycleOwner.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var nowElapsedMillis by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(lifecycle) {
        lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                nowElapsedMillis = SystemClock.elapsedRealtime()
                delay(1_000L)
            }
        }
    }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val metric = remember(context) { PhoneGeneralSettingsPreferences(context).load().isMetric }
    var scheduleOpen by rememberSaveable { mutableStateOf(false) }
    var scheduleArriveFirst by rememberSaveable { mutableStateOf(false) }
    var bestStartOpen by rememberSaveable { mutableStateOf(false) }
    val model = ui.model
    val plan = ui.plan
    val guidanceMatches = controller.matchesGuidance(model)
    val current =
        ui.currentPosition.takeIf {
            isPhoneGuidanceFixFresh(ui.currentFixElapsedMillis, nowElapsedMillis, ui.currentDeliveryIntervalMillis) &&
                (
                    !guidanceMatches ||
                        !guidance.paused &&
                        guidance.message == com.glancemap.glancemapcompanionapp.map.PhoneGuidanceMessage.ACTIVE
                )
        }
    val selected = if (plan?.inspecting == true) ui.cursor else current ?: model?.atDistance(0.0)
    val live =
        !ui.data.previewSelected &&
            guidanceMatches &&
            !guidance.paused &&
            guidance.message == com.glancemap.glancemapcompanionapp.map.PhoneGuidanceMessage.ACTIVE
    val zone = ui.routeZone()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (ui.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        ui.message?.let {
            Text(
                stringResource(it),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (!ui.ready) TextButton(onClick = { controller.reload() }) { Text(stringResource(R.string.hike_retry)) }
        if (model != null && plan != null && selected != null) {
            val timeline = remember(model, plan.checkpoints) { PhoneHikeTimeline(model, plan) }
            val savedDeparture = plan.departureInstant(zone)
            var shiftSeconds by remember(plan.routeId) { mutableStateOf<Double?>(null) }
            val departure =
                savedDeparture?.let { base -> shiftSeconds?.let { phoneHikeShiftedDeparture(base, it) } ?: base }
            val finish = departure?.plusSeconds(timeline.totalSeconds.toLong())
            val timeFormat = PhoneClockFormat.time
            val selectedSeconds =
                ui.cursorPlannedSeconds?.takeIf { seconds ->
                    plan.inspecting &&
                        abs(timeline.atSeconds(seconds).distanceMeters - selected.distanceMeters) < 0.1
                } ?: timeline.secondsAt(selected)
            val arrival = departure?.plusSeconds(selectedSeconds.toLong())
            val lookup =
                remember(model, plan.checkpoints, ui.weather) {
                    PhoneHikeForecastLookup(model, plan, ui.weather)
                }
            val bands =
                remember(timeline, lookup, departure, zone, ui.weather) {
                    if (ui.weather.isEmpty()) emptyList() else phoneHikeWeatherBands(timeline, lookup, departure, zone)
                }
            val summary =
                remember(timeline, lookup, departure, zone, ui.weather) {
                    if (ui.weather.isEmpty()) null else phoneHikeWeatherSummary(timeline, lookup, departure, zone)
                }
            val weatherChart =
                remember(timeline, lookup, departure, zone, ui.weather) {
                    departure?.takeIf { ui.weather.isNotEmpty() }?.let {
                        phoneHikeWeatherChart(phoneHikeWeatherSteps(timeline, lookup, it, zone), it, zone)
                    }
                }
            val stops =
                remember(model, plan.checkpoints, lookup, departure, zone, ui.weather) {
                    phoneHikeRouteWeatherStops(model, plan, lookup, departure, zone)
                }
            val hourMarks =
                remember(timeline, lookup, departure, zone) {
                    departure?.let { phoneHikeHourMarks(timeline, lookup, it, zone) }.orEmpty()
                }
            val positionLabel =
                listOfNotNull(
                    arrival?.atZone(zone)?.format(timeFormat),
                    hikeDistance(selected.distanceMeters, metric),
                    selected.elevationMeters?.let { hikeElevation(it, metric) },
                ).joinToString("  ·  ")
            val cursorForecast = arrival?.let { lookup.at(selected, it, zone) }?.outlook
            if (ui.data.previewSelected) {
                FilledTonalButton(
                    onClick = controller::requestUseForToday,
                    enabled = ui.ready,
                    modifier = Modifier.fillMaxWidth().testTag("hike-make-today"),
                ) {
                    Icon(Icons.Default.Star, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.hike_use_today))
                }
            }
            routeActions.onMissionOverview?.let { PhoneHikeMissionBackLink(it) }
            val sunset = summary?.sunset
            val issue =
                phoneHikeScheduleIssue(savedDeparture, finish, Instant.ofEpochMilli(nowMillis), zone, ui.weather)
            PhoneHikePlanHeader(
                PhoneHikeHeaderInfo(
                    departureLabel = departure?.let { hikeClockLabel(it, zone, LocalDate.now(zone)) },
                    finishLabel = finish?.let { hikeClockLabel(it, zone, departure.atZone(zone).toLocalDate()) } ?: "—",
                    durationLabel = hikeDuration(timeline.totalSeconds),
                    stats =
                        phoneHikeHeaderStats(
                            model,
                            metric,
                            phoneHikeDaylightMinutes(finish, summary?.sunrise, sunset),
                        ),
                    activity = PhoneActivityProfile.fromStorageValue(model.route.etaConfig.activityProfile),
                    pace = hikePace(model.route.etaConfig.flatSpeedMps, metric),
                    weatherLoaded = ui.weather.isNotEmpty(),
                    weatherLoading = ui.weatherLoading,
                    weatherUpdatedLabel = phoneHikeWeatherUpdatedLabel(ui.weather, zone),
                    weatherStale = ui.weather.any { it.stale },
                    routeTitle = model.route.title,
                    start = phoneHikeStartState(start, model.route, guidanceMatches, guidance),
                    sendToWatch = routeActions.sendToWatch,
                ),
                PhoneHikeHeaderActions(
                    onDeparture = {
                        scheduleArriveFirst = false
                        scheduleOpen = true
                    },
                    onArrival = {
                        scheduleArriveFirst = true
                        scheduleOpen = true
                    },
                    onWeather = controller::loadWeather,
                    onActivity = controller::setActivity,
                    onStart = { start?.onStart?.invoke(model.route) },
                    onSendToWatch = routeActions.onSendToWatch,
                ),
            )
            if (issue != null && shiftSeconds == null) {
                PhoneHikeScheduleIssueBanner(issue) { day ->
                    controller.saveSchedule(day.toString(), plan.startTime ?: "08:00", plan.zoneId)
                }
            }
            PhoneHikeCursorWeatherCard(
                positionLabel = positionLabel,
                forecast = cursorForecast,
                emptyMessage =
                    when {
                        departure == null -> stringResource(R.string.hike_set_departure_weather)
                        ui.weather.isEmpty() -> stringResource(R.string.hike_weather_not_loaded)
                        issue != null -> issueText(issue)
                        else -> stringResource(R.string.hike_weather_time_unavailable)
                    },
                emptyAction =
                    if (departure == null) {
                        stringResource(R.string.hike_time_unavailable) to { scheduleOpen = true }
                    } else {
                        null
                    },
            )
            PhoneHikeGraph(
                PhoneHikeGraphInputs(
                    model,
                    plan,
                    timeline,
                    selectedSeconds,
                    current,
                    departure,
                    zone,
                    metric,
                    bands,
                    weatherChart,
                    hourMarks,
                    sunset,
                ),
                controller::inspectPlannedTime,
            )
            if (savedDeparture != null && departure != null && finish != null) {
                PhoneHikeStartHandle(
                    label =
                        if (shiftSeconds == null) {
                            stringResource(
                                R.string.hike_start_handle,
                                hikeClockLabel(departure, zone, LocalDate.now(zone)),
                            )
                        } else {
                            stringResource(
                                R.string.hike_shift_bubble,
                                departure.atZone(zone).format(timeFormat),
                                finish.atZone(zone).format(timeFormat),
                            )
                        },
                    shift =
                        PhoneHikeStartShift(
                            onMove = { shiftSeconds = it },
                            onEnd = { commit ->
                                val moved = phoneHikeShiftedDeparture(savedDeparture, shiftSeconds ?: 0.0)
                                if (commit && moved != savedDeparture) controller.shiftDeparture(moved, zone)
                                shiftSeconds = null
                            },
                        ),
                )
            }
            summary?.let { PhoneHikeWeatherAlertsCard(it, zone) { meters -> hikeDistance(meters, metric) } }
            if (ui.weather.isNotEmpty()) {
                TextButton(onClick = { bestStartOpen = true }, modifier = Modifier.testTag("hike-best-start-button")) {
                    Icon(Icons.Default.AutoAwesome, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.hike_best_start))
                }
            }
            if (ui.pickingCheckpoint) {
                Text(stringResource(R.string.hike_pick_map_hint), style = MaterialTheme.typography.bodySmall)
                TextButton(
                    onClick = controller::cancelCheckpoint,
                ) { Text(stringResource(R.string.common_action_cancel)) }
            }
            val lastFixAgeMillis = ui.currentFixElapsedMillis?.let { nowElapsedMillis - it }
            val progress =
                current?.let { PhoneHikeStopsProgress(it, fresh = true) }
                    ?: ui.currentPosition?.takeIf { live }?.let {
                        PhoneHikeStopsProgress(
                            it,
                            fresh = false,
                            fixAgeSeconds = lastFixAgeMillis?.let { age -> age / 1_000.0 },
                            fixTime = lastFixAgeMillis?.let { age -> Instant.ofEpochMilli(nowMillis - age) },
                        )
                    }
            val shareStats =
                listOf(hikeDistance(model.totalDistanceMeters, metric), hikeDuration(timeline.totalSeconds))
                    .joinToString(" · ")
            PhoneHikeStopsSection(
                PhoneHikeStopsState(
                    stops = stops,
                    zone = zone,
                    metric = metric,
                    inspectedSeconds = selectedSeconds.takeIf { plan.inspecting },
                    live = PhoneHikeStopsLive(progress).takeIf { progress != null || live },
                    arrival = { stop ->
                        stop.position?.takeIf { live }?.let {
                            val now = Instant.ofEpochMilli(nowMillis)
                            phoneHikeArrivalInstant(model, plan, it, zone, current, now)
                        } ?: stop.arrival
                    },
                ),
                PhoneHikeStopsActions(
                    onInspect = controller::inspectPlannedTime,
                    onAdd = { add ->
                        when (add) {
                            PhoneHikeStopAdd.CHECKPOINT -> controller.beginCheckpoint()
                            PhoneHikeStopAdd.BREAK -> controller.beginBreak()
                            PhoneHikeStopAdd.CHECKPOINT_ON_MAP -> controller.pickCheckpointOnMap()
                        }
                    },
                    onEdit = controller::editCheckpoint,
                    onDelete = controller::deleteCheckpoint,
                    onReturnToLive = controller::returnToLive,
                    onShare = {
                        sharePhoneHikePlan(
                            context,
                            phoneHikeShareText(
                                context.resources,
                                PhoneHikeSharePlan(
                                    listOf(model.route.title, shareStats),
                                    departure,
                                    finish,
                                    sunset,
                                    stops,
                                    zone,
                                ),
                            ),
                        )
                    },
                ),
                // Same position the add actions use: the profile cursor, else the live fix, else the start.
                cursorDistance =
                    ((if (plan.inspecting) ui.cursor else ui.currentPosition) ?: model.atDistance(0.0))
                        ?.let { hikeDistance(it.distanceMeters, metric) },
            )
            PhoneHikeWeatherFooter(
                samples = ui.weather,
                zone = zone,
                onAttribution = { runCatching { uriHandler.openUri("https://open-meteo.com/") } },
            )
            if (!ui.data.previewSelected) PhoneGuidancePanel()
            val overview = routeActions.onMissionOverview
            if (overview != null) {
                PhoneHikeMissionDayBar(overview, routeActions.missionDayDone)
            } else {
                PhoneHikePlanMissionChip(
                    phoneHikeMissionRoute(model, timeline, departure, zone, metric),
                    routeActions.onPlanMission,
                )
            }
            footer()
            if (bestStartOpen) {
                PhoneHikeBestStartDialog(
                    timeline,
                    lookup,
                    zone,
                    onPick = { controller.shiftDeparture(it, zone) },
                ) { bestStartOpen = false }
            }
        } else if (!ui.loading) {
            Text(stringResource(R.string.hike_choose_route), style = MaterialTheme.typography.bodyMedium)
            if (!ui.data.previewSelected) PhoneGuidancePanel()
            footer()
        }
    }
    if (scheduleOpen && plan != null && model != null) {
        PhoneHikeScheduleDialog(
            plan,
            PhoneHikeScheduleContext(
                ui.weather
                    .firstOrNull()
                    ?.forecast
                    ?.timeZoneId,
                PhoneHikeTimeline(model, plan).totalSeconds,
                scheduleArriveFirst,
            ),
            controller::saveSchedule,
        ) { scheduleOpen = false }
    }
    ui.checkpointDraft?.let { draft ->
        PhoneHikeCheckpointDialog(draft, controller::saveCheckpoint, controller::cancelCheckpoint)
    }
    ui.pendingClose?.let { pending ->
        AlertDialog(
            onDismissRequest = controller::dismissClose,
            title = { Text(stringResource(R.string.hike_close_today_title)) },
            text = {
                Text(
                    stringResource(
                        if (pending.routeId == null) {
                            R.string.hike_close_all_message
                        } else {
                            R.string.hike_close_today_message
                        },
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = { controller.confirmClose() }, modifier = Modifier.testTag("hike-confirm-close")) {
                    Text(stringResource(R.string.common_action_close))
                }
            },
            dismissButton = {
                TextButton(onClick = controller::dismissClose) { Text(stringResource(R.string.common_action_cancel)) }
            },
        )
    }
    if (ui.pendingTodayId != null) {
        AlertDialog(
            onDismissRequest = controller::dismissPromotion,
            title = { Text(stringResource(R.string.hike_replace_today_title)) },
            text = { Text(stringResource(R.string.hike_replace_today_message)) },
            confirmButton = {
                TextButton(
                    onClick = { controller.confirmPromotion() },
                ) { Text(stringResource(R.string.hike_replace_today)) }
            },
            dismissButton = {
                TextButton(
                    onClick = controller::dismissPromotion,
                ) { Text(stringResource(R.string.common_action_cancel)) }
            },
        )
    }
}

@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
internal fun PhoneHikeCheckpointLibrary(
    controller: PhoneHikeViewModel,
    missionCheckpoints: List<MissionLibraryCheckpoint>?,
    onInspectNight: (MissionLibraryCheckpoint) -> Unit,
    onOpenHike: () -> Unit,
) {
    val ui by controller.state.collectAsState()
    val plans = (listOfNotNull(ui.data.todayPlan) + ui.data.plans).groupBy { it.routeId }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.hike_checkpoints), style = MaterialTheme.typography.titleMedium)
        if (missionCheckpoints?.isEmpty() == true && plans.values.flatten().all { it.checkpoints.isEmpty() }) {
            Text(stringResource(R.string.hike_no_checkpoints))
        }
        missionCheckpointRows(missionCheckpoints.orEmpty(), ui.model != null, controller, onInspectNight, onOpenHike)
        plans.forEach { (routeId, entries) ->
            val checkpoints = entries.flatMap { it.checkpoints }.distinctBy { it.id }
            if (checkpoints.isNotEmpty()) {
                Text(
                    ui.routeTitles[routeId].orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            checkpoints.forEach { checkpoint ->
                checkpointLibraryRow(
                    checkpoint.name,
                    onInspect = {
                        controller.inspectCheckpoint(routeId, checkpoint)
                        onOpenHike()
                    },
                    canReuse = ui.model != null,
                    onReuse = {
                        controller.checkpointAt(
                            GeoPoint(checkpoint.latitude, checkpoint.longitude),
                            checkpoint.name,
                            checkpoint.placeId,
                            requireOnRoute = false,
                        )
                        onOpenHike()
                    },
                )
            }
        }
    }
}

@Composable
private fun missionCheckpointRows(
    checkpoints: List<MissionLibraryCheckpoint>,
    canReuse: Boolean,
    controller: PhoneHikeViewModel,
    onInspectNight: (MissionLibraryCheckpoint) -> Unit,
    onOpenHike: () -> Unit,
) {
    checkpoints.groupBy(MissionLibraryCheckpoint::adventure).forEach { (mission, nights) ->
        Text(mission.name, style = MaterialTheme.typography.titleSmall)
        nights.forEach { night ->
            val name =
                night.day.overnight?.takeIf(String::isNotBlank)
                    ?: stringResource(R.string.library_mission_night, night.day.dayNumber)
            checkpointLibraryRow(
                name,
                onInspect = { onInspectNight(night) },
                canReuse = canReuse,
                onReuse = {
                    controller.checkpointAt(night.point, name, "mission-night/${night.day.id}", requireOnRoute = false)
                    onOpenHike()
                },
            )
        }
    }
}

@Composable
private fun checkpointLibraryRow(
    name: String,
    onInspect: () -> Unit,
    canReuse: Boolean,
    onReuse: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onInspect, modifier = Modifier.weight(1f)) { Text(name) }
        if (canReuse) TextButton(onClick = onReuse) { Text(stringResource(R.string.hike_reuse_checkpoint)) }
    }
}

/** Time alone on [referenceDate]; the weekday within a week of it, so a stale date stands out; else the date. */
internal fun hikeClockLabel(
    instant: Instant,
    zone: ZoneId,
    referenceDate: LocalDate,
): String {
    val time = instant.atZone(zone)
    val days = ChronoUnit.DAYS.between(referenceDate, time.toLocalDate())
    val clock = PhoneClockFormat.timePattern
    val pattern =
        when {
            days == 0L -> clock
            days in -6L..6L -> "EEE $clock"
            else -> "MMM d, $clock"
        }
    return time.format(DateTimeFormatter.ofPattern(pattern))
}

@Composable
private fun issueText(issue: PhoneHikeScheduleIssue): String =
    when (issue) {
        PhoneHikeScheduleIssue.Past -> stringResource(R.string.hike_issue_past)
        is PhoneHikeScheduleIssue.BeyondForecast ->
            stringResource(R.string.hike_issue_beyond, issue.lastDay.format(DateTimeFormatter.ofPattern("EEE d MMM")))
    }

/** Says why no forecast matches the start and offers to move it to today or tomorrow. */
@Suppress("FunctionNaming")
@Composable
private fun PhoneHikeScheduleIssueBanner(
    issue: PhoneHikeScheduleIssue,
    onDay: (LocalDate) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().testTag("hike-schedule-issue"),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
            Text(issueText(issue), style = MaterialTheme.typography.bodySmall)
            Row {
                TextButton(onClick = { onDay(LocalDate.now()) }) { Text(stringResource(R.string.hike_today)) }
                TextButton(onClick = { onDay(LocalDate.now().plusDays(1)) }) {
                    Text(stringResource(R.string.hike_tomorrow))
                }
            }
        }
    }
}

@Composable
internal fun hikePace(
    metersPerSecond: Double,
    metric: Boolean,
): String =
    stringResource(
        if (metric) R.string.hike_pace_kmh else R.string.hike_pace_mph,
        metersPerSecond * if (metric) 3.6 else 2.236_936,
    )

@Composable
internal fun hikeDistance(
    meters: Double,
    metric: Boolean,
): String =
    stringResource(
        if (metric) R.string.hike_distance_km else R.string.hike_distance_mi,
        meters / if (metric) 1_000.0 else 1_609.344,
    )

@Composable
internal fun hikeElevation(
    meters: Double,
    metric: Boolean,
): String =
    stringResource(
        if (metric) R.string.hike_elevation_m else R.string.hike_elevation_ft,
        (
            meters *
                if (metric) 1.0 else 3.28084
        ).roundToInt(),
    )

@Composable
internal fun hikeDuration(seconds: Double): String {
    val minutes = (seconds.coerceAtLeast(0.0) / 60.0).roundToInt()
    return if (minutes <
        60
    ) {
        stringResource(R.string.hike_duration_min, minutes)
    } else {
        stringResource(
            R.string.hike_duration_hours,
            minutes / 60,
            minutes % 60,
        )
    }
}
