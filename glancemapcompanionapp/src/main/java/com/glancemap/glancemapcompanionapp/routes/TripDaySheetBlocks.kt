package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cabin
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NightShelter
import androidx.compose.material.icons.filled.Park
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.delay

/**
 * "Food · 1 hiker" with the day's energy per hiker on the right, then breakfast, lunch and dinner as three
 * tiles. The energy opens how it splits into hiking and resting. A tap moves a meal to the next choice (Pack,
 * Provided, Not), so every choice stays one tap away; a long-press sets it back to "to plan".
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TripMealTiles(
    day: TripPlanDay,
    people: Int,
    totalKcal: Double?,
    hikingKcal: Double?,
    onUpdate: ((TripPlanDay) -> TripPlanDayUpdate) -> Unit,
) {
    val meals = listOf(R.string.trip_breakfast, R.string.trip_lunch, R.string.trip_dinner)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                pluralStringResource(R.plurals.day_sheet_food, people, people),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
            )
            totalKcal?.takeIf { it > 0.0 }?.let { TripDayEnergyLink(it, hikingKcal) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            meals.forEachIndexed { mealIndex, label ->
                val meal = day.meals[mealIndex]
                Surface(
                    Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.small)
                        .combinedClickable(
                            onClick = { onUpdate { it.toUpdate().withMeal(mealIndex, meal.nextMealChoice()) } },
                            onLongClick = { onUpdate { it.toUpdate().withMeal(mealIndex, TripMeal.UNPLANNED) } },
                        ).testTag("day-sheet-meal-$mealIndex"),
                    shape = MaterialTheme.shapes.small,
                    color =
                        when (meal) {
                            TripMeal.PACK, TripMeal.PROVIDED -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                ) {
                    Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        val unplanned = meal == TripMeal.UNPLANNED
                        Text(
                            stringResource(
                                if (unplanned) R.string.day_sheet_meal_to_plan else meal.shortLabelResource(),
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (unplanned) FontWeight.Normal else FontWeight.Bold,
                            color =
                                if (unplanned) {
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

/** "≈ 2,720 kcal / person (i)"; tapping it shows the hiking and resting parts and how they are estimated. */
@Composable
private fun TripDayEnergyLink(
    totalKcal: Double,
    hikingKcal: Double?,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.clickable { open = true }.testTag("day-sheet-energy"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.day_sheet_energy_per_person, totalKcal.toKcalText()),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(Icons.Default.Info, null, Modifier.padding(start = 4.dp).size(14.dp))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.day_sheet_energy_info_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        hikingKcal?.takeIf { it > 0.0 }?.let { hiking ->
                            stringResource(
                                R.string.day_sheet_energy_split,
                                hiking.toKcalText(),
                                (totalKcal - hiking).coerceAtLeast(0.0).toKcalText(),
                            )
                        } ?: stringResource(R.string.day_sheet_energy_resting_only),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(stringResource(R.string.day_sheet_energy_info))
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(stringResource(R.string.common_action_ok)) }
            },
        )
    }
}

/** Pack, then Provided, then Not, then back to Pack; a meal still to plan starts at Pack. */
internal fun TripMeal.nextMealChoice(): TripMeal =
    when (this) {
        TripMeal.UNPLANNED, TripMeal.NOT_NEEDED -> TripMeal.PACK
        TripMeal.PROVIDED -> TripMeal.NOT_NEEDED
        TripMeal.PACK -> TripMeal.PROVIDED
    }

/**
 * The night after this day: five tiles (bivouac, refuge, campsite, other, none), each one tap, then the place's
 * name typed in place and, for a refuge, campsite or other lodging, the booking. Tapping the chosen tile again
 * sets the night back to "to plan".
 */
@Composable
internal fun TripNightTiles(
    day: TripPlanDay,
    actions: TripDaySheetActions,
) {
    val types = TripOvernight.entries.filterNot { it == TripOvernight.UNPLANNED }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.day_sheet_night), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            types.forEach { type ->
                val selected = day.accommodation == type
                Surface(
                    onClick = {
                        val next = if (selected) TripOvernight.UNPLANNED else type
                        actions.onUpdate { it.toUpdate().copy(overnightType = next) }
                    },
                    modifier = Modifier.weight(1f).testTag("day-sheet-night-${type.name.lowercase()}"),
                    shape = MaterialTheme.shapes.small,
                    color =
                        if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                ) {
                    Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(type.nightIcon(), null, Modifier.size(20.dp))
                        Text(
                            stringResource(type.shortLabelResource()),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (day.accommodation != TripOvernight.UNPLANNED && day.accommodation != TripOvernight.NONE) {
            TripNightPlace(day, actions)
        }
    }
}

/** The place's name, saved a moment after typing stops, and the booking for places that take one. */
@Composable
private fun TripNightPlace(
    day: TripPlanDay,
    actions: TripDaySheetActions,
) {
    var name by remember(day.id) { mutableStateOf(day.overnight.orEmpty()) }
    LaunchedEffect(name) {
        if (name.trim() != day.overnight.orEmpty()) {
            delay(NAME_SAVE_DELAY_MILLIS)
            actions.onUpdate { it.toUpdate().copy(overnight = name) }
        }
    }
    OutlinedTextField(
        name,
        { name = it },
        label = { Text(stringResource(R.string.trip_place_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("day-sheet-night-name"),
    )
    if (day.accommodation.isBookable()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(TripBooking.TO_BOOK, TripBooking.BOOKED, TripBooking.NOT_REQUIRED).forEach { booking ->
                FilterChip(
                    selected = (day.booking ?: TripBooking.NOT_REQUIRED) == booking,
                    onClick = { actions.onUpdate { it.toUpdate().copy(booking = booking) } },
                    label = { Text(stringResource(booking.labelResource())) },
                )
            }
        }
    }
}

private fun TripOvernight.nightIcon(): ImageVector =
    when (this) {
        TripOvernight.BIVOUAC -> Icons.Default.NightShelter
        TripOvernight.REFUGE -> Icons.Default.Cabin
        TripOvernight.CAMPSITE -> Icons.Default.Park
        TripOvernight.OTHER -> Icons.Default.Hotel
        TripOvernight.NONE, TripOvernight.UNPLANNED -> Icons.Default.Close
    }

/** One-word names that fit five tiles in a row. */
private fun TripOvernight.shortLabelResource(): Int =
    when (this) {
        TripOvernight.OTHER -> R.string.day_sheet_night_other
        TripOvernight.NONE -> R.string.day_sheet_night_none
        else -> labelResource()
    }

private const val NAME_SAVE_DELAY_MILLIS = 700L
