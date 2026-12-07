package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.trailcore.profile.TrailWindow
import java.time.LocalDate

/** What one overview row shows, read from the same immutable day state as the day sheet. */
internal data class TripDayRowInfo(
    val day: TripPlanDay,
    val routeDay: TripPlanDayUi?,
    val weather: TripDayWeatherUiState?,
    val weatherLocation: WeatherForecastLocation?,
    val restDayKcal: Double,
    /** The GPX most hiking days use; a day on it does not repeat its name. */
    val mainRouteId: String?,
)

/**
 * True when the day is planned for [date]; the overview then tints its row, marks it Today and adds its planned
 * start and arrival. Today's activity (★) plays no part, and a day without a date is never today.
 */
internal fun TripPlanDay.isDatedOn(date: LocalDate): Boolean {
    val planned = plannedDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    return planned == date
}

/**
 * The day's own name, else "Day off", the GPX still to choose, or the GPX's title when it is not the trip's main
 * one; null when the route is the trip's main GPX, which the title already names.
 */
@Composable
internal fun TripPlanDay.rowName(
    routeDay: TripPlanDayUi?,
    mainRouteId: String?,
): String? =
    customName(routeDay) ?: when {
        isRestDay -> stringResource(R.string.trip_day_off)
        routeDay == null -> stringResource(R.string.trip_route_to_choose)
        routeId == mainRouteId -> null
        else -> routeDay.route.displayName
    }

/**
 * The GPX most hiking days use, or null when no GPX is shared by two of them: a trip split from one GPX then
 * names it once, in its title, while a trip of separate GPX files names each.
 */
internal fun List<TripPlanDay>.mainRouteId(): String? =
    filterNot(TripPlanDay::isRestDay)
        .mapNotNull(TripPlanDay::routeId)
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.takeIf { it.value > 1 }
        ?.key

@Composable
internal fun TripPlanDay.rowStats(
    routeDay: TripPlanDayUi?,
    weatherLocation: WeatherForecastLocation?,
    withTimes: Boolean,
): String {
    val briefing = routeDay?.briefing
    return when {
        isRestDay -> weatherLocation?.label ?: stringResource(R.string.trip_location_needed)
        briefing == null -> stringResource(R.string.trip_route_missing)
        else -> briefingStats(briefing, withTimes)
    }
}

/** The walk's numbers, then for the day dated today its planned start and arrival: "… · 08:00 → 11:14". */
private fun TripPlanDay.briefingStats(
    briefing: TrailWindow,
    withTimes: Boolean,
): String {
    val stats =
        tripStatsLine(
            briefing.distanceMeters,
            briefing.ascentMeters,
            briefing.descentMeters,
            briefing.estimatedDurationSeconds,
        )
    val start = plannedStartTime?.takeIf { withTimes }
    val arrival = start?.tripArrivalTime(briefing.estimatedDurationSeconds, breakMinutes ?: 0)
    return if (start != null && arrival != null) "$stats · $start → $arrival" else stats
}
