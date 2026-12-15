package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.phoneHikeConditionIcon
import com.glancemap.glancemapcompanionapp.weather.weatherTemperatureRange
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * One plain recap row with a divider under it: the day and its saved weather, a name when the day has its own
 * (or another GPX than the trip's), its numbers, then meals, the night and the day's food energy per hiker.
 * Tapping opens the day sheet.
 */
@Composable
internal fun TripDayRow(
    row: TripDayRowInfo,
    onOpen: () -> Unit,
    lifted: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val day = row.day
    val today = day.isDatedOn(LocalDate.now())
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        color =
            when {
                lifted -> colors.surfaceContainerHigh
                today -> colors.secondaryContainer.copy(alpha = TODAY_ALPHA)
                else -> Color.Transparent
            },
        shadowElevation = if (lifted) LIFTED_ELEVATION else 0.dp,
    ) {
        Column {
            Column(
                Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                TripDayRowTitle(day, row.weather, today = today)
                day.rowName(row.routeDay, row.mainRouteId)?.let { name ->
                    Text(
                        name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    day.rowStats(row.routeDay, row.weatherLocation, withTimes = today),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                TripStopReviewWarning(day)
                TripDayRowFooter(day, if (day.isRestDay) row.restDayKcal else row.routeDay?.energy?.dayKcal)
            }
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
}

@Composable
private fun TripDayRowTitle(
    day: TripPlanDay,
    weather: TripDayWeatherUiState?,
    today: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (day.canBeDragged()) {
            // The hint icon only; the drag itself is a long-press on the whole row.
            Icon(
                Icons.Default.DragHandle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (day.completed) {
            Icon(
                Icons.Default.Check,
                contentDescription = stringResource(R.string.day_done_badge),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            day.dayTitle(),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (today) TripTodayChip()
        Spacer(Modifier.weight(1f))
        TripDayWeatherBadge(tripDayWeatherSummary(weather))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TripTodayChip() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("day-row-today"),
    ) {
        Text(
            stringResource(R.string.hike_today),
            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * The day's saved forecast as its worst sky and temperature range, in a badge the same size whatever it holds,
 * so the rows never shift; a dash before any forecast. The list loads nothing itself.
 */
@Composable
private fun TripDayWeatherBadge(summary: TripDayWeatherSummary?) {
    val colors = MaterialTheme.colorScheme
    val low = summary?.minimumCelsius
    val high = summary?.maximumCelsius
    val range =
        when {
            low == null || high == null -> (low ?: high)?.toTripWeatherTemperature()
            low.roundToInt() == high.roundToInt() -> low.toTripWeatherTemperature()
            else -> weatherTemperatureRange(low, high)
        }
    Row(
        Modifier
            .size(width = WEATHER_BADGE_WIDTH, height = WEATHER_BADGE_HEIGHT)
            .background(colors.surfaceContainerHigh, CircleShape)
            .padding(horizontal = 8.dp)
            .testTag("day-row-weather"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
    ) {
        summary?.condition?.let {
            Icon(phoneHikeConditionIcon(it), null, Modifier.size(14.dp), tint = colors.primary)
        }
        Text(
            range ?: "—",
            style = MaterialTheme.typography.labelSmall,
            color = if (summary?.stale == true) colors.error else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TripDayRowFooter(
    day: TripPlanDay,
    foodKcal: Double?,
) {
    val nightColor = if (day.nightNeedsAttention()) MaterialTheme.colorScheme.error else Color.Unspecified
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TripMealDots(day)
        Icon(
            Icons.Default.Hotel,
            contentDescription = null,
            modifier = Modifier.padding(start = 4.dp).size(16.dp),
            tint = nightColor.takeOrElse { MaterialTheme.colorScheme.primary },
        )
        Text(
            day.nightSummary(),
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = nightColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        foodKcal?.takeIf { it > 0.0 }?.let { kcal ->
            Text(
                stringResource(R.string.recap_kcal, kcal.toKcalText()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TripMealDots(day: TripPlanDay) {
    val labels =
        listOf(
            R.string.trip_breakfast to R.string.recap_breakfast_short,
            R.string.trip_lunch to R.string.recap_lunch_short,
            R.string.trip_dinner to R.string.recap_dinner_short,
        )
    val description =
        labels
            .mapIndexed { index, (name, _) ->
                stringResource(
                    R.string.recap_meal_state,
                    stringResource(name),
                    stringResource(day.meals[index].labelResource()),
                )
            }.joinToString(", ")
    Row(
        Modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEachIndexed { index, (_, short) -> TripMealDot(stringResource(short), day.meals[index]) }
    }
}

@Composable
private fun TripMealDot(
    letter: String,
    meal: TripMeal,
) {
    val colors = MaterialTheme.colorScheme
    val (background, content) =
        when (meal) {
            TripMeal.PACK -> colors.primary to colors.onPrimary
            TripMeal.PROVIDED -> Color.Transparent to colors.primary
            TripMeal.NOT_NEEDED -> colors.surfaceContainerHighest to colors.outline
            TripMeal.UNPLANNED -> colors.tertiaryContainer to colors.onTertiaryContainer
        }
    val outline = if (meal == TripMeal.PROVIDED) Modifier.border(1.5.dp, colors.primary, CircleShape) else Modifier
    Box(
        Modifier
            .size(20.dp)
            .background(background, CircleShape)
            .then(outline),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, color = content, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun TripPlanDay.dayTitle(): String =
    plannedDate?.tripPlanDateLabel()?.let { date -> stringResource(R.string.stage_day_date, dayNumber, date) }
        ?: stringResource(R.string.recap_day_number, dayNumber)

@Composable
internal fun TripPlanDay.nightSummary(): String {
    val label =
        overnight?.takeIf { accommodation != TripOvernight.UNPLANNED }
            ?: stringResource(
                if (accommodation == TripOvernight.UNPLANNED) {
                    R.string.recap_night_to_plan
                } else {
                    accommodation.labelResource()
                },
            )
    return if (booking == TripBooking.TO_BOOK && accommodation.isBookable()) {
        stringResource(R.string.recap_night_to_book, label)
    } else {
        label
    }
}

private fun TripPlanDay.nightNeedsAttention(): Boolean {
    val toBook = booking == TripBooking.TO_BOOK && accommodation.isBookable()
    return accommodation == TripOvernight.UNPLANNED || toBook
}

private val LIFTED_ELEVATION = 8.dp
private const val TODAY_ALPHA = 0.5f
private val WEATHER_BADGE_WIDTH = 92.dp
private val WEATHER_BADGE_HEIGHT = 24.dp
