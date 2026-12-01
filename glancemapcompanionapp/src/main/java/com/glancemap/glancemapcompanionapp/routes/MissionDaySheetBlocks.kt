@file:Suppress("FunctionNaming")

package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * One amber block with the day's food need per hiker: the total, then the walk's burn plus resting for the rest
 * of the day. The hiking part is the same Burn the rest of the app shows; (i) explains both parts.
 */
@Composable
internal fun MissionDayEnergyBlock(
    totalKcal: Double?,
    hikingKcal: Double?,
) {
    val total = totalKcal?.takeIf { it > 0.0 } ?: return
    var infoOpen by remember { mutableStateOf(false) }
    Surface(
        onClick = { infoOpen = true },
        modifier = Modifier.fillMaxWidth().testTag("day-sheet-energy"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.day_sheet_energy_total, total.toKcalText()),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(stringResource(R.string.day_sheet_energy_per_person), style = MaterialTheme.typography.labelSmall)
                Icon(Icons.Default.Info, null, Modifier.padding(start = 4.dp).size(14.dp))
            }
            Text(
                hikingKcal?.takeIf { it > 0.0 }?.let { hiking ->
                    stringResource(
                        R.string.day_sheet_energy_split,
                        hiking.toKcalText(),
                        (total - hiking).coerceAtLeast(0.0).toKcalText(),
                    )
                } ?: stringResource(R.string.day_sheet_energy_resting_only),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    if (infoOpen) {
        AlertDialog(
            onDismissRequest = { infoOpen = false },
            title = { Text(stringResource(R.string.day_sheet_energy_info_title)) },
            text = { Text(stringResource(R.string.day_sheet_energy_info)) },
            confirmButton = {
                TextButton(onClick = { infoOpen = false }) { Text(stringResource(R.string.common_action_ok)) }
            },
        )
    }
}

/**
 * Breakfast, lunch and dinner as three tiles. A tap moves a meal to the next choice (Pack, Provided, Not), so
 * every choice stays one tap away; a long-press sets it back to unplanned.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MissionMealTiles(
    day: MissionPlanDay,
    people: Int,
    onUpdate: ((MissionPlanDay) -> MissionPlanDayUpdate) -> Unit,
) {
    val meals = listOf(R.string.adventure_breakfast, R.string.adventure_lunch, R.string.adventure_dinner)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            pluralStringResource(R.plurals.day_sheet_meals, people, people),
            style = MaterialTheme.typography.titleSmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            meals.forEachIndexed { mealIndex, label ->
                val meal = day.meals[mealIndex]
                val planned = meal == MissionMeal.PACK || meal == MissionMeal.PROVIDED
                Surface(
                    Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.small)
                        .combinedClickable(
                            onClick = { onUpdate { it.toUpdate().withMeal(mealIndex, meal.nextMealChoice()) } },
                            onLongClick = { onUpdate { it.toUpdate().withMeal(mealIndex, MissionMeal.UNPLANNED) } },
                        ).testTag("day-sheet-meal-$mealIndex"),
                    shape = MaterialTheme.shapes.small,
                    color =
                        when {
                            meal == MissionMeal.UNPLANNED -> MaterialTheme.colorScheme.surfaceContainerHigh
                            planned -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        },
                ) {
                    Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        Text(
                            stringResource(meal.shortLabelResource()),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (meal == MissionMeal.UNPLANNED) FontWeight.Normal else FontWeight.Bold,
                            color =
                                if (meal == MissionMeal.UNPLANNED) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Text(
            stringResource(R.string.day_sheet_meals_tap_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Pack, then Provided, then Not, then back to Pack; an unplanned meal starts at Pack. */
internal fun MissionMeal.nextMealChoice(): MissionMeal =
    when (this) {
        MissionMeal.UNPLANNED, MissionMeal.NOT_NEEDED -> MissionMeal.PACK
        MissionMeal.PACK -> MissionMeal.PROVIDED
        MissionMeal.PROVIDED -> MissionMeal.NOT_NEEDED
    }

/**
 * The night after this day as one row: where, the place's name and the booking. Tapping it opens the choices in
 * place; a night not chosen yet starts open, so the first choice is a single tap.
 */
@Composable
internal fun MissionNightRow(
    day: MissionPlanDay,
    actions: MissionDaySheetActions,
) {
    val unplanned = day.accommodation == MissionOvernight.UNPLANNED
    var open by remember(day.id) { mutableStateOf(unplanned) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.adventure_overnight), style = MaterialTheme.typography.titleSmall)
        Surface(
            onClick = { open = !open },
            modifier = Modifier.fillMaxWidth().testTag("day-sheet-night"),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Hotel, null, Modifier.size(18.dp))
                Text(
                    day.nightRowSummary(),
                    Modifier.weight(1f).padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (unplanned) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
        }
        if (open) MissionNightChoices(day, actions)
    }
}

@Composable
private fun MissionPlanDay.nightRowSummary(): String =
    if (accommodation == MissionOvernight.UNPLANNED) {
        stringResource(R.string.day_sheet_night_choose)
    } else {
        listOfNotNull(
            stringResource(accommodation.labelResource()),
            overnight?.takeIf(String::isNotBlank),
            booking?.takeIf { accommodation.isBookable() }?.let { stringResource(it.labelResource()) },
        ).joinToString(" · ")
    }

/** The night's choices as before: where, the place's name, and for a refuge, campsite or lodging, the booking. */
@Composable
private fun MissionNightChoices(
    day: MissionPlanDay,
    actions: MissionDaySheetActions,
) {
    val types = MissionOvernight.entries.filterNot { it == MissionOvernight.UNPLANNED }
    val bookings = listOf(MissionBooking.TO_BOOK, MissionBooking.BOOKED, MissionBooking.NOT_REQUIRED)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        types.forEach { type ->
            val selected = day.accommodation == type
            val next = if (selected) MissionOvernight.UNPLANNED else type
            FilterChip(
                selected = selected,
                onClick = { actions.onUpdate { it.toUpdate().copy(overnightType = next) } },
                label = { Text(stringResource(type.labelResource())) },
            )
        }
    }
    TextButton(onClick = actions.onDetails) {
        Text(
            day.overnight ?: stringResource(R.string.adventure_place_name),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (day.accommodation.isBookable()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            bookings.forEach { booking ->
                FilterChip(
                    selected = (day.booking ?: MissionBooking.NOT_REQUIRED) == booking,
                    onClick = { actions.onUpdate { it.toUpdate().copy(booking = booking) } },
                    label = { Text(stringResource(booking.labelResource())) },
                )
            }
        }
    }
}
