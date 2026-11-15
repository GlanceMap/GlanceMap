package com.glancemap.glancemapcompanionapp.hike

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.MyLocation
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
import com.glancemap.glancemapcompanionapp.map.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.PhoneGuidancePanel
import com.glancemap.glancemapcompanionapp.map.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.isPhoneGuidanceFixFresh
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
internal fun PhoneHikeWorkspace(
    controller: PhoneHikeViewModel,
    watchContent: @Composable () -> Unit = {},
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
    var selectedCheckpoints by rememberSaveable(ui.data.selectedId, ui.data.previewSelected) {
        mutableStateOf(emptyList<String>())
    }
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
            val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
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
            val weatherStops =
                remember(model, plan.checkpoints, lookup, departure, zone, ui.weather) {
                    if (departure == null || ui.weather.isEmpty()) {
                        emptyList()
                    } else {
                        phoneHikeRouteWeatherStops(model, plan, lookup, departure, zone)
                    }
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
            val cursorWeather =
                listOfNotNull(
                    cursorForecast?.temperatureCelsius?.let { "${it.roundToInt()}°C" },
                    cursorForecast?.precipitationProbabilityPercent?.let {
                        stringResource(R.string.hike_bubble_rain, it.roundToInt())
                    },
                    cursorForecast?.windGustKilometersPerHour?.let {
                        stringResource(R.string.hike_weather_gust_only, it.roundToInt())
                    },
                ).joinToString("  ·  ")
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
            PhoneHikePlanHeader(
                PhoneHikeHeaderInfo(
                    title = model.route.title,
                    isToday = !ui.data.previewSelected,
                    departureLabel = departure?.let { hikeClockLabel(it, zone, LocalDate.now(zone)) },
                    finishLabel = finish?.let { hikeClockLabel(it, zone, departure.atZone(zone).toLocalDate()) } ?: "—",
                    distanceLabel = hikeDistance(model.totalDistanceMeters, metric),
                    durationLabel = hikeDuration(timeline.totalSeconds),
                    activity = PhoneActivityProfile.fromStorageValue(model.route.etaConfig.activityProfile),
                    paceLabel = hikePace(model.route.etaConfig.flatSpeedMps, metric),
                    weatherLoaded = ui.weather.isNotEmpty(),
                    weatherLoading = ui.weatherLoading,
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
                ),
            )
            summary?.let { PhoneHikeWeatherAlertsCard(it, zone) { meters -> hikeDistance(meters, metric) } }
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
                    summary?.sunset,
                    if (shiftSeconds != null && departure != null && finish != null) {
                        listOf(
                            stringResource(
                                R.string.hike_shift_bubble,
                                departure.atZone(zone).format(timeFormat),
                                finish.atZone(zone).format(timeFormat),
                            ),
                        )
                    } else {
                        listOf(positionLabel, cursorWeather).filter(String::isNotBlank)
                    },
                ),
                controller::inspectPlannedTime,
                savedDeparture?.let { base ->
                    PhoneHikeStartShift(
                        onMove = { shiftSeconds = it },
                        onEnd = { commit ->
                            val moved = phoneHikeShiftedDeparture(base, shiftSeconds ?: 0.0)
                            if (commit && moved != base) controller.shiftDeparture(moved, zone)
                            shiftSeconds = null
                        },
                    )
                },
            )
            if (savedDeparture != null) {
                Text(
                    stringResource(R.string.hike_shift_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PhoneHikeCursorWeatherCard(
                positionLabel = positionLabel,
                forecast = cursorForecast,
                emptyMessage =
                    stringResource(
                        when {
                            departure == null -> R.string.hike_set_departure_weather
                            ui.weather.isEmpty() -> R.string.hike_weather_not_loaded
                            else -> R.string.hike_weather_time_unavailable
                        },
                    ),
                emptyAction =
                    if (departure == null) {
                        stringResource(R.string.hike_time_unavailable) to { scheduleOpen = true }
                    } else {
                        null
                    },
            )
            PhoneHikeRouteWeatherStrip(weatherStops, selectedSeconds, zone, controller::inspectPlannedTime)
            PhoneHikeWeatherFooter(
                samples = ui.weather,
                zone = zone,
                onAttribution = { runCatching { uriHandler.openUri("https://open-meteo.com/") } },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = controller::beginCheckpoint) {
                    Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                    Text(stringResource(R.string.hike_checkpoint))
                }
                TextButton(onClick = controller::beginBreak, modifier = Modifier.testTag("hike-add-break")) {
                    Icon(Icons.Default.LocalCafe, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.hike_break))
                }
                if (plan.inspecting) {
                    IconButton(onClick = controller::returnToLive, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.MyLocation, stringResource(R.string.hike_return_live))
                    }
                }
            }
            TextButton(onClick = controller::pickCheckpointOnMap) { Text(stringResource(R.string.hike_checkpoint_map)) }
            if (ui.pickingCheckpoint) {
                Text(stringResource(R.string.hike_pick_map_hint), style = MaterialTheme.typography.bodySmall)
                TextButton(
                    onClick = controller::cancelCheckpoint,
                ) { Text(stringResource(R.string.common_action_cancel)) }
            }
            val checkpoints = model.orderedCheckpoints(plan)
            val next =
                current?.let { position ->
                    checkpoints.firstOrNull {
                        it.second.distanceMeters >
                            position.distanceMeters + 1.0
                    }
                }
            if (next != null) {
                Text(
                    stringResource(
                        R.string.hike_next_checkpoint,
                        next.first.name,
                        hikeDistance(
                            next.second.distanceMeters - current.distanceMeters,
                            metric,
                        ),
                        hikeDuration(
                            next.second.elapsedSeconds - current.elapsedSeconds,
                        ),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else if (checkpoints.isNotEmpty()) {
                Text(
                    stringResource(R.string.hike_live_estimate_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            val comparison =
                checkpoints
                    .filter {
                        it.first.id in selectedCheckpoints
                    }.sortedBy { it.second.distanceMeters }
            if (comparison.size == 2) {
                val a = comparison[0]
                val b = comparison[1]
                Text(
                    stringResource(
                        R.string.hike_checkpoint_leg,
                        a.first.name,
                        b.first.name,
                        hikeDistance(
                            b.second.distanceMeters - a.second.distanceMeters,
                            metric,
                        ),
                        hikeDuration(
                            b.second.elapsedSeconds - a.second.elapsedSeconds,
                        ),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            checkpoints.forEachIndexed { index, (checkpoint, point) ->
                val previous = checkpoints.getOrNull(index - 1)?.second ?: model.atDistance(0.0)!!
                val eta =
                    phoneHikeArrivalInstant(
                        model,
                        plan,
                        point,
                        zone,
                        current.takeIf {
                            live
                        },
                        Instant.ofEpochMilli(nowMillis).takeIf { live },
                    )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checkpoint.id in selectedCheckpoints, { checked ->
                        selectedCheckpoints =
                            if (checked) {
                                (selectedCheckpoints + checkpoint.id).takeLast(2)
                            } else {
                                selectedCheckpoints -
                                    checkpoint.id
                            }
                    })
                    Column(Modifier.weight(1f).clickable { controller.inspect(point.distanceMeters) }) {
                        Text(checkpoint.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            listOfNotNull(
                                hikeDistance(point.distanceMeters - previous.distanceMeters, metric),
                                hikeDuration(
                                    point.elapsedSeconds - previous.elapsedSeconds,
                                ),
                                eta?.atZone(zone)?.format(DateTimeFormatter.ofPattern("HH:mm")),
                                checkpoint.stopMinutes
                                    .takeIf {
                                        it >
                                            0
                                    }?.let { stringResource(R.string.hike_stop_minutes, it) },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = {
                        controller.editCheckpoint(checkpoint)
                    }) { Icon(Icons.Default.Edit, stringResource(R.string.hike_edit_checkpoint)) }
                    IconButton(onClick = {
                        controller.deleteCheckpoint(checkpoint.id)
                    }) { Icon(Icons.Default.Delete, stringResource(R.string.hike_delete_checkpoint)) }
                }
            }
            Text(
                stringResource(R.string.hike_times_estimated),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!ui.data.previewSelected) {
                PhoneGuidancePanel()
                watchContent()
            }
        } else if (!ui.loading) {
            Text(stringResource(R.string.hike_choose_route), style = MaterialTheme.typography.bodyMedium)
            if (!ui.data.previewSelected) {
                PhoneGuidancePanel()
                watchContent()
            }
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
    onOpenHike: () -> Unit = {},
) {
    val ui by controller.state.collectAsState()
    val plans = (listOfNotNull(ui.data.todayPlan) + ui.data.plans).groupBy { it.routeId }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.hike_checkpoints), style = MaterialTheme.typography.titleMedium)
        if (plans.values.flatten().all { it.checkpoints.isEmpty() }) Text(stringResource(R.string.hike_no_checkpoints))
        plans.forEach { (routeId, entries) ->
            val checkpoints = entries.flatMap { it.checkpoints }.distinctBy { it.id }
            if (checkpoints.isNotEmpty()) {
                Text(
                    ui.routeTitles[routeId].orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            checkpoints.forEach { checkpoint ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        controller.inspectCheckpoint(routeId, checkpoint)
                        onOpenHike()
                    }, modifier = Modifier.weight(1f)) { Text(checkpoint.name) }
                    if (ui.model != null) {
                        TextButton(onClick = {
                            controller.checkpointAt(
                                com.glancemap.trailcore.geo
                                    .GeoPoint(checkpoint.latitude, checkpoint.longitude),
                                checkpoint.name,
                                checkpoint.placeId,
                                requireOnRoute = false,
                            )
                            onOpenHike()
                        }) { Text(stringResource(R.string.hike_reuse_checkpoint)) }
                    }
                }
            }
        }
    }
}

private fun hikeClockLabel(
    instant: Instant,
    zone: ZoneId,
    referenceDate: LocalDate,
): String {
    val time = instant.atZone(zone)
    return time.format(
        DateTimeFormatter.ofPattern(if (time.toLocalDate() == referenceDate) "HH:mm" else "MMM d, HH:mm"),
    )
}

@Composable
private fun hikePace(
    metersPerSecond: Double,
    metric: Boolean,
): String =
    stringResource(
        if (metric) R.string.hike_pace_kmh else R.string.hike_pace_mph,
        metersPerSecond * if (metric) 3.6 else 2.236_936,
    )

@Composable
private fun hikeDistance(
    meters: Double,
    metric: Boolean,
): String =
    stringResource(
        if (metric) R.string.hike_distance_km else R.string.hike_distance_mi,
        meters / if (metric) 1_000.0 else 1_609.344,
    )

@Composable
private fun hikeElevation(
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
private fun hikeDuration(seconds: Double): String {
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
