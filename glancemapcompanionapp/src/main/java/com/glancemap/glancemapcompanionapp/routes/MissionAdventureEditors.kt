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
import com.glancemap.glancemapcompanionapp.hike.phoneHikeMissionSuggestedDays
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Suppress(
    "LongMethod",
    "CyclomaticComplexMethod",
) // A single save validates the complete adventure before generating calendar days.
@Composable
internal fun MissionAdventureEditor(
    adventure: MissionAdventure?,
    existingDays: Int,
    onDismiss: () -> Unit,
    /** Saves the adventure; a new one also gets the id of the GPX loaded for it, which is split across its days. */
    onSave: (MissionAdventureUpdate, routeId: String?) -> Unit,
    gpxPick: MissionAdventureGpxPick? = null,
) {
    var name by remember { mutableStateOf(adventure?.name.orEmpty()) }
    var start by remember { mutableStateOf(adventure?.startDate ?: LocalDate.now().toString()) }
    var end by remember {
        mutableStateOf(
            adventure?.endDate
                ?: LocalDate.parse(start).plusDays((existingDays - 1).coerceAtLeast(0).toLong()).toString(),
        )
    }
    var people by remember { mutableIntStateOf(adventure?.people ?: 1) }
    var notes by remember { mutableStateOf(adventure?.notes.orEmpty()) }
    var notesOpen by remember { mutableStateOf(notes.isNotBlank()) }
    var startTime by remember { mutableStateOf(adventure?.defaultStartTime ?: MISSION_DEFAULT_START_TIME) }
    var breakMinutes by remember { mutableIntStateOf(adventure?.defaultBreakMinutes ?: 0) }
    var stageSplit by rememberSaveable { mutableStateOf(adventure?.stageSplit ?: MissionStageSplit.WALKING_TIME) }
    var route by remember { mutableStateOf<RouteLibraryRoute?>(null) }
    var pickingRoute by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var pickStartTime by remember { mutableStateOf(false) }
    var pickBreaks by remember { mutableStateOf(false) }
    var dateField by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    val days = (ChronoUnit.DAYS.between(LocalDate.parse(start), LocalDate.parse(end)) + 1).toInt()
    val dayRange = existingDays.coerceAtLeast(1)..MAX_ADVENTURE_DAYS
    val setDays = { count: Int -> end = LocalDate.parse(start).plusDays(count - 1L).toString() }
    // A loaded GPX suggests about seven hours of walking a day, as Plan as a mission does.
    val useRoute = { picked: RouteLibraryRoute ->
        route = picked
        setDays(phoneHikeMissionSuggestedDays(picked.summary.estimatedDurationSeconds).coerceIn(dayRange))
    }
    // A saved route is used as it is; a GPX file, from storage or the Library's folders, is saved first.
    val loadSource = { source: MissionRouteSource ->
        if (gpxPick != null) {
            importing = true
            gpxPick.onImport(source) { imported ->
                importing = false
                imported?.let(useRoute)
            }
        }
    }
    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) loadSource(MissionRouteSource.File(uri))
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (adventure == null) R.string.adventure_new else R.string.adventure_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text(stringResource(R.string.adventure_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (adventure == null && gpxPick != null) {
                    MissionAdventureGpxRow(
                        route,
                        importing,
                        onLoad = { pickingRoute = true },
                        onClear = { route = null },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    MissionAdventureDatesRow(
                        start = start,
                        end = end,
                        days = days,
                        dayRange = dayRange,
                        onPickStart = { dateField = 0 },
                        onPickEnd = { dateField = 1 },
                        onDays = { setDays(it.coerceIn(dayRange)) },
                    )
                    route?.let { loaded ->
                        Text(
                            stringResource(
                                R.string.adventure_walking_per_day,
                                (loaded.summary.estimatedDurationSeconds / days).toMissionPlanDuration(),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                when {
                    route != null -> MissionSplitChips(stageSplit) { stageSplit = it }
                    adventure != null ->
                        MissionStageSplitPicker(
                            split = stageSplit,
                            onSelect = { stageSplit = it },
                            showRebalanceHint = true,
                        )
                }
                MissionAdventureDailyRow(
                    people = people,
                    startTime = startTime,
                    breakMinutes = breakMinutes,
                    onPeople = { people = it },
                    onPickStartTime = { pickStartTime = true },
                    onPickBreaks = { pickBreaks = true },
                )
                if (notesOpen) {
                    OutlinedTextField(
                        notes,
                        { notes = it },
                        label = { Text(stringResource(R.string.mission_plan_notes_optional)) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    TextButton(onClick = { notesOpen = true }, modifier = Modifier.testTag("adventure-editor-notes")) {
                        Text(stringResource(R.string.adventure_add_notes))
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
                        name.isBlank() -> R.string.adventure_name_required
                        days !in 1..MAX_ADVENTURE_DAYS -> R.string.adventure_dates_invalid
                        days < existingDays -> R.string.adventure_dates_preserve_days
                        else -> null
                    }
                if (error == null) {
                    onSave(
                        MissionAdventureUpdate(
                            name = name.trim(),
                            startDate = start,
                            endDate = end,
                            people = people,
                            notes = notes,
                            defaultStartTime = startTime,
                            stageSplit = stageSplit,
                            defaultBreakMinutes = breakMinutes,
                        ),
                        route?.id,
                    )
                }
            }) {
                Text(stringResource(if (adventure == null) R.string.adventure_create else R.string.common_action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
    if (pickingRoute && gpxPick != null) {
        MissionRoutePicker(
            title = stringResource(R.string.adventure_load_route),
            choices = gpxPick.choices,
            onPick = { item ->
                pickingRoute = false
                if (item is PhoneLibraryItem.Gpx) useRoute(item.route) else item.missionRouteSource()?.let(loadSource)
            },
            onImport = {
                pickingRoute = false
                importLauncher.launch(arrayOf("*/*"))
            },
            onCreate = null,
            onDismiss = { pickingRoute = false },
        )
    }
    if (pickStartTime) {
        MissionTimeDialog(
            title = stringResource(R.string.adventure_daily_start),
            time = startTime,
            onDismiss = { pickStartTime = false },
            onPick = {
                startTime = it
                pickStartTime = false
            },
        )
    }
    if (pickBreaks) {
        MissionBreaksDialog(
            minutes = breakMinutes,
            onDismiss = { pickBreaks = false },
            onPick = {
                breakMinutes = it
                pickBreaks = false
            },
        )
    }
    dateField?.let { field ->
        MissionDatePicker(
            date = if (field == 0) start else end,
            onPick = { date ->
                if (field == 0) {
                    val span = ChronoUnit.DAYS.between(LocalDate.parse(start), LocalDate.parse(end)).coerceAtLeast(0)
                    start = date
                    end = LocalDate.parse(date).plusDays(span).toString()
                } else {
                    end = date
                }
                dateField = null
            },
            onDismiss = { dateField = null },
        )
    }
}

private const val MAX_ADVENTURE_DAYS = 366

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MissionDatePicker(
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
internal fun MissionDayDetailsEditor(
    day: MissionPlanDay,
    routeDay: MissionPlanDayUi?,
    inheritedLocation: WeatherForecastLocation?,
    onDismiss: () -> Unit,
    /** Applied to the saved day, so fields this editor does not show keep their saved values. */
    onSave: ((MissionPlanDay) -> MissionPlanDayUpdate) -> Unit,
) {
    var name by remember(day.id) { mutableStateOf(day.name.orEmpty()) }
    var overnight by remember(day.id) { mutableStateOf(day.overnight.orEmpty()) }
    var notes by remember(day.id) { mutableStateOf(day.notes.orEmpty()) }
    var range by remember(day.id) { mutableStateOf(false) }
    var reviewedStop by remember(day.id) { mutableStateOf(false) }
    var startKm by remember(day.id) { mutableStateOf(day.startDistanceMeters.toMissionPlanKilometers()) }
    var endKm by remember(day.id) { mutableStateOf(day.endDistanceMeters?.toMissionPlanKilometers().orEmpty()) }
    var customLocation by remember(day.id) { mutableStateOf(day.weatherLocation != null) }
    var latitude by remember(day.id) {
        mutableStateOf(
            day.weatherLocation
                ?.latitude
                ?.toString()
                .orEmpty(),
        )
    }
    var longitude by remember(day.id) {
        mutableStateOf(
            day.weatherLocation
                ?.longitude
                ?.toString()
                .orEmpty(),
        )
    }
    var error by remember { mutableStateOf<Int?>(null) }
    val weatherLabel = stringResource(R.string.adventure_weather_stay)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mission_plan_edit_day_value, day.dayNumber)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text(stringResource(R.string.mission_plan_day_name_optional)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    overnight,
                    { overnight = it },
                    label = { Text(stringResource(R.string.adventure_place_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    notes,
                    { notes = it },
                    label = { Text(stringResource(R.string.mission_plan_notes_optional)) },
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
                        inheritedLocation?.label ?: stringResource(R.string.adventure_rest_weather_location),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = customLocation, onCheckedChange = { customLocation = it })
                        Text(stringResource(R.string.adventure_custom_weather_location))
                    }
                    if (customLocation) {
                        OutlinedTextField(
                            latitude,
                            { latitude = it },
                            label = { Text(stringResource(R.string.adventure_latitude)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            longitude,
                            { longitude = it },
                            label = { Text(stringResource(R.string.adventure_longitude)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else if (routeDay != null && day.stageGroupId == null) {
                    TextButton(onClick = { range = !range }) { Text(stringResource(R.string.adventure_gpx_segment)) }
                    if (range) {
                        OutlinedTextField(
                            startKm,
                            { startKm = it },
                            label = { Text(stringResource(R.string.mission_plan_start_km)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            endKm,
                            { endKm = it },
                            label = { Text(stringResource(R.string.mission_plan_end_km_optional)) },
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
                        startKm
                            .replace(
                                ',',
                                '.',
                            ).toDoubleOrNull()
                            ?.times(1_000.0)
                    } else {
                        day.startDistanceMeters
                    }
                val end =
                    if (range) {
                        endKm
                            .takeIf(String::isNotBlank)
                            ?.replace(',', '.')
                            ?.toDoubleOrNull()
                            ?.times(1_000.0)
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
                                        endKm.isNotBlank() &&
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
                            ) -> R.string.adventure_segment_invalid
                        day.isRestDay && customLocation && location == null -> R.string.adventure_coordinates_invalid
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
