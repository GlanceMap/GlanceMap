package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTimeSpan
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTimeSpanLabels
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * The day's timing and numbers at the top of its sheet: start, walking time with breaks, and arrival as one span
 * like the Activity's, the breaks as a chip beside it, then distance, up and down on one small line. The start and
 * the breaks open their editor; the start is also what the Hike panel opens the day with.
 */
@Composable
internal fun MissionDaySchedule(
    day: MissionPlanDay,
    routeDay: MissionPlanDayUi,
    onUpdate: ((MissionPlanDay) -> MissionPlanDayUpdate) -> Unit,
) {
    var pickStart by remember(day.id) { mutableStateOf(false) }
    var pickBreaks by remember(day.id) { mutableStateOf(false) }
    val breaks = day.breakMinutes ?: 0
    val briefing = routeDay.briefing
    val arrival = day.plannedStartTime?.missionArrivalTime(briefing.estimatedDurationSeconds, breaks)
    val withBreaksSeconds = briefing.estimatedDurationSeconds + breaks * SECONDS_PER_MINUTE
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PhoneHikeTimeSpan(
                PhoneHikeTimeSpanLabels(
                    departure =
                        day.plannedStartTime?.let(PhoneClockFormat::displayLocalTime)
                            ?: stringResource(R.string.day_schedule_set),
                    duration = withBreaksSeconds.toMissionPlanDuration(),
                    finish = arrival?.let { "≈ ${PhoneClockFormat.displayLocalTime(it)}" } ?: "—",
                ),
                onDeparture = { pickStart = true },
                onArrival = null,
            )
            Spacer(Modifier.weight(1f))
            BreaksChip(breaks) { pickBreaks = true }
        }
        Text(
            "${briefing.distanceMeters.toMissionPlanDistance()} · " +
                "↑${briefing.ascentMeters.roundToInt()} ↓${briefing.descentMeters.roundToInt()} m",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("day-schedule-numbers"),
        )
    }
    if (pickStart) {
        MissionTimeDialog(
            title = stringResource(R.string.day_schedule_start_title, day.dayNumber),
            time = day.plannedStartTime ?: MISSION_DEFAULT_START_TIME,
            onDismiss = { pickStart = false },
            onPick = { time ->
                onUpdate { it.toUpdate().copy(plannedStartTime = time) }
                pickStart = false
            },
        )
    }
    if (pickBreaks) {
        MissionBreaksDialog(
            minutes = breaks,
            onDismiss = { pickBreaks = false },
            onPick = { minutes ->
                onUpdate { it.toUpdate().copy(breakMinutes = minutes) }
                pickBreaks = false
            },
        )
    }
}

/** "+ Breaks" while there are none, else their length; opens the breaks editor either way. */
@Composable
private fun BreaksChip(
    minutes: Int,
    onClick: () -> Unit,
) {
    AssistChip(
        onClick = onClick,
        label = {
            Text(
                if (minutes > 0) minutes.toBreakText() else stringResource(R.string.day_schedule_breaks),
                maxLines = 1,
            )
        },
        leadingIcon = {
            Icon(if (minutes > 0) Icons.Default.LocalCafe else Icons.Default.Add, null, Modifier.size(16.dp))
        },
        modifier = Modifier.testTag("day-schedule-breaks"),
    )
}

/** Picks a local time of day, returned as `HH:mm`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MissionTimeDialog(
    title: String,
    time: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val initial = runCatching { LocalTime.parse(time) }.getOrDefault(LocalTime.parse(MISSION_DEFAULT_START_TIME))
    val picker =
        rememberTimePickerState(
            initial.hour,
            initial.minute,
            is24Hour = PhoneClockFormat.is24Hour,
        )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(picker, Modifier.testTag("mission-time-input")) },
        confirmButton = {
            TextButton(
                onClick = { onPick(LocalTime.of(picker.hour, picker.minute).format(MISSION_TIME_FORMAT)) },
            ) { Text(stringResource(R.string.common_action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

@Composable
internal fun MissionBreaksDialog(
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

private val MISSION_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
private val BREAK_CHOICES_MINUTES = listOf(0, 15, 30, 45, 60, 90, 120, 180)
private const val MINUTES_PER_HOUR = 60
private const val SECONDS_PER_MINUTE = 60.0
