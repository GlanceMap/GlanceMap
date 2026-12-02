@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

/**
 * The adventure's totals as two plain rows, like the day sheet: the walk on the first, food, meals to pack and
 * nights to book on the second. Food opens how the energy splits into hiking and resting; meals to pack shows
 * the meal split. What is still missing is one amber line underneath, gone once everything is planned.
 */
@Composable
internal fun MissionAdventureSummary(totals: MissionAdventureTotals) {
    var mealsOpen by rememberSaveable { mutableStateOf(false) }
    var foodInfoOpen by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row {
            MissionScheduleCell(stringResource(R.string.recap_distance), totals.distanceMeters.toMissionPlanDistance())
            MissionScheduleCell(
                stringResource(R.string.day_sheet_up_down),
                "↑${totals.ascentMeters.roundToInt()} ↓${totals.descentMeters.roundToInt()}",
            )
            MissionScheduleCell(stringResource(R.string.recap_walking), totals.walkingSeconds.toMissionPlanDuration())
        }
        Row {
            MissionScheduleCell(
                stringResource(R.string.recap_food_per_hiker),
                totals.foodKcal.kcalOrDash(),
                Modifier.testTag("adventure-food"),
            ) { foodInfoOpen = true }
            MissionScheduleCell(
                stringResource(R.string.recap_meals_to_pack),
                totals.packedMeals.toString(),
                Modifier.testTag("adventure-meals"),
            ) { mealsOpen = !mealsOpen }
            MissionScheduleCell(stringResource(R.string.recap_nights_to_book), totals.unbookedNights.toString())
        }
        if (mealsOpen) {
            Text(
                stringResource(
                    R.string.recap_meal_breakdown,
                    totals.breakfasts,
                    totals.lunches,
                    totals.dinners,
                    totals.providedMeals,
                ),
                Modifier.testTag("adventure-meal-breakdown"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MissionAdventureOutstanding(totals)
    }
    if (foodInfoOpen) {
        MissionTripEnergyDialog(totals) { foodInfoOpen = false }
    }
}

/** The trip's food energy per hiker split into hiking and resting, and how both are estimated. */
@Composable
private fun MissionTripEnergyDialog(
    totals: MissionAdventureTotals,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.recap_food_info_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        R.string.day_sheet_energy_split,
                        totals.activityKcal.toKcalText(),
                        (totals.foodKcal - totals.activityKcal).coerceAtLeast(0.0).toKcalText(),
                    ),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(stringResource(R.string.day_sheet_energy_info))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_ok)) }
        },
    )
}

/** "8 routes missing · 32 meals or nights to plan", in amber; nothing once the plan is complete. */
@Composable
private fun MissionAdventureOutstanding(totals: MissionAdventureTotals) {
    val parts =
        listOfNotNull(
            totals.missingRoutes.takeIf { it > 0 }?.let {
                pluralStringResource(R.plurals.adventure_routes_missing, it, it)
            },
            totals.unplannedItems.takeIf { it > 0 }?.let {
                pluralStringResource(R.plurals.adventure_items_to_plan, it, it)
            },
        )
    if (parts.isEmpty()) return
    Surface(
        Modifier.fillMaxWidth().testTag("adventure-outstanding"),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Warning, null, Modifier.size(16.dp))
            Text(
                parts.joinToString(" · "),
                Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
