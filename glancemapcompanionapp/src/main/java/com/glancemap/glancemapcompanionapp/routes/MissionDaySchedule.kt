@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneClockFormat
import com.glancemap.trailcore.profile.TrailWindow
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * The day's timing and numbers in one block at the top of its sheet: the start and breaks (each tappable), the
 * arrival that follows from the walking estimate, then distance, up and down, and walking time. The start is
 * also what the Hike panel opens the day with.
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
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MissionTimingRow(day.plannedStartTime, breaks, arrival, { pickStart = true }, { pickBreaks = true })
            MissionDayNumbersRow(briefing)
        }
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

/** Start time + breaks → arrival, with the start and the breaks each opening their editor. */
@Composable
private fun MissionTimingRow(
    startTime: String?,
    breaks: Int,
    arrival: String?,
    onPickStart: () -> Unit,
    onPickBreaks: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MissionScheduleChip(
            startTime?.let(PhoneClockFormat::displayLocalTime) ?: stringResource(R.string.day_schedule_set),
            stringResource(R.string.day_schedule_start),
            Modifier.testTag("day-schedule-start"),
            onPickStart,
        )
        Text("+", style = MaterialTheme.typography.labelMedium)
        MissionScheduleChip(
            if (breaks <= 0) {
                stringResource(R.string.day_schedule_no_breaks_chip)
            } else {
                stringResource(R.string.day_schedule_breaks_value, breaks.toBreakText())
            },
            stringResource(R.string.day_schedule_breaks),
            Modifier.testTag("day-schedule-breaks"),
            onPickBreaks,
        )
        Text(
            arrival?.let { "→ ≈ ${PhoneClockFormat.displayLocalTime(it)}" } ?: "→ —",
            Modifier.weight(1f).testTag("day-schedule-arrive"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/** Distance, up and down, and walking time on one line under the timing. */
@Composable
private fun MissionDayNumbersRow(briefing: TrailWindow) {
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(briefing.distanceMeters.toMissionPlanDistance(), style = MaterialTheme.typography.bodyMedium)
        Text(
            "↑${briefing.ascentMeters.roundToInt()} ↓${briefing.descentMeters.roundToInt()} m",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(
                R.string.day_schedule_walking_value,
                briefing.estimatedDurationSeconds.toMissionPlanDuration(),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** A small tappable value (start time, breaks) with its name read out for screen readers. */
@Composable
private fun MissionScheduleChip(
    value: String,
    name: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = "$name: $value" },
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            value,
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
