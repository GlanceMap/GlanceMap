package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import kotlin.math.roundToInt

/**
 * One plain recap row with a divider under it: the day and its weather, the route, its numbers, then meals, the
 * night and the day's food energy per hiker. Tapping opens the day sheet.
 */
@Suppress("LongParameterList") // The row reads the same immutable day state as the day sheet.
@Composable
internal fun TripDayRow(
    day: TripPlanDay,
    routeDay: TripPlanDayUi?,
    weather: TripDayWeatherUiState?,
    weatherLocation: WeatherForecastLocation?,
    restDayKcal: Double,
    selected: Boolean,
    onOpen: () -> Unit,
    lifted: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        color =
            when {
                lifted -> colors.surfaceContainerHigh
                selected -> colors.secondaryContainer.copy(alpha = SELECTED_ALPHA)
                else -> Color.Transparent
            },
        shadowElevation = if (lifted) LIFTED_ELEVATION else 0.dp,
    ) {
        Column {
            Column(
                Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                TripDayRowTitle(day, weather)
                Text(
                    day.rowName(routeDay),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    day.rowStats(routeDay, weatherLocation),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                TripStopReviewWarning(day)
                TripDayRowFooter(day, if (day.isRestDay) restDayKcal else routeDay?.energy?.dayKcal)
            }
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
}

@Composable
private fun TripDayRowTitle(
    day: TripPlanDay,
    weather: TripDayWeatherUiState?,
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
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            weather.compactForecast(day),
            Modifier.weight(.8f, fill = false),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun TripPlanDay.rowName(routeDay: TripPlanDayUi?): String =
    name?.takeUnless(String::looksLikeTimestamp) ?: when {
        isRestDay -> stringResource(R.string.trip_day_off)
        else -> routeDay?.route?.displayName ?: stringResource(R.string.trip_route_to_choose)
    }

@Composable
private fun TripPlanDay.rowStats(
    routeDay: TripPlanDayUi?,
    weatherLocation: WeatherForecastLocation?,
): String =
    if (isRestDay) {
        weatherLocation?.label ?: stringResource(R.string.trip_location_needed)
    } else {
        routeDay?.briefing?.let {
            "${it.distanceMeters.toTripPlanDistance()} · " +
                "↑${it.ascentMeters.roundToInt()} ↓${it.descentMeters.roundToInt()} m · " +
                it.estimatedDurationSeconds.toTripPlanDuration()
        } ?: stringResource(R.string.trip_route_missing)
    }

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
private const val SELECTED_ALPHA = 0.5f
