package com.glancemap.glancemapcompanionapp.routes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.routetools.coordinateKeyboard
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherUnits
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Suppress(
    "LongMethod",
    "CyclomaticComplexMethod",
) // A single save validates the complete trip before generating calendar days.
@Composable
internal fun TripEditor(
    trip: Trip?,
    existingDays: Int,
    onDismiss: () -> Unit,
    /** Saves the trip; a new one also gets the GPX loaded for it, in order, each with the days it covers. */
    onSave: (TripUpdate, List<TripNewRoute>) -> Unit,
    gpxPick: TripGpxPick? = null,
) {
    var name by rememberSaveable { mutableStateOf(trip?.name.orEmpty()) }
    var start by rememberSaveable { mutableStateOf(trip?.startDate ?: LocalDate.now().toString()) }
    var end by rememberSaveable {
        mutableStateOf(
            trip?.endDate
                ?: LocalDate.parse(start).plusDays((existingDays - 1).coerceAtLeast(0).toLong()).toString(),
        )
    }
    var people by rememberSaveable { mutableIntStateOf(trip?.people ?: 1) }
    var notes by rememberSaveable { mutableStateOf(trip?.notes.orEmpty()) }
    var notesOpen by rememberSaveable { mutableStateOf(notes.isNotBlank()) }
    var startTime by rememberSaveable { mutableStateOf(trip?.defaultStartTime ?: TRIP_DEFAULT_START_TIME) }
    var breakMinutes by rememberSaveable { mutableIntStateOf(trip.editorBreakMinutes()) }
    var stageSplit by rememberSaveable { mutableStateOf(trip?.stageSplit ?: TripStageSplit.WALKING_TIME) }
    val gpx = rememberTripEditorGpx(gpxPick?.choices.orEmpty())
    val route = gpx.single
    var pickingRoute by rememberSaveable { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var pickStartTime by rememberSaveable { mutableStateOf(false) }
    var pickBreaks by rememberSaveable { mutableStateOf(false) }
    var dateField by rememberSaveable { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    val days = (ChronoUnit.DAYS.between(LocalDate.parse(start), LocalDate.parse(end)) + 1).toInt()
    val dayRange = gpx.minDays(existingDays)..MAX_TRIP_DAYS
    val setDays = { count: Int -> end = LocalDate.parse(start).plusDays(count - 1L).toString() }
    // One GPX suggests about seven hours of walking a day, as Plan as a trip does; several start at a day each.
    val useRoutes = { picked: List<RouteLibraryRoute> ->
        gpx.use(picked)
        setDays(gpx.suggestedDays(existingDays))
    }
    // Every GPX goes through the Library: a saved route is used as it is, a GPX file is saved there first.
    val loadSources = { sources: List<TripRouteSource> ->
        if (gpxPick != null && sources.isNotEmpty()) {
            importing = true
            gpxPick.importAll(sources) { imported ->
                importing = false
                if (imported.isNotEmpty()) useRoutes(imported)
            }
        }
    }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            loadSources(uris.map { TripRouteSource.File(it) })
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (trip == null) R.string.trip_new else R.string.trip_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text(stringResource(R.string.trip_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (trip == null && gpxPick != null && !gpx.several) {
                    TripGpxRow(
                        route,
                        importing,
                        onLoad = { pickingRoute = true },
                        onClear = gpx::clear,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TripDatesRow(
                        start = start,
                        end = end,
                        days = days,
                        dayRange = dayRange,
                        onPickStart = { dateField = 0 },
                        onPickEnd = { dateField = 1 },
                        onDays = { setDays(it.coerceIn(dayRange)) },
                    )
                    if (gpx.several) TripGpxFiles(gpx, days, setDays)
                    route?.let { loaded ->
                        Text(
                            stringResource(
                                R.string.trip_walking_per_day,
                                (loaded.summary.estimatedDurationSeconds / days).toTripPlanDuration(),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TripDailyRow(
                    people = people,
                    startTime = startTime,
                    breakMinutes = breakMinutes,
                    onPeople = { people = it },
                    onPickStartTime = { pickStartTime = true },
                    onPickBreaks = { pickBreaks = true },
                )
                // Last, so choosing a GPX adds it under the rest instead of pushing the daily row down.
                when {
                    gpx.routes.isNotEmpty() -> TripGpxSplitChips(gpx, days, stageSplit) { stageSplit = it }
                    trip != null ->
                        TripStageSplitPicker(
                            split = stageSplit,
                            onSelect = { stageSplit = it },
                            showRebalanceHint = true,
                        )
                }
                // A new trip has no notes field; notes are added when editing the trip.
                if (notesOpen) {
                    OutlinedTextField(
                        notes,
                        { notes = it },
                        label = { Text(stringResource(R.string.trip_plan_notes_optional)) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (trip != null) {
                    TextButton(onClick = { notesOpen = true }, modifier = Modifier.testTag("trip-editor-notes")) {
                        Text(stringResource(R.string.trip_add_notes))
                    }
                }
                error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !importing, onClick = {
                error =
                    when {
                        name.isBlank() -> R.string.trip_name_required
                        days !in 1..MAX_TRIP_DAYS -> R.string.trip_dates_invalid
                        days < existingDays -> R.string.trip_dates_preserve_days
                        else -> null
                    }
                if (error == null) {
                    onSave(
                        TripUpdate(
                            name = name.trim(),
                            startDate = start,
                            endDate = end,
                            people = people,
                            notes = notes,
                            defaultStartTime = startTime,
                            stageSplit = stageSplit,
                            defaultBreakMinutes = breakMinutes,
                        ),
                        gpx.newRoutes(days),
                    )
                }
            }) {
                Text(stringResource(if (trip == null) R.string.trip_create else R.string.common_action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
    if (pickingRoute && gpxPick != null) {
        TripGpxMultiPicker(
            choices = gpxPick.choices,
            onUse = { items ->
                pickingRoute = false
                loadSources(items.mapNotNull { it.tripRouteSource() })
            },
            onImport = {
                pickingRoute = false
                importLauncher.launch(arrayOf("*/*"))
            },
            onDismiss = { pickingRoute = false },
        )
    }
    if (pickStartTime) {
        TripTimeDialog(
            title = stringResource(R.string.trip_daily_start),
            time = startTime,
            onDismiss = { pickStartTime = false },
            onPick = {
                startTime = it
                pickStartTime = false
            },
        )
    }
    if (pickBreaks) {
        TripBreaksDialog(
            minutes = breakMinutes,
            onDismiss = { pickBreaks = false },
            onPick = {
                breakMinutes = it
                pickBreaks = false
            },
        )
    }
    dateField?.let { field ->
        TripDatePicker(
            date = if (field == 0) start else end,
            onPick = { date ->
                if (field == 0) {
                    val span = ChronoUnit.DAYS.between(LocalDate.parse(start), LocalDate.parse(end)).coerceAtLeast(0)
                    start = date
                    end = LocalDate.parse(date).plusDays(span).toString()
                } else {
                    // The day count stops at one day per GPX; an end date picked earlier does too.
                    end = gpx.endDate(start, date)
                }
                dateField = null
            },
            onDismiss = { dateField = null },
        )
    }
}

private const val MAX_TRIP_DAYS = 366

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripDatePicker(
    date: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val picker =
        rememberDatePickerState(
            initialSelectedDateMillis =
                LocalDate
                    .parse(date)
                    .atStartOfDay()
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli(),
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                picker.selectedDateMillis?.let {
                    onPick(
                        Instant
                            .ofEpochMilli(it)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .toString(),
                    )
                }
            }, enabled = picker.selectedDateMillis != null) { Text(stringResource(R.string.common_action_done)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    ) { DatePicker(picker) }
}

@Suppress(
    "LongMethod",
    "CyclomaticComplexMethod",
) // Validate optional segment and weather coordinates together before saving.
@Composable
internal fun TripDayDetailsEditor(
    day: TripPlanDay,
    routeDay: TripPlanDayUi?,
    inheritedLocation: WeatherForecastLocation?,
    onDismiss: () -> Unit,
    /** Applied to the saved day, so fields this editor does not show keep their saved values. */
    onSave: ((TripPlanDay) -> TripPlanDayUpdate) -> Unit,
) {
    var name by rememberSaveable(day.id) { mutableStateOf(day.name.orEmpty()) }
    var overnight by rememberSaveable(day.id) { mutableStateOf(day.overnight.orEmpty()) }
    var notes by rememberSaveable(day.id) { mutableStateOf(day.notes.orEmpty()) }
    var range by rememberSaveable(day.id) { mutableStateOf(false) }
    var reviewedStop by rememberSaveable(day.id) { mutableStateOf(false) }
    var startText by rememberSaveable(day.id) { mutableStateOf(day.startDistanceMeters.toTypedDistance()) }
    var endText by rememberSaveable(day.id) { mutableStateOf(day.endDistanceMeters?.toTypedDistance().orEmpty()) }
    var customLocation by rememberSaveable(day.id) { mutableStateOf(day.weatherLocation != null) }
    var latitude by rememberSaveable(day.id) {
        mutableStateOf(
            day.weatherLocation
                ?.latitude
                ?.toString()
                .orEmpty(),
        )
    }
    var longitude by rememberSaveable(day.id) {
        mutableStateOf(
            day.weatherLocation
                ?.longitude
                ?.toString()
                .orEmpty(),
        )
    }
    var error by remember { mutableStateOf<Int?>(null) }
    val weatherLabel = stringResource(R.string.trip_weather_stay)
    val distanceUnit =
        stringResource(if (WeatherUnits.isMetric) R.string.trails_filter_unit_km else R.string.trails_filter_unit_mi)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_plan_edit_day_value, day.dayNumber)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text(stringResource(R.string.trip_plan_day_name_optional)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    overnight,
                    { overnight = it },
                    label = { Text(stringResource(R.string.trip_place_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    notes,
                    { notes = it },
                    label = { Text(stringResource(R.string.trip_plan_notes_optional)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (day.stopReviewRequired) {
                    Text(stringResource(R.string.stage_review_stay), color = MaterialTheme.colorScheme.error)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = reviewedStop, onCheckedChange = { reviewedStop = it })
                        Text(stringResource(R.string.stage_reviewed_stay))
                    }
                }
                if (day.isRestDay) {
                    Text(
                        inheritedLocation?.label ?: stringResource(R.string.trip_rest_weather_location),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = customLocation, onCheckedChange = { customLocation = it })
                        Text(stringResource(R.string.trip_custom_weather_location))
                    }
                    if (customLocation) {
                        OutlinedTextField(
                            latitude,
                            { latitude = it },
                            label = { Text(stringResource(R.string.trip_latitude)) },
                            keyboardOptions = coordinateKeyboard,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            longitude,
                            { longitude = it },
                            label = { Text(stringResource(R.string.trip_longitude)) },
                            keyboardOptions = coordinateKeyboard,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else if (routeDay != null && day.stageGroupId == null) {
                    TextButton(onClick = { range = !range }) { Text(stringResource(R.string.trip_gpx_segment)) }
                    if (range) {
                        OutlinedTextField(
                            startText,
                            { startText = it },
                            label = { Text(stringResource(R.string.trip_plan_start_distance, distanceUnit)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            endText,
                            { endText = it },
                            label = { Text(stringResource(R.string.trip_plan_end_distance_optional, distanceUnit)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                error?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val start =
                    if (range) {
                        typedDistanceMeters(startText, day.startDistanceMeters)
                    } else {
                        day.startDistanceMeters
                    }
                val end =
                    if (range) {
                        endText.takeIf(String::isNotBlank)?.let { typedDistanceMeters(it, day.endDistanceMeters) }
                    } else {
                        day.endDistanceMeters
                    }
                val location =
                    if (day.isRestDay && customLocation) {
                        runCatching {
                            WeatherForecastLocation(
                                latitude.replace(',', '.').toDouble(),
                                longitude
                                    .replace(
                                        ',',
                                        '.',
                                    ).toDouble(),
                                null,
                                overnight.trim().ifEmpty { weatherLabel },
                            )
                        }.getOrNull()
                    } else {
                        null
                    }
                val routeEnd = routeDay?.route?.summary?.distanceMeters
                error =
                    when {
                        range &&
                            (
                                start == null ||
                                    !start.isFinite() ||
                                    start < 0 ||
                                    (
                                        endText.isNotBlank() &&
                                            end == null
                                    ) ||
                                    (end != null && !end.isFinite()) ||
                                    (
                                        routeEnd != null &&
                                            (
                                                end
                                                    ?: routeEnd
                                            ) > routeEnd
                                    ) ||
                                    start >= (end ?: routeEnd ?: 0.0)
                            ) -> R.string.trip_segment_invalid
                        day.isRestDay && customLocation && location == null -> R.string.trip_coordinates_invalid
                        else -> null
                    }
                if (error == null) {
                    val startMeters = requireNotNull(start)
                    onSave { saved ->
                        saved.toUpdate().copy(
                            name = name,
                            overnight = overnight,
                            notes = notes,
                            startDistanceMeters = startMeters,
                            endDistanceMeters = end,
                            weatherLocation = if (saved.isRestDay) location else saved.weatherLocation,
                            reviewedStop = reviewedStop,
                        )
                    }
                }
            }) { Text(stringResource(R.string.common_action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}
