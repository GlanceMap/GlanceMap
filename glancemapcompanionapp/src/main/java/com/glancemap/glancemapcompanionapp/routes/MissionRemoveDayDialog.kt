@file:Suppress("FunctionNaming")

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
internal fun MissionRemoveDayDialog(
    stage: MissionTripStage,
    stages: List<MissionTripStage>,
    options: List<MissionDayRemoval>,
    onRemove: (MissionDayRemoval) -> Unit,
    onDismiss: () -> Unit,
) {
    val hikes = stages.filterNot { it.day.isRestDay }
    val index = hikes.indexOfFirst { it.day.id == stage.day.id }
    val previous = hikes.getOrNull(index - 1)?.day?.dayNumber
    val next = hikes.getOrNull(index + 1)?.day?.dayNumber
    val distance = stage.stretchMeters().toMissionPlanDistance()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mission_remove_day_title, stage.day.dayNumber)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.mission_remove_day_message))
                options.forEach { mode ->
                    val label =
                        when (mode) {
                            MissionDayRemoval.TO_PREVIOUS ->
                                stringResource(R.string.mission_remove_day_give, distance, previous ?: 0)
                            MissionDayRemoval.TO_NEXT ->
                                stringResource(R.string.mission_remove_day_give, distance, next ?: 0)
                            MissionDayRemoval.SPLIT ->
                                stringResource(R.string.mission_remove_day_split, previous ?: 0, next ?: 0)
                            MissionDayRemoval.SHORTEN -> stringResource(R.string.mission_remove_day_shorten)
                            MissionDayRemoval.PLAIN -> stringResource(R.string.mission_plan_remove)
                        }
                    OutlinedButton(
                        onClick = { onRemove(mode) },
                        modifier = Modifier.fillMaxWidth().testTag("mission-remove-day-${mode.name.lowercase()}"),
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
private fun MissionTripStage.stretchMeters(): Double =
    ui?.briefing?.distanceMeters
        ?: day.endDistanceMeters?.let { it - day.startDistanceMeters }
        ?: 0.0

/** The day to select once [stage] is gone: the next one, or the one before at the end of the trip. */
internal fun List<MissionTripStage>.neighbourOf(stage: MissionTripStage): MissionTripStage? {
    val index = indexOfFirst { it.day.id == stage.day.id }
    return getOrNull(index + 1) ?: getOrNull(index - 1)
}
