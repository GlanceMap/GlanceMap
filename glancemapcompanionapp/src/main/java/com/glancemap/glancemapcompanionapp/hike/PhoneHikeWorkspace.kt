@file:Suppress("TooManyFunctions") // Splitting or renaming this file is a separate refactor.

package com.glancemap.glancemapcompanionapp.hike

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidancePanel
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.weather.WeatherSourcePreferences
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod")
internal fun PhoneHikeWorkspace(
    controller: PhoneHikeViewModel,
    start: PhoneHikeStartAction? = null,
    routeActions: PhoneHikeRouteActions = PhoneHikeRouteActions(),
    /**
     * Play at the left of the start strip, the playback time under the profile, its controls under the strip, and its
     * graph cursor.
     */
    playback: @Composable (PhoneHikeTimeline) -> PhoneHikePlayback = { PhoneHikePlayback() },
    footer: @Composable () -> Unit = {},
) {
    val ui by controller.state.collectAsStateWithLifecycle()
    val guidance by PhoneGuidanceSessionStore.state.collectAsStateWithLifecycle()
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
            isPhoneHikeFixFresh(ui.currentFixElapsedMillis, nowElapsedMillis, ui.currentExpectedIntervalMillis) &&
                (
                    !guidanceMatches ||
                        !guidance.paused &&
                        guidance.message == PhoneGuidanceMessage.ACTIVE
                )
        }
    val selected = if (plan?.inspecting == true) ui.cursor else current ?: model?.atDistance(0.0)
    val live =
        !ui.data.previewSelected &&
            guidanceMatches &&
            !guidance.paused &&
            guidance.message == PhoneGuidanceMessage.ACTIVE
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
            val timeline =
                remember(model, plan.checkpoints) { phoneHikeTimed("timeline") { PhoneHikeTimeline(model, plan) } }
            val flyover = playback(timeline)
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
                    phoneHikeTimed("forecast_lookup") { PhoneHikeForecastLookup(model, plan, ui.weather) }
                }
            val bands =
                remember(timeline, lookup, departure, zone, ui.weather) {
                    phoneHikeTimed("weather_bands") {
                        if (ui.weather.isEmpty()) {
                            emptyList()
                        } else {
                            phoneHikeWeatherBands(timeline, lookup, departure, zone)
                        }
                    }
                }
            val summary =
                remember(timeline, lookup, departure, zone, ui.weather) {
                    phoneHikeTimed("weather_summary") {
                        if (ui.weather.isEmpty()) null else phoneHikeWeatherSummary(timeline, lookup, departure, zone)
                    }
                }
            // Apart from the weather: these also show, marked as estimated, before any forecast is loaded.
            val sun =
                remember(timeline, lookup, departure, zone) { phoneHikeSunTimes(timeline, lookup, departure, zone) }
            val weatherChart =
                remember(timeline, lookup, departure, zone, ui.weather) {
                    phoneHikeTimed("weather_chart") {
                        departure?.takeIf { ui.weather.isNotEmpty() }?.let {
                            phoneHikeWeatherChart(phoneHikeWeatherSteps(timeline, lookup, it, zone), it, zone)
                        }
                    }
                }
            val stops =
                remember(model, plan.checkpoints, lookup, departure, zone, ui.weather) {
                    phoneHikeTimed("weather_stops") { phoneHikeRouteWeatherStops(model, plan, lookup, departure, zone) }
                }
            val hourMarks =
                remember(timeline, lookup, departure, zone) {
                    phoneHikeTimed("hour_marks") {
                        departure?.let { phoneHikeHourMarks(timeline, lookup, it, zone) }.orEmpty()
                    }
                }
            val positionLabel =
                listOfNotNull(
                    arrival?.atZone(zone)?.format(timeFormat),
                    hikeDistance(selected.distanceMeters, metric),
                    selected.elevationMeters?.let { hikeElevation(it, metric) },
                ).joinToString(" · ")
            val cursorForecast = arrival?.let { lookup.at(selected, it, zone) }?.outlook
            val issue =
                phoneHikeScheduleIssue(savedDeparture, finish, Instant.ofEpochMilli(nowMillis), zone, ui.weather)
            val headerInfo =
                PhoneHikeHeaderInfo(
                    // Times alone: the tab or the date picker names the day, and a later arrival day shows as "+1".
                    departureLabel = departure?.atZone(zone)?.format(timeFormat),
                    finishLabel = finish?.atZone(zone)?.format(timeFormat) ?: "—",
                    finishDayOffset = phoneHikeArrivalDayOffset(departure, finish, zone),
                    durationLabel = hikeDuration(timeline.totalSeconds),
                    weatherLoaded = ui.weather.isNotEmpty(),
                    weatherLoading = ui.weatherLoading,
                    hasDeparture = savedDeparture != null,
                    weatherUpdatedLabel = phoneHikeWeatherUpdatedLabel(ui.weather, zone),
                    weatherStale = ui.weather.any { it.stale },
                    routeTitle = model.route.title,
                    start = phoneHikeStartState(start, model.route, guidanceMatches, guidance),
                )
            val onDeparture = {
                scheduleArriveFirst = false
                scheduleOpen = true
            }
            PhoneHikePlanHeader(
                headerInfo,
                PhoneHikeHeaderActions(
                    onDeparture = onDeparture,
                    onArrival = {
                        scheduleArriveFirst = true
                        scheduleOpen = true
                    },
                    onWeather = controller::loadWeather,
                    onStart = { start?.onStart?.invoke(model.route) },
                    onAllDays = routeActions.tripDay?.onOverview,
                ),
            ) {
                PhoneHikeActivitySwitch(
                    activity = PhoneActivityProfile.fromStorageValue(model.route.etaConfig.activityProfile),
                    pace = hikePace(model.route.etaConfig.flatSpeedMps, metric),
                    onActivity = controller::setActivity,
                )
            }
            if (issue != null && shiftSeconds == null) {
                PhoneHikeScheduleIssueBanner(issue) { day ->
                    controller.saveSchedule(day.toString(), plan.startTime ?: "08:00", plan.zoneId)
                }
            }
            // Same position the add actions use: the profile cursor, else the live fix, else the start.
            val addDistance =
                ((if (plan.inspecting) ui.cursor else ui.currentPosition) ?: model.atDistance(0.0))
                    ?.let { hikeDistance(it.distanceMeters, metric) }
            PhoneHikeProfile(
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
                    sun,
                    // A single route and a trip day alike zoom out over the forecast loaded around the walk.
                    lookup = lookup,
                    // Read on every recomposition (each second), so the Weather setting applies on return.
                    freezingLevel = WeatherSourcePreferences(context).freezingLevelOnGraphs,
                    playback = flyover.graph,
                ),
                PhoneHikeCursor(
                    positionLabel = positionLabel,
                    forecast = cursorForecast,
                    emptyMessage =
                        when {
                            departure == null -> stringResource(R.string.hike_set_departure_weather)
                            ui.weather.isEmpty() -> stringResource(R.string.hike_weather_not_loaded)
                            issue != null -> issueText(issue)
                            else -> stringResource(R.string.hike_weather_time_unavailable)
                        },
                ),
                controller::inspectPlannedTime,
                weather = { PhoneHikeWeatherRefresh(headerInfo, controller::loadWeather, onDeparture) },
            ) {
                PhoneHikeAddStopButton(addDistance) { add ->
                    when (add) {
                        PhoneHikeStopAdd.CHECKPOINT -> controller.beginCheckpoint()
                        PhoneHikeStopAdd.BREAK -> controller.beginBreak()
                        PhoneHikeStopAdd.CHECKPOINT_ON_MAP -> controller.pickCheckpointOnMap()
                    }
                }
            }
            flyover.panel()
            PhoneHikeStatsLine(
                phoneHikeHeaderStats(model, metric, sun?.daylightLeft),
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
                    onBestStart = { bestStartOpen = true }.takeIf { ui.weather.isNotEmpty() },
                    play = flyover.play,
                )
            } else {
                // No start strip without a departure; Play keeps its place at the left of that row.
                flyover.play()
            }
            flyover.controls()
            PhoneHikeWeatherAlertsRow(summary, sun, zone, distance = { meters -> hikeDistance(meters, metric) })
            if (ui.pickingCheckpoint) {
                Text(stringResource(R.string.hike_pick_map_hint), style = MaterialTheme.typography.bodySmall)
                TextButton(
                    onClick = controller::cancelCheckpoint,
                ) { Text(stringResource(R.string.common_action_cancel)) }
            }
            val lastFixAgeMillis = ui.currentFixElapsedMillis?.let { nowElapsedMillis - it }
            val progress =
                current?.let { PhoneHikeStopsProgress(it, fresh = true) }
                    ?: ui.currentPosition?.let {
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
                                    sun,
                                    stops,
                                    zone,
                                ),
                            ),
                        )
                    },
                ),
            )
            PhoneHikeWeatherFooter(
                samples = ui.weather,
                zone = zone,
                onAttribution = { runCatching { uriHandler.openUri("https://open-meteo.com/") } },
            )
            if (!ui.data.previewSelected) PhoneGuidancePanel()
            PhoneHikeBottomActions(routeActions, phoneHikeTripRoute(model, timeline, departure, zone, metric))
            footer()
            if (bestStartOpen) {
                PhoneHikeBestStartDialog(
                    PhoneHikeBestStartInputs(timeline, lookup, zone, departure),
                    onPick = { controller.shiftDeparture(it, zone) },
                ) { bestStartOpen = false }
            }
        } else if (!ui.loading) {
            PhoneHikeEmptyState(routeActions.onPlanMultiDayHike)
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

/** How many days after the departure's local day the arrival falls on; 0 without both. */
internal fun phoneHikeArrivalDayOffset(
    departure: Instant?,
    finish: Instant?,
    zone: ZoneId,
): Int {
    if (departure == null || finish == null) return 0
    val days = ChronoUnit.DAYS.between(departure.atZone(zone).toLocalDate(), finish.atZone(zone).toLocalDate())
    return days.toInt().coerceAtLeast(0)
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
