package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

/**
 * The trip's header under its title, laid out the same whatever is filled in: the walk as one line, a full-width
 * Plan on map, then always three tiles. Meals and Nights are amber while something is left to plan or book and
 * green once done; Food is the energy per hiker. Meals opens the first day with a meal to plan, then the meals to
 * pack; Nights the first day with a night to plan or book; Food how the energy splits.
 */
@Composable
internal fun TripSummary(
    totals: TripTotals,
    targets: TripSummaryTargets,
    onPlanOnMap: (() -> Unit)?,
    onOpenDay: (String) -> Unit,
) {
    var mealsOpen by rememberSaveable { mutableStateOf(false) }
    var nightsOpen by rememberSaveable { mutableStateOf(false) }
    var foodInfoOpen by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            tripStatsLine(totals.distanceMeters, totals.ascentMeters, totals.descentMeters, totals.walkingSeconds),
            Modifier.testTag("trip-stats"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        totals.missingRoutes.takeIf { it > 0 }?.let { missing ->
            Text(
                pluralStringResource(R.plurals.trip_routes_missing, missing, missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        onPlanOnMap?.let { plan ->
            OutlinedButton(onClick = plan, modifier = Modifier.fillMaxWidth().testTag("trip-plan-on-map")) {
                Icon(Icons.Default.Map, contentDescription = null)
                Text(stringResource(R.string.recap_plan_on_map), Modifier.padding(start = 8.dp))
            }
        }
        TripSummaryTiles(
            totals = totals,
            targets = targets,
            onOpenDay = onOpenDay,
            onToggle = { recap ->
                when (recap) {
                    TripSummaryRecap.MEALS -> mealsOpen = !mealsOpen
                    TripSummaryRecap.NIGHTS -> nightsOpen = !nightsOpen
                }
            },
        ) { foodInfoOpen = true }
        TripSummaryRecaps(totals, mealsOpen, nightsOpen)
    }
    if (foodInfoOpen) {
        TripOverviewEnergyDialog(totals) { foodInfoOpen = false }
    }
}

/** The lines a tapped Meals or Nights tile opens under the tiles. */
@Composable
private fun TripSummaryRecaps(
    totals: TripTotals,
    mealsOpen: Boolean,
    nightsOpen: Boolean,
) {
    if (mealsOpen && totals.packedMeals > 0) {
        Text(
            stringResource(
                R.string.recap_meal_breakdown,
                totals.breakfasts,
                totals.lunches,
                totals.dinners,
                totals.providedMeals,
            ),
            Modifier.testTag("trip-meal-breakdown"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (nightsOpen && totals.nightKinds.isNotEmpty()) {
        Text(
            tripNightBreakdown(
                stringResource(R.string.trip_tile_nights),
                totals.nightKinds.map { (kind, count) -> stringResource(kind.labelResource()) to count },
            ),
            Modifier.testTag("trip-night-breakdown"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "Nights · Bivouac 3 · Campsite 1 · Refuge 2", the line under the tiles that matches the meals one. */
internal fun tripNightBreakdown(
    title: String,
    kinds: List<Pair<String, Int>>,
): String = (listOf(title) + kinds.map { (label, count) -> "$label $count" }).joinToString(" · ")

/** "42.1 km · ↑2310 ↓2280 m · 13 h 20", the same numbers as a day row's. */
internal fun tripStatsLine(
    distanceMeters: Double,
    ascentMeters: Double,
    descentMeters: Double,
    walkingSeconds: Double,
): String =
    "${distanceMeters.toTripPlanDistance()} · ↑${ascentMeters.roundToInt()} ↓${descentMeters.roundToInt()} m · " +
        walkingSeconds.toTripPlanDuration()

/** The trip's food energy per hiker split into hiking and resting, and how both are estimated. */
@Composable
private fun TripOverviewEnergyDialog(
    totals: TripTotals,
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
