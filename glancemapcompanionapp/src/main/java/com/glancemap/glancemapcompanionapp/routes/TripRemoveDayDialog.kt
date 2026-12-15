package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Long-press on a day chip: remove the day, and say where a linked stage's kilometres go. */
@Composable
internal fun TripRemoveDayDialog(
    stage: TripOverviewStage,
    stages: List<TripOverviewStage>,
    options: List<TripDayRemoval>,
    onRemove: (TripDayRemoval) -> Unit,
    onDismiss: () -> Unit,
) {
    val hikes = stages.filterNot { it.day.isRestDay }
    val index = hikes.indexOfFirst { it.day.id == stage.day.id }
    val previous = hikes.getOrNull(index - 1)?.day?.dayNumber
    val next = hikes.getOrNull(index + 1)?.day?.dayNumber
    val distance = stage.stretchMeters().toTripPlanDistance()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_remove_day_title, stage.day.dayNumber)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.trip_remove_day_shorter))
                options.forEach { mode ->
                    val label =
                        when (mode) {
                            TripDayRemoval.TO_PREVIOUS ->
                                stringResource(R.string.trip_remove_day_give, distance, previous ?: 0)
                            TripDayRemoval.TO_NEXT ->
                                stringResource(R.string.trip_remove_day_give, distance, next ?: 0)
                            TripDayRemoval.SPLIT ->
                                stringResource(R.string.trip_remove_day_split, previous ?: 0, next ?: 0)
                            TripDayRemoval.SHORTEN -> stringResource(R.string.trip_remove_day_shorten)
                            TripDayRemoval.PLAIN -> stringResource(R.string.trip_plan_remove)
                        }
                    OutlinedButton(
                        onClick = { onRemove(mode) },
                        modifier = Modifier.fillMaxWidth().testTag("trip-remove-day-${mode.name.lowercase()}"),
                    ) { Text(label) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}

/** The GPX stretch a stage covers, from its route briefing or its saved boundaries. */
private fun TripOverviewStage.stretchMeters(): Double =
    ui?.briefing?.distanceMeters
        ?: day.endDistanceMeters?.let { it - day.startDistanceMeters }
        ?: 0.0

/** The day to select once [stage] is gone: the next one, or the one before at the end of the trip. */
internal fun List<TripOverviewStage>.neighbourOf(stage: TripOverviewStage): TripOverviewStage? {
    val index = indexOfFirst { it.day.id == stage.day.id }
    return getOrNull(index + 1) ?: getOrNull(index - 1)
}
