package com.glancemap.glancemapcompanionapp.hike

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.phoneChoiceColors
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val BREAK_CHOICES = listOf(10, 15, 30, 45, 60)
private val dateTimeLabel: DateTimeFormatter get() = PhoneClockFormat.withDate("MMM d, ")

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        content()
    }
}

/** Departure date and local start time, with an optional explicit time zone tucked away. */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongMethod")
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
    val savedStart = plan.startTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    // With no time set yet, the dialog opens as if "Now" were tapped: a start now, in Start at mode.
    val plannedStart =
        if (savedStart == null) {
            LocalDateTime.now()
        } else {
            LocalDateTime.of(plan.date?.takeIf { isDate(it) }?.let(LocalDate::parse) ?: today, savedStart)
        }
    val openArrive = arriveFirst && savedStart != null
    var arrive by rememberSaveable { mutableStateOf(openArrive) }
    val firstShown = if (openArrive) phoneHikeArrivalForStart(plannedStart, durationSeconds) else plannedStart
    var date by rememberSaveable { mutableStateOf(firstShown.toLocalDate().toString()) }
    var shown by rememberSaveable { mutableStateOf(firstShown.toLocalTime().format(HIKE_TIME_FORMAT)) }
    val is24Hour = PhoneClockFormat.is24Hour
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
    // No title, since the dialog sets the start or the arrival; the picked day shows in the summary line.
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 24.dp).widthIn(max = 340.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ModeChips(arrive, switchTo)
                DateChips(date, today, onDate = { date = it }, onNow = startNow, onPickDate = { pickingDate = true })
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimeInput(time, Modifier.testTag("hike-departure-time"))
                }
                ScheduleSummary(
                    arrive,
                    picked,
                    if (arrive) start else phoneHikeArrivalForStart(start, durationSeconds),
                    today,
                )
                if (zoneOpen) {
                    OutlinedTextField(
                        zone,
                        { zone = it },
                        label = { Text(stringResource(R.string.hike_time_zone)) },
                        placeholder = { Text(routeZone ?: stringResource(R.string.hike_zone_auto)) },
                        isError = !validZone,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(R.string.hike_zone_help), style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { zoneOpen = !zoneOpen },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        colors =
                            ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                    ) {
                        Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(stringResource(R.string.hike_time_zone_short), Modifier.padding(start = 4.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
                    TextButton(onClick = {
                        val clock = start.toLocalTime().format(HIKE_TIME_FORMAT)
                        onSave(start.toLocalDate().toString(), clock, zone.takeIf { it.isNotBlank() })
                        onDismiss()
                    }, enabled = validZone) { Text(stringResource(R.string.common_action_save)) }
                }
            }
        }
    }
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

/** Now, Today, Tomorrow and a calendar button for any other day, sharing one row. */
@Composable
private fun DateChips(
    date: String,
    today: LocalDate,
    onDate: (String) -> Unit,
    onNow: () -> Unit,
    onPickDate: () -> Unit,
) {
    val tomorrow = today.plusDays(1).toString()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DayChip(false, onNow, Modifier.weight(1f).testTag("hike-departure-now")) {
            Text(stringResource(R.string.hike_now), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DayChip(date == today.toString(), { onDate(today.toString()) }, Modifier.weight(1f)) {
            Text(stringResource(R.string.hike_today), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DayChip(date == tomorrow, { onDate(tomorrow) }, Modifier.weight(1.4f)) {
            Text(stringResource(R.string.hike_tomorrow), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DayChip(
            date != today.toString() && date != tomorrow,
            onPickDate,
            Modifier.width(40.dp).testTag("hike-departure-date"),
        ) {
            Icon(Icons.Default.CalendarMonth, stringResource(R.string.hike_pick_date), Modifier.size(18.dp))
        }
    }
}

/** A compact selectable chip whose label stays centred however wide its slot is. */
@Composable
private fun DayChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = modifier.height(36.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) colors.secondaryContainer else Color.Transparent,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        border = if (selected) null else BorderStroke(1.dp, colors.outline),
    ) {
        Box(contentAlignment = Alignment.Center) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeChips(
    arrive: Boolean,
    onArrive: (Boolean) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = !arrive,
            onClick = { onArrive(false) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            colors = phoneChoiceColors(),
            icon = {},
            modifier = Modifier.testTag("hike-mode-start"),
        ) { Text(stringResource(R.string.hike_mode_start), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        SegmentedButton(
            selected = arrive,
            onClick = { onArrive(true) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            colors = phoneChoiceColors(),
            icon = {},
            modifier = Modifier.testTag("hike-mode-arrive"),
        ) { Text(stringResource(R.string.hike_mode_arrive), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** The picked day, then the time that follows: the start for "Arrive by", the arrival for "Start at". */
@Composable
private fun ScheduleSummary(
    arrive: Boolean,
    picked: LocalDateTime,
    other: LocalDateTime,
    today: LocalDate,
) {
    val skeleton = if (picked.year == today.year) "EEEdMMM" else "EEEdMMMy"
    val pattern = DateFormat.getBestDateTimePattern(LocalLocale.current.platformLocale, skeleton)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Text(
            picked.toLocalDate().format(DateTimeFormatter.ofPattern(pattern)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("hike-departure-day"),
        )
        Text(
            " · " +
                stringResource(
                    if (arrive) R.string.hike_start_computed else R.string.hike_arrive_computed,
                    other.format(
                        if (other.toLocalDate() == picked.toLocalDate()) PhoneClockFormat.time else dateTimeLabel,
                    ),
                ),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("hike-schedule-other-time"),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
