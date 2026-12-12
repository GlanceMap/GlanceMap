package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Where the meals or the nights of a trip stand, for their header tile. */
internal enum class TripTileStatus { TO_PLAN, TO_BOOK, DONE }

internal fun TripTotals.mealsStatus(): TripTileStatus =
    when {
        unplannedMeals > 0 -> TripTileStatus.TO_PLAN
        else -> TripTileStatus.DONE
    }

internal fun TripTotals.nightsStatus(): TripTileStatus =
    when {
        unplannedNights > 0 -> TripTileStatus.TO_PLAN
        unbookedNights > 0 -> TripTileStatus.TO_BOOK
        else -> TripTileStatus.DONE
    }

/** What the header's tiles open: the first day with a meal to plan, and with a night to plan or book. */
internal data class TripSummaryTargets(
    val mealDayId: String? = null,
    val nightDayId: String? = null,
)

internal fun TripPlanUiState.summaryTargets(): TripSummaryTargets =
    TripSummaryTargets(
        mealDayId = planDays.firstOrNull { TripMeal.UNPLANNED in it.meals }?.id,
        nightDayId =
            planDays
                .firstOrNull { day ->
                    day.accommodation == TripOvernight.UNPLANNED ||
                        (day.booking == TripBooking.TO_BOOK && day.accommodation.isBookable())
                }?.id,
    )

/** Always the same three tiles in a row: meals, nights and food. */
@Composable
internal fun TripSummaryTiles(
    totals: TripTotals,
    targets: TripSummaryTargets,
    onOpenDay: (String) -> Unit,
    onToggle: (TripSummaryRecap) -> Unit,
    onFoodInfo: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val tile = Modifier.weight(1f).fillMaxHeight()
        TripMealsTile(totals, tile) {
            val day = targets.mealDayId
            if (totals.mealsStatus() == TripTileStatus.TO_PLAN && day != null) {
                onOpenDay(day)
            } else {
                onToggle(TripSummaryRecap.MEALS)
            }
        }
        // Like Meals: a night left to plan or book opens its day; otherwise the tile shows the nights by kind.
        val openNight = targets.nightDayId?.let { day -> { onOpenDay(day) } }
        TripNightsTile(totals, tile, openNight ?: { onToggle(TripSummaryRecap.NIGHTS) })
        TripSummaryTile(
            TripTile(
                label = stringResource(R.string.trip_tile_food),
                value = stringResource(R.string.recap_kcal, totals.foodKcal.toKcalText()),
                detail = stringResource(R.string.trip_tile_per_hiker),
                icon = Icons.Default.LocalFireDepartment,
                tone = TripTileTone.NEUTRAL,
            ),
            tile.testTag("trip-food"),
            onClick = onFoodInfo,
        )
    }
}

@Composable
private fun TripMealsTile(
    totals: TripTotals,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val toPlan = totals.mealsStatus() == TripTileStatus.TO_PLAN
    val packed = totals.packedMeals
    val packLine =
        if (packed > 0) {
            pluralStringResource(R.plurals.trip_tile_to_pack, packed, packed)
        } else {
            stringResource(R.string.trip_tile_nothing_to_pack)
        }
    TripSummaryTile(
        TripTile(
            label = stringResource(R.string.trip_tile_meals),
            value =
                if (toPlan) {
                    pluralStringResource(R.plurals.trip_tile_to_plan, totals.unplannedMeals, totals.unplannedMeals)
                } else {
                    packLine
                },
            detail = packLine.takeIf { toPlan && packed > 0 },
            icon = Icons.Default.Restaurant,
            tone = if (toPlan) TripTileTone.WARNING else TripTileTone.SUCCESS,
        ),
        modifier.testTag("trip-meals"),
        onClick,
    )
}

@Composable
private fun TripNightsTile(
    totals: TripTotals,
    modifier: Modifier,
    onClick: (() -> Unit)?,
) {
    val status = totals.nightsStatus()
    val toBook =
        totals.unbookedNights.takeIf { it > 0 }?.let {
            pluralStringResource(R.plurals.trip_tile_to_book, it, it)
        }
    TripSummaryTile(
        TripTile(
            label = stringResource(R.string.trip_tile_nights),
            value =
                when (status) {
                    TripTileStatus.TO_PLAN ->
                        pluralStringResource(
                            R.plurals.trip_tile_to_plan,
                            totals.unplannedNights,
                            totals.unplannedNights,
                        )
                    TripTileStatus.TO_BOOK -> requireNotNull(toBook)
                    TripTileStatus.DONE -> stringResource(R.string.trip_tile_all_booked)
                },
            detail = toBook.takeIf { status == TripTileStatus.TO_PLAN },
            icon = Icons.Default.Hotel,
            tone = if (status == TripTileStatus.DONE) TripTileTone.SUCCESS else TripTileTone.WARNING,
        ),
        modifier.testTag("trip-nights"),
        onClick,
    )
}

/** The line under the tiles that the Meals or the Nights tile opens. */
internal enum class TripSummaryRecap { MEALS, NIGHTS }

private enum class TripTileTone { WARNING, SUCCESS, NEUTRAL }

/** What one header tile shows: its name, the main count, a smaller second line, its icon and colour. */
private data class TripTile(
    val label: String,
    val value: String,
    val detail: String?,
    val icon: ImageVector,
    val tone: TripTileTone,
)

/**
 * One header tile. The second line keeps its room when empty, so the three tiles never change height as the
 * plan fills in. Amber and green tiles show a warning or a check instead of their own icon.
 */
@Composable
private fun TripSummaryTile(
    tile: TripTile,
    modifier: Modifier,
    onClick: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val (container, content) =
        when (tile.tone) {
            TripTileTone.WARNING -> colors.tertiaryContainer to colors.onTertiaryContainer
            TripTileTone.SUCCESS -> colors.primaryContainer to colors.onPrimaryContainer
            TripTileTone.NEUTRAL -> colors.surfaceVariant to colors.onSurfaceVariant
        }
    val statusIcon =
        when (tile.tone) {
            TripTileTone.WARNING -> Icons.Default.Warning
            TripTileTone.SUCCESS -> Icons.Default.CheckCircle
            TripTileTone.NEUTRAL -> tile.icon
        }
    val shape = MaterialTheme.shapes.medium
    val body: @Composable () -> Unit = {
        TripSummaryTileContent(tile.copy(icon = statusIcon), content)
    }
    if (onClick == null) {
        Surface(modifier, shape = shape, color = container, contentColor = content, content = body)
    } else {
        Surface(onClick, modifier, shape = shape, color = container, contentColor = content, content = body)
    }
}

@Composable
private fun TripSummaryTileContent(
    tile: TripTile,
    tint: Color,
) {
    Column(
        Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(tile.icon, contentDescription = null, Modifier.size(16.dp), tint = tint)
            Text(
                tile.label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            tile.value,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            tile.detail.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            minLines = 1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
