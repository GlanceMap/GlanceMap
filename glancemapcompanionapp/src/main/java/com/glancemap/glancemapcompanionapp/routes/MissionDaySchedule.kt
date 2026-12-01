@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneClockFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * The day's timing at the top of its sheet: when the hiker leaves, how long they plan to stop, and the arrival
 * that follows from the walking estimate. The start is also what the Hike panel opens the day with.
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
    val arrival = day.plannedStartTime?.missionArrivalTime(routeDay.briefing.estimatedDurationSeconds, breaks)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MissionScheduleTile(
            stringResource(R.string.day_schedule_start),
            day.plannedStartTime?.let(PhoneClockFormat::displayLocalTime) ?: stringResource(R.string.day_schedule_set),
            Modifier.testTag("day-schedule-start"),
        ) { pickStart = true }
        MissionScheduleTile(
            stringResource(R.string.day_schedule_breaks),
            breaks.toBreakText(),
            Modifier.testTag("day-schedule-breaks"),
        ) { pickBreaks = true }
        MissionStatTile(
            stringResource(R.string.day_schedule_arrive),
            arrival?.let { "≈ ${PhoneClockFormat.displayLocalTime(it)}" } ?: "—",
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

/** A tile that looks like the day's other numbers but opens an editor. */
@Composable
private fun RowScope.MissionScheduleTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.weight(1f),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Column(Modifier.padding(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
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
