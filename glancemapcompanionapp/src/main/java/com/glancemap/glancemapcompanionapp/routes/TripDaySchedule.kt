package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.trailcore.profile.TrailWindow
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * The day's timing and numbers at the top of its sheet, as two plain rows: start, breaks and arrival, then
 * distance, up and down, and walking time. The start and breaks are underlined and open their editor; the
 * start is also what the Hike panel opens the day with.
 */
@Composable
internal fun TripDaySchedule(
    day: TripPlanDay,
    routeDay: TripPlanDayUi,
    onUpdate: ((TripPlanDay) -> TripPlanDayUpdate) -> Unit,
) {
    var pickStart by remember(day.id) { mutableStateOf(false) }
    var pickBreaks by remember(day.id) { mutableStateOf(false) }
    val breaks = day.breakMinutes ?: 0
    val briefing = routeDay.briefing
    val arrival = day.plannedStartTime?.tripArrivalTime(briefing.estimatedDurationSeconds, breaks)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row {
            TripScheduleCell(
                stringResource(R.string.day_schedule_start),
                day.plannedStartTime?.let(PhoneClockFormat::displayLocalTime)
                    ?: stringResource(R.string.day_schedule_set),
                Modifier.testTag("day-schedule-start"),
            ) { pickStart = true }
            TripScheduleCell(
                stringResource(R.string.day_schedule_breaks),
                breaks.toBreakText(),
                Modifier.testTag("day-schedule-breaks"),
            ) { pickBreaks = true }
            TripScheduleCell(
                stringResource(R.string.day_schedule_arrive),
                arrival?.let { "≈ ${PhoneClockFormat.displayLocalTime(it)}" } ?: "—",
                Modifier.testTag("day-schedule-arrive"),
            )
        }
        TripDayNumbers(briefing)
    }
    if (pickStart) {
        TripTimeDialog(
            title = stringResource(R.string.day_schedule_start_title, day.dayNumber),
            time = day.plannedStartTime ?: TRIP_DEFAULT_START_TIME,
            onDismiss = { pickStart = false },
            onPick = { time ->
                onUpdate { it.toUpdate().copy(plannedStartTime = time) }
                pickStart = false
            },
        )
    }
    if (pickBreaks) {
        TripBreaksDialog(
            minutes = breaks,
            onDismiss = { pickBreaks = false },
            onPick = { minutes ->
                onUpdate { it.toUpdate().copy(breakMinutes = minutes) }
                pickBreaks = false
            },
        )
    }
}

/** Distance, up and down, and walking time as the second row. */
@Composable
private fun TripDayNumbers(briefing: TrailWindow) {
    Row {
        TripScheduleCell(stringResource(R.string.recap_distance), briefing.distanceMeters.toTripPlanDistance())
        TripScheduleCell(
            stringResource(R.string.day_sheet_up_down),
            "↑${briefing.ascentMeters.roundToInt()} ↓${briefing.descentMeters.roundToInt()}",
        )
        TripScheduleCell(
            stringResource(R.string.recap_walking),
            briefing.estimatedDurationSeconds.toTripPlanDuration(),
        )
    }
}

/** One label and value, a third of the row wide; with [onClick] the value is underlined and opens its editor. */
@Composable
internal fun RowScope.TripScheduleCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val tappable =
        onClick?.let {
            Modifier
                .clickable(onClickLabel = label, onClick = it)
                .semantics { contentDescription = "$label: $value" }
        } ?: Modifier
    Column(modifier.weight(1f).then(tappable)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textDecoration = if (onClick != null) TextDecoration.Underline else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Picks a local time of day, returned as `HH:mm`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripTimeDialog(
    title: String,
    time: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val initial = runCatching { LocalTime.parse(time) }.getOrDefault(LocalTime.parse(TRIP_DEFAULT_START_TIME))
    val picker =
        rememberTimePickerState(
            initial.hour,
            initial.minute,
            is24Hour = PhoneClockFormat.is24Hour,
        )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(picker, Modifier.testTag("trip-time-input")) },
        confirmButton = {
            TextButton(
                onClick = { onPick(LocalTime.of(picker.hour, picker.minute).format(TRIP_TIME_FORMAT)) },
            ) { Text(stringResource(R.string.common_action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

@Composable
internal fun TripBreaksDialog(
    minutes: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.day_schedule_breaks_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.day_schedule_breaks_message), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BREAK_CHOICES_MINUTES.forEach { choice ->
                        FilterChip(
                            selected = minutes == choice,
                            onClick = { onPick(choice) },
                            label = { Text(choice.toBreakText()) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

@Composable
internal fun Int.toBreakText(): String =
    when {
        this <= 0 -> stringResource(R.string.day_schedule_no_breaks)
        this < MINUTES_PER_HOUR -> stringResource(R.string.day_schedule_minutes, this)
        this % MINUTES_PER_HOUR == 0 -> stringResource(R.string.day_schedule_hours, this / MINUTES_PER_HOUR)
        else ->
            stringResource(R.string.day_schedule_hours_minutes, this / MINUTES_PER_HOUR, this % MINUTES_PER_HOUR)
    }

private val TRIP_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
private val BREAK_CHOICES_MINUTES = listOf(0, 15, 30, 45, 60, 90, 120, 180)
private const val MINUTES_PER_HOUR = 60
