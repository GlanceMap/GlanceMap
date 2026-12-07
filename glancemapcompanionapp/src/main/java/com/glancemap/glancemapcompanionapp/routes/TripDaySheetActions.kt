package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Callbacks for one day in the trip recap's day sheet. */
data class TripDaySheetActions(
    val onUpdate: ((TripPlanDay) -> TripPlanDayUpdate) -> Unit,
    val onChooseRoute: () -> Unit,
    val onDetails: () -> Unit,
    val onChangeArrival: () -> Unit,
    val onLoadWeather: (Boolean) -> Unit,
    val onSetToday: () -> Unit,
    /** Opens the day in the map's Hike panel, with its elevation profile and weather along the route. */
    val onOpenHike: () -> Unit,
    val onRemove: () -> Unit,
    /** Ticks the day as done (asking where the hiker really stopped) or un-ticks it. */
    val onToggleDone: () -> Unit,
    val onDismiss: () -> Unit,
    /** Shows the day before or after this one; null at either end of the trip. */
    val onPreviousDay: (() -> Unit)? = null,
    val onNextDay: (() -> Unit)? = null,
    /** Day off on a hiking day with a GPX: inserts a day off here and moves the stages back one day. */
    val onMakeDayOff: (() -> Unit)? = null,
)

/** What one day's sheet shows; swiping swaps the whole page for the day before or after. */
internal data class TripDaySheetPage(
    val day: TripPlanDay,
    val routeDay: TripPlanDayUi?,
    val weather: TripDayWeatherUiState?,
    val weatherLocation: WeatherForecastLocation?,
    val selected: Boolean,
)

internal fun TripPlanDayUpdate.withMeal(
    mealIndex: Int,
    meal: TripMeal,
): TripPlanDayUpdate =
    when (mealIndex) {
        0 -> copy(breakfast = meal)
        1 -> copy(lunch = meal)
        else -> copy(dinner = meal)
    }

/**
 * Planned arrival from a local `HH:mm` start, the day's walking estimate and its planned breaks, or null if the
 * start is invalid.
 */
internal fun String.tripArrivalTime(
    durationSeconds: Double,
    breakMinutes: Int = 0,
): String? =
    runCatching {
        LocalTime
            .parse(this)
            .plusSeconds(durationSeconds.roundToInt().toLong())
            .plusMinutes(breakMinutes.toLong())
            .format(DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrNull()
