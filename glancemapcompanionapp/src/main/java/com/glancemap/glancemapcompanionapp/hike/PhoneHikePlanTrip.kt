package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.TripStageSplit
import com.glancemap.glancemapcompanionapp.routes.TripStageSplitPicker
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.ceil

/** What the Plan as a trip dialog asks for; the GPX is split across [days] hiking days from [startDate]. */
internal data class PhoneHikeTripRequest(
    val name: String,
    val days: Int,
    val startDate: LocalDate,
    val stageSplit: TripStageSplit = TripStageSplit.WALKING_TIME,
)

/** The route numbers the dialog uses for its first day count and its per-day estimate. */
internal data class PhoneHikeTripRoute(
    val title: String,
    val distanceMeters: Double,
    val walkingSeconds: Double,
    val startDate: LocalDate,
    val metric: Boolean,
)

/** Most hiking days the dialog offers; longer trips can still be built in Trip Plan. */
internal const val PHONE_HIKE_TRIP_MAX_DAYS = 30

/** About this much planned walking per day for the first day count the dialog suggests. */
private const val SUGGESTED_DAY_SECONDS = 7.0 * 3_600.0

/** Days of about seven hours each, at least one and at most [PHONE_HIKE_TRIP_MAX_DAYS]. */
internal fun phoneHikeTripSuggestedDays(walkingSeconds: Double): Int {
    val days = ceil(walkingSeconds / SUGGESTED_DAY_SECONDS).toInt()
    return days.coerceIn(1, PHONE_HIKE_TRIP_MAX_DAYS)
}

/**
 * At the top of a trip day's activity, one slim line: back to the Trip tab with all its days (which reopens it
 * even after the hiker closed it), then which day this is and its date, as the Trip tab names it.
 */
@Composable
internal fun PhoneHikeTripDayLine(
    dayTitle: String?,
    onOverview: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clickable(onClick = onOverview)
            .testTag("hike-trip-back"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            null,
            Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.hike_trip_all_days),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        dayTitle?.let {
            Text(
                "· $it",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** At the bottom of a trip day's activity: all days, and Done (or back to not done). */
@Composable
internal fun PhoneHikeTripDayBar(
    onOverview: () -> Unit,
    done: PhoneHikeTripDayDone?,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onOverview, modifier = Modifier.weight(1f).testTag("hike-trip-overview")) {
            Icon(Icons.Default.CalendarMonth, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.hike_trip_all_days), maxLines = 1)
        }
        done?.let {
            val label = if (it.completed) R.string.day_done_reopen else R.string.trip_tab_done
            val modifier = Modifier.weight(1f).testTag("hike-trip-day-done")
            if (it.completed) {
                OutlinedButton(onClick = it.onToggle, modifier = modifier) { Text(stringResource(label), maxLines = 1) }
            } else {
                Button(onClick = it.onToggle, modifier = modifier) {
                    Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(label), maxLines = 1)
                }
            }
        }
    }
}

/** A small chip at the bottom of a GPX activity that opens the Plan as a trip dialog. */
@Composable
internal fun PhoneHikePlanTripChip(
    route: PhoneHikeTripRoute,
    onCreate: ((PhoneHikeTripRequest) -> Unit)?,
) {
    if (onCreate == null) return
    var open by rememberSaveable { mutableStateOf(false) }
    AssistChip(
        onClick = { open = true },
        label = { Text(stringResource(R.string.hike_plan_trip)) },
        leadingIcon = { Icon(Icons.Default.EditCalendar, null, Modifier.size(18.dp)) },
        modifier = Modifier.testTag("hike-plan-trip"),
    )
    if (open) {
        PhoneHikePlanTripDialog(route, onDismiss = { open = false }) {
            open = false
            onCreate(it)
        }
    }
}

@Composable
private fun PhoneHikePlanTripDialog(
    route: PhoneHikeTripRoute,
    onDismiss: () -> Unit,
    onCreate: (PhoneHikeTripRequest) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(route.title) }
    var days by rememberSaveable { mutableIntStateOf(phoneHikeTripSuggestedDays(route.walkingSeconds)) }
    var startEpochDay by rememberSaveable { mutableStateOf(route.startDate.toEpochDay()) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var stageSplit by rememberSaveable { mutableStateOf(TripStageSplit.WALKING_TIME) }
    val startDate = LocalDate.ofEpochDay(startEpochDay)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hike_plan_trip)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.hike_plan_trip_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hike-plan-trip-name"),
                )
                TripDayCount(days) { days = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.hike_plan_trip_start), Modifier.weight(1f))
                    TextButton(
                        onClick = { pickingDate = true },
                        modifier = Modifier.testTag("hike-plan-trip-date"),
                    ) { Text(startDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))) }
                }
                TripStageSplitPicker(split = stageSplit, onSelect = { stageSplit = it })
                Text(
                    stringResource(
                        R.string.hike_plan_trip_per_day,
                        hikeDistance(route.distanceMeters / days, route.metric),
                        hikeDuration(route.walkingSeconds / days),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(PhoneHikeTripRequest(name.trim(), days, startDate, stageSplit)) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("hike-plan-trip-create"),
            ) { Text(stringResource(R.string.hike_plan_trip_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
    if (pickingDate) {
        TripStartDatePicker(
            startDate,
            onDismiss = { pickingDate = false },
        ) {
            startEpochDay = it.toEpochDay()
            pickingDate = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripStartDatePicker(
    startDate: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val picker =
        rememberDatePickerState(
            initialSelectedDateMillis = startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val picked = picker.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC) }
                if (picked == null) onDismiss() else onPick(picked.toLocalDate())
            }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    ) { DatePicker(picker) }
}

/** Hiking days with − and + between 1 and [PHONE_HIKE_TRIP_MAX_DAYS]. */
@Composable
private fun TripDayCount(
    days: Int,
    onDays: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.hike_plan_trip_days), Modifier.weight(1f))
        IconButton(onClick = { onDays(days - 1) }, enabled = days > 1) {
            Icon(Icons.Default.Remove, stringResource(R.string.hike_plan_trip_fewer_days))
        }
        Text(
            "$days",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag("hike-plan-trip-days"),
        )
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = { onDays(days + 1) }, enabled = days < PHONE_HIKE_TRIP_MAX_DAYS) {
            Icon(Icons.Default.Add, stringResource(R.string.hike_plan_trip_more_days))
        }
    }
}
