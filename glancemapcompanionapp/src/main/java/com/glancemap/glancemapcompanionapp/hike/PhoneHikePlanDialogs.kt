package com.glancemap.glancemapcompanionapp.hike

import android.text.format.DateFormat
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val DEFAULT_START: LocalTime = LocalTime.of(8, 0)
private val BREAK_CHOICES = listOf(10, 15, 30, 45, 60)
private val dateTimeLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm")

@Suppress("FunctionNaming")
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        content()
    }
}

/** Departure date and local start time, with an optional explicit time zone tucked away. */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("FunctionNaming", "LongMethod")
@Composable
internal fun PhoneHikeScheduleDialog(
    plan: PhoneHikePlan,
    context: PhoneHikeScheduleContext,
    onSave: (String, String, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val routeZone = context.routeZone
    val durationSeconds = context.durationSeconds
    val arriveFirst = context.arriveFirst
    val today = LocalDate.now()
    val plannedStart =
        LocalDateTime.of(
            plan.date?.takeIf { isDate(it) }?.let(LocalDate::parse) ?: today,
            plan.startTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: DEFAULT_START,
        )
    var arrive by rememberSaveable { mutableStateOf(arriveFirst) }
    val firstShown = if (arriveFirst) phoneHikeArrivalForStart(plannedStart, durationSeconds) else plannedStart
    var date by rememberSaveable { mutableStateOf(firstShown.toLocalDate().toString()) }
    var shown by rememberSaveable { mutableStateOf(firstShown.toLocalTime().format(HIKE_TIME_FORMAT)) }
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    // Bumped by "Now" so the time fields are rebuilt from the new `shown` value.
    var timeReset by rememberSaveable { mutableStateOf(0) }
    val time =
        key(arrive, timeReset) {
            val clock = LocalTime.parse(shown)
            rememberTimePickerState(clock.hour, clock.minute, is24Hour = is24Hour)
        }
    val picked = LocalDateTime.of(LocalDate.parse(date), LocalTime.of(time.hour, time.minute))
    val start = if (arrive) phoneHikeStartForArrival(picked, durationSeconds) else picked
    val switchTo = { toArrive: Boolean ->
        if (toArrive != arrive) {
            val next = if (toArrive) phoneHikeArrivalForStart(start, durationSeconds) else start
            date = next.toLocalDate().toString()
            shown = next.toLocalTime().format(HIKE_TIME_FORMAT)
            arrive = toArrive
        }
    }
    var zone by rememberSaveable { mutableStateOf(plan.zoneId.orEmpty()) }
    var zoneOpen by rememberSaveable { mutableStateOf(plan.zoneId != null) }
    var pickingDate by remember { mutableStateOf(false) }
    val validZone = zone.isBlank() || runCatching { ZoneId.of(zone) }.isSuccess
    val startNow = {
        val now = LocalDateTime.now()
        date = now.toLocalDate().toString()
        shown = now.toLocalTime().format(HIKE_TIME_FORMAT)
        timeReset++
        arrive = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DepartureTitle(LocalDate.parse(date), today) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeChips(arrive, switchTo)
                DateChips(date, today, onDate = { date = it }, onNow = startNow, onPickDate = { pickingDate = true })
                TimeInput(time, Modifier.testTag("hike-departure-time"))
                OtherTime(arrive, picked, if (arrive) start else phoneHikeArrivalForStart(start, durationSeconds))
                TextButton(onClick = { zoneOpen = !zoneOpen }) { Text(stringResource(R.string.hike_time_zone)) }
                if (zoneOpen) {
                    OutlinedTextField(
                        zone,
                        { zone = it },
                        label = { Text(stringResource(R.string.hike_time_zone)) },
                        placeholder = { Text(routeZone ?: stringResource(R.string.hike_zone_auto)) },
                        isError = !validZone,
                        singleLine = true,
                    )
                    Text(stringResource(R.string.hike_zone_help), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val clock = start.toLocalTime().format(HIKE_TIME_FORMAT)
                onSave(start.toLocalDate().toString(), clock, zone.takeIf { it.isNotBlank() })
                onDismiss()
            }, enabled = validZone) { Text(stringResource(R.string.common_action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
    if (pickingDate) {
        HikeDatePicker(date, onPick = { date = it }) { pickingDate = false }
    }
}

/** Route time zone and walking time the schedule dialog needs, and which time the user opened. */
internal data class PhoneHikeScheduleContext(
    val routeZone: String?,
    val durationSeconds: Double,
    val arriveFirst: Boolean,
)

/** "Departure" with the picked day beside it, so the date chips can stay short enough for one row. */
@Suppress("FunctionNaming")
@Composable
private fun DepartureTitle(
    date: LocalDate,
    today: LocalDate,
) {
    val skeleton = if (date.year == today.year) "EEEdMMM" else "EEEdMMMy"
    val pattern = DateFormat.getBestDateTimePattern(LocalLocale.current.platformLocale, skeleton)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.hike_departure), Modifier.weight(1f))
        Text(
            date.format(DateTimeFormatter.ofPattern(pattern)),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("hike-departure-day"),
        )
    }
}

/** Now, Today, Tomorrow and a calendar chip for any other day, sized to fit one row. */
@Suppress("FunctionNaming")
@Composable
private fun DateChips(
    date: String,
    today: LocalDate,
    onDate: (String) -> Unit,
    onNow: () -> Unit,
    onPickDate: () -> Unit,
) {
    val tomorrow = today.plusDays(1).toString()
    ChipRow {
        AssistChip(
            onClick = onNow,
            label = { Text(stringResource(R.string.hike_now)) },
            modifier = Modifier.testTag("hike-departure-now"),
        )
        FilterChip(
            selected = date == today.toString(),
            onClick = { onDate(today.toString()) },
            label = { Text(stringResource(R.string.hike_today)) },
        )
        FilterChip(
            selected = date == tomorrow,
            onClick = { onDate(tomorrow) },
            label = { Text(stringResource(R.string.hike_tomorrow)) },
        )
        FilterChip(
            selected = date != today.toString() && date != tomorrow,
            onClick = onPickDate,
            label = {
                Icon(
                    Icons.Default.CalendarMonth,
                    stringResource(R.string.hike_pick_date),
                    Modifier.size(18.dp),
                )
            },
            modifier = Modifier.testTag("hike-departure-date"),
        )
    }
}

@Suppress("FunctionNaming")
@Composable
private fun ModeChips(
    arrive: Boolean,
    onArrive: (Boolean) -> Unit,
) {
    ChipRow {
        FilterChip(
            selected = !arrive,
            onClick = { onArrive(false) },
            label = { Text(stringResource(R.string.hike_mode_start)) },
            modifier = Modifier.testTag("hike-mode-start"),
        )
        FilterChip(
            selected = arrive,
            onClick = { onArrive(true) },
            label = { Text(stringResource(R.string.hike_mode_arrive)) },
            modifier = Modifier.testTag("hike-mode-arrive"),
        )
    }
}

/** The time that follows from the picked one: the start for "Arrive by", the arrival for "Start at". */
@Suppress("FunctionNaming")
@Composable
private fun OtherTime(
    arrive: Boolean,
    picked: LocalDateTime,
    other: LocalDateTime,
) {
    Text(
        stringResource(
            if (arrive) R.string.hike_start_computed else R.string.hike_arrive_computed,
            other.format(if (other.toLocalDate() == picked.toLocalDate()) HIKE_TIME_FORMAT else dateTimeLabel),
        ),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("hike-schedule-other-time"),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("FunctionNaming")
@Composable
private fun HikeDatePicker(
    date: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val picker =
        rememberDatePickerState(
            initialSelectedDateMillis =
                LocalDate
                    .parse(date)
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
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
                onDismiss()
            }) { Text(stringResource(R.string.common_action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    ) { DatePicker(picker) }
}

private fun isDate(value: String): Boolean = runCatching { LocalDate.parse(value) }.isSuccess

/** Name and planned stop for a checkpoint or a break, with one-tap stop durations. */
@Suppress("FunctionNaming")
@Composable
internal fun PhoneHikeCheckpointDialog(
    draft: PhoneHikeCheckpointDraft,
    onSave: (String, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(draft.placeId) { mutableStateOf(draft.name) }
    var stop by rememberSaveable(draft.placeId, draft.checkpointId) { mutableStateOf(draft.stopMinutes.toString()) }
    val stopValue = stop.toIntOrNull()
    val title =
        when {
            draft.checkpointId != null -> R.string.hike_edit_checkpoint
            draft.isBreak -> R.string.hike_add_break
            else -> R.string.hike_add_checkpoint
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text(stringResource(R.string.hike_checkpoint_name)) },
                    singleLine = true,
                )
                ChipRow {
                    BREAK_CHOICES.forEach { minutes ->
                        FilterChip(
                            selected = stopValue == minutes,
                            onClick = { stop = minutes.toString() },
                            label = { Text(stringResource(R.string.hike_duration_min, minutes)) },
                        )
                    }
                }
                OutlinedTextField(
                    stop,
                    { stop = it },
                    label = { Text(stringResource(R.string.hike_stop_duration)) },
                    singleLine = true,
                )
                Text(stringResource(R.string.hike_checkpoint_route_time), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, stopValue ?: 0) },
                enabled = stopValue != null && stopValue in 0..1_440,
            ) { Text(stringResource(R.string.common_action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}
