package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

/**
 * The adventure's totals under its title: the walk as one small line, then a row of chips. Plan on map comes
 * first, then what is still to plan (it opens the first day with something missing), the food per hiker (how
 * it splits into hiking and resting) and the meals to pack (their split). A chip with nothing to count is left out.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MissionAdventureSummary(
    totals: MissionAdventureTotals,
    onPlanOnMap: (() -> Unit)?,
    onOpenToPlan: (() -> Unit)?,
) {
    var mealsOpen by rememberSaveable { mutableStateOf(false) }
    var foodInfoOpen by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            missionStatsLine(totals.distanceMeters, totals.ascentMeters, totals.descentMeters, totals.walkingSeconds),
            Modifier.testTag("adventure-stats"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            onPlanOnMap?.let { plan ->
                SummaryChip(stringResource(R.string.recap_plan_on_map), Icons.Default.Map, onClick = plan)
            }
            MissionAdventureOutstanding(totals) { onOpenToPlan?.invoke() }
            totals.foodKcal.takeIf { it > 0.0 }?.let { kcal ->
                SummaryChip(
                    stringResource(R.string.recap_kcal_per_hiker, kcal.toKcalText()),
                    Icons.Default.Restaurant,
                    Modifier.testTag("adventure-food"),
                ) { foodInfoOpen = true }
            }
            totals.packedMeals.takeIf { it > 0 }?.let { meals ->
                SummaryChip(
                    pluralStringResource(R.plurals.recap_meals_to_pack_count, meals, meals),
                    Icons.Default.Backpack,
                    Modifier.testTag("adventure-meals"),
                ) { mealsOpen = !mealsOpen }
            }
        }
        if (mealsOpen && totals.packedMeals > 0) {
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
    }
    if (foodInfoOpen) {
        MissionTripEnergyDialog(totals) { foodInfoOpen = false }
    }
}

/** "42.1 km · ↑2310 ↓2280 m · 13 h 20", the same numbers as a day row's. */
internal fun missionStatsLine(
    distanceMeters: Double,
    ascentMeters: Double,
    descentMeters: Double,
    walkingSeconds: Double,
): String =
    "${distanceMeters.toMissionPlanDistance()} · ↑${ascentMeters.roundToInt()} ↓${descentMeters.roundToInt()} m · " +
        walkingSeconds.toMissionPlanDuration()

@Composable
private fun SummaryChip(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        modifier = modifier,
        leadingIcon = { Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
    )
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

/**
 * "⚠ 1 route missing · 4 meals · 2 nights to plan · 1 night to book ›" in amber; nothing once the plan is
 * complete.
 */
@Composable
private fun MissionAdventureOutstanding(
    totals: MissionAdventureTotals,
    onOpen: () -> Unit,
) {
    val toPlan =
        listOfNotNull(
            totals.unplannedMeals.takeIf { it > 0 }?.let {
                pluralStringResource(R.plurals.recap_meal_count, it, it)
            },
            totals.unplannedNights.takeIf { it > 0 }?.let {
                pluralStringResource(R.plurals.recap_night_count, it, it)
            },
        ).takeIf { it.isNotEmpty() }?.let { stringResource(R.string.recap_to_plan, it.joinToString(" · ")) }
    val parts =
        listOfNotNull(
            totals.missingRoutes.takeIf { it > 0 }?.let {
                pluralStringResource(R.plurals.adventure_routes_missing, it, it)
            },
            toPlan,
            totals.unbookedNights.takeIf { it > 0 }?.let {
                pluralStringResource(R.plurals.recap_nights_to_book_count, it, it)
            },
        )
    if (parts.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    AssistChip(
        onClick = onOpen,
        label = { Text(parts.joinToString(" · ")) },
        modifier = Modifier.testTag("adventure-outstanding"),
        leadingIcon = { Icon(Icons.Default.Warning, null, Modifier.size(AssistChipDefaults.IconSize)) },
        trailingIcon = {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(AssistChipDefaults.IconSize))
        },
        colors =
            AssistChipDefaults.assistChipColors(
                containerColor = colors.tertiaryContainer,
                labelColor = colors.onTertiaryContainer,
                leadingIconContentColor = colors.onTertiaryContainer,
                trailingIconContentColor = colors.onTertiaryContainer,
            ),
        border = null,
    )
}
