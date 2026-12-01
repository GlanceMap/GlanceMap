@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
 * The adventure's totals in one card: the walk on the first row, what to pack and book on the second. Tapping
 * "meals to pack" shows the meal split, and the (i) on burn explains the estimate. What is still missing is one
 * amber line under the card, gone once everything is planned.
 */
@Composable
internal fun MissionAdventureSummary(totals: MissionAdventureTotals) {
    var mealsOpen by rememberSaveable { mutableStateOf(false) }
    var burnInfoOpen by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MissionAdventureWalkRow(totals) { burnInfoOpen = true }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MissionStatTile(
                        stringResource(R.string.recap_meals_to_pack),
                        totals.packedMeals.toString(),
                        labelIcon = if (mealsOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        onClick = { mealsOpen = !mealsOpen },
                    )
                    MissionStatTile(
                        stringResource(R.string.recap_nights_to_book),
                        totals.unbookedNights.toString(),
                        highlighted = totals.unbookedNights > 0,
                    )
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
                    )
                }
            }
        }
        MissionAdventureOutstanding(totals)
    }
    if (burnInfoOpen) {
        AlertDialog(
            onDismissRequest = { burnInfoOpen = false },
            title = { Text(stringResource(R.string.recap_burn_per_person)) },
            text = { Text(stringResource(R.string.recap_energy_hint)) },
            confirmButton = {
                TextButton(onClick = { burnInfoOpen = false }) { Text(stringResource(R.string.common_action_ok)) }
            },
        )
    }
}

/** Distance, up and down, walking time and burn per hiker; burn's (i) opens how it is estimated. */
@Composable
private fun MissionAdventureWalkRow(
    totals: MissionAdventureTotals,
    onBurnInfo: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MissionStatTile(stringResource(R.string.recap_distance), totals.distanceMeters.toMissionPlanDistance())
        MissionStatTile(
            stringResource(R.string.day_sheet_up_down),
            "↑${totals.ascentMeters.roundToInt()} ↓${totals.descentMeters.roundToInt()} m",
        )
        MissionStatTile(stringResource(R.string.recap_walking), totals.walkingSeconds.toMissionPlanDuration())
        MissionStatTile(
            stringResource(R.string.day_sheet_burn),
            totals.activityKcal.kcalOrDash(),
            labelIcon = Icons.Default.Info,
            onClick = onBurnInfo,
        )
    }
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
